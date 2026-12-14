package fr.arpet.app.lite;

import fr.arpet.core.Ground;
import fr.arpet.core.PetTuning;
import fr.arpet.core.RoamRange;
import fr.arpet.core.Vec2;

/** Initial Libre placement and explicit Replacer only. An instruction to tilt
 * is not a request to change the viewer pose, the world or the chosen radius. */
final class FreeFraming {
    enum Reason { CENTRE, RING, LOWER, WAIT, DOWN, UP, ROLL, PANEL, CLEAR, BLOCKED }
    record Aim(Vec2 point,Reason reason,int degrees){
        String message(){
            return switch(reason){
                case DOWN -> "Incline de "+degrees+"° vers le sol";
                case UP -> "Relève l’objectif de "+degrees+"°";
                case ROLL -> "Redresse le téléphone en portrait";
                case WAIT -> "Attends une image récente";
                case PANEL -> "Réduis les panneaux pour dégager la vue";
                case BLOCKED -> "Vise un autre appui · passage occupé";
                default -> "Vise une zone dégagée du sol";
            };
        }
        int arrow(){return reason==Reason.DOWN?1:reason==Reason.UP?-1:0;}
    }
    static final Aim WAIT=new Aim(null,Reason.WAIT,0);
    static final Aim BLOCKED=new Aim(null,Reason.BLOCKED,0);
    private static final double R=PetTuning.DIAMETER*.5;
    private FreeFraming(){}

    /** Test the sphere against the four perspective planes and leave room
     * for the contact. No clipping against a fictitious centre rectangle. */
    private static boolean fits(PlacementView image,Vec2 point,double top,double bottom,
                                PetTouch.Area area,int height){
        var m=image.view();
        double z=-(m[2]*point.x()+m[10]*point.z()+m[14]);
        double x=m[0]*point.x()+m[8]*point.z()+m[12];
        double y=m[1]*point.x()+m[9]*point.z()+m[13];
        double side=image.crop().tanX()*.95;
        double high=image.crop().tanY()*(1-2*top),low=image.crop().tanY()*(2*bottom-1);
        if(!(z>.04&&Math.abs(x)<=side*z&&y+low*z>=0&&high*z-y>=0))return false;
        z-=m[6]*R;x+=m[4]*R;y+=m[5]*R;
        if(!(z>R+.04&&side*z-Math.abs(x)>=R*Math.hypot(1,side)
            &&high*z-y>=R*Math.hypot(1,high)&&low*z+y>=R*Math.hypot(1,low)))return false;
        if(area==null||area.right()<=area.left()||area.lower()<=area.upper())return true;
        // The user can move the diagnostic map to either side. Require the
        // full sphere to lie beyond at least one of its four borders.
        double l=image.crop().tanX()*(2.*area.left()/area.width()-1);
        double r=image.crop().tanX()*(2.*area.right()/area.width()-1);
        double u=image.crop().tanY()*(1-2.*area.upper()/height);
        double b=image.crop().tanY()*(1-2.*area.lower()/height);
        return l*z-x>=R*Math.hypot(1,l)||x-r*z>=R*Math.hypot(1,r)
            ||y-u*z>=R*Math.hypot(1,u)||b*z-y>=R*Math.hypot(1,b);
    }

    static Aim choose(PlacementView image,Vec2 owner,long now,int stream,double initial,double maximum,
                      PetTouch.Area area,int width,int height){
        if(image==null||owner==null||!image.current(now,stream))return WAIT;
        boolean measured=area!=null&&area.width()==width&&width>0&&height>0;
        if(!measured)area=null;
        double top=measured?Math.max(.02,area.top()/(double)height+.012):.16;
        double bottom=measured?Math.min(.98,area.bottom()/(double)height-.012):.78;
        if(top>=bottom)return new Aim(null,Reason.PANEL,0);
        var original=image.initialFreeHit(owner,now,stream,initial);
        var v=image.view();
        var hit=LiteGeometry.groundHit(v,image.camera(),image.height());
        if(original!=null&&fits(image,original,top-.010,bottom+.010,area,height))
            return new Aim(original,original.equals(hit)?Reason.CENTRE:Reason.RING,0);
        // Aiming near the horizon can still give us a valid ground ray in
        // the lower part of the preview. Require an actual intersection.
        if(hit==null&&v[5]>.45&&Math.abs(v[4])<=.45)
            hit=LiteGeometry.groundHit(v,image.crop(),image.camera(),image.height(),.5,bottom);
        boolean mapConflict=false;
        if(hit!=null&&hit.distance(owner)>.05){
            // Use the nearest visible point towards the aim. On a wider
            // radius this may be beyond the usual 1.65 m. Never widen it here.
            var direction=hit.minus(owner).unit();
            double far=maximum-.005;
            for(double d=initial-.005;d<=far+.00001;d=Math.min(far,d+.15)){
                var candidate=owner.plus(direction.times(d));
                if(fits(image,candidate,top,bottom,area,height))return new Aim(candidate,Reason.LOWER,0);
                if(area!=null&&area.right()>area.left()&&fits(image,candidate,top,bottom,null,height)){
                    mapConflict=true;
                    double sign=area.left()+area.right()<width?1:-1;
                    for(int i=1;i<=4;i++){
                        double yaw=Math.toRadians(4*i)*sign;
                        double s=Math.sin(yaw),c=Math.cos(yaw);
                        var alt=owner.plus(new Vec2(direction.x()*c-direction.z()*s,
                            direction.x()*s+direction.z()*c).times(d));
                        if(fits(image,alt,top,bottom,area,height))return new Aim(alt,Reason.LOWER,0);
                    }
                }
                if(d>=far)break;
            }
        }
        if(mapConflict||bottom<.61||top>.43)return new Aim(null,Reason.PANEL,0);
        if(v[5]<-.01||Math.abs(v[4])>.45)return new Aim(null,Reason.ROLL,0);
        // Suggested optical axis through the nominal body centre. Include
        // the lower viewport limit so the feet clear the actual controls.
        double pitch=Math.asin(Math.max(-1,Math.min(1,v[6])));
        double range=Math.min(maximum,Math.max(initial,2.1));
        double lower=Math.atan2(image.height(),range)-Math.atan((2*bottom-1)*image.crop().tanY());
        double target=Math.atan2(image.height()-R,range);
        double delta=Math.toDegrees((pitch<lower?Math.min(target,lower+Math.toRadians(7)):target)-pitch);
        if(!Double.isFinite(delta)||Math.abs(delta)<3)return new Aim(null,Reason.CLEAR,0);
        int step=Math.max(5,5*(int)Math.round(Math.abs(delta)/5));
        return new Aim(null,delta>0?Reason.DOWN:Reason.UP,step);
    }

    /** Prefer a nearby, visible, measured landing to an obstructed ray.
     * Only for automatic Libre framing. Never alters a user's fixed tap. */
    static Aim refine(Aim first,PlacementView image,Vec2 owner,double maximum,
                      PetTouch.Area area,int width,int height,RoomMap map){
        if(first.point()==null||image==null||owner==null||map==null)return first;
        Vec2 p=first.point(),delta=p.minus(owner);
        boolean available=map.canOccupy(p);
        if(available&&map.terrain.model().cloud().isEmpty())return first;
        double best=available?map.landing(p)+.085:-1;
        Vec2 chosen=p;
        if(best>.94)return first;
        if(area!=null&&(area.width()!=width||width<=0||height<=0))area=null;
        double top=area==null?.16:Math.max(.02,area.top()/(double)height+.012);
        double bottom=area==null?.78:Math.min(.98,area.bottom()/(double)height-.012);
        double radius=delta.length();
        for(int i=-2;i<=2;i++){
            double yaw=i*.105,cos=Math.cos(yaw),sin=Math.sin(yaw);
            var axis=new Vec2(delta.x()*cos-delta.z()*sin,delta.x()*sin+delta.z()*cos).unit();
            for(int j=-1;j<=1;j++){
                if(i==0&&j==0)continue;
                double r=radius+.21*j;
                if(r<PetTuning.PREFERRED_MIN||r>maximum)continue;
                Vec2 q=owner.plus(axis.times(r));
                if(!fits(image,q,top,bottom,area,height)||!map.canOccupy(q))continue;
                double score=map.landing(q)-.24*q.distance(p);
                if(score>best){best=score;chosen=q;}
            }
        }
        return chosen==p?first:new Aim(chosen,Reason.LOWER,0);
    }

    /** A framing suggestion only. Never change the setting or place Moka
     * in a different ring without the user's choice. */
    static double suggest(PlacementView image,Vec2 owner,long now,int stream,double current,
                          PetTouch.Area area,int width,int height,Ground ground){
        if(image==null||owner==null||!image.current(now,stream)||ground==null)return 0;
        for(double r=(Math.floor(2*current)+1)*.5;r<=4.5;r+=.5){
            var range=new RoamRange(r);
            var aim=choose(image,owner,now,stream,range.initial(),range.framed(),area,width,height);
            if(aim.point()!=null&&ground.canOccupy(aim.point()))return r;
        }
        return 0;
    }
}
