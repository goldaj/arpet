package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;

/** Relative pinhole transform for two exposures. Depth is along the optical
 * axis. Compute the coefficients once and allocate nothing per sample. */
final class RayTransfer {
    private final Camera target;
    private final double x0,xx,xy,ox,y0,yx,yy,oy,z0,zx,zy,oz;
    RayTransfer(Camera a,Camera b){
        target=b;
        var delta=a.centre().minus(b.centre());
        ox=delta.dot(b.right());oy=delta.dot(b.up());oz=delta.dot(b.forward());
        xx=a.right().dot(b.right())/a.fx();xy=a.up().dot(b.right())/a.fy();
        yx=a.right().dot(b.up())/a.fx();yy=a.up().dot(b.up())/a.fy();
        zx=a.right().dot(b.forward())/a.fx();zy=a.up().dot(b.forward())/a.fy();
        x0=a.forward().dot(b.right())-a.cx()*xx-a.cy()*xy;
        y0=a.forward().dot(b.up())-a.cx()*yx-a.cy()*yy;
        z0=a.forward().dot(b.forward())-a.cx()*zx-a.cy()*zy;
    }
    double depth(double x,double y,double range){return oz+range*(z0+zx*x+zy*y);}
    double x(double x,double y,double range,double z){
        return target.cx()+target.fx()*(ox+range*(x0+xx*x+xy*y))/z;
    }
    double y(double x,double y,double range,double z){
        return target.cy()+target.fy()*(oy+range*(y0+yx*x+yy*y))/z;
    }
}
