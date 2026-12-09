package fr.arpet.app.render;

/** Geometry budgets for the same coat, not separate character models. */
public enum FurQuality {
    LOW("Léger", 16, 24, 1100, 420),
    MEDIUM("Détaillé", 22, 32, 2800, 1100),
    HIGH("Très détaillé", 28, 40, 5600, 2200);

    public static final FurQuality DEFAULT = MEDIUM;
    public final String label;
    final int latitudes, longitudes, undercoat, guardHairs;
    FurQuality(String label,int latitudes,int longitudes,int undercoat,int guardHairs){
        this.label=label;this.latitudes=latitudes;this.longitudes=longitudes;
        this.undercoat=undercoat;this.guardHairs=guardHairs;
    }
}
