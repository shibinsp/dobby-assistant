package app.uprex.dobby;
import android.content.res.AssetManager;
import com.k2fsa.sherpa.onnx.*;
import java.util.*;
/** Learns how one person's "Hi Dobby" sounds to the wake detector. Everything runs on the phone. */
final class Tune {
    static final class Result {
        /** Heard before and after, out of tests, on recordings that were not learned from: quiet, then with talk behind. */
        int before,after,tests,beforeTalk,afterTalk;
        /** False wakes during ordinary talk. */
        int wrongBefore,wrongAfter;
        String extra="";
    }
    static OnlineRecognizer reader(AssetManager assets,String base){
        OnlineRecognizerConfig c=new OnlineRecognizerConfig();
        OnlineModelConfig m=c.getModelConfig();
        m.setNumThreads(2);
        m.getTransducer().setEncoder(base+"wake/encoder.onnx");
        m.getTransducer().setDecoder(base+"wake/decoder.onnx");
        m.getTransducer().setJoiner(base+"wake/joiner.onnx");
        m.setTokens(base+"wake/tokens.txt");
        c.setDecodingMethod("greedy_search");c.setEnableEndpoint(false);
        return new OnlineRecognizer(assets,c);
    }
    /** What the model writes for this recording, or "" when it does not resemble the wake phrase. */
    static String spell(OnlineRecognizer reader,float[] clip,int lead){
        float[] x=new float[lead+clip.length+12800];
        float[] loud=new float[clip.length];
        Wake.boost(clip,loud,.05f);
        System.arraycopy(loud,0,x,lead,clip.length);
        OnlineStream s=reader.createStream("");
        try {
            s.acceptWaveform(x,16000);
            while(reader.isReady(s)) reader.decode(s);
            return usable(Arrays.asList(reader.getResult(s).getTokens()));
        } finally {s.release();}
    }
    /** Keeps the opening words when they could be "Hi Dobby", such as HIGH DOBBY or HEY DOLL BE. */
    static String usable(List<String> tokens){
        StringBuilder out=new StringBuilder();
        String best="";
        for(String raw:tokens) {
            String t=raw.replace(' ','▁');
            if(!t.matches("▁?[A-Z']+")) break;
            out.append(out.length()==0?"":" ").append(t);
            String word=out.toString().replace(" ","").replace('▁',' ').trim();
            if(word.length()>12) break;
            // A strong "dh" can slip into the first word: HAD HOBBY. "Had to be" is ordinary English, so it is never learned.
            if(word.matches("H[A-Z]{1,4}(?: (?:D|T|TH)|(?<=[DT]) H)[AEIOU][A-Z]{0,2} ?B[A-Z]{1,3}")&&!word.matches(".* (?:TO|HO|HA|HE|TA|THE) ?BE?")&&!word.matches(".* (?:TO|THE|HE|HA) B[A-Z]*")) best=out.toString();
        }
        return best;
    }
    static List<String> spellings(OnlineRecognizer reader,List<float[]> calls,float[] talk){
        Map<String,Integer> seen=new LinkedHashMap<>();
        for(float[] c:calls) {
            Set<String> own=new LinkedHashSet<>();
            for(int lead:new int[]{8000,8640,9280}) {String s=spell(reader,c,lead);if(!s.isEmpty()) own.add(s);}
            // The phrase is written differently when others are talking, so learn that too.
            if(talk.length>0) {
                float[] mixed=c.clone(),low=level(talk,c);
                int from=calls.indexOf(c)*7919;
                for(int i=0;i<mixed.length;i++) mixed[i]=Math.max(-1,Math.min(1,mixed[i]+.35f*low[(i+from)%low.length]));
                for(int lead:new int[]{8000,8640}) {String s=spell(reader,mixed,lead);if(!s.isEmpty()) own.add(s);}
            }
            for(String s:own) seen.merge(s,1,Integer::sum);
        }
        List<String> out=new ArrayList<>(seen.keySet());
        out.sort((x,y)->seen.get(y)-seen.get(x));
        // One odd recording should not add a spelling that other names could match, such as HIGH TOBY.
        out.removeIf(s->seen.get(s)<2&&!s.matches(".* ▁D.*"));
        return out.size()>8?new ArrayList<>(out.subList(0,8)):out;
    }
    static String keywords(List<String> spellings,String tail){
        StringJoiner out=new StringJoiner("/");
        for(String s:spellings) out.add(s+tail);
        return out.toString();
    }
    /** How many times the detector wakes in this recording, as it would while listening. */
    static int wakes(KeywordSpotter spotter,String extra,float[] clip,float[] behind,int seed){
        int lead=16000+seed%4*480,n=lead+clip.length+9600,count=0,rest=0;
        Random noise=new Random(seed);
        Wake wake=new Wake(spotter,extra);
        try {
            for(int i=0;i+Wake.FRAME<=n;i+=Wake.FRAME) {
                float[] x=new float[Wake.FRAME];
                for(int j=0;j<x.length;j++) {
                    int t=i+j-lead;
                    float v=(float)noise.nextGaussian()*.0015f+(t>=0&&t<clip.length?clip[t]:0);
                    if(behind!=null&&behind.length>0) v+=.35f*behind[(i+j+seed*7919)%behind.length];
                    x[j]=Math.max(-1,Math.min(1,v));
                }
                if(rest>0) {rest--;wake.push(x);}
                else if(wake.push(x)) {count++;rest=20;}
            }
        } finally {wake.release();}
        return count;
    }
    private static int[] score(KeywordSpotter k,String extra,List<float[]> calls,float[] talk,float[] whole){
        int quiet=0,busy=0,i=0;
        for(float[] c:calls) {
            i++;
            if(wakes(k,extra,c,null,i)>0) quiet++;
            if(talk.length>0&&wakes(k,extra,c,level(talk,c),i)>0) busy++;
        }
        return new int[]{quiet,busy,whole.length==0?0:wakes(k,extra,whole,null,3)};
    }
    /** Talk scaled to the loudness of the call, so far recordings are not drowned out. */
    private static float[] level(float[] talk,float[] call){
        float a=peak(call),b=Math.max(.01f,peak(talk));
        float[] out=new float[talk.length];
        for(int i=0;i<out.length;i++) out[i]=talk[i]*a/b;
        return out;
    }
    static float peak(float[] x){float p=0;for(float v:x) p=Math.max(p,Math.abs(v));return p;}
    static final String[] TAILS={" :3.0 #0.05"," :4.0 #0.03"};
    /** Learns from half of the calls, tests on the other half, then builds the final list from all of them. */
    static Result learn(KeywordSpotter spotter,OnlineRecognizer reader,List<float[]> calls,float[] talk,java.util.function.Consumer<String> say){
        List<float[]> study=new ArrayList<>(),test=new ArrayList<>();
        for(int i=0;i<calls.size();i++) (i%2==0?study:test).add(calls.get(i));
        Result r=new Result();
        r.tests=test.size();
        float[] first=Arrays.copyOf(talk,talk.length/2),second=Arrays.copyOfRange(talk,talk.length/2,talk.length);
        say.accept("Checking how well Dobby hears you now");
        int[] base=score(spotter,"",test,second,talk);
        r.before=r.after=base[0];r.beforeTalk=r.afterTalk=base[1];r.wrongBefore=r.wrongAfter=base[2];
        say.accept("Learning how you say it");
        List<String> learned=spellings(reader,study,first);
        if(learned.isEmpty()) return r;
        String tail=null;
        for(String t:TAILS) {
            say.accept("Testing on recordings it hasn’t learned from");
            int[] s=score(spotter,keywords(learned,t),test,second,talk);
            if(s[2]<=base[2]&&s[0]>=base[0]&&s[0]+s[1]>r.after+r.afterTalk) {r.after=s[0];r.afterTalk=s[1];r.wrongAfter=s[2];tail=t;}
        }
        if(tail==null) return r;
        String all=keywords(spellings(reader,calls,talk),tail);
        // The final list has a few more spellings, so check once more that ordinary talk does not wake it.
        if(talk.length>0&&wakes(spotter,all,talk,null,5)>base[2]) all=keywords(learned,tail);
        r.extra=all;
        return r;
    }
}
