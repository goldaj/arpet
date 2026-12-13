package fr.arpet.app.lite;

/** Continuity evidence for an already mapped room while the phone rests.
 * Keep a sparse reference to the last *measured* frame. Matching a preview
 * does not replace that reference or add any surface observation. */
final class SupportedView {
    private static final long MS=1_000_000L;
    private static final int COLS=16,ROWS=20,N=COLS*ROWS;
    private final int[] levels=new int[N],dx=new int[N],dy=new int[N];
    private SceneTriangulation.Camera camera;
    private LiteGeometry.Crop crop;
    private long checked;
    private int w,h,textured,sum;
    void clear(){
        camera=null;crop=null;checked=0;sum=textured=w=h=0;
        java.util.Arrays.fill(levels,0);
        java.util.Arrays.fill(dx,0);
        java.util.Arrays.fill(dy,0);
    }
    void remember(GroundFlow.Frame frame,AnchoredPose.Pose pose){
        clear();
        if(frame==null||frame.blurred()||frame.width()<96||frame.height()<120)return;
        var c=SceneTriangulation.Camera.from(frame,pose);
        if(c==null)return;
        w=frame.width();h=frame.height();
        for(int j=0,k=0;j<ROWS;j++)for(int i=0;i<COLS;i++,k++){
            int x=(2*i+1)*w/(2*COLS),y=(2*j+1)*h/(2*ROWS);
            levels[k]=frame.at(x,y);sum+=levels[k];
            dx[k]=frame.at(x+2,y)-frame.at(x-2,y);
            dy[k]=frame.at(x,y+2)-frame.at(x,y-2);
            if(Math.abs(dx[k])+Math.abs(dy[k])>=24)textured++;
        }
        if(textured>=30){camera=c;crop=frame.crop();checked=c.time();}
    }
    boolean supports(GroundFlow.Frame f,AnchoredPose.Pose pose){
        if(camera==null||f==null||f.time()<=checked||f.time()-checked>1_800*MS||
                f.time()-camera.time()>30_000*MS||f.blurred()||f.width()!=w||f.height()!=h||!crop.equals(f.crop()))
            return false;
        var c=SceneTriangulation.Camera.from(f,pose);
        if(c==null||camera.forward().dot(c.forward())<.9996||camera.up().dot(c.up())<.9996||
                !(camera.centre().minus(c.centre()).norm()<=.05))return false;
        int now=0;
        for(int j=0;j<ROWS;j++)for(int i=0;i<COLS;i++)
            now+=f.at((2*i+1)*w/(2*COLS),(2*j+1)*h/(2*ROWS));
        int offset=(now-sum)/N;
        if(Math.abs(offset)>32)return false;
        int same=0,structure=0,zones=0;
        for(int j=0,k=0;j<ROWS;j++)for(int i=0;i<COLS;i++,k++){
            int x=(2*i+1)*w/(2*COLS),y=(2*j+1)*h/(2*ROWS);
            if(Math.abs(f.at(x,y)-levels[k]-offset)>18)continue;
            same++;
            if(Math.abs(dx[k])+Math.abs(dy[k])<24)continue;
            int a=f.at(x+2,y)-f.at(x-2,y),b=f.at(x,y+2)-f.at(x,y-2);
            if(Math.abs(a-dx[k])+Math.abs(b-dy[k])>37)continue;
            structure++;zones|=1<<(4*(j/5)+i/4);
        }
        if(same<.78*N||structure<.64*textured||Integer.bitCount(zones)<6)return false;
        checked=f.time();return true;
    }
}
