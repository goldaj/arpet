package fr.arpet.app.lite;

import fr.arpet.app.lite.DepthSweep.View;
import java.util.Arrays;

/** Conservative visibility for an upright surface with too little texture
 * to fit a point cloud. Test the same region on both a vertical support and
 * the floor in independent images. A hypothesis can only affect the depth
 * test. It is never a measured point, obstacle, pose or navigation target.
 * One worker owns the scratch buffers. No image is kept after extend(). */
final class ParallaxBound {
    private int[] baseColours=new int[0];
    // Only use the bottom strip as a veto in a very smooth image. A bright
    // background above a cabinet can otherwise look like a nearer surface.
    private int floorTone(GroundFlow.Frame f) {
        int w=f.width(),count=w*2;
        if(baseColours.length!=count)baseColours=new int[count];
        int texture=0;
        for(int y=0;y<f.height();y+=4)for(int x=0;x<w;x+=4){
            int a=f.at(x,y);
            if(Math.abs(f.at(x+3,y)-a)+Math.abs(f.at(x,y+3)-a)>22)texture++;
            if(texture*80>w*f.height())return -1;
        }
        int i=0;
        for(int y=1;y<17;y+=2)for(int x=1;x<w;x+=4)baseColours[i++]=f.at(x,y);
        Arrays.sort(baseColours);
        if(baseColours[count*4/5]-baseColours[count/5]>32)return -1;
        return baseColours[count/2];
    }

    private static final class Eye {
        final RayTransfer map;
        final View other;
        Eye(View now,View other){this.other=other;map=new RayTransfer(now.camera(),other.camera());}
        int sample(int x,int y,double range){
            int w=other.image().width(),h=other.image().height();
            double a=map.depth(x,y,range);
            if(a<.22)return -1;
            int p=(int)Math.round(map.x(x,y,range,a)),q=(int)Math.round(map.y(x,y,range,a));
            if(p<1||p>=w-1||q<1||q>=h-1)return -1;
            if(other.mask()!=null&&SceneObjects.moving(other.mask().label(p,q)))return -1;
            var f=other.image();
            return (f.at(p,q)*4+f.at(p-1,q)+f.at(p+1,q)+f.at(p,q-1)+f.at(p,q+1))/8;
        }
    }
    private double[] horizontal=new double[0],slope=new double[0];
    private int[] light=new int[0],queue=new int[0],base=new int[0];
    private boolean[] used=new boolean[0];
    private static final int GRID=4;
    private int columns,size;
    private double height;

    byte[] extend(View now,View key,View[] checks,int n,byte[] field){
        var f=now.image();var c=now.camera();
        int w=f.width(),h=f.height();
        columns=w/GRID;int cells=columns*(h/GRID);
        height=c.centre().y();
        if(n<1||w<16||h<20||c.up().y()<.35||Math.abs(c.right().y())>.31||w%GRID!=0||h%GRID!=0||height<.30||height>2.25)return field;
        if(light.length!=cells||base.length!=columns){
            horizontal=new double[cells];slope=new double[cells];
            light=new int[cells];base=new int[columns];queue=new int[cells];used=new boolean[cells];
        }
        int tone=floorTone(f);
        var eyes=new Eye[n+1];
        eyes[0]=new Eye(now,key);
        for(int i=1;i<eyes.length;i++)eyes[i]=new Eye(now,checks[i-1]);
        if(tone>=0&&field!=null){
            for(int i=0;i<field.length;i++)if(field[i]!=0&&Math.abs((f.grey()[i]&255)-tone)<70)field[i]=0;
        }
        prepare(now);
        for(int root=0;root<cells;root++){
            if(used[root])continue;
            double foot=region(root,tone);
            if(foot==0)continue;
            Contact evidence=contact(now,eyes,tone);
            if(evidence==Contact.NONE)continue;
            boolean strong=evidence==Contact.STRONG;
            // A visible bottom above the floor overestimates the range.
            // Start at the far bound, prefer it to a nearer solution.
            for(int trial=0;trial<4;trial++){
                double range=foot*(1-.095*trial);
                if(!confirmed(eyes,range,strong))continue;
                if(field==null)field=new byte[w*h];
                paint(field,now,eyes,range,strong);
                break;
            }
        }
        if(field==null)return null;
        for(byte d:field)if(d!=0)return field;
        return null;
    }

    private void prepare(View now){
        var f=now.image();var c=now.camera();var mask=now.mask();
        for(int k=0;k<light.length;k++){
            used[k]=false;
            int x=k%columns*GRID+2,y=k/columns*GRID+2;
            if(mask!=null&&SceneObjects.moving(mask.label(x,y))){used[k]=true;continue;}
            int a=f.at(x-1,y-1),b=f.at(x,y-1),d=f.at(x-1,y),e=f.at(x,y);
            int l=light[k]=(a+b+d+e+2)/4;
            if(Math.abs(l-a)+Math.abs(l-b)+Math.abs(l-d)+Math.abs(l-e)>78){used[k]=true;continue;}
            double tx=(x-c.cx())/c.fx(),ty=(y-c.cy())/c.fy();
            double sy=c.forward().y()+c.right().y()*tx+c.up().y()*ty;
            slope[k]=sy;horizontal[k]=Math.sqrt(Math.max(0,1+tx*tx+ty*ty-sy*sy));
            if(horizontal[k]<.12||height+3.4*slope[k]>.95)used[k]=true;
        }
    }

    // Four-connected regions on a 4 x 4 grid. The seed threshold prevents
    // gradual intensity changes from connecting two different materials.
    private double region(int root,int tone){
        size=1;
        queue[0]=root;
        used[root]=true;
        double foot=20;
        for(int j=0;j<size;j++){
            int k=queue[j];
            if(slope[k]<-.08)foot=Math.min(foot,-height*horizontal[k]/slope[k]);
            for(int d=0;d<4;d++){
                if(d==0&&k%columns==0||d==1&&k%columns==columns-1)continue;
                int i=k+(d==0?-1:d==1?1:d==2?-columns:columns);
                if(i<0||i>=light.length||used[i]||Math.abs(light[root]-light[i])>26||Math.abs(light[k]-light[i])>16)continue;
                queue[size++]=i;
                used[i]=true;
            }
        }
        if(foot<.28||foot>3.1||size<12||size>light.length*(tone>=0 ? .76 : .47))return 0;

        Arrays.fill(base,-1);
        for(int j=0;j<size;j++){
            int k=queue[j],i=k%columns;
            if(base[i]<0||k<base[i])base[i]=k;
        }
        return foot;
    }

    private enum Contact { NONE, POSSIBLE, STRONG }
    private Contact contact(View now,Eye[] eyes,int tone){
        var f=now.image();var c=now.camera();
        int solid=0,cols=0,trim=0;
        for(int i=0;i<columns;i++)if(base[i]>=0){
            int k=base[i];cols++;
            if(k<columns)continue;
            int x=i*GRID+2,y=k/columns*GRID-3;
            int below=(f.at(x-1,y)+f.at(x,y)+f.at(x-1,y+1)+f.at(x,y+1))/4;
            if(Math.abs(below-light[k])>37){
                solid++;
                if(tone>=0&&y>=10&&Math.abs(f.at(x,y-10)-tone)<40)trim++;
            }
        }
        if(solid<Math.max(3,cols*.45))return Contact.NONE;
        if(tone<0)return Contact.POSSIBLE;
        // A pale surface can match the floor. Require a contrasting plinth
        // and the return of the floor below it before crossing that veto.
        boolean similarFloor=Math.abs(light[queue[0]]-tone)<70;
        if(similarFloor&&trim<Math.max(3,cols*.34))return Contact.NONE;
        int aligned=0,seen=0;
        for(var eye:eyes){
            int usable=0,similar=0;
            for(int u=0;u<columns;u++){
                int k=base[u];
                if(k<columns||slope[k]>-.15)continue;
                int x=u*GRID+2,y=k/columns*GRID;
                int below=(f.at(x-1,y-3)+f.at(x,y-3)+f.at(x-1,y-2)+f.at(x,y-2))/4;
                if(Math.abs(below-light[k])<38)continue;
                double z=-height/slope[k];
                int a=eye.sample(x,y+3,z);
                int b=eye.sample(x,y-3,-height/(slope[k]-5*c.up().y()/c.fy()));
                if(a<0||b<0)continue;
                usable++;
                if(Math.abs(a-light[k])<25&&Math.abs(b-below)<30)similar++;
            }
            if(usable<3)continue;
            seen++;
            if(similar>=Math.max(3,usable*.48))aligned++;
        }
        if(similarFloor&&(aligned<2||aligned*2<seen))return Contact.NONE;
        if(aligned<Math.max(1,seen*.35))return Contact.NONE;
        return aligned>=2&&aligned*2>=seen&&solid>=cols*.73?Contact.STRONG:Contact.POSSIBLE;
    }

    // Project every tile twice. A rug stays consistent with the floor.
    // An upright patch must win against that alternative in two views.
    private boolean confirmed(Eye[] eyes,double foot,boolean strong){
        int agree=0,witnesses=0,opposed=0;
        for(var eye:eyes){
            int checked=0,positive=0,negative=0,like=0;
            for(int j=0;j<size;j++){
                int k=queue[j];
                double z=foot/horizontal[k];
                if(height+z*slope[k]<.115)continue;
                int x=k%columns*GRID+2,y=k/columns*GRID+2;
                double ground=slope[k]<-.07?Math.min(4.5,-height/slope[k]):4.5;
                int u=eye.sample(x,y,z),v=eye.sample(x,y,ground);
                if(u<0||v<0)continue;
                checked++;
                int a=Math.abs(u-light[k]),b=Math.abs(v-light[k]);
                if(a<21)like++;
                if(a<20&&b>29&&b-a>22)positive++;
                if(b<20&&a>29&&a-b>22)negative++;
            }
            if(checked<5||checked<size*.06)continue;
            if(like>=.66*checked&&positive>=Math.max(2,checked*(strong ? .015 : .075))&&positive>negative*2+1){
                agree++;witnesses+=positive;
            }
            if(negative>=5&&negative>positive*2)opposed++;
        }
        return agree>=2&&opposed==0&&witnesses>=(strong?4:7);
    }

    // The local contact and the regional estimate are both uncertain.
    // Keep an extra depth margin. Do not overwrite any stronger stereo.
    private void paint(byte[] field,View now,Eye[] eyes,double foot,boolean strong){
        var f=now.image();var mask=now.mask();int w=f.width();
        for(int j=0;j<size;j++){
            int k=queue[j],a=k%columns*GRID,b=k/columns*GRID;
            int bottom=base[k%columns];
            double end=slope[bottom]<-.07?-height*horizontal[bottom]/slope[bottom]:5;
            double z=Math.min(end,foot*1.12)/horizontal[k];
            double far=z+.135+.115*z;
            if(far>=3.3||height+z*slope[k]<.09)continue;
            double ground=slope[k]<-.07?Math.min(4.5,-height/slope[k]):4.5;
            int closer=0,floor=0,likely=0;
            for(var eye:eyes){
                int u=eye.sample(a+2,b+2,z),v=eye.sample(a+2,b+2,ground);
                if(u<0)continue;
                int l=Math.abs(light[k]-u);
                if(l<17)likely++;
                if(v<0)continue;
                int m=Math.abs(light[k]-v);
                if(l<21&&m-l>12)closer++;
                if(m<22&&l-m>17)floor++;
            }
            if(likely<1||closer==0&&!(strong&&likely>=2)||floor>0)continue;
            for(int v=b;v<b+GRID;v++)for(int u=a;u<a+GRID;u++){
                if(mask!=null&&SceneObjects.moving(mask.label(u,v)))continue;
                if(Math.abs(light[k]-f.at(u,v))>21)continue;
                if(field[u+v*w]==0)field[u+v*w]=(byte)Math.ceil(far/DepthMatte.STEP);
            }
        }
    }
}
