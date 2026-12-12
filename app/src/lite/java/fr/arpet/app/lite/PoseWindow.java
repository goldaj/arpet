package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;

/** Short-lived exposure-time observations. Only offsets from the latest
 * pose and inertial moments are written on the wire. All clocks are relative. */
final class PoseWindow {
    static final int REQUEST=0x41525032,RESPONSE=0x41525232,REPLY_SIZE=64;
    static final long MS=1_000_000L;
    static final int MAX=24;
    private static final Vec2 ZERO=new Vec2(0,0);
    record Row(long time,Vec2 point,double height,double trust,
               Vec2 dv,double up,Vec2 moment,double rise){}
    // The absolute base stays on the device. It is not part of packet.
    record Query(long epoch,long serial,long time,long relative,byte[] packet,LivePoseFusion.Pose base){}
    record Reply(long epoch,long serial,long time,Vec2 shift,double height,double trust,
                 double residual,long cpuMicros,long roundtripNs,LivePoseFusion.Pose base,
                 Vec2 velocity,double riseRate){}
    private final ArrayDeque<Row> samples=new ArrayDeque<>(MAX);
    private long epoch=1,serial,first=-1;
    long epoch(){return epoch;}
    int size(){return samples.size();}
    void reset(){samples.clear();first=-1;epoch++;}

    Query observe(long stamp,LivePoseFusion.Pose p,double trust,
                  HorizontalMotion horizontal,VerticalMotion vertical){
        if(p==null||p.horizontal()==null||!Double.isFinite(p.height())||!Double.isFinite(trust)
                ||p.height()<.4||p.height()>2.4||stamp<=0)return null;
        var last=samples.peekLast();
        if(last!=null){
            long dt=stamp-last.time;
            if(dt<80*MS)return null;
            if(dt<=360*MS){
                var xz=horizontal.integrate(last.time,stamp);
                var y=vertical.integral(last.time,stamp);
                if(xz!=null&&y!=null&&xz.dv().length()<=3&&Math.abs(y.dv())<=3
                        &&xz.distance().length()<=.65&&Math.abs(y.distance())<=.65
                        &&last.point.distance(p.horizontal())<.18+dt*2.7e-9
                        &&Math.abs(last.height-p.height())<.11+dt*1.9e-9){
                    return append(new Row(stamp,p.horizontal(),p.height(),trust,xz.dv(),y.dv(),xz.distance(),y.distance()));
                }
            }
            // Never fabricate a zero impulse across an unavailable interval.
            reset();
        }
        return append(new Row(stamp,p.horizontal(),p.height(),trust,ZERO,0,ZERO,0));
    }
    Query append(Row r){
        if(first<0)first=r.time;
        while(!samples.isEmpty()&&(samples.size()>=MAX||r.time-samples.getFirst().time>3500*MS))
            samples.removeFirst();
        samples.addLast(r);
        if(samples.size()<6)return null;
        int measured=0;
        for(var s:samples)if(s.trust>=.45)measured++;
        if(measured<4)return null;
        long elapsed=r.time-first;
        var packet=ByteBuffer.allocate(32+44*samples.size());
        packet.putInt(REQUEST).putLong(epoch).putLong(++serial).putLong(elapsed).putInt(samples.size());
        for(var s:samples){
            packet.putFloat((float)((s.time-r.time)*1e-9))
                .putFloat((float)(s.point.x()-r.point.x())).putFloat((float)(s.height-r.height))
                .putFloat((float)(s.point.z()-r.point.z())).putFloat((float)s.trust)
                .putFloat((float)s.dv.x()).putFloat((float)s.up).putFloat((float)s.dv.z())
                .putFloat((float)s.moment.x()).putFloat((float)s.rise).putFloat((float)s.moment.z());
        }
        return new Query(epoch,serial,r.time,elapsed,packet.array(),new LivePoseFusion.Pose(r.point,r.height));
    }
    static Reply parse(Query q,byte[] bytes,long elapsed){
        if(bytes==null||bytes.length!=REPLY_SIZE)return null;
        var b=ByteBuffer.wrap(bytes);
        if(b.getInt()!=RESPONSE||b.getLong()!=q.epoch||b.getLong()!=q.serial||b.getLong()!=q.relative)return null;
        double x=b.getFloat(),y=b.getFloat(),z=b.getFloat(),trust=b.getFloat(),error=b.getFloat();
        double vx=b.getFloat(),vy=b.getFloat(),vz=b.getFloat();
        int micros=b.getInt();
        if(!Double.isFinite(x+y+z+trust+error+vx+vy+vz)||vx*vx+vy*vy+vz*vz>3.201*3.201||
                Math.sqrt(x*x+y*y+z*z)>.271||
                trust<0||trust>1||error<0||error>.051||micros<0||elapsed<0)return null;
        return new Reply(q.epoch,q.serial,q.time,new Vec2(x,z),y,trust,error,micros,elapsed,
            q.base,new Vec2(vx,vz),vy);
    }
}
