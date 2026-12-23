package fr.arpet.app.lite;

import fr.arpet.core.PetTuning;
import fr.arpet.core.Vec2;
import java.util.Locale;
import java.util.Random;

/** Téléphone en approche et en descente, pause basse et retour sans pas.
 * La scène et les projections attendues sont indépendantes du suivi.
 * La mesure de taille porte sur un diamètre horizontal de 48 cm à mi-hauteur,
 * sans respiration, déformation du pelage ni découpage aux bords de l'écran. */
public final class CrouchTest {
    private static final long MS=1_000_000L;
    private static final int W=128,H=192,SW=1080,SH=2400;
    private static final double BASE=1.50,RANGE=1.60,TRAVEL=.62,DROP=.70;
    private static final double DIAMETER=PetTuning.DIAMETER,FOCAL=SH/(2*.70);
    private static final Vec2 ZERO=new Vec2(0,0),PET=new Vec2(0,-RANGE);
    private static final LiteGeometry.Crop CROP=LiteGeometry.crop(
        new LiteGeometry.Optics(1280,720,90,.70,.70*9/16),SW,SH,0);
    private static final float[] PROJECTION=new float[16];
    private static final byte[] TEXTURE=new byte[512*512];
    static{
        new Random(412).nextBytes(TEXTURE);
        LiteGeometry.projection(CROP,PROJECTION,.04f,30f);
    }

    record Camera(double advance,double height,double pitch){
        float[] view(Vec2 position,double h){
            float c=(float)Math.cos(pitch),s=(float)Math.sin(pitch);
            float[] view=new float[16];
            LiteGeometry.view(new float[]{1,0,0,0,s,-c,0,c,s},0,position,h,view);
            return view;
        }
        Screen expected(){
            double c=Math.cos(pitch),s=Math.sin(pitch),distance=RANGE-advance;
            double depth=c*distance+s*height;
            return new Screen(0,FOCAL*(height*c-distance*s)/depth,FOCAL*DIAMETER/(depth-s*DIAMETER/2));
        }
    }

    // Centre de l'écran pour origine, Y vers le bas. Projections non recadrées.
    private record Screen(double x,double y,double width){
        double drift(Screen other){return Math.hypot(x-other.x,y-other.y);}
    }
    private static Screen project(float[] view,Vec2 point){
        double x=view[0]*point.x()+view[8]*point.z()+view[12];
        double y=view[1]*point.x()+view[9]*point.z()+view[13];
        double z=view[2]*point.x()+view[10]*point.z()+view[14];
        double depth=PROJECTION[11]*z,centre=PROJECTION[11]*(z+view[6]*DIAMETER/2);
        if(!(depth>0&&centre>0))throw new AssertionError("Appui ou centre derrière la caméra");
        return new Screen(SW*.5*PROJECTION[0]*x/depth,-SH*.5*PROJECTION[5]*y/depth,
            SW*.5*PROJECTION[0]*DIAMETER/centre);
    }

    // Sol fixe à texture bilinéaire. L'imageur est indépendant de GroundFlow.
    private static double grain(double x,double z,double frequency){
        double u=256+x*frequency,v=256+(z+RANGE)*frequency;
        int i=(int)Math.floor(u),j=(int)Math.floor(v);
        if(i<0||j<0||i>510||j>510)return 0;
        int k=j*512+i;
        double a=u-i,b=v-j;
        return (1-b)*((1-a)*TEXTURE[k]+a*TEXTURE[k+1])+b*((1-a)*TEXTURE[k+512]+a*TEXTURE[k+513]);
    }
    static GroundFlow.Frame image(Camera p,long stamp,boolean noise){
        Random sensor=new Random(340+stamp/MS);
        byte[] grey=new byte[W*H];
        double c=Math.cos(p.pitch),s=Math.sin(p.pitch);
        for(int y=0;y<H;y++){
            double ny=((y+.5)/H-.5)*SH/FOCAL;
            double t=p.height/(s-c*ny),z=-p.advance-t*(c+s*ny);
            for(int x=0;x<W;x++){
                double wx=t*((x+.5)/W-.5)*SW/FOCAL;
                double value=112+(noise?.13:.39)*grain(wx,z,37)+(noise?.09:.16)*grain(wx,z,11);
                if(noise)value+=4*(sensor.nextDouble()-.5);
                grey[y*W+x]=(byte)Math.round(t<=0?100:value);
            }
        }
        // La boucle réelle reçoit la hauteur réglée au départ, jamais la vérité.
        return new GroundFlow.Frame(W,H,grey,p.view(ZERO,BASE),CROP,BASE,stamp,ZERO);
    }

    // Temps en secondes. Deux mouvements de 2,40 s séparés par un arrêt de 600 ms.
    private static double progress(double t){
        double u=Math.max(0,Math.min(1,Math.min(t-.48,5.88-t)/2.40));
        return .5-.5*Math.cos(Math.PI*u);
    }
    static Camera scene(double t,double tiltDegrees){
        double u=progress(t),h=BASE-DROP*u,d=TRAVEL*u;
        return new Camera(d,h,Math.atan2(h-.18,RANGE-d)+Math.toRadians(tiltDegrees)*u);
    }
    private static void poll(TrackingLoop loop,long now)throws InterruptedException{
        long deadline=System.nanoTime()+5000*MS;
        while(loop.poll(now)==null){
            if(System.nanoTime()>deadline)throw new AssertionError("Analyse visuelle bloquée");
            Thread.sleep(1);
        }
    }

    // Cinq rendus en 130 ms. L'image arrive après 85 ms et sa solution après 165 ms.
    private static final int[] OFFSETS={0,27,54,80,105};
    // Le temps virtuel reste identique quelle que soit la vitesse de la machine.
    private static boolean replay(boolean local,double tilt,boolean noise,boolean verbose)throws InterruptedException{
        return replay(local,tilt,noise,verbose,false);
    }
    private static boolean replay(boolean local,double tilt,boolean noise,boolean verbose,boolean rapid)throws InterruptedException{
        DirectFloor direct=new DirectFloor();
        DirectFloor.Delta last=null;
        long lastRapid=0;
        TrackingLoop loop=new TrackingLoop();
        loop.reset(BASE);
        LiteWorld world=new LiteWorld(new Random(5));
        world.setMovementEnabled(false);
        if(!world.placeFixed(PET,ZERO,p->true))throw new AssertionError("Placement refusé");
        double heading=world.snapshot().heading();
        int accepted=0,relative=0,analyses=0;
        double maxPx=0,maxHeight=0,maxAdvance=0,lowWidth=0,lowPx=0,backPx=0;
        loop.worker.start();
        try{
            if(local){
                // Une vue verticale acquise avant une reprise de flux ne couvre
                // plus le cadrage oblique. La première référence reste protégée.
                loop.offer(image(new Camera(0,BASE,Math.PI/2),1000*MS,noise),loop.fusion.at(ZERO));
                poll(loop,1165*MS);
                if(loop.referenceId<0)throw new AssertionError("Origine initiale absente");
                loop.restart("reprise simulée");
            }
            int sensor=0,previous=0;
            for(int i=0;i<=250;i++){
                int phase=i%5,ms=(i/5)*130+OFFSETS[phase];
                double t=ms*.001;
                long stamp=(3000L+ms)*MS,now=stamp+85*MS;
                Camera p=scene(t,tilt);
                for(;sensor<=ms+85;sensor+=10){
                    double s=sensor*.001;
                    // Accélération verticale à 100 Hz, gravité incluse, sans bruit inertiel.
                    double a=-DROP*(progress(s+.005)-2*progress(s)+progress(s-.005))/.000025;
                    loop.vertical.sample((3000L+sensor)*MS,9.80665+a);
                }
                GroundFlow.Frame snap=phase==0||rapid?image(p,stamp,noise):null;
                if(rapid){
                    if(lastRapid>0)loop.rapid.add(lastRapid,last);
                    last=direct.track(snap);
                    lastRapid=stamp;
                }
                if(phase==3){
                    poll(loop,now);
                    analyses++;
                    if(loop.accepted){accepted++;if(loop.relative)relative++;}
                }
                var camera=rapid?loop.fusion.updateImage(ZERO,stamp,now,loop.rapid.estimate(stamp,true)):loop.fusion.update(ZERO,stamp,now);
                if(phase==0&&i<250)loop.offer(snap,camera);
                var pet=world.step((ms-previous)*.001,loop.owner(camera,0,now),null,true,loop.obstacles);
                previous=ms;
                if(!PET.equals(pet.position())||pet.heading()!=heading||!pet.visible())
                    throw new AssertionError("Ancre ou cap Fixe altéré");
                Screen expected=p.expected();
                Screen oracle=project(p.view(new Vec2(0,-p.advance),p.height),PET);
                if(oracle.drift(expected)>.001||Math.abs(oracle.width-expected.width)>.001)
                    throw new AssertionError("Projection de la pose exacte incohérente");
                Screen shown=project(p.view(camera.horizontal(),camera.height()),pet.position());
                backPx=shown.drift(expected);
                maxPx=Math.max(maxPx,backPx);
                maxHeight=Math.max(maxHeight,Math.abs(camera.height()-p.height));
                maxAdvance=Math.max(maxAdvance,Math.abs(camera.horizontal().z()+p.advance));
                if(ms==3380){lowWidth=shown.width;lowPx=backPx;}
                if(verbose&&phase==3)System.out.printf(Locale.ROOT,
                    "%.2f s h %.3f/%.3f m avance %.3f/%.3f m appui %.1f px largeur %.0f/%.0f px %s%n",
                    t,camera.height(),p.height,-camera.horizontal().z(),p.advance,backPx,shown.width,expected.width,loop.cause());
            }
        }finally{loop.worker.stop();}
        double start=scene(0,tilt).expected().width,low=scene(3.38,tilt).expected().width;
        System.out.printf(Locale.ROOT,
            "Accroupissement %s | %d/%d solutions (%d locales) | écarts max hauteur %.1f cm, avance %.1f cm | "+
            "appui max %.0f px, en bas %.0f px, retour %.0f px | diamètre en bas %.0f/%.0f px (×%.2f/×%.2f)%n",
            (rapid?"rapide ":"")+(noise?"local bruité":local?"local +15°":"initial +15°"),accepted,analyses,relative,100*maxHeight,100*maxAdvance,
            maxPx,lowPx,backPx,lowWidth,low,lowWidth/start,low/start);
        // Tolérances de cette scène déterministe uniquement. Contrôler aussi
        // l'erreur au milieu du parcours, que la mémoire peut effacer au retour.
        if(rapid)return Math.abs(lowWidth/low-1)<.025&&maxHeight<.027&&maxAdvance<.027&&maxPx<15&&lowPx<11&&backPx<11;
        return Math.abs(lowWidth/low-1)<=.07&&maxPx<35&&lowPx<16&&backPx<16;
    }
    public static void main(String[] args)throws InterruptedException{
        boolean verbose=args.length>0&&args[0].equals("--detail");
        boolean measurements=args.length>0&&args[0].equals("--mesures");
        if(args.length>1||args.length==1&&!verbose&&!measurements)
            throw new IllegalArgumentException("Options possibles --detail ou --mesures");
        boolean ok=replay(false,15,false,verbose);
        ok&=replay(true,15,false,verbose);
        ok&=replay(true,0,true,verbose);
        ok&=replay(false,15,false,verbose,true);
        ok&=replay(true,15,false,verbose,true);
        ok&=replay(true,0,true,verbose,true);
        if(!ok&&!measurements)throw new AssertionError("Dérive de l'appui ou du diamètre en plongée");
    }
}
