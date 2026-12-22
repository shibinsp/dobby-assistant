package app.uprex.dobby;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.os.*;
import android.view.*;
import android.widget.*;
/** Turns the screen on for "Hi Dobby". It can sit above the lock screen, so it never shows chat, tasks or notes. */
public final class Voice extends Activity {
    private static final int NOTICE=77;
    private final Handler clock=new Handler(Looper.getMainLooper());
    private TextView state;

    /** Lights the screen if it is off or locked. Does nothing while the phone is already in use. */
    static void light(Context c){
        PowerManager power=c.getSystemService(PowerManager.class);
        if(power.isInteractive() && !c.getSystemService(KeyguardManager.class).isKeyguardLocked()) return;
        try {
            NotificationManager manager=c.getSystemService(NotificationManager.class);
            NotificationChannel channel=new NotificationChannel("voice","Hi Dobby screen",NotificationManager.IMPORTANCE_HIGH);
            channel.setSound(null,null);channel.enableVibration(false);
            manager.createNotificationChannel(channel);
            PendingIntent open=PendingIntent.getActivity(c,NOTICE,new Intent(c,Voice.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),Reminders.FLAGS);
            manager.notify(NOTICE,new Notification.Builder(c,"voice").setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentTitle("Dobby is listening").setCategory(Notification.CATEGORY_CALL)
                .setContentIntent(open).setFullScreenIntent(open,true).setAutoCancel(true).setTimeoutAfter(15000).build());
        } catch(RuntimeException e) {android.util.Log.w("Dobby","Listening screen unavailable");}
        screen(power);
    }
    @SuppressWarnings("deprecation")
    private static void screen(PowerManager power){
        // The timeout releases it; the listening screen then keeps itself on.
        power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK|PowerManager.ACQUIRE_CAUSES_WAKEUP,"Dobby:Screen").acquire(8000);
    }
    private boolean dark;
    @Override protected void onCreate(Bundle saved){
        super.onCreate(saved);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON|WindowManager.LayoutParams.FLAG_SECURE);
        dark=Look.night(this);
        float dp=getResources().getDisplayMetrics().density;
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);page.setGravity(Gravity.CENTER);
        page.setBackground(new Look.Glow(Look.paper(dark),dark));
        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(0);getWindow().setNavigationBarColor(0);getWindow().setNavigationBarContrastEnforced(false);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        page.setPadding((int)(24*dp),(int)(24*dp),(int)(24*dp),(int)(24*dp));
        Mark mark=new Mark(this);mark.halo=true;
        page.addView(mark,new LinearLayout.LayoutParams((int)(260*dp),(int)(260*dp)));
        state=new TextView(this);
        state.setTextColor(dark?0xfff2f7f6:0xff101d1a);state.setTextSize(28);state.setTypeface(Look.medium());state.setGravity(Gravity.CENTER);
        state.setPadding(0,(int)(28*dp),0,(int)(36*dp));
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        page.addView(state);
        button(page,"End",dp,()->{startService(new Intent(this,Listener.class).setAction(Listener.QUIET));finish();});
        button(page,"Open Dobby",dp,this::unlock);
        setContentView(page);
    }
    private void button(LinearLayout page,String text,float dp,Runnable action){
        Button b=new Button(this);
        b.setText(text);b.setAllCaps(false);b.setTextSize(17);b.setTextColor(dark?0xfff2f7f6:0xff101d1a);b.setStateListAnimator(null);
        b.setBackground(Look.press(new Look.Glass(26*dp,dark),0x40808080));
        b.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams((int)(220*dp),(int)(52*dp));
        p.setMargins(0,(int)(6*dp),0,(int)(6*dp));
        page.addView(b,p);
    }
    private void unlock(){
        KeyguardManager guard=getSystemService(KeyguardManager.class);
        if(!guard.isKeyguardLocked()) {open();return;}
        guard.requestDismissKeyguard(this,new KeyguardManager.KeyguardDismissCallback(){
            @Override public void onDismissSucceeded(){open();}
        });
    }
    private void open(){startActivity(new Intent(this,MainActivity.class));finish();}
    private final Runnable tick=new Runnable(){
        @Override public void run(){
            if(!Listener.conversing) {finish();return;}
            String now=Listener.state;
            now=now.startsWith("Thinking")?"Thinking…":now.startsWith("Replying")?"Speaking…":"Listening…";
            if(!now.contentEquals(state.getText())) state.setText(now);
            clock.postDelayed(this,250);
        }
    };
    @Override protected void onStart(){
        super.onStart();
        getSystemService(NotificationManager.class).cancel(NOTICE);
        clock.post(tick);
    }
    @Override protected void onStop(){clock.removeCallbacks(tick);super.onStop();}
}
