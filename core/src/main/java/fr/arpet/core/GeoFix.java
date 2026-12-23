package fr.arpet.core;

/** GPS is coarse context only; it must never move the local AR companion. */
public record GeoFix(double latitude, double longitude, double accuracyMetres, long elapsedMillis, Source source) {
    public enum Source { GPS, NETWORK, UNKNOWN }
    public GeoFix(double latitude, double longitude, double accuracyMetres, long elapsedMillis) {
        this(latitude,longitude,accuracyMetres,elapsedMillis,Source.UNKNOWN);
    }
    public GeoFix {
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude) || Math.abs(latitude)>90
                || Math.abs(longitude)>180 || !Double.isFinite(accuracyMetres) || accuracyMetres<0
                || elapsedMillis<0 || source==null) throw new IllegalArgumentException("Invalid fix");
    }
    public boolean usable(long nowMillis, long maxAgeMillis, double maxAccuracy) {
        return nowMillis >= elapsedMillis && nowMillis-elapsedMillis <= maxAgeMillis
                && accuracyMetres <= maxAccuracy;
    }
    /** A recent accurate fix wins over an older or much noisier one, regardless of provider. */
    public boolean supersedes(GeoFix old) {
        return old==null || (elapsedMillis>=old.elapsedMillis &&
            (accuracyMetres<=old.accuracyMetres || elapsedMillis-old.elapsedMillis>5000));
    }
    /** Do not stringify coordinates in logs. */
    @Override public String toString() { return "GeoFix[accuracyMetres="+accuracyMetres+"]"; }
}
