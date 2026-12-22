package app.uprex.dobby;
import android.graphics.*;
import android.view.View;
/** Original Dobby symbol: an open ring around two sound bars, which move while listening or speaking. */
final class Mark extends View {
    static final int GREEN=0xff1f7a66, AMBER=0xffe8a33d;
    final MainActivity a;
    /** Draws soft rings around the symbol, for the welcome and listening screens. */
    boolean halo;
    private final boolean dark;
    final long start=android.os.SystemClock.uptimeMillis();
    Mark(MainActivity activity){super(activity);a=activity;dark=activity.dark;}
    Mark(android.content.Context context){super(context);a=null;dark=Look.night(context);}
    static void paint(Canvas canvas,float size,float level,boolean dark){
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(size*.1f);
        p.setColor(dark?0xff62d3b5:GREEN);
        canvas.drawArc(new RectF(size*.14f,size*.14f,size*.86f,size*.86f),-40,290,false,p);
        float first=size*(.10f+.08f*level),second=size*(.17f-.07f*level);
        canvas.drawLine(size*.42f,size*.5f-first,size*.42f,size*.5f+first,p);
        p.setColor(AMBER);
        canvas.drawLine(size*.59f,size*.5f-second,size*.59f,size*.5f+second,p);
    }
    static Bitmap bitmap(int size,boolean dark){
        Bitmap picture=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        paint(new Canvas(picture),size,0,dark);
        return picture;
    }
    @Override protected void onDraw(Canvas canvas){
        boolean active=Listener.conversing&&Listener.state.startsWith("Listening")||Listener.state.startsWith("Replying")||Listener.state.startsWith("Thinking")
            ||a!=null&&a.status.getText().toString().startsWith("Speaking");
        boolean animate=active&&android.animation.ValueAnimator.areAnimatorsEnabled();
        float level=animate?(float)(.5+.5*Math.sin((android.os.SystemClock.uptimeMillis()-start)*.008)):0;
        float size=Math.min(getWidth(),getHeight());
        canvas.translate((getWidth()-size)/2,(getHeight()-size)/2);
        if(halo) {
            Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
            for(int i=0;i<2;i++) {
                float radius=size*(i==0?.49f:.39f)*(1-.06f*(1-level)*(i==0?1:.5f));
                // Two glass discs, brighter at the upper left.
                float c=size/2;
                p.setStyle(Paint.Style.FILL);
                p.setShader(new LinearGradient(c-radius,c-radius,c+radius,c+radius,dark?0x38ffffff:0xb3ffffff,dark?0x08ffffff:0x2effffff,Shader.TileMode.CLAMP));
                canvas.drawCircle(c,c,radius,p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);
                p.setShader(new LinearGradient(c-radius,c-radius,c+radius,c+radius,dark?0x80ffffff:0xffffffff,dark?0x0dffffff:0x4dffffff,Shader.TileMode.CLAMP));
                canvas.drawCircle(c,c,radius-2,p);
            }
            float inner=size*.52f;
            canvas.translate((size-inner)/2,(size-inner)/2);
            size=inner;
        }
        paint(canvas,size,level,dark);
        if(isShown()&&hasWindowFocus())postInvalidateDelayed(animate?40:400);
    }
    @Override public void onWindowFocusChanged(boolean focus){super.onWindowFocusChanged(focus);if(focus)invalidate();}
}
