package fr.arpet.app.lite;
import fr.arpet.core.PetPose;
import fr.arpet.core.PetTuning;
import fr.arpet.core.Together;
import fr.arpet.core.Vec2;

/** The projected interaction belongs to a displayed scene, just like a
 * placement. All coordinates are local to the camera view in pixels. */
record PetTouch(long time,int stream,float cx,float cy,float rx,float ry,
                Together.Action mood,float phase,int caught,int target,boolean playing,
                boolean ready,float starX,float starY,float starRadius) {
    static PetTouch project(long time,int stream,int width,int height,float[] view,float[] projection,
                            Vec2 pet,float centreY,PetPose body,Together together){
        if(pet==null||width<=0||height<=0)return null;
        double x=pet.x(),z=pet.z();
        double depth=-(view[2]*x+view[6]*centreY+view[10]*z+view[14]);
        if(!(depth>.04))return null;
        double u=(view[0]*x+view[4]*centreY+view[8]*z+view[12])/depth;
        double v=(view[1]*x+view[5]*centreY+view[9]*z+view[13])/depth;
        float cx=(float)(.5*width*(1+u*projection[0])),cy=(float)(.5*height*(1-v*projection[5]));
        double r=PetTuning.DIAMETER*.5;
        float rx=(float)(width*.5*projection[0]*r*body.horizontalScale()/depth);
        float ry=(float)(height*.5*projection[5]*r*body.verticalScale()/depth);
        if(cx+rx<0||cx-rx>width||cy+ry<0||cy-ry>height)return null;
        // The glints are game hints, tethered to the companion. Stay reachable
        // at a screen edge and as the user approaches the 48 cm sphere.
        double t=together.age();
        float radius=Math.min(.061f*width,.046f*height);
        int n=together.caught();
        double side=n==0?-.92:n==1?1.03:-.16;
        double up=n==0?-.69:n==1?-.30:-1.19;
        float px=(float)(cx+side*rx+radius*.42*Math.sin(t*2.7));
        float py=(float)(cy+up*ry+radius*.55*Math.cos(t*2.1));
        px=Math.max(1.45f*radius,Math.min(width-1.45f*radius,px));
        py=Math.max(height*.255f,Math.min(height*.71f,py));
        return new PetTouch(time,stream,cx,cy,rx,ry,together.action(),(float)together.phase(),
            n,together.target(),together.playing(),together.ready(),px,py,radius);
    }
    // The entire map View consumes taps, including its transparent corners.
    // Use the actual layout bounds, in surface coordinates, on small screens
    // and when accessibility text sizes increase the height of the legend.
    record Area(int width,int top,int bottom,int left,int upper,int right,int lower){}
    PetTouch confine(Area area){
        if(!playing||area==null)return this;
        float margin=1.4f*starRadius;
        float py=Math.max(area.top+margin,Math.min(area.bottom-margin,starY)),px=starX;
        if(area.bottom-area.top<2*margin)py=(area.top+area.bottom)*.5f;
        if(area.right>area.left&&py+margin>area.upper&&py-margin<area.lower&&
                px+margin>area.left&&px-margin<area.right){
            // Move away from the side holding the dial, preserving the
            // left-to-right order of the first and second targets.
            if(area.left+area.right<area.width)px=Math.min(area.width-margin,area.right+margin);
            else px=Math.max(margin,area.left-margin);
        }
        if(px==starX&&py==starY)return this;
        return new PetTouch(time,stream,cx,cy,rx,ry,mood,phase,caught,target,true,ready,px,py,starRadius);
    }
    boolean hitPet(float x,float y,float minimum){
        double u=(x-cx)/Math.max(minimum,rx*1.08),v=(y-cy)/Math.max(minimum,ry*1.09);
        return u*u+v*v<=1;
    }
    boolean hitStar(float x,float y,float minimum){
        return ready&&Math.hypot(x-starX,y-starY)<=Math.max(minimum,starRadius*1.38);
    }
    private boolean selectable(long now,int stream){
        return playing&&ready&&actionable(now,stream);
    }
    static PetTouch pickStar(PetTouch pressed,PetTouch current,long now,int stream,
                             float x,float y,float endX,float endY,float minimum){
        if(pressed!=null&&pressed.selectable(now,stream)&&pressed.hitStar(x,y,minimum))return pressed;
        if(pressed!=null&&pressed.playing&&current!=null&&pressed.target!=current.target)return null;
        return current!=null&&current.selectable(now,stream)
            &&(current.hitStar(x,y,minimum)||current.hitStar(endX,endY,minimum))?current:null;
    }
    boolean current(long now,int stream){
        return this.stream==stream&&time>0&&now>=time&&now-time<=CaptureTiming.MAX_IMAGE_AGE;
    }
    boolean actionable(long now,int stream){
        // A star or a non-spatial control targets the last drawn pet.
        // Direct fur touches and walking targets use a stricter clock.
        return this.stream==stream&&time>0&&now>=time&&now-time<=720_000_000L;
    }
}
