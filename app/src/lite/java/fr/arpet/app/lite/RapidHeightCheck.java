package fr.arpet.app.lite;

/** Reject a rapid chain link when the new change in apparent scale would
 * require a sudden change in vertical velocity absent from the accelerometer.
 * This never sets a height, moves an anchor or supplies a new observation. */
final class RapidHeightCheck {
    private static final long MS=1_000_000L;
    enum Result { NONE, IMPULSE, CONFLICT, CONTINUATION }
    private long last=-1,opposed=-1,rejected=-1;
    private double endRate,travel;
    private int history,contradictions;
    Result result=Result.NONE;
    double rate,innovation;
    void clear(){
        last=opposed=rejected=-1;endRate=travel=0;history=contradictions=0;
        rate=innovation=Double.NaN;result=Result.NONE;
    }
    boolean accept(VerticalMotion vertical,double height,long at,DirectFloor.Delta d,ForegroundMotion.Step step){
        if(step==null&&d==null){clear();return true;}
        long from=step==null?d.from():step.from();
        double ratio=step==null?d.ratio():step.ratio();
        boolean aligned=d!=null&&d.from()==from&&d.time()==at&&d.bins()>=6&&d.samples()>=108
                &&d.correlation()>.75&&d.error()<=1;
        return accept(vertical,from,at,height,ratio,aligned?d.ratio():0,
                step!=null,step!=null&&step.source().equals("inertia"),step==null?0:step.age());
    }
    boolean accept(VerticalMotion vertical,long from,long at,double height,double ratio,double raw,
                   boolean filtered,boolean inertial,long age){
        if(from!=last)clear();
        var up=vertical.shortMotion(from,at);
        if(up==null||!(height>=.4&&height<=2.4)||!(ratio>0)||at-from>105*MS){
            clear();return true;
        }
        double dt=(at-from)*1e-9;
        // Transport the last endpoint to the new exposure. A pair reports
        // a mean velocity, so the first moment of acceleration matters.
        rate=(ratio-1)*height/dt;
        double startRate=rate-up.distance()/dt;
        innovation=history==0?Double.NaN:startRate-endRate;
        result=Result.NONE;
        if(!filtered&&history>=2&&Math.abs(rate)>.42&&Math.abs(innovation)>.48){
            result=Result.IMPULSE;
        }
        // The velocity filter bootstraps on four pairs. An inertial step
        // originating there cannot validate the very link just rejected.
        // A later visual registration may reset the rapid anchor without
        // replacing that flawed velocity. Do not restart the timer here.
        if(inertial&&rejected>0&&age>=0&&at-age<=rejected+105*MS)result=Result.CONTINUATION;
        // An inertial substitute can start from an erroneous visual speed.
        // Require independent contradictions over several fresh exposures
        // before cutting a long, otherwise plausible continuation.
        if(!inertial||age<50*MS||Math.abs(rate)<.16||rate*travel<0){
            travel=0;contradictions=0;opposed=-1;
        }else{
            travel+=rate*dt;
            double sensed=(raw-1)*height/dt;
            if(raw>0&&Math.abs(rate)>.29){
                if(sensed*rate<0&&Math.abs(sensed)>.065){
                    if(contradictions==0)opposed=from;
                    contradictions++;
                }else if(sensed*rate>0&&Math.abs(sensed)>.26*Math.abs(rate)){
                    contradictions=Math.max(0,contradictions-1);
                }
            }
            if(contradictions>=3&&at-opposed>=90*MS&&Math.abs(travel)>.095)result=Result.CONFLICT;
        }
        last=at;endRate=startRate+up.dv();history++;
        if(result!=Result.NONE){
            if(result!=Result.CONTINUATION)rejected=at;
            history=contradictions=0;travel=0;opposed=-1;
            return false;
        }
        return true;
    }
}
