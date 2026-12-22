package app.uprex.dobby;

import android.content.Context;
import android.view.Gravity;
import android.widget.*;
import java.util.concurrent.*;
import org.json.*;

/** Agent screen. Work runs on the paired Mac; every change is approved here first. */
final class Agent {
    interface Result {void accept(Object value) throws JSONException;}
    static final ExecutorService network=Executors.newFixedThreadPool(2);
    final Dashboard d;
    final MainActivity a;
    String project="",run="";
    int visit;
    Agent(Dashboard dashboard){d=dashboard;a=d.a;}

    static Object request(Context c,JSONObject body) throws Exception {
        JSONObject reply=new JSONObject(Mac.request(c,"agent",body.toString().getBytes("UTF-8")));
        if(!reply.getBoolean("ok")) throw new IllegalStateException(reply.optString("error","Request failed"));
        return reply.get("result");
    }
    static JSONObject body(String op,Object... pairs){
        JSONObject json=new JSONObject();
        try {
            json.put("op",op);
            for(int i=0;i<pairs.length;i+=2) json.put((String)pairs[i],pairs[i+1]);
        } catch(JSONException e) {throw new IllegalArgumentException(e);}
        return json;
    }
    void send(JSONObject body,Result done){send(body,done,null);}
    void send(JSONObject body,Result done,Runnable failed){
        int current=visit;
        network.execute(()->{
            try {
                Object value=request(a,body);
                a.runOnUiThread(()->{
                    if(a.isDestroyed()||current!=visit) return;
                    try {done.accept(value);} catch(JSONException | ClassCastException e) {d.detail("Agent","The Mac sent an unexpected reply.");}
                });
            } catch(Exception e) {
                String message=e instanceof IllegalStateException?e.getMessage():"Connect USB and start the Dobby Mac helper.";
                a.runOnUiThread(()->{if(a.isDestroyed()||current!=visit) return;if(failed!=null) failed.run();else d.detail("Agent",message);});
            }
        });
    }
    void leave(){visit++;}
    LinearLayout page(){visit++;d.body.removeAllViews();return d.body;}
    void back(Runnable where){
        TextView v=d.label(d.body,"Agent",16,d.accent,true);
        v.setCompoundDrawablesRelativeWithIntrinsicBounds(d.turned(),null,null,null);v.setCompoundDrawablePadding(d.d(6));
        v.setMinHeight(d.d(48));v.setGravity(Gravity.CENTER_VERTICAL);
        v.setOnClickListener(x->where.run());
    }
    void open(){
        LinearLayout body=page();
        d.title("Agent","Works on files in a project on your Mac. It asks before saving anything.");
        TextView place=d.label(body,"Connecting to your Mac…",14,d.soft,true);
        send(body("status"),value->{
            place.setText(((JSONObject)value).getBoolean("cloud")
                ?"Cloud AI is on. Tasks, transcripts and files Dobby reads here are sent to NVIDIA.":"AI runs on your Mac.");
            content(body);
        },()->{
            place.setText("Your Mac isn’t connected.");
            LinearLayout help=d.card(body);
            d.empty(help,"laptop","Connect your Mac to start");
            d.label(help,"1.  Connect the USB cable\n2.  Start the Dobby Mac helper\n3.  Tap Try again",16,d.ink,false);
            a.button(help,"Try again",0xff08695f,this::open);
        });
    }
    private void content(LinearLayout body){
        LinearLayout projects=d.card(body);
        d.label(projects,"Project",16,d.ink,true);
        LinearLayout compose=d.card(body);
        EditText goal=a.add(compose,new EditText(a),"",17);
        goal.setHint("What should Dobby do?");goal.setBackground(null);goal.setMaxLines(6);
        a.button(compose,"Start task",0xff08695f,()->start("start","goal",goal));
        a.button(compose,"Research project files",0,()->start("research","question",goal));
        a.button(compose,"Repeat every day",0,()->daily(goal));
        a.button(projects,"Add file to project",0,()->{
            if(project.isEmpty()) d.detail("Agent","Create a project first.");
            else a.startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).setType("*/*")
                .addCategory(android.content.Intent.CATEGORY_OPENABLE),10);
        });
        LinearLayout repeats=d.card(body);
        d.label(repeats,"Repeating tasks",16,d.ink,true);
        send(body("automations"),value->{
            JSONArray rows=(JSONArray)value;
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                if(row.getInt("enabled")==0) continue;
                String id=row.getString("id");
                d.label(repeats,row.getString("goal")+"\n"+(row.getString("kind").equals("daily")?"Daily at "+row.getString("spec"):"When files are added"),15,d.ink,false);
                a.button(repeats,"Stop repeating",0,()->send(body("stop_automation","automation",id),v->open()));
            }
        });
        LinearLayout runs=d.card(body);
        d.label(runs,"Recent tasks",16,d.ink,true);
        send(body("projects"),value->{
            JSONArray rows=(JSONArray)value;
            if(rows.length()>0&&project.isEmpty()) project=rows.getJSONObject(0).getString("id");
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                String id=row.getString("id");
                d.chip(projects,row.getString("name"),id.equals(project),()->{project=id;open();});
            }
            d.chip(projects,"New project  +",false,this::create);
        });
        send(body("runs"),value->{
            JSONArray rows=(JSONArray)value;
            if(rows.length()==0) d.label(runs,"No tasks yet.",15,d.soft,false);
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                String id=row.getString("id");
                TextView item=d.label(runs,row.getString("goal")+"\n"+state(row.getString("status")),15,d.ink,false);
                item.setMinHeight(d.d(52));item.setMaxLines(3);
                item.setOnClickListener(v->show(id));
            }
        });
    }
    static String state(String status){
        switch(status){
            case "waiting":return "Needs your approval";
            case "running":return "Working";
            case "queued":return "Waiting to start";
            case "done":return "Finished";
            case "cancelled":return "Stopped by you";
            case "interrupted":return "Interrupted when the Mac helper closed";
            case "lost":return "Connection lost";
            default:return "Could not finish";
        }
    }
    void create(){
        EditText name=new EditText(a);name.setHint("Project name");
        new Look.Ask(a).setTitle("New project").setView(name).setNegativeButton("Cancel",null)
            .setPositiveButton("Create",(x,w)->send(body("create_project","name",name.getText().toString()),value->{project=(String)value;open();})).show();
    }
    boolean ready(EditText goal){
        if(project.isEmpty()){d.detail("Agent","Create a project first.");return false;}
        if(goal.getText().toString().trim().isEmpty()){goal.setError("Describe the task");return false;}
        return true;
    }
    void start(String op,String field,EditText goal){
        if(!ready(goal)) return;
        send(body(op,"project",project,field,goal.getText().toString().trim()),value->{
            if(value instanceof JSONObject) d.detail("Research",((JSONObject)value).getString("answer"));
            else show((String)value);
        });
        if(op.equals("research")) Toast.makeText(a,"Reading project files…",Toast.LENGTH_LONG).show();
    }
    void daily(EditText goal){
        if(!ready(goal)) return;
        new android.app.TimePickerDialog(a,(view,h,m)->send(body("automate","project",project,"goal",goal.getText().toString().trim(),
            "kind","daily","spec",String.format(java.util.Locale.US,"%02d:%02d",h,m)),
            value->d.detail("Repeats every day","Runs while the Mac helper is open. Changes still wait for your approval.")),9,0,true).show();
    }
    void show(String id){run=id;page();back(this::open);load(id,visit);}
    void load(String id,int current){
        send(body("run","run",id),value->{
            JSONObject row=(JSONObject)value;
            d.body.removeAllViews();back(this::open);
            d.label(d.body,row.getString("goal"),20,d.ink,true);
            String status=row.getString("status");
            d.label(d.body,state(status),14,d.accent,true);
            JSONArray steps=row.getJSONArray("steps");
            for(int i=0;i<steps.length();i++) step(steps.getJSONObject(i),status);
            if(!row.getString("answer").isEmpty()) d.label(d.card(d.body),row.getString("answer"),16,d.ink,false).setTextIsSelectable(true);
            JSONArray saved=row.getJSONArray("saved");
            for(int i=0;i<saved.length();i++) {
                String path=saved.getString(i),from=row.getString("project");
                d.label(d.body,"Open "+path,15,d.accent,true).setOnClickListener(v->view(from,path));
            }
            if(status.equals("running")||status.equals("queued")||status.equals("waiting"))
                a.button(d.body,"Stop task",0xff49333c,()->send(body("cancel","run",id),v->show(id)));
            if(status.equals("done")) a.button(d.body,"Continue from here",0,()->follow(id));
            if(status.equals("running")||status.equals("queued"))
                d.body.postDelayed(()->{if(current==visit&&a.hasWindowFocus()) load(id,current);},1500);
        });
    }
    /** Starts a new task from a finished one and leaves the original unchanged. */
    void follow(String id){
        EditText next=new EditText(a);next.setHint("What next?");
        new Look.Ask(a).setTitle("Continue").setView(next).setNegativeButton("Cancel",null)
            .setPositiveButton("Start",(x,w)->{
                if(!next.getText().toString().trim().isEmpty()) send(body("branch","run",id,"goal",next.getText().toString()),value->show((String)value));
            }).show();
    }
    /** Shows a finished file. Web content has no scripts and no internet access. */
    void view(String from,String path){
        send(body("read","project",from,"path",path),value->{
            String text=(String)value;
            if(!path.matches("(?i).*\\.(html|svg)")) {d.detail(path,text);return;}
            android.webkit.WebView page=new android.webkit.WebView(a);
            page.getSettings().setBlockNetworkLoads(true);
            page.getSettings().setAllowFileAccess(false);
            page.loadDataWithBaseURL(null,text,path.toLowerCase(java.util.Locale.ROOT).endsWith("svg")?"image/svg+xml":"text/html","UTF-8",null);
            android.app.AlertDialog dialog=new Look.Ask(a).setTitle(path).setView(page).setPositiveButton("Close",null).create();
            dialog.show();
            dialog.getWindow().setLayout(-1,(int)(a.getResources().getDisplayMetrics().heightPixels*.85));
        });
    }
    void upload(android.net.Uri uri){
        int current=visit;
        network.execute(()->{
            String message;
            try {
                if(project.isEmpty()) project=Work.project(a);
                String name=Mac.name(a,uri);
                String data=android.util.Base64.encodeToString(Mac.read(a,uri,14000000),android.util.Base64.NO_WRAP);
                request(a,body("add_file","project",project,"name",name,"data",data));
                message="Added "+name;
            } catch(IllegalStateException e) {message=e.getMessage();}
            catch(Exception e) {message="The file could not be sent to your Mac.";}
            String text=message;
            a.runOnUiThread(()->{if(!a.isDestroyed()&&current==visit) d.detail("Project files",text);});
        });
    }
    void step(JSONObject step,String status) throws JSONException {
        LinearLayout card=d.card(d.body);
        d.label(card,step.getString("tool").replace('_',' '),15,d.ink,true);
        if(!step.getString("status").equals("waiting")||!status.equals("waiting")){
            d.label(card,step.getString("status"),13,d.soft,false);
            return;
        }
        d.label(card,new JSONObject(step.getString("args")).toString(2),14,d.ink,false).setTextIsSelectable(true);
        String id=step.getString("id");
        a.button(card,"Approve",0xff08695f,()->decide(id,true));
        a.button(card,"Decline",0,()->decide(id,false));
    }
    void decide(String step,boolean approve){send(body("decide","step",step,"approve",approve),v->show(run));}
    void minutes(String transcript){
        Toast.makeText(a,"Writing minutes on your Mac…",Toast.LENGTH_LONG).show();
        send(body("minutes","transcript",transcript),value->{
            JSONObject m=(JSONObject)value;
            StringBuilder text=new StringBuilder(m.getString("summary"));
            JSONArray decisions=m.getJSONArray("decisions"),actions=m.getJSONArray("actions");
            if(decisions.length()>0) text.append("\n\nDecisions");
            for(int i=0;i<decisions.length();i++) text.append("\n• ").append(decisions.getString(i));
            if(actions.length()>0) text.append("\n\nActions");
            for(int i=0;i<actions.length();i++){
                JSONObject x=actions.getJSONObject(i);
                text.append("\n• ").append(x.getString("task"));
                if(!x.getString("owner").isEmpty()) text.append(" · ").append(x.getString("owner"));
                if(!x.getString("due").isEmpty()) text.append(" · ").append(x.getString("due"));
            }
            d.detail("Meeting minutes",text.toString());
        });
    }
}
