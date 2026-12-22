package app.uprex.dobby;

import android.content.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.regex.*;

final class Memory {
    static final String CHANGE="app.uprex.dobby.CHANGED";
    static final Pattern RELATIVE=Pattern.compile("(?iu)(?:\\bin\\s+)?(\\d{1,4})\\s*(minutes?|mins?|hours?|hrs?|நிமிட(?:ம்|ங்கள்|த்தில்|ங்களில்)?|மணி நேர(?:ம்|த்தில்)?)(?:\\s+from now)?");
    static final Pattern CLOCK=Pattern.compile("(?iu)(?<!\\d)(\\d{1,2})(?:[:.](\\d\\d))?\\s*(a\\.?m\\.?|p\\.?m\\.?|மணி(?:க்கு|க்குள்)?)(?![a-z])|(?:\\bat |\\bby |^)(\\d{1,2}):(\\d\\d)\\b(?!\\s*(?:a\\.?m|p\\.?m|மணி))");
    static final Pattern TASK=Pattern.compile("(?iu)^(?:please )?(?:remind me\\b|add (?:a )?task\\b|task\\b|i (?:need to|have to|must|will)\\b|i['’]ll\\b|நினைவூட்டு|பணி\\s)|(?:செய்ய வேண்டும்|வேண்டும்|வேணும்|நினைவூட்டு|ஞாபகப்படுத்து|நினைவுபடுத்து)[.?! ]*$");
    final Context context;
    final SharedPreferences store;
    Memory(Context c) {
        context=c.getApplicationContext();
        store=context.getSharedPreferences("memory",0);
    }
    /** A weekday or date with the word that introduces it. */
    static final String DATED="(?:(?:on|by|this|next) (?:the )?)+(?:"+When.DAY+"(?:,? (?:the )?\\d{1,2}(?:st|nd|rd|th)?(?: "+When.MONTH+")?)?|\\d{1,2}(?:st|nd|rd|th)?(?: of)? "+When.MONTH+"|\\d{1,2}(?:st|nd|rd|th))";
    /** A task as a short title: "remind me to pay rent at 9 pm" becomes "Pay rent". */
    static String tidy(String text) {
        String s=text.trim().replaceFirst("(?iu)^(?:please )?(?:remind me(?: (?:to|about|that))?|add (?:a )?task(?: to)?|i (?:need|have) to|i must)\\s+","");
        boolean asked=!s.equals(text.trim());
        String once=Repeat.strip(s);
        if(!asked&&once.equals(s)) return s;
        s=once;
        s=s.replaceFirst("(?iu)^(?:tomorrow|today|"+DATED+"|(?:at|by) \\d{1,2}(?:[:.]\\d\\d)? ?(?:[ap]\\.?m\\.?)?|in \\d+ (?:minutes?|hours?)) (?:(?:at|by) \\d{1,2}(?:[:.]\\d\\d)? ?(?:[ap]\\.?m\\.?)? )?(?:to |about )?","");
        String end="(?iu)[, ]+(?:tomorrow|today|every day|daily|"+DATED+"|(?:at|by) \\d{1,2}(?:[:.]\\d\\d)? ?(?:[ap]\\.?m\\.?)?|in \\d+ (?:minutes?|hours?))[.! ]*$";
        for(int i=0;i<3;i++) s=s.replaceFirst(end,"");
        s=s.trim();
        return s.length()<2?text.trim():s.substring(0,1).toUpperCase(Locale.ROOT)+s.substring(1);
    }
    static String profile(String name,String details) {
        String n=name.replaceAll("\\s+"," ").trim(),d=details.replaceAll("\\s+"," ").trim();
        return (n.isEmpty()?"":"The user's name is "+n+". ")+(d.isEmpty()?"":"The user says about themselves: "+d);
    }
    static final class Entry {
        int id;
        String text;
        long due,created,completed;
        /** True for anything that comes back; rule says when. */
        boolean done, daily;
        String rule="daily";
        String label() {
            if (due==0) return "Memory";
            if (done) return "Done";
            String stamp=Instant.ofEpochMilli(due).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("dd MMM · h:mm a"));
            return (daily?Repeat.words(rule)+" · ":"")+stamp;
        }
    }
    List<Entry> all() {
        List<Entry> list=new ArrayList<>();
        for (String key:store.getAll().keySet()) {
            if (!key.startsWith("item.")) continue;
            Entry e=new Entry();
            e.id=Integer.parseInt(key.substring(5));
            e.text=store.getString(key,"");
            e.due=store.getLong("due"+e.id,0);
            e.created=store.getLong("created"+e.id,0);
            e.completed=store.getLong("completed"+e.id,0);
            e.done=store.getBoolean("done"+e.id,false);
            e.daily=store.getBoolean("daily"+e.id,false);
            e.rule=store.getString("rule"+e.id,"daily");
            list.add(e);
        }
        list.sort(Comparator.comparing((Entry e)->e.done)
            .thenComparingLong(e->e.due==0?Long.MAX_VALUE:e.due));
        return list;
    }
    private static final Pattern BARE=Pattern.compile("(?iu)\\b(?:at|by) (\\d{1,2})(?= ?(?:$|[,.?!]|o['’]?clock|(?:to|on|every|each|tomorrow|today|tonight|sharp|and|for|in the|morning|afternoon|evening|night)\\b))");
    /** The next time a repeating reminder is due. */
    static long first(String text,String rule,ZonedDateTime now) {
        String s=text.toLowerCase(Locale.ROOT);
        LocalTime time;
        Matcher clock=CLOCK.matcher(s),bare=BARE.matcher(s);
        String part=s.matches("(?s).*\\bmorning\\b.*")?" morning":s.matches("(?s).*\\b(?:evening|night|afternoon)\\b.*")?" evening":"";
        for(String tamil:new String[]{"காலை","மாலை","இரவு","மதியம்"}) if(s.contains(tamil)) part+=" "+tamil;
        ZonedDateTime dawn=now.toLocalDate().atStartOfDay(now.getZone()).minusMinutes(1);
        boolean found=clock.find(),plain=!found&&bare.find();
        if(found||plain) time=Instant.ofEpochMilli(due(part+" "+(found?clock.group():bare.group()),dawn)).atZone(now.getZone()).toLocalTime();
        else time=LocalTime.of(s.matches("(?s).*\\bnight\\b.*")?21:s.matches("(?s).*\\bevening\\b.*")?18:s.matches("(?s).*\\bafternoon\\b.*")?14:9,0);
        return Repeat.next(rule,time,now).toInstant().toEpochMilli();
    }
    static long due(String text,ZonedDateTime now) {
        String s=text.toLowerCase(Locale.ROOT);
        String[] numbers={"one|ஒரு|ஒன்று","two|இரண்டு","three|மூன்று","four|நான்கு","five|ஐந்து",
            "six|ஆறு","seven|ஏழு","eight|எட்டு","nine|ஒன்பது","ten|பத்து","eleven|பதினொன்று","twelve|பன்னிரண்டு"};
        for(int i=0;i<numbers.length;i++) s=s.replaceAll("(?<!\\S)(?:"+numbers[i]+")(?=\\s|$)",String.valueOf(i+1));
        s=s.replaceAll("\\bfifteen\\b|பதினைந்து","15").replaceAll("\\bthirty\\b|முப்பது","30");
        Matcher relative=RELATIVE.matcher(s);
        if (relative.find() && !s.contains("மணிக்கு")) {
            int n=Integer.parseInt(relative.group(1));
            boolean hours=relative.group(2).matches("(?i)h.*|மணி.*");
            return now.plusMinutes(Math.max(1,n)*(hours?60L:1L)).toInstant().toEpochMilli();
        }
        boolean tomorrow=s.contains("tomorrow") || s.contains("நாளை") || s.contains("நாளைக்கு");
        When day=tomorrow?null:When.find(s,now.toLocalDate());
        if(day!=null&&day.problem!=null) throw new IllegalArgumentException(day.problem);
        ZonedDateTime target=now.plusDays(tomorrow?1:0).withSecond(0).withNano(0);
        if(day!=null) target=day.date.atTime(target.toLocalTime()).atZone(now.getZone());
        Matcher clock=CLOCK.matcher(s);
        if (clock.find()) {
            int hour=Integer.parseInt(clock.group(1)==null?clock.group(4):clock.group(1));
            String mins=clock.group(1)==null?clock.group(5):clock.group(2);
            int minute=mins==null?0:Integer.parseInt(mins);
            String suffix=clock.group(3)==null?"":clock.group(3);
            if (hour>23 || minute>59) throw new IllegalArgumentException("Please check the time.");
            if (hour<12 && (suffix.startsWith("p") || s.matches(".*(மாலை|இரவு|மதியம்).*"))) hour+=12;
            if (hour==12 && (suffix.startsWith("a") || s.contains("காலை"))) hour=0;
            target=target.withHour(hour).withMinute(minute);
            if (!target.isAfter(now)) {
                if(day!=null&&!day.weekly) throw new IllegalArgumentException("That time has already passed. Please check the date.");
                target=target.plusDays(day==null?1:7);
            }
        } else if((clock=BARE.matcher(s)).find()) {
            // "at 5" means the afternoon and "at 9" the morning, unless that has passed or a word says otherwise.
            int hour=Integer.parseInt(clock.group(1));
            if(hour<1||hour>23) throw new IllegalArgumentException("Please check the time.");
            boolean late=s.matches("(?s).*\\b(?:evening|night|tonight|afternoon)\\b.*"),early=s.matches("(?s).*\\bmorning\\b.*");
            if(hour<12&&!early&&(late||hour<7)) hour+=12;
            target=target.withHour(hour).withMinute(0);
            if(!target.isAfter(now)&&day==null&&!early&&hour<12) target=target.plusHours(12);
            if(!target.isAfter(now)) {
                if(day!=null&&!day.weekly) throw new IllegalArgumentException("That time has already passed. Please check the date.");
                target=target.plusDays(day==null?1:7).withHour(hour);
            }
        } else {
            target=target.withHour(tomorrow||day!=null&&!day.date.equals(now.toLocalDate())?9:18).withMinute(0);
            if (!target.isAfter(now)) {
                if(day!=null&&day.date.isBefore(now.toLocalDate())) throw new IllegalArgumentException("That date has already passed. Please check it.");
                target=now.plusHours(1);
            }
        }
        return target.toInstant().toEpochMilli();
    }
    void changed() {
        Archive.update(context);
        Reminders.schedule(context);
        context.sendBroadcast(new Intent(CHANGE).setPackage(context.getPackageName()));
    }
    String add(String text,long due,boolean daily) {return add(text,due,daily?"daily":null);}
    String add(String text,long due,String rule) {
        text=text.trim();
        if(text.isEmpty()) return "Enter a task or memory";
        synchronized(Memory.class) {
            for(Entry e:all()) {
                if(!e.done && e.daily==(rule!=null) && (rule==null || rule.equals(e.rule)) && e.text.equalsIgnoreCase(text) && (due==0)==(e.due==0)
                        && Math.abs(e.due-due)<60000) return e.label()+" · "+e.text;
            }
            int id=store.getInt("next",100);
            store.edit().putInt("next",id+1).putString("item."+id,text)
                .putLong("created"+id,System.currentTimeMillis())
                .putLong("due"+id,due).putBoolean("daily"+id,rule!=null).putString("rule"+id,rule==null?"daily":rule).commit();
            Trail.add(context,(due==0?"Saved a note · ":"Set a reminder · ")+text);
            changed();
            for(Entry e:all()) if(e.id==id) return (due==0?"Note saved":"Reminder set")+" · "+e.label()+"\n"+tidy(text);
        }
        return null;
    }
    void finish(int id,boolean delete) {
        synchronized(Memory.class) {
            if(!store.contains("item."+id)) return;
            SharedPreferences.Editor editor=store.edit();
            if(delete) {
                editor.remove("item."+id).remove("due"+id).remove("done"+id).remove("daily"+id).remove("rule"+id)
                    .remove("created"+id).remove("completed"+id);
                for(String key:store.getAll().keySet()) if(key.startsWith("repeat."+id+".")) editor.remove(key);
            }
            else if(store.getBoolean("daily"+id,false)) {
                editor.putLong("repeat."+id+"."+System.currentTimeMillis(),System.currentTimeMillis());
                ZonedDateTime next=Instant.ofEpochMilli(store.getLong("due"+id,0)).atZone(ZoneId.systemDefault());
                // Marking it done early moves past the coming time too.
                ZonedDateTime now=ZonedDateTime.now();
                next=Repeat.next(store.getString("rule"+id,"daily"),next.toLocalTime(),next.isAfter(now)?next:now);
                editor.putLong("due"+id,next.toInstant().toEpochMilli());
            } else editor.putBoolean("done"+id,true).putLong("completed"+id,System.currentTimeMillis());
            editor.remove("alert"+id).commit();
            context.getSystemService(android.app.NotificationManager.class).cancel(id);
            changed();
        }
    }
    String recall(boolean tasks) {
        StringBuilder result=new StringBuilder();
        for(Entry e:all()) if(!e.done && tasks==(e.due>0)) {
            if(tasks) result.append(e.label()).append(" · ");
            result.append(tidy(e.text)).append("\n");
            if(result.length()>600) break;
        }
        return result.length()==0?"Nothing saved yet.":result.toString().trim();
    }
    String handle(String text,boolean ambient) {
        if(ambient && !Highlights.kind(text).equals("Action"))return null;
        String q=text.trim().toLowerCase(Locale.ROOT);
        if(!ambient) {
            if(q.matches("(?s).*(daily review|end of day|what did i do|what did i finish|day summary|இன்று என்ன செய்த|இன்னைக்கு என்ன பண்ண|நேத்து என்ன|நேற்று என்ன).*"))
                return new Journal(this).summary(q.matches(".*(yesterday|நேத்து|நேற்று).*")?1:0);
            if(q.matches("(?s).*(my tasks|list tasks|என்ன பணி|என் பணிகள்|என்ன வேலை|pending tasks|எனது பணிகள்).*")) return recall(true);
            if(q.matches("(?s).*(what do you remember|my memories|என்ன நினைவில்|நினைவுகள்).*")) return recall(false);
            if(q.matches("(?s)^(remember |நினைவில் வை |ஞாபகத்தில் வை ).*") || q.endsWith("நினைவில் வை"))
                return add(text,0,false);
        }
        if (!ambient) {
            Matcher request=Pattern.compile("(?iu)\\bremind me\\b|நினைவூட்டு|நினைவுபடுத்து|ஞாபகப்படுத்து").matcher(q);
            if(request.find() && !q.matches(".*(don't|do not|never|cancel|வேண்டாம்).*")) {
                if(request.group().equals("remind me")) {
                    // "On Friday, remind me to call" keeps its day.
                    String before=text.substring(0,request.start()).replaceAll("(?iu)\\b(?:please|can you|could you|dobby|and|hey|hi)\\b|[,.!]"," ").trim();
                    text=text.substring(request.start()).replaceAll("[?!. ]+$","")+(before.matches("(?iu)(?:every|each|on|at|tomorrow|today|in|weekly|monthly|daily|by|this|next)\\b.*")?" "+before:"");
                    q=text.toLowerCase(Locale.ROOT);
                }
                q=q.replaceAll("[?!.]+$","");
            }
        }
        boolean commitment=q.matches("(?s).*(?:\\bi (?:really |still |also )?(?:need to|have to|must|will|gotta)|\\bi['’]ll|\\bi'm going to|\\bremind me)\\b.*")
            && !q.matches("(?s).*(?:don't|do not|cancel|never|if i |should i |do i |will i |\\bnot\\b).*");
        // "On the 1st of every month, pay rent" is a request too, unless it describes what people do.
        if(!ambient && !commitment && q.matches("(?s)(?:every|each|on)\\b.*") && !q.endsWith("?")) {
            String what=Repeat.strip(q).replaceAll("(?i)^(?:at|by) \\d{1,2}(?:[:.]\\d\\d)? ?(?:[ap]\\.?m\\.?)?[, ]*","");
            commitment=!what.equals(q) && what.length()>3 && !what.matches("(?s)(?:i|we|my|our|he|she|it|they|the|there|is|are|was|people|a|an|on|every|each)\\b.*") && !q.matches("(?s).*\\b(?:don't|do not|never|not)\\b.*");
        }
        if((!TASK.matcher(q).find() && !commitment) || q.length()<7 || q.endsWith("?") || q.contains("வேண்டாம்") ||
                q.matches("(?s).*(?:don't|do not|cancel|never|\\bnot\\b).*")) {
            if(!ambient && q.matches("(?s).*(remind|alarm|set a timer|நினைவு|ஞாபக|அலாரம்).*"))
                return "No reminder saved. Choose a time in Tasks & memory.";
            return null;
        }
        try {
            ZonedDateTime now=ZonedDateTime.now();
            String rule=Repeat.rule(q,now.toLocalDate());
            long at=rule==null?due(q,now):first(q,rule,now);
            String clash=ambient?null:Clash.busy(context,at,text),saved=add(text,at,rule);
            return clash==null?saved:saved+"\n"+clash;
        }
        catch(IllegalArgumentException error) {return ambient?null:error.getMessage();}
    }
}
