package fr.arpet.app.lite;

/** Increase the visibility of weak spatial detail for registration only.
 * The raw camera feed and the independent obstacle flow are unchanged. */
final class FloorContrast {
    private FloorContrast(){}
    private static final int R=6, SIZE=2*R+1, AREA=SIZE*SIZE;

    /** A weak texture varies more over five pixels than over one. Compare
     * symmetric differences to ignore linear illumination gradients. Cap each
     * contribution so a single bright edge cannot qualify a noisy floor. */
    static boolean useful(GroundFlow.Frame frame){
        int near=0,far=0,n=0;
        for(int y=5;y<frame.height()-5;y+=3)for(int x=5;x<frame.width()-5;x+=3){
            int c=2*frame.at(x,y);
            near+=Math.min(16,Math.abs(c-frame.at(x+1,y)-frame.at(x-1,y)))
                +Math.min(16,Math.abs(c-frame.at(x,y+1)-frame.at(x,y-1)));
            far+=Math.min(16,Math.abs(c-frame.at(x+5,y)-frame.at(x-5,y)))
                +Math.min(16,Math.abs(c-frame.at(x,y+5)-frame.at(x,y-5)));
            n+=2;
        }
        return near<6*n&&far>1.3*near;
    }

    /** A noisy, repeated tile can appear unique after amplification. Reject
     * a repeated axis when the original samples agree better one period
     * apart than both adjacent samples and those half a period apart. */
    static boolean periodic(GroundFlow.Frame frame){
        for(int axis=0;axis<2;axis++){
            int dx=1-axis,dy=axis;
            int adjacent=difference(frame,dx,dy);
            for(int period=4;period<=12;period++){
                int shifted=difference(frame,dx*period,dy*period);
                if(shifted<.85*adjacent&&shifted<.65*difference(frame,dx*(period/2),dy*(period/2)))
                    return true;
            }
        }
        return false;
    }

    private static int difference(GroundFlow.Frame frame,int dx,int dy){
        int error=0;
        for(int y=3;y<frame.height()-12;y+=4)for(int x=3;x<frame.width()-12;x+=4){
            // Stagger the samples to avoid measuring the same phase of every tile.
            int i=x-y/4%4,j=y-x/4%4;
            int d=frame.at(i,j)-frame.at(i+dx,j+dy);
            error+=Math.min(256,d*d);
        }
        return error;
    }

    /** Four times the local contrast after light smoothing. A rolling mean
     * removes illumination gradients in linear time with one row of sums.
     * Apply the same transform to the reference and the candidate image. */
    static GroundFlow.Frame enhance(GroundFlow.Frame frame){
        int w=frame.width(),h=frame.height();
        int[] columns=new int[w];
        byte[] image=new byte[w*h];
        for(int y=-R;y<=R;y++)for(int x=0;x<w;x++)
            columns[x]+=frame.at(x,Math.max(0,Math.min(h-1,y)));
        for(int y=0;y<h;y++){
            if(y>0){
                int remove=Math.max(0,y-R-1),add=Math.min(h-1,y+R);
                for(int x=0;x<w;x++)columns[x]+=frame.at(x,add)-frame.at(x,remove);
            }
            int total=0;
            for(int x=-R;x<=R;x++)total+=columns[Math.max(0,Math.min(w-1,x))];
            int down=Math.max(0,y-1),up=Math.min(h-1,y+1);
            for(int x=0;x<w;x++){
                int smoothed=4*frame.at(x,y)+frame.at(Math.max(0,x-1),y)+frame.at(Math.min(w-1,x+1),y)
                    +frame.at(x,down)+frame.at(x,up);
                int value=128+(smoothed+1)/2-(4*total+AREA/2)/AREA;
                image[y*w+x]=(byte)Math.max(0,Math.min(255,value));
                total+=columns[Math.min(w-1,x+R+1)]-columns[Math.max(0,x-R)];
            }
        }
        return new GroundFlow.Frame(w,h,image,frame.view(),frame.crop(),frame.heightMetres(),frame.time(),frame.steps(),
            frame.smear(),null,frame.surfaces());
    }
}
