package app.uprex.dobby;
import android.content.*;
import android.provider.CalendarContract;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
/** The daily briefing: weather, calendar, tasks and how many notifications are waiting. */
final class Brief {
    static boolean asks(String raw){
        return raw.trim().matches("(?iu)^(?:please |can you |give me |tell me )*(?:brief me(?: .*)?|(?:my |the |a |today['’]?s )*(?:daily |morning |evening )?briefing|good (?:morning|evening) dobby|how(?:['’]s| is| does) my day(?: look(?:ing)?)?(?: like)?|what(?:['’]s| is) my day(?: look)?(?: like)?|what(?:['’]s| is| do i have) (?:on|planned)?(?: for)? ?(?:today|my schedule(?: today)?)|plan my day)[?.! ]*$");
    }
    static List<String> events(Context c,LocalDate day){
        List<String> out=new ArrayList<>();
        if(c.checkSelfPermission(android.Manifest.permission.READ_CALENDAR)!=0) return out;
        ZoneId zone=ZoneId.systemDefault();
        long from=day.atStartOfDay(zone).toInstant().toEpochMilli(),to=day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),now=System.currentTimeMillis();
        try(android.database.Cursor rows=CalendarContract.Instances.query(c.getContentResolver(),new String[]{"title","begin","end","allDay"},from,to)) {
            while(rows!=null&&rows.moveToNext()) {
                String title=rows.getString(0);
                if(title==null||rows.getInt(3)==0&&rows.getLong(2)<now) continue;
                out.add(rows.getInt(3)!=0?title+", all day":title+" at "+Instant.ofEpochMilli(rows.getLong(1)).atZone(zone).format(DateTimeFormatter.ofPattern("h:mm a")));
            }
        } catch(RuntimeException e) {android.util.Log.w("Dobby","Calendar could not be read");}
        return out;
    }
    /** Call away from the main thread, because the weather may come from the internet. */
    static String text(Context c){
        SharedPreferences s=new Memory(c).store;
        StringBuilder out=new StringBuilder();
        String city=s.getString("city","").trim();
        if(Online.allowed(c)&&!city.isEmpty()) try {
            out.append(new Online("weather",city,"").answer(c,null,"").replaceAll(" Tomorrow:.*","").replaceAll("\\nSource:.*","")).append("\n");
        } catch(Exception e) {android.util.Log.w("Dobby","Weather was not available for the briefing");}
        List<String> events=events(c,LocalDate.now());
        if(!events.isEmpty()) out.append(events.size()==1?"One event: ":events.size()+" events: ").append(String.join("; ",events.subList(0,Math.min(4,events.size())))).append(".\n");
        out.append(Nudges.text(c,LocalDate.now()));
        int waiting=s.getBoolean("notices",false)?Apps.waiting():0;
        if(waiting>0) out.append("\n").append(waiting==1?"One notification is":waiting+" notifications are").append(" waiting.");
        return out.toString();
    }
}
