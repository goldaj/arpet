package fr.arpet.app.lite;

/** Regression limits for the generated fixtures, not a physical acceptance claim. */
public final class RoomAnchorTest {
    private static void verify(int route,int scene,double maxRms,double maxContact,double maxPeak,double maxScale)throws Exception{
        var sample=RoomReplay.run(true,true,route,scene,false);
        if(!(sample.rms()<maxRms&&sample.p95()<maxContact&&sample.peakPx()<maxPeak&&sample.scale()<maxScale&&
                sample.direct()>=330&&sample.solved()>52&&(scene==8?sample.pattern()==0:sample.pattern()>=6)))
            throw new AssertionError("Suivi du sol "+route+"/"+scene+" "+sample);
    }
    public static void main(String[] args)throws Exception{
        verify(0,2,.040,29,60,.065);  // few details along the seams
        verify(0,3,.055,35,76,.13);   // partial occlusion + three blank frames
        verify(1,0,.055,26,54,.08);   // full orbit, downward and upward motion
        verify(1,2,.048,30,65,.06);   // wrong local registration three boards away
        verify(3,2,.072,63,92,.09);   // opposite orbit, ambiguous protected reference
        verify(1,8,.055,26,54,.08);   // orbit without any seams
        try(var assist=new RoomAssist()){
            RoomReplay.run(true,true,1,3,false,1,false,assist);
            assist.report();
            assist.verify();
        }
    }
}
