package app.uprex.dobby;

import java.util.*;
import java.util.regex.Pattern;

final class Highlights {
    static final Pattern SOCIAL=Pattern.compile("\\b(hello|how are you|good morning|thanks|bro|buddy|dude|haha|see you|hang out|catch up|good night)\\b|வணக்கம்|நன்றி|மச்சா|எப்படி இருக்க");
    static final Pattern MEETING=Pattern.compile("\\b(meeting|agenda|standup|stand-up|minutes of|action items?|team sync|client call|project review)\\b|மீட்டிங்|கூட்டம்|சந்திப்பு");
    static final Pattern FACT=Pattern.compile("\\b(agreed|decided|decision|approved|confirmed|rescheduled|postponed|deadline|due date|important|blocked|blocker|budget|milestone|launch date|appointment|follow[- ]up|assigned|urgent|remember|next steps?|deliverable|released|deployed|completed|cancelled|canceled|rejected|selected|finalized|changed to)\\b|முடிவு|ஒப்புதல்|முக்கிய|கெடு|மாற்றினோம்|முடிச்சாச்சு|முடித்தோம்|தள்ளி வை|உறுதி|நினைவில் வை|டெட்லைன்|அப்ரூவ்");
    static final Pattern INTENT=Pattern.compile("\\b(remind me|add (a )?task|i (really |still |also )?(will|must|need to|have to|gotta)|i['’]ll|we (will|need to|must)|please (send|call|review|check)|i'm going to)\\b|நினைவூட்டு|ஞாபகப்படுத்து|செய்யணும்|பண்ணணும்|வேண்டும்|வேணும்|அனுப்பணும்|நினைவுபடுத்து");
    static final Pattern WORK=Pattern.compile("\\b(send|call|finish|pay|review|deliver|prepare|submit|schedule|check|file|email|book|buy|order|collect|pick up|report|update|sign|invoice|tomorrow|today|by|before|after|at|fix|deploy|complete|cancel)\\b|அனுப்ப|நாளை|இன்று|இன்னைக்கு|மணிக்கு|கால் பண்ண|முடிக்க|செய்ய|ரிப்போர்ட்|வேலை|வாங்க|பில்|பணம்");
    static final Pattern RECALL=Pattern.compile("\\b(last|previous|recent|latest) (saved )?(conversation|discussion|meeting|chat|summary|talk|call)|\\b(summarize|summarise|recap|summary of)\\b|what did (we|i) (just |last )?(discuss|talk|say)|கடைசி.*(பேச|உரையாட|மீட்டிங்)|சுருக்க|சம்மரி|என்ன பேசினோம்|லாஸ்ட்.*பேச");
    static String kind(String raw) {
        String q=raw.trim().toLowerCase(Locale.ROOT);
        if(q.length()<6 || q.matches(".*(don't record|do not record|off the record|don't save|do not save|பதிவு செய்யாத|சேமிக்காத).*"))return "Normal";
        boolean request=q.matches(".*(remind me|add a task|நினைவூட்டு|ஞாபகப்படுத்து|நினைவுபடுத்து).*");
        boolean action=INTENT.matcher(q).find() && (request||WORK.matcher(q).find()) && !q.endsWith("?")
            && !q.matches(".*(don't|do not|never|if i |வேண்டாம்|வேணாம்|\\bnot\\b).*");
        if(action)return "Action";
        if(MEETING.matcher(q).find()&&!q.endsWith("?"))return "Meeting";
        if(FACT.matcher(q).find()&&!q.endsWith("?"))return "Important";
        return SOCIAL.matcher(q).find()?"Friendly":"Normal";
    }
    static boolean keep(String kind){return kind.equals("Action")||kind.equals("Meeting")||kind.equals("Important");}
    static String brief(String input,boolean manual) {
        LinkedHashSet<String> lines=new LinkedHashSet<>();
        for(String part:input.split("(?<=[.!?])\\s+|\\n+")) {
            String s=part.trim().replaceAll("\\s+"," ");
            if(keep(kind(s))) lines.add(s);
        }
        if(lines.isEmpty()&&manual)for(String s:input.split("\\n"))if(!s.trim().isEmpty()&&!kind(s).equals("Friendly")){lines.add(s.trim());break;}
        List<String> items=new ArrayList<>(lines);
        StringBuilder b=new StringBuilder();
        for(int i=Math.max(0,items.size()-4);i<items.size();i++){
            String s=items.get(i);
            if(b.length()>0)b.append("\n");
            b.append(s.length()>180?s.substring(0,177)+"…":s);
        }
        return b.toString();
    }
}
