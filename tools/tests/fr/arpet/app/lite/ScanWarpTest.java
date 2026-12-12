package fr.arpet.app.lite;
import fr.arpet.core.Vec2;
import java.util.Locale;

public final class ScanWarpTest {
    private static final long MS=1_000_000L;
    static final long SPAN=17_434_854L;
    private static final Vec2 ZERO=new Vec2(0,0);
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    private static float[] pose(double t,double speed){
        return MotionFixture.orientation(.9+speed*t,.75-.39*speed*t,.11+.2*speed*t);
    }
    private static float[] enu(float[] view){
        return new float[]{view[0],view[1],view[2],-view[8],-view[9],-view[10],view[4],view[5],view[6]};
    }
    private static final class Sensor implements LitePoseSource {
        long offset;
        public boolean start(){return true;}
        public void stop(){}
        public Estimate sample(long time){
            return new Estimate(enu(pose((time-2000*MS)*1e-9,1.3)),ZERO,time+offset);
        }
        public Estimate sampleAt(long time,long now){return time>now?null:sample(time);}
    }
    private static void controls(){
        check(ScanWarp.streamSpan(23_246_472L,3000,4000,3000,1280,720)==SPAN,"Lecture 4:3 / 16:9");
        check(ScanWarp.streamSpan(20*MS,3000,2000,1500,640,480)==10*MS,"Recadrage capteur");
        check(ScanWarp.streamSpan(null,3000,4000,3000,1280,720)==0,"Skew absent");
        var crop=MotionFixture.CROP;
        var s=new Sensor();
        var e=new ExposureHistory();
        long t=1980*MS;
        e.add(t,20*MS,20*MS,18*MS);
        check(e.scan(t,2015*MS,s,0,crop).warp()==null,"Orientation future");
        check(e.scan(t,2080*MS,s,0,crop).warp()==null,"Même image redessinée");
        e.clear();e.add(t,20*MS,20*MS,18*MS);
        var warp=e.scan(t,2100*MS,s,0,crop);
        check(warp.smear()>20&&warp.smear()<48,"Risque de flou "+warp.smear());
        check(warp.warp()!=null&&warp==e.scan(t,2160*MS,s,0,crop),"Même calcul sur les deux sorties");
        check(e.scan(t+33*MS,2140*MS,s,0,crop).warp()==null,"Métadonnées antérieures");
        e.clear();e.add(t,20*MS,20*MS,18*MS);
        s.offset=1;
        check(e.scan(t,2100*MS,s,0,crop).warp()==null,"Échantillons non encadrés");
        check(ScanWarp.fit(crop,SPAN,pose(0,0),pose(.032,0),32*MS)==null,"Repos");
        check(ScanWarp.fit(crop,SPAN,pose(0,0),pose(.032,14),32*MS)==null,"Mouvement extrême");
    }
    private static void budget(){
        var e=new ExposureHistory();
        var sensors=new Sensor();
        var crop=MotionFixture.CROP;
        long t=2400*MS;
        for(int pass=0;pass<2;pass++){
            for(int i=0;i<3;i++){
                t+=33*MS;e.add(t,20*MS,20*MS,18*MS);
                var accepted=e.scan(t,t+100*MS,sensors,0,crop);
                check(accepted.warp()!=null&&!accepted.paused(),"Suspension précoce");
                e.sampled(accepted,15*MS);e.sampled(accepted,20*MS);
                check(e.scan(t,t+110*MS,sensors,0,crop)==accepted,"Changement après lecture Y");
            }
            long later=t+33*MS;
            e.add(later,20*MS,20*MS,18*MS);
            var held=e.scan(later,later+100*MS,sensors,0,crop);
            check(held.warp()==null&&held.paused(),"Mise en pause");
            t+=(2500L<<pass)*MS;
            e.add(t-1,20*MS,20*MS,18*MS);
            check(e.scan(t-1,t+100*MS,sensors,0,crop).paused(),"Temporisation trop brève");
        }
        for(int i=0;i<12;i++){
            t+=33*MS;e.add(t,20*MS,20*MS,18*MS);
            var active=e.scan(t,t+80*MS,sensors,0,crop);
            check(active.warp()!=null,"Reprise");
            e.sampled(active,i%4==0?13*MS:2*MS);
        }
        e.clear();e.add(t,20*MS,20*MS,18*MS);
        check(!e.scan(t,t+80*MS,sensors,0,crop).paused(),"Réinitialisation");
    }
    private static void mesh(LiteGeometry.Crop crop,ScanWarp warp,int producer){
        var mesh=new ScanMesh();
        float[] p=ScanMesh.positions();
        check(p.length==ScanMesh.size()*2,"Taille du maillage");
        var coords=java.nio.FloatBuffer.allocate(p.length);
        mesh.textureCoordinates(warp,crop,producer,coords);
        check(coords.position()==0,"Position GL");
        float[] uv=LiteGeometry.textureCoordinates(crop,producer);
        float[] sample=new float[2];
        double area=0,peak=0;
        int triangles=0;
        for(int i=4;i<p.length;i+=2){
            double cross=(p[i-2]-p[i-4])*(p[i+1]-p[i-3])-(p[i-1]-p[i-3])*(p[i]-p[i-4]);
            if(Math.abs(cross)<1e-8)continue;
            double sign=(i&2)==0?1:-1;
            check(cross*sign>0,"Sens du triangle "+i/2);
            check(Math.abs(cross)<.028,"Jonction non dégénérée "+i/2);
            area+=cross*sign*.5;triangles++;
            double x=(p[i-4]+p[i-2]+p[i])/3.,y=(p[i-3]+p[i-1]+p[i+1])/3.;
            warp.map(x,y,sample,0);
            for(int j=0;j<2;j++){
                double expected=uv[j]+(.5+.5*sample[0])*(uv[2+j]-uv[j])+(.5+.5*sample[1])*(uv[4+j]-uv[j]);
                double got=(coords.get(i+j)+coords.get(i+j-2)+coords.get(i+j-4))/3.;
                peak=Math.max(peak,Math.abs(expected-got)*2176);
            }
        }
        check(Math.abs(area-4)<1e-5&&triangles==288,"Couverture");
        check(peak<.31,"Écart entre le maillage et l’image Y "+peak);
    }
    private static void direction(int rotation,double speed){
        var crop=new LiteGeometry.Crop(.88,1,.359,.723,rotation);
        var warp=ScanWarp.fit(crop,SPAN,pose(-.016,speed),pose(.016,speed),32*MS);
        check(warp!=null,"Correction absente");
        for(int deg=0;deg<360;deg+=90)mesh(crop,warp,deg);
        float[] point=new float[2];
        var middle=pose(0,speed);
        double total=0,after=0,peak=0;
        for(int i=-9;i<=9;i++)for(int j=-9;j<=9;j++){
            double u=i*.1,v=j*.1;
            // Independent forward simulation. At 90 degrees the first raw
            // line of the sensor is the right edge in portrait.
            double q=switch(rotation){case 0->-v;case 90->-u*.88;case 180->v;default->u*.88;};
            var sample=pose(SPAN*.5e-9*q,speed);
            double a=0,b=0,c=0;
            for(int k=0;k<12;k+=4){
                double ray=sample[k]*u*crop.tanX()+sample[k+1]*v*crop.tanY()-sample[k+2];
                a+=middle[k]*ray;b+=middle[k+1]*ray;c+=middle[k+2]*ray;
            }
            double x=-a/(c*crop.tanX()),y=-b/(c*crop.tanY());
            warp.map(x,y,point,0);
            double before=Math.hypot((x-u)*540,(y-v)*1088);
            double residual=Math.hypot((point[0]-u)*540,(point[1]-v)*1088);
            total+=before*before;after+=residual*residual;peak=Math.max(peak,residual);
        }
        System.out.printf(Locale.US,"Scan %d %.1f rms %.2f -> %.2f px peak %.2f px%n",rotation,speed,
                          Math.sqrt(total/361),Math.sqrt(after/361),peak);
        check(after<total*.07,"Direction du balayage "+rotation);
    }
    public static void main(String[] args)throws Exception{
        controls();budget();
        for(int r=0;r<360;r+=90)for(double s:new double[]{-1.6,.57})direction(r,s);
        var trial=ScanReplay.run(true,true,1,42);
        check(trial[2]==42&&trial[3]==42&&trial[1]<.84*trial[0],"Suivi avec mouvement + flou");
    }
}
