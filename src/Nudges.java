package app.uprex.dobby;
import android.app.*;
import android.content.*;
import java.time.*;
/** Optional daily suggestions, with quiet hours. Off unless the user chooses a time. */
final class Nudges {
    static final String[] CHOICES={"Off","Morning · 8:30","Morning and evening · 8:30 and 7:00"};
    static boolean quiet(SharedPreferences s,LocalTime t){return s.getBoolean("quietHours",true)&&(!t.isBefore(LocalTime.of(22,0))||t.isBefore(LocalTime.of(7,0)));}
    static ZonedDateTime next(int choice,ZonedDateTime now){
        if(choice==0) return null;
        ZonedDateTime best=null;
        for(int day=0;day<2;day++) for(LocalTime t:new LocalTime[]{LocalTime.of(8,30),LocalTime.of(19,0)}) {
            if(choice==1&&t.getHour()>12) continue;
            ZonedDateTime at=now.toLocalDate().plusDays(day).atTime(t).atZone(now.getZone());
            if(at.isAfter(now)&&(best==null||at.isBefore(best))) best=at;
        }
        return best;
    }
    static void schedule(Context c){
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        PendingIntent alarm=PendingIntent.getBroadcast(c,2,new Intent(c,Reminders.class).setAction("nudge"),Reminders.FLAGS);
        ZonedDateTime at=next(new Memory(c).store.getInt("nudges",0),ZonedDateTime.now());
        if(at==null) alarms.cancel(alarm); else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at.toInstant().toEpochMilli(),alarm);
    }
    static String text(Context c,LocalDate day){
        Memory m=new Memory(c);
        long now=System.currentTimeMillis(),end=day.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        int due=0,late=0;String first="";
        for(Memory.Entry e:m.all()) if(!e.done&&e.due>0&&e.due<end) {if(e.due<now)late++;else due++;if(first.isEmpty())first=Memory.tidy(e.text);}
        StringBuilder out=new StringBuilder(due+late==0?"Nothing is due today.":(due==0?"":due+" due today")+(late==0?"":(due==0?"":", ")+late+" late")+". Start with: "+first+".");
        for(Space s:Board.load(c)) {
            if(s.kind.equals("goal")&&s.done()<s.items.size()) {for(Space.Item i:s.items)if(!i.done){out.append(" Next for ").append(s.title).append(": ").append(i.text).append(".");break;}break;}
        }
        for(Space s:Board.load(c)) if(s.kind.equals("tracker")&&s.target>0&&s.today(day)<s.target) {out.append(" ").append(s.title).append(": ").append(s.brief(day)).append(".");break;}
        return out.toString();
    }
    static void show(Context c){
        schedule(c);
        SharedPreferences s=new Memory(c).store;
        if(s.getInt("nudges",0)!=0&&!quiet(s,LocalTime.now())) post(c);
    }
    /** Shows the briefing now. Call away from the main thread. */
    static void post(Context c){
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("nudges","Daily suggestions",NotificationManager.IMPORTANCE_LOW));
        String text=Brief.text(c);
        manager.notify(78,new Notification.Builder(c,"nudges").setSmallIcon(android.R.drawable.ic_popup_reminder).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentTitle(LocalTime.now().getHour()<12?"Good morning":LocalTime.now().getHour()<17?"Your day":"Evening check-in").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
            .setContentIntent(PendingIntent.getActivity(c,3,new Intent(c,MainActivity.class).putExtra("open","brief"),Reminders.FLAGS)).setAutoCancel(true).build());
    }
}
