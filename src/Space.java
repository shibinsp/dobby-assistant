package app.uprex.dobby;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.regex.*;
/** A small screen the user asks for: a goal, tracker, list, countdown or puzzle. */
final class Space {
    static final class Item {String text;boolean done;Item(String t,boolean d){text=t;done=d;}}
    String id="",kind="",title="",unit="";
    double target;
    LocalDate date;
    boolean pinned;
    final List<Item> items=new ArrayList<>();
    final TreeMap<String,Double> log=new TreeMap<>();

    private static Matcher match(String pattern,String text){Matcher m=Pattern.compile("(?iu)^(?:please |can you |could you )*"+pattern+"[.! ]*$").matcher(text.trim());return m.matches()?m:null;}
    private static String cap(String s){s=s.trim().replaceAll("[,:. ]+$","");return s.isEmpty()?s:s.substring(0,1).toUpperCase(Locale.ROOT)+s.substring(1);}

    /** Returns the space being asked for, or null. A goal comes back without steps. */
    static Space parse(String text,LocalDate today){
        Space s=new Space();
        Matcher m=match("(?:make|start|set|create)?(?: a)? ?count ?down (?:to|for|until) (.+?),? (?:on|at|is|by) (.+?)",text);
        if(m!=null) {
            s.date=day(m.group(2),today);
            if(s.date==null) return null;
            s.kind="countdown";s.title=cap(m.group(1).replaceFirst("(?i)^my ",""));
            return s;
        }
        m=match("(?:track|start tracking|(?:create|make|add|start) (?:a |an |my )?(?:.{0,20} )?tracker for) (?:my )?(.+?)",text);
        if(m!=null && !m.group(1).matches("(?i).*\\b(?:order|parcel|package|price|prices|flight|shipment|delivery|refund)\\b.*")) {
            String rest=m.group(1);
            Matcher goal=Pattern.compile("(?iu)[, ]*(?:with )?(?:a |my )?(?:goal|target)?(?: of| is)? ?\\b(\\d+(?:\\.\\d+)?) ?([a-z]+)?(?: (?:a|per|each|every) day| daily)?").matcher(rest);
            if(goal.find()) {
                s.target=Double.parseDouble(goal.group(1));
                if(goal.group(2)!=null&&!goal.group(2).matches("(?i)a|per|each|every|daily")) s.unit=goal.group(2).toLowerCase(Locale.ROOT);
                rest=(rest.substring(0,goal.start())+" "+rest.substring(goal.end())).trim();
            }
            rest=rest.replaceAll("(?i)\\b(?:daily|every day|a day|per day)\\b","").trim();
            if(rest.isEmpty()) rest=s.unit;
            if(rest.isEmpty()) return null;
            s.kind="tracker";s.title=cap(rest);
            return s;
        }
        m=match("(?:create|make|start|add|new) (?:me )?(?:a |an |my )?(?:new )?((?!to[- ]?do\\b).{0,30}? ?|to[- ]?do )(?:check)?list(?: (?:called|named) (.+?))?(?:(?: with|:| of| for) (.+?))?",text);
        if(m!=null) {
            s.kind="list";
            String name=m.group(2)!=null?m.group(2):m.group(1).trim().isEmpty()?"My list":m.group(1).trim()+" list";
            s.title=cap(name);
            if(m.group(3)!=null) for(String part:m.group(3).split("(?i)\\s*,\\s*(?:and )?|\\s+and\\s+")) if(!part.trim().isEmpty()) s.items.add(new Item(cap(part),false));
            return s;
        }
        m=match("(?:give me |create |make |start |play )(?:a |the |today['’]?s )?(?:new |daily |number )*(?:puzzle|brain game|game)",text);
        if(m!=null) {s.kind="puzzle";s.title="Daily number puzzle";return s;}
        m=match("(?:help me (?:to )?plan|plan|(?:make|create|give me) (?:a |an )?plan (?:for|to)|my goal is(?: to)?|set (?:a |my )?goal(?: to| of|:)?|help me (?:to )?achieve) (.{3,120})",text);
        if(m!=null) {s.kind="goal";s.title=cap(m.group(1).replaceFirst("(?i)^(?:a|my|for|to) ",""));return s;}
        return null;
    }
    static LocalDate day(String text,LocalDate today){
        String t=text.toLowerCase(Locale.ROOT).replaceAll("(\\d)(?:st|nd|rd|th)\\b","$1").replaceAll("[,.]"," ").replaceAll("\\bof\\b|\\bthe\\b"," ").replaceAll("\\s+"," ").trim();
        try {
            if(t.equals("tomorrow")) return today.plusDays(1);
            Matcher m=Pattern.compile("(\\d{4})-(\\d{1,2})-(\\d{1,2})").matcher(t);
            if(m.matches()) return LocalDate.of(Integer.parseInt(m.group(1)),Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3)));
            int d,mo,y=0;
            m=Pattern.compile("(\\d{1,2})[/-](\\d{1,2})(?:[/-](\\d{4}))?").matcher(t);
            if(m.matches()) {d=Integer.parseInt(m.group(1));mo=Integer.parseInt(m.group(2));if(m.group(3)!=null)y=Integer.parseInt(m.group(3));}
            else {
                m=Pattern.compile("(?:(\\d{1,2}) ([a-z]{3,9})|([a-z]{3,9}) (\\d{1,2}))(?: (\\d{4}))?").matcher(t);
                if(!m.matches()) return null;
                d=Integer.parseInt(m.group(1)!=null?m.group(1):m.group(4));
                mo="janfebmaraprmayjunjulaugsepoctnovdec".indexOf((m.group(2)!=null?m.group(2):m.group(3)).substring(0,3));
                if(mo<0||mo%3!=0) return null;
                mo=mo/3+1;
                if(m.group(5)!=null)y=Integer.parseInt(m.group(5));
            }
            LocalDate when=LocalDate.of(y==0?today.getYear():y,mo,d);
            return y==0&&when.isBefore(today)?when.plusYears(1):when;
        } catch(DateTimeException e) {return null;}
    }
    /** Turns a model's answer into short steps, or returns a plain default. */
    static List<String> steps(String answer){
        List<String> out=new ArrayList<>();
        for(String line:answer.split("\n")) {
            String s=line.replaceFirst("^\\s*(?:[-*•]|\\d+[.)]|Step \\d+:?)\\s*","").replace("**","").trim();
            if(s.length()<4||s.length()>140||s.endsWith(":")) continue;
            out.add(cap(s));
            if(out.size()==7) break;
        }
        return out.size()>=3?out:new ArrayList<>(Arrays.asList("Write down what finished looks like","List what you need","Do the first small part","Check progress and adjust","Finish and review"));
    }
    /** Finds the space a phrase such as "shopping list" or "water" refers to. */
    static Space named(List<Space> all,String kind,String words){
        String w=words.toLowerCase(Locale.ROOT);
        for(Space s:all) if(s.kind.equals(kind)) {
            if(!s.unit.isEmpty()&&w.contains(s.unit.replaceFirst("s$",""))) return s;
            for(String part:s.title.toLowerCase(Locale.ROOT).split("\\W+")) if(part.length()>2&&!part.equals("list")&&w.contains(part)) return s;
        }
        return null;
    }
    double today(LocalDate day){Double v=log.get(day.toString());return v==null?0:v;}
    void add(LocalDate day,double amount){
        double v=Math.max(0,today(day)+amount);
        if(v==0) log.remove(day.toString()); else log.put(day.toString(),v);
        while(log.size()>400) log.pollFirstEntry();
    }
    /** Days in a row with an entry, or with the target met when there is one. */
    int streak(LocalDate day){
        int n=0;
        LocalDate d=met(day)?day:day.minusDays(1);
        while(met(d)) {n++;d=d.minusDays(1);}
        return n;
    }
    private boolean met(LocalDate d){double v=today(d);return v>0&&v>=target;}
    static String amount(double v){return v==Math.rint(v)?String.valueOf((long)v):String.valueOf(v);}
    int done(){int n=0;for(Item i:items)if(i.done)n++;return n;}
    String brief(LocalDate day){
        switch(kind){
            case "tracker":{int s=streak(day);return amount(today(day))+(target>0?" of "+amount(target):"")+(unit.isEmpty()?"":" "+unit)+" today"+(s>1?"  ·  "+s+" days in a row":"");}
            case "countdown":{long n=ChronoUnit.DAYS.between(day,date);return n==0?"Today":n>0?n+(n==1?" day":" days")+" to go":-n+(n==-1?" day":" days")+" ago";}
            case "puzzle":return "A new one every day";
            default:return items.isEmpty()?"Empty":done()+" of "+items.size()+" done";
        }
    }
    /** The same puzzle all day: five terms of a pattern; the next term is the answer. */
    static int[] puzzle(LocalDate day){
        Random r=new Random(day.toEpochDay()*7919);
        int[] n=new int[6];
        int kind=r.nextInt(3),a=2+r.nextInt(9),b=2+r.nextInt(8);
        for(int i=0;i<6;i++) n[i]=kind==0?a+b*i:kind==1?a+b*i*(i+1)/2:i==0?a:n[i-1]*2+(b-5);
        return n;
    }
}
