package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.Arrays;
import java.util.List;

/** Snapshot of one local registration. XY pairs and XYXY lines use the
 * bottom-up pixels of the analysis images. No camera image is retained.
 * Accepted means used by the local fit, before the independent fusion gate.
 * Arrays belong to the snapshot and should be treated as read-only. */
record MatchTrace(float[] accepted,float[] rejected,float[] predictions,float[] searched,float[] selected,
                  long referenceTime,long frameTime,double residual,int attempts,int coarse,int band,
                  boolean bandLimited) {
    MatchTrace(float[] accepted,float[] rejected,float[] predictions,float[] searched,float[] selected,
               long referenceTime,long frameTime,double residual,int attempts){
        this(accepted,rejected,predictions,searched,selected,referenceTime,frameTime,residual,attempts,-1,-1,false);
    }
    private static final float[] EMPTY=new float[0];
    private static final MatchTrace NONE=new MatchTrace(EMPTY,EMPTY,EMPTY,EMPTY,EMPTY,-1,-1,Double.NaN,0);
    private static final ThreadLocal<Recorder> ACTIVE=new ThreadLocal<>();

    static void start(){ACTIVE.set(new Recorder());}
    static Recorder active(){return ACTIVE.get();}
    static void clear(){ACTIVE.remove();}
    static MatchTrace finish(){
        Recorder recorder=active();
        clear();
        return recorder==null?NONE:recorder.result();
    }

    private static float[] points(List<LocalGroundAnchor.Feature> features){
        if(features.isEmpty())return EMPTY;
        float[] result=new float[2*features.size()];
        int i=0;
        for(var f:features){result[i++]=f.x();result[i++]=f.y();}
        return result;
    }

    /** One small scratch area per enabled worker task. Pair indices refer to
     * the exact list passed to fit(), so refitting cannot change membership. */
    static final class Recorder {
        private static final int CAPACITY=LocalGroundAnchor.GRID_SIZE;
        private final float[] lines=new float[4*CAPACITY];
        private final int[] pairIndex=new int[CAPACITY];
        private int candidates,hits,attempts,bestPairs=-1;
        private int coarse=-1,band=-1;
        private boolean bandLimited;
        void limitBand(){bandLimited=true;}
        void band(int count,int refined){coarse=count;band=refined;}
        private long inliers;
        private MatchTrace best=NONE;

        void beginSelection(){candidates=0;}
        void candidate(int x,int y){
            lines[candidates++]=x;
            lines[candidates++]=y;
        }
        /** Before any search, show each cell's strongest textured candidate
         * and the subset that passed the feature selector. */
        void selection(LocalGroundAnchor.Reference reference){
            if(attempts!=0)return;
            best=new MatchTrace(EMPTY,EMPTY,EMPTY,Arrays.copyOf(lines,candidates),points(reference.features()),
                -1,reference.frame().time(),Double.NaN,0);
        }

        /** The field of view or the number of corners prevented a search.
         * Preserve the timestamps without inventing motion or predictions. */
        void unavailable(LocalGroundAnchor.Reference reference,GroundFlow.Frame frame){
            if(attempts!=0)return;
            long old=reference.frame().time();
            boolean freshSelection=best.frameTime()==old;
            best=new MatchTrace(EMPTY,EMPTY,EMPTY,freshSelection?best.searched():EMPTY,
                freshSelection?best.selected():points(reference.features()),old,frame.time(),Double.NaN,0);
        }

        void beginSearch(){hits=0;inliers=0;}
        void hit(LocalGroundAnchor.Feature f,double x,double y,int index){
            int k=4*hits;
            lines[k]=f.x();lines[k+1]=f.y();lines[k+2]=(float)x;lines[k+3]=(float)y;
            pairIndex[hits++]=index;
        }
        void inlier(int index){inliers|=1L<<index;}

        /** Prefer the solution actually returned to the tracker. If every
         * attempt fails, keep the most reciprocal pairs, then the most hits.
         * Nominal predictions use the prior of this specific search pass. */
        void endSearch(LocalGroundAnchor.Reference reference,GroundFlow.Frame frame,Vec2 prior,
                       double scale,int pairs,LocalGroundAnchor.Fit fit){
            attempts++;
            if(fit==null&&(Double.isFinite(best.residual())||pairs<bestPairs
                ||pairs==bestPairs&&4*hits<=best.rejected().length))return;
            bestPairs=pairs;
            int n=fit==null?0:fit.inliers();
            float[] good=n==0?EMPTY:new float[4*n];
            float[] bad=n==hits?EMPTY:new float[4*(hits-n)];
            int accepted=0,rejected=0;
            for(int i=0;i<hits;i++){
                int index=pairIndex[i];
                if(fit!=null&&index>=0&&(inliers&(1L<<index))!=0){
                    System.arraycopy(lines,4*i,good,accepted,4);accepted+=4;
                }else{
                    System.arraycopy(lines,4*i,bad,rejected,4);rejected+=4;
                }
            }
            float[] searched=points(reference.features());
            float[] predictions=new float[2*searched.length];
            int k=0;
            for(var f:reference.features()){
                var p=GroundFlow.project(frame,f.ground().minus(prior).times(1/scale));
                if(p==null)continue;
                predictions[k++]=f.x();predictions[k++]=f.y();
                predictions[k++]=(float)p.x();predictions[k++]=(float)p.y();
            }
            if(k!=predictions.length)predictions=Arrays.copyOf(predictions,k);
            best=new MatchTrace(good,bad,predictions,searched,searched,reference.frame().time(),frame.time(),
                fit==null?Double.NaN:fit.residual(),attempts);
        }

        MatchTrace result(){
            if(best.attempts()==attempts&&coarse<0&&!bandLimited)return best;
            return new MatchTrace(best.accepted(),best.rejected(),best.predictions(),best.searched(),
                best.selected(),best.referenceTime(),best.frameTime(),best.residual(),attempts,coarse,band,bandLimited);
        }
    }
}
