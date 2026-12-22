package app.uprex.dobby;
import android.content.Context;
import java.io.*;
import java.util.*;
import org.json.*;
/** Saved conversations, one private file each. */
final class Chats {
    static final class Info {String id,title;long updated;}
    private static volatile File folder;
    static void init(Context c){File f=new File(c.getFilesDir(),"chats");f.mkdirs();folder=f;saving=c.getSharedPreferences("memory",0).getBoolean("saveChats",true);}
    /** Off means new messages are not written to the phone. */
    static volatile boolean saving=true;
    private static File file(String id){
        if(!id.matches("[0-9]{1,20}")) throw new IllegalArgumentException("Unknown chat");
        return new File(folder,id+".json");
    }
    static String title(String first){
        String t=Chat.strip(first).replaceAll("\\s+"," ");
        if(t.isEmpty()) t="New chat";
        return t.length()>48?t.substring(0,47).trim()+"…":t;
    }
    static synchronized void save(String id,List<Chat.Turn> turns){
        if(!saving||folder==null||turns.isEmpty()) return;
        try {
            JSONArray rows=new JSONArray();
            String title="",kept=read(id).optString("title","");
            for(Chat.Turn t:turns) {
                if(t.user&&title.isEmpty()&&!Chat.greeting(t.text)) title=title(t.text);
                String text=t.job!=null&&!t.job.answer.isEmpty()?t.job.answer:t.text;
                rows.put(new JSONObject().put("user",t.user).put("text",text).put("at",t.at));
            }
            JSONObject all=new JSONObject().put("title",kept.isEmpty()||kept.equals("New chat")?(title.isEmpty()?"New chat":title):kept)
                .put("updated",System.currentTimeMillis()).put("turns",rows);
            Recap.write(file(id),all.toString());
        } catch(IOException | JSONException e) {android.util.Log.w("Dobby","Chat was not saved");}
    }
    private static JSONObject read(String id) throws IOException,JSONException {
        File f=file(id);
        return f.isFile()?new JSONObject(Recap.read(f)):new JSONObject();
    }
    static synchronized List<Chat.Turn> load(String id){
        List<Chat.Turn> out=new ArrayList<>();
        try {
            JSONArray rows=read(id).optJSONArray("turns");
            for(int i=0;rows!=null&&i<rows.length();i++) {
                JSONObject r=rows.getJSONObject(i);
                out.add(new Chat.Turn(r.getBoolean("user"),r.getString("text"),null,null,r.optLong("at")));
            }
        } catch(IOException | JSONException e) {android.util.Log.w("Dobby","Chat could not be opened");}
        return out;
    }
    /** Chats whose title or text contains the words, newest first. */
    static synchronized List<Info> find(String words){
        List<Info> out=new ArrayList<>();
        File[] files=folder==null?null:folder.listFiles((d,n)->n.matches("[0-9]+\\.json"));
        if(files==null) return out;
        String wanted=words.trim().toLowerCase(Locale.ROOT);
        for(File f:files) try {
            String raw=Recap.read(f);
            JSONObject row=new JSONObject(raw);
            if(!wanted.isEmpty()) {
                StringBuilder text=new StringBuilder(row.optString("title"));
                JSONArray turns=row.getJSONArray("turns");
                for(int i=0;i<turns.length();i++) text.append('\n').append(turns.getJSONObject(i).getString("text"));
                if(!text.toString().toLowerCase(Locale.ROOT).contains(wanted)) continue;
            }
            Info i=new Info();
            i.id=f.getName().replace(".json","");i.title=row.optString("title","Chat");i.updated=row.optLong("updated");
            out.add(i);
        } catch(IOException | JSONException e) {android.util.Log.w("Dobby","A chat could not be read");}
        out.sort((x,y)->Long.compare(y.updated,x.updated));
        return out;
    }
    static synchronized void rename(String id,String title){
        try {JSONObject row=read(id).put("title",title);Recap.write(file(id),row.toString());}
        catch(IOException | JSONException e) {android.util.Log.w("Dobby","Chat was not renamed");}
    }
    static synchronized void delete(String id){file(id).delete();}
    static synchronized void deleteAll(){for(File f:files()) f.delete();}
    static File[] files(){File[] f=folder==null?null:folder.listFiles((d,n)->n.endsWith(".json"));return f==null?new File[0]:f;}
}
