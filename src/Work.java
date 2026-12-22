package app.uprex.dobby;
import android.app.*;
import android.content.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
/** Tasks given in chat. The paired Mac does the work; progress and approvals appear in the conversation. */
final class Work {
    static final class Job {
        final String goal;
        volatile String run="",status="queued",answer="",step="",tool="",ask="";
        volatile List<String> steps=new ArrayList<>(),saved=new ArrayList<>();
        volatile String project="";
        Job(String goal){this.goal=goal;}
        /** Changes only when there is something new to show. */
        String view(){return status+"|"+step+"|"+ask+"|"+answer+"|"+steps+"|"+saved;}
        boolean open(){return status.equals("queued")||status.equals("running")||status.equals("waiting");}
    }
    static final ScheduledExecutorService jobs=Executors.newScheduledThreadPool(2);
    static volatile boolean visible;

    static boolean connected(Context c){
        try {return Mac.request(c,"ping",new byte[0]).startsWith("Mac connected");} catch(Exception e) {return false;}
    }
    /** The project used for work that starts in chat. */
    static synchronized String project(Context c) throws Exception {
        JSONArray rows=(JSONArray)Agent.request(c,Agent.body("projects"));
        for(int i=0;i<rows.length();i++) if(rows.getJSONObject(i).getString("name").equals("Phone")) return rows.getJSONObject(i).getString("id");
        return (String)Agent.request(c,Agent.body("create_project","name","Phone"));
    }
    static Job start(Context context,String goal) throws Exception {
        Context c=context.getApplicationContext();
        Job job=new Job(goal);
        job.project=project(c);
        job.run=(String)Agent.request(c,Agent.body("start","project",job.project,"goal",goal));
        watch(c,job,0);
        return job;
    }
    static void watch(Context c,Job job,int failures){
        jobs.schedule(()->{
            int missed=0;
            String shown=job.view();
            try {
                String before=job.status;
                update(job,(JSONObject)Agent.request(c,Agent.body("run","run",job.run)));
                if(!before.equals(job.status)&&!job.status.equals("running")) announce(c,job);
            } catch(Exception e) {
                missed=failures+1;
                if(missed>=20) {job.status="lost";job.answer="The connection to your Mac was lost. Check the Agent tab once it is back.";}
            }
            if(!shown.equals(job.view())) changed(c);
            if(job.open()) watch(c,job,missed);
        },failures>0?3000:1200,TimeUnit.MILLISECONDS);
    }
    static void update(Job job,JSONObject row) throws JSONException {
        List<String> steps=new ArrayList<>(),saved=new ArrayList<>();
        String step="",tool="",ask="";
        JSONArray list=row.getJSONArray("steps");
        for(int i=0;i<list.length();i++){
            JSONObject s=list.getJSONObject(i);
            JSONObject args=new JSONObject(s.getString("args"));
            String state=s.getString("status");
            if(state.equals("waiting")&&row.getString("status").equals("waiting")) {step=s.getString("id");tool=s.getString("tool");ask=preview(tool,args);}
            else steps.add((state.equals("done")?"✓  ":state.equals("running")?"…  ":"–  ")+describe(s.getString("tool"),args)+(state.equals("declined")?" (declined)":state.equals("failed")?" (did not work)":""));
        }
        JSONArray files=row.getJSONArray("saved");
        for(int i=0;i<files.length();i++) saved.add(files.getString(i));
        job.steps=steps;job.saved=saved;job.step=step;job.tool=tool;job.ask=ask;
        job.answer=row.getString("answer");
        job.status=row.getString("status");
    }
    static String describe(String tool,JSONObject args){
        String path=args.optString("path");
        switch(tool){
            case "list_files":return "Looked at your files";
            case "read_file":return "Read "+path;
            case "search_files":return "Searched for “"+args.optString("phrase")+"”";
            case "analyze_table":return "Worked out the figures in "+path;
            case "erp_lookup":return "Checked BrightERP";
            case "web_fetch":return "Opened "+args.optString("url");
            default:return "Saved "+path;
        }
    }
    static String preview(String tool,JSONObject args){
        if(tool.equals("web_fetch")) return "Open this web page?\n"+args.optString("url");
        StringBuilder text=new StringBuilder("Save "+args.optString("path")+"?");
        if(!args.optString("title").isEmpty()) text.append("\n\n").append(args.optString("title"));
        if(!args.optString("content").isEmpty()) text.append("\n\n").append(args.optString("content"));
        for(String key:new String[]{"slides","sections","bars"}){
            JSONArray items=args.optJSONArray(key);
            for(int i=0;items!=null&&i<items.length();i++){
                JSONObject x=items.optJSONObject(i);
                if(x==null) continue;
                text.append("\n\n").append(x.optString("heading",x.optString("label")));
                JSONArray points=x.optJSONArray("points");
                for(int k=0;points!=null&&k<points.length();k++) text.append("\n• ").append(points.optString(k));
                if(points==null) text.append("\n").append(x.optString("text",x.optString("value",x.optString("points"))));
            }
        }
        return text.toString();
    }
    static void decide(Context c,Job job,boolean approve){
        String step=job.step;
        if(step.isEmpty()) return;
        Trail.add(c,(approve?"Approved · ":"Declined · ")+job.ask.split("\n")[0].replaceAll("\\?$",""));
        job.step="";job.ask="";job.status="running";
        changed(c);
        jobs.execute(()->{
            try {Agent.request(c,Agent.body("decide","step",step,"approve",approve));}
            catch(Exception e) {android.util.Log.w("Dobby","Decision was not delivered");}
        });
    }
    static void stop(Context c,Job job){
        jobs.execute(()->{try {Agent.request(c,Agent.body("cancel","run",job.run));} catch(Exception e) {android.util.Log.w("Dobby","Stop was not delivered");}});
    }
    static void changed(Context c){
        Chat.revision++;
        Chat.keep();
        c.sendBroadcast(new Intent(Listener.UPDATE).setPackage(c.getPackageName()));
    }
    static void announce(Context c,Job job){
        if(visible || Nudges.quiet(new Memory(c).store,java.time.LocalTime.now())) return;
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("work","Work updates",NotificationManager.IMPORTANCE_DEFAULT));
        manager.notify(job.run.hashCode(),new Notification.Builder(c,"work").setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentTitle("Dobby · "+Agent.state(job.status)).setContentText(job.goal)
            .setContentIntent(Reminders.open(c)).setAutoCancel(true).build());
    }
}
