package fr.arpet.core;

/** GPS is coarse context only; it must never move the local AR companion. */
public record GeoFix(double latitude, double longitude, double accuracyMetres, long elapsedMillis) {
    public GeoFix {
        if (!Double.isFinite(latitude) || !Double.isFinite(longitude) || Math.abs(latitude)>90
                || Math.abs(longitude)>180 || !Double.isFinite(accuracyMetres) || accuracyMetres<0
                || elapsedMillis<0) throw new IllegalArgumentException("Invalid fix");
    }
    public boolean usable(long nowMillis, long maxAgeMillis, double maxAccuracy) {
        return nowMillis >= elapsedMillis && nowMillis-elapsedMillis <= maxAgeMillis
                && accuracyMetres <= maxAccuracy;
    }
    /** Do not stringify coordinates in logs. */
    @Override public String toString() { return "GeoFix[accuracyMetres="+accuracyMetres+"]"; }
}
