package fr.arpet.app.lite;

import java.util.Arrays;

/** Probability of the next analysis being rejected. Only schedules work.
 * The four forecasts are scored against the FOLLOWING observed outcome.
 * Short-term votes reset on loss. Only the residual model learns across sessions. */
final class VisualForecast {
    private static final long MS=1_000_000L;
    private double history=.5,slow=.5,bias,probability=.5;
    private long last;
    SessionLearning learning;
    private SessionLearning.Trial pending;
    private boolean trainable=true;
    private final double[] costs=new double[4],p=new double[4];
    double risk(){return probability;}
    double raw(){return p[0];}
    void reset(){pending=null;last=0;history=slow=probability=.5;bias=0;Arrays.fill(costs,0);Arrays.fill(p,0);}
    void observe(VisualWorker.Measurement m,boolean accepted){observe(m,accepted,true);}
    void observe(VisualWorker.Measurement m,boolean accepted,boolean eligible){
        trainable=eligible;
        if(!eligible)pending=null;
        var a=m.anchor();
        var f=m.relative()!=null?m.relative():a==null?null:a.fit();
        var flow=m.result();
        observe(m.next().time(),accepted,f==null?0:f.inliers(),f==null?0:f.matches(),
            f==null?0:f.residual(),f==null||f.translation()==null?0:f.translation().length(),
            f==null?1:f.heightRatio(),m.proposal().features(),m.relative()!=null,
            flow.inliers(),flow.matches(),flow.residual());
    }
    void observe(long time,boolean accepted,int inliers,int matches,double residual,double shift,double ratio,
                 int features,boolean relative,int flowInliers,int flowMatches,double flowError){
        long dt=time-last;
        double lost=accepted?0:1;
        if(last>0&&dt>=35*MS&&dt<=380*MS){
            if(learning!=null&&pending!=null&&trainable)learning.observe(pending,!accepted);
            bias=Math.max(-3,Math.min(3,.998*bias+.18*(lost-p[1])));
            for(int i=0;i<costs.length;i++){
                double delta=p[i]-lost;
                costs[i]=.994*costs[i]+delta*delta;
            }
        }else{history=slow=.5;dt=0;}
        last=time;
        history+=.36*(lost-history);
        slow+=.12*(lost-slow);
        double weak=1-cap(inliers,12),move=cap(shift,.22),gap=ratio>0?cap(Math.abs(ratio-1),.16):0;
        double[] x={1,lost,history,cap(inliers,32),cap(inliers,Math.max(1,matches)),cap(residual,.045),move,
            gap,cap(features,50),relative?1:0,cap(flowInliers,32),cap(flowInliers,Math.max(1,flowMatches)),
            cap(flowError,.06),cap(dt,240*MS),weak,.5*(move+gap)*weak};
        double z=0;
        for(int i=0;i<x.length;i++)z+=x[i]*ForecastWeights.W[i];
        p[0]=sigmoid(z);p[1]=sigmoid(z+bias);p[2]=history;p[3]=slow;
        double best=Math.min(Math.min(costs[0],costs[1]),Math.min(costs[2],costs[3]));
        double sum=0,votes=0;
        for(int i=0;i<p.length;i++){
            double w=Math.exp(-1.9*(costs[i]-best));
            sum+=p[i]*w;votes+=w;
        }
        probability=sum/votes;
        pending=trainable&&learning!=null&&learning.enabled()?learning.predict(SessionLearning.Task.TRACK,probability,
            lost,history-.5,weak,move,gap,cap(flowError,.06),relative?1:0,cap(features,50)):null;
        if(pending!=null)probability=Math.max(0,Math.min(1,probability+pending.used()-pending.base()));
        trainable=true;
    }
    private static double cap(double x,double limit){return Double.isFinite(x)?Math.max(0,Math.min(1,x/limit)):0;}
    private static double sigmoid(double x){return 1/(1+Math.exp(-Math.max(-24,Math.min(24,x))));}
}
