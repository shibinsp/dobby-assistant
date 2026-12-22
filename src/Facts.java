package app.uprex.dobby;
import android.content.SharedPreferences;
import java.util.*;
import java.util.regex.*;
import org.json.*;
/** Things the user has said about themselves. Kept on this phone, listed in Settings, and never taken from private chats. */
final class Facts {
    private static final Pattern ABOUT=Pattern.compile("(?iu)^(?:(?:please )?(?:remember|note)(?: that)? )?((?:i am|i['’]?m|i live|i work|i study|i run|i own|i like|i love|i prefer|i hate|i dislike|i enjoy|i speak|i drive|i have|i can['’]?t eat|i don['’]?t (?:eat|drink|like)|i never eat|i usually|i always|my [\\p{L}'’ ]{2,40} (?:is|are)) .{2,120})$");
    /** Passing states, plans and unfinished talk are not facts about a person. */
    private static final Pattern PASSING=Pattern.compile("(?iu)^(?:i am|i['’]?m) (?:not |so |very |just |still |also |a bit |really |feeling )*(?:here|back|home|ok|okay|fine|good|great|well|sure|sorry|ready|done|late|tired|hungry|thirsty|busy|bored|sad|happy|sick|ill|free|lost|confused|at|in a|on|about|afraid|glad|asking|\\p{L}+ing)\\b.*|^i have (?:to|a (?:question|meeting|call|problem|doubt)|no idea|been|\\p{L}+ed)\\b.*|^my (?:question|problem|phone|order|screen|tasks?|notifications?|meeting)\\b.*|^i (?:like|love) (?:it|that|this|you)\\b.*|.*\\b(?:today|tomorrow|tonight|right now|at the moment)\\b.*|.*\\?$");
    private static final Pattern SECRET=Pattern.compile("(?iu).*(?:\\b(?:password|passcode|pin|otp|cvv|card|account|aadhaar|aadhar|pan|passport|licen[cs]e|ssn|secret|token|key|login)\\b|(?:\\d[ -]?){6,}).*");
    static String find(String raw){
        String text=raw.trim().replaceAll("[.! ]+$","");
        Matcher m=ABOUT.matcher(text);
        if(!m.matches()||SECRET.matcher(text).matches()||PASSING.matcher(m.group(1)).matches()) return null;
        String s=m.group(1).trim();
        return s.substring(0,1).toUpperCase(Locale.ROOT)+s.substring(1);
    }
    static synchronized List<String> all(SharedPreferences s){
        List<String> out=new ArrayList<>();
        try {JSONArray rows=new JSONArray(s.getString("facts","[]"));for(int i=0;i<rows.length();i++) out.add(rows.getString(i));}
        catch(JSONException e) {android.util.Log.w("Dobby","Saved facts could not be read");}
        return out;
    }
    static synchronized void save(SharedPreferences s,List<String> facts){s.edit().putString("facts",new JSONArray(facts).toString()).commit();}
    /** "My X is Y" replaces an earlier "My X is Z". */
    static List<String> with(List<String> old,String fact){
        List<String> out=new ArrayList<>(old);
        Matcher m=Pattern.compile("(?iu)^(my .+? (?:is|are)) .*").matcher(fact);
        String start=m.matches()?m.group(1).toLowerCase(Locale.ROOT)+" ":null;
        out.removeIf(f->f.equalsIgnoreCase(fact)||start!=null&&f.toLowerCase(Locale.ROOT).startsWith(start));
        out.add(fact);
        while(out.size()>100) out.remove(0);
        return out;
    }
    private static Set<String> words(String s){
        Set<String> out=new HashSet<>();
        for(String w:s.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) if(w.length()>2&&!w.matches("the|and|for|that|what|you|have|with|about|who|does|are|was")) out.add(w.length()>4?w.replaceAll("(?:ing|s)$",""):w);
        return out;
    }
    static int overlap(String a,String b){Set<String> x=words(a);x.retainAll(words(b));return x.size();}
    /** Facts that share words with the question first, then the newest, within a small space. */
    static String relevant(List<String> facts,String question){
        List<String> order=new ArrayList<>(facts);
        Collections.reverse(order);
        order.sort((x,y)->overlap(y,question)-overlap(x,question));
        StringBuilder out=new StringBuilder();
        for(String f:order) {if(out.length()+f.length()>600) break;out.append(f).append(". ");}
        return out.toString().trim();
    }
    /** Removes the closest fact and returns it, or null when nothing is close. */
    static String closest(List<String> facts,String words){
        String best=null;int score=0;
        for(String f:facts) {int n=overlap(f,words);if(n>score) {score=n;best=f;}}
        return best;
    }
    /** Handles statements and questions about what Dobby knows. Returns null for anything else. */
    static String handle(SharedPreferences s,String raw,boolean hidden){
        String text=raw.trim(),q=text.toLowerCase(Locale.ROOT).replaceAll("[?.! ]+$","");
        List<String> facts=all(s);
        if(q.matches("(?:tell me )?what (?:do|did) you (?:know|learn|learned|learnt)(?: so far)? about me|what have you learn(?:ed|t) about me")) {
            String told=Memory.profile(s.getString("name",""),s.getString("about",""));
            if(facts.isEmpty()&&told.isEmpty()) return "Nothing yet. Tell me something like “I’m vegetarian” or “My sister is Priya”.";
            StringBuilder out=new StringBuilder("Here’s what I know about you:");
            if(!s.getString("name","").isEmpty()) out.append("\n• Your name is ").append(s.getString("name",""));
            if(!s.getString("about","").isEmpty()) out.append("\n• ").append(s.getString("about",""));
            for(String f:facts) out.append("\n• ").append(f);
            return out+"\nYou can say “forget that…” or change this in Settings.";
        }
        Matcher forget=Pattern.compile("(?iu)^(?:please )?forget (?:that |about |what i said about )?(.{3,120}?)[.! ]*$").matcher(text);
        if(forget.matches()) {
            if(forget.group(1).matches("(?iu)everything.*|all.*|it|me")) return "To clear everything I know about you, open Settings, then About you & memory.";
            String gone=closest(facts,forget.group(1));
            if(gone==null) return "I don’t have anything like that saved about you.";
            facts.remove(gone);save(s,facts);
            return "Forgotten: "+gone+".";
        }
        String fact=s.getBoolean("learn",true)&&!hidden?find(text):null;
        if(fact==null) return null;
        List<String> next=with(facts,fact);
        save(s,next);
        for(String old:facts) if(old.toLowerCase(Locale.ROOT).startsWith("my ")&&!next.contains(old)&&!old.equalsIgnoreCase(fact)&&fact.toLowerCase(Locale.ROOT).startsWith("my "))
            return "Earlier you told me “"+old+"”. I’ve changed it to “"+fact+"”.";
        return "Got it, I’ll remember that. "+fact+".";
    }
}
