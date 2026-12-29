package wasthatyou.voice;

import java.util.Arrays;
import static wasthatyou.voice.UnfinishedEchoRules.Kind;

/** Frame-aligned quiet playback. Imperfection edits one clip in its original order. */
final class DreadAudioShape {
    private DreadAudioShape(){}
    static final int RATE=48000,FRAME=960,MAX=RATE*6;
    static short[] render(short[] input,Kind kind,int variant){
        if(input==null||input.length<FRAME*3)return new short[0];
        int actual=Math.min(input.length,MAX);
        // Remove frame padding for predictable cuts (not a speech recognition operation).
        while(actual>FRAME*3&&Math.abs(input[actual-1])<30)actual--;
        short[] data=Arrays.copyOf(input,actual);
        int seed=Math.floorMod(variant,97);
        if(kind==Kind.IMPERFECT_MIMICRY){
            double speed=.94+(seed%13)*.01;
            int n=Math.min(MAX,(int)(data.length/speed));
            short[] shifted=new short[n];
            for(int i=0;i<n;i++){
                double source=i*speed;
                int a=Math.min(data.length-1,(int)source),b=Math.min(data.length-1,a+1);
                shifted[i]=(short)(data[a]+(data[b]-data[a])*(source-a));
            }
            // Insert a brief gap at a quiet point near the middle; preserve word order.
            int mid=n/2,best=mid,bestEnergy=Integer.MAX_VALUE;
            for(int i=Math.max(480,mid-4800);i<Math.min(n-480,mid+4800);i+=120){
                int energy=0;for(int j=i-120;j<i+120;j++)energy+=Math.abs((int)shifted[j]);
                if(energy<bestEnergy){bestEnergy=energy;best=i;}
            }
            int gap=RATE*(80+seed%100)/1000;
            short[] spaced=new short[Math.min(MAX,n+gap)];
            int split=Math.min(best,spaced.length);
            System.arraycopy(shifted,0,spaced,0,split);
            int tail=Math.min(n-split,Math.max(0,spaced.length-split-gap));
            if(tail>0)System.arraycopy(shifted,split,spaced,split+gap,tail);
            for(int i=0;i<Math.min(480,split);i++)spaced[split-1-i]=(short)(spaced[split-1-i]*i/480.0);
            for(int i=0;i<Math.min(480,tail);i++)spaced[split+gap+i]=(short)(spaced[split+gap+i]*i/480.0);
            data=spaced;
        }else if(kind==Kind.INTERRUPTED_SPEECH){
            data=Arrays.copyOf(data,Math.max(FRAME*2,(int)(data.length*(.46+(seed%20)*.01))));
        }
        int peak=1;
        for(short v:data)peak=Math.max(peak,Math.abs((int)v));
        double gain=Math.min(.68,16000.0/peak);
        int fade=Math.min(kind==Kind.INTERRUPTED_SPEECH?1440:960,data.length/2);
        short[] result=new short[((data.length+FRAME-1)/FRAME)*FRAME];
        for(int i=0;i<data.length;i++){
            double edge=Math.min(1,Math.min(i/(double)fade,(data.length-1-i)/(double)fade));
            result[i]=(short)(data[i]*gain*Math.max(0,edge));
        }
        return result;
    }
}
