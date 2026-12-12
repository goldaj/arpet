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

/** Best-effort location context. Registration and callbacks live on the UI looper.
 * Only the latest immutable fix is read across threads. */
public final class ForegroundLocation implements LocationListener {
    public enum State { STOPPED, DENIED, UNAVAILABLE, DISABLED, WAITING, AVAILABLE }
    private final Context context;
    private final LocationManager manager;
    private volatile GeoFix latest;
    private boolean gps, network;
    private State state = State.STOPPED;

    public ForegroundLocation(Context context) {
        this.context=context;
        manager=(LocationManager)context.getSystemService(Context.LOCATION_SERVICE);
    }

    public void start() {
        boolean fine=context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
        boolean coarse=context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
        if(!fine&&!coarse) {
            stop();
            state=State.DENIED;
            return;
        }
        if(!fine && gps) stop();
        if(fine && !gps) gps=subscribe(LocationManager.GPS_PROVIDER);
        if(!network) network=subscribe(LocationManager.NETWORK_PROVIDER);
        refresh();
    }
    private boolean subscribe(String provider) {
        if(manager==null)return false;
        try {
            if(!manager.getAllProviders().contains(provider)) return false;
            manager.requestLocationUpdates(provider,1000L,0.5f,this,Looper.getMainLooper());
            return true;
        } catch(SecurityException|IllegalArgumentException ignored) {
            return false;
        }
    }
    private void refresh() {
        if(!gps&&!network) { state=State.UNAVAILABLE;return; }
        try {
            boolean g=gps&&manager.isProviderEnabled(LocationManager.GPS_PROVIDER);
            boolean n=network&&manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
            GeoFix current=latest;
            if(current!=null && (current.source()==GeoFix.Source.GPS ? !g : !n)) latest=null;
            state=!g&&!n ? State.DISABLED : latest==null ? State.WAITING : State.AVAILABLE;
        } catch(SecurityException|IllegalArgumentException ignored) {
            latest=null;
            state=State.UNAVAILABLE;
        }
    }
    public void stop() {
        state=State.STOPPED;
        gps=network=false;
        latest=null;
        if(manager!=null) {
            try {manager.removeUpdates(this);} catch(SecurityException ignored) {}
        }
    }
    @Override public void onLocationChanged(Location location) {
        if(location==null || !location.hasAccuracy()) return;
        GeoFix.Source source;
        if(gps && LocationManager.GPS_PROVIDER.equals(location.getProvider())) source=GeoFix.Source.GPS;
        else if(network && LocationManager.NETWORK_PROVIDER.equals(location.getProvider())) source=GeoFix.Source.NETWORK;
        else return;
        try {
            GeoFix candidate=new GeoFix(location.getLatitude(),location.getLongitude(),location.getAccuracy(),
                location.getElapsedRealtimeNanos()/1_000_000L,source);
            if(candidate.supersedes(latest))latest=candidate;
        } catch(IllegalArgumentException ignored) {return;}
        refresh();
    }
    public State state() {return state;}
    public GeoFix latest() {return latest;}
    @Override public void onProviderEnabled(String provider) {if(gps||network)refresh();}
    @Override public void onProviderDisabled(String provider) {if(gps||network)refresh();}
    @Override public void onStatusChanged(String provider,int status,Bundle extras) {}
}
