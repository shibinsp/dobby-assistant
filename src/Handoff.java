package app.uprex.dobby;
import java.util.*;
import java.util.regex.*;
/** Prepares something in another app or website. Nothing opens until the user taps, and they finish it there. */
final class Handoff {
    final String label,uri;
    String note;
    String text="";
    boolean used;
    /** Other places that can do the same thing, and the kind of choice this is. */
    Handoff[] others={};
    String kind="";
    private Handoff or(String k,Handoff... more){kind=k;others=more;return this;}
    private static Handoff shop(String name,String address,String what,String note){return new Handoff("Open "+name,address+encode(what),name+" can show “"+what+"”."+note);}
    /** All the choices, with the one used last time first. */
    List<Handoff> choices(String favourite){
        List<Handoff> all=new ArrayList<>();
        all.add(this);all.addAll(Arrays.asList(others));
        all.sort((x,y)->Boolean.compare(y.label.equals(favourite),x.label.equals(favourite)));
        return all;
    }
    Handoff(String l,String u,String n){label=l;uri=u;note=n;}

    /** Name, search address (or home page when there is no reliable search link), and what it is for. */
    private static final String[][] SITES={
        {"swiggy","Swiggy","https://www.swiggy.com/search?query="},{"zomato","Zomato","https://www.zomato.com/"},
        {"blinkit","Blinkit","https://blinkit.com/s/?q="},{"big ?basket","BigBasket","https://www.bigbasket.com/ps/?q="},
        {"zepto","Zepto","https://www.zeptonow.com/"},{"dineout","Dineout","https://www.swiggy.com/dineout"},{"district","District","https://www.district.in/"},
        {"book ?my ?show","BookMyShow","https://in.bookmyshow.com/"},{"make ?my ?trip","MakeMyTrip","https://www.makemytrip.com/"},
        {"ixigo","ixigo","https://www.ixigo.com/"},{"paytm travel","Paytm Travel","https://tickets.paytm.com/"},{"irctc","IRCTC","https://www.irctc.co.in/"},
        {"urban ?company","Urban Company","https://www.urbancompany.com/"},{"uber","Uber","https://m.uber.com/"},{"ola","Ola","https://book.olacabs.com/"},
        {"practo","Practo","https://www.practo.com/"},{"cult(?:\\.| )?fit","cult.fit","https://www.cult.fit/"},{"woohoo","Woohoo","https://www.woohoo.in/"},
        {"amazon","Amazon","https://www.amazon.in/s?k="},{"flipkart","Flipkart","https://www.flipkart.com/search?q="},{"myntra","Myntra","https://www.myntra.com/"},
        {"youtube","YouTube","https://www.youtube.com/results?search_query="},{"instagram","Instagram","https://www.instagram.com/"},{"gmail","Gmail","https://mail.google.com/"}};
    static String encode(String s){
        try {return java.net.URLEncoder.encode(s,"UTF-8");} catch(java.io.UnsupportedEncodingException e) {throw new IllegalStateException(e);}
    }
    static Handoff web(String q){return new Handoff("Search the web","https://www.google.com/search?q="+encode(q),"I can open a web search for “"+q+"”.");}

    static Handoff parse(String raw){
        String text=raw.trim().replaceFirst("(?iu)^(?:(?:please|can you|could you|will you|i want to|i want you to|i['’]d like to|help me(?: to)?)[\\s,]+)+","").replaceAll("[.!? ]+$","");
        String q=text.toLowerCase(Locale.ROOT);
        Matcher m;
        if(q.startsWith("remind ")) return null;
        m=Pattern.compile("(?i)^(?:call|dial|phone) (\\+?[\\d][\\d \\-]{5,16})$").matcher(text);
        if(m.matches()) {String n=m.group(1).replaceAll("[ \\-]","");return new Handoff("Open dialler","tel:"+n,"Ready to call "+n+". You press the call button.");}
        m=Pattern.compile("(?i)^(?:navigate|directions?|take me|show me the way|route)(?: me)? to (.+)$").matcher(text);
        if(m.matches()) return new Handoff("Open Maps","geo:0,0?q="+encode(m.group(1)),"Here’s "+m.group(1)+" in Maps.");
        m=Pattern.compile("(?i)^(?:find|show|show me|search for|search|where (?:is|are)|any|are there(?: any)?)? ?(?:me )?(?:the |a |an )?(.+?) (?:near ?by|near me|around me|close to me)$").matcher(text);
        if(m.matches()) return new Handoff("Open Maps","geo:0,0?q="+encode(m.group(1)),"Maps can show "+m.group(1)+" near you.");
        if(!q.matches("^(?:open|order|buy|book|find|search|shop|get|play|watch|compare|look|reserve|check|send|browse|show|schedule|google)\\b.*")) return null;
        for(String[] site:SITES) {
            Matcher at=Pattern.compile("(?i)\\b"+site[0]+"\\b").matcher(text);
            if(!at.find()) continue;
            String what=text.replaceAll("(?i)\\s*\\b(?:on|from|in|using|via|with|at)?\\s*\\b"+site[0]+"\\b"," ")
                .replaceFirst("(?i)^\\s*(?:open|order|buy|book|find|search(?: for)?|shop(?: for)?|get|play|watch|compare|look(?: for)?|reserve|check|browse|show)(?: me)?\\b\\s*(?:for |a |an |the |some )*","").replaceFirst("(?i)^\\s*for ","").trim();
            boolean search=site[2].endsWith("=")&&!what.isEmpty();
            return new Handoff("Open "+site[1],search?site[2]+encode(what):site[2].endsWith("=")?site[2].replaceFirst("^(https://[^/]+/).*$","$1"):site[2],
                (search?site[1]+" can show “"+what+"”.":"I can open "+site[1]+(what.isEmpty()?".":" for “"+what+"”. You search there."))+" You check the details and pay there.");
        }
        m=Pattern.compile("(?i)^(?:google|search|look up)(?: (?:the )?(?:web|internet|google|online))(?: for)? (.+)$|^google (.+)$").matcher(text);
        if(m.matches()) return web(m.group(1)!=null?m.group(1):m.group(2));
        if(q.matches("^(?:book|get|find|order)\\b.*\\b(?:cab|taxi|auto|ride)\\b.*")) return new Handoff("Open Uber","https://m.uber.com/","Compare the fares, then confirm the ride in the app you choose.").or("ride",new Handoff("Open Ola","https://book.olacabs.com/","Ola"));
        if(q.matches("^(?:book|find|get)\\b.*\\b(?:movie|concert|show|event)s?\\b.*")) return new Handoff("Open BookMyShow","https://in.bookmyshow.com/","I can open BookMyShow. You choose the seats and pay there.");
        m=Pattern.compile("(?i)^(?:order|buy|get)(?: me)? (?:some |a |an )?(.*\\b(?:groceries|grocery|milk|eggs?|bread|rice|dal|atta|vegetables?|fruits?|onions?|tomato(?:es)?|potato(?:es)?|sugar|oil|ghee|curd|paneer|snacks|soap|detergent)\\b.*)$").matcher(text);
        if(m.matches()&&!q.contains("restaurant")) return shop("Blinkit","https://blinkit.com/s/?q=",m.group(1)," Compare prices, then check the order and pay there.").or("grocery",shop("BigBasket","https://www.bigbasket.com/ps/?q=",m.group(1),""),shop("Amazon","https://www.amazon.in/s?k=",m.group(1),""));
        if(q.matches("^(?:book|find|compare|get|search)\\b.*\\b(?:flights?|hotels?)\\b.*")) {
            Handoff trip=web(text.replaceFirst("(?i)^(?:book|find|get|search(?: for)?|compare)(?: me)? (?:a |an |the |some )?",""));
            return new Handoff(trip.label,trip.uri,"Compare prices in a web search or a travel site. You choose and pay there.").or("travel",new Handoff("Open MakeMyTrip","https://www.makemytrip.com/","MakeMyTrip"),new Handoff("Open ixigo","https://www.ixigo.com/","ixigo"));
        }
        if(q.matches("^(?:book|find|compare|get|search)\\b.*\\b(?:flights?|hotels?|trains?|bus|buses|trip|tickets?)\\b.*")) return web(text.replaceFirst("(?i)^(?:book|find|get|search(?: for)?|compare)(?: me)? (?:a |an |the |some )?",""));
        if(q.matches("^(?:book|reserve|find)\\b.*\\b(?:table|restaurant|dinner|lunch)\\b.*")) return new Handoff("Open Maps","geo:0,0?q="+encode("restaurants"),"Maps can show restaurants near you. You reserve the table there.");
        m=Pattern.compile("(?i)^order (?:me )?(?:a |an |some )?(.+)$").matcher(text);
        if(m.matches()) return shop("Swiggy","https://www.swiggy.com/search?query=",m.group(1)," Zomato is another choice; you search there. You check the order and pay in the app.").or("food",new Handoff("Open Zomato","https://www.zomato.com/","Zomato"));
        m=Pattern.compile("(?i)^(?:buy|shop for|find (?:a )?(?:gift|present)) (?:me )?(?:a |an |some )?(.+)$").matcher(text);
        if(m.matches()) return shop("Amazon","https://www.amazon.in/s?k=",m.group(1)," Compare it on Flipkart too. You choose and pay there.").or("shop",shop("Flipkart","https://www.flipkart.com/search?q=",m.group(1),""));
        return null;
    }
    /** {recipient, subject matter} for an email request, or null. */
    static String[] email(String raw){
        Matcher m=Pattern.compile("(?i)^(?:please |can you |could you )*(?:write|draft|send|compose|prepare) (?:an? )?(?:e-?mail|mail)(?: to ([^,]+?))? (?:about|saying|that|to say|asking|regarding|for|:) ?(.+)$").matcher(raw.trim());
        if(m.matches()) return new String[]{m.group(1)==null?"":m.group(1).trim(),m.group(2).replaceAll("[ .]+$","")};
        m=Pattern.compile("(?i)^(?:please |can you |could you )*(?:help me )?(?:write|draft|prepare|get|request|ask for|claim) (?:me )?(?:a |my )?refund(?: (?:request|email|message|letter))?(?: (?:from|to|for|about) (.+))?$").matcher(raw.trim());
        return m.matches()?new String[]{"","requesting a refund"+(m.group(1)==null?"":" for "+m.group(1).replaceAll("[ .]+$",""))}:null;
    }
    static String message(String raw){
        Matcher m=Pattern.compile("(?i)^(?:please |can you |could you )*(?:send|write|share) (?:an? )?(?:whats ?app|text|sms|message)(?: message)?(?: to [^,]+?)? (?:saying|that|:) ?(.+)$").matcher(raw.trim());
        if(m.matches()) return m.group(1).trim();
        m=Pattern.compile("(?i)^(?:please |can you |could you )*(?:send|message|whats ?app|text) (?!me\\b|an? |the )([\\p{L} ]{2,30}?) (?:saying|that|to say|:) ?(.+)$").matcher(raw.trim());
        return m.matches()?m.group(2).trim():null;
    }
    /** The event title when the user wants something put in their calendar. */
    static String event(String raw){
        Matcher m=Pattern.compile("(?i)^(?:please |can you |could you )*(?:add|put|schedule|create|book) (?:an? |the )?(.+?) (?:to|on|in) (?:my |the )?calendar\\b ?(.*)$").matcher(raw.trim());
        return m.matches()?(m.group(1)+" "+m.group(2)).trim():null;
    }
    /** Removes the time words so they do not end up in the event title. */
    static String subject(String event){
        String s=event.replaceAll("(?iu)\\b"+Memory.DATED+"(?!\\p{L})"," ").replaceAll("(?iu)\\b(?:at |by )?\\d{1,2}(?:[:.]\\d\\d)?\\s*(?:[ap]\\.?m\\.?)?(?=\\s|$)|\\b(?:today|tomorrow|tonight)\\b|\\bfor(?=\\s*$)"," ").replaceAll("\\s+"," ").trim();
        return s.isEmpty()?"Event":s.substring(0,1).toUpperCase(Locale.ROOT)+s.substring(1);
    }
}
