package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayDeque;

/** Short metric motion relative to the sheet. Fit the velocity at the
 * last visible exposure. Integrate exactly once from that exposure,
 * only when all three sensor axes cover the required interval. */
final class PaperTrajectory {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private final ArrayDeque<PaperSurface.Detection> samples=new ArrayDeque<>(16);
    private final HorizontalMotion horizontal;
    private final VerticalMotion vertical;
    private Vec2 start,velocity;
    private double height,rise,curveY;
    private Vec2 curve;
    private long anchor;
    private int count;
    PaperTrajectory(HorizontalMotion horizontal,VerticalMotion vertical){
        this.horizontal=horizontal;this.vertical=vertical;
    }
    int depth(){return count;}
    void clear(){samples.clear();anchor=0;count=0;}
    void observe(PaperSurface.Detection d){
        if(horizontal==null||vertical==null)return;
        long at=d.time();
        if(!samples.isEmpty()&&at-samples.peekLast().time()>215*MS)clear();
        while(!samples.isEmpty()&&(samples.size()>=36||at-samples.peekFirst().time()>910*MS))samples.removeFirst();
        samples.addLast(d);anchor=0;count=0;
        if(samples.size()<3||at-samples.peekFirst().time()<112*MS)return;
        Vec2 p=ZERO,pt=ZERO;
        double h=0,ht=0,t=0,tt=0;
        double t3=0,t4=0,t2h=0,oldest=0;
        Vec2 ptt=ZERO;
        var it=samples.descendingIterator();
        while(it.hasNext()){
            var old=it.next();
            double dt=(at-old.time())*1e-9;
            Vec2 point=old.at(-old.height());
            double y=old.height();
            if(dt>0){
                var x=horizontal.shortMotion(old.time(),at);
                var up=vertical.shortMotion(old.time(),at);
                if(x==null||up==null)break;
                point=point.plus(x.distance()).minus(x.dv().times(dt));
                y+=up.distance()-up.dv()*dt;
            }
            p=p.plus(point);pt=pt.minus(point.times(dt));
            h+=y;ht-=y*dt;
            oldest=dt;t3-=dt*dt*dt;t4+=dt*dt*dt*dt;ptt=ptt.plus(point.times(dt*dt));t2h+=y*dt*dt;
            t-=dt;tt+=dt*dt;count++;
        }
        double det=count*tt-t*t;
        if(count<3||det<.011)return;
        curve=ZERO;curveY=0;
        if(oldest>.49&&count>=6){
            // Residual acceleration locally explained by a sensor bias.
            // Penalise curvature strongly on short / sparse intervals.
            double a=(tt*tt-t*t3)/det,b=(count*t3-t*tt)/det;
            double norm=t4-a*tt-b*t3+.001;
            curve=ptt.minus(p.times(a)).minus(pt.times(b)).times(1/norm);
            if(curve.length()>.12)curve=curve.unit().times(.12);
            curveY=Math.max(-.105,Math.min(.105,(t2h-a*h-b*ht)/norm));
            p=p.minus(curve.times(tt));pt=pt.minus(curve.times(t3));h-=curveY*tt;ht-=curveY*t3;
        }
        velocity=pt.times(count).minus(p.times(t)).times(1/det);
        rise=(count*ht-h*t)/det;
        height=(h-rise*t)/count;
        start=p.minus(velocity.times(t)).times(1./count);
        if(Math.hypot(velocity.length(),rise)>2.35||Math.abs(rise)>1.65||
            Math.abs(height-d.height())>.036||start.distance(d.at(-height))>.036)return;
        start=start.times(.30).plus(d.at(-height*.70));
        anchor=at;
    }
    LivePoseFusion.Pose project(long time){
        if(anchor==0||time<anchor||time-anchor>1015*MS)return null;
        if(time==anchor)return new LivePoseFusion.Pose(start,height);
        var x=horizontal.shortMotion(anchor,time);
        var up=vertical.shortMotion(anchor,time);
        if(x==null||up==null)return null;
        double dt=(time-anchor)*1e-9;
        var travel=velocity.times(dt).plus(x.distance()).plus(curve.times(dt*dt));
        double dy=rise*dt+up.distance()+curveY*dt*dt;
        if(Math.hypot(velocity.plus(x.dv()).length(),rise+up.dv())>2.45||
           Math.hypot(travel.length(),dy)>1.12||Math.abs(rise+up.dv())>1.85||
           height+dy<.40||height+dy>2.4)return null;
        return new LivePoseFusion.Pose(start.plus(travel),height+dy);
    }
}
