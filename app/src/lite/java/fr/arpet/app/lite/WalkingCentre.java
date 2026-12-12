package fr.arpet.app.lite;

import fr.arpet.core.Vec2;

/** Estimate the pedestrian separately from the lens. Hand movements affect
 * projection immediately, but a small reach is not a request to retreat. */
final class WalkingCentre {
    private Vec2 centre;
    private long previous=-1,walkingUntil;
    private int steps;
    void reset(){centre=null;previous=-1;walkingUntil=0;steps=0;}
    Vec2 update(Vec2 camera,int count,long now){
        if(centre==null){centre=camera;previous=now;steps=count;}
        double dt=Math.max(0,Math.min(.08,(now-previous)*1e-9));
        previous=now;
        if(count>steps)walkingUntil=now+800_000_000L;
        steps=count;
        boolean walking=now<walkingUntil;
        Vec2 d=camera.minus(centre);
        double n=d.length();
        // Continuous vision-only translation must also work without a pedometer.
        double reach=walking?.025:.20;
        if(n>reach){
            double amount=Math.min(dt*(walking?2.3:1.75),(n-reach)*(1-Math.exp(-dt*(walking?16:10))));
            centre=centre.plus(d.times(amount/n));
        }
        return centre;
    }
}
