package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Sparse asynchronous stereo on consecutive positions of a single lens.
 * Plane sweep in inverse depth. Reject a rotation-only baseline, flat or
 * repetitive patches, and intersections below the assumed floor. */
final class DepthSweep {
    record View(GroundFlow.Frame image,Camera camera,SceneObjects.Mask mask){
        boolean sameImage(View other){
            return camera.time()==other.camera.time()&&image.grey()==other.image.grey()
                &&image.crop().equals(other.image.crop());
        }
    }
    record Point(int x,int y,V world,double depth,double score,int label,boolean checked){}
    record Pause(byte[] field,long age,int pixels){}
    record Result(List<Point> points,int tested,int checked,double baseline,long keyTime,byte[] field,SurfaceWitness challenge,Pause pause,SightBand band){
        Result(List<Point> points,int tested,int checked,double baseline,long keyTime,byte[] field,SurfaceWitness challenge,Pause pause){
            this(points,tested,checked,baseline,keyTime,field,challenge,pause,null);
        }
        Result(List<Point> points,int tested,int checked,double baseline,long keyTime,byte[] field,SurfaceWitness challenge){
            this(points,tested,checked,baseline,keyTime,field,challenge,null);
        }
        Result(List<Point> points,int tested,int checked,double baseline,long keyTime,byte[] field){
            this(points,tested,checked,baseline,keyTime,field,null);
        }
        Result(List<Point> points,int tested,int checked,double baseline,long keyTime){
            this(points,tested,checked,baseline,keyTime,null);
        }
    }
    final PairAlignment alignment=new PairAlignment();
    private final ReliefHistory history=new ReliefHistory();
    private ReliefHistory support;
    private final ParallaxBound bound=new ParallaxBound();
    private final UprightSweep upright=new UprightSweep();
    private final BaseContour base=new BaseContour();
    private final ReliefFill fill=new ReliefFill();
    private int phase,extraEyes,extraSamples;
    int detailTrials,detailPoints;
    int extraEyes(){return extraEyes;}
    int extraSamples(){return extraSamples;}
    private int[] witness=new int[0];
    private final ArrayList<View> keys=new ArrayList<>(7);
    private static final double LOW=1/5.,HIGH=1/.32;
    private static final int R=2,WIDTH=R*2+1;
    private final double[] costs=new double[86];
    private final double[] patch=new double[WIDTH*WIDTH];
    private final double[] offX=new double[WIDTH*WIDTH],offY=new double[WIDTH*WIDTH];

    void clear(){pending.clear();keys.clear();history.clear();alignment.clear();support=null;upright.clear();base.begin();phase=0;}
    UprightSweep.Review uprights(){return upright.latest();}
    BaseContour.Review contacts(){return base.latest();}
    int restored(){return history.restored();}
    long sourceAge(){return history.sourceAge();}
    // Once per measured exposure only, before a possible asynchronous label.
    ReliefHistory snapshot(DepthMatte.Layer measured){
        var sources=history.snapshot(measured);
        if(sources!=null&&measured!=null){
            long t=measured.view().camera().time();
            int minimum=support==null?64:Math.max(64,support.samples()*(t-support.stamp()>2_000_000_000L?2:4)/5);
            var choice=sources.strongest(t,minimum);
            if(choice!=null)support=choice;
        }
        return sources!=null?sources:support==null?null:support.snapshot();
    }
    ReliefHistory snapshot(){return history.snapshot();}
    boolean lacksThirdView(){return keys.size()<2;}
    int exclude(View source){
        int n=history.exclude(source);
        if(support!=null&&source.mask()!=null&&source.mask().hasMotion()){
            // A late label cannot reinstate even part of an old silhouette.
            support=null;
        }
        return n;
    }
    private Pause review(View now){
        if(support==null)return null;
        if(now.mask()!=null&&now.mask().hasMotion()){support=null;return null;}
        byte[] prior=support.pause(now);
        if(prior==null){support=null;return null;}
        return new Pause(prior,support.sourceAge(),support.restored());
    }
    // A slow detector may finish after the stereo pass. Enrich only the
    // original key, never a later position nor the measured geometry.
    boolean label(View source){
        if(source.mask()==null)return false;
        if(source.mask().hasMotion())pending.removeIf(p->p.first.sameImage(source)||p.other.sameImage(source));
        for(int i=keys.size()-1;i>=0;i--){
            var key=keys.get(i);
            if(!key.sameImage(source)||key.mask()!=null)continue;
            keys.set(i,new View(key.image(),key.camera(),source.mask()));return true;
        }
        return false;
    }
    Result measure(View now){return measure(now,1);}
    Result measure(View now,int stride){return measure(now,stride,Collections.emptyList());}
    Result measure(View now,int stride,List<View> witnesses){
        extraEyes=extraSamples=0;alignment.reset();
        upright.begin();
        base.begin();detailTrials=detailPoints=laterTrials=laterPoints=0;
        if(stride!=1&&stride!=2&&stride!=4&&stride!=8)throw new IllegalArgumentException("stereo stride");
        var f=now.image;
        var c=now.camera;
        if(f.blurred()||c==null)return new Result(Collections.emptyList(),0,0,0,-1);
        View key=null;
        double best=1e6,span=0;
        for(int i=keys.size()-1;i>=0;i--){
            View v=keys.get(i);
            long age=c.time()-v.camera.time();
            if(age>4_200_000_000L||age<=0||!f.crop().equals(v.image.crop())){
                keys.remove(i);continue;
            }
            double distance=c.centre().minus(v.camera.centre()).norm();
            double cos=c.forward().dot(v.camera.forward());
            if(distance<.075||distance>.68||cos<.824)continue;
            double cost=Math.abs(distance-.225)+.83*(1-cos)+age*2.7e-11;
            if(cost<best){key=v;span=distance;best=cost;}
        }
        // Use skipped, measured exposures only when the normal batch has
        // no useful pair or third ray. They never enter the long-lived keys.
        boolean extraKey=false;
        if(key==null||best>.095)for(var candidate:witnesses){
            var eye=candidate.camera;
            long age=c.time()-eye.time();
            if(age<50_000_000L||age>1450_000_000L||candidate.image.blurred()||!f.crop().equals(candidate.image.crop()))continue;
            double distance=c.centre().minus(eye.centre()).norm(),cos=c.forward().dot(eye.forward());
            if(distance<.09||distance>.5||cos<.885)continue;
            double cost=.019+Math.abs(distance-.21)+.97*(1-cos)+age*3.1e-11;
            if(cost<best){key=candidate;span=distance;best=cost;extraKey=true;}
        }
        var checks=new View[keys.size()+3];
        int available=0;
        if(key!=null){
            for(var k:keys)if(k!=key&&c.forward().dot(k.camera.forward())>.86){
                double d=c.centre().minus(k.camera.centre()).norm();
                if(d>.54||Math.min(d,k.camera.centre().minus(key.camera.centre()).norm())<=.062)continue;
                checks[available++]=k;
            }
        }
        int original=available;
        if(key!=null&&available<5){
            for(int i=witnesses.size()-1;i>=0&&available<Math.min(5,original+3);i--){
                var k=witnesses.get(i);var eye=k.camera;
                long age=c.time()-eye.time();
                if(k==key||age<50_000_000L||age>1450_000_000L||k.image.blurred()||!f.crop().equals(k.image.crop())||
                    c.forward().dot(eye.forward())<.90)continue;
                double d=c.centre().minus(eye.centre()).norm();
                if(d<.071||d>.50||eye.centre().minus(key.camera.centre()).norm()<.071)continue;
                boolean distinct=true;
                for(int j=0;j<available;j++)if(eye.time()==checks[j].camera.time()||
                    eye.centre().minus(checks[j].camera.centre()).norm()<.045){distinct=false;break;}
                if(distinct)checks[available++]=k;
            }
        }
        extraEyes=available-original+(extraKey?1:0);
        if(keys.isEmpty()||different(keys.get(keys.size()-1).camera,c)){
            if(keys.size()>=7)keys.remove(0);
            keys.add(now);
        }
        if(key==null)return new Result(Collections.emptyList(),0,0,0,-1,history.merge(now,null),null,review(now));
        if(available>0||stride==1){
            key=alignment.refine(now,key,stride<=2);
            // Avoid adding work for distant witnesses under load.
            for(int j=0;j<Math.min(available,stride>2?2:6);j++)checks[j]=alignment.refine(now,checks[j],stride<=2&&j<3);
        }
        // The regular grid often misses every corner of a small object.
        // Test actual keypoints with the same photometric three-view check.
        // No extra sweeps during warm-up, without a witness or at low budget.
        var seeds=search(now,key,checks,available,original,extraKey,stride,false,0,0);
        ArrayList<Point> cloud=seeds.cloud;
        int checked=seeds.checked,count=seeds.count;
        byte[] field=checked==0?null:fill.build(now,key,checks,available,cloud,witness);
        if(available>0){
            field=bound.extend(now,key,checks,available,field);
            field=upright.extend(now,key,checks,available,field);
            field=base.extend(now,key,checks,available,field);
        }
        revisit(now,cloud,stride);
        checked+=laterPoints;
        savePair(now,key,cloud);
        return new Result(Collections.unmodifiableList(cloud),count,checked,span,key.camera.time(),history.merge(now,field),
            available>0?new SurfaceWitness(now,key,checks,available,stride<=2):null,review(now),stride<=2?new SightBand(now,key):null);
    }

    private record Seeds(ArrayList<Point> cloud,int count,int checked){}
    private Seeds search(View now,View key,View[] checks,int available,int original,boolean extraKey,
                         int stride,boolean repeat,int ox,int oy){
        var f=now.image;var c=now.camera;
        final var features=!repeat&&available>0&&stride<=2?alignment.signature(now):null;
        int detail=features==null?0:Math.min(features.size(),72/stride);
        int capacity=((f.width()+5)/6)*((f.height()+5)/6)+detail;
        if(witness.length<capacity)witness=new int[capacity];
        ArrayList<Point> cloud=new ArrayList<>();
        int count=0,checked=0;
        var other=key.camera;
        var d=c.centre().minus(other.centre());
        double dx=d.dot(other.right()),dy=d.dot(other.up()),dz=d.dot(other.forward());
        // Rotate the sampling grid. The patch fit can tolerate some shear,
        // but never move a sample away from its epipolar ray to force a hit.
        offsets(c,other);
        // Keep 2 x 2 neighbourhoods for surface support even at low cost.
        // Rotate the chosen groups across captures to avoid a permanent hole.
        int selected=phase++&(stride-1);
        // Run regular seeds before optional ones: a nearby corner must
        // not displace a grid patch in the region-growing queue.
        int rows=(f.height()-3)/6;
        for(int r=0;r<=rows;r++){
            if(Thread.currentThread().isInterrupted())break;
            boolean corner=r==rows;
            int row=4+r*6+oy;
            for(int sample=corner?0:4+ox;sample<(corner?detail:f.width()-4);sample+=corner?1:6){
                int x=sample,y=row;
                if(corner){
                    var point=features.points()[sample];x=point.x();y=point.y();
                    if(!repeat&&(x/2)%3==2&&(y/2)%3==2)continue;
                    detailTrials++;
                }else if(((x/12+5*(y/12))&(stride-1))!=selected)continue;
                int type=now.mask==null?0:now.mask.label(x,y);
                if(SceneObjects.moving(type))continue;
                double power=prepare(f,x,y);
                if(power<25*25)continue;
                V ray=c.ray(x,y);
                double a=ray.dot(other.right()),b=ray.dot(other.up()),z=ray.dot(other.forward());
                if(z<=.45)continue;
                double shift=Math.hypot((dx*z-dz*a)*other.fx(),(dy*z-dz*b)*other.fy())/(z*z);
                if(shift<4)continue;
                double start=Math.max(LOW,-ray.y()/(c.centre().y()+.36));
                double end=HIGH;
                if(end-start<.16)continue;
                int n=Math.min(costs.length-1,Math.max(8,(int)Math.ceil((end-start)*shift/1.05)));
                double step=(end-start)/n;
                int winner=-1;
                double match=.79;
                count++;
                for(int i=0;i<=n;i++){
                    double inv=start+step*i;
                    double denom=z+dz*inv;
                    if(denom<=.48||denom>1.8){costs[i]=-1;continue;}
                    double u=other.cx()+other.fx()*(a+dx*inv)/denom;
                    double v=other.cy()+other.fy()*(b+dy*inv)/denom;
                    double value=correlate(key,u,v,1/denom,power,type);
                    costs[i]=value;
                    if(value>match){winner=i;match=value;}
                }
                if(winner<=0||winner>=n||corner&&match<.875)continue;
                double rival=-1;
                for(int i=0;i<=n;i++)if(Math.abs(i-winner)>2)rival=Math.max(rival,costs[i]);
                if(match-rival<(corner?.145:.105))continue;
                double prev=costs[winner-1],next=costs[winner+1];
                double curvature=2*match-prev-next;
                if(curvature<.04||prev==-1||next==-1)continue;
                double inv=start+step*(winner+.5*(next-prev)/curvature);
                double depth=1/inv;
                if(inv*shift<4.2||depth>5||!Double.isFinite(depth))continue;
                V p=c.centre().plus(ray.times(depth));
                if(p.y()<-.115||p.y()>3.)continue;
                int index=bestThird(p,c,other,f.width(),f.height(),checks,available);
                boolean verified=index>=0;
                if(verified){
                    var check=checks[index];
                    double decision=triple(c,ray,key,check,inv,step,power,type);
                    boolean second=decision<=0;
                    if(decision<=0&&available>=2&&match>=.90&&match-rival>.145){
                        int nextEye=another(p,c,other,f.width(),f.height(),checks,0,available,index);
                        if(nextEye>=0){
                            check=checks[nextEye];index=nextEye;
                            decision=triple(c,ray,key,check,inv,step,power,type);
                        }
                    }
                    if(decision<=0)continue;
                    depth=1/decision;
                    p=c.centre().plus(ray.times(depth));
                    if(depth>5||p.y()<-.115||p.y()>3.)continue;
                    if(corner&&(decision*shift<6||Math.abs(decision-inv)>.65*step))continue;
                    if((second||corner)&&available>2){
                        int strong=0,bad=0;
                        for(int j=0;j<available;j++){
                            if(j==index)continue;
                            View test=checks[j];Camera eye=test.camera;
                            double f1=project(decision,test,c.centre().minus(eye.centre()),ray,xy);
                            if(f1<.52||f1>1.55||xy[0]<5||xy[1]<5||xy[0]>=f.width()-6||xy[1]>=f.height()-6)continue;
                            offsets(c,eye);
                            double q=correlate(test,xy[0],xy[1],f1,power,type);
                            if(q>(corner?.765:.68)){strong++;break;}
                            if(q<.18)bad++;
                        }
                        offsets(c,other);
                        if(strong==0&&(bad>0||corner&&match<.94))continue;
                    }
                    // Carry only a corroborated, static class into frames
                    // processed in between inference passes.
                    if(now.mask==null&&key.mask!=null&&check.mask!=null){
                        int kind=classAt(key,p);
                        if(SceneObjects.fixed(kind)&&classAt(check,p)==kind)type=kind;
                    }
                    if(index>=original||extraKey)extraSamples++;
                    witness[cloud.size()]=index;
                    checked++;
                }
                if(!verified&&(repeat||corner||match<.9))continue;
                if(corner)detailPoints++;
                cloud.add(new Point(x,y,p,depth,match,type,verified));
            }
        }
        return new Seeds(cloud,count,checked);
    }

    /** Independent second pass over one real exposure and two distinct
     * views, including a newer one. A different sampling lattice looks
     * between the primary grid points. No texture, history, held mask
     * or predicted depth can be read by this search. */
    Result revisit(View now,View key,View check,View witness,int stride,int ox,int oy){
        if(!now.image.crop().equals(key.image.crop())||!now.image.crop().equals(check.image.crop())||
            now.image.blurred()||key.image.blurred()||check.image.blurred()||
            now.camera.time()==key.camera.time()||now.camera.time()>=check.camera.time()||
            key.camera.time()==check.camera.time())throw new IllegalArgumentException("exposures");
        alignment.reset();extraEyes=extraSamples=0;
        key=alignment.refine(now,key,true);
        check=alignment.refine(now,check,true);
        var seeds=search(now,key,new View[]{check},1,1,false,stride,true,ox,oy);
        var confirmed=new ArrayList<Point>();
        if(witness!=null&&!seeds.cloud.isEmpty()){
            witness=alignment.refine(now,witness,false);
            offsets(now.camera,witness.camera);
        }
        for(var p:seeds.cloud){
            if(witness!=null){
                // This eye took no part in the inverse-depth fit. Check
                // its predicted pixel without searching for another depth.
                var ray=now.camera.ray(p.x,p.y);
                double scale=project(1/p.depth,witness,now.camera.centre().minus(witness.camera.centre()),ray,xy);
                if(scale>0&&xy[0]>=5&&xy[0]<now.image.width()-6&&xy[1]>=5&&xy[1]<now.image.height()-6){
                    double power=prepare(now.image,p.x,p.y);
                    if(correlate(witness,xy[0],xy[1],scale,power,p.label)<.57)continue;
                }else if(p.score<.92)continue;
            }else if(p.score<.92)continue;
            confirmed.add(p);
        }
        return new Result(confirmed,seeds.count,confirmed.size(),
            now.camera.centre().minus(key.camera.centre()).norm(),key.camera.time());
    }

    // A wide baseline can miss the whole left or right side. Pick one
    // witness per hypothesis, before reading any of its intensities. It
    // must see the point at a different angle from both original rays.
    private int bestThird(V point,Camera origin,Camera first,int w,int h,View[] checks,int n){
        return another(point,origin,first,w,h,checks,0,n,-1);
    }
    private int another(V point,Camera origin,Camera first,int w,int h,View[] checks,int start,int n,int except){
        if(n==start)return -1;
        int best=-1;
        double score=-1;
        V a=point.minus(origin.centre()).unit(),b=point.minus(first.centre()).unit();
        for(int i=start;i<n;i++){
            if(i==except)continue;
            var eye=checks[i].camera;
            V ray=point.minus(eye.centre());
            double z=ray.dot(eye.forward());
            if(!(z>.30))continue;
            double u=eye.cx()+eye.fx()*ray.dot(eye.right())/z;
            double v=eye.cy()+eye.fy()*ray.dot(eye.up())/z;
            if(u<=6||v<=6||u>=w-7||v>=h-7)continue;
            V axis=ray.unit();
            double q=1-Math.max(axis.dot(a),axis.dot(b));
            if(q<(origin.forward().dot(eye.forward())>.996?.00054:.0013))continue;
            double value=Math.min(.007,q)-.035*(1-origin.forward().dot(eye.forward()));
            if(value>score){best=i;score=value;}
        }
        return best;
    }
    private static int classAt(View image,V point){
        Camera c=image.camera();
        V v=point.minus(c.centre());
        double d=v.dot(c.forward());
        if(d<=.12)return 0;
        return image.mask.label((int)Math.round(c.cx()+c.fx()*v.dot(c.right())/d),
            (int)Math.round(c.cy()+c.fy()*v.dot(c.up())/d));
    }

    // Refine inverse depth on both independent baselines with seven
    // subpixel trials, then fit a parabola around their shared maximum.
    private static double project(double inverse,View eye,V origin,V ray,double[] map){
        var c=eye.camera;
        double x=ray.x()+origin.x()*inverse,y=ray.y()+origin.y()*inverse,z=ray.z()+origin.z()*inverse;
        double depth=x*c.forward().x()+y*c.forward().y()+z*c.forward().z();
        if(!(depth>.46&&depth<1.88))return -1;
        map[0]=c.cx()+c.fx()*(x*c.right().x()+y*c.right().y()+z*c.right().z())/depth;
        map[1]=c.cy()+c.fy()*(x*c.up().x()+y*c.up().y()+z*c.up().z())/depth;
        return 1/depth;
    }
    private final double[] merit=new double[7],keyScore=new double[7],testScore=new double[7],xy=new double[2];
    private double triple(Camera c,V ray,View key,View check,double inv,double step,double power,int type){
        var a=c.centre().minus(key.camera.centre());var b=c.centre().minus(check.camera.centre());
        for(int i=0;i<7;i++){
            double f=inv+(i-3)*step*.33;
            double scale=project(f,key,a,ray,xy);
            keyScore[i]=scale<0?-1:correlate(key,xy[0],xy[1],scale,power,type);
        }
        offsets(c,check.camera);
        int best=-1;
        double high=-1;
        for(int i=0;i<7;i++){
            double f=inv+(i-3)*step*.33;
            double scale=project(f,check,b,ray,xy);
            double y=scale<0?-1:correlate(check,xy[0],xy[1],scale,power,type);
            testScore[i]=y;
            double x=keyScore[i];
            merit[i]=(x+y)*.5-.14*Math.abs(x-y);
            if(merit[i]>high){high=merit[i];best=i;}
        }
        double alt=-1;
        if(best>=1&&best<=5){
            // Reject repeated slats when the independent ray prefers a
            // different depth outside this local minimum.
            for(int direction=-1;direction<=1;direction+=2){
                double f=inv+(best-3)*step*.33+direction*2.35*step;
                if(f<LOW||f>HIGH)continue;
                double scale=project(f,check,b,ray,xy);
                if(scale>0)alt=Math.max(alt,correlate(check,xy[0],xy[1],scale,power,type));
            }
        }
        offsets(c,key.camera);
        // Near-parallel optical axes need less tolerance for deformation
        // than oblique views. Insist on stronger matches for the latter.
        boolean close=c.forward().dot(key.camera.forward())>.996&&c.forward().dot(check.camera.forward())>.996;
        if(best<1||best>5||high<(close?.815:.875)||Math.min(keyScore[best],testScore[best])<(close?.73:.825)||
                alt>testScore[best]-(close?.006:.033))return -1;
        double previous=merit[best-1],next=merit[best+1];
        double denom=high*2-previous-next;
        double sub=denom<.005||previous<0||next<0?0:.5*(next-previous)/denom;
        return inv+(best-3+sub)*step*.33;
    }

    // A two-view match can propose a search location on a *later*
    // exposure. Never reuse the previous depth, adjust its timestamp or
    // feed a mask back into the cloud. The new ray must independently
    // fit both original images and win a fresh subpixel search.
    private record Pending(View first,View other,List<Point> guesses){}
    private final ArrayList<Pending> pending=new ArrayList<>(3);
    int laterTrials,laterPoints;
    private void savePair(View now,View other,List<Point> cloud){
        var guesses=new ArrayList<Point>();
        for(var p:cloud)if(!p.checked()&&p.score()>.915&&p.depth()<3.65&&p.world().y()>=-.065){
            guesses.add(p);
            if(guesses.size()==36)break;
        }
        if(guesses.isEmpty())return;
        if(pending.size()==3)pending.remove(0);
        pending.add(new Pending(now,other,guesses));
    }
    private void revisit(View now,List<Point> cloud,int stride){
        var f=now.image();var c=now.camera();
        double best=1;Pending choice=null;
        for(int i=pending.size()-1;i>=0;i--){
            var old=pending.get(i);
            long age=c.time()-old.first.camera.time();
            if(age<=0||age>1_300_000_000L||c.time()-old.other.camera.time()>2_600_000_000L||
                !f.crop().equals(old.first.image.crop())){
                pending.remove(i);continue;
            }
            if(stride>2||age<50_000_000L)continue;
            var a=old.first.camera;var b=old.other.camera;
            if(Math.min(a.forward().dot(c.forward()),b.forward().dot(c.forward()))<.91)continue;
            double da=c.centre().minus(a.centre()).norm(),db=c.centre().minus(b.centre()).norm();
            if(Math.min(da,db)<.085||Math.max(da,db)>.61)continue;
            double score=Math.abs(.22-da)+Math.abs(.22-db)+age*1.e-10;
            if(score<best){best=score;choice=old;}
        }
        if(choice==null)return;
        pending.remove(choice);
        View a=choice.first,b=choice.other;
        offsets(c,a.camera);
        outer:for(var guess:choice.guesses){
            var v=guess.world.minus(c.centre());
            double z=v.dot(c.forward());
            if(z<.38||z>3.75)continue;
            int x=(int)Math.round(c.cx()+c.fx()*v.dot(c.right())/z);
            int y=(int)Math.round(c.cy()+c.fy()*v.dot(c.up())/z);
            if(x<5||x>=f.width()-6||y<5||y>=f.height()-6)continue;
            for(var p:cloud)if((x-p.x)*(x-p.x)+(y-p.y)*(y-p.y)<9)continue outer;
            int label=now.mask==null?0:now.mask.label(x,y);
            if(SceneObjects.moving(label)||label!=0&&guess.label!=0&&label!=guess.label)continue;
            var ray=c.ray(x,y);
            double left=c.centre().minus(a.camera.centre()).cross(ray).norm()/ray.norm();
            double right=c.centre().minus(b.camera.centre()).cross(ray).norm()/ray.norm();
            if(Math.min(left,right)<.058*z)continue;
            double power=prepare(f,x,y);
            if(power<25*32)continue;
            double step=1/(Math.max(left,right)*c.fx());
            if(laterTrials>=32/stride)return;
            laterTrials++;
            double inv=triple(c,ray,a,b,1/z,step,power,label);
            if(inv<=0||Math.abs(inv-1/z)>.61*step)continue;
            double depth=1/inv;
            V p=c.centre().plus(ray.times(depth));
            if(p.y()<-.065||p.y()>3||p.minus(guess.world).norm()>.025+.037*depth)continue;
            double scale=project(inv,a,c.centre().minus(a.camera.centre()),ray,xy);
            if(scale<0||Math.hypot(xy[0]-guess.x,xy[1]-guess.y)>1.12)continue;
            double first=correlate(a,xy[0],xy[1],scale,power,label);
            if(first<.885)continue;
            scale=project(inv,b,c.centre().minus(b.camera.centre()),ray,xy);
            if(scale<0)continue;
            offsets(c,b.camera);
            double second=correlate(b,xy[0],xy[1],scale,power,label);
            offsets(c,a.camera);
            if(second<.885)continue;
            cloud.add(new Point(x,y,p,depth,Math.min(first,second),label,true));
            laterPoints++;
        }
    }

    private boolean different(Camera a,Camera b){
        return a.centre().minus(b.centre()).norm()>.067||a.forward().dot(b.forward())<.963||
            b.time()-a.time()>1_000_000_000L;
    }
    private void offsets(Camera a,Camera b){
        double xx=a.right().dot(b.right())*b.fx()/a.fx(),xy=a.up().dot(b.right())*b.fx()/a.fy();
        double yx=a.right().dot(b.up())*b.fy()/a.fx(),yy=a.up().dot(b.up())*b.fy()/a.fy();
        int i=0;
        for(int j=-R;j<=R;j++)for(int k=-R;k<=R;k++){
            offX[i]=k*xx+j*xy;offY[i++]=k*yx+j*yy;
        }
    }
    private double prepare(GroundFlow.Frame f,int x,int y){
        int n=0;double sum=0,power=0;
        for(int j=y-R;j<=y+R;j++)for(int i=x-R;i<=x+R;i++){
            int v=f.at(i,j);sum+=v;patch[n++]=v;power+=v*v;
        }
        for(int i=0;i<n;i++)patch[i]-=sum/n;
        return power-sum*sum/n;
    }
    private double correlate(View other,double x,double y,double scale,double power,int type){
        var f=other.image;
        int width=f.width(),height=f.height();
        if(!(x>=4&&y>=4&&x<width-5&&y<height-5))return -1;
        if(other.mask!=null){
            int label=other.mask.label((int)(x+.5),(int)(y+.5));
            if(SceneObjects.moving(label)||label!=0&&type!=0&&label!=type)return -1;
        }
        // Runs up to 25 samples per depth per patch. Avoid four method calls
        // per bilinear sample while the Android interpreter is still cold.
        byte[] grey=f.grey();
        double sum=0,square=0,ab=0;
        for(int i=0;i<patch.length;i++){
            double u=x+offX[i]*scale,v=y+offY[i]*scale;
            if(!(u>=0&&u<width-1&&v>=0&&v<height-1))return -1;
            int a=(int)u,b=(int)v;
            double fx=u-a,fy=v-b;
            int p=b*width+a;
            double top=(grey[p]&255)*(1-fx)+(grey[p+1]&255)*fx;
            double bottom=(grey[p+width]&255)*(1-fx)+(grey[p+width+1]&255)*fx;
            double value=top*(1-fy)+bottom*fy;
            sum+=value;square+=value*value;ab+=patch[i]*value;
        }
        double q=square-sum*sum/patch.length;
        return q<Math.max(12*patch.length,power*.15)||q>power*5?-1:ab/Math.sqrt(power*q);
    }
}
