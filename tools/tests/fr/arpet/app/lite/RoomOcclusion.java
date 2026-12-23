package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import static fr.arpet.app.lite.RoomReplay.*;

/** Measure an approach or an orbit around a fixed floor point with an
 * opaque box intersecting the rays. The tracker sees only the pixels,
 * measured orientation and acceleration. Visibility is for grading only. */
public final class RoomOcclusion {
    final int kind;
    final boolean sensors,guard;
    private final ArrayList<Double> visible=new ArrayList<>();
    private int pixels,covered,frames;
    int returns,blends,nearer,inertial;
    boolean alt;
    double end;

    RoomOcclusion(int kind,boolean sensors,boolean guard){
        this.kind=kind;this.sensors=sensors;this.guard=guard;
    }
    private double box(double cx,double cy,double cz,double dx,double dy,double dz,double floor,double shade,
                       double x0,double x1,double z0,double z1,double h,int id){
        if(cx>x0&&cx<x1&&cz>z0&&cz<z1&&cy<h)
            throw new IllegalArgumentException("Trajectoire impossible, caméra dans le meuble");
        // The slabs are closed. Perturb exactly parallel rays to keep
        // origins on a face finite in the synthetic tests.
        if(dx==0)dx=1e-12;
        if(dy==0)dy=1e-12;
        if(dz==0)dz=1e-12;
        double nx=(x0-cx)/dx,fx=(x1-cx)/dx;
        double nz=(z0-cz)/dz,fz=(z1-cz)/dz;
        double top=(h-cy)/dy,bottom=-cy/dy;
        double tx=Math.min(nx,fx),ty=Math.min(top,bottom),tz=Math.min(nz,fz);
        double t=Math.max(tx,Math.max(ty,tz));
        if(t<=0||t>=floor||t>Math.min(Math.max(nx,fx),Math.min(Math.max(top,bottom),Math.max(nz,fz))))return shade;
        double x=cx+dx*t,y=cy+dy*t,z=cz+dz*t;
        double u=t==tx?z:x,v=t==ty?z:y;
        double seam=Math.min(Math.abs(v*4-Math.rint(v*4)),Math.abs(u*1.7-Math.rint(u*1.7)));
        covered++;
        return (t==ty?155:t==tx?114:100)+Math.cos(v*37)*6-36*Math.exp(-seam*seam/.0008)+
            (id==2?.27:.16)*grain(23*u,29*v)+.075*grain(12*u+4,64*v);
    }
    private double cast(Camera c,double dx,double q,double dz,double shade){
        double x=c.pos().x(),y=c.height(),z=c.pos().z();
        double floor=q>0?y/q:50;
        return switch(kind){
            case 0->shade;
            case 1->box(x,y,z,dx,-q,dz,floor,shade,.38,.84,-1.62,-.80,.74,1);
            case 2->box(x,y,z,dx,-q,dz,floor,shade,-1.15,1.15,-3,-2.14,.6,2);
            case 3->box(x,y,z,dx,-q,dz,floor,shade,-.9,-.35,-1.69,-.55,1.12,2);
            case 4->box(x,y,z,dx,-q,dz,floor,shade,-.27,.28,-1.01,-.66,.35,1);
            case 5->box(x,y,z,dx,-q,dz,floor,shade,-.9,.9,-2.52,-2.05,1.20,2);
            case 6->box(x,y,z,dx,-q,dz,floor,shade,.31,.98,-2.30,-.65,.63,2);
            case 7->box(x,y,z,dx,-q,dz,floor,shade,-.35,.35,-2.34,-1.86,.8,2);
            default->throw new IllegalArgumentException("Obstacle inconnu");
        };
    }
    double shade(Camera c,double nx,double ny,float[] truth,double q,double floor){
        pixels++;
        double dx=truth[0]*nx+truth[1]*ny-truth[2];
        double dz=truth[8]*nx+truth[9]*ny-truth[10];
        return cast(c,dx,q,dz,floor);
    }
    void grade(Camera c,double dx,double dz,double error){
        frames++;
        int before=covered;
        cast(c,dx,c.height(),dz,0);
        if(covered==before)visible.add(error);
        covered=before;end=error;
    }
    void count(ForegroundMotion.Step step){
        if(step==null)return;
        switch(step.source()){
            case "inertia"->inertial++;
            case "blend"->blends++;
            case "plane","metric"->nearer++;
            default->throw new AssertionError(step.source());
        }
    }
    static Stats measure(int code,boolean shake,boolean guard,boolean contact,boolean trace)throws Exception{
        return measure(code,shake,guard,contact,trace,false);
    }
    static Stats measure(int code,boolean shake,boolean guard,boolean contact,boolean trace,boolean alt)throws Exception{
        return measure(code,shake,guard,contact,trace,alt,null);
    }
    private static Stats measure(int code,boolean shake,boolean guard,boolean contact,boolean trace,
                                 boolean alt,RoomAssist assist)throws Exception{
        int route=code/100;
        if(route<0||route>8||code<0)throw new IllegalArgumentException("Trajet inconnu");
        var scene=new RoomOcclusion(code%10,shake,guard);
        scene.alt=alt;
        var stats=RoomReplay.run(true,true,route,code/10%10,trace,1,false,assist,contact,true,true,scene);
        Collections.sort(scene.visible);
        int n=scene.visible.size();
        double visibleP95=n==0?Double.NaN:scene.visible.get(n*95/100);
        System.out.printf(Locale.US,
            "Furniture %d shake=%b guard=%b fixed=%b cover %.2f%% sight %.2f%% visibleP95 %.1fpx end %.1fpx blends %d plane %d inertia %d returns %d alt=%b%n",
            code,shake,guard,contact,100.*scene.covered/scene.pixels,100.*n/scene.frames,visibleP95,
            scene.end,scene.blends,scene.nearer,scene.inertial,scene.returns,alt);
        return stats;
    }
    public static void main(String[] args)throws Exception{
        boolean clean=false,raw=false,free=false,trace=false,alt=false;
        boolean compare=false,live=false;
        for(var arg:args)switch(arg){
            case "--clean"->clean=true;
            case "--alt"->alt=true;
            case "--raw"->raw=true;
            case "--free"->free=true;
            case "--trace"->trace=true;
            case "--assist"->compare=true;
            case "--live-assist"->live=true;
            default->{
                int code=Integer.parseInt(arg);
                if(!compare&&!live){measure(code,!clean,!raw,!free,trace,alt);break;}
                if(compare&&live)throw new IllegalArgumentException("Choisir un seul type de liaison");
                try(var assist=new RoomAssist(live)){
                    measure(code,!clean,!raw,!free,trace,alt,assist);
                    assist.report();
                }
            }
        }
    }
}
