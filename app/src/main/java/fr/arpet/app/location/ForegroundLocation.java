package fr.arpet.app.location;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import fr.arpet.core.GeoFix;

/** Best-effort GPS context; never persisted, transmitted or used as a metre-precise AR pose. */
public final class ForegroundLocation implements LocationListener {
    private final Context context;
    private final LocationManager manager;
    private volatile GeoFix latest;
    private boolean active;
    public ForegroundLocation(Context context) {
        this.context=context; manager=(LocationManager)context.getSystemService(Context.LOCATION_SERVICE);
    }
    public void start() {
        if(active || manager==null) return;
        boolean fine=context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
        boolean coarse=context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
        if(!fine&&!coarse) return;
        active=true;
        if(fine) subscribe(LocationManager.GPS_PROVIDER);
        subscribe(LocationManager.NETWORK_PROVIDER);
    }
    private void subscribe(String provider) {
        try {
            if(manager.getAllProviders().contains(provider))
                manager.requestLocationUpdates(provider,1000L,0.5f,this,Looper.getMainLooper());
        } catch(SecurityException|IllegalArgumentException ignored) { /* unavailable, AR can still work locally */ }
    }
    public void stop() {
        active=false; latest=null;
        if(manager!=null) {
            try {manager.removeUpdates(this);} catch(SecurityException ignored) {}
        }
    }
    @Override public void onLocationChanged(Location location) {
        if(!active || location==null || !location.hasAccuracy()) return;
        GeoFix candidate;
        try {
            candidate=new GeoFix(location.getLatitude(),location.getLongitude(),location.getAccuracy(),
                location.getElapsedRealtimeNanos()/1_000_000L);
        } catch(IllegalArgumentException e){return;}
        GeoFix old=latest;
        if(old==null || (candidate.elapsedMillis()>=old.elapsedMillis() &&
            (candidate.accuracyMetres()<=old.accuracyMetres() ||
                candidate.elapsedMillis()-old.elapsedMillis()>5000))) latest=candidate;
    }
    public GeoFix latest() {return latest;}
    @Override public void onProviderEnabled(String provider) {}
    @Override public void onProviderDisabled(String provider) {}
    @Override public void onStatusChanged(String provider,int status,Bundle extras) {}
}
