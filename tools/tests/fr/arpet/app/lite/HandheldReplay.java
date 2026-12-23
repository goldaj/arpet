package fr.arpet.app.lite;

/** End-to-end regressions with motion blur and time offsets. Kept apart
 * from the short JVM checks to put the extra raster work under --audit. */
public final class HandheldReplay {
    public static void main(String[] args)throws Exception{
        if(!RoomReplay.HAND)throw new AssertionError("Essai à main levée désactivé");
        var rise=RoomOcclusion.measure(101,true,true,true,false,true);
        if(rise.p95()>90||rise.scale()>.095||rise.rms()>.095)
            throw new AssertionError("Remontée avec flou "+rise);
        var orbit=RoomOcclusion.measure(186,true,true,true,false);
        if(orbit.p95()>90||orbit.scale()>.095||orbit.rms()>.095)
            throw new AssertionError("Tour avec premier plan prolongé "+orbit);
    }
}
