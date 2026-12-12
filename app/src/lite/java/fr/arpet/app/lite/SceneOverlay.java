package fr.arpet.app.lite;

import android.os.SystemClock;
import fr.arpet.app.SessionLog;
import fr.arpet.app.render.Guides;
import java.util.Locale;

/** Cached geometry only. Image coordinates follow GroundFlow (bottom up).
 * Only triangulated lines receive a world-space translation on subsequent frames. */
final class SceneOverlay implements SceneLayers.Painter {
    private static final String[] NAMES={"edge.image","edge.vertical","edge.horizontal","edge.oblique"};
    private static final int[] COLORS={0xDC4DFFF0,0xFF96FF56,0xFFFF9B3D,0xFFDA8EFF};
    private final SceneLayers layers=new SceneLayers();
    private Guides g;
    private float[] vp;
    long previewTime(){return layers.previewTime;}
    void clear(){layers.clear();}
    void preview(SceneWorker.Preview p,int current){
        if(!layers.preview(p,current))return;
        SessionLog.event("lite.edges.preview","captureNs",p.frame().time(),"stream",current,
            "latencyNs",SystemClock.elapsedRealtimeNanos()-p.frame().time(),"segments",p.detection().segments().size());
    }
    String report(){
        if(layers.observed==0&&layers.known==0)return "Contours · recherche en cours";
        return String.format(Locale.FRANCE,"%d lignes 2D · %d coins · %d en 3D",
            layers.observed,layers.corners,layers.known);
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
        long time=d.time();
        int n=d.segments().size();
        float[] lines=new float[5*n],xyz=new float[6*n];
        int[] classes=new int[n];
        float[] corners=new float[4*d.corners().size()];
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
        int vertical=0,horizontal=0,oblique=0;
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
        layers.store(frame,d,current,classes,xyz);
        var hint=d.hint();
        var pattern=d.pattern();
        SessionLog.event("lite.edges","captureNs",time,"stream",current,
            "jointMask",pattern==null?0:pattern.members(),"patternNs",d.patternNs(),"jointCount",pattern==null?0:pattern.joints(),
            "adjacentJoints",pattern==null?0:pattern.adjacent(),
            "patternPitch",pattern==null?null:pattern.pitch(),"patternPhase",pattern==null?null:pattern.phase(),
            "patternNX",pattern==null?null:pattern.nx(),"patternNZ",pattern==null?null:pattern.nz(),
            "patternRms",pattern==null?null:pattern.error(),"patternCoverage",pattern==null?null:pattern.coverage(),
            "patternSpan",pattern==null?null:pattern.span(),"patternScore",pattern==null?null:pattern.strength(),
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
    long draw(Guides g,float[] v,float[] p,float[] vp,long now,int current){
        this.g=g;this.vp=vp;
        return layers.draw(this,v,p,now,current);
    }
    @Override public void segment(float x,float y,float a,float b){
        g.line(NAMES[0],COLORS[0],x,y,a,b);
    }
    @Override public void joint(float x,float y){
        g.point("edge.joint",0xFFFF83E8,x,y);
    }
    @Override public void world(int type,float[] xyz,int j){
        g.world(NAMES[type],COLORS[type],vp,xyz[j],xyz[j+1],xyz[j+2],xyz[j+3],xyz[j+4],xyz[j+5]);
    }
    @Override public void corner(float x,float y,boolean tee){
        g.point(tee?"edge.tee":"edge.corner",0xF5FFFFFF,x,y);
    }
}
