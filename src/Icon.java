package app.uprex.dobby;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import java.util.*;
/** Dobby's line icons, drawn on a 24-unit grid. M, L, C and Z draw paths; O is a circle and R a rounded box. */
final class Icon extends Drawable {
    private static final Map<String,String> SHAPES=new HashMap<>();
    static {
        String[] all={
            "menu","M4 7 L20 7 M4 12 L14 12 M4 17 L20 17","plus","M12 5 L12 19 M5 12 L19 12",
            "edit","M13 20 L20 20 M16 4.5 L19.5 8 L8.5 19 L4.5 19.5 L5 15.5 Z",
            "mic","R9 3 15 14 3 M5.5 11 C5.5 19.5 18.5 19.5 18.5 11 M12 17.5 L12 21",
            "micoff","R9 3 15 14 3 M5.5 11 C5.5 19.5 18.5 19.5 18.5 11 M12 17.5 L12 21 M4 3.5 L20 20.5",
            "wave","M4 10 L4 14 M8 7 L8 17 M12 4 L12 20 M16 8 L16 16 M20 10.5 L20 13.5","up","M12 19 L12 5 M6 11 L12 5 L18 11",
            "stop","R7 7 17 17 2","chat","M8 4.5 L16 4.5 C18.5 4.5 20 6 20 8.5 L20 12 C20 14.5 18.5 16 16 16 L12.5 16 L8.5 19.5 L8.5 16 L8 16 C5.5 16 4 14.5 4 12 L4 8.5 C4 6 5.5 4.5 8 4.5 Z",
            "grid","R4 4 10.5 10.5 2 R13.5 4 20 10.5 2 R4 13.5 10.5 20 2 R13.5 13.5 20 20 2","ring","O12 12 8.5","check","O12 12 8.5 M8.5 12 L11 14.5 L15.8 9.7",
            "spark","M12 3 C12.8 8.5 15.5 11.2 21 12 C15.5 12.8 12.8 15.5 12 21 C11.2 15.5 8.5 12.8 3 12 C8.5 11.2 11.2 8.5 12 3 Z",
            "people","O9 8 3.2 M3 19 C3 13.5 15 13.5 15 19 M16 5.2 C19.5 5.8 19.5 10.4 16 11 M17.5 14 C20 14.8 21 16.5 21 19",
            "sliders","M4 7 L6.6 7 M11.4 7 L20 7 M4 17 L12.6 17 M17.4 17 L20 17 O9 7 2.4 O15 17 2.4","search","O11 11 6.5 M16 16 L20.5 20.5",
            "lock","R5 11 19 20 2.5 M8 11 L8 8 C8 2.8 16 2.8 16 8 L16 11","clock","O12 12 8.5 M12 7.5 L12 12 L15 14",
            "camera","R3 7 21 19 3 O12 13 3.4 M8.5 7 L10 4.5 L14 4.5 L15.5 7","image","R4 4 20 20 3 O9 9 1.6 M4.5 17 L10 12.5 L14 16 L16.5 13.8 L19.8 16.5",
            "file","M6 3.5 L14 3.5 L18.5 8 L18.5 20.5 L6 20.5 Z M13.5 3.8 L13.5 8.5 L18.2 8.5","laptop","R5 5 19 15 2 M3 19 L21 19",
            "copy","R8 8 20 20 3 M16 8 L16 6 C16 4.9 15.1 4 14 4 L6 4 C4.9 4 4 4.9 4 6 L4 14 C4 15.1 4.9 16 6 16 L8 16",
            "speaker","M4 9.5 L7.5 9.5 L12 5.5 L12 18.5 L7.5 14.5 L4 14.5 Z M15.5 9 C17.3 10.7 17.3 13.3 15.5 15 M18 6.5 C21.2 9.6 21.2 14.4 18 17.5",
            "share","M12 15 L12 3.5 M8 7 L12 3.5 L16 7 M7 11 L5 11 L5 20 L19 20 L19 11 L17 11",
            "sun","O12 12 4 M12 2.5 L12 4.5 M12 19.5 L12 21.5 M2.5 12 L4.5 12 M19.5 12 L21.5 12 M5.3 5.3 L6.7 6.7 M17.3 17.3 L18.7 18.7 M5.3 18.7 L6.7 17.3 M17.3 6.7 L18.7 5.3",
            "flag","M6 21 L6 4 M6 4.5 L18 4.5 L15 9 L18 13.5 L6 13.5","drop","M12 3.5 C15.5 8 18 11 18 14.5 C18 22 6 22 6 14.5 C6 11 8.5 8 12 3.5 Z",
            "slides","R4 4 20 15 2 M12 15 L12 20 M8.5 20 L15.5 20","chart","M5 20 L5 12 M12 20 L12 5 M19 20 L19 9",
            "list","M9 6.5 L20 6.5 M9 12 L20 12 M9 17.5 L20 17.5 O5 6.5 .6 O5 12 .6 O5 17.5 .6","calendar","R4 5.5 20 20 3 M4 10 L20 10 M8.5 3.5 L8.5 7 M15.5 3.5 L15.5 7",
            "hash","M9.5 4 L8 20 M16 4 L14.5 20 M4.5 9 L20 9 M4 15 L19.5 15","more","O6 12 .8 O12 12 .8 O18 12 .8","next","M9 5.5 L15.5 12 L9 18.5",
            "prev","M15 5.5 L8.5 12 L15 18.5","person","O12 8 3.6 M5 20 C5 13 19 13 19 20","down","M6.5 9.5 L12 15 L17.5 9.5","close","M6 6 L18 18 M18 6 L6 18","globe","O12 12 8.5 M3.5 12 L20.5 12 M12 3.5 C7.5 8.5 7.5 15.5 12 20.5 C16.5 15.5 16.5 8.5 12 3.5",
            "mail","R3.5 5.5 20.5 18.5 2.5 M4.5 7.5 L12 13 L19.5 7.5","box","R4 4 20 8.5 1.5 M5.5 8.5 L5.5 20 L18.5 20 L18.5 8.5 M10 12 L14 12",
            "face","O12 12 8.5 M8.5 14 C10 16.5 14 16.5 15.5 14 O9 9.7 .5 O15 9.7 .5","trash","M5 7 L19 7 M9.5 7 L9.5 4.5 L14.5 4.5 L14.5 7 M6.5 7 L7.5 20 L16.5 20 L17.5 7",
            "bolt","M13 3 L5.5 13.5 L11.5 13.5 L11 21 L18.5 10.5 L12.5 10.5 Z","pin","M12 21 C8 16 5.5 13 5.5 9.8 C5.5 1.2 18.5 1.2 18.5 9.8 C18.5 13 16 16 12 21 Z O12 9.8 2.3"};
        for(int i=0;i<all.length;i+=2) SHAPES.put(all[i],all[i+1]);
    }
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final int size;
    Icon(String name,int color,int pixels){
        size=pixels;
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(1.8f);paint.setColor(color);
        String[] t=SHAPES.get(name).replaceAll("([MLCZOR])"," $1 ").trim().split("\\s+");
        for(int i=0;i<t.length;) {
            char c=t[i++].charAt(0);
            int n=c=='Z'?0:c=='O'?3:c=='R'?5:c=='C'?6:2;
            float[] v=new float[n];
            for(int k=0;k<n;k++) v[k]=Float.parseFloat(t[i++]);
            if(c=='M') path.moveTo(v[0],v[1]);
            else if(c=='L') path.lineTo(v[0],v[1]);
            else if(c=='C') path.cubicTo(v[0],v[1],v[2],v[3],v[4],v[5]);
            else if(c=='O') path.addCircle(v[0],v[1],v[2],Path.Direction.CW);
            else if(c=='R') path.addRoundRect(v[0],v[1],v[2],v[3],v[4],v[4],Path.Direction.CW);
            else path.close();
        }
    }
    @Override public void draw(Canvas canvas){
        Rect b=getBounds();
        int save=canvas.save();
        canvas.translate(b.left,b.top);
        canvas.scale(b.width()/24f,b.height()/24f);
        canvas.drawPath(path,paint);
        canvas.restoreToCount(save);
    }
    @Override public int getIntrinsicWidth(){return size;}
    @Override public int getIntrinsicHeight(){return size;}
    @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
