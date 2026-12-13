package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import fr.arpet.app.lite.ParallaxProfile.Layer;

/** Short baseline alignment on a horizontal plane. The gyroscope supplies rotation.
 * Translation is expressed in units of the earlier camera height. The photometric
 * solve also fits an additive exposure change. No reference survives reset. */
final class DirectFloor {
    record Delta(long from,long time,Vec2 motion,double ratio,int samples,int bins,
                 double correlation,double error,double spread,Layer layer,PairDirection.Estimate bearing){
        Delta(long from,long time,Vec2 motion,double ratio,int samples,int bins,double correlation,double error,double spread,Layer layer){
            this(from,time,motion,ratio,samples,bins,correlation,error,spread,layer,null);
        }
        Delta(long from,long time,Vec2 motion,double ratio,int samples,int bins,double correlation,double error,double spread){
            this(from,time,motion,ratio,samples,bins,correlation,error,spread,null);
        }
        LivePoseFusion.Pose apply(LivePoseFusion.Pose a){
            return new LivePoseFusion.Pose(a.horizontal().plus(motion.times(a.height())),a.height()*ratio);
        }
    }
    private static final int LEVELS=4;
    private static final class Pyramid {
        final byte[][] buffers=new byte[LEVELS][];
        GroundFlow.Frame frame;
        private short[] rows;
        // A very thin diagonal seam can move a fraction of a pixel
        // between two exposures. Suppress its sampling aliases before
        // solving for motion parallel to the seam. The preview, sparse
        // features and edge detector keep the original camera pixels.
        private byte[] filtered(GroundFlow.Frame source){
            int w=source.width(),h=source.height();
            byte[] raw=source.grey(),out=buffers[0];
            if(w<5||h<5)return raw;
            if(out==null||out.length!=w*h){
                out=new byte[w*h];rows=new short[w*h];
            }
            for(int j=0;j<h;j++){
                int a=j*w,b=a+w;
                for(int i=a;i<a+2;i++)rows[i]=(short)((raw[i]&255)<<4);
                for(int i=a+2;i<b-2;i++){
                    int mid=raw[i]&255,near=(raw[i-1]&255)+(raw[i+1]&255);
                    rows[i]=(short)(6*mid+4*near+(raw[i-2]&255)+(raw[i+2]&255));
                }
                for(int i=b-2;i<b;i++)rows[i]=(short)((raw[i]&255)<<4);
            }
            int edge=2*w,end=w*(h-2);
            for(int i=0;i<edge;i++)out[i]=(byte)((rows[i]+8)>>4);
            for(int i=edge;i<end;i++)
                out[i]=(byte)((rows[i-edge]+4*(rows[i-w]+rows[i+w])+6*rows[i]+rows[i+edge]+128)>>8);
            for(int i=end;i<w*h;i++)out[i]=(byte)((rows[i]+8)>>4);
            return out;
        }
        void load(GroundFlow.Frame source){
            frame=source;
            buffers[0]=filtered(source);
            int w=source.width(),h=source.height();
            for(int i=1;i<LEVELS;i++){
                byte[] input=buffers[i-1];
                int n=(w/2)*(h/2);
                if(buffers[i]==null||buffers[i].length<n)buffers[i]=new byte[n];
                byte[] output=buffers[i];
                int k=0;
                for(int y=0;y+1<h;y+=2)for(int x=0;x+1<w;x+=2){
                    int j=y*w+x;
                    int avg=(input[j]&255)+(input[j+1]&255)+(input[j+w]&255)+(input[j+w+1]&255);
                    output[k++]=(byte)((avg+2)>>2);
                }
                w/=2;h/=2;
            }
        }
        void clear(){rows=null;frame=null;java.util.Arrays.fill(buffers,null);}
    }
    private Pyramid previous=new Pyramid(),current=new Pyramid();
    // Translation components in the destination camera basis and luminance bias.
    private double bx,by,bz,bias;
    private static final class Tile {
        int n;
        double a,b,aa,bb,ab,loss,signed,info;
        void clear(){n=0;a=b=aa=bb=ab=loss=signed=info=0;}
        void add(double x,double y,double diff){
            n++;a+=x;b+=y;aa+=x*x;bb+=y*y;ab+=x*y;
            loss+=Math.min(3,Math.sqrt(diff));
        }
        void scale(double gradient,double residual,double variance){
            double w=1/(variance+.06*gradient*gradient+.16*residual*residual);
            signed+=gradient*residual*w;info+=gradient*gradient*w;
        }
        boolean farther(){
            return n>=11&&info>52&&signed<-.152*info;
        }
        boolean agrees(){
            if(n<12||loss>n*.69)return false;
            double vx=aa-a*a/n,vy=bb-b*b/n;
            return vx>9*n&&vy>9*n&&ab-a*b/n>.86*Math.sqrt(vx*vy);
        }
    }
    private final Tile[] tiles=new Tile[16];
    private int mask;
    DirectFloor(){for(int i=0;i<tiles.length;i++)tiles[i]=new Tile();}
    private double quality,error,spread;
    // A very shallow pair is a scale probe. It is never a floor delta
    // by itself, even when the horizontal model appears plausible.
    record Probe(Delta optical,double slope,double information,boolean confirmed){}
    private boolean shallow;
    private Probe probe;
    private double slope,information;
    Probe probe(){return probe;}
    private int used,bins;
    private Delta prior;
    void reset(){close=null;probe=null;shallow=false;previous.clear();current.clear();prior=null;layerTime=directionTime=0;allowLayers=true;}
    Delta track(GroundFlow.Frame next){
        layerTime=directionTime=0;
        boolean wasShallow=shallow;
        shallow=next.view()[6]<.21;
        var older=probe;
        probe=null;
        slope=information=Double.NaN;
        if(wasShallow!=shallow)prior=null;
        Delta last=prior;
        Delta result=align(next);
        if(shallow){
            if(result!=null)probe=new Probe(result,slope,information,
                levelPlane()&&older!=null&&confirmed(older.optical(),result));
            return null;
        }
        if(result==null&&last!=null&&last.time()<next.time()&&next.time()-last.time()<=136_000_000L
                &&previous.frame!=null&&previous.frame.time()==last.time()
                &&previous.frame.crop().equals(next.crop())){
            // A blurred/blank acquisition can break two consecutive pairs.
            // Retain the last verified endpoint for a short direct re-match.
            // No motion is published until the new pixels have been checked.
            Pyramid bad=current;current=previous;previous=bad;prior=last;
        }
        return result;
    }
    private final ParallaxProfile profile=new ParallaxProfile();
    private long farther;
    private long layerTime,directionTime;
    long directionNs(){return directionTime;}
    long profileNs(){return layerTime;}
    // Suspend only the optional second fit while the direct worker is busy.
    boolean allowLayers=true;
    private Layer inspect(){
        if(!allowLayers||bx*bx+by*by+.33*bz*bz<.000047)return null;
        int evidence=0;
        for(var tile:tiles)if(tile.farther())evidence++;
        if(evidence<2)return null;
        long start=System.nanoTime();
        try{
            var p=profile.measure(previous.frame,previous.buffers[0],current.frame.view(),
                                  current.buffers[0],bx,by,bz,bias);
            if(p==null||p.support()<4.25||Long.bitCount(p.cells())<6)return p;
            return refine(p);
        }finally{layerTime=System.nanoTime()-start;}
    }
    /** Fit the direction and rise again on the slower cells alone. The
     * independent quality and scale checks must pass. Preserve the primary
     * fit even if a singular system interrupts the secondary estimate. */
    private Layer refine(Layer p){
        double a=bx,b=by,c=bz,s=bias,q=quality,e=error,u=spread;
        int n=used,m=bins,previousMask=mask;
        try{
            bx*=p.factor();by*=p.factor();bz*=p.factor();
            farther=p.cells();mask=Integer.MAX_VALUE;
            for(int i=0;i<3;i++)if(iterate(0,false)<.014)break;
            if(!Double.isFinite(iterate(0,true))||spread<.009||bins<3||used<95||quality<.92||error>.64)return p;
            var v=current.frame.view();
            double x=v[0]*bx+v[1]*by+v[2]*bz,y=v[4]*bx+v[5]*by+v[6]*bz,z=v[8]*bx+v[9]*by+v[10]*bz;
            double priorLength=Math.sqrt(a*a+b*b+c*c)*p.factor();
            double diff=Math.hypot(Math.hypot(bx-a*p.factor(),by-b*p.factor()),bz-c*p.factor());
            if(!(diff<.001+.39*priorLength))return p;
            return new Layer(p.factor(),p.support(),p.main(),p.cells(),new Vec2(x,z),y);
        }finally{
            bx=a;by=b;bz=c;bias=s;quality=q;error=e;spread=u;
            used=n;bins=m;mask=previousMask;farther=0;
        }
    }
    private final PairDirection directions=new PairDirection();
    private PairDirection.Estimate estimate(){
        if(!allowLayers||bx*bx+by*by+.33*bz*bz<.000064||(error<.33&&bx*bx+by*by+bz*bz<.00088))return null;
        long start=System.nanoTime();
        try{
            return directions.measure(previous.frame,previous.buffers[0],current.frame.view(),
                                      current.buffers[0],bx,by,bz,bias);
        }finally{directionTime=System.nanoTime()-start;}
    }
    // A very close texture can be correctly aligned but would imply an
    // impossible speed if interpreted as the floor. Publish this separately
    // from Delta. It can only corroborate a direction during an existing
    // inertial bridge. Never let it seed a pose, velocity, or new optical pair.
    record Close(long from,long time,Vec2 motion,double rise,int count,double quality,double spread){}
    private Close close;
    Close close(){return close;}
    private Delta align(GroundFlow.Frame next){
        close=null;
        Pyramid swap=previous;previous=current;current=swap;
        current.load(next);
        var old=previous.frame;
        if(old==null||old.time()>=next.time()||next.time()-old.time()>158_000_000L
                ||old.width()!=next.width()||old.height()!=next.height()||!old.crop().equals(next.crop())
                ||next.width()<96||next.height()<96||GroundFlow.dotAxis(old.view(),next.view(),2)<.92
                ||GroundFlow.dotAxis(old.view(),next.view(),0)<.91||next.view()[6]<-.01)return prior=null;
        if(shallow&&(!FloorBand.possible(old)||!FloorBand.possible(next)))return prior=null;
        double dt=(next.time()-old.time())*1e-9;
        float[] v=next.view();
        bx=by=bz=bias=0;mask=-1;
        if(prior!=null&&prior.time()==old.time()&&prior.correlation()>.84){
            double weight=.82*Math.min(2.,(next.time()-old.time())/(double)(prior.time()-prior.from()))/prior.ratio();
            double a=prior.motion().x()*weight,h=(prior.ratio()-1)*weight,b=prior.motion().z()*weight;
            bx=v[0]*a+v[4]*h+v[8]*b;
            by=v[1]*a+v[5]*h+v[9]*b;
            bz=v[2]*a+v[6]*h+v[10]*b;
        }
        for(int level=LEVELS-1;level>=0;level--){
            int max=level>1?6:4;
            for(int i=0;i<max;i++){
                double step=iterate(level,false);
                if(step<.018||!Double.isFinite(step))break;
            }
        }
        for(Tile tile:tiles)tile.clear();
        if(!Double.isFinite(iterate(0,true)))return prior=null;
        // A table edge, moving foot or a wall can disagree with the floor.
        // Re-estimate on independently correlated tiles only when they cover
        // most of the textured field and more than a narrow vertical strip.
        int keep=0,supported=0,active=0;
        for(int i=0;i<tiles.length;i++){
            if(tiles[i].n>=9)active++;
            if(tiles[i].agrees()){keep|=1<<i;supported+=tiles[i].n;}
        }
        int count=Integer.bitCount(keep),columns=(keep|keep>>4|keep>>8|keep>>12)&15;
        if(count>=6&&count>=.55*active&&count<active&&supported>.50*used
                &&Integer.bitCount(columns)>=3&&(keep&255)!=0){
            mask=keep;
            for(int i=0;i<5;i++)if(iterate(0,false)<.014)break;
            if(!Double.isFinite(iterate(0,true)))return prior=null;
        }
        double x=v[0]*bx+v[1]*by+v[2]*bz,y=v[4]*bx+v[5]*by+v[6]*bz,z=v[8]*bx+v[9]*by+v[10]*bz;
        if(used<72||bins<6||quality<.70||error>1.16||spread<.007||Math.abs(bias)>65
                ||Math.abs(y)>.009+2.35*dt||Math.hypot(x,z)>.012+3.1*dt
                ||!Double.isFinite(x+y+z+quality+error+spread)){
            if(!shallow&&dt>=.009&&dt<=.085&&used>=158&&bins>=9&&quality>.89&&error<1.04&&spread>.00235&&Math.abs(bias)<52&&Double.isFinite(quality+error+spread)&&
                    Math.hypot(Math.hypot(x,z),y)>1.85*dt&&Math.hypot(Math.hypot(x,z),y)<8.7*dt){
                close=new Close(old.time(),next.time(),new Vec2(x,z),y,used,quality,spread);
            }
            return prior=null;
        }
        return prior=new Delta(old.time(),next.time(),new Vec2(x,z),1+y,used,bins,quality,error,spread,shallow?null:inspect(),shallow?null:estimate());
    }

    // Compare successive velocities in the same height units. A noisy
    // rotation on a wall can accidentally pass an isolated slope test.
    private static boolean confirmed(Delta old,Delta next){
        if(old==null||next==null||old.time()!=next.from())return false;
        double a=1e9/((old.time()-old.from())*old.ratio());
        double b=1e9/(next.time()-next.from());
        Vec2 p=old.motion().times(a),q=next.motion().times(b);
        double y=(old.ratio()-1)*a,z=(next.ratio()-1)*b;
        double i=Math.hypot(p.length(),y),j=Math.hypot(q.length(),z);
        return (p.x()*q.x()+p.z()*q.z()+y*z)>.82*i*j&&Math.hypot(p.distance(q),y-z)<.19+.45*Math.min(i,j);
    }
    private boolean levelPlane(){
        // Require stronger evidence as the uncertainty in slope grows.
        return information>=16&&Math.abs(slope)+.45/Math.sqrt(information)<.245&&quality>.81&&error<.62&&bins>=6&&used>=120;
    }
    /** At unit source height a ray intersects the floor at inverse depth q.
     * Its destination projection is (R ray - q t) divided by forward depth.
     * A 3x3 Schur complement eliminates the unknown global exposure change. */
    private double iterate(int level,boolean check){
        var old=previous.frame;
        int w=old.width()>>level,h=old.height()>>level;
        byte[] source=previous.buffers[level],dest=current.buffers[level];
        float[] a=old.view(),b=current.frame.view();
        double fx=w/(2*old.crop().tanX()),fy=h/(2*old.crop().tanY());
        double cx=(w-1)*.5,cy=(h-1)*.5;
        int spacing=level==0?4:level==1?3:level==2?2:1;
        double hxx=0,hxy=0,hxz=0,hyy=0,hyz=0,hzz=0,hx=0,hy=0,hz=0,sw=0;
        double gx=0,gy=0,gz=0,gb=0;
        double sxq=0,syq=0,szq=0,sbq=0,sqq=0,gq=0;
        int count=0,area=0;
        double cross=0,v1=0,v2=0,s1=0,s2=0,abs=0;
        for(int j=1;j<h-1&&j<h*.90;j+=spacing){
            double ny=(j-cy)/fy;
            for(int i=1;i<w-1;i+=spacing){
                int cell=4*(4*j/h)+4*i/w;
                if((mask&(1<<cell))==0)continue;
                if(farther!=0&&(farther&(1L<<(8*(8*j/h)+8*i/w)))==0)continue;
                double nx=(i-cx)/fx;
                double q=a[6]-a[4]*nx-a[5]*ny;
                if(q<.36)continue;
                double rx=a[0]*nx+a[1]*ny-a[2],rz=a[8]*nx+a[9]*ny-a[10];
                double d=-b[2]*rx-b[10]*rz+q*(b[6]+bz);
                if(d<.45)continue;
                double u=(b[0]*rx+b[8]*rz-q*(b[4]+bx))/d;
                double v=(b[1]*rx+b[9]*rz-q*(b[5]+by))/d;
                double x=cx+u*fx,y=cy+v*fy;
                if(x<1||y<1||x>=w-2||y>=h-2)continue;
                int k=(int)y*w+(int)x,r=j*w+i;
                double sx=x-(int)x,sy=y-(int)y;
                double p00=dest[k]&255,p10=dest[k+1]&255,p01=dest[k+w]&255,p11=dest[k+w+1]&255;
                double observed=(1-sy)*(p00+sx*(p10-p00))+sy*(p01+sx*(p11-p01));
                double ref=source[r]&255;
                double ix=(p10-p00)*(1-sy)+(p11-p01)*sy;
                double iy=(p01-p00)*(1-sx)+(p11-p10)*sx;
                // The reference gradient reduces bias towards integer samples.
                double ux=.5*((source[r+1]&255)-(source[r-1]&255));
                double uy=.5*((source[r+w]&255)-(source[r-w]&255));
                if(level==0){
                    double x1=(dest[k+1]&255)-(dest[k-1]&255),x2=(dest[k+2]&255)-(dest[k]&255);
                    double x3=(dest[k+w+1]&255)-(dest[k+w-1]&255),x4=(dest[k+w+2]&255)-(dest[k+w]&255);
                    double y1=(dest[k+w]&255)-(dest[k-w]&255),y2=(dest[k+w+1]&255)-(dest[k-w+1]&255);
                    double y3=(dest[k+2*w]&255)-(dest[k]&255),y4=(dest[k+2*w+1]&255)-(dest[k+1]&255);
                    ix=.5*ux+.25*((x1+sx*(x2-x1))*(1-sy)+(x3+sx*(x4-x3))*sy);
                    iy=.5*uy+.25*((y1+sx*(y2-y1))*(1-sy)+(y3+sx*(y4-y3))*sy);
                }else{ix=ix*.60+ux*.40;iy=iy*.60+uy*.40;}
                double norm=ix*ix+iy*iy;
                if(norm<(level==0?1.50:1.1))continue;
                double residual=observed-ref-bias;
                double scale=level>1?25+norm*1.8:mask>=0?6+norm*.38:10+norm*.58;
                double weight=1/(1+residual*residual/scale);
                weight*=weight*(mask>=0?25/(25+norm):64/(64+norm));
                // A distant wall may also correlate very well between two
                // exposures. Its motion does not follow a horizontal plane.
                // Prefer steep rays by incidence, independently of roll or
                // screen position. Retain some support on shallow views.
                double incidence=q/Math.sqrt(1+nx*nx+ny*ny);
                weight*=shallow?Math.max(.28,Math.min(1,(incidence-.34)*4)):Math.max(.020,Math.min(1,(incidence-.52)*4));
                double kx=ix*fx*q/d,ky=iy*fy*q/d,kz=kx*u+ky*v;
                if(check){
                    if(shallow){
                        // Perturb the assumed normal toward the horizontal
                        // viewing direction. Its inverse-depth derivative
                        // is proportional to 1-q*a[6]. A wall should need
                        // a large perturbation, even at high correlation.
                        double g=(kx*bx+ky*by+kz*bz)*(1/q-a[6]);
                        double gw=g*weight;
                        sxq+=kx*gw;syq+=ky*gw;szq+=kz*gw;sbq+=gw;sqq+=g*gw;gq+=residual*gw;
                    }
                    double variance=8+norm;
                    double diff=residual*residual/variance;
                    abs+=Math.min(3,Math.sqrt(diff));
                    if(mask<0){
                        tiles[cell].add(ref,observed,diff);
                        tiles[cell].scale(kx*bx+ky*by+kz*bz,residual,1.8+.06*norm);
                    }
                    if(diff<1.6)area|=1<<cell;
                    v1+=ref*ref;v2+=observed*observed;cross+=observed*ref;
                    s1+=ref;s2+=observed;
                }
                double wx=kx*weight,wy=ky*weight,wz=kz*weight;
                hxx+=wx*kx;hxy+=wx*ky;hxz+=wx*kz;hyy+=wy*ky;hyz+=wy*kz;hzz+=wz*kz;
                hx+=wx;hy+=wy;hz+=wz;sw+=weight;
                gx+=wx*residual;gy+=wy*residual;gz+=wz*residual;gb+=weight*residual;
                count++;
            }
        }
        if(count<22||sw<.6)return Double.NaN;
        hxx-=hx*hx/sw;hxy-=hx*hy/sw;hxz-=hx*hz/sw;hyy-=hy*hy/sw;hyz-=hy*hz/sw;hzz-=hz*hz/sw;
        gx-=hx*gb/sw;gy-=hy*gb/sw;gz-=hz*gb/sw;
        double ax=hyy*hzz-hyz*hyz,ay=hxz*hyz-hxy*hzz,az=hxy*hyz-hxz*hyy;
        double byy=hxx*hzz-hxz*hxz,byz=hxy*hxz-hxx*hyz,bzz=hxx*hyy-hxy*hxy;
        double determinant=hxx*ax+hxy*ay+hxz*az;
        double trace=hxx+hyy+hzz;
        if(!(determinant>1e-6*trace*trace*trace))return Double.NaN;
        if(check){
            if(shallow){
                // Eliminate exposure and all three components of motion
                // before testing slope. Little information means the two
                // planes cannot be distinguished on this pair.
                sxq-=hx*sbq/sw;syq-=hy*sbq/sw;szq-=hz*sbq/sw;sqq-=sbq*sbq/sw;gq-=gb*sbq/sw;
                double x=(ax*sxq+ay*syq+az*szq)/determinant;
                double y=(ay*sxq+byy*syq+byz*szq)/determinant;
                double z=(az*sxq+byz*syq+bzz*szq)/determinant;
                information=sqq-x*sxq-y*syq-z*szq;
                slope=(gq-x*gx-y*gy-z*gz)/information;
            }
            used=count;bins=Integer.bitCount(area);
            double aa=v1-s1*s1/count,bb=v2-s2*s2/count;
            if(aa<9*count||bb<7*count)return Double.NaN;
            quality=(cross-s1*s2/count)/Math.sqrt(aa*bb);
            error=abs/count;
            spread=determinant/(trace*(ax+byy+bzz));
            return quality;
        }
        double dx=(ax*gx+ay*gy+az*gz)/determinant;
        double dy=(ay*gx+byy*gy+byz*gz)/determinant;
        double dz=(az*gx+byz*gy+bzz*gz)/determinant;
        double db=(gb-hx*dx-hy*dy-hz*dz)/sw;
        double step=Math.sqrt(dx*dx+dy*dy+.08*dz*dz)*fy;
        double rate=Math.min(.94,1.3/Math.max(.01,step));
        bx+=dx*rate;by+=dy*rate;bz+=dz*rate;bias+=Math.max(-20,Math.min(20,db*rate));
        return step;
    }
}
