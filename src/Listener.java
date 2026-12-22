package app.uprex.dobby;

import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.nio.file.Files;
import java.util.Arrays;


public class Listener extends Service {
    static volatile boolean running;
    static volatile String state="Off";
    static volatile String last="";
    static final String STOP="stop";
    static final String UPDATE="app.uprex.dobby.LISTENER";
    volatile boolean stopped;
    PowerManager.WakeLock lock;
    NotificationManager notifications;
    Memory memory;
    Thread thread;
    boolean meetingOnly;
    static volatile boolean tap;
    final java.util.concurrent.atomic.AtomicBoolean background=new java.util.concurrent.atomic.AtomicBoolean();
    static final String TALK="dobby.talk", QUIET="dobby.quiet";
    /** True from the wake phrase or a tap until the conversation ends. */
    static volatile boolean conversing;
    volatile boolean talkOnly;
    int misses;
    BitmapCache icon;
    static class BitmapCache {
        android.graphics.Bitmap picture;
        BitmapCache(Context c){
            picture=Mark.bitmap(128,false);
        }
    }

    @Override public IBinder onBind(Intent i) {return null;}
    @Override public void onCreate() {
        super.onCreate();
        memory=new Memory(this);
        icon=new BitmapCache(this);
        notifications=getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel("listen","Listening",NotificationManager.IMPORTANCE_LOW));
        lock=getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Dobby:Listener");
    }
    void show(String text) {
        if(stopped) return;
        state=text;
        Intent stop=new Intent(this,Listener.class).setAction(STOP);
        Notification n=new Notification.Builder(this,"listen")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("Dobby · "+text)
            .setContentText("On-device microphone · Tap Stop to turn off")
            .setLargeIcon(icon.picture)
            .setContentIntent(Reminders.open(this)).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(new Notification.Action.Builder(null,"Stop",
                PendingIntent.getService(this,0,stop,Reminders.FLAGS)).build()).build();
        startForeground(1,n);
        sendBroadcast(new Intent(UPDATE).setPackage(getPackageName()));
    }
    @Override public int onStartCommand(Intent i,int flags,int startId) {
        if(i!=null && TALK.equals(i.getAction())) {
            tap=true;
            if(thread==null) talkOnly=!memory.store.getBoolean("wakeOn",false);
        } else if(i!=null && i.getAction()==null) talkOnly=false;
        if(i!=null && QUIET.equals(i.getAction())) {
            conversing=false;tap=false;
            MainActivity.assistant.hush();
            if(thread==null) stopSelf();
            return START_NOT_STICKY;
        }
        if(i!=null && Meeting.START.equals(i.getAction())) {
            tap=false;
            Meeting.active=true;
            meetingOnly=thread==null;
        }
        if(i!=null && Meeting.END.equals(i.getAction())) Meeting.active=false;
        if(i!=null && STOP.equals(i.getAction())) {
            stopped=true;
            memory.store.edit().putBoolean("wakeOn",false).apply();
            MainActivity.assistant.hush();
            stopSelf();
            return START_NOT_STICKY;
        }
        if(thread==null) {
            running=true;
            show("Starting…");
            DobbyWidget.refresh(this);
            lock.acquire();
            thread=new Thread(this::listen,"Dobby microphone");
            thread.start();
        }
        return START_NOT_STICKY;
    }

    static KeywordSpotter detector(Context c) {
        KeywordSpotterConfig cfg=new KeywordSpotterConfig();
        OnlineModelConfig model=cfg.getModelConfig();
        model.setNumThreads(1);
        model.getTransducer().setEncoder("wake/encoder.onnx");
        model.getTransducer().setDecoder("wake/decoder.onnx");
        model.getTransducer().setJoiner("wake/joiner.onnx");
        model.setTokens("wake/tokens.txt");
        cfg.setKeywordsFile("wake/keywords.txt");
        cfg.setKeywordsThreshold(.05f);
        cfg.setKeywordsScore(3f);
        return new KeywordSpotter(c.getAssets(),cfg);
    }
    static boolean detected(KeywordSpotter spotter,OnlineStream stream,float[] frame) {
        stream.acceptWaveform(frame,16000);
        while(spotter.isReady(stream)) {
            spotter.decode(stream);
            if(!spotter.getResult(stream).getKeyword().isEmpty()) return true;
        }
        return false;
    }
    void listen() {
        KeywordSpotter spotter=null;
        Vad vad=null;
        try {
            spotter=detector(this);
            VadModelConfig config=new VadModelConfig();
            SileroVadModelConfig silero=config.getSileroVadModelConfig();
            silero.setModel("wake/silero.onnx");
            silero.setThreshold(0.38f);
            silero.setMinSilenceDuration(0.95f);
            silero.setMinSpeechDuration(0.20f);
            silero.setMaxSpeechDuration(15f);
            vad=new Vad(getAssets(),config);
            MainActivity.worker.submit(()->{
                try {MainActivity.assistant.dir=getExternalFilesDir(null);MainActivity.assistant.warm();}
                catch(Exception | LinkageError e) {android.util.Log.w("Dobby","Warm-up failed "+e.getClass().getSimpleName());}
            });
            while(!stopped) {
                if(Meeting.active) {
                    Meeting.record(this);
                    if(meetingOnly) break;
                    continue;
                }
                if(MainActivity.foregroundBusy) {Thread.sleep(200);continue;}
                if(talkOnly && !tap && !conversing) break;
                capture(spotter,vad);
            }
        } catch(InterruptedException ignored) {
        } catch(Exception | LinkageError e) {
            last="Listening stopped · "+e.getClass().getSimpleName();
            android.util.Log.e("Dobby",last);
        } finally {
            if(spotter!=null) spotter.release();
            if(vad!=null) vad.release();
            stopSelf();
        }
    }
    void capture(KeywordSpotter spotter,Vad vad) throws Exception {
        boolean auto=memory.store.getBoolean("capture",false);
        boolean save=memory.store.getBoolean("voiceLog",false);
        boolean follow=conversing;
        String ready=follow?"Listening · Go ahead":"Say “Hi Dobby”"+(save?" · Highlights on":auto?" · Tasks on":"");
        if(!state.equals(ready))show(ready);
        AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,
            AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,
            Math.max(32768,AudioRecord.getMinBufferSize(16000,16,2)));
        Wake wake=new Wake(spotter,memory.store.getString("wakeExtra",""));
        float[] clip=null;
        // Keep the onset of quiet words before the detector crosses its threshold.
        float[] recent=new float[18*16000];
        long samplesSeen=0;
        vad.reset();
        short[] input=new short[1600];
        float[] frame=new float[1600];
        boolean awake=follow;
        boolean called=false;
        int wait=0;
        try {
            mic.startRecording();
            while(!stopped && !MainActivity.foregroundBusy && !Meeting.active) {
                int count=mic.read(input,0,input.length);
                if(count<=0) throw new IOException("Microphone unavailable");
                if(count<frame.length) Arrays.fill(frame,count,frame.length,0);

                for(int j=0;j<count;j++) {
                    frame[j]=input[j]/32768f;

                }
                if(!awake && (wake.push(frame) || tap)) {
                    boolean tapped=tap;
                    tap=false;
                    conversing=true;
                    misses=0;
                    android.util.Log.i("DobbyWake","Conversation opened");
                    Voice.light(this);
                    awake=true;
                    called=!tapped;
                    // Keep the moment before the wake phrase was recognised, so a question asked in the same breath is whole.
                    int keep=tapped?0:(int)Math.min(samplesSeen,14*1600);
                    float[] before=new float[keep];
                    for(int k=0;k<keep;k++) before[k]=recent[(int)((samplesSeen-keep+k)%recent.length)];
                    System.arraycopy(before,0,recent,0,keep);
                    samplesSeen=keep;
                    vad.reset();
                    for(int k=0;k+1600<=keep;k+=1600) vad.acceptWaveform(Arrays.copyOfRange(before,k,k+1600));
                    wait=0;
                    show("Listening · How can I help?");
                }
                if(awake && !conversing) return;
                if(auto!=memory.store.getBoolean("capture",false) || save!=memory.store.getBoolean("voiceLog",false)) return;
                System.arraycopy(frame,0,recent,(int)(samplesSeen%recent.length),frame.length);
                samplesSeen+=frame.length;
                if(!awake && !auto && !save) continue;
                vad.acceptWaveform(frame);
                if(!vad.empty()) {
                    SpeechSegment segment=vad.front();
                    long start=Math.max(Math.max(0,segment.getStart()-4800),samplesSeen-recent.length);
                    int length=(int)(samplesSeen-start);
                    if(length<=0) clip=segment.getSamples();
                    else {
                        clip=new float[length];
                        int index=(int)(start%recent.length);
                        int first=Math.min(length,recent.length-index);
                        System.arraycopy(recent,index,clip,0,first);
                        System.arraycopy(recent,0,clip,first,length-first);
                    }
                    vad.pop();
                    break;
                }
                if(awake && ++wait>=90 && !vad.isSpeechDetected()) {
                    conversing=false;
                    android.util.Log.i("DobbyWake","Conversation closed after silence");
                    return;
                }
            }
        } finally {mic.release();wake.release();}
        if(stopped || Meeting.active || MainActivity.foregroundBusy || clip==null || clip.length<6400) return;
        boolean command=awake;
        // Only the wake phrase itself was said: greet at once instead of transcribing it.
        boolean greet=called && clip.length<37000;
        float[] audio=clip;
        if(!command && !background.compareAndSet(false,true))return;
        if(command)show("Understanding…");
        java.util.concurrent.Future<?> pending=MainActivity.worker.submit(() -> {
            try {
                if(stopped)return;
                Assistant ai=MainActivity.assistant;
                ai.dir=getExternalFilesDir(null);
                int chat=Chat.current();
                String text=greet?"Hi Dobby":ai.transcribe(audio);
                android.util.Log.i("DobbyWake",(command?"Heard request ":"Heard speech ")+audio.length/16+" ms");
                if(stopped)return;
                if(text.isEmpty()){
                    if(command && ++misses>1) conversing=false;
                    return;
                }
                // The detector can miss a phrase that runs into the request, but the words are clear in the text.
                boolean direct=command || Chat.called(text);
                if(direct && !command) {
                    MainActivity.foregroundBusy=true;  // Pauses the microphone so Dobby does not hear itself.
                    conversing=true;
                    android.util.Log.i("DobbyWake","Conversation opened from text");
                    Voice.light(this);
                }
                if(!direct && save && memory.store.getBoolean("voiceLog",false)) Recap.save(memory,text);
                if(!direct && (!auto || !memory.store.getBoolean("capture",false))) return;
                if(!direct) {
                    String saved=memory.handle(text,true);
                    if(saved==null || stopped) return;
                    last=saved;
                    sendBroadcast(new Intent(UPDATE).setPackage(getPackageName()));
                    return;
                }
                misses=0;
                boolean bye=Chat.ends(Chat.strip(text));
                show("Thinking…");
                String response;
                if(bye) {response="Okay. Talk soon.";Chat.add(true,text);Chat.add(false,response);}
                else response=Chat.respond(this,memory,ai,text);
                if(stopped) return;
                show("Replying…");
                if(conversing && chat==Chat.current()) ai.speak(response,getSharedPreferences("MainActivity",0).getBoolean("male",false)?1:0);
                if(bye) conversing=false;
            } catch(Exception | LinkageError error) {
                last="Voice processing failed · "+error.getClass().getSimpleName();
                android.util.Log.e("Dobby",last,error);
                if(command) {conversing=false;Chat.add(false,"Sorry, something went wrong. Please try again.");}
            } finally {
                if(!command) {
                    background.set(false);
                    if(conversing) MainActivity.foregroundBusy=false;
                }
            }
        });
        if(command)pending.get();
    }
    @Override public void onDestroy() {
        stopped=true;
        Meeting.active=false;
        running=false;
        conversing=false;
        state="Off";
        tap=false;
        DobbyWidget.refresh(this);
        if(thread!=null) thread.interrupt();
        if(lock.isHeld()) lock.release();
        stopForeground(STOP_FOREGROUND_REMOVE);
        sendBroadcast(new Intent(UPDATE).setPackage(getPackageName()));
        super.onDestroy();
    }
}
