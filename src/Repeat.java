package app.uprex.dobby;
import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.*;
/** How often a reminder comes back: "daily", "weekly:1,4", "monthly:31" (31 is the last day) or "yearly:12-25". */
final class Repeat {
    private static final String E="(?:every|each) ?",D="(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)",TH="(?:st|nd|rd|th)";
    private static Pattern p(String s){return Pattern.compile("(?iu)\\b(?:"+s+")\\b");}
    private static final Pattern OTHER=p(E+"(?:other|second|third|alternate|few|half|two|three|four|five|six) \\p{L}+|"+E+"\\d+ (?:days?|weeks?|months?|years?|hours?|minutes?|mins?)|fortnightly|"+E+"(?:fortnight|hour|minute)|hourly|bi-?weekly|(?:once|twice|\\d+ times) (?:a|per|every) (?:day|week|month)");
    private static final Pattern WEEKDAYS=p("(?:"+E+"|on )?week ?days|"+E+"week ?day|(?:"+E+")?monday (?:to|through) friday");
    private static final Pattern WEEKENDS=p("(?:"+E+"|on )?weekends|"+E+"weekend");
    private static final Pattern DAYS=p("(?:"+E+"|weekly on |"+E+"week on )"+D+"s?(?:(?:,? and |, ?| & )(?:"+E+"|on )?"+D+"s?)*|on "+D+"s(?:(?:,? and |, ?| & )(?:on )?"+D+"s?)*|(?:on )?"+D+" "+E+"week");
    private static final Pattern LAST=p("(?:on )?(?:the )?last day (?:of )?"+E+"month|"+E+"month(?:,? on)? the last day|(?:at )?(?:the )?end of "+E+"month|"+E+"month ?end");
    private static final Pattern YEAR=p("(?:"+E+"year,? (?:on )?|"+E+"|yearly on )(?:the )?(\\d{1,2})"+TH+"?(?: of)? "+When.MONTH+"|(?:"+E+"year,? (?:on )?|"+E+"|yearly on )"+When.MONTH+" (\\d{1,2})"+TH+"?|(?:on )?(?:the )?(\\d{1,2})"+TH+"?(?: of)? "+When.MONTH+" "+E+"year|(?:on )?"+When.MONTH+" (\\d{1,2})"+TH+"? "+E+"year");
    private static final Pattern MONTH=p("(?:on )?(?:the )?(\\d{1,2})"+TH+"?(?: day)?(?: of)? "+E+"month|(?:"+E+"month|monthly),? (?:on )?(?:the )?(\\d{1,2})"+TH+"?(?! ?[ap]\\.?m)|"+E+"(\\d{1,2})"+TH);
    private static final Pattern PLAIN=p(E+"(week|month|year)|(weekly|monthly|yearly|annually)");
    private static final Pattern DAILY=Pattern.compile("(?iu)\\b(?:"+E+"(?:single )?(?:day|morning|afternoon|evening|night)|daily)\\b|தினமும்|தினந்தோறும்");
    private static final Pattern[] ALL={WEEKDAYS,WEEKENDS,DAYS,LAST,YEAR,MONTH,PLAIN,DAILY};

    /** The rule in the text, or null when it happens once. Refuses patterns Dobby cannot keep. */
    static String rule(String text,LocalDate today){
        if(OTHER.matcher(text).find()) throw new IllegalArgumentException("I can repeat a reminder daily, on chosen weekdays, monthly or yearly, but not that way yet. Nothing was saved.");
        if(WEEKDAYS.matcher(text).find()) return "weekly:1,2,3,4,5";
        if(WEEKENDS.matcher(text).find()) return "weekly:6,7";
        Matcher m=DAYS.matcher(text);
        if(m.find()) {
            TreeSet<Integer> days=new TreeSet<>();
            Matcher d=Pattern.compile("(?i)"+D).matcher(m.group());
            while(d.find()) days.add(DayOfWeek.valueOf(d.group().toUpperCase(Locale.ROOT)).getValue());
            StringJoiner out=new StringJoiner(",");
            for(int i:days) out.add(String.valueOf(i));
            return "weekly:"+out;
        }
        if(LAST.matcher(text).find()) return "monthly:31";
        m=YEAR.matcher(text);
        if(m.find()) for(int i=1;i<8;i+=2) if(m.group(i)!=null) {
            boolean first=i==1||i==5;
            int day=number(m.group(first?i:i+1)),month=When.month(m.group(first?i+1:i));
            if(day<1||day>Month.of(month).maxLength()) throw new IllegalArgumentException("Please check the date.");
            return "yearly:"+month+"-"+day;
        }
        m=MONTH.matcher(text);
        if(m.find()) {
            int day=number(m.group(1)!=null?m.group(1):m.group(2)!=null?m.group(2):m.group(3));
            if(day<1||day>31) throw new IllegalArgumentException("Please check the date.");
            return "monthly:"+day;
        }
        m=PLAIN.matcher(text);
        if(m.find()) {
            String s=m.group().toLowerCase(Locale.ROOT);
            return s.contains("week")?"weekly:"+today.getDayOfWeek().getValue():s.contains("month")?"monthly:"+today.getDayOfMonth():"yearly:"+today.getMonthValue()+"-"+today.getDayOfMonth();
        }
        return DAILY.matcher(text).find()?"daily":null;
    }
    private static int number(String s){return Integer.parseInt(s);}
    static String strip(String text){
        for(Pattern p:ALL) text=p.matcher(text).replaceAll(" ");
        return text.replaceAll("\\s+([,.])","$1").replaceAll("\\s+"," ").replaceAll("^[, ]+|[, ]+$","");
    }
    /** The first matching day on or after this one. */
    static LocalDate from(String rule,LocalDate day){
        String[] p=rule.split(":");
        if(p[0].equals("weekly")) {
            Set<String> days=new HashSet<>(Arrays.asList(p[1].split(",")));
            while(!days.contains(String.valueOf(day.getDayOfWeek().getValue()))) day=day.plusDays(1);
        } else if(p[0].equals("monthly")) {
            int want=number(p[1]);
            LocalDate at=day.withDayOfMonth(Math.min(want,day.lengthOfMonth()));
            if(at.isBefore(day)) {at=day.with(TemporalAdjusters.firstDayOfNextMonth());at=at.withDayOfMonth(Math.min(want,at.lengthOfMonth()));}
            day=at;
        } else if(p[0].equals("yearly")) {
            String[] d=p[1].split("-");
            for(int y=day.getYear();;y++) {
                YearMonth m=YearMonth.of(y,number(d[0]));
                LocalDate at=m.atDay(Math.min(number(d[1]),m.lengthOfMonth()));
                if(!at.isBefore(day)) return at;
            }
        }
        return day;
    }
    /** The next time after now. */
    static ZonedDateTime next(String rule,LocalTime time,ZonedDateTime now){
        LocalDate day=from(rule,now.toLocalDate());
        ZonedDateTime at=day.atTime(time).atZone(now.getZone());
        return at.isAfter(now)?at:from(rule,day.plusDays(1)).atTime(time).atZone(now.getZone());
    }
    static String words(String rule){
        String[] p=rule.split(":");
        if(p[0].equals("weekly")) {
            if(p[1].equals("1,2,3,4,5")) return "Every weekday";
            if(p[1].equals("6,7")) return "Every weekend";
            List<String> out=new ArrayList<>();
            for(String d:p[1].split(",")) out.add(When.day(DayOfWeek.of(number(d))));
            return "Every "+(out.size()==1?out.get(0):String.join(", ",out.subList(0,out.size()-1))+" and "+out.get(out.size()-1));
        }
        if(p[0].equals("monthly")) {
            int n=number(p[1]);
            return n==31?"Last day of every month":"Every month on the "+n+(n>10&&n<14?"th":n%10==1?"st":n%10==2?"nd":n%10==3?"rd":"th");
        }
        if(p[0].equals("yearly")) return "Every year on "+When.name(LocalDate.of(2024,number(p[1].split("-")[0]),number(p[1].split("-")[1])));
        return "Daily";
    }
}
