package fr.arpet.app.lite;

import java.util.Arrays;
import java.util.List;

/** A static mask is a display hint. Replaying it must never add a point,
 * hide a moving silhouette or outlast the original exposure. */
public final class ReliefFillTest {
    private static final int W=128,H=192,SIZE=W*H;
    private static void check(boolean ok,String tag){if(!ok)throw new AssertionError(tag);}
    private static int nonzero(byte[] a){
        int count=0;if(a!=null)for(var d:a)if(d!=0)count++;
        return count;
    }
    private static DepthSweep.View fixed(int i,int mode){
        return DepthSweepTest.view(i,mode,0,0,0,.50);
    }
    private static DepthMatte.Layer layer(DepthSweep.View v,int left){
        byte[] depth=new byte[SIZE];
        for(int y=82;y<104;y++)for(int x=left;x<left+16;x++)depth[y*W+x]=60;
        return DepthMatte.build(v,new DepthSweep.Result(List.of(),0,0,0,-1,depth),List.of());
    }

    private static DepthSweep.View plain(int index,double x){
        var view=DepthSweepTest.view(index,1,x,0,0,1.05);
        return new DepthSweep.View(view.image(),view.camera(),null);
    }

    private static void lowFoot(){
        // Isolate expansion after triangulation. Everything outside the
        // supplied pair looks equally convincing at ground depth.
        var now=plain(4,0);var left=plain(2,-.12);
        var third=new DepthSweep.View[]{plain(3,.12)};
        var seeds=new java.util.ArrayList<DepthSweep.Point>();
        var c=now.camera();
        for(int x:new int[]{58,64}){
            var ray=c.ray(x,96);
            double z=(.322-c.centre().y())/ray.y();
            seeds.add(new DepthSweep.Point(x,96,c.centre().plus(ray.times(z)),z,.97,0,true));
        }
        var fill=new ReliefFill();
        check(nonzero(fill.build(now,left,third,1,seeds.subList(0,1),new int[]{0}))==0,"lone point");
        var field=fill.build(now,left,third,1,seeds,new int[2]);
        check(nonzero(field)>12&&field[96*W+58]!=0,"thin low object");
        check(field[96*W+70]==0&&field[96*W+52]==0&&field[104*W+58]==0,"ambiguous floor spread");
    }

    public static void main(String[] args){
        lowFoot();
        var stereo=new DepthSweep();
        int expanded=0,behind=0,fore=0,available=0;
        for(int n=0;n<9;n++){
            var frame=DepthSweepTest.view(n,0);
            var result=stereo.measure(frame);
            if(n<2)check(result.field()==null,"two views extended");
            if(nonzero(result.field())==0)continue;
            expanded++;
            var camera=frame.camera();
            for(int y=0;y<H;y++)for(int x=0;x<W;x++){
                var p=DepthSweepTest.intersect(camera,camera.ray(x,y));
                double z=p.minus(camera.centre()).dot(camera.forward());
                boolean top=Math.abs(p.y()-.68)<.01&&z<2.45;
                if(top)available++;
                double far=(result.field()[y*W+x]&255)*DepthMatte.STEP;
                if(far==0||far>=2.55)continue;
                if(top)fore++;
                if(z>2.65||p.y()<.08)behind++;
            }
        }
        System.out.printf("Relief · table %d/%d, fond ou sol %d, vues %d%n",fore,available,behind,expanded);
        check(expanded>=4&&fore>300,"missing foreground");
        check(behind<.06*fore,"foreground bleeding into floor or wall");
        stereo.clear();
        for(int i=0;i<5;i++)check(nonzero(stereo.measure(fixed(i,0)).field())==0,"pure rotation");
        stereo.clear();
        for(int i=0;i<7;i++){
            var v=DepthSweepTest.view(i,4);
            var result=stereo.measure(v);
            if(result.field()==null)continue;
            for(int y=0;y<H;y++)for(int x=27;x<96;x++)
                check(result.field()[y*W+x]==0,"person entered the static mask");
        }

        var history=new ReliefHistory();
        var original=layer(fixed(0,0),56).distances();
        var copy=original.clone();
        history.merge(fixed(0,0),original);
        check(nonzero(history.merge(fixed(1,0),null))>200,"matching view");
        check(history.restored()>200,"revalidated count");
        check(nonzero(history.merge(fixed(2,4),null))==0,"dynamic interruption");
        check(history.restored()==0,"stale count");
        check(nonzero(history.merge(fixed(3,0),null))==0,"history self-reinforced");
        check(Arrays.equals(original,copy),"input modified");
        history.merge(fixed(4,0),original);
        var other=fixed(5,0);
        for(int i=0;i<SIZE;i++)other.image().grey()[i]^=(byte)128;
        check(nonzero(history.merge(other,null))==0,"replaced wall");
        history.clear();
        check(nonzero(history.merge(fixed(6,0),null))==0,"reset");
        var matte=new DepthMatte(W,H);
        var a=fixed(7,0);var b=fixed(8,0);
        var first=layer(a,22);var second=layer(b,90);
        var both=matte.project(first,second,b.camera(),b.image());
        check(both!=null&&both.pixels()==704,"successive evidence");
        var later=fixed(11,0);
        var fresh=matte.project(first,second,later.camera(),later.image());
        check(fresh!=null&&fresh.pixels()==352,"independent expiry");
        var end=fixed(13,0);
        check(matte.project(first,second,end.camera(),end.image())==null,"stale overlay");
    }
}
