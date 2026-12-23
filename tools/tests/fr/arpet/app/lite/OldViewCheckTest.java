package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;

/** Synthetic protected views. The returned pose always comes from LocalGroundAnchor. */
public final class OldViewCheckTest {
    private static final long MS=1_000_000L,KEY=500*MS,NOW=5000*MS;
    private static final Vec2 SHIFT=new Vec2(.12,-.06);
    private static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
    private static LocalGroundAnchor.Fit grid(double degrees,double move,double noise){
        double a=Math.cos(Math.toRadians(degrees)),b=Math.sin(Math.toRadians(degrees));
        var points=new ArrayList<LocalGroundAnchor.Pair>();
        for(int j=0;j<3;j++)for(int i=0;i<4;i++){
            double x=(i-1.5)*.30,z=.5+j*.35;
            double error=noise*((i+j)%2==0?1:-1);
            Vec2 old=new Vec2(.09+move+a*x-b*z+error,.02+b*x+a*z);
            points.add(new LocalGroundAnchor.Pair(old,new Vec2(x,z),.1,14+i*30,20+j*38));
        }
        var fit=LocalGroundAnchor.fit(points);
        check(fit!=null,"synthetic registration failed");
        return fit;
    }

    private static void confirmed(){
        var c=new OldViewCheck();
        var a=grid(2.1,0,.002);
        var b=grid(2.3,.03,.002);
        Vec2 initial=b.translation();
        check(!c.confirm(KEY,NOW,a,SHIFT,.09)&&c.count()==1,"isolated match");
        check(Math.abs(c.angleDeg()-2.1)<.1&&c.gain()>.7,"held-out fit");
        check(!c.confirm(KEY,NOW,b,SHIFT,.09),"duplicate time");
        check(!c.confirm(KEY,NOW+25*MS,b,SHIFT,.09),"near duplicate");
        check(!c.confirm(KEY,NOW+130*MS,a,SHIFT,.09),"same geometry");
        check(c.confirm(KEY,NOW+260*MS,b,SHIFT.times(.95),.11)&&c.count()==2,"consistent return");
        check(b.translation().equals(initial)&&Math.abs(b.heightRatio()-1)<.002,"fit changed");
        c.clear();
        check(c.count()==0&&c.gain()==0&&c.angleDeg()==0,"reset diagnostics");
        check(!c.confirm(KEY,NOW+390*MS,a,SHIFT,.09),"pause");
    }

    private static void refuse(long key,long dt,LocalGroundAnchor.Fit next,Vec2 shift,double height){
        var c=new OldViewCheck();
        check(!c.confirm(KEY,NOW,grid(-2.2,0,.002),SHIFT,.04)&&c.count()==1,"negative angle");
        check(!c.confirm(key,NOW+dt*MS,next,shift,height),"inconsistent return");
    }
    private static void conflicts(){
        var b=grid(-2.2,.04,.002);
        refuse(KEY+MS,140,b,SHIFT,.04);
        refuse(KEY,500,b,SHIFT,.04);
        refuse(KEY,130,b,SHIFT.times(-1),.04);
        refuse(KEY,130,b,SHIFT,.18);
        refuse(KEY,130,grid(2.2,.04,.002),SHIFT,.04);
        refuse(KEY,130,grid(-2.2,.32,.002),SHIFT,.04);
        refuse(KEY,130,b,SHIFT.times(4),.04);
        refuse(KEY,130,b,SHIFT,Double.NaN);
    }

    private static void relocation(){
        var c=new OldViewCheck();
        var points=new ArrayList<>(grid(2.2,.03,.002).pairs());
        points.add(new LocalGroundAnchor.Pair(new Vec2(3,0),new Vec2(0,0),.5,85,110));
        var fit=LocalGroundAnchor.fit(points);
        check(fit!=null&&fit.inliers()==12&&fit.matches()==13,"outlier retained by floor fit");
        var f=new LivePoseFusion();
        var zero=new Vec2(0,0);
        f.reset(1.25);
        f.updateImage(zero,NOW,NOW+80*MS);
        check(f.observe(new AnchoredPose.Pose(zero,1.25),zero,NOW,NOW+120*MS,16),"initial fix");
        check(!c.confirm(KEY,NOW,grid(2.1,0,.002),SHIFT,.1),"premature relocation");
        check(c.confirm(KEY,NOW+130*MS,fit,SHIFT,.09),"one rejected outlier");
        check(f.relocate(new AnchoredPose.Pose(SHIFT,1.34),zero,NOW+130*MS,NOW+270*MS,fit.inliers()),
            "confirmed observation refused");
        var camera=f.updateImage(zero,NOW+200*MS,NOW+280*MS);
        check(camera.horizontal().length()>0&&camera.horizontal().length()<SHIFT.length(),"instant correction");
        check(f.velocity().equals(zero)&&f.motion.project(NOW+200*MS)==null,"correction became a velocity");
    }

    private static void ambiguous(){
        var c=new OldViewCheck();
        var fit=grid(2.1,0,0);
        check(!c.confirm(NOW-MS,NOW,fit,SHIFT,0)&&c.count()==0,"recent reference");
        check(!c.confirm(KEY,NOW,grid(0,0,0),SHIFT,0)&&c.count()==0,"pure translation");
        check(!c.confirm(KEY,NOW,grid(2,0,.018),SHIFT,0)&&c.count()==0,"inconsistent patches");
        var line=new ArrayList<LocalGroundAnchor.Pair>();
        for(int i=0;i<12;i++){
            Vec2 p=new Vec2(i*.10,.5);
            line.add(new LocalGroundAnchor.Pair(p,p,.1,10+8*i,14+6*i));
        }
        var collapsed=new LocalGroundAnchor.Fit(new Vec2(0,0),1,12,12,.02,line);
        check(!c.confirm(KEY,NOW,collapsed,SHIFT,0)&&c.count()==0,"collinear support");
        var view=new float[16];view[0]=1;view[6]=1;view[9]=-1;view[15]=1;
        var uniform=new GroundFlow.Frame(128,192,new byte[128*192],view,
            new LiteGeometry.Crop(1,1,.4,.7,90),1.25,KEY,new Vec2(0,0));
        var ref=LocalGroundAnchor.reference(uniform);
        check(ref.features().isEmpty(),"uniform image supplied corners");
        var blank=LocalGroundAnchor.estimate(ref,uniform,new Vec2(0,0),1);
        check(!c.confirm(KEY,NOW,blank,SHIFT,0)&&c.count()==0,"uniform image");
    }

    public static void main(String[] args){
        confirmed();conflicts();ambiguous();relocation();
        System.out.println("Old protected view checks: 4 passed");
    }
}
