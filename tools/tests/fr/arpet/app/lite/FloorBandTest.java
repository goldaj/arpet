package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Two views cannot promote an untrusted key. Two sightings of a remembered
 * view on the same trajectory are needed for a correction. The origin remains
 * outside this fallback. All images are generated on a known flat surface. */
public final class FloorBandTest {
    private static final long START=1_000_000_000L,STEP=85_000_000L;
    private static final Vec2 ORIGIN=new Vec2(0,0);
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}

    static GroundFlow.Frame image(long t,Vec2 origin,double h,double angle,double yaw,int scene){
        var v=MotionFixture.orientation(yaw,Math.toRadians(angle),.018);
        var f=MotionFixture.image(t,origin,h,v,v,scene);
        for(int i=0;i<3;i++)v[i+12]=(float)(-h*v[i+4]);
        return new GroundFlow.Frame(f.width(),f.height(),f.grey(),v,f.crop(),h,t,ORIGIN);
    }

    private static void gates(){
        var old=image(START,ORIGIN,1.8,6,0,0);
        var pose=new AnchoredPose.Pose(ORIGIN,1.8);
        var recent=LocalWindow.advance(old,pose,null,null);
        var next=image(START+STEP,new Vec2(.009,-.002),1.8,6,.002,0);
        check(recent.search(next,null,false,()->false)==null,"no work before origin without budget");
        var prior=recent.search(next,null,true,()->false);
        check(prior!=null&&!prior.key().reference().band(),"preserve original search under load");
        // Interrupt column selection, then interrupt the reciprocal search.
        // No partial result may displace the ordinary proposal or its trace.
        for(int allowance:new int[]{0,5,12}){
            int[] checks={0};
            MatchTrace.start();
            var fallback=recent.search(next,null,true,()->checks[0]++<allowance);
            var snapshot=MatchTrace.finish();
            check(fallback!=null&&fallback.fit().equals(prior.fit()),"partial grid displaced original");
            check(snapshot.bandLimited()&&snapshot.residual()==prior.fit().residual(),"lost trace on timeout");
            check((snapshot.band()>=14)==(allowance==12),"wrong interruption stage");
        }
        int[] checks={0};
        check(recent.search(next,null,false,()->checks[0]++<14)==null,"published partial pre-origin match");
        MatchTrace.start();
        var match=recent.search(next,null,false,()->true);
        var trace=MatchTrace.finish();
        check(match!=null&&match.key().reference().band()&&LocalWindow.strong(match.fit()),"no pre-origin pair");
        check(!trace.bandLimited()&&trace.band()==match.key().reference().features().size()&&trace.band()>trace.coarse(),"selection");
        check(trace.accepted().length==match.fit().inliers()*4&&trace.frameTime()==next.time(),"trace");
        var points=match.key().reference().features();
        check(points.size()<=LocalGroundAnchor.GRID_SIZE,"bounded corner count");
        for(int i=0;i<points.size();i++)for(int j=0;j<i;j++){
            var a=points.get(i);var b=points.get(j);
            check(Math.hypot(a.x()-b.x(),a.y()-b.y())>=8,"duplicate vote");
        }
        check(recent.search(image(START+8*STEP,ORIGIN,1.8,6,0,0),null,false,()->true)==null,"interruption");
        var blur=new GroundFlow.Frame(next.width(),next.height(),next.grey(),next.view(),next.crop(),
            1.8,next.time(),ORIGIN,45);
        check(recent.search(blur,null,false,()->true)==null,"motion blur");
        var expected=new LocalGroundAnchor.Fit(new Vec2(.34,0),1,19,19,.003);
        check(!FloorBand.consistent(match.fit(),expected,1.8),"contradictory translation");
        var wrongHeight=new LocalGroundAnchor.Fit(match.fit().translation(),1.05,19,19,.003);
        check(!FloorBand.consistent(match.fit(),wrongHeight,1.8),"contradictory height");
        var faint=image(START,ORIGIN,1.8,0,0,7);
        check(!FloorContrast.useful(faint)&&FloorBand.faint(faint),"missed weak detail on ground");
        for(int scene:new int[]{3,4,5,6})check(!FloorBand.faint(image(START,ORIGIN,1.8,0,0,scene)),
            "amplified an ambiguous floor");
        var coupled=new LocalGroundAnchor.Fit(new Vec2(.08,0),1.05,15,15,.010);
        check(!FloorBand.bounded(coupled,ORIGIN,1,1.8),"unsupported combined shift");
        check(FloorBand.bounded(coupled,new Vec2(.06,0),1.03,1.8),"guided shift lost");
        check(FloorBand.bounded(expected,new Vec2(.32,0),.99,1.8),"bounded displacement instead of innovation");
        var noisy=new LocalGroundAnchor.Fit(new Vec2(.068,0),1,15,15,.011);
        check(!FloorBand.bounded(noisy,ORIGIN,1,1.8),"large innovation with high residual");
        check(FloorBand.bounded(noisy,new Vec2(.05,0),1,1.8),"noisy fit near guide");
        for(int scene:new int[]{3,4,5,6}){
            var flat=LocalWindow.advance(image(START,ORIGIN,1.8,6,0,scene),pose,null,null);
            check(flat.search(image(START+STEP,ORIGIN,1.8,6,.002,scene),null,false,()->true)==null,
                "noise, stripe or repeated pattern");
        }
    }

    private static void confirm(LocalMemory memory,LocalWindow.Key key){
        GroundFlow.Frame previous=image(START+4_000_000_000L-STEP,ORIGIN,1.8,6,0,0);
        for(int i=0;i<2;i++){
            long time=START+4_000_000_000L+i*STEP;
            var frame=image(time,new Vec2(.008*i,-.003*i),1.8,6,.002*i,0);
            var view=new AnchoredPose.Pose(new Vec2(.12,0),1.8);
            var prior=new LocalWindow(previous,view,null,-1,null,true,previous.time(),null,null);
            var picked=memory.suggest(frame,prior);
            check(picked==key,"not selected on a return");
            var fit=LocalGroundAnchor.revisit(key.reference(),frame);
            check(fit!=null,"missing independent verification");
            var probe=new LocalMemory.Probe(key,fit,null);
            var target=new AnchoredPose.Pose(key.pose().horizontal().plus(fit.translation()),
                key.pose().height()*fit.heightRatio());
            var local=new AnchoredPose.Pose(new Vec2(.12+.008*i,-.003*i),1.8);
            boolean valid=memory.confirms(probe,target,local,prior,time);
            check(valid==(i==1),"return needs two matching displacements");
            if(i==1){
                check(!memory.confirms(probe,target,new AnchoredPose.Pose(ORIGIN,1.8),prior,time),"conflict");
                memory.interrupt();
                check(!memory.confirms(probe,target,local,prior,time),"confirmation survived break");
            }else memory.update(probe,target,time);
            previous=frame;
        }
    }

    public static void main(String[] args){
        gates();
        int stored=0,tested=0,returns=0,wrong=0;
        for(int scene:new int[]{0,2,7,8})for(double h:new double[]{1.58,1.8})for(int pitch:new int[]{0,3,6,9,12,16}){
            var memory=new LocalMemory();
            var pose=new AnchoredPose.Pose(ORIGIN,h);
            var state=LocalWindow.advance(image(START,ORIGIN,h,pitch,0,scene),pose,null,null);
            for(int i=1;i<=5;i++){
                var p=new Vec2(.009*i,-.002*i);
                var view=image(START+STEP*i,p,h,pitch,.002*i,scene);
                var match=state.search(view);
                if(match!=null)memory.remember(match);
                if(i<=2)check(memory.size()==0,"stored a provisional key");
                state=LocalWindow.advance(view,new AnchoredPose.Pose(p,h),state,match);
            }
            if(memory.size()>0)stored++;
            var keep=state.saved();
            if(h==1.8&&scene==0&&pitch==6){
                check(keep!=null&&keep.reference().band()&&memory.size()==1,"missing 6 degree floor");
                confirm(memory,keep);
            }
            if(keep==null)continue;
            for(int j=0;j<20;j++){
                var p=new Vec2(.002*j,-.001*j);
                boolean diff=j>=10;
                var frame=image(START+4_000_000_000L+j*100_000_000L,p,h,pitch,.0007*j,diff?(scene==2?8:2):scene);
                if(!diff)tested++;
                if(LocalGroundAnchor.revisit(keep.reference(),frame)!=null){
                    if(diff)wrong++;else returns++;
                }
            }
        }
        check(stored>=35&&returns>tested*.65&&wrong==0,"insufficient coverage or wrong decor");
        System.out.printf("Floor band: %d/48 remembered, %d/%d verified, %d/%d incorrect%n",
            stored,returns,tested,wrong,tested);
    }
}
