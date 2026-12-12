package fr.arpet.core;

/** Horizontal centre clearance, tested on the entire segment, not only its endpoint. */
final class PersonalSpace {
    private PersonalSpace(){}
    static double segmentDistance(Vec2 a,Vec2 b,Vec2 owner){
        Vec2 ab=b.minus(a),ao=owner.minus(a);
        double length=ab.x()*ab.x()+ab.z()*ab.z();
        double t=length<1e-12?0:Math.max(0,Math.min(1,(ao.x()*ab.x()+ao.z()*ab.z())/length));
        return a.plus(ab.times(t)).distance(owner);
    }
    static boolean allows(Vec2 a,Vec2 b,Vec2 owner){
        double before=a.distance(owner),after=b.distance(owner);
        if(before<PetTuning.PERSONAL_SPACE){
            // Owner may have moved onto the pet. Permit retreat, never a shortcut through the centre.
            return after>before && segmentDistance(a,b,owner)>=before-1e-8;
        }
        return segmentDistance(a,b,owner)>=PetTuning.PERSONAL_SPACE-1e-8;
    }
    static boolean visible(Vec2 p,Vec2 owner){
        double d=p.distance(owner);
        // The 2 m radius is a navigation target, NEVER a draw distance.
        return d>=PetTuning.OVERLAP_RADIUS-1e-8;
    }
}
