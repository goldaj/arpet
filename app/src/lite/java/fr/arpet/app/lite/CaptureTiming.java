package fr.arpet.app.lite;

/** Map each *distinct* producer frame once. Unknown Camera2 clocks only give us
 * elapsed intervals. The minimum transport offset is an estimate, never a proof
 * that accelerometer and camera timestamps share an origin. */
final class CaptureTiming {
    static final long MAX_IMAGE_AGE = 300_000_000L;
    static final long MAX_ORIENTATION_GAP = 80_000_000L;
    private long offset = Long.MAX_VALUE, previous = -1;
    private long stamp, mapped = -1;
    void reset(){ previous = mapped = -1; offset = Long.MAX_VALUE; stamp = 0; }

    long capture(long producer, long received, boolean realtime) {
        return capture(producer,received,realtime,0);
    }
    long capture(long producer,long received,boolean realtime,long midpointOffset){
        if (producer <= 0 || received <= 0) return -1;
        if (producer == stamp) return mapped;
        if (producer < stamp) return -1;
        stamp = producer;
        long estimate = producer;
        if (!realtime) {
            offset = Math.min(offset, received - producer);
            estimate += offset;
        }
        // Some live producers timestamp the upcoming presentation a fraction
        // of a frame ahead. Never use a future sensor sample or make duplicates
        // young again. A larger clock mismatch remains a hard rejection.
        if (realtime && estimate > received && estimate - received <= 33_000_000L)
            estimate = received;
        if (estimate > received || received - estimate > MAX_IMAGE_AGE)
            return mapped = -1;
        // Keep the rejection above based on raw producer age. A long exposure
        // must never turn a stale preview into a fresh placement opportunity.
        if(realtime&&midpointOffset>0&&midpointOffset<=125_000_000L)
            estimate+=Math.min(midpointOffset,received-estimate);
        if(estimate<=previous)return mapped=-1;
        previous = estimate;
        return mapped = estimate;
    }

    /** Normalized linear interpolation of a short arc, followed by Gram-Schmidt.
     * Input and output are device-to-world matrices in row-major order. */
    static float[] interpolate(float[] a, float[] b, double t) {
        if (t <= 0) return a;
        if (t >= 1) return b;
        float[] r = new float[9];
        for (int i=0; i<6; i++) r[i]=(float)(a[i]+t*(b[i]-a[i]));
        if (!normalize(r,0)) return null;
        double dot = r[0]*r[3]+r[1]*r[4]+r[2]*r[5];
        for (int i=0; i<3; i++) r[i+3]-=(float)(dot*r[i]);
        if (!normalize(r,3)) return null;
        r[6]=r[1]*r[5]-r[2]*r[4];
        r[7]=r[2]*r[3]-r[0]*r[5];
        r[8]=r[0]*r[4]-r[1]*r[3];
        return r;
    }
    private static boolean normalize(float[] r,int i) {
        double n=Math.sqrt(r[i]*r[i]+r[i+1]*r[i+1]+r[i+2]*r[i+2]);
        if (!(n>.5)) return false;
        for(int j=i;j<i+3;j++) r[j]/=(float)n;
        return true;
    }
}
