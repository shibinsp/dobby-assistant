package app.uprex.dobby;
import android.app.*;
import android.content.*;
import android.provider.CalendarContract;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
/** Optional alerts about things the user may miss. Each kind is off until switched on. */
final class Watch {
    static final long MINUTE=60000,SOON=15*MINUTE,WAIT=120*MINUTE,CALL=30*MINUTE,EVERY=30*MINUTE;
    static final int LIMIT=6;
    static final String[] KINDS={"watchMeet","watchReply","watchLate"};
    static boolean asks(String text){
        return text.trim().matches("(?iu)^(?:so |hey |dobby[, ]+)*(?:what (?:did|have) i miss(?:ed)?|did i miss (?:anything|something)|have i missed (?:anything|something)|anything i(?:['’]ve)? missed|am i (?:missing|forgetting) (?:anything|something)|(?:did|have) i (?:forget|forgotten) (?:anything|something))(?: (?:today|yet|so far|while i was (?:away|out|asleep)))?[?.! ]*$");
    }
    /** The next check: every half hour, or a quarter of an hour before the next event. */
    static long next(long now,long start){
        long at=now+EVERY;
        return start-SOON>now+MINUTE?Math.min(at,start-SOON):at;
    }
    static void schedule(Context c){
        SharedPreferences s=new Memory(c).store;
        AlarmManager alarms=c.getSystemService(AlarmManager.class);
        PendingIntent alarm=PendingIntent.getBroadcast(c,4,new Intent(c,Reminders.class).setAction("watch"),Reminders.FLAGS);
        boolean any=false;
        for(String k:KINDS) any|=s.getBoolean(k,false);
        if(!any) {alarms.cancel(alarm);return;}
        long now=System.currentTimeMillis(),at=now+EVERY;
        boolean exact=false;
        if(s.getBoolean("watchMeet",false)) for(Object[] e:events(c,now,now+EVERY+SOON)) {long n=next(now,(Long)e[2]);if(n<at) {at=n;exact=true;}}
        if(exact&&(android.os.Build.VERSION.SDK_INT<31||alarms.canScheduleExactAlarms())) try {alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,alarm);return;} catch(SecurityException ignored) {}
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,alarm);
    }
    /** Timed events that start in this period: {id, title, begin}. */
    private static List<Object[]> events(Context c,long from,long to){
        List<Object[]> out=new ArrayList<>();
        if(c.checkSelfPermission(android.Manifest.permission.READ_CALENDAR)!=0) return out;
        try(android.database.Cursor r=CalendarContract.Instances.query(c.getContentResolver(),new String[]{"event_id","title","begin","allDay","selfAttendeeStatus"},from,to)) {
            while(r!=null&&r.moveToNext()) if(r.getInt(3)==0&&r.getInt(4)!=2&&r.getLong(2)>from&&r.getLong(2)<=to) out.add(new Object[]{r.getLong(0),r.getString(1)==null?"An event":r.getString(1),r.getLong(2)});
        } catch(RuntimeException e) {android.util.Log.w("Dobby","Calendar could not be checked");}
        return out;
    }
    static String late(List<Memory.Entry> all,long now){
        List<String> out=new ArrayList<>();
        for(Memory.Entry e:all) if(!e.done&&!e.daily&&e.due>0&&e.due<now-86400000L) {
            long days=(now-e.due)/86400000L;
            out.add(Memory.tidy(e.text)+" ("+days+(days==1?" day late)":" days late)"));
        }
        if(out.isEmpty()) return "";
        return String.join("\n",out.subList(0,Math.min(4,out.size())))+(out.size()>4?"\nand "+(out.size()-4)+" more":"");
    }
    private static String clock(long t){return Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH));}
    /** Runs away from the main thread. */
    static synchronized void check(Context c){
        try {
            Memory memory=new Memory(c);
            SharedPreferences s=memory.store,told=c.getSharedPreferences("watch",0);
            long now=System.currentTimeMillis();
            SharedPreferences.Editor clean=told.edit();
            for(Map.Entry<String,?> e:told.getAll().entrySet()) if(e.getValue() instanceof Long&&(Long)e.getValue()<now-3*86400000L) clean.remove(e.getKey());
            clean.commit();
            if(Nudges.quiet(s,LocalTime.now())) return;
            if(s.getBoolean("watchMeet",false)) for(Object[] e:events(c,now,now+SOON+MINUTE)) {
                long left=Math.max(1,Math.round(((Long)e[2]-now)/60000.0));
                Intent open=new Intent(Intent.ACTION_VIEW,ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI,(Long)e[0]));
                tell(c,told,"meet."+e[0]+"."+e[2],(String)e[1],"Starts at "+clock((Long)e[2])+", in "+left+(left==1?" minute":" minutes"),PendingIntent.getActivity(c,5,open,Reminders.FLAGS),false);
            }
            if(s.getBoolean("watchReply",false)) {
                for(int i=0;i<12&&Inbox.live==null;i++) try {Thread.sleep(500);} catch(InterruptedException e) {return;}
                Set<String> open=new HashSet<>();
                if(Inbox.live!=null) {
                    for(Apps.Waiting w:Apps.waitingFor(c)) {
                        String key="reply."+w.key+"."+w.at;
                        open.add(key);
                        if(now-w.at<(w.call?CALL:WAIT)||now-w.at>86400000L) continue;
                        tell(c,told,key,w.call?"Missed call from "+w.who:"Message from "+w.who+" is still waiting",w.app+" · "+clock(w.at)+(w.call?"":" · you haven’t opened it"),w.open,true);
                    }
                    NotificationManager manager=c.getSystemService(NotificationManager.class);
                    for(android.service.notification.StatusBarNotification n:manager.getActiveNotifications())
                        if(n.getId()==79&&n.getTag()!=null&&n.getTag().startsWith("reply.")&&!open.contains(n.getTag())) manager.cancel(n.getTag(),79);
                }
            }
            if(s.getBoolean("watchLate",false)&&LocalTime.now().getHour()>=10) {
                String late=late(memory.all(),now);
                if(!late.isEmpty()) tell(c,told,"late."+LocalDate.now(),"Still to do",late,PendingIntent.getActivity(c,6,new Intent(c,MainActivity.class).putExtra("open","tasks"),Reminders.FLAGS),true);
            }
        } finally {schedule(c);}
    }
    private static void tell(Context c,SharedPreferences told,String key,String title,String text,PendingIntent open,boolean counted){
        String day="count."+LocalDate.now();
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(told.contains(key)||counted&&told.getInt(day,0)>=LIMIT||!manager.areNotificationsEnabled()) return;
        manager.createNotificationChannel(new NotificationChannel("watch","Things you may miss",NotificationManager.IMPORTANCE_DEFAULT));
        manager.notify(key,79,new Notification.Builder(c,"watch").setSmallIcon(android.R.drawable.ic_popup_reminder).setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentTitle(title).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build());
        SharedPreferences.Editor e=told.edit().putLong(key,System.currentTimeMillis());
        if(counted) {
            for(String k:told.getAll().keySet()) if(k.startsWith("count.")&&!k.equals(day)) e.remove(k);
            e.putInt(day,told.getInt(day,0)+1);
        }
        e.commit();
        Trail.add(c,key.startsWith("meet.")?"Alerted you before an event":key.startsWith("late.")?"Reminded you about late tasks":"Told you something was waiting");
    }
    /** The answer to "what did I miss?". */
    static String missed(Context c){
        if(c.getSystemService(KeyguardManager.class).isKeyguardLocked()) return "Unlock your phone first, then ask me again.";
        Memory memory=new Memory(c);
        StringBuilder out=new StringBuilder();
        long now=System.currentTimeMillis();
        boolean may=(memory.store.getBoolean("notices",false)||memory.store.getBoolean("watchReply",false))&&Inbox.live!=null;
        int n=0;
        if(may) for(Apps.Waiting w:Apps.waitingFor(c)) if(n++<8) out.append("\n• ").append(w.call?"Missed call from ":"Message from ").append(w.who).append(", ").append(w.app).append(", ").append(clock(w.at));
        int due=0;
        for(Memory.Entry e:memory.all()) if(!e.done&&e.due>0&&e.due<now&&due++<5) out.append("\n• Not done: ").append(Memory.tidy(e.text));
        for(Object[] e:events(c,now,now+2*3600000L)) out.append("\n• Coming up: ").append(e[1]).append(" at ").append(clock((Long)e[2]));
        return (out.length()==0?"Nothing that I can see.":"Here’s what needs you:"+out)+(may?"":"\nTo include messages and calls, turn on message alerts in Settings, under Alerts & checks.");
    }
}
