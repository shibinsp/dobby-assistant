package app.uprex.dobby;

import java.time.*;
import java.util.*;

final class Journal {
    final Memory memory;
    final int[] discussions=new int[60];
    int activity(int day){return finished[day]+created[day]+notes[day]+discussions[day];}
    final int[] finished=new int[60], created=new int[60], notes=new int[60];
    final List<Memory.Entry> entries;
    final LocalDate today=LocalDate.now();
    Journal(Memory db) {
        memory=db;
        entries=db.all();
        for(java.io.File f:Recap.files(db.context))if(!Recap.type(f).equals("Recording"))count(discussions,f.lastModified());
        for(Memory.Entry e:entries) {
            count(e.due==0?notes:created,e.created);
            count(finished,e.completed);
        }
        for(Map.Entry<String,?> pair:db.store.getAll().entrySet())
            if(pair.getKey().startsWith("repeat.")) count(finished,(Long)pair.getValue());
    }
    int age(long time) {
        if(time<=0) return -1;
        return (int)(today.toEpochDay()-Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay());
    }
    void count(int[] series,long time) {
        int i=age(time);
        if(i>=0 && i<60) series[i]++;
    }
    String summary(int day) {
        StringBuilder s=new StringBuilder(day==0?"Today":day==1?"Yesterday":today.minusDays(day).toString());
        s.append(" · ").append(finished[day]).append(" completed, ").append(created[day])
            .append(" tasks added, ").append(notes[day]).append(" notes.");
        if(activity(day)==0)return "No recorded activity on this date.";
        if(discussions[day]>0) for(java.io.File file:Recap.files(memory.context)){
            if(age(file.lastModified())!=day||Recap.type(file).equals("Recording"))continue;
            try{s.append("\n").append(Recap.type(file)).append(" · ").append(Highlights.brief(Recap.read(Recap.note(file)),true));}catch(java.io.IOException ignored){}
        }
        Memory.Entry next=null;
        for(Memory.Entry e:entries) {
            if(age(e.created)==day && e.due>0)s.append("\nAdded · ").append(e.text);
            if(age(e.completed)==day) s.append("\nDone · ").append(e.text);
            if(age(e.created)==day && e.due==0) s.append("\n").append(e.text);
            if(next==null && e.due>0 && !e.done) next=e;
        }
        if(day==0 && next!=null) s.append(next.due<System.currentTimeMillis()?
            "\nOverdue. Finish or reschedule ":"\nNext · ").append(next.text);
        return s.toString();
    }
    String improvement() {
        int previous=0,current=0;
        for(int i=0;i<7;i++) {current+=finished[i];previous+=finished[i+7];}
        long since=memory.store.getLong("tracking",System.currentTimeMillis());
        if(age(since)<13) return "Tracking since "+Instant.ofEpochMilli(since).atZone(ZoneId.systemDefault()).toLocalDate()
            +". Weekly comparisons start after 14 days.";
        return current+" tasks finished over 7 days · "+previous+" the previous week.";
    }
}
