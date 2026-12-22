package app.uprex.dobby;
import android.content.*;
import android.provider.CalendarContract;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;
/** Points out wrong dates, overlapping plans and choices that go against what the user has said. Used only when the user is talking to Dobby. */
final class Clash {
    static final Pattern PLAN=Pattern.compile("(?iu)\\b(?:meet(?:ing)?|appointment|interview|call|lunch|dinner|breakfast|flight|train|class|lesson|exam|visit|doctor|dentist|party|wedding|movie|show|match|demo|review|event|session|gym|haircut|pick up|see)\\b");
    private static final Pattern PERSONAL=Pattern.compile("(?iu).*\\b(?:my|our|i|i['’]m|i['’]ll|we|remind|add|schedule|put|book|plan|meet|meeting|appointment|call|due|exam|flight|trip|on|by|is|has)\\b.*");
    private static final Pattern PAST=Pattern.compile("(?iu).*\\b(?:was|were|born|last|ago|had|did|happened|started|died)\\b.*");
    /** The choices offered last, so that a spoken "Thursday" can pick one. */
    private static Handoff[] asked={};
    static boolean on(Context c){return new Memory(c).store.getBoolean("checks",true);}

    static Handoff date(String text,LocalDate today){
        When w=When.find(text,today);
        if(w==null||w.problem==null||!PERSONAL.matcher(text).matches()||!w.year&&PAST.matcher(text).matches()) return null;
        if(w.date==null) return new Handoff("","dobby:none",w.problem+" Which date did you mean?");
        if(w.stated||w.date.isBefore(today)||text.matches("(?iu)^(?:is|does|will)\\b.*")) return new Handoff("","dobby:none",w.problem);
        LocalDate near=w.date.with(java.time.temporal.TemporalAdjusters.previous(w.said)),after=near.plusWeeks(1);
        if(near.isBefore(today)||after.toEpochDay()-w.date.toEpochDay()<w.date.toEpochDay()-near.toEpochDay()) near=after;
        Handoff[] both={choice(text,w,near),choice(text,w,w.date)};
        Handoff h=new Handoff(both[0].label,both[0].uri,w.problem+" Did you mean "+both[0].label+" or "+both[1].label+"?");
        h.text=both[0].text;h.others=new Handoff[]{both[1]};
        return h;
    }
    private static Handoff choice(String text,When w,LocalDate d){
        Handoff h=new Handoff(When.day(d.getDayOfWeek())+", "+When.name(d),"dobby:say","");
        h.text=text.substring(0,w.from)+When.name(d)+text.substring(w.to);
        return h;
    }
    static void ask(Handoff h){asked=h.others.length==0?new Handoff[0]:new Handoff[]{h,h.others[0]};}
    /** The full request when the user answers the last question, or the text unchanged. */
    static String picked(String text){
        Handoff[] from=asked;asked=new Handoff[0];
        if(text.trim().split("\\s+").length>5) return text;
        String only=null;
        for(Handoff h:from) {
            String[] parts=h.label.split("[, ]+");
            if(text.matches("(?iu).*\\b(?:"+parts[0]+"|(?:the )?"+parts[1]+"(?:st|nd|rd|th)?)\\b.*")) {if(only!=null) return text;only=h.text;}
        }
        return only==null?text:only;
    }
    static boolean overlap(long a,long b,long c,long d){return a<d&&c<b;}
    private static String clock(long t){return Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a",Locale.ENGLISH));}
    /** What is already planned within the hour from this time, or null. */
    static String busy(Context c,long start,String text){
        if(!on(c)||!PLAN.matcher(text).find()) return null;
        long end=start+3600000;
        if(c.checkSelfPermission(android.Manifest.permission.READ_CALENDAR)==0)
            try(android.database.Cursor r=CalendarContract.Instances.query(c.getContentResolver(),new String[]{"title","begin","end","allDay","selfAttendeeStatus"},start,end)) {
                while(r!=null&&r.moveToNext()) {
                    String title=r.getString(0);
                    if(title==null||r.getInt(3)!=0||r.getInt(4)==2||!overlap(start,end,r.getLong(1),r.getLong(2))||Facts.overlap(title,text)>0) continue;
                    return "Heads-up: this overlaps “"+title+"” in your calendar, "+clock(r.getLong(1))+" to "+clock(r.getLong(2))+".";
                }
            } catch(RuntimeException e) {android.util.Log.w("Dobby","Calendar could not be checked");}
        for(Memory.Entry e:new Memory(c).all())
            if(!e.done&&e.due>0&&!e.text.equalsIgnoreCase(text.trim())&&PLAN.matcher(e.text).find()&&Math.abs(e.due-start)<3600000)
                return "Heads-up: you also have “"+Memory.tidy(e.text)+"” at "+clock(e.due)+".";
        return null;
    }
    /** Something the user said they do not eat, when they ask for it. */
    static String food(List<String> facts,String request){
        if(!request.matches("(?iu)^(?:(?:please|can you|could you|i want to|i want)[\\s,]+)*(?:order|buy|get)\\b.*")||request.matches("(?iu).*\\b(?:veg|vegetarian|vegan|plant|eggless|without)\\b.*")) return null;
        for(String f:facts) {
            String low=f.toLowerCase(Locale.ROOT).replace('’','\'');
            boolean vegan=low.matches(".*\\bvegan\\b.*"),veg=vegan||low.matches(".*\\bvegetarian\\b.*");
            boolean clash=veg&&!low.matches(".*\\bnot (?:a )?veg.*")&&request.matches("(?iu).*\\b(?:chicken|mutton|beef|pork|fish|prawns?|shrimps?|crab|seafood|lamb|bacon|ham|meat|kebabs?"+(vegan?"|eggs?|milk|paneer|cheese|curd|ghee|butter|honey":"")+")\\b.*");
            Matcher m=Pattern.compile("\\b(?:don't eat|can't eat|cannot eat|never eat|allergic to|don't drink) (.+)").matcher(low);
            if(!clash&&m.find()) for(String x:m.group(1).split("[^\\p{L}]+")) if(x.length()>2&&!x.matches("and|the|any|with|eat")) clash|=request.matches("(?iu).*\\b"+Pattern.quote(x.replaceAll("s$",""))+"(?:s|es)?\\b.*");
            if(clash) return "Check first: you told me “"+f+"”.";
        }
        return null;
    }
}
