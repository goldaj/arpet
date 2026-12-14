package fr.arpet.app.lite;
import fr.arpet.app.lite.DepthSweep.View;
import fr.arpet.app.lite.SceneTriangulation.V;
import fr.arpet.app.lite.SceneTriangulation.Camera;

/** Refine the relative baseline used by one stereo sweep. A one-pixel
 * transverse error may otherwise reject all three-view matches. Fits
 * only the difference between two lenses on distributed ground patches.
 * The current lens, stored poses, motion estimator and anchor stay intact. */
final class PairAlignment {
    private static final int CAP=56;
    // Approximate translation (m) and a small rotation (radians) in
    // the other lens's basis. A weak inertial prior resolves flat scenes.
    private final double[][] h=new double[6][7];
    private final double[] solution=new double[6];
    private final double[][] rows=new double[2*CAP][7];
    private double error(int point,double[] p){
        double e=0;
        for(int i=2*point;i<2*point+2;i++){
            var r=rows[i];double v=r[6];
            if(p!=null)for(int j=0;j<6;j++)v-=r[j]*p[j];
            e+=v*v;
        }
        return e;
    }
    private void row(int at,double scale,double x,double y,double z,double rx,double ry,double rz,double value){
        double[] r=rows[at];
        r[0]=x*scale;r[1]=y*scale;r[2]=z*scale;r[3]=rx*scale;r[4]=ry*scale;r[5]=rz*scale;r[6]=value*scale;
    }
    private boolean solve(int n){
        for(int pass=0;pass<4;pass++){
            for(int i=0;i<6;i++){
                java.util.Arrays.fill(h[i],0.);
                h[i][i]=i<3?155:i<5?3100:10500;
            }
            double count=0;
            for(int t=0;t<n;t++){
                double e=pass==0?0:error(t,solution);
                double w=1/(1+e*(pass==1?.44:2));
                count+=w;
                for(int l=2*t;l<=2*t+1;l++){
                    double[] r=rows[l];
                    for(int i=0;i<6;i++)for(int j=i;j<7;j++)h[i][j]+=w*r[i]*r[j];
                }
            }
            if(count<4.2)return false;
            for(int i=0;i<6;i++){
                double a=h[i][i];if(!(a>.01))return false;
                for(int j=i+1;j<6;j++){
                    double b=h[i][j]/a;
                    for(int k=j;k<=6;k++)h[j][k]-=h[i][k]*b;
                }
            }
            for(int i=5;i>=0;i--){
                double v=h[i][6];
                for(int j=i+1;j<6;j++)v-=h[i][j]*solution[j];
                solution[i]=v/h[i][i];
            }
        }
        return true;
    }
    private final int[] col=new int[CAP],row=new int[CAP];
    private static boolean clear(View view,int x,int y){
        return view.mask()==null||view.mask().label(x,y)==0;
    }
    int fits,samples;
    double longest,turn;
    // The ground can be out of view. A rigid scene still constrains the
    // transverse error of an epipolar line, irrespective of the surface.
    // The along-line displacement remains free, never set to a floor depth.
    private final java.util.LinkedHashMap<View,PlacePrint.Signature> prints=new java.util.LinkedHashMap<>();
    private PlacePrint.Signature signature(View view){
        var s=prints.get(view);
        if(s==null){
            s=PlacePrint.extract(view.image(),view.mask(),true);
            if(prints.size()>=10)prints.remove(prints.keySet().iterator().next());
            prints.put(view,s);
        }
        return s;
    }
    void clear(){prints.clear();reset();}
    int lineFits,linePairs;
    View refine(View now,View other,boolean extra){
        var ground=refine(now,other);
        if(!extra||ground!=other)return ground;
        var c=now.camera();var old=other.camera();
        var diff=c.centre().minus(old.centre());double base=diff.norm();
        if(base<.09||base>.50||c.forward().dot(old.forward())<.90)return other;
        var a=signature(now);var b=signature(other);
        if(!a.usable()||!b.usable())return other;
        int n=0,raised=0;
        var pair=MetricView.links(a,b);
        double tx=diff.dot(old.right()),ty=diff.dot(old.up()),tz=diff.dot(old.forward());
        for(int i=0;i<pair.length&&n<CAP;i++){
            int j=pair[i];if(j<0)continue;
            var here=a.points()[i];var there=b.points()[j];
            if(here.distance(there)>30||!clear(now,here.x(),here.y())||!clear(other,there.x(),there.y()))continue;
            var ray=c.ray(here.x(),here.y());
            double x=ray.dot(old.right()),y=ray.dot(old.up()),z=ray.dot(old.forward());
            double u=(there.x()-old.cx())/old.fx(),v=(there.y()-old.cy())/old.fy();
            double sx=old.fx()*(tx*z-tz*x),sy=old.fy()*(ty*z-tz*y),len=Math.hypot(sx,sy);
            double du=u*z-x,dv=v*z-y,den=du*du+dv*dv;
            if(z<.42||len<6||den<.0004)continue;
            double m=((tx-tz*u)*du+(ty-tz*v)*dv)/den;
            if(!(m>.34&&m<4.6)||c.centre().y()+ray.y()*m<-.16)continue;
            double dx=tx+x*m,dy=ty+y*m,d=tz+z*m;
            if(d<.3||d>5)continue;
            double nx=-sy/len*old.fx()/d,ny=sx/len*old.fy()/d;
            double error=nx*(dx-u*d)+ny*(dy-v*d);
            if(Math.abs(error)>4.8)continue;
            if(c.centre().y()+ray.y()*m>.20+.04*m)raised++;
            double g=nx*u+ny*v;
            row(2*n,1,nx,ny,-g,-nx*d-g*dx,-ny*d-g*dy,ny*dx-nx*dy,error);
            java.util.Arrays.fill(rows[2*n+1],0);
            col[n]=here.x();row[n]=here.y();n++;
        }
        linePairs+=n;
        if(n<9||raised<6||raised*2<n)return other;
        var corrected=correct(now,other,base,n,true);
        if(corrected!=other)lineFits++;
        return corrected;
    }
    void reset(){fits=samples=linePairs=lineFits=0;longest=turn=0;}
    View refine(View now,View other){
        var f=now.image();var k=other.image();
        var c=now.camera();var old=other.camera();
        double base=c.centre().minus(old.centre()).norm();
        if(base<.075||base>.50||c.forward().dot(old.forward())<.935||c.up().dot(old.up())<.93)return other;
        int n=0;
        outer:for(int y=8;y<f.height()*2/3;y+=13)for(int x=9;x<f.width()-7;x+=15){
            V r=c.ray(x,y);
            if(r.y()>-.31||!clear(now,x,y)||GroundFlow.texture(f,x,y)<75)continue;
            double m=-c.centre().y()/r.y();
            if(m<.35||m>3.9)continue;
            V p=c.centre().minus(old.centre()).plus(r.times(m));
            double z=p.dot(old.forward());
            if(z<.38)continue;
            double i=p.dot(old.right()),j=p.dot(old.up());
            double px=old.cx()+old.fx()*i/z,py=old.cy()+old.fy()*j/z;
            if(px<7||py<7||px>=k.width()-7||py>=k.height()-7)continue;
            var hit=GroundFlow.search(f,x,y,k,new GroundFlow.Pixel(px,py),null,5);
            if(hit==null||hit.cost()>.19||!clear(other,hit.x(),hit.y()))continue;
            var q=GroundFlow.subpixel(f,x,y,k,hit);
            double u=(q.x()-old.cx())/old.fx(),v=(q.y()-old.cy())/old.fy();
            row(2*n,old.fx()/z,1,0,-u,-z-u*i,-u*j,-j,i-z*u);
            row(2*n+1,old.fy()/z,0,1,-v,-v*i,-z-v*j,i,j-z*v);
            col[n]=x;row[n]=y;
            if(++n==CAP)break outer;
        }
        samples+=n;
        return n<7?other:correct(now,other,base,n,false);
    }
    private View correct(View now,View other,double base,int n,boolean line){
        var f=now.image();var k=other.image();var old=other.camera();
        if(!solve(n))return other;
        double dx=solution[0],dy=solution[1],dz=solution[2],p=solution[3],q=solution[4],r=solution[5];
        double norm=Math.sqrt(dx*dx+dy*dy+dz*dz);
        if(norm>Math.min(.043,.21*base)||p*p+q*q+r*r>.012*.012)return other;
        int good=0,left=f.width(),right=0,bottom=f.height(),top=0;
        double before=0,after=0;
        for(int t=0;t<n;t++){
            double first=error(t,null),e=error(t,solution);
            before+=Math.min(first,6);after+=Math.min(e,6);
            if(e>1.0)continue;
            left=Math.min(left,col[t]);right=Math.max(right,col[t]);
            bottom=Math.min(bottom,row[t]);top=Math.max(top,row[t]);good++;
        }
        if(good<6||good<.59*n||right-left<36||top-bottom<24||before-after<.18*n||after>.69*before)return other;
        if(line&&(good<8||right-left<44||top-bottom<40||after>.6*before||before-after<.36*n))return other;
        fits++;longest=Math.max(longest,norm);turn=Math.max(turn,Math.sqrt(p*p+q*q+r*r));
        V lens=old.centre().plus(old.right().times(dx)).plus(old.up().times(dy)).plus(old.forward().times(dz));
        V rightAxis=old.right().plus(old.forward().times(p)).plus(old.up().times(r)).unit();
        V forward=old.forward().minus(old.right().times(p)).minus(old.up().times(q)).unit();
        V up=rightAxis.cross(forward).unit();
        return new View(k,new Camera(old.time(),lens,rightAxis,up,up.cross(rightAxis),
            old.cx(),old.cy(),old.fx(),old.fy()),other.mask());
    }
}
