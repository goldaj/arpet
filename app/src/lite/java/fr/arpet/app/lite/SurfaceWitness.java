package fr.arpet.app.lite;
import fr.arpet.app.lite.DepthSweep.View;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.List;

/** A measured horizontal layer may extend a little past individual rays
 * only when fresh multi-view evidence agrees. The old texture never enters
 * the map. Reject an intervening object, ambiguous height or a floor match. */
final class SurfaceWitness {
    private static final int MAX=3;
    static final class Eye {
        private final View v;private final RayTransfer map;
        Eye(View now,View other){v=other;map=new RayTransfer(now.camera(),v.camera());}
        double difference(int x,int y,double d,GroundFlow.Frame frame){
            double z=map.depth(x,y,d);
            if(z<.23)return 200;
            double u=map.x(x,y,d,z),a=map.y(x,y,d,z);
            var img=v.image();int w=img.width();
            if(u<2||a<2||u>=w-3||a>=img.height()-3)return 200;
            int ix=(int)u,iy=(int)a,k=iy*w+ix,j=y*w+x;
            if(v.mask()!=null&&SceneObjects.moving(v.mask().label(ix,iy)))return 200;
            double fx=u-ix,fy=a-iy;
            var prior=img.grey();var now=frame.grey();double error=0;
            for(int i=0;i<5;i++){
                int delta=i==0?0:i==1?-1:i==2?1:i==3?-w:w;
                int b=k+delta;
                double n=((prior[b]&255)*(1-fx)+(prior[b+1]&255)*fx)*(1-fy)+
                    ((prior[b+w]&255)*(1-fx)+(prior[b+w+1]&255)*fx)*fy;
                error+=Math.abs(n-(now[j+delta]&255));
            }
            return error*.2;
        }
    }
    private final Eye[] eyes;
    private final boolean full;
    SurfaceWitness(View now,View key,View[] checks,int n,boolean full){
        this.full=full;
        eyes=new Eye[1+Math.min(n,3)];eyes[0]=new Eye(now,key);
        for(int i=1;i<eyes.length;i++)eyes[i]=new Eye(now,checks[i-1]);
    }
    // A falsely elevated patch can hide the pet's feet across a whole
    // floor tile. Reproject the *current* floor hypothesis and the range
    // just in front of this mask. Suppress only small consistent patches,
    // never a person, a class boundary or an unseen part of the frame.
    int vetoed;
    int clearFloor(View view,byte[] field,byte[] moving,byte[] fresh){
        vetoed=0;
        var c=view.camera();var f=view.image();var m=view.mask();
        if(!full||field==null||eyes.length<2||c.centre().y()<.35)return 0;
        int w=f.width(),h=f.height();
        for(int y=2;y<h-2;y+=4)for(int x=2;x<w-2;x+=4){
            int k=y*w+x,value=field[k]&255;
            if(value==0||value>127||moving[k]!=0||m!=null&&SceneObjects.moving(m.label(x,y)))continue;
            double slope=c.forward().y()+(x-c.cx())*c.right().y()/c.fx()+(y-c.cy())*c.up().y()/c.fy();
            if(slope>-.21)continue;
            double bound=value*DepthMatte.STEP,floor=-c.centre().y()/slope;
            if(floor>4||floor-bound>1.3)continue;
            int votes=0,bad=0;
            for(var eye:eyes){
                double g=eye.difference(x,y,floor,f);
                if(g>=180)continue;
                if(g>14)g=Math.min(g,Math.min(eye.difference(x,y,.94*floor,f),eye.difference(x,y,1.06*floor,f)));
                if(g>20)continue;
                double predicted=Math.min(eye.difference(x,y,bound-.075,f),eye.difference(x,y,bound-.20,f));
                if(predicted>175)continue;
                if(g+5<predicted)votes++;
                if(predicted+4<g)bad++;
            }
            if(bad>0||votes==0)continue;
            boolean uncertain=votes==1&&floor-bound>=.38;
            int grey=f.grey()[k]&255,root=m==null?0:m.label(x,y);
            for(int j=y-2;j<=y+1;j++)for(int i=x-2;i<=x+1;i++){
                int at=j*w+i,d=field[at]&255;
                if(d==0||Math.abs(d-value)>6||moving[at]!=0||m!=null&&m.label(i,j)!=root||
                    Math.abs((f.grey()[at]&255)-grey)>35)continue;
                if(uncertain){
                    // One competing view is not a veto. Account for the
                    // ambiguity in the far bound only, in metres.
                    byte safer=(byte)(d+2+d/24);
                    field[at]=safer;
                    if(fresh!=null&&fresh[at]!=0)fresh[at]=safer;
                }else{field[at]=0;if(fresh!=null)fresh[at]=0;vetoed++;}
            }
        }
        return vetoed;
    }
    // Do not cover a neutral patch reaching an actual ground ray. The
    // corridor ends on a colour edge or at a different semantic region.
    int groundPixels;
    int clearMeasured(View now,List<DepthSweep.Point> points,byte[] field,byte[] moving,byte[] fresh){
        groundPixels=0;
        var f=now.image();int w=f.width(),h=f.height();var m=now.mask();
        for(var p:points){
            if(!p.checked()||p.score()<.88||Math.abs(p.world().y())>.065||p.label()!=0||
                m!=null&&m.label(p.x(),p.y())!=0)continue;
            int x=p.x(),y=p.y(),tone=f.at(x,y);
            for(int j=Math.max(0,y-9);j<=Math.min(h-1,y+9);j++)for(int i=Math.max(0,x-9);i<=Math.min(w-1,x+9);i++){
                int at=j*w+i;
                if(field[at]==0||moving[at]!=0||m!=null&&m.label(i,j)!=0)continue;
                int dx=i-x,dy=j-y;
                if(dx*dx+dy*dy>81||Math.abs(f.at(i,j)-tone)>22||Math.abs(f.at(x+dx/2,y+dy/2)-tone)>21)continue;
                field[at]=0;if(fresh!=null)fresh[at]=0;groundPixels++;
            }
        }
        return groundPixels;
    }
    private static final class Fit {
        double left=1e6,right=-1e6,front=-1e6,back=1e6,height,xx,zz,xz,x,z;
        double sumMin=1e6,sumMax=-1e6,diffMin=1e6,diffMax=-1e6;
        int n,live,sources;
        long first=-1,second=-1;
        void previous(SurfaceAtlas.Surfel cell){
            long time=cell.sampled();
            if(time!=first&&time!=second){
                if(sources==0)first=time;
                else if(sources==1)second=time;
                sources++;
            }
            add(cell.point(),false);
        }
        SurfaceAtlas.Patch shelf;
        void add(V p,boolean fresh){
            left=Math.min(left,p.x());right=Math.max(right,p.x());front=Math.max(front,p.z());back=Math.min(back,p.z());
            sumMin=Math.min(sumMin,p.x()+p.z());sumMax=Math.max(sumMax,p.x()+p.z());
            diffMin=Math.min(diffMin,p.x()-p.z());diffMax=Math.max(diffMax,p.x()-p.z());
            height+=p.y();x+=p.x();z+=p.z();xx+=p.x()*p.x();zz+=p.z()*p.z();xz+=p.x()*p.z();
            n++;if(fresh)live++;
        }
        boolean reliable(){
            if(n<3||live*2+n<5&&sources<2||live==0&&sources<2)return false;
            double a=xx-x*x/n,b=zz-z*z/n,c=xz-x*z/n;
            return a*b-c*c>.0012*n*(a+b)&&Math.hypot(right-left,front-back)>.22;
        }
        boolean contains(double u,double v){
            if(shelf!=null)return shelf.includes(u,v,0);
            double dx=Math.max(0,Math.max(left-u,u-right)),dz=Math.max(0,Math.max(back-v,v-front));
            return dx*dx+dz*dz<.23*.23&&u+v>sumMin-.29&&u+v<sumMax+.29&&u-v>diffMin-.29&&u-v<diffMax+.29;
        }
    }
    private static double sq(double x){return x*x;}
    private final ArrayList<Fit> planes=new ArrayList<>(MAX);
    private void candidate(V p,DepthSweep.Result stereo,SurfaceAtlas.Model model){
        for(var a:planes)if(Math.abs(a.height-p.y())<.06&&a.contains(p.x(),p.z()))return;
        var a=new Fit();
        for(var q:stereo.points())if(q.checked()&&Math.abs(q.world().y()-p.y())<.043&&
            sq(p.x()-q.world().x())+sq(p.z()-q.world().z())<1.6&&!SceneObjects.moving(q.label()))a.add(q.world(),true);
        for(var q:model.cloud())if(!q.floor()&&!SceneObjects.moving(q.label())&&q.hits()>=2&&q.sampled()>=0&&q.sampled()<model.time()&&model.time()-q.sampled()<2_400_000_000L&&
            Math.abs(q.point().y()-p.y())<.043&&sq(p.x()-q.point().x())+sq(p.z()-q.point().z())<1.6)a.previous(q);
        for(var q:model.recent())if(Math.abs(q.point().y()-p.y())<.043&&
            sq(p.x()-q.point().x())+sq(p.z()-q.point().z())<1.6)a.previous(q);
        if(!a.reliable())return;
        a.height/=a.n;planes.add(a);
    }
    // When isolated corners fail on a table, evaluate coherent heights
    // using the whole interior. A textured floor and other heights compete
    // with the proposed patch in each of two other exposures.
    PlaneMatte.Top table(View view,SceneObjects.Shape shape){
        if(view.mask()==null||view.camera().time()!=view.image().time()||shape.label()!=SceneObjects.TABLE||shape.pixels()<225||shape.confidence()<.74||eyes.length<2)return null;
        var c=view.camera();var f=view.image();var m=view.mask();
        int cap=80;int[] xs=new int[cap],ys=new int[cap];double[] slopes=new double[cap];
        int n=0,step=Math.max(3,(int)Math.ceil(Math.sqrt(shape.pixels()/77.)));
        outer:for(int y=shape.bottom()+2;y<=shape.top()-2;y+=step)for(int x=shape.left()+2;x<=shape.right()-2;x+=step){
            if(!ObjectRanges.inside(m,shape,x,y)||(m.weights()[y*m.w()+x]&255)<175)continue;
            var ray=c.ray(x,y);if(ray.y()>-.19)continue;
            if(Math.abs(f.at(x-2,y)-f.at(x+2,y))+Math.abs(f.at(x,y+2)-f.at(x,y-2))<18)continue;
            xs[n]=x;ys[n]=y;slopes[n]=-1/ray.y();
            if(++n==cap)break outer;
        }
        if(n<11)return null;
        double height=c.centre().y();
        int h=Math.min(67,(int)((height-.19)/.02));
        if(h<14)return null;
        double[] votes=new double[h+1];int best=0;
        for(int i=0;i<=h;i++){
            double sum=0;
            for(int j=0;j<n;j++){
                double z=(height-.02*i)*slopes[j];if(z<.29||z>4.4)continue;
                double a=200,b=200;
                for(var eye:eyes){
                    double d=eye.difference(xs[j],ys[j],z,f);
                    if(d<a){b=a;a=d;}else if(d<b)b=d;
                }
                if(b<35)sum+=35-.35*a-.65*b;
            }
            votes[i]=sum;
            if(sum>votes[best])best=i;
        }
        if(best<11||best==h||votes[best]<n*6.8)return null;
        for(int i=0;i<=h;i++)if(Math.abs(i-best)>5&&votes[i]>.79*votes[best])return null;
        double level=best*.02,near=12,far=0,left=1e6,right=-1e6,back=1e6,front=-1e6;
        int valid=0;
        for(int j=0;j<n;j++){
            int x=xs[j],y=ys[j];
            double z=(height-level)*slopes[j],floor=height*slopes[j];
            if(z<.29||z>4.4||!confirms(x,y,z,.015*slopes[j],floor,f))continue;
            V p=c.centre().plus(c.ray(x,y).times(z));
            near=Math.min(near,z);far=Math.max(far,z);
            left=Math.min(left,p.x());right=Math.max(right,p.x());back=Math.min(back,p.z());front=Math.max(front,p.z());
            valid++;
        }
        if(valid<6||valid<.21*n||far-near<.08||Math.hypot(right-left,front-back)<.20)return null;
        return new PlaneMatte.Top(level,near,far,valid,left,back,right,front,true);
    }
    private boolean confirms(int x,int y,double z,double delta,double floor,GroundFlow.Frame image){
        int good=0,bad=0;
        for(var eye:eyes){
            double val=eye.difference(x,y,z,image);
            if(val>13&&val<180)val=Math.min(val,Math.min(eye.difference(x,y,z-delta,image),eye.difference(x,y,z+delta,image)));
            if(val>30)continue;
            double ground=eye.difference(x,y,floor,image);
            if(ground>180)continue;
            double far=eye.difference(x,y,z+.58*(floor-z),image);
            double rim=eye.difference(x,y,z+Math.min(.26,.26*(floor-z)),image);
            if(rim+4<val){bad++;continue;}
            if(ground<=val+2&&ground<22)bad++;
            else if((val<19&&ground>val+11&&far>val+6&&rim>val+4)||(val<26&&ground>val+8&&far>val+5&&rim>val+1&&GroundFlow.texture(image,x,y)>410))good++;
        }
        return good>=2&&bad==0;
    }
    // Even when no semantic class is available, a wide textured strip can
    // support a plane at a common height. Each ray has to prefer it to a
    // different height and to the floor in multiple independent views.
    private void survey(View view){
        var c=view.camera();var f=view.image();var m=view.mask();
        int high=Math.min(34,(int)((c.centre().y()-.2)/.04));
        if(high<7||planes.size()>=MAX)return;
        double[] scores=new double[high+1];
        Fit[] levels=new Fit[high+1];int trials=0;
        outer:for(int y=f.height()-7;y>=6;y-=7)for(int x=6;x<f.width()-6;x+=7){
            var r=c.ray(x,y);if(r.y()>-.20||m!=null&&m.label(x,y)!=0)continue;
            if(GroundFlow.texture(f,x,y)<220)continue;
            int best=0;
            if(++trials>165)break outer;
            for(int i=0;i<=high;i++){
                double z=(.04*i-c.centre().y())/r.y();
                if(z<.32||z>5.){scores[i]=200;continue;}
                double a=200,b=200;
                for(var eye:eyes){
                    double d=eye.difference(x,y,z,f);
                    if(d<a){b=a;a=d;}else if(d<b)b=d;
                }
                scores[i]=.3*a+.7*b;
                if(scores[i]<scores[best])best=i;
            }
            if(best<6||best>=high||scores[best]>21||scores[0]>=180||scores[0]-scores[best]<11)continue;
            boolean found=true;
            for(int j=0;j<=high;j++)if(Math.abs(j-best)>3&&scores[j]<scores[best]+3){found=false;break;}
            if(!found)continue;
            double z=(best*.04-c.centre().y())/r.y();
            if(z>2.9||z<.35)continue;
            var p=c.centre().plus(r.times(z));
            for(int q=best-1;q<=best+1;q++){
                if(levels[q]==null)levels[q]=new Fit();
                levels[q].add(p,true);
            }
        }
        while(planes.size()<MAX){
            int index=0,top=5;
            for(int i=1;i<=high;i++)if(levels[i]!=null&&levels[i].n>top&&levels[i].reliable()){
                index=i;top=levels[i].n;
            }
            if(index==0)return;
            Fit next=levels[index];
            next.height/=next.n;
            boolean found=false;
            for(var p:planes)if(Math.abs(p.height-next.height)<.06&&p.contains(next.x/next.n,next.z/next.n)){found=true;break;}
            if(!found)planes.add(next);
            for(int i=Math.max(0,index-2);i<=Math.min(high,index+2);i++)levels[i]=null;
        }
    }
    int add(View view,DepthSweep.Result stereo,SurfaceAtlas.Model model,byte[] field){
        var c=view.camera();var f=view.image();int w=f.width(),h=f.height();
        if(model==null||model.time()!=c.time())return 0;
        planes.clear();
        int cap=28;
        for(var p:stereo.points()){
            if(!p.checked()||p.world().y()<.215||p.world().y()>1.33||p.world().y()>c.centre().y()-.23||
                SceneObjects.moving(p.label())||view.mask()!=null&&SceneObjects.moving(view.mask().label(p.x(),p.y())))continue;
            candidate(p.world(),stereo,model);if(planes.size()>=MAX||--cap==0)break;
        }
        // A recently surveyed shelf seeds a depth hypothesis, even if the
        // new frame has few corners. It must win fresh image comparisons.
        for(var s:model.shelves()){
            if(planes.size()>=MAX)break;
            if(s.height()<.20||s.height()>=c.centre().y()-.23||s.points()<6||
                    s.seen()>model.time()||model.time()-s.seen()>1_650_000_000L)continue;
            boolean found=false;
            for(var p:planes)if(Math.abs(p.height-s.height())<.06&&p.contains(s.centre().x(),s.centre().z())){found=true;break;}
            if(found)continue;
            var fit=new Fit();
            for(var q:model.cloud()){
                if(q.sampled()<0||q.hits()<2||model.time()-q.sampled()>2_400_000_000L||
                   Math.abs(q.point().y()-s.height())>.054||q.floor()||SceneObjects.moving(q.label()))continue;
                if(s.includes(q.point().x(),q.point().z(),-.04))fit.add(q.point(),false);
            }
            if(fit.n>=5){fit.height=s.height();fit.shelf=s;planes.add(fit);}
        }
        if(full)survey(view);
        int tried=0;
        for(var q:model.recent()){
            if(planes.size()>=MAX||tried>=10)break;
            if(q.point().y()>=c.centre().y()-.23||model.time()-q.sampled()>750_000_000L)continue;
            candidate(q.point(),stereo,model);tried++;
        }
        if(planes.isEmpty())return 0;
        int changed=0,trials=0;var mask=view.mask();
        int stride=w/3+2;
        byte[] ranges=new byte[(h/3+2)*stride];
        outer:for(int y=2;y<h-2;y+=3)for(int x=2;x<w-2;x+=3){
            int k=y*w+x;if(field[k]!=0)continue;
            if(mask!=null&&SceneObjects.moving(mask.label(x,y)))continue;
            var r=c.ray(x,y);
            if(r.y()>-.19)continue;
            double floor=-c.centre().y()/r.y();
            int contrast=Math.abs(f.at(x-2,y)-f.at(x+2,y))+Math.abs(f.at(x,y+2)-f.at(x,y-2));
            if(contrast<17)continue;
            double win=0;
            for(int plan=0;plan<planes.size();plan++){
                var p=planes.get(plan);
                double z=(p.height-c.centre().y())/r.y();
                if(z<.32||z>2.9||!p.contains(c.centre().x()+r.x()*z,c.centre().z()+r.z()*z))continue;
                if(++trials>(full?1400:520))break outer;
                if(!confirms(x,y,z,-.022/r.y(),floor,f))continue;
                double far=z+.12+.062*z+.084/-r.y();
                win=Math.max(win,far);
            }
            if(win==0||win>3.1)continue;
            ranges[(1+y/3)*stride+1+x/3]=(byte)Math.ceil(win/DepthMatte.STEP);
        }
        for(int y=2;y<h-2;y+=3)for(int x=2;x<w-2;x+=3){
            int k=(1+y/3)*stride+1+x/3,mid=ranges[k]&255,count=0,lo=255,hi=0;
            for(int j=-1;j<=1;j++)for(int i=-1;i<=1;i++){
                int level=ranges[k+stride*j+i]&255;
                if(level==0||mid>0&&Math.abs(level-mid)>9)continue;
                count++;lo=Math.min(level,lo);hi=Math.max(level,hi);
            }
            if(count<3||count==3&&GroundFlow.texture(f,x,y)<=520||mid==0&&(count<5||hi-lo>12))continue;
            int win=mid==0?hi+2:mid;
            for(int j=y-1;j<=y+1;j++)for(int i=x-1;i<=x+1;i++){
                int index=j*w+i;
                if(field[index]==0&&(mask==null||mask.label(i,j)==mask.label(x,y))&&Math.abs(f.at(i,j)-f.at(x,y))<88){
                    field[index]=(byte)win;changed++;
                }
            }
        }
        return changed;
    }
}
