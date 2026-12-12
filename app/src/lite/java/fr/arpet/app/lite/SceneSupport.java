package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.List;

/** Independent check of a provisional XZ base after losing the floor.
 * Match only lines triangulated BEFORE this exposure. A 2D line defines a
 * plane through the new camera. At known height its incidence on a world
 * line is one linear constraint on the camera's two horizontal coordinates. */
final class SceneSupport {
    record Estimate(Vec2 position,int matches,double beforePx,double afterPx){}
    private record Row(int index,double x,double z,double distance,double cost){}
    private SceneSupport(){}

    static Estimate solve(GroundFlow.Frame f,LivePoseFusion.Pose p,List<SceneEdges.Segment> segments,
                          List<SceneTracks.Line> map){
        if(p==null||map.size()<4||segments.size()<4||!GroundFlow.validCrop(f.crop()))return null;
        List<Row> rows=new ArrayList<>(16);
        boolean[] used=new boolean[segments.size()];
        double fx=.5*f.width()/f.crop().tanX(),fy=.5*f.height()/f.crop().tanY();
        double cx=(f.width()-1)*.5,cy=(f.height()-1)*.5;
        float[] v=f.view();
        for(var line:map){
            if(line.xyz()==null||line.views()<3||!(line.residualPx()<=1.2)||!(line.parallaxDeg()>=3))continue;
            double[] w=line.xyz();
            double x=w[0]-p.horizontal().x(),y=w[1]-p.height(),z=w[2]-p.horizontal().z();
            double X=w[3]-p.horizontal().x(),Y=w[4]-p.height(),Z=w[5]-p.horizontal().z();
            double a=-(v[2]*x+v[6]*y+v[10]*z),b=-(v[2]*X+v[6]*Y+v[10]*Z);
            if(a<.45||b<.45||a>5||b>5)continue;
            double ax=cx+fx*(v[0]*x+v[4]*y+v[8]*z)/a,ay=cy+fy*(v[1]*x+v[5]*y+v[9]*z)/a;
            double bx=cx+fx*(v[0]*X+v[4]*Y+v[8]*Z)/b,by=cy+fy*(v[1]*X+v[5]*Y+v[9]*Z)/b;
            double span=Math.hypot(ax-bx,ay-by);
            if(span<12)continue;
            Row best=null;
            double runner=Double.POSITIVE_INFINITY;
            for(int i=0;i<segments.size();i++){
                var s=segments.get(i);
                double dx=s.x1()-s.x0(),dy=s.y1()-s.y0(),len=Math.hypot(dx,dy);
                if(len<12)continue;
                dx/=len;dy/=len;
                double nx=-dy,ny=dx;
                double u=(ax-s.x0())*dx+(ay-s.y0())*dy,r=(bx-s.x0())*dx+(by-s.y0())*dy;
                double overlap=Math.min(len,Math.max(u,r))-Math.max(0,Math.min(u,r));
                if(overlap<.63*Math.min(len,span))continue;
                double e=(ax-s.x0())*nx+(ay-s.y0())*ny,g=(bx-s.x0())*nx+(by-s.y0())*ny;
                if(Math.abs(e-g)>1.2+.06*span||Math.max(Math.abs(e),Math.abs(g))>9)continue;
                double cost=.5*Math.abs(e+g)+Math.abs(e-g)+.03*Math.abs(u+r-len);
                if(best!=null&&cost>=best.cost()){runner=Math.min(runner,cost);continue;}
                if(best!=null)runner=best.cost();
                double k=(cx-s.x0())*nx+(cy-s.y0())*ny;
                double l=2/(a+b);
                best=new Row(i,l*(nx*fx*v[0]+ny*fy*v[1]-k*v[2]),
                    l*(nx*fx*v[8]+ny*fy*v[9]-k*v[10]),(a*e+b*g)/(a+b),cost);
            }
            if(best==null||runner<best.cost()+1.6)continue;
            if(used[best.index()])return null;
            used[best.index()]=true;rows.add(best);
        }
        if(rows.size()<4)return null;
        Vec2 delta=fit(rows,null);
        if(delta==null||delta.length()>.12||delta.length()<.006)return null;
        double before=0,after=0;
        for(var row:rows){
            // Every withheld edge must agree with the other edges.
            Vec2 test=fit(rows,row);
            if(test==null||test.distance(delta)>.021||Math.abs(error(test,row))>1.8)return null;
            before+=Math.abs(row.distance());after+=Math.abs(error(delta,row));
        }
        int n=rows.size();
        if(after>.54*before||after>.95*n)return null;
        return new Estimate(p.horizontal().plus(delta),n,before/n,after/n);
    }
    private static double error(Vec2 d,Row r){return d.x()*r.x()+d.z()*r.z()-r.distance();}
    private static Vec2 fit(List<Row> rows,Row skip){
        double xx=0,xz=0,zz=0,xb=0,zb=0;
        for(var a:rows)if(a!=skip){
            xx+=a.x()*a.x();xz+=a.x()*a.z();zz+=a.z()*a.z();
            xb+=a.x()*a.distance();zb+=a.z()*a.distance();
        }
        double det=xx*zz-xz*xz;
        if(!(det>.035*(xx+zz)*(xx+zz)))return null;
        return new Vec2((xb*zz-zb*xz)/det,(zb*xx-xb*xz)/det);
    }
}
