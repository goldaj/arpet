package fr.arpet.app.lite;

/** Une observation directe par segment et, indépendamment, sa reconstruction
 * si elle existe. Les deux ne décrivent pas forcément la même image. */
final class SceneLayers {
    interface Painter {
        void segment(float x,float y,float a,float b);
        default void joint(float x,float y){}
        void corner(float x,float y,boolean tee);
        void world(int type,float[] xyz,int offset);
    }

    // Garder les rayons et les traits seulement, jamais les pixels du capteur.
    private static final class Image {
        final SceneWorker.Detection detection;
        final float[] basis;
        final double fx,fy,cx,cy;
        final int stream;
        Image(GroundFlow.Frame frame,SceneWorker.Detection d,int stream){
            detection=d;basis=frame.view();this.stream=stream;
            fx=2*frame.crop().tanX()/frame.width();fy=2*frame.crop().tanY()/frame.height();
            cx=(frame.width()-1)*.5;cy=(frame.height()-1)*.5;
        }
        boolean fresh(int current,long now,long age){
            return current==stream&&now>=detection.time()&&now-detection.time()<=age;
        }
        boolean usable(float[] v,int current,long now){
            return fresh(current,now,315_000_000L)
                &&GroundFlow.dotAxis(v,basis,2)>.975&&GroundFlow.dotAxis(v,basis,0)>.975;
        }
        boolean ray(double x,double y,float[] v,float[] p,float[] uv,int offset){
            double a=(x-cx)*fx,b=(y-cy)*fy;
            double X=basis[0]*a+basis[1]*b-basis[2],Y=basis[4]*a+basis[5]*b-basis[6],Z=basis[8]*a+basis[9]*b-basis[10];
            double depth=-(v[2]*X+v[6]*Y+v[10]*Z);
            if(depth<.2)return false;
            uv[offset]=(float)(.5+.5*p[0]*(v[0]*X+v[4]*Y+v[8]*Z)/depth);
            uv[offset+1]=(float)(.5-.5*p[5]*(v[1]*X+v[5]*Y+v[9]*Z)/depth);
            return true;
        }
    }

    private Image preview,resolved;
    private int[] classes;
    private float[] xyz;
    private final float[] uv=new float[4];
    long previewTime=-1;
    int observed,corners,known;
    void clear(){
        resolved=preview=null;previewTime=-1;
        observed=corners=known=0;
    }
    boolean preview(SceneWorker.Preview p,int stream){
        if(resolved!=null&&resolved.stream==stream&&p.frame().time()<=resolved.detection.time())return false;
        preview=new Image(p.frame(),p.detection(),stream);
        return true;
    }
    void store(GroundFlow.Frame frame,SceneWorker.Detection d,int stream,int[] classes,float[] xyz){
        resolved=new Image(frame,d,stream);
        if(preview!=null&&(preview.stream!=stream||preview.detection.time()<=d.time()))preview=null;
        this.classes=classes;this.xyz=xyz;
    }

    long draw(Painter sink,float[] view,float[] projection,long now,int stream){
        observed=corners=known=0;
        Image source=preview!=null&&preview.usable(view,stream,now)?preview:
            resolved!=null&&resolved.usable(view,stream,now)?resolved:null;
        previewTime=source!=null&&source==preview?preview.detection.time():-1;
        if(source!=null){
            var lines=source.detection.segments();
            for(int i=0;i<lines.size();i++){
                var s=lines.get(i);
                if(source.ray(s.x0(),s.y0(),view,projection,uv,0)&&source.ray(s.x1(),s.y1(),view,projection,uv,2)){
                    sink.segment(uv[0],uv[1],uv[2],uv[3]);observed++;
                    var pattern=source.detection.pattern();
                    if(pattern!=null&&pattern.includes(i))sink.joint((uv[0]+uv[2])*.5f,(uv[1]+uv[3])*.5f);
                }
            }
        }
        long time=-1;
        if(resolved!=null&&resolved.fresh(stream,now,450_000_000L)){
            time=resolved.detection.time();
            for(int i=0;i<classes.length;i++)if(classes[i]!=0){
                sink.world(classes[i],xyz,6*i);known++;
            }
        }
        // Les jonctions doivent passer devant les deux familles de traits.
        if(source!=null){
            var marks=source.detection.corners();
            for(int i=0;i<marks.size();i++){
                var c=marks.get(i);
                if(source.ray(c.x(),c.y(),view,projection,uv,0)){
                    sink.corner(uv[0],uv[1],c.tee());corners++;
                }
            }
        }
        return time;
    }
}
