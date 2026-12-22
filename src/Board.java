package app.uprex.dobby;
import android.app.AlertDialog;
import android.content.Context;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.*;
import java.util.*;
import org.json.*;
/** Spaces: goals, trackers, lists, countdowns and a daily puzzle. */
final class Board {
    static File file(Context c){return new File(c.getFilesDir(),"spaces.json");}
    static synchronized List<Space> load(Context c){
        List<Space> out=new ArrayList<>();
        File f=file(c);
        if(!f.isFile()) return out;
        try {
            JSONArray rows=new JSONArray(Recap.read(f));
            for(int i=0;i<rows.length();i++) {
                JSONObject r=rows.getJSONObject(i);
                Space s=new Space();
                s.id=r.getString("id");s.kind=r.getString("kind");s.title=r.getString("title");s.unit=r.optString("unit");
                s.target=r.optDouble("target",0);s.pinned=r.optBoolean("pinned");
                if(r.has("date")) s.date=LocalDate.parse(r.getString("date"));
                JSONArray items=r.getJSONArray("items");
                for(int k=0;k<items.length();k++) s.items.add(new Space.Item(items.getJSONObject(k).getString("text"),items.getJSONObject(k).optBoolean("done")));
                JSONObject log=r.getJSONObject("log");
                for(Iterator<String> it=log.keys();it.hasNext();) {String key=it.next();s.log.put(key,log.getDouble(key));}
                out.add(s);
            }
        } catch(IOException | JSONException | RuntimeException e) {
            // Keep the unreadable file aside so nothing is overwritten.
            f.renameTo(new File(f.getPath()+"."+System.currentTimeMillis()+".bad"));
            android.util.Log.w("Dobby","Spaces could not be read");
        }
        out.sort((x,y)->Boolean.compare(y.pinned,x.pinned));
        return out;
    }
    private static void store(Context c,List<Space> all) throws IOException,JSONException {
        JSONArray rows=new JSONArray();
        for(Space s:all) {
            JSONArray items=new JSONArray();
            for(Space.Item i:s.items) items.put(new JSONObject().put("text",i.text).put("done",i.done));
            JSONObject log=new JSONObject();
            for(Map.Entry<String,Double> e:s.log.entrySet()) log.put(e.getKey(),e.getValue());
            JSONObject row=new JSONObject().put("id",s.id).put("kind",s.kind).put("title",s.title).put("unit",s.unit).put("target",s.target).put("pinned",s.pinned).put("items",items).put("log",log);
            if(s.date!=null) row.put("date",s.date.toString());
            rows.put(row);
        }
        Recap.write(file(c),rows.toString());
    }
    /** Saves one space, adding it when new. */
    static synchronized void save(Context c,Space space){
        List<Space> all=load(c);
        if(space.id.isEmpty()) {space.id=UUID.randomUUID().toString();all.add(space);Trail.add(c,"Created "+space.kind+" · "+space.title);}
        else for(int i=0;i<all.size();i++) if(all.get(i).id.equals(space.id)) all.set(i,space);
        try {store(c,all);} catch(IOException | JSONException e) {android.util.Log.w("Dobby","Spaces were not saved");}
    }
    static synchronized void delete(Context c,Space space){
        List<Space> all=load(c);
        all.removeIf(s->s.id.equals(space.id));
        try {store(c,all);Trail.add(c,"Deleted "+space.kind+" · "+space.title);} catch(IOException | JSONException e) {android.util.Log.w("Dobby","Spaces were not saved");}
    }
    /** Handles a chat message about spaces. Returns null when it is about something else. */
    static String handle(Context c,Assistant ai,String text) throws Exception {
        LocalDate day=LocalDate.now();
        List<Space> all=load(c);
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)^(?:please )?(?:log|add|i(?:['’]ve| have)? (?:drank|had|did|ran|walked|read|slept|spent)|track) (\\d+(?:\\.\\d+)?) ?(.*?)[.! ]*$").matcher(text);
        if(m.matches()) {
            Space s=Space.named(all,"tracker",m.group(2));
            if(s!=null) {s.add(day,Double.parseDouble(m.group(1)));save(c,s);return s.title+": "+s.brief(day)+".";}
        }
        m=java.util.regex.Pattern.compile("(?i)^(?:please )?(?:add|put) (.+?) (?:to|on|in) (?:my |the )?(.+?)[.! ]*$").matcher(text);
        if(m.matches()) {
            Space s=Space.named(all,"list",m.group(2));
            if(s!=null) {
                for(String part:m.group(1).split("(?i)\\s*,\\s*(?:and )?|\\s+and\\s+")) if(!part.trim().isEmpty()) s.items.add(new Space.Item(part.trim().substring(0,1).toUpperCase(Locale.ROOT)+part.trim().substring(1),false));
                save(c,s);
                return "Added to "+s.title+". It now has "+s.items.size()+(s.items.size()==1?" item.":" items.");
            }
        }
        m=java.util.regex.Pattern.compile("(?i)^(?:what['’]?s|what is|show(?: me)?|read)(?: on| in)? (?:my |the )?(.+? list)[?.! ]*$").matcher(text);
        if(m.matches()) {
            Space s=Space.named(all,"list",m.group(1));
            if(s!=null) {StringBuilder b=new StringBuilder(s.title+":");for(Space.Item i:s.items)if(!i.done)b.append("\n• ").append(i.text);return b.toString();}
        }
        Space s=Space.parse(text,day);
        if(s==null) return null;
        if(s.kind.equals("goal")) {
            String plan=ai.ask("Break this goal into 5 short, practical steps in order. Write one step per line, each under 12 words, with no introduction.\nGoal: "+s.title,170);
            for(String step:Space.steps(plan)) s.items.add(new Space.Item(step,false));
            save(c,s);
            StringBuilder b=new StringBuilder("Here’s a plan for “"+s.title+"”. You can edit it in Spaces.");
            for(int i=0;i<s.items.size();i++) b.append("\n").append(i+1).append(". ").append(s.items.get(i).text);
            return b.toString();
        }
        save(c,s);
        switch(s.kind){
            case "tracker":return "I made a tracker for "+s.title.toLowerCase(Locale.ROOT)+(s.target>0?", with a daily target of "+Space.amount(s.target)+(s.unit.isEmpty()?"":" "+s.unit):"")+". It’s in Spaces.";
            case "countdown":return s.title+": "+s.brief(day)+". The countdown is in Spaces.";
            case "puzzle":return "Your daily number puzzle is ready in Spaces.";
            default:return "I made “"+s.title+"”"+(s.items.isEmpty()?"":" with "+s.items.size()+(s.items.size()==1?" item":" items"))+". It’s in Spaces.";
        }
    }

    final Dashboard d;
    final MainActivity a;
    Board(Dashboard dashboard){d=dashboard;a=d.a;}
    void open(){
        d.title("Spaces","Goals, trackers and lists. Just ask, or create one here.");
        a.button(d.body,"Create a space",0xff08695f,this::create);
        List<Space> all=load(a);
        for(Space s:all) show(s);
        if(all.isEmpty()) d.empty(d.card(d.body),"grid","Try saying “Track water 8 glasses a day” or “Help me plan a weekend trip”.");
    }
    private void again(){int y=d.scroll.getScrollY();d.open(6);d.scroll.post(()->d.scroll.scrollTo(0,y));}
    private void create(){
        String[] names={"Goal with steps","Tracker","List","Countdown","Daily number puzzle"};
        String[] starts={"Help me plan ","Track ","Create a list called ","Countdown to "," "};
        new Look.Ask(a).setTitle("What would you like?").setItems(names,(x,i)->{
            if(i==4) {save(a,Space.parse("start a daily puzzle",LocalDate.now()));again();return;}
            d.open(0);
            a.question.setText(starts[i]);a.question.setSelection(starts[i].length());a.question.requestFocus();
            a.question.setHint(i==0?"Help me plan a weekend trip":i==1?"Track water 8 glasses a day":i==2?"Create a list called Groceries with milk and eggs":"Countdown to exam on 15 March");
        }).show();
    }
    private void show(Space s){
        LocalDate day=LocalDate.now();
        LinearLayout box=d.card(d.body),head=d.row();
        box.addView(head);
        d.tile(head,s.kind.equals("goal")?"flag":s.kind.equals("tracker")?"chart":s.kind.equals("list")?"list":s.kind.equals("countdown")?"calendar":"hash",
            s.kind.equals("goal")?Look.CORAL:s.kind.equals("tracker")?Look.BLUE:s.kind.equals("list")?Look.TEAL:s.kind.equals("countdown")?Look.AMBER:Look.VIOLET,40);
        TextView title=d.label(head,(s.pinned?"★  ":"")+s.title,18,d.ink,true);
        LinearLayout.LayoutParams wide=new LinearLayout.LayoutParams(0,-2,1);wide.setMarginStart(d.d(12));title.setLayoutParams(wide);
        View more=new View(a);head.addView(more);
        d.face(more,"more",d.soft,Look.round(0,d.d(22)),44);
        more.setContentDescription("Options for "+s.title);
        more.setOnClickListener(v->options(s));
        d.label(box,s.brief(day),15,d.accent,true);
        if(s.kind.equals("tracker")) tracker(box,s,day);
        else if(s.kind.equals("puzzle")) puzzle(box,day);
        else if(!s.kind.equals("countdown")) {
            if(!s.items.isEmpty()) {
                d.progress(box,s.done(),s.items.size());
            }
            for(Space.Item i:s.items) {
                CheckBox check=new CheckBox(a);
                check.setText(i.text);check.setTextColor(i.done?d.soft:d.ink);check.setTextSize(16);check.setChecked(i.done);check.setMinHeight(d.d(48));d.tick(check);
                check.setOnClickListener(v->{i.done=check.isChecked();save(a,s);again();});
                d.move(check,box);
            }
            TextView add=d.label(box,s.kind.equals("goal")?"＋  Add a step":"＋  Add an item",15,d.accent,true);
            add.setMinHeight(d.d(46));add.setGravity(Gravity.CENTER_VERTICAL);
            add.setOnClickListener(v->d.prompt("Add to "+s.title,"",text->{s.items.add(new Space.Item(text,false));save(a,s);again();}));
        }
    }
    private void tracker(LinearLayout box,Space s,LocalDate day){
        LinearLayout week=d.row();
        week.setGravity(Gravity.BOTTOM);
        double top=s.target;
        for(int i=0;i<7;i++) top=Math.max(top,s.today(day.minusDays(i)));
        for(int i=6;i>=0;i--) {
            LocalDate date=day.minusDays(i);
            LinearLayout col=d.column();
            col.setGravity(Gravity.CENTER_HORIZONTAL|Gravity.BOTTOM);
            View bar=new View(a);
            double v=s.today(date);
            android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
            shape.setColor(v>0&&v>=s.target?Look.TEAL:v>0?0xffe8a33d:a.tint);shape.setCornerRadius(d.d(5));
            bar.setBackground(shape);
            col.addView(bar,new LinearLayout.LayoutParams(d.d(22),d.d(6)+(top>0?(int)(d.d(54)*v/top):0)));
            TextView name=new TextView(a);
            name.setText(date.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT,Locale.ENGLISH));name.setTextSize(12);name.setTextColor(d.soft);name.setGravity(Gravity.CENTER);
            col.addView(name);
            col.setContentDescription(name.getText()+", "+Space.amount(v)+" "+s.unit);
            week.addView(col,new LinearLayout.LayoutParams(0,d.d(84),1));
        }
        box.addView(week);
        LinearLayout buttons=d.row();box.addView(buttons);
        d.chip(buttons,"−1",false,()->{s.add(day,-1);save(a,s);again();});
        d.chip(buttons,"+1",true,()->{s.add(day,1);save(a,s);again();});
        d.chip(buttons,"Other",false,()->d.prompt("How much?","",text->{
            try {s.add(day,Double.parseDouble(text.trim()));save(a,s);again();} catch(NumberFormatException e) {d.detail(s.title,"Enter a number, such as 2 or 1.5.");}
        }));
    }
    private void puzzle(LinearLayout box,LocalDate day){
        int[] n=Space.puzzle(day);
        StringBuilder text=new StringBuilder();
        for(int i=0;i<5;i++) text.append(n[i]).append("   ");
        d.label(box,text+"?",22,d.ink,true);
        d.label(box,"What number comes next?",15,d.soft,false);
        LinearLayout buttons=d.row();box.addView(buttons);
        d.chip(buttons,"Answer",true,()->d.prompt("Your answer","",value->d.detail("Daily puzzle",value.trim().equals(String.valueOf(n[5]))?"Correct! Come back tomorrow for a new one.":"Not quite. Look at how the gap between the numbers changes.")));
        d.chip(buttons,"Show solution",false,()->d.detail("Daily puzzle","The next number is "+n[5]+"."));
    }
    private void options(Space s){
        new Look.Ask(a).setTitle(s.title).setItems(new String[]{s.pinned?"Unpin":"Pin to top","Rename","Delete"},(x,i)->{
            if(i==0) {s.pinned=!s.pinned;save(a,s);again();}
            else if(i==1) d.prompt("Rename",s.title,text->{s.title=text;save(a,s);again();});
            else new Look.Ask(a).setMessage("Delete “"+s.title+"”? This can’t be undone.").setNegativeButton("Cancel",null).setPositiveButton("Delete",(y,k)->{delete(a,s);again();}).show();
        }).show();
    }
}
