package app.uprex.dobby;
import java.time.*;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.*;
/** Finds a weekday or calendar date in English text, and notices when the two disagree. */
final class When {
    static final String DAY="(monday|tuesday|wednesday|thursday|friday|saturday|sunday)";
    static final String MONTH="(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)";
    private static final Pattern WEEKDAY=Pattern.compile("(?i)(?<!every )\\b"+DAY+"\\b");
    private static final Pattern FIRST=Pattern.compile("(?i)\\b(?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)? "+MONTH+"\\b(?:,? ((?:19|20)\\d\\d)\\b)?");
    private static final Pattern SECOND=Pattern.compile("(?i)\\b"+MONTH+" (?:the )?(\\d{1,2})(st|nd|rd|th)?\\b(?!\\s*(?:[:.]\\d|[ap]\\.?m\\b))(?:,? ((?:19|20)\\d\\d)\\b)?");
    private static final Pattern NUMBER=Pattern.compile("(?i)\\b(?:the )?(\\d{1,2})(?:st|nd|rd|th)\\b");
    private static final Pattern BETWEEN=Pattern.compile("(?i)[, ]*(?:(?:the|is|falls|on|a|which) ?)*[, ]*");
    LocalDate date;
    /** A weekday alone, which can move to the following week. */
    boolean weekly,year;
    /** What is wrong, or null. */
    String problem;
    DayOfWeek said;
    int from,to;
    boolean stated;

    static int month(String name){return "janfebmaraprmayjunjulaugsepoctnovdec".indexOf(name.substring(0,3).toLowerCase(Locale.ROOT))/3+1;}
    static String name(LocalDate d){return d.getDayOfMonth()+" "+d.getMonth().getDisplayName(TextStyle.FULL,Locale.ENGLISH);}
    static String day(DayOfWeek d){return d.getDisplayName(TextStyle.FULL,Locale.ENGLISH);}
    /** The date in the text, or null when there is none. */
    static When find(String text,LocalDate today){
        When w=new When();
        Matcher day=WEEKDAY.matcher(text);
        boolean weekday=day.find();
        if(weekday) w.said=DayOfWeek.valueOf(day.group(1).toUpperCase(Locale.ROOT));
        Matcher m=FIRST.matcher(text);
        int number=0;String month=null,year=null;
        if(m.find()) {number=Integer.parseInt(m.group(1));month=m.group(2);year=m.group(3);}
        else {
            m=SECOND.matcher(text);
            while(m.find()) {
                // "may 10 people come" and "march 5 miles" are not dates.
                if(m.group(1).matches("(?i)may|march")&&m.group(3)==null&&!text.substring(0,m.start()).matches("(?is).*\\b(?:on|by|for|until|"+DAY+"),? $")) continue;
                number=Integer.parseInt(m.group(2));month=m.group(1);year=m.group(4);break;
            }
        }
        if(month==null) {
            m=NUMBER.matcher(text);
            while(m.find()) {
                boolean beside=weekday&&near(text,day.start(),day.end(),m.start(),m.end());
                boolean alone=text.substring(0,m.start()).matches("(?is).*\\b(?:on|by|until) $")&&text.substring(m.end()).matches("(?is)\\s*(?:$|[,.?!]|(?:at|by|in|to)\\b|\\d).*");
                if(beside||alone) {number=Integer.parseInt(m.group(1));break;}
            }
        }
        if(number<1||number>31) {
            if(!weekday) return null;
            w.date=today.with(TemporalAdjusters.nextOrSame(w.said));w.weekly=true;w.from=day.start();w.to=day.end();
            return w;
        }
        w.from=m.start();w.to=m.end();w.year=year!=null;
        if(month==null) {
            YearMonth at=YearMonth.from(today);
            while(number>at.lengthOfMonth()||at.atDay(number).isBefore(today)) at=at.plusMonths(1);
            w.date=at.atDay(number);
        } else {
            int index=month(month);
            YearMonth at=YearMonth.of(year==null?today.getYear():Integer.parseInt(year),index);
            if(year==null&&(at.isBefore(YearMonth.from(today))||number<=at.lengthOfMonth()&&at.atDay(number).isBefore(today))) at=at.plusYears(1);
            if(number>at.lengthOfMonth()) {
                w.problem=at.getMonth().getDisplayName(TextStyle.FULL,Locale.ENGLISH)+(index==2?" "+at.getYear():"")+" has only "+at.lengthOfMonth()+" days.";
                return w;
            }
            w.date=at.atDay(number);
        }
        if(weekday&&near(text,day.start(),day.end(),w.from,w.to)) {
            String gap=day.end()<=w.from?text.substring(day.end(),w.from):text.substring(w.to,day.start());
            w.stated=gap.matches("(?i).*\\b(?:is|falls|a)\\b.*");
            w.from=Math.min(w.from,day.start());w.to=Math.max(w.to,day.end());
            if(w.date.getDayOfWeek()!=w.said) w.problem=name(w.date)+(w.year?" "+w.date.getYear():"")+" is a "+day(w.date.getDayOfWeek())+", not a "+day(w.said)+".";
        }
        return w;
    }
    private static boolean near(String text,int a,int b,int c,int d){
        return b<=c?BETWEEN.matcher(text.substring(b,c)).matches():d<=a&&BETWEEN.matcher(text.substring(d,a)).matches();
    }
}
