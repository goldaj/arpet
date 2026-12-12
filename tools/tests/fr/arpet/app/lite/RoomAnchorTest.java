package fr.arpet.app.lite;

/** Regression limits for the generated fixtures, not a physical acceptance claim. */
public final class RoomAnchorTest {
    private static void verify(int route,int scene,double maxRms,double maxContact,double maxScale)throws Exception{
        var sample=RoomReplay.run(true,true,route,scene,false);
        if(!(sample.rms()<maxRms&&sample.p95()<maxContact&&sample.scale()<maxScale&&
                sample.direct()>=330&&sample.solved()>52&&sample.pattern()>=6))
            throw new AssertionError("Suivi du parquet "+route+"/"+scene+" "+sample);
    }
    public static void main(String[] args)throws Exception{
        verify(0,2,.055,65,.09);  // few details along the seams
        verify(0,3,.055,52,.13);  // partial occlusion + three blank frames
        verify(1,0,.065,55,.09);  // full orbit, downward and upward motion
    }
}
