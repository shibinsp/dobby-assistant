package app.uprex.dobby;
import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
/** What Dobby did, newest first. Kept on this phone. */
final class Trail {
    private static File file(Context c){return new File(c.getFilesDir(),"activity.log");}
    static synchronized void add(Context c,String what){
        try {
            List<String> lines=lines(c);
            lines.add(System.currentTimeMillis()+"\t"+what.replaceAll("\\s+"," ").trim());
            if(lines.size()>300) lines=lines.subList(lines.size()-300,lines.size());
            Files.write(file(c).toPath(),lines,StandardCharsets.UTF_8);
        } catch(IOException | RuntimeException e) {android.util.Log.w("Dobby","Activity was not recorded");}
    }
    private static List<String> lines(Context c) throws IOException {
        File f=file(c);
        return f.isFile()?new ArrayList<>(Files.readAllLines(f.toPath(),StandardCharsets.UTF_8)):new ArrayList<>();
    }
    static synchronized List<String> recent(Context c){
        List<String> out=new ArrayList<>();
        try {
            DateTimeFormatter form=DateTimeFormatter.ofPattern("d MMM · h:mm a");
            for(String line:lines(c)) {
                String[] p=line.split("\t",2);
                if(p.length==2) out.add(0,Instant.ofEpochMilli(Long.parseLong(p[0])).atZone(ZoneId.systemDefault()).format(form)+"\n"+p[1]);
            }
        } catch(IOException | RuntimeException e) {android.util.Log.w("Dobby","Activity could not be read");}
        return out;
    }
    static synchronized void clear(Context c){file(c).delete();}
}
