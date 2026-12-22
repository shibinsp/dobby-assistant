package app.uprex.dobby;

import android.app.*;
import android.content.*;
import android.os.Build;
import java.time.*;

public class Reminders extends BroadcastReceiver {
    static final int FLAGS=PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE;
    static PendingIntent open(Context c) {
        return PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class),FLAGS);
    }
    static void schedule(Context c) {
        Nudges.schedule(c);
        Watch.schedule(c);
        synchronized(Memory.class) {
            Memory db=new Memory(c);
            long first=Long.MAX_VALUE;
            for(Memory.Entry e:db.all()) if(!e.done && e.due>0)
                first=Math.min(first,db.store.getLong("alert"+e.id,e.due));
            AlarmManager alarms=c.getSystemService(AlarmManager.class);
            PendingIntent alarm=PendingIntent.getBroadcast(c,0,new Intent(c,Reminders.class).setAction("alert"),FLAGS);
            if(first==Long.MAX_VALUE) {alarms.cancel(alarm);return;}
            if(Build.VERSION.SDK_INT<31 || alarms.canScheduleExactAlarms()) {
                try {alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,first,alarm);return;}
                catch(SecurityException ignored) {}
            }
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,first,alarm);
        }
    }
    @Override public void onReceive(Context c,Intent intent) {
        if("nudge".equals(intent.getAction())||"watch".equals(intent.getAction())) {
            boolean watch="watch".equals(intent.getAction());
            PendingResult result=goAsync();
            new Thread(()->{try {if(watch) Watch.check(c.getApplicationContext()); else Nudges.show(c.getApplicationContext());} catch(RuntimeException e) {android.util.Log.e("Dobby","Check failed",e);} finally {result.finish();}}).start();
            return;
        }
        synchronized(Memory.class) {
            Memory db=new Memory(c);
            if("done".equals(intent.getAction())) {
                db.finish(intent.getIntExtra("id",-1),false);
                return;
            }
            NotificationManager manager=c.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel("tasks","Task reminders",NotificationManager.IMPORTANCE_HIGH));
            if(manager.areNotificationsEnabled()) {
                long now=System.currentTimeMillis();
                for(Memory.Entry e:db.all()) {
                    if(e.done || e.due==0 || db.store.getLong("alert"+e.id,e.due)>now) continue;
                    Intent done=new Intent(c,Reminders.class).setAction("done").putExtra("id",e.id);
                    Notification note=new Notification.Builder(c,"tasks")
                        .setSmallIcon(android.R.drawable.ic_popup_reminder)
                        .setVisibility(Notification.VISIBILITY_PRIVATE)
                        .setContentTitle("Dobby · "+e.label()).setContentText(Memory.tidy(e.text))
                        .setStyle(new Notification.BigTextStyle().bigText(Memory.tidy(e.text)))
                        .setContentIntent(open(c)).setAutoCancel(true)
                        .addAction(new Notification.Action.Builder(null,"Done",
                            PendingIntent.getBroadcast(c,e.id,done,FLAGS)).build()).build();
                    // Late tasks come as one daily summary when that alert is on.
                    boolean repeat=db.store.contains("alert"+e.id)&&!e.daily&&now-e.due>43200000L;
                    if(!repeat||!db.store.getBoolean("watchLate",false)) manager.notify(e.id,note);
                    long next=Instant.ofEpochMilli(e.due).atZone(ZoneId.systemDefault()).plusDays(1).toInstant().toEpochMilli();
                    while(next<=now) next=Instant.ofEpochMilli(next).atZone(ZoneId.systemDefault()).plusDays(1).toInstant().toEpochMilli();
                    db.store.edit().putLong("alert"+e.id,next).commit();
                }
                schedule(c);
            }
        }
    }
}
