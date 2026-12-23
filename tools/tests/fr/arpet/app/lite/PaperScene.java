package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.Random;
import static fr.arpet.app.lite.RoomReplay.*;

/** Sub-pixel coverage of a sheet on the real projection of the test
 * camera. Only the resulting grey image and the noisy orientation are
 * available to the solvers. Increasing darkness, blur and wrong shapes
 * are independent of the tests' acceptance criteria. */
final class PaperScene {
    static GroundFlow.Frame sheet(int i,Camera c,double tilt,double yaw,int kind){
        return sheet(i,c,tilt,yaw,kind,H);
    }
    static GroundFlow.Frame sheet(int i,Camera c,double tilt,double yaw,int kind,double nominal){
        boolean hidden=kind>=30;
        if(hidden)kind-=30;
        var frame=image(i,c,0,kind>=20?kind-20:0);
        if(kind>=20&&nominal==H)return frame;
        byte[] y=frame.grey();
        float[] v=MotionFixture.orientation(c.yaw(),c.tilt(),c.roll());
        var basis=MotionFixture.orientation(c.yaw()+yaw,c.tilt()+tilt,c.roll());
        LiteGeometry.viewFromBasis(basis,ZERO,nominal,basis);
        var crop=frame.crop();
        var rand=new Random(4923+i);
        double length=kind==8?.22:.297,side=kind==9?.164:.21;
        double angle=.44,ca=Math.cos(angle),sa=Math.sin(angle);
        int sep=4;
        if(kind<20)for(int j=0;j<B;j++)for(int k=0;k<W;k++){
            double x=(2*(k+.5)/W-1)*crop.tanX(),z=(2*(j+.5)/B-1)*crop.tanY();
            double q=v[6]-v[4]*x-v[5]*z;
            if(q<.18)continue;
            double X=c.pos().x()+c.height()*(v[0]*x+v[1]*z-v[2])/q;
            double Z=c.pos().z()+D+c.height()*(v[8]*x+v[9]*z-v[10])/q;
            double noise=rand.nextGaussian();
            if(kind==13)y[j*W+k]=(byte)(103+2*noise);
            if(kind==5)y[j*W+k]=(byte)(104+8*noise);
            if(kind==7)y[j*W+k]=(byte)(155+14*noise);
            if(kind==3&&j>B*4/5)y[j*W+k]=(byte)(235+noise*5);
            if(hidden)continue;
            if(X*X+Z*Z>.37*.37&&kind!=6)continue;
            double value=0;
            for(int ax=0;ax<sep;ax++)for(int az=0;az<sep;az++){
                double nx=x+((ax+.5)/sep-.5)*2*crop.tanX()/W;
                double nz=z+((az+.5)/sep-.5)*2*crop.tanY()/B;
                double r=v[6]-v[4]*nx-v[5]*nz;
                double u=c.pos().x()+c.height()*(v[0]*nx+v[1]*nz-v[2])/r;
                double a=c.pos().z()+D+c.height()*(v[8]*nx+v[9]*nz-v[10])/r;
                double h=ca*u+sa*a,w=-sa*u+ca*a;
                if(kind==6)h=Math.abs(h)-.202;
                boolean inside=Math.abs(h)<length*.5&&Math.abs(w)<side*.5;
                if(kind==10)inside=(h*h+w*w<.13*.13);
                if(kind==11)inside=inside&&h+w<.08;
                if(kind==12)inside=inside&&Math.abs(h)>.048;
                if(inside){
                    double white=switch(kind){case 1->195;case 3->207;case 5->152;case 7->175;default->219;};
                    value+=white+6*Math.cos(i*.05)+noise*3-36*w;
                }else value+=y[j*W+k]&255;
            }
            y[j*W+k]=(byte)Math.round(value/(sep*sep));
        }
        if(kind==2||kind==4||kind==7){
            int r=kind==2?1:2;
            byte[] copy=y.clone();
            for(int j=r;j<B-r;j++)for(int k=r;k<W-r;k++){
                double acc=0;
                for(int t=-r;t<=r;t++)acc+=copy[j*W+k+t]&255;
                y[j*W+k]=(byte)Math.round(acc/(2*r+1)+2*rand.nextGaussian());
            }
        }
        return new GroundFlow.Frame(W,B,y,basis,crop,nominal,stamp(i),ZERO);
    }
}
