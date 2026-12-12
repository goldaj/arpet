package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Capture chronology, scale conditioning and confirmed loop closure in isolation. */
public final class ExposureAndScaleTest {
    private static final long MS=1_000_000L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static void require(boolean value,String what){if(!value)throw new AssertionError(what);}
    private static void exposure(){
        ExposureHistory h=new ExposureHistory();
        h.add(100*MS,40*MS,24*MS);
        h.add(220*MS,60*MS,24*MS);
        h.add(160*MS,30*MS,20*MS); // capture results can arrive out of order
        require(h.lookup(160*MS).midpointOffset()==25*MS,"midpoint");
        require(h.lookup(158*MS).midpointOffset()==32*MS,"used later metadata");
        require(h.lookup(220*MS).midpointOffset()==42*MS,"wrong exposure");
        require(h.lookup(99*MS)==null&&h.lookup(361*MS)==null,"unrelated metadata");
        CaptureTiming clock=new CaptureTiming();
        require(clock.capture(100*MS,210*MS,true,32*MS)==132*MS,"alignment");
        require(clock.capture(100*MS,260*MS,true,45*MS)==132*MS,"duplicate changed");
        require(clock.capture(160*MS,180*MS,true,25*MS)==180*MS,"future IMU");
        require(clock.capture(220*MS,525*MS,true,42*MS)<0,"old image recovered");
        clock.reset();
        require(clock.capture(100*MS,200*MS,true,34*MS)==134*MS,"midpoint base");
        require(clock.capture(133*MS,233*MS,true,30*MS)==163*MS,"overlapping exposures");
        clock.reset();h.clear();
        require(clock.capture(5100*MS,300*MS,false,32*MS)==300*MS,"unknown clock");
        require(h.lookup(220*MS)==null,"old stream reused");
    }
    private static void scale(){
        double height=1.25;
        for(int i=0;i<100;i++)
            height*=RelativeScale.adjust(1.005,.014,1.4,height,1.25,.12);
        require(height<1.30,"accumulated weak scale error "+height);
        require(RelativeScale.adjust(1,0,1.4,1.7,1.25,.12)==1,"rest height changed");
        require(RelativeScale.adjust(1.08,.001,1.4,1.25,1.25,.12)>1.079,"real lift erased");
        require(RelativeScale.adjust(.91,.001,1.4,1.8,1.25,.12)<.911,"return impeded");
        require(Math.abs(RelativeScale.adjust(.86,.01,1.3,1.08,1.6,.13)-.86)<1e-8,
            "standing height suppressed real descent");
        require(Math.abs(RelativeScale.adjust(1.14,.01,1.3,1.85,1.25,.13)-1.14)<1e-8,
            "standing height suppressed real rise");
        float[] v=WorldAnchorTest.basis(Math.PI/4);
        var a=WorldAnchorTest.f(new byte[128*192],v,1000*MS);
        var b=WorldAnchorTest.f(new byte[128*192],v,1120*MS);
        float[] pairs=new float[4*12];Vec2 centre=ZERO;
        for(int i=0;i<12;i++){
            int x=22+25*(i%4),y=48+20*(i/4);
            pairs[4*i]=pairs[4*i+2]=x;
            pairs[4*i+1]=pairs[4*i+3]=y;
            centre=centre.plus(GroundFlow.ground(b,x,y));
        }
        centre=centre.times(1./12);
        float[] empty=new float[0];
        var trace=new MatchTrace(pairs,empty,empty,empty,empty,a.time(),b.time(),.012,1);
        var original=new LocalGroundAnchor.Fit(new Vec2(.08,.02),1.01,12,14,.012);
        var revised=RelativeScale.mobileFit(original,a,b,1.1,trace);
        Vec2 expected=original.translation().plus(centre.times(original.heightRatio()));
        Vec2 actual=revised.translation().plus(centre.times(revised.heightRatio()));
        require(revised.heightRatio()<1.005&&expected.distance(actual)<.00001,"horizontal shift from scale");
        require(RelativeScale.mobileFit(original,b,a,1.1,trace)==original,"mismatched trace");
    }
    private static void closure(){
        var fusion=new LivePoseFusion();fusion.reset(1.25);fusion.update(ZERO,1000*MS);
        var fix=new AnchoredPose.Pose(new Vec2(.36,.03),1.32);
        require(!fusion.observeRevisit(fix,ZERO,1010*MS,1020*MS,8,.01),"weak revisit");
        require(!fusion.observeRevisit(new AnchoredPose.Pose(new Vec2(1,0),1.25),ZERO,
            1010*MS,1020*MS,18,.01),"large revisit");
        require(fusion.observeRevisit(fix,ZERO,1010*MS,1020*MS,18,.01),"confirmed revisit");
        require(fusion.velocity().equals(ZERO)&&fusion.predictionWeight()==0,"false velocity");
        var first=fusion.update(ZERO,1020*MS);
        require(first.horizontal().length()<=.028,"instantaneous correction");
        for(int i=1;i<=21;i++)fusion.update(ZERO,(1020+i*20)*MS);
        require(fusion.at(ZERO).horizontal().distance(fix.horizontal())<.015,"did not converge");
    }
    public static void main(String[] args){
        exposure();scale();closure();
        System.out.println("Exposure and scale contracts: 3 passed");
    }
}
