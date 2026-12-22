package app.uprex.dobby;

import android.content.*;
import android.media.*;
import java.io.*;
import java.nio.*;
import java.time.*;

final class Meeting {
    static volatile File current;
    static volatile boolean active,paused,discard;
    static volatile boolean processing;
    static final String START="meeting.start", END="meeting.end";
    static String title(File f) {
        return Instant.ofEpochMilli(Long.parseLong(f.getName().split("[.]")[0]))
            .atZone(ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd MMM · h:mm a"));
    }
    static File directory(Context c) {
        File directory=new File(c.getFilesDir(),"meetings");
        directory.mkdirs();
        return directory;
    }
    static void record(Listener service) throws Exception {
        File file=new File(directory(service),System.currentTimeMillis()+".meeting.pcm");
        AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
            AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,32768);
        current=file;paused=false;discard=false;
        service.show("Recording meeting");
        // An audible notice, finished before the microphone starts.
        ToneGenerator chime=new ToneGenerator(AudioManager.STREAM_NOTIFICATION,80);
        chime.startTone(ToneGenerator.TONE_PROP_BEEP2,300);
        Thread.sleep(400);
        chime.release();
        try(FileOutputStream out=new FileOutputStream(file)) {
            byte[] data=new byte[8000];
            mic.startRecording();
            while(active && !service.stopped && file.getUsableSpace()>200000000) {
                if(paused) {
                    mic.stop();
                    service.show("Recording paused");
                    while(paused && active && !service.stopped) Thread.sleep(150);
                    if(!active || service.stopped) break;
                    mic.startRecording();
                    service.show("Recording meeting");
                }
                int n=mic.read(data,0,data.length);
                if(n<=0) throw new IOException();
                out.write(data,0,n);
            }
        } finally {mic.release();active=false;paused=false;current=null;Recap.revision++;}
        if(discard) {discard=false;file.delete();Recap.revision++;Listener.last="Recording discarded";return;}
        if(!service.stopped && file.length()>16000) {
            service.show("Writing meeting notes");
            processing=true;
            try {
                MainActivity.worker.submit(()->transcribe(service.getApplicationContext(),file)).get();
            } finally {processing=false;}
        }
    }
    static void transcribe(Context c,File file) {
        Memory db=new Memory(c);
        Assistant ai=MainActivity.assistant;
        ai.dir=c.getExternalFilesDir(null);
        StringBuilder transcript=new StringBuilder();
        try(DataInputStream input=new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            long left=file.length();
            while(left>1) {
                int n=(int)Math.min(left,32000*12);
                byte[] bytes=new byte[n];
                input.readFully(bytes);
                left-=n;
                ShortBuffer pcm=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
                float[] samples=new float[n/2];
                float peak=0;
                for(int i=0;i<samples.length;i++) {
                    samples[i]=pcm.get()/32768f;
                    peak=Math.max(peak,Math.abs(samples[i]));
                }
                if(peak<0.012f) continue;
                String text=ai.transcribe(samples);
                if(text.isEmpty()) continue;
                transcript.append(text).append("\n");
                for(String sentence:text.split("(?<=[.!?]) +")) db.handle(sentence,true);
            }
            String note=transcript.length()==0?"No clear speech detected.":transcript.toString();
            java.nio.file.Files.write(new File(file+".txt").toPath(),note.getBytes("UTF-8"));
            Listener.last="Meeting saved · "+title(file);
            Recap.revision++;
            db.changed();
        } catch(Exception e) {Listener.last="Audio saved. Transcript unavailable.";}
    }
    static Thread player;
    static void play(File file) {
        if(player!=null && player.isAlive()) {player.interrupt();return;}
        player=new Thread(()->{
            AudioTrack track=new AudioTrack.Builder().setAudioFormat(new AudioFormat.Builder()
                .setSampleRate(16000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build()).setBufferSizeInBytes(32768).build();
            try(InputStream in=new FileInputStream(file)) {
                byte[] data=new byte[8192];
                int n;
                track.play();
                while(!Thread.currentThread().isInterrupted() && (n=in.read(data))>0) track.write(data,0,n);
                track.stop();
            } catch(IOException ignored) {} finally {track.release();}
        },"Meeting playback");
        player.start();
    }
}
