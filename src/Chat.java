package app.uprex.dobby;
import android.content.Context;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.Pattern;
/** The current conversation, shared by voice and typing. Private chats are never saved. */
final class Chat {
    static final class Turn {
        final boolean user;final String text;final long at;
        final Work.Job job;
        final Handoff action;
        Turn(boolean u,String t){this(u,t,null);}
        Turn(boolean u,String t,Work.Job j){this(u,t,j,null,System.currentTimeMillis());}
        Turn(boolean u,String t,Work.Job j,Handoff h,long when){user=u;text=t;job=j;action=h;at=when;}
    }
    static final Pattern CALL=Pattern.compile("(?iu)^\\s*(?:hi|hey|hello|ok|okay)?[\\s,]*(?:dobb?(?:y|ie|i|ey)|doob[yi]|doobie|dhobi|dolby)\\b[\\s,.!?]*");
    static final Pattern BYE=Pattern.compile("(?iu)^\\s*(?:(?:ok|okay)[\\s,]+)?(?:stop(?: listening| talking)?|bye(?:[\\s-]?bye)?|goodbye|that['’]?s all|that is all|nothing(?: else)?|no,? thanks?(?: you)?|thank you|thanks|போதும்|நன்றி)(?:[\\s,]+dobby)?[\\s.!]*$");
    private static final List<Turn> turns=new ArrayList<>();
    static volatile int revision;
    private static int generation;
    static volatile String id="";
    static volatile boolean hidden;
    private static boolean resumed;
    /** Goal that could not start because the Mac was away. */
    static volatile String postponed="";
    static final Pattern DO=Pattern.compile("(?iu)^(?:(?:please|can you|could you|will you|i want you to|i need you to|dobby)[\\s,]+)*(?:create|make|write|prepare|build|generate|draft|design|analy[sz]e|research|compare|compile|calculate|summari[sz]e|review|read|convert|organi[sz]e|work on|find|search)\\b.+");
    static final Pattern FILE=Pattern.compile("(?iu)\\b(?:files?|slides?|deck|presentation|charts?|graph|website|web ?page|reports?|spreadsheet|documents?|csv|xlsx|pdf|folder|project|research|sales data)\\b|\\.(?:md|txt|csv|html|svg|xlsx|docx|pdf)\\b");
    /** Repairs request openings that speech recognition often gets wrong, such as "creator slide deck". */
    static String repair(String text){
        String polite="(?iu)^((?:(?:please|can you|could you|will you|dobby)[\\s,]+)*)";
        return text.replaceFirst(polite+"(?:creator|created? are|created a|crate a)\\s+(?!of\\b|is\\b|was\\b)","$1create a ")
            .replaceFirst(polite+"(?:right|ride|rite)\\s+(a|an|me|the)\\s+(?=.*\\b(?:report|update|summary|email|letter|note|document|file|plan|proposal)\\b)","$1write $2 ");
    }
    static boolean task(String text){return DO.matcher(text).matches() && !text.toLowerCase(Locale.ROOT).matches(".*\\b(?:remind|reminder|alarm|my tasks|(?:last|previous|recent|latest) (?:meeting|conversation|discussion|chat|call))\\b.*");}
    static synchronized void add(boolean user,String text){put(new Turn(user,text));}
    private static void put(Turn turn){
        turns.add(turn);
        if(turns.size()>60) turns.remove(0);
        revision++;
        keep();
    }
    /** Saves the chat, unless it is private. */
    static synchronized void keep(){
        if(hidden||turns.isEmpty()) return;
        if(id.isEmpty()) id=String.valueOf(System.currentTimeMillis());
        Chats.save(id,new ArrayList<>(turns));
    }
    static synchronized int current(){return generation;}
    /** Adds a reply only if its chat is still open. */
    static synchronized void answer(int chat,String text,Work.Job job){if(chat==generation) put(new Turn(false,text,job));}
    static synchronized void offer(int chat,Handoff h){if(chat==generation) put(new Turn(false,h.note,null,h,System.currentTimeMillis()));}
    static synchronized List<Turn> all(){return new ArrayList<>(turns);}
    static synchronized void clear(){turns.clear();postponed="";id="";hidden=false;resumed=false;generation++;revision++;}
    static synchronized void secret(){clear();hidden=true;}
    static synchronized void open(String chat){
        List<Turn> saved=Chats.load(chat);
        clear();
        turns.addAll(saved);id=chat;resumed=true;
    }
    /** Recent turns for the model, newest kept when space is short. */
    static synchronized String context(long now){
        String text="";
        for(int i=turns.size()-1;i>=0 && i>=turns.size()-8;i--){
            Turn t=turns.get(i);
            if(!resumed && now-t.at>600000) break;
            String said=t.job!=null&&!t.job.answer.isEmpty()?t.job.answer:t.text;
            String line=(t.user?"User: ":"Dobby: ")+(said.length()>300?said.substring(0,300):said)+"\n";
            if(text.length()+line.length()>1500) break;
            text=line+text;
        }
        return text;
    }
    static String strip(String text){return CALL.matcher(text).replaceFirst("").trim();}
    static boolean greeting(String text){return strip(text).matches("(?iu)(?:(?:hi|hey|hello|வணக்கம்)[\\s,.!?]*)?");}
    /** Stricter than strip: ordinary speech that only mentions Dobby does not count. */
    static boolean called(String text){return text.matches("(?iu)^\\s*(?:hi|hey|hello)\\b.*") && CALL.matcher(text).find();}
    static boolean ends(String text){return BYE.matcher(text).matches();}

    /** Something to finish in another app, or null. */
    private static Handoff offer(Assistant ai,String text) throws Exception {
        String event=Handoff.event(text),message=Handoff.message(text);
        String[] email=Handoff.email(text);
        if(event!=null) {
            Handoff h=new Handoff("Review in Calendar","dobby:event","I’ve filled in “"+Handoff.subject(event)+"”. Check the time, then save it in your calendar.");
            h.text=event;return h;
        }
        if(message!=null) {
            boolean direct=text.matches("(?iu).*\\bwhats ?app\\b.*");
            Handoff h=new Handoff(direct?"Choose the person":"Choose app and person",direct?"dobby:share:com.whatsapp":"dobby:share","Your message is ready:\n"+message);h.text=message;return h;
        }
        if(email!=null) {
            String body=ai.ask("Write a short, polite email body of 3 to 5 sentences about: "+email[1]+(email[0].isEmpty()||email[0].contains("@")?"":"\nIt is for "+email[0]+".")+"\nDo not invent names, dates, order numbers or amounts. Write [detail] where one is needed. No subject line.",220);
            Handoff h=new Handoff("Review in email","mailto:"+(email[0].contains("@")?email[0]:"")+"?subject="+Handoff.encode(Chats.title(email[1])).replace("+","%20"),"Here’s a draft. You review and send it.\n\n"+body);
            h.text=body;return h;
        }
        return Handoff.parse(text);
    }
    /** One path for spoken and typed messages. Call on the worker thread. */
    static String respond(Context c,Memory memory,Assistant ai,String raw) throws Exception {
        ai.load(memory.store);
        String context=context(System.currentTimeMillis());
        add(true,raw);
        int chat=current();
        String text=strip(raw),reply=null;
        if(!postponed.isEmpty() && text.matches("(?i)(?:please )?(?:try|start|do it) (?:again|now)[.! ]*")) text=postponed;
        text=Clash.picked(text);
        String fixed=repair(text);
        if(!greeting(raw)) {
            Handoff wrong=Clash.on(c)?Clash.date(text,java.time.LocalDate.now()):null;
            if(wrong!=null) {
                Clash.ask(wrong);
                if(wrong.label.isEmpty()) answer(chat,wrong.note,null); else offer(chat,wrong);
                return wrong.note;
            }
            String known=Watch.asks(text)?Watch.missed(c):Brief.asks(text)?Brief.text(c):Facts.handle(memory.store,text,hidden);
            if(known!=null) {answer(chat,known,null);return known;}
            Object phone=Apps.handle(c,ai,text);
            if(phone instanceof String) {answer(chat,(String)phone,null);return (String)phone;}
            Handoff offer=phone!=null?(Handoff)phone:offer(ai,text);
            if(offer!=null) {
                String warn=null;
                if(offer.uri.equals("dobby:event")) try {warn=Clash.busy(c,Memory.due(offer.text,java.time.ZonedDateTime.now()),"event "+offer.text);} catch(IllegalArgumentException e) {warn=e.getMessage();}
                else if(Clash.on(c)) {
                    List<String> facts=Facts.all(memory.store);
                    facts.add(memory.store.getString("about",""));
                    warn=Clash.food(facts,text);
                }
                if(warn!=null) offer.note=warn+"\n"+offer.note;
                offer(chat,offer);return offer.note;
            }
            reply=Board.handle(c,ai,fixed);
            Online online=reply==null?Online.parse(text):null;
            if(online!=null) {
                if(Online.allowed(c)) try {reply=online.answer(c,ai,text);}
                catch(Online.NeedLocation e) {
                    offer=new Handoff("Allow location","dobby:location","I need your approximate location for that. You can also ask with a place name.");
                    offer.text=text;offer(chat,offer);return offer.note;
                } catch(java.io.IOException e) {reply="I couldn’t get that from the internet. Check your connection and location, then try again.";}
                else if(!online.kind.equals("facts") || text.matches("(?i).*\\b(?:web|internet|online)\\b.*")) {
                    offer=new Handoff("Turn on internet","dobby:online","I need the internet for that. Dobby would send only your search words, or an approximate location for weather.");
                    offer.text=text;offer(chat,offer);return offer.note;
                }
            }
            if(reply!=null) {answer(chat,reply,null);return reply;}
        }
        boolean agent="agent".equals(memory.store.getString("mode","")) && !greeting(raw) && !Highlights.RECALL.matcher(text.toLowerCase(Locale.ROOT)).find();
        if(task(fixed) || agent) {
            text=fixed;
            if(Work.connected(c)) {
                postponed="";
                Work.Job job=Work.start(c,text);
                reply="I’m on it. I’ll ask before I save anything.";
                answer(chat,reply,job);
                return reply;
            }
            // Without the Mac, the phone can still research a topic or write a simple document.
            String topic=Papers.research(text);
            String[] page=Papers.writing(text);
            if(topic!=null&&!Online.allowed(c)) {
                Handoff on=new Handoff("Turn on internet","dobby:online","I need the internet to research that. Dobby would send only the topic to Wikipedia.");
                on.text=text;offer(chat,on);return on.note;
            }
            if(topic!=null||page!=null) {
                Handoff made=null;
                try {made=topic!=null?Papers.study(c,ai,topic):Papers.compose(c,ai,page[0],page[1]);}
                catch(java.io.IOException e) {
                    reply="I couldn’t reach the internet for that. Check your connection, then try again.";
                    answer(chat,reply,null);return reply;
                }
                if(made==null) {reply="I couldn’t find enough about that on Wikipedia. Try different words.";answer(chat,reply,null);return reply;}
                offer(chat,made);return made.note;
            }
            if(agent || FILE.matcher(text).find()) {
                postponed=text;
                reply="I need your Mac for that. Connect the USB cable, start the Dobby Mac helper, then say “try again”.";
                answer(chat,reply,null);
                return reply;
            }
        }
        if(greeting(raw)) {
            String name=memory.store.getString("name","").trim();
            reply="Hi"+(name.isEmpty()?"":" "+name)+"! What can I do for you?";
        }
        else if(Recap.topic(text)!=null) reply=Recap.search(c,Recap.topic(text));
        else if(Highlights.RECALL.matcher(text.toLowerCase(Locale.ROOT)).find()) reply=Recap.recall(c,text,ai);
        else {
            reply=memory.handle(text,false);
            if(reply==null) {
                Ledger ledger=null;
                File file=new File(c.getFilesDir(),"ledger.json");
                try {if(file.exists()) ledger=new Ledger(new String(Files.readAllBytes(file.toPath()),"UTF-8"));}
                catch(Exception e) {android.util.Log.w("Dobby","ERP snapshot could not be read");}
                reply=Ledger.answer(text,ledger);
            }
            ai.facts=Facts.relevant(Facts.all(memory.store),text);
            if(reply==null) reply=ai.chat(text,memory.store.getBoolean("useNotes",true)?memory.recall(false):"Nothing saved yet.",context);
        }
        answer(chat,reply,null);
        return reply;
    }
}
