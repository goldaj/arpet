package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.util.List;

/** Rejeu sans Android d'une image contenant quatre observations dont trois
 * reconstruites. Aucun changement de filtre ne doit toucher aux mesures. */
public final class TraceModeTest {
    private static final long MS=1_000_000L,T=1_000*MS;
    private static final int STREAM=7;
    private static final float[] VIEW={1,0,0,0, 0,1,0,0, 0,0,1,0, 0,-1,0,1};
    private static final LiteGeometry.Crop CROP=new LiteGeometry.Crop(1,1,.5,.75,90);
    private static final float[] PROJECTION=new float[16];
    private static void check(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }

    private static void filters(){
        var choices=TraceMode.values();
        check(choices.length==4&&choices[0]==TraceMode.ALL&&choices[0].label.equals("Tout"),"Premier filtre");
        check(choices[1]==TraceMode.EDGES&&choices[2]==TraceMode.CALCULATIONS&&choices[3]==TraceMode.MAP,"Ordre");
        check(choices[0].code==1&&choices[1].code==0&&choices[2].code==2&&choices[3].code==3,"Historique");
        for(var mode:choices){
            boolean all=mode==TraceMode.ALL;
            check(mode.edges==(all||mode==TraceMode.EDGES),"Contours "+mode);
            check(mode.calculations==(all||mode==TraceMode.CALCULATIONS),"Calculs "+mode);
            check(mode.map==(all||mode==TraceMode.MAP),"Carte "+mode);
            check(mode.obstacles()==(mode.map||mode.calculations),"Obstacles "+mode);
            var legend=mode.legend();
            check(legend.contains("2D")==mode.edges&&legend.contains("3D")==mode.edges,"Légende contours");
            check(legend.contains("grille")==mode.calculations&&legend.contains("rejet")==mode.calculations,
                "Légende calculs");
            check(legend.contains("1 m par cercle")==mode.map&&legend.contains("à vérifier")==mode.map,
                "Légende carte");
        }
        for(int top:new int[]{108,210,311,365})for(int bottom:new int[]{408,489,620}){
            var d=TraceMode.dial(top,bottom,132,6);
            check(d.size()==Math.min(132,bottom-top-12)&&d.top()>=top+6&&d.top()+d.size()==bottom-6,
                "Cadran superposé aux commandes");
        }
        check(TraceMode.dial(420,420,132,6).size()==0,"Cadran sans place");
    }

    private static final class Paint implements SceneLayers.Painter {
        final StringBuilder order=new StringBuilder();
        @Override public void segment(float x,float y,float a,float b){
            order.append('s');
            check(Math.abs(x-.25f)<1e-5&&Math.abs(y-.75f)<1e-5&&Math.abs(a-.75f)<1e-5,
                "Projection et demi-pixel");
        }
        @Override public void corner(float x,float y,boolean tee){order.append(tee?'T':'L');}
        @Override public void world(int type,float[] xyz,int offset){
            check(xyz[offset]==type,"Mauvaise association");
            order.append(type);
        }
    }
    private static GroundFlow.Frame frame(long t){
        return new GroundFlow.Frame(128,192,null,VIEW,CROP,1,t,new Vec2(0,0));
    }
    private static SceneWorker.Detection detection(long t,int count){
        var segments=new java.util.ArrayList<SceneEdges.Segment>();
        for(int i=0;i<count;i++)segments.add(new SceneEdges.Segment(31.5,47.5,95.5,62+i*15,.8));
        return new SceneWorker.Detection(t,segments,List.of(
            new SceneJunctions.Corner(31.5,47.5,0,1,false),
            new SceneJunctions.Corner(44,59,1,0,true)),null,3,0,0);
    }
    private static void draw(SceneLayers layers,float[] view,int stream,long t,String expected){
        Paint p=new Paint();
        layers.draw(p,view,PROJECTION,t,stream);
        check(p.order.toString().equals(expected),p.order+" au lieu de "+expected);
        check(layers.observed+layers.known+layers.corners==expected.length(),"Compteurs du statut");
    }
    private static void overlays(){
        LiteGeometry.projection(CROP,PROJECTION,.04f,30);
        var layers=new SceneLayers();
        float[] xyz=new float[24];xyz[0]=1;xyz[12]=2;xyz[18]=3;
        layers.store(frame(T),detection(T,4),STREAM,new int[]{1,0,2,3},xyz);
        draw(layers,VIEW,STREAM,T,"ssss123LT");
        check(!layers.preview(new SceneWorker.Preview(frame(T),detection(T,4)),STREAM),
            "Doublon d'observation");
        draw(layers,VIEW,STREAM,T+315*MS,"ssss123LT");
        draw(layers,VIEW,STREAM,T+316*MS,"123");
        draw(layers,VIEW,STREAM,T+451*MS,"");
        long next=T+200*MS;
        check(layers.preview(new SceneWorker.Preview(frame(next),detection(next,2)),STREAM),"Nouvelle image");
        draw(layers,VIEW,STREAM,next,"ss123LT");
        check(layers.previewTime==next&&layers.observed==2&&layers.known==3,"Double comptage de l'aperçu");
        float[] turned=VIEW.clone();turned[0]=-1;turned[10]=-1;
        draw(layers,turned,STREAM,next,"123");
        draw(layers,VIEW,STREAM,T+470*MS,"ssLT");
        draw(layers,VIEW,STREAM+1,next,"");
        layers.clear();
        draw(layers,VIEW,STREAM,next,"");
    }
    public static void main(String[] args){
        filters();overlays();
        System.out.println("PASS Tracés Lite, filtres, légendes, cadran et coexistence 2D/3D");
    }
}
