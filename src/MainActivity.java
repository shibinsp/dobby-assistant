package app.uprex.dobby;

import android.app.*;
import android.os.Bundle;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final ExecutorService worker = Executors.newSingleThreadExecutor();
    static final Assistant assistant = new Assistant();
    static volatile boolean foregroundBusy;
    Memory memory;
    boolean dark;
    int paper, primary, secondary, accent, tint;

    static final float[] SIZES={1,1.15f,1.3f};
    @Override protected void attachBaseContext(Context base) {
        android.content.res.Configuration c=new android.content.res.Configuration();
        int size=Math.max(0,Math.min(2,base.getSharedPreferences("memory",0).getInt("textSize",0)));
        c.fontScale=base.getResources().getConfiguration().fontScale*SIZES[size];
        super.attachBaseContext(size==0?base:base.createConfigurationContext(c));
    }
    void colors() {
        dark=Look.night(this);
        setTheme(dark?android.R.style.Theme_Material_NoActionBar:android.R.style.Theme_Material_Light_NoActionBar);
        paper=Look.paper(dark);
        primary=dark?0xfff2f7f6:0xff101d1a;
        secondary=dark?0xffb4c2c0:0xff475752;
        accent=dark?0xff8ce6cd:0xff0c6351;
        tint=dark?0x2e8ce6cd:0x2e0f8a70;
        // The page draws behind the system bars, so the glow reaches the top edge.
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarContrastEnforced(false);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    Dashboard dashboard;
    Button wake;
    TextView summary;
    String displayed="";
    final BroadcastReceiver changes=new BroadcastReceiver() {
        public void onReceive(Context context,Intent intent) {
            refresh();
            if(dashboard.selected==1 && dashboard.revision!=Recap.revision && !Meeting.active && !Meeting.processing) dashboard.open(1);
        }
    };
    TextView answer, status, source;
    EditText question;
    Button talk, ask, load;
    Switch male,fast;
    android.net.Uri photo;
    String retry="";
    Ledger ledger;
    boolean busy;
    File snapshot;

    int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    <T extends TextView> T add(LinearLayout parent, T v, String label, int size) {
        v.setText(label);
        v.setTextSize(size);
        v.setTextColor(size<=13?secondary:primary);
        if(v instanceof EditText) ((EditText)v).setHintTextColor(secondary);
        if(v instanceof Switch) {
            Switch control=(Switch)v;
            control.setMinHeight(dp(44));
            int[][] states={{android.R.attr.state_checked},{}};
            control.setThumbTintList(new android.content.res.ColorStateList(states,new int[]{dark?0xff84dcc4:0xff14806a,dark?0xff8b9893:0xfffafafa}));
            control.setTrackTintList(new android.content.res.ColorStateList(states,new int[]{dark?0xff2f5a4f:0xff9fd6c7,dark?0xff39433f:0xffc3ccc8}));
        }
        v.setAllCaps(false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1,-2);
        params.setMargins(v instanceof Button && !(v instanceof CompoundButton)?dp(3):0,dp(10),v instanceof Button && !(v instanceof CompoundButton)?dp(3):0,dp(4));
        parent.addView(v,params);
        return v;
    }
    Button button(LinearLayout parent,String label, int color, Runnable action) {
        Button b = add(parent,new Button(this),label,16);
        boolean filled=color==0xff08695f,danger=color==0xff49333c;
        int fill=danger?(dark?0x40ff8a80:0x26d23a2e):tint;
        b.setTextColor(filled?Color.WHITE:danger?(dark?0xffffb8b2:0xffa8322a):accent);
        b.setTextSize(15);
        b.setTypeface(Look.medium());
        b.setLetterSpacing(0);
        b.setMinHeight(dp(50));b.setMinimumHeight(dp(50));
        b.setStateListAnimator(null);b.setElevation(0);
        b.setPadding(dp(16),dp(8),dp(16),dp(8));
        b.setBackground(Look.press(filled?Look.brand(dp(25)):Look.round(fill,dp(25)),Look.fade(filled?Color.WHITE:accent,50)));
        b.setOnClickListener(v -> action.run());
        return b;
    }
    @Override public void onCreate(Bundle state) {
        colors();
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        LinearLayout screen = new LinearLayout(this);
        screen.setOrientation(LinearLayout.VERTICAL);
        screen.setPadding(dp(22),dp(16),dp(22),dp(32));
        add(screen,new TextView(this),"Preferences",24).setTypeface(Typeface.DEFAULT_BOLD);
        memory=new Memory(this);
        Chats.init(this);
        assistant.load(memory.store);
        if(!memory.store.contains("tracking")) memory.store.edit().putLong("tracking",System.currentTimeMillis()).apply();
        wake=button(screen,"Start listening",0xff08695f,this::toggleWake);
        Switch capture=add(screen,new Switch(this),"Auto-capture spoken tasks",15);
        capture.setChecked(memory.store.getBoolean("capture",false));
        capture.setOnCheckedChangeListener((v,value)->{
            memory.store.edit().putBoolean("capture",value).apply();
            if(Listener.running) {
                stopService(new Intent(this,Listener.class));
                wake.postDelayed(()->{if(hasWindowFocus() && !Listener.running) toggleWake();},500);
            }
        });
        add(screen,new TextView(this),"Create reminders from spoken commitments. Review them in Tasks.",13);
        summary=button(screen,"Tasks & memory",0xff25475f,this::entries);
        fast=add(screen,new Switch(this),"",15);
        fast.setOnCheckedChangeListener((v,value)->mode(value?"fast":"smart"));
        mode(memory.store.getString("mode",memory.store.getBoolean("lightChat",true)?"fast":"smart"));
        boolean base=memory.store.getBoolean("lightSpeech",true);
        Switch speech=add(screen,new Switch(this),speechTitle(base),15);
        speech.setChecked(base);
        boolean tamil=memory.store.getBoolean("tamilInput",false);
        Switch language=add(screen,new Switch(this),tamil?"Tamil input":"Detect English or Tamil",15);
        language.setChecked(tamil);
        worker.execute(()->assistant.selectSpeech(base,tamil));
        language.setOnCheckedChangeListener((v,value)->{
            memory.store.edit().putBoolean("tamilInput",value).apply();
            language.setText(value?"Tamil input":"Detect English or Tamil");
            boolean light=speech.isChecked();
            worker.execute(()->assistant.selectSpeech(light,value));
        });
        speech.setOnCheckedChangeListener((v,value)->{
            memory.store.edit().putBoolean("lightSpeech",value).apply();
            speech.setText(speechTitle(value));
            boolean forceTamil=language.isChecked();
            worker.execute(()->assistant.selectSpeech(value,forceTamil));
        });
        status = add(screen,new TextView(this),"",14);
        status.setTextColor(accent);
        answer = add(screen,new TextView(this),"Hi, I’m Dobby. How can I help?",20);
        answer.setMinLines(3);
        question = add(screen,new EditText(this),"",17);
        question.setHint("Ask in English or Tamil");
        question.setMaxLines(4);
        question.setAllCaps(false);
        talk = button(screen,"பேசுங்கள்   ·   Speak",0xff08695f,this::converse);
        ask = button(screen,"கேளுங்கள்   ·   Ask",0xff25475f,this::submit);
        male = add(screen,new Switch(this),"Female voice",16);
        SharedPreferences settings = getPreferences(0);
        male.setOnCheckedChangeListener((button,value) -> {
            male.setText(value ? "Male voice" : "Female voice");
            settings.edit().putBoolean("male",value).apply();
        });
        male.setChecked(settings.getBoolean("male",false));
        button(screen,"Preview voice",0xff1a3647,() -> {
            if (busy) return;
            int sid = male.isChecked()?1:0;
            run("Speaking…",() -> assistant.speak("Hi, I’m Dobby. How can I help?",sid));
        });
        source = add(screen,new TextView(this),"BrightERP  ·  No snapshot",14);
        snapshot = new File(getFilesDir(),"ledger.json");
        if (snapshot.exists()) {
            try {
                ledger = new Ledger(new String(Files.readAllBytes(snapshot.toPath()),StandardCharsets.UTF_8));
                source.setText(ledger.stamp);
            } catch(Exception e) { source.setText("Please reimport the BrightERP snapshot"); }
        }
        load = button(screen,"Import BrightERP JSON",0xff1a3647,() ->
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),1));
        button(screen,"Test Tamil recognition",0xff1a3647,() -> {
            if (busy) return;
            int sid = male.isChecked()?1:0;
            run("Testing voice and recognition…",() -> {
                String phrase = "இன்று எவ்வளவு விற்பனை நடந்தது?";
                byte[] bytes;
                try (InputStream input=getAssets().open("test"+sid+".pcm")) {
                    bytes=new byte[input.available()];
                    new DataInputStream(input).readFully(bytes);
                }
                float[] sample=new float[bytes.length/4];
                java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(sample);
                String heard = assistant.transcribe(sample);
                runOnUiThread(() -> answer.setText(phrase+"\nWhisper · "+heard));
            });
        });
        add(screen,new TextView(this),"English voices by Piper (Ryan and Lessac). Tamil test voice by Sulabh Katiyar / AI4Bharat Rasa (CC BY 4.0), Geode conversion, Vocos (MIT)",12);
        assistant.dir = getExternalFilesDir(null);
        Archive.update(this);
        dashboard=new Dashboard(this,screen);
        status.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable text){status.setVisibility(text.length()==0?View.GONE:View.VISIBLE);}
        });
        IntentFilter events=new IntentFilter(Memory.CHANGE);
        events.addAction(Listener.UPDATE);
        if(android.os.Build.VERSION.SDK_INT>=33) registerReceiver(changes,events,RECEIVER_NOT_EXPORTED);
        else registerReceiver(changes,events);
        refresh();
        Reminders.schedule(this);
    }

    /** fast and smart run on this phone; agent sends each request to the paired Mac. */
    void mode(String name) {
        boolean light=!name.equals("smart");
        memory.store.edit().putString("mode",name).putBoolean("lightChat",light).apply();
        fast.setOnCheckedChangeListener(null);
        fast.setChecked(light);fast.setText(modelTitle(light));
        fast.setOnCheckedChangeListener((v,value)->mode(value?"fast":"smart"));
        worker.execute(()->assistant.select(light));
        if(dashboard!=null) dashboard.refresh();
    }
    void send(String text) {question.setText(text);submit();}
    /** Opens a prepared action after the user taps it. */
    void act(Handoff h) {
        if(h.uri.equals("dobby:online")) {memory.store.edit().putBoolean("online",true).apply();Trail.add(this,"Turned on internet access");send(h.text);return;}
        if(!h.kind.isEmpty()) memory.store.edit().putString("favourite."+h.kind,h.label).apply();
        if(h.uri.equals("dobby:say")) {send(h.text);return;}
        if(h.uri.startsWith("dobby:paper:")) {dashboard.paper(h.uri.substring(12));return;}
        if(h.uri.equals("dobby:notices")) {
            memory.store.edit().putBoolean("notices",true).apply();
            if(Inbox.live!=null) {send(h.text);return;}
            dashboard.detail("One more step","Switch on Dobby in the list that opens next, then come back and ask again.");
            startActivity(new Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            return;
        }
        if(h.uri.startsWith("dobby:app:")) {
            if(Apps.launch(this,h.uri.substring(10))) Trail.add(this,h.label); else dashboard.detail(h.label,"This app could not be opened.");
            return;
        }
        if(h.uri.startsWith("dobby:reply:")) {
            boolean sent=!h.used && Apps.send(this,h.uri.substring(12),h.text);
            if(sent) {h.used=true;Trail.add(this,h.note.split("\n")[0].replaceAll(":$","")+" · sent");}
            Chat.add(false,sent?"Sent.":h.used?"That reply was already sent.":"That message is no longer in your notifications, so I couldn’t reply.");
            dashboard.refresh();
            return;
        }
        if(h.uri.equals("dobby:location")) {
            if(checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)==0) {send(h.text);return;}
            retry=h.text;
            requestPermissions(new String[]{android.Manifest.permission.ACCESS_COARSE_LOCATION},11);
            return;
        }
        Intent open;
        if(h.uri.equals("dobby:share")) open=Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,h.text),"Send with");
        else if(h.uri.startsWith("dobby:share:")) {
            open=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,h.text);
            if(getPackageManager().getLaunchIntentForPackage(h.uri.substring(12))!=null) open.setPackage(h.uri.substring(12)); else open=Intent.createChooser(open,"Send with");
        }
        else if(h.uri.equals("dobby:event")) {
            long start;
            try {start=Memory.due(h.text,java.time.ZonedDateTime.now());} catch(IllegalArgumentException e) {start=System.currentTimeMillis()+3600000;}
            open=new Intent(Intent.ACTION_INSERT,android.provider.CalendarContract.Events.CONTENT_URI).putExtra(android.provider.CalendarContract.Events.TITLE,Handoff.subject(h.text))
                .putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME,start).putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME,start+3600000);
        }
        else if(h.uri.startsWith("mailto:")) open=new Intent(Intent.ACTION_SENDTO,android.net.Uri.parse(h.uri)).putExtra(Intent.EXTRA_TEXT,h.text);
        else open=new Intent(h.uri.startsWith("tel:")?Intent.ACTION_DIAL:Intent.ACTION_VIEW,android.net.Uri.parse(h.uri));
        try {startActivity(open);Trail.add(this,h.label+" · "+h.note.split("\n")[0]);}
        catch(ActivityNotFoundException e) {dashboard.detail(h.label,"No app on this phone can open this.");}
    }
    void camera() {
        ContentValues row=new ContentValues();
        row.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME,"dobby-"+System.currentTimeMillis()+".jpg");
        row.put(android.provider.MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
        photo=getContentResolver().insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,row);
        try {startActivityForResult(new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE).putExtra(android.provider.MediaStore.EXTRA_OUTPUT,photo)
            .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION),12);}
        catch(ActivityNotFoundException e) {getContentResolver().delete(photo,null,null);dashboard.detail("Camera","No camera app is available.");}
    }
    /** Answers a question about a picture on this phone. Pictures taken here are deleted afterwards. */
    void look(android.net.Uri image,boolean temporary) {
        if(busy) return;
        String typed=question.getText().toString().trim(),ask=typed.isEmpty()?"What is in this photo?":typed;
        question.setText("");
        run("Looking at the photo…",()->{
            int chat=Chat.current();
            Chat.add(true,"Photo · "+ask);
            runOnUiThread(dashboard::refresh);
            String reply;
            try {
                Bitmap picture=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),image),(decoder,info,source)->{
                    int side=Math.max(info.getSize().getWidth(),info.getSize().getHeight());
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    if(side>768) decoder.setTargetSize(Math.max(1,info.getSize().getWidth()*768/side),Math.max(1,info.getSize().getHeight()*768/side));
                });
                ByteArrayOutputStream jpeg=new ByteArrayOutputStream();
                picture.compress(Bitmap.CompressFormat.JPEG,88,jpeg);
                reply=assistant.look(jpeg.toByteArray(),ask);
            } catch(Exception | LinkageError e) {
                android.util.Log.e("Dobby","Photo failed "+e.getClass().getSimpleName()+" "+e.getMessage());
                reply="I couldn’t read that photo on this phone.";
            } finally {if(temporary) getContentResolver().delete(image,null,null);}
            Chat.answer(chat,reply,null);
            runOnUiThread(dashboard::refresh);
        });
    }

    String modelTitle(boolean fast) {
        return fast?"Light chat · Qwen 0.6B":"Standard chat · Gemma 4 E2B";
    }
    String speechTitle(boolean base) {
        return base?"Fast speech · Whisper Base":"Standard speech · Whisper Small";
    }
    void refresh() {
        if(dashboard!=null) dashboard.mic();
        wake.setContentDescription(Listener.running?"Stop listening for Hi Dobby":"Start listening for Hi Dobby");
        if(!busy) status.setText(Listener.running?Listener.state:"");
        summary.setText("Add or edit tasks");
        if(!displayed.equals(Listener.last)) {
            displayed=Listener.last;
            // Something Dobby saved by itself; conversation replies are shown as chat.
            if(!displayed.isEmpty() && Work.visible) Toast.makeText(this,displayed,Toast.LENGTH_LONG).show();
        }
        if(dashboard!=null) dashboard.refresh();
    }
    boolean ensureNotifications(int code) {
        if(android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=0) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},code);
            return false;
        }
        return true;
    }
    void toggleWake() {
        Intent service=new Intent(this,Listener.class);
        if(Listener.running) {
            memory.store.edit().putBoolean("wakeOn",false).apply();
            assistant.hush();
            stopService(service);
            return;
        }
        if(!ensureNotifications(3)) return;
        if(checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=0) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},3);
            return;
        }
        memory.store.edit().putBoolean("wakeOn",true).apply();
        startForegroundService(service);
    }
    /** Android only lets the microphone start while Dobby is open, so listening resumes here. */
    void resumeWake() {
        if(!Listener.running && memory.store.getBoolean("wakeOn",true) && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)==0
            && (android.os.Build.VERSION.SDK_INT<33 || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)==0)) toggleWake();
    }
    void entries() {
        entries("");
    }
    void entries(String initial) {
        if(!ensureNotifications(4)) return;
        Panel.reminder(this,initial);
    }

    void mac(android.net.Uri file) {
        String prompt=question.getText().toString().trim();
        if(file==null && prompt.isEmpty()) {question.setError("Enter your question above");return;}
        if(busy) return;
        answer.setText("Waiting for Mac…");
        java.util.concurrent.CompletableFuture.runAsync(()->{
            try {
                String value=file==null?Mac.request(this,"question",prompt.getBytes("UTF-8")):
                    file.equals(android.net.Uri.EMPTY)?Mac.request(this,"ping",new byte[0]):Mac.file(this,file);
                runOnUiThread(()->{answer.setText(value);dashboard.detail("Mac response",value);});
            } catch(Exception e) {
                runOnUiThread(()->dashboard.detail("Mac unavailable","Connect USB and start the Dobby Mac helper."));
            }
        });
    }
    @Override protected void onActivityResult(int code,int result,Intent data) {
        super.onActivityResult(code,result,data);
        if(code==12) {
            if(photo==null) return;
            if(result==RESULT_OK) look(photo,true); else getContentResolver().delete(photo,null,null);
            photo=null;
            return;
        }
        if (result != RESULT_OK || data == null) return;
        if(code==13) {look(data.getData(),false);return;}
        if(code==15) {dashboard.saveCopy(data.getData());return;}
        if(code==9){Archive.export(this,data.getData());return;}
        if(code==6) {mac(data.getData());return;}
        if(code==10) {dashboard.agent.upload(data.getData());return;}
        run("Reading…",() -> {
            try (InputStream stream = getContentResolver().openInputStream(data.getData())) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] block = new byte[8192];
                int count;
                while ((count=stream.read(block))!=-1) {
                    if (out.size()+count>8000000) throw new IOException("File too large");
                    out.write(block,0,count);
                }
                Ledger next = new Ledger(out.toString("UTF-8"));
                File tmp = new File(getFilesDir(),"ledger.tmp");
                Files.write(tmp.toPath(),out.toByteArray());
                if (!tmp.renameTo(snapshot)) throw new IOException("Import failed");
                runOnUiThread(() -> { ledger=next; source.setText(next.stamp); });
            }
        });
    }
    interface Task { void execute() throws Exception; }

    void setBusy(boolean active,String message) {
        busy = active;
        ask.setEnabled(!active);
        wake.setEnabled(!active || Listener.running);
        load.setEnabled(!active);
        if(dashboard!=null) {dashboard.controls();dashboard.waiting();}
        status.setText(message.isEmpty() && Listener.running?Listener.state:message);
    }
    void run(String operation,Task task) {
        foregroundBusy=true;
        setBusy(true,operation);
        worker.submit(() -> {
            String result = "";
            try { task.execute(); }
            catch (Exception | LinkageError e) {
                result = operation + " failed · " + e.getClass().getSimpleName();
                android.util.Log.e("Dobby",result);
            }
            String message = result;
            foregroundBusy=false;
            runOnUiThread(() -> setBusy(false,message));
        });
    }
    void newChat() {
        assistant.hush();
        if(Listener.conversing) startService(new Intent(this,Listener.class).setAction(Listener.QUIET));
        Chat.clear();
        question.setText("");
        answer.setText("");
        dashboard.open(0);
    }
    /** Starts a spoken conversation, or ends the one in progress. */
    void converse() {
        Intent service=new Intent(this,Listener.class);
        if(Listener.conversing) {startService(service.setAction(Listener.QUIET));return;}
        if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO},2);
            return;
        }
        if(busy || Meeting.active) return;
        startForegroundService(service.setAction(Listener.TALK));
    }
    @Override public void onRequestPermissionsResult(int code,String[] names,int[] granted) {
        super.onRequestPermissionsResult(code,names,granted);
        if(code==8) {
            if(granted.length>0 && granted[0]==0) dashboard.followups();
            else dashboard.detail("Calendar","Access is off. You can enable it later in Settings.");
            return;
        }
        if(code==17) {if(granted.length==0 || granted[0]!=0) dashboard.detail("Microphone","Dobby needs the microphone to learn your voice.");return;}
        if(code==16) {
            boolean on=granted.length>0 && granted[0]==0;
            memory.store.edit().putBoolean("watchMeet",on).apply();
            Watch.schedule(this);
            dashboard.panel(10);
            if(!on) dashboard.detail("Calendar","Dobby needs calendar access to warn you before events.");
            return;
        }
        if(code==11) {
            if(granted.length>0 && granted[0]==0) send(retry);
            else dashboard.detail("Location","Location is off. You can still ask with a place name, such as “weather in Chennai”.");
            return;
        }
        if (code==2 && granted.length>0 && granted[0]==0) converse();
        if(granted.length>0 && granted[0]==0) {
            if(code==3) toggleWake();
            if(code==4) entries();
            Reminders.schedule(this);
        } else status.setText("Enable notifications and microphone in Android settings");
    }
    /** Sends the typed message. Anything Dobby is saying stops first; typed questions get a silent reply. */
    void submit() {submit(0);}
    private void submit(int tries) {
        String text = question.getText().toString().trim();
        if(text.isEmpty() || isDestroyed()) return;
        if(busy) {
            assistant.hush();
            if(tries<200) question.postDelayed(()->submit(tries+1),200);
            return;
        }
        question.setText("");
        run("Thinking…",() -> {
            Chat.respond(this,memory,assistant,text);
            runOnUiThread(() -> {ensureNotifications(5);dashboard.refresh();});
        });
        question.postDelayed(dashboard::refresh,150);
    }
    /** Opens the screen chosen on the home-screen widget. */
    void route() {
        String target=WidgetAction.target;
        WidgetAction.target=null;
        if(target==null || dashboard==null) return;
        if(target.equals("brief")) {dashboard.open(0);send("Brief me");}
        else if(target.equals("tasks")) dashboard.open(4);
        else if(target.equals("meet")) dashboard.open(1);
        else {
            dashboard.open(0);
            if(target.equals("voice") && !Listener.conversing) converse();
        }
    }
    /** Opens the place a notification points to, once. */
    private void arrive(Intent i) {
        String place=i.getStringExtra("open");
        if(place==null || (i.getFlags()&Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)!=0) return;
        i.removeExtra("open");
        WidgetAction.target=place;
    }
    @Override protected void onNewIntent(Intent i) {super.onNewIntent(i);setIntent(i);arrive(i);}
    @Override protected void onStart() {super.onStart();arrive(getIntent());}
    @Override protected void onResume() { super.onResume(); Work.visible=true; resumeWake(); route(); }
    @Override protected void onPause() { Work.visible=false; super.onPause(); }
    @Override protected void onDestroy() {
        unregisterReceiver(changes);
        super.onDestroy();
    }
}
