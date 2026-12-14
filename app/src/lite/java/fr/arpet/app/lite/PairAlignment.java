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
    void reset(){fits=samples=0;longest=turn=0;}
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
        if(n<7)return other;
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
        fits++;longest=Math.max(longest,norm);turn=Math.max(turn,Math.sqrt(p*p+q*q+r*r));
        V lens=old.centre().plus(old.right().times(dx)).plus(old.up().times(dy)).plus(old.forward().times(dz));
        V rightAxis=old.right().plus(old.forward().times(p)).plus(old.up().times(r)).unit();
        V forward=old.forward().minus(old.right().times(p)).minus(old.up().times(q)).unit();
        V up=rightAxis.cross(forward).unit();
        return new View(k,new Camera(old.time(),lens,rightAxis,up,up.cross(rightAxis),
            old.cx(),old.cy(),old.fx(),old.fy()),other.mask());
    }
}
