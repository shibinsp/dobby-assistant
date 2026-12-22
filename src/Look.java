package app.uprex.dobby;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
/** Shared colours and shapes. */
final class Look {
    static final int TEAL=0xff14806a,AMBER=0xffbf7410,BLUE=0xff3a6bd0,CORAL=0xffc9503f,VIOLET=0xff7656cc;
    static Typeface medium(){return Typeface.create("sans-serif-medium",Typeface.NORMAL);}
    static GradientDrawable round(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);return d;}
    static GradientDrawable brand(float radius){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{0xff18806a,0xff0f5a4a});
        d.setCornerRadius(radius);d.setStroke(2,0x40ffffff);return d;
    }
    static Drawable press(Drawable base,int ripple){
        // A solid mask keeps the touch effect visible on see-through surfaces.
        Drawable mask=base instanceof Glass?round(Color.WHITE,((Glass)base).radius):base instanceof GradientDrawable&&((GradientDrawable)base).getCornerRadii()==null?round(Color.WHITE,((GradientDrawable)base).getCornerRadius()):base;
        return new RippleDrawable(ColorStateList.valueOf(ripple),base,mask);
    }
    /** Light, dark, or whatever the phone is using. */
    static boolean night(android.content.Context c){
        android.content.SharedPreferences s=c.getSharedPreferences("memory",0);
        String theme=s.getString("theme",s.getBoolean("dark",false)?"dark":"light");
        if(theme.equals("auto")) return (c.getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        return theme.equals("dark");
    }
    static int paper(boolean dark){return dark?0xff080d12:0xffe9f2f4;}
    /** A see-through pane with a bright upper edge, like frosted glass. */
    static final class Glass extends Drawable {
        final float radius;private final boolean dark;
        private final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG),edge=new Paint(Paint.ANTI_ALIAS_FLAG),line=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box=new RectF();
        Glass(float r,boolean night){
            radius=r;dark=night;
            edge.setStyle(Paint.Style.STROKE);edge.setStrokeWidth(3);
            line.setStyle(Paint.Style.STROKE);line.setStrokeWidth(1);line.setColor(dark?0x40000000:0x1f1b4a55);
        }
        @Override protected void onBoundsChange(Rect b){
            fill.setShader(new LinearGradient(b.left,b.top,b.right,b.bottom,dark?new int[]{0x30ffffff,0x14ffffff}:new int[]{0xc4ffffff,0x73ffffff},null,Shader.TileMode.CLAMP));
            edge.setShader(new LinearGradient(b.left,b.top,b.right,b.bottom,dark?new int[]{0x66ffffff,0x14ffffff,0x2effffff}:new int[]{0xffffffff,0x59ffffff,0xccffffff},null,Shader.TileMode.CLAMP));
        }
        @Override public void draw(Canvas c){
            box.set(getBounds());
            float r=Math.min(radius,Math.min(box.width(),box.height())/2);
            box.inset(.5f,.5f);c.drawRoundRect(box,r,r,line);
            box.inset(1,1);c.drawRoundRect(box,r,r,fill);
            box.inset(1,1);c.drawRoundRect(box,r-1,r-1,edge);
        }
        @Override public void setAlpha(int a){}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    /** Frosted glass for sheets and dialogs: a blurred picture of the page behind them. It stays in memory only. */
    static final class Frost extends Drawable {
        private static final int SHRINK=12;
        private final View over;private final boolean dark;private final float[] corners;
        private final Paint picture=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG),paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path shape=new Path();
        private final int[] at=new int[2];
        private Bitmap behind;
        Frost(View page,View target,boolean night,float top,float bottom){
            over=target;dark=night;corners=new float[]{top,top,top,top,bottom,bottom,bottom,bottom};
            if(page.getWidth()<SHRINK||page.getHeight()<SHRINK) return;
            try {
                Bitmap small=Bitmap.createBitmap(page.getWidth()/SHRINK,page.getHeight()/SHRINK,Bitmap.Config.ARGB_8888);
                Canvas c=new Canvas(small);
                c.scale(1f/SHRINK,1f/SHRINK);
                page.draw(c);
                for(int i=0;i<3;i++) soften(small,4);
                behind=small;
            } catch(RuntimeException|OutOfMemoryError e) {behind=null;}
        }
        private static void soften(Bitmap b,int r){
            int w=b.getWidth(),h=b.getHeight();
            int[] in=new int[w*h],out=new int[w*h];
            b.getPixels(in,0,w,0,0,w,h);
            pass(in,out,w,h,r);pass(out,in,h,w,r);
            b.setPixels(in,0,w,0,0,w,h);
        }
        /** Averages each row and writes it as a column, so two passes blur both ways. */
        private static void pass(int[] in,int[] out,int w,int h,int r){
            for(int y=0;y<h;y++) {
                int red=0,green=0,blue=0,n=2*r+1;
                for(int k=-r;k<=r;k++) {int p=in[y*w+Math.max(0,Math.min(w-1,k))];red+=p>>16&255;green+=p>>8&255;blue+=p&255;}
                for(int x=0;x<w;x++) {
                    out[x*h+y]=0xff000000|red/n<<16|green/n<<8|blue/n;
                    int add=in[y*w+Math.min(w-1,x+r+1)],drop=in[y*w+Math.max(0,x-r)];
                    red+=(add>>16&255)-(drop>>16&255);green+=(add>>8&255)-(drop>>8&255);blue+=(add&255)-(drop&255);
                }
            }
        }
        @Override public void draw(Canvas c){
            Rect b=getBounds();
            shape.reset();shape.addRoundRect(b.left,b.top,b.right,b.bottom,corners,Path.Direction.CW);
            if(behind==null) {paint.setStyle(Paint.Style.FILL);paint.setShader(null);paint.setColor(paper(dark));c.drawPath(shape,paint);}
            else {
                over.getLocationOnScreen(at);
                BitmapShader s=new BitmapShader(behind,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
                Matrix m=new Matrix();m.setScale(SHRINK,SHRINK);m.postTranslate(-at[0],-at[1]);s.setLocalMatrix(m);
                picture.setShader(s);c.drawPath(shape,picture);
                paint.setStyle(Paint.Style.FILL);paint.setShader(null);paint.setColor(dark?0xb30c1419:0x9ef2f9fa);c.drawPath(shape,paint);
            }
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(3);
            paint.setShader(new LinearGradient(b.left,b.top,b.left,b.top+Math.min(b.height(),500),dark?0x66ffffff:0xffffffff,dark?0x0fffffff:0x40ffffff,Shader.TileMode.CLAMP));
            c.drawPath(shape,paint);paint.setShader(null);
        }
        @Override public void setAlpha(int a){}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    /** Small questions and menus in the same glass style. */
    static final class Ask extends android.app.AlertDialog.Builder {
        private final MainActivity a;
        Ask(MainActivity m){super(m,m.dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert);a=m;}
        @Override public android.app.AlertDialog create(){
            android.app.AlertDialog d=super.create();
            d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            d.getWindow().setDimAmount(a.dark?.5f:.28f);
            d.getWindow().setBackgroundDrawable(new InsetDrawable(new Frost(a.getWindow().getDecorView(),d.getWindow().getDecorView(),a.dark,a.dp(28),a.dp(28)),a.dp(18)));
            return d;
        }
    }
    static int fade(int color,int alpha){return color&0xffffff|alpha<<24;}
    /** A category colour that stays readable on dark surfaces. */
    static int on(int color,boolean dark){
        if(!dark) return color;
        return Color.rgb((Color.red(color)+255*2/3)*3/5,(Color.green(color)+255*2/3)*3/5,(Color.blue(color)+255*2/3)*3/5);
    }
    /** The page background: a calm base with soft patches of colour, which show through the glass. */
    static final class Glow extends Drawable {
        private final int base;private final boolean dark;
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Glow(int color,boolean night){base=color;dark=night;paint.setDither(true);}
        private void patch(Canvas c,float x,float y,float r,int color){
            paint.setShader(new RadialGradient(x,y,r,color,color&0xffffff,Shader.TileMode.CLAMP));
            c.drawCircle(x,y,r,paint);
        }
        @Override public void draw(Canvas c){
            Rect b=getBounds();
            c.drawColor(base);
            float w=b.width();
            float h=b.height();
            patch(c,w*.95f,h*.04f,w*.95f,dark?0x8014806a:0xb36fdcc0);
            patch(c,-w*.05f,h*.30f,w*.85f,dark?0x6b3f4fc4:0x8f8dbcff);
            patch(c,w*1.05f,h*.62f,w*.85f,dark?0x4d8a3f8f:0x85ffc3a0);
            patch(c,w*.1f,h*.95f,w*.85f,dark?0x4d126a78:0x80c4b2ff);
        }
        @Override public void setAlpha(int a){}
        @Override public void setColorFilter(ColorFilter f){}
        @Override public int getOpacity(){return PixelFormat.OPAQUE;}
    }
    /** Three dots that move while Dobby is thinking. */
    static final class Dots extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int color;
        Dots(android.content.Context c,int tint){super(c);color=tint;setContentDescription("Dobby is thinking");}
        @Override protected void onDraw(Canvas canvas){
            boolean move=android.animation.ValueAnimator.areAnimatorsEnabled();
            float h=getHeight(),r=h*.13f;
            for(int i=0;i<3;i++) {
                float p=move?(float)(.5+.5*Math.sin(android.os.SystemClock.uptimeMillis()*.007-i*.9)):.6f;
                paint.setColor(fade(color,(int)(90+150*p)));
                canvas.drawCircle(r*2+i*r*4,h*.5f-(move?p*h*.12f:0),r,paint);
            }
            if(move&&isShown()) postInvalidateOnAnimation();
        }
    }
}
