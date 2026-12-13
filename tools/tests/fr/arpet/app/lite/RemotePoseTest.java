package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class RemotePoseTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static void test(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static PoseWindow.Query sample(){
        var x=new HorizontalMotion();
        var y=new VerticalMotion();
        long t0=123_456_000*MS;
        var w=new PoseWindow();
        PoseWindow.Query q=null;
        for(int i=0;i<16;i++){
            for(long t=t0+Math.max(0,i*100-90)*MS;t<=t0+i*100*MS;t+=10*MS){
                x.sample(t,0,0);y.sample(t,9.80665);
            }
            boolean last=i==15;
            var p=new LivePoseFusion.Pose(new Vec2(17+i*.01,-4),1.25-i*.03+(last?.10:0));
            q=w.observe(t0+i*100*MS,p,last?.25:.92,x,y);
        }
        test(q!=null&&w.size()==16&&q.relative()==1500*MS,"history");
        var b=ByteBuffer.wrap(q.packet());
        test(b.getInt()==PoseWindow.REQUEST&&b.getLong()==q.epoch()&&b.getLong()==q.serial()
            &&b.getLong()==1500*MS&&b.getInt()==16,"packet");
        test(Math.abs(b.getFloat()+1.5)<.00001&&Math.abs(b.getFloat()+.15)<.00001,"offsets");
        test(w.observe(t0+1900*MS,new LivePoseFusion.Pose(ZERO,1),.90,x,y)==null
              &&w.epoch()!=q.epoch()&&w.size()==1,"gap retained");
        return q;
    }
    private static PoseWindow.Query step(){
        var window=new PoseWindow();
        PoseWindow.Query q=null;
        for(int i=0;i<18;i++){
            q=window.append(new PoseWindow.Row((1+i)*100*MS,ZERO,i<15?1.25:1.318,.95,ZERO,0,ZERO,0),.08);
        }
        test(q!=null,"persistent step not submitted");
        return q;
    }
    private static PoseWindow.Reply msg(PoseWindow.Query q,long epoch,long serial,long stamp,float x,float y,float trust){
        byte[] wire=ByteBuffer.allocate(PoseWindow.REPLY_SIZE).putInt(PoseWindow.RESPONSE)
            .putLong(epoch).putLong(serial).putLong(stamp).putFloat(x).putFloat(y).putFloat(0)
            .putFloat(trust).putFloat(.001f).putFloat(.1f).putFloat(-.3f).putFloat(0).putInt(1750).array();
        return PoseWindow.parse(q,wire,300*MS);
    }
    public static void main(String[] args)throws Exception{
        var q=sample();long e=q.epoch(),n=q.serial(),t=q.relative(),time=q.time();
        test(msg(q,e+1,n,t,0,0,1)==null&&msg(q,e,n-1,t,0,0,1)==null&&msg(q,e,n,t+1,0,0,1)==null,"association");
        test(msg(q,e,n,t,0,Float.NaN,1)==null&&msg(q,e,n,t,0,.4f,1)==null,"invalid");
        var fix=new PoseAdjustment();fix.reset(e);
        var req=msg(q,e,n,t,.035f,-.08f,.95f);
        var local=new LivePoseFusion.Pose(new Vec2(4,5),1.14);
        long now=time+300*MS;
        fix.render(local,now-33*MS);
        test(fix.accept(req,now,now+90*MS),"rejected dated result");
        var moved=fix.render(local,now);
        var noise=new PoseAdjustment();
        noise.reset(e);
        var marginal=new PoseWindow.Reply(e,n,time,new Vec2(.025,0),-.009,.61,.016,1000,30*MS,local,new Vec2(0,0),0);
        noise.render(local,time);
        test(noise.accept(marginal,time+80*MS,time+159*MS)&&noise.decision().equals("neutral"),"sensor noise");
        test(noise.render(local,time+80*MS).equals(local),"marginal response moved camera");
        double offset=moved.horizontal().x()-4;
        test(offset>0&&offset<.03&&moved.height()<1.14,"wrong correction");
        test(!fix.accept(req,now,now+90*MS),"duplicate");
        test(fix.render(local,now).equals(moved),"same frame moved");
        test(fix.render(new LivePoseFusion.Pose(new Vec2(4.5,5),1.14),now+33*MS).horizontal().x()>4.5,"lost local motion");
        for(int i=2;i<=60;i++)fix.render(local,now+i*33*MS);
        test(Math.hypot(fix.rise(),fix.shift().length())<.0001,"offset stuck");
        fix.reset(e);
        test(!fix.accept(req,now+400*MS,now+480*MS),"stale");
        fix.reset(e+1);
        test(!fix.accept(req,now,now+90*MS),"epoch");
        System.out.println("PASS delayed pose, discontinuities, motion after capture and private payload");
        if(args.length==1){
            Properties p=new Properties();
            try(InputStream in=Files.newInputStream(Path.of(args[0]))){p.load(in);}
            try(PoseLink link=new PoseLink(p.getProperty("address"),p.getProperty("certificate"))){
                for(int i=0;i<9;i++){
                    boolean persistent=i==8;
                    var packet=persistent?step():sample();
                    test(link.offer(packet),"request not submitted");
                    PoseWindow.Reply r=null;
                    for(int j=0;j<800&&r==null&&link.failures()==0;j++){Thread.sleep(5);r=link.poll();}
                    test(r!=null,"connection "+link.issue());
                    System.out.printf(java.util.Locale.ROOT,"%s y=%.4f, trust=%.2f, server %d μs, round trip %.1f ms%n",
                        persistent?"persistent":"outlier",r.height(),r.trust(),r.cpuMicros(),r.roundtripNs()/1e6);
                    if(persistent)test(Math.abs(r.height()+.068)<.003&&r.trust()>.65,"persistent step not corrected");
                    else test(r.height()<-.07&&r.height()>-.115&&r.trust()>.7,"incorrect response");
                    Thread.sleep(100);
                }
            }
        }
    }
}
