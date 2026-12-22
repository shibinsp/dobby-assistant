package app.uprex.dobby;
import android.content.*;
import android.media.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.*;
import java.nio.file.Files;
import java.util.*;
/** The "Teach Dobby your voice" screen. Recordings stay in the app's private storage and are never exported. */
final class Train {
    static final int TAKES=20,NEAR=10,TAKE=38400,TALK=20*16000;
    static volatile boolean active;
    private final MainActivity a;
    private final Panel p;
    private TextView big,small;
    private ProgressBar bar;
    private Button go;
    private volatile boolean stop;
    static File folder(Context c){File f=new File(c.getFilesDir(),"voice");f.mkdirs();return f;}
    static boolean recorded(Context c){String[] n=folder(c).list();return n!=null&&n.length>0;}
    static void clear(Context c){File[] all=folder(c).listFiles();if(all!=null) for(File f:all) f.delete();}
    private Train(Dashboard d){
        a=d.a;p=new Panel(d,"Teach Dobby your voice");
        LinearLayout box=d.card(p.list);
        big=d.label(box,"Say “Hi Dobby” "+TAKES+" times",24,d.ink,true);
        small=d.label(box,"It takes about two minutes. Say it "+NEAR+" times holding the phone, "+(TAKES-NEAR)+" times from across the room, then talk normally for 20 seconds. Do it alone, so only your voice is learned.",15,d.soft,false);
        bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(TAKES+1);
        box.addView(bar,new LinearLayout.LayoutParams(-1,a.dp(20)));
        go=a.button(box,"Start",0xff08695f,this::press);
        d.label(p.list,"The recordings stay on this phone and are not part of any export. You can delete them at any time in Settings.",14,d.soft,false);
        p.setCanceledOnTouchOutside(false);
        p.setOnDismissListener(x->{stop=true;d.panel(0);});
        p.list.setKeepScreenOn(true);
        p.show();
    }
    static void open(Dashboard d){new Train(d);}
    private void press(){
        if(active) {stop=true;p.dismiss();return;}
        if(a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0) {a.requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},17);return;}
        if(Meeting.active||a.busy) {say("Dobby is busy","Finish the recording or answer first, then try again.",-1);return;}
        active=true;stop=false;go.setText("Stop");
        new Thread(this::work,"Dobby voice training").start();
    }
    private void say(String title,String detail,int done){
        a.runOnUiThread(()->{big.setText(title);small.setText(detail);if(done>=0) bar.setProgress(done);});
    }
    private void pause(long ms) throws InterruptedException {for(long t=0;t<ms&&!stop;t+=50) Thread.sleep(50);}
    /** Pauses listening, so the microphone is free, and always gives it back. */
    private void work(){
        MainActivity.foregroundBusy=true;
        String title="Training stopped",detail="Nothing was changed.";
        try {
            say("Get ready","Hold the phone as you normally do.",0);
            pause(1800);
            List<float[]> calls=new ArrayList<>();
            int missed=0;
            while(calls.size()<TAKES&&!stop) {
                if(calls.size()==NEAR&&missed<100) {
                    missed=100;  // Shown once; also restarts the count of misses.
                    for(int i=8;i>0&&!stop;i--) {say("Step back · "+i,"Put the phone down and stand 2 to 3 metres away. A beep means it’s time to speak.",NEAR);pause(1000);}
                }
                String count=(calls.size()+1)+" of "+TAKES;
                say("Say “Hi Dobby”",count,calls.size());
                float[] take=record(TAKE);
                if(stop) break;
                if(!heard(take)) {
                    if(++missed%100>=6) {title="I can’t hear you";detail="Check that nothing covers the microphone, then try again somewhere quieter.";return;}
                    say("I didn’t catch that","Try again, a little louder.",calls.size());
                    pause(1000);
                    continue;
                }
                calls.add(take);
                say("Got it",count,calls.size());
                pause(500);
            }
            if(stop) return;
            float quiet=1;
            for(float[] c:calls) quiet=Math.min(quiet,peaks(c)[c.length/1600/5]);
            float[] talk=null;
            for(int tries=0;talk==null&&!stop;tries++) {
                if(tries==3) {title="I didn’t hear you talk";detail="Dobby needs normal talk to avoid waking by mistake. Please try again closer to the phone.";return;}
                say(tries==0?"Now just talk":"I didn’t hear you. Try again","For 20 seconds, talk about anything, such as your day. Don’t say “Hi Dobby”.",TAKES);
                pause(2500);
                talk=record(TALK);
                if(!talking(talk,quiet)) talk=null;
            }
            if(stop) return;
            clear(a);
            for(int i=0;i<calls.size();i++) save(new File(folder(a),"call"+i+".pcm"),calls.get(i));
            save(new File(folder(a),"talk.pcm"),talk);
            a.runOnUiThread(()->bar.setIndeterminate(true));
            Tune.Result r;
            com.k2fsa.sherpa.onnx.KeywordSpotter spotter=Listener.detector(a);
            com.k2fsa.sherpa.onnx.OnlineRecognizer reader=null;
            try {
                reader=Tune.reader(a.getAssets(),"");
                r=Tune.learn(spotter,reader,calls,talk,s->say(s+"…","This takes about a minute. Keep this screen open.",-1));
            } finally {spotter.release();if(reader!=null) reader.release();}
            if(stop) return;
            String score="On recordings it hadn’t learned from, Dobby heard "+r.after+" of "+r.tests+" in quiet and "+r.afterTalk+" of "+r.tests+" with talking behind.";
            if(r.extra.isEmpty()) {title="Dobby already hears you well";detail=score+" Training found nothing better, so your settings are unchanged.";if(r.before+r.beforeTalk<r.tests*3/2) title="No improvement found";}
            else {
                a.memory.store.edit().putString("wakeExtra",r.extra).putString("wakeScore",(r.before+r.beforeTalk)+" to "+(r.after+r.afterTalk)+" of "+2*r.tests).commit();
                Trail.add(a,"Learned how you say “Hi Dobby”");
                title="Dobby learned your voice";
                detail=score+" Before training it was "+r.before+" and "+r.beforeTalk+"."+(r.wrongAfter>0?" It also woke "+r.wrongAfter+(r.wrongAfter==1?" time":" times")+" during your normal talk, the same as before or less.":"");
            }
        } catch(InterruptedException ignored) {
        } catch(Exception | LinkageError e) {
            android.util.Log.e("Dobby","Voice training failed",e);
            title="Training could not finish";detail="Nothing was changed. Please try again.";
        } finally {
            active=false;
            MainActivity.foregroundBusy=false;
            String t=title,s=detail;
            a.runOnUiThread(()->{bar.setIndeterminate(false);big.setText(t);small.setText(s);go.setText("Start again");});
        }
    }
    /** The loudness of each tenth of a second, lowest first. */
    private static float[] peaks(float[] x){
        float[] peaks=new float[x.length/1600];
        for(int i=0;i<peaks.length;i++) for(int j=0;j<1600;j++) peaks[i]=Math.max(peaks[i],Math.abs(x[i*1600+j]));
        Arrays.sort(peaks);
        return peaks;
    }
    /** Steady talk has few pauses, so it is compared with the quiet moments of the calls. */
    static boolean talking(float[] x,float quiet){
        float[] peaks=peaks(x);
        return peaks[peaks.length*7/10]>Math.max(.006f,quiet*1.8f);
    }
    /** Speech must stand clearly above the room. */
    static boolean heard(float[] x){
        float[] peaks=peaks(x);
        float room=peaks[peaks.length/5],top=peaks[peaks.length-2];
        return top>.008f&&top>room*2.5f;
    }
    private float[] record(int samples) throws Exception {
        ToneGenerator beep=new ToneGenerator(AudioManager.STREAM_MUSIC,60);
        beep.startTone(ToneGenerator.TONE_PROP_BEEP,100);
        Thread.sleep(260);
        beep.release();
        AudioRecord mic=null;
        // The listening service needs a moment to let go of the microphone.
        for(int i=0;i<10;i++) {
            mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,32768);
            if(mic.getState()==AudioRecord.STATE_INITIALIZED) break;
            mic.release();mic=null;Thread.sleep(150);
        }
        if(mic==null) throw new IOException("Microphone unavailable");
        try {
            mic.startRecording();
            short[] in=new short[1600];
            float[] out=new float[samples];
            int at=0;
            while(at<samples&&!stop) {
                int n=mic.read(in,0,Math.min(in.length,samples-at));
                if(n<=0) throw new IOException("Microphone unavailable");
                for(int i=0;i<n;i++) out[at++]=in[i]/32768f;
            }
            return out;
        } finally {mic.release();}
    }
    private static void save(File f,float[] x) throws IOException {
        ByteBuffer b=ByteBuffer.allocate(x.length*2).order(ByteOrder.LITTLE_ENDIAN);
        for(float v:x) b.putShort((short)Math.max(-32768,Math.min(32767,v*32768)));
        Files.write(f.toPath(),b.array());
    }
    /** The part of Settings that explains and removes what was learned. */
    static void settings(Dashboard d,LinearLayout box){
        MainActivity a=d.a;
        SharedPreferences s=a.memory.store;
        boolean learned=!s.getString("wakeExtra","").isEmpty();
        d.label(box,"“Hi Dobby” and your voice",15,d.accent,true);
        d.label(box,learned?"Learned from your voice. In its test, it went from hearing "+s.getString("wakeScore","")+"."
            :"If Dobby sometimes misses you, teach it how you say “Hi Dobby”. It takes about two minutes and stays on this phone.",14,d.soft,false);
        a.button(box,learned?"Teach Dobby again":"Teach Dobby your voice",learned?0:0xff08695f,()->open(d));
        if(learned) a.button(box,"Undo voice training",0,()->{s.edit().remove("wakeExtra").remove("wakeScore").commit();refresh();d.panel(0);});
        if(recorded(a)) a.button(box,"Delete training recordings",0,()->{clear(a);Toast.makeText(a,"Recordings deleted. Dobby keeps what it learned.",Toast.LENGTH_LONG).show();d.panel(0);});
    }
    /** Makes the listening service pick up the change. */
    private static void refresh(){
        if(MainActivity.foregroundBusy) return;
        MainActivity.foregroundBusy=true;
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->MainActivity.foregroundBusy=false,500);
    }
}
