package app.uprex.dobby;
import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;
import java.time.*;
import org.json.*;
final class Archive {
    static final ScheduledExecutorService jobs=Executors.newSingleThreadScheduledExecutor();
    static ScheduledFuture<?> pending;
    static File file(Context c){return new File(c.getFilesDir(),"Dobby-year.zip");}
    static synchronized void update(Context c){
        Context app=c.getApplicationContext();
        if(pending!=null)pending.cancel(false);
        pending=jobs.schedule(()->{
            try{build(app);}catch(Exception e){new Memory(app).store.edit().putBoolean("backupError",true).apply();}
        },500,TimeUnit.MILLISECONDS);
    }
    static void build(Context c)throws Exception{
        long cutoff=LocalDate.now().minusDays(364).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Memory m=new Memory(c);
        JSONArray rows=new JSONArray();
        Map<String,?> prefs=m.store.getAll();
        for(Memory.Entry e:m.all()){
            JSONArray repeats=new JSONArray();
            for(Map.Entry<String,?> entry:prefs.entrySet())if(entry.getKey().startsWith("repeat."+e.id+".") && (Long)entry.getValue()>=cutoff)repeats.put(entry.getValue());
            if(e.created<cutoff && e.completed<cutoff && repeats.length()==0 && (e.done||e.due<cutoff))continue;
            rows.put(new JSONObject().put("text",e.text).put("created",e.created).put("due",e.due).put("completed",e.completed)
                .put("daily",e.daily).put("repeats",e.daily?Repeat.words(e.rule):"").put("done",e.done).put("repeatCompletions",repeats));
        }
        AtomicFile target=new AtomicFile(file(c));
        FileOutputStream output=target.startWrite();
        try{
            ZipOutputStream zip=new ZipOutputStream(output);
            zip.putNextEntry(new ZipEntry("tasks-and-notes.json"));
            zip.write(rows.toString(2).getBytes("UTF-8"));zip.closeEntry();
            for(File f:Recap.files(c)){
                if(f.lastModified()<cutoff||Recap.type(f).equals("Recording")||!Recap.note(f).isFile())continue;
                zip.putNextEntry(new ZipEntry("discussions/"+f.getName()+".txt"));
                java.nio.file.Files.copy(Recap.note(f).toPath(),zip);
                zip.closeEntry();
            }
            if(Board.file(c).isFile()){zip.putNextEntry(new ZipEntry("spaces.json"));java.nio.file.Files.copy(Board.file(c).toPath(),zip);zip.closeEntry();}
            zip.putNextEntry(new ZipEntry("about-you.json"));
            zip.write(new JSONObject().put("name",m.store.getString("name","")).put("about",m.store.getString("about","")).put("facts",new JSONArray(Facts.all(m.store))).toString(2).getBytes("UTF-8"));zip.closeEntry();
            for(Papers.Paper p:Papers.all(c)){
                if(p.at<cutoff)continue;
                zip.putNextEntry(new ZipEntry("documents/"+p.id+".txt"));zip.write((p.title+"\n\n"+p.text).getBytes("UTF-8"));zip.closeEntry();
            }
            for(File f:Chats.files()){
                if(f.lastModified()<cutoff)continue;
                zip.putNextEntry(new ZipEntry("chats/"+f.getName()));java.nio.file.Files.copy(f.toPath(),zip);zip.closeEntry();
            }
            zip.finish();zip.flush();target.finishWrite(output);zip.close();
            m.store.edit().putBoolean("backupError",false).apply();
        }catch(Exception e){target.failWrite(output);throw e;}
    }
    static void export(MainActivity a,android.net.Uri uri){
        jobs.execute(()->{
            try{
                build(a);
                try(OutputStream out=a.getContentResolver().openOutputStream(uri,"wt")){
                    java.nio.file.Files.copy(file(a).toPath(),out);
                }
                a.runOnUiThread(()->a.dashboard.detail("Backup saved","Your ZIP contains text and task records from up to 365 days."));
            }catch(Exception e){a.runOnUiThread(()->a.dashboard.detail("Export failed","Check free space and select a writable folder."));}
        });
    }
}
