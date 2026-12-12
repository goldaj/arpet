package fr.arpet.app.lite;

import android.os.SystemClock;
import fr.arpet.app.SessionLog;
import fr.arpet.app.render.Guides;
import java.util.Locale;

/** Cached geometry only. Image coordinates follow GroundFlow (bottom up).
 * Only triangulated lines receive a world-space translation on subsequent frames. */
final class SceneOverlay {
    private static final long MS=1_000_000L;
    private static final String[] NAMES={"edge.image","edge.vertical","edge.horizontal","edge.oblique"};
    private static final int[] COLORS={0xDC4DFFF0,0xFF96FF56,0xFFFF9B3D,0xFFDA8EFF};
    private int stream,vertical,horizontal,oblique;
    private long time=-1;
    private float[] lines=new float[0],corners=new float[0],xyz=new float[0];
    private int[] classes=new int[0];
    private float[] basis;
    private double fx,fy,cx,cy;
    private SceneWorker.Preview preview;
    private int previewStream;
    private long shown=-1;
    long previewTime(){return shown;}
    void clear(){time=shown=-1;preview=null;}
    void preview(SceneWorker.Preview p,int current){
        if(p.frame().time()<=time&&stream==current)return;
        preview=p;previewStream=current;
        SessionLog.event("lite.edges.preview","captureNs",p.frame().time(),"stream",current,
            "latencyNs",SystemClock.elapsedRealtimeNanos()-p.frame().time(),"segments",p.detection().segments().size());
    }
    String report(long now,int current){
        if(preview!=null&&previewStream==current&&now-preview.frame().time()<=315*MS){
            var d=preview.detection();
            int known=time>=0&&stream==current&&now-time<=450*MS?vertical+horizontal+oblique:0;
            return String.format(Locale.FRANCE,"%d lignes · %d coins · %d en 3D",
                d.segments().size(),d.corners().size(),known);
        }
        if(time<0||stream!=current||now-time>450*MS)return "Contours · recherche en cours";
        return String.format(Locale.FRANCE,"%d lignes · %d coins · %d en 3D",
            classes.length,corners.length/4,vertical+horizontal+oblique);
    }
    private static int type(double[] p){
        double x=p[3]-p[0],y=p[4]-p[1],z=p[5]-p[2];
        double up=Math.abs(y)/Math.sqrt(x*x+y*y+z*z);
        return up>=.966?1:up<=.259?2:3;
    }
    void store(SceneWorker.Result result,int current){
        var frame=result.frame();
        var d=result.detection();
        if(d==null){
            clear();
            SessionLog.event("lite.edges.error","captureNs",frame.time(),"stream",current);
            return;
        }
        stream=current;time=d.time();
        if(preview!=null&&preview.frame().time()<=time)preview=null;
        basis=frame.view();
        fx=2*frame.crop().tanX()/frame.width();fy=2*frame.crop().tanY()/frame.height();
        cx=(frame.width()-1)*.5;cy=(frame.height()-1)*.5;
        int n=d.segments().size();
        lines=new float[5*n];classes=new int[n];xyz=new float[6*n];
        corners=new float[4*d.corners().size()];
        float[] tracks=new float[4*n];
        int i=0;
        for(var s:d.segments()){
            lines[i++]=(float)s.x0();lines[i++]=(float)s.y0();
            lines[i++]=(float)s.x1();lines[i++]=(float)s.y1();lines[i++]=(float)s.strength();
        }
        i=0;int tees=0;
        for(var c:d.corners()){
            corners[i++]=(float)c.x();corners[i++]=(float)c.y();
            corners[i++]=c.first();corners[i++]=c.tee()?-1-c.second():c.second();
            if(c.tee())tees++;
        }
        vertical=horizontal=oblique=0;
        int reused=0;
        for(var l:result.lines()){
            int k=l.index();
            tracks[4*k]=l.id();tracks[4*k+1]=l.views();
            tracks[4*k+2]=(float)l.parallaxDeg();tracks[4*k+3]=(float)l.residualPx();
            if(l.views()>1)reused++;
            if(l.xyz()==null)continue;
            int kind=type(l.xyz());classes[k]=kind;
            if(kind==1)vertical++;else if(kind==2)horizontal++;else oblique++;
            for(int j=0;j<6;j++)xyz[6*k+j]=(float)l.xyz()[j];
        }
        var hint=d.hint();
        SessionLog.event("lite.edges","captureNs",time,"stream",current,
            "latencyNs",SystemClock.elapsedRealtimeNanos()-time,"width",frame.width(),"height",frame.height(),"detectNs",d.costNs(),"triangulationNs",result.solveNs(),
            "measured",result.measured(),"chainReset",result.reset(),"skipped",result.skipped(),
            "alternatives",d.alternatives(),"promoted",d.promoted(),
            "segments",n,"corners",corners.length/4,"tees",tees,"reused",reused,
            "vertical",vertical,"horizontal",horizontal,"oblique",oblique,
            "xyxyStrength",lines,"cornerXYIJ",corners,"trackIdViewsAngleRms",tracks,
            "class",classes,"xyzxyz",xyz,"supportUsed",result.used(),
            "supportPosition",hint==null?null:hint.position(),"supportMatches",hint==null?0:hint.matches(),
            "supportBeforePx",hint==null?null:hint.beforePx(),"supportAfterPx",hint==null?null:hint.afterPx());
    }
    // Rotate the observed rays to the displayed exposure. Their depth is
    // unknown. Suppress stale measurements instead of sticking them to the screen.
    private final float[] uv=new float[4];
    private boolean ray(double x,double y,float[] v,float[] p,int offset){
        return ray(x,y,v,p,offset,basis,cx,cy,fx,fy);
    }
    private boolean ray(double x,double y,float[] v,float[] p,int offset,
                        float[] basis,double cx,double cy,double fx,double fy){
        double a=(x-cx)*fx,b=(y-cy)*fy;
        double X=basis[0]*a+basis[1]*b-basis[2],Y=basis[4]*a+basis[5]*b-basis[6],Z=basis[8]*a+basis[9]*b-basis[10];
        double depth=-(v[2]*X+v[6]*Y+v[10]*Z);
        if(depth<.2)return false;
        uv[offset]=(float)(.5+.5*p[0]*(v[0]*X+v[4]*Y+v[8]*Z)/depth);
        uv[offset+1]=(float)(.5-.5*p[5]*(v[1]*X+v[5]*Y+v[9]*Z)/depth);
        return true;
    }
    long draw(Guides g,float[] v,float[] p,float[] vp,long now,int current){
        // Show fresh segments without waiting for the floor solver. Keep the
        // previous 3D lines independently reprojected until their own expiry.
        shown=-1;
        if(preview!=null&&previewStream==current){
            var f=preview.frame();
            var d=preview.detection();
            var b=f.view();
            if(now>=f.time()&&now-f.time()<=315*MS&&GroundFlow.dotAxis(v,b,2)>.975&&GroundFlow.dotAxis(v,b,0)>.975){
                shown=f.time();
                double x=(f.width()-1)*.5,y=(f.height()-1)*.5;
                double sx=2*f.crop().tanX()/f.width(),sy=2*f.crop().tanY()/f.height();
                for(var s:d.segments()){
                    if(ray(s.x0(),s.y0(),v,p,0,b,x,y,sx,sy)&&ray(s.x1(),s.y1(),v,p,2,b,x,y,sx,sy))
                        g.line(NAMES[0],COLORS[0],uv[0],uv[1],uv[2],uv[3]);
                }
                for(var c:d.corners()){
                    if(ray(c.x(),c.y(),v,p,0,b,x,y,sx,sy))
                        g.point(c.tee()?"edge.tee":"edge.corner",0xF5FFFFFF,uv[0],uv[1]);
                }
            }
        }
        if(time<0||current!=stream||now<time||now-time>450*MS)return -1;
        boolean recent=shown<0&&now-time<=315*MS&&GroundFlow.dotAxis(v,basis,2)>.975&&GroundFlow.dotAxis(v,basis,0)>.975;
        for(int i=0;i<classes.length;i++){
            int t=classes[i],k=5*i,j=6*i;
            if(t!=0){
                g.world(NAMES[t],COLORS[t],vp,xyz[j],xyz[j+1],xyz[j+2],xyz[j+3],xyz[j+4],xyz[j+5]);
            }else if(recent&&ray(lines[k],lines[k+1],v,p,0)&&ray(lines[k+2],lines[k+3],v,p,2)){
                g.line(NAMES[0],COLORS[0],uv[0],uv[1],uv[2],uv[3]);
            }
        }
        if(recent)for(int i=0;i<corners.length;i+=4){
            if(ray(corners[i],corners[i+1],v,p,0))
                g.point(corners[i+3]<0?"edge.tee":"edge.corner",0xF5FFFFFF,uv[0],uv[1]);
        }
        return time;
    }
}
