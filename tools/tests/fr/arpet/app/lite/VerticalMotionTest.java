package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Two optical intervals checked against the accelerometer, never navigated by it. */
public final class VerticalMotionTest {
    private static final long MS=1_000_000L;
    private static final double BASE=1.10;
    private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    private static VerticalMotion motion(double up){
        VerticalMotion v=new VerticalMotion();
        for(long t=1000;t<=1200;t+=10)v.sample(t*MS,9.80665+up);
        v.commit(1000*MS,BASE,1100*MS,BASE);
        return v;
    }
    private static double result(VerticalMotion v,double dh){
        float[] view=WorldAnchorTest.basis(Math.PI/4);
        var a=WorldAnchorTest.f(new byte[128*192],view,1100*MS);
        var b=WorldAnchorTest.f(new byte[128*192],view,1200*MS);
        float[] pairs=new float[4*12],empty=new float[0];
        for(int i=0;i<12;i++){
            pairs[4*i]=pairs[4*i+2]=22+25*(i%4);
            pairs[4*i+1]=pairs[4*i+3]=48+20*(i/4);
        }
        var trace=new MatchTrace(pairs,empty,empty,empty,empty,a.time(),b.time(),.012,1);
        var fit=new LocalGroundAnchor.Fit(new Vec2(0,0),1+dh/BASE,12,14,.012);
        return (v.constrain(fit,a,b,BASE,a.time(),BASE,trace).heightRatio()-1)*BASE;
    }
    public static void main(String[] args){
        var rising=motion(2);
        check(Math.abs(rising.change(1000*MS,1100*MS,1200*MS)-.2)<1e-8,"triangle integral");
        check(Math.abs(result(rising,.02)-.02)<1e-8,"corroborated lift lost");
        check(result(rising,0)==0,"IMU motion invented");
        var still=motion(0);
        double h=result(still,.07);
        check(h>0&&h<.05&&still.correction<0,"spurious lift");
        h=result(still,-.07);
        check(h<0&&h>-.05&&still.correction>0,"spurious drop");
        still.reset();
        check(Math.abs(result(still,.07)-.07)<1e-8,"previous stream used");
        rising.clearSamples();
        for(int i=0;i<21;i++)if(i<4||i>13)rising.sample((1000+10*i)*MS,9.80665);
        rising.sample(1210*MS,Double.NaN);
        check(Math.abs(result(rising,.07)-.07)<1e-8&&Double.isNaN(rising.expected),"gap interpolated");
        System.out.println("Vertical motion contracts: 7 passed");
    }
}
