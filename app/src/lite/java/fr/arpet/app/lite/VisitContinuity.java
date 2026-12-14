package fr.arpet.app.lite;

/** Registration is an absolute check. In between, the archive can keep a
 * verified reference only while independent local pairs support it. An
 * unobserved, blurred or contradictory turn consumes the budget rapidly.
 * Never extrapolate this continuity into a camera correction. */
final class VisitContinuity {
    private MetricView last;
    private double risk;
    void reset(MetricView frame){last=frame;risk=0;}
    double risk(){return risk;}
    boolean advance(MetricView frame){
        var old=last;last=frame;
        if(old==null){risk=0;return false;}
        double dt=(frame.time()-old.time())*1e-9;
        if(risk>=1||old.generation()!=frame.generation()||frame.crop().desiredRotation()!=old.crop().desiredRotation()||
            Math.abs(frame.crop().tanX()-old.crop().tanX())>.0001||Math.abs(frame.crop().tanY()-old.crop().tanY())>.0001||dt<=0||dt>2){
            risk=1;return false;
        }
        double step=old.camera().centre().minus(frame.camera().centre()).norm();
        if(step>.95||step>.16+dt*2.35){risk=1;return false;}
        int close=0,far=0;
        if(old.reliable()&&frame.reliable()&&old.localized()>2&&frame.localized()>2){
            var links=MetricView.links(frame.features(),old.features());
            for(int i=0;i<links.length;i++){
                int j=links[i];
                if(j<0||frame.depth()[i]<=0||old.depth()[j]<=0)continue;
                double d=frame.point(i).minus(old.point(j)).norm();
                if(d<.085)close++;else if(d>.195)far++;
            }
        }
        if(far>=5&&far>2*close){risk=1;return false;}
        double turn=Math.acos(Math.max(-1,Math.min(1,old.camera().forward().dot(frame.camera().forward()))));
        double support=Math.min(1,Math.max(0,close-far)/6.);
        risk+=(.36*dt+.21*step+.10*turn)*(1-.83*support);
        if(!frame.reliable())risk+=.22;
        return risk<1;
    }
}
