package app.uprex.dobby;
import com.k2fsa.sherpa.onnx.*;
/**
 * Hears "Hi Dobby". The spotter works in fixed blocks, so after a long wait a short phrase can fall across two blocks
 * and be missed. A second stream therefore starts fresh, with a little lead-in, each time speech begins.
 */
final class Wake {
    static final int FRAME=1600,LEAD=6,OVERLAP=14,SPAN=35;
    private final KeywordSpotter spotter;
    private final OnlineStream steady;
    private OnlineStream fresh;
    private final float[][] past=new float[OVERLAP][FRAME];
    private final float[] loud=new float[FRAME];
    private int seen,left,quiet=3;
    private float floor=.01f,level;
    Wake(KeywordSpotter k){spotter=k;steady=k.createStream("");}
    /** Takes 0.1 s of audio and reports whether the wake phrase was just heard. */
    boolean push(float[] frame){
        float peak=0;
        for(float v:frame) peak=Math.max(peak,Math.abs(v));
        boolean speech=peak>Math.max(.004f,floor*2.5f);
        floor=Math.max(.0005f,Math.min(peak,floor*1.03f));
        if(speech && quiet>=3) begin(LEAD);
        quiet=speech?0:quiet+1;
        System.arraycopy(frame,0,past[seen++%OVERLAP],0,FRAME);
        boolean hit=Listener.detected(spotter,steady,frame);
        if(fresh!=null) {
            hit|=feed(frame);
            if(!hit && --left<=0) {
                fresh.release();fresh=null;
                // In a noisy room there is no clear start, so begin again with enough overlap to hold the phrase.
                if(quiet<10) begin(OVERLAP);
            }
        }
        return hit;
    }
    private void begin(int lead){
        if(fresh!=null) fresh.release();
        fresh=spotter.createStream("");
        left=SPAN;level=.05f;
        for(int i=Math.max(0,seen-lead);i<seen;i++) feed(past[i%OVERLAP]);
    }
    private boolean feed(float[] frame){
        level=boost(frame,loud,level);
        return Listener.detected(spotter,fresh,loud);
    }
    /** Raises quiet speech for the detector only. Returns the new running level. */
    static float boost(float[] frame,float[] out,float level){
        float peak=0;
        for(float v:frame) peak=Math.max(peak,Math.abs(v));
        level=Math.max(peak,level*.97f);
        float gain=Math.max(1f,Math.min(12f,.5f/Math.max(level,.01f)));
        for(int i=0;i<frame.length;i++) out[i]=Math.max(-1f,Math.min(1f,frame[i]*gain));
        return level;
    }
    void release(){steady.release();if(fresh!=null) fresh.release();fresh=null;}
}
