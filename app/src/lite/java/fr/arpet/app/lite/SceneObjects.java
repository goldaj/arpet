package fr.arpet.app.lite;

import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pascal VOC logits (top down) to independent silhouettes in GroundFlow
 * coordinates. An object class on its own does not indicate range. */
final class SceneObjects {
    static final int SIZE=257,CLASSES=21,CHAIR=9,TABLE=11,PERSON=15,PLANT=16,SOFA=18,SCREEN=20;
    private static final String[] NAMES={"fond","avion","vélo","oiseau","bateau","bouteille","bus","voiture",
        "chat","chaise","vache","table","chien","cheval","moto","personne","plante","mouton","canapé","train","écran"};
    static String name(int label){return label>0&&label<NAMES.length?NAMES[label]:NAMES[0];}
    static boolean furniture(int label){return label==CHAIR||label==SOFA||label==TABLE;}
    static boolean fixed(int label){return furniture(label)||label==PLANT||label==SCREEN;}
    static boolean moving(int label){
        return label==PERSON||label==8||label==12||label==13||label==17||label==10||label==3;
    }
    record Shape(int id,int label,int pixels,int left,int bottom,int right,int top,double confidence){
        int width(){return right-left+1;}
        int height(){return top-bottom+1;}
        boolean cutBottom(){return bottom<=2;}
    }
    record Mask(int w,int h,byte[] groups,byte[] weights,List<Shape> objects){
        int label(int x,int y){
            if(x<0||x>=w||y<0||y>=h)return 0;
            int id=groups[y*w+x]&255;
            return id==0?0:objects.get(id-1).label();
        }
        int count(int type){
            int n=0;
            for(var s:objects)if(s.label==type)n+=s.pixels;
            return n;
        }
        boolean hasMotion(){
            for(var s:objects)if(moving(s.label()))return true;
            return false;
        }
        /** Clear just the labelled pixels, including those too uncertain
         * to occlude. Preserve the gaps between legs and adjacent surfaces. */
        int clearMoving(byte[] depth){
            int count=0;
            for(var s:objects)if(moving(s.label())){
                for(int y=s.bottom();y<=s.top();y++)for(int x=s.left();x<=s.right();x++){
                    int i=y*w+x;
                    if(depth[i]!=0&&(groups[i]&255)==s.id()){depth[i]=0;count++;}
                }
            }
            return count;
        }
    }

    /** Neutral padding avoids extending a curtain, arm or floor across
     * the input. Aim for three quarters on the shorter axis while limiting
     * stretch on the tallest displays. */
    record Layout(int w,int h,int nx,int ny,int x0,int y0){
        private static int extent(double ratio){
            return (int)Math.round(SIZE*Math.min(1,Math.max(ratio,Math.min(.75,ratio*1.45))));
        }
        static Layout from(GroundFlow.Frame f){
            double aspect=f.crop().tanX()/f.crop().tanY();
            int nx=extent(aspect),ny=extent(1/aspect);
            return new Layout(f.width(),f.height(),nx,ny,(SIZE-nx)/2,(SIZE-ny)/2);
        }
        int index(int x,int y){
            int px=x0+(int)((x+.5)*nx/w),py=y0+(int)((h-.5-y)*ny/h);
            return (py*SIZE+px)*CLASSES;
        }
        void encode(GroundFlow.Frame f,FloatBuffer input,float[] colors,float[] pixels){
            byte[] uv=f.chroma();
            byte[] grey=f.grey();
            if(w%4!=0||h%4!=0||uv!=null&&uv.length!=w*h/8)uv=null;
            for(int y=0,d=0;y<h;y++)for(int x=0;x<w;x++){
                int k=2*((y>>2)*(w>>2)+(x>>2));
                int u=uv==null?0:(uv[k]&255)-128,v=uv==null?0:(uv[k+1]&255)-128;
                float l=grey[y*w+x]&255;
                colors[d++]=norm(l+1.402f*v);
                colors[d++]=norm(l-.344f*u-.714f*v);
                colors[d++]=norm(l+1.772f*u);
            }
            // Bilinear reconstruction avoids breaking narrow silhouettes
            // into aliases. Conversion and interpolation happen off GL.
            java.util.Arrays.fill(pixels,0f);
            int[] column=new int[nx];
            float[] blend=new float[nx];
            for(int i=0;i<nx;i++){
                float px=Math.max(0,Math.min(w-1,(i+.5f)*w/nx-.5f));
                column[i]=(int)px;
                blend[i]=px-column[i];
            }
            for(int j=0;j<ny;j++){
                float py=Math.max(0,Math.min(h-1,h-.5f-(j+.5f)*h/ny));
                int y=(int)py,y1=Math.min(h-1,y+1);
                float fy=py-y;
                int out=3*((j+y0)*SIZE+x0);
                for(int i=0;i<nx;i++){
                    int x=column[i],step=x==w-1?0:3,a=3*(y*w+x),b=3*(y1*w+x);
                    float fx=blend[i];
                    for(int c=0;c<3;c++,a++,b++){
                        float top=colors[a]+fx*(colors[a+step]-colors[a]);
                        float low=colors[b]+fx*(colors[b+step]-colors[b]);
                        pixels[out++]=top+fy*(low-top);
                    }
                }
            }
            input.clear();input.put(pixels);input.rewind();
        }
        private float norm(float v){return Math.min(1f,Math.max(-1f,v/127.5f-1f));}
        Mask decode(FloatBuffer logits,float[] row){
            int n=w*h;
            byte[] classes=new byte[n],weights=new byte[n];
            // Read one unpadded row at a time from the direct model buffer.
            // Scoring a 128 x 192 image previously made over half a million
            // individual buffer accesses, including on an empty scene.
            var data=logits.duplicate();
            int[] column=new int[w];
            for(int x=0;x<w;x++)column[x]=(int)((x+.5)*nx/w)*CLASSES;
            for(int y=0;y<h;y++){
                int py=y0+(int)((h-.5-y)*ny/h);
                data.position((py*SIZE+x0)*CLASSES);
                data.get(row,0,nx*CLASSES);
                for(int x=0;x<w;x++){
                    int start=column[x],best=0;
                    float high=row[start],second=Float.NEGATIVE_INFINITY;
                    for(int k=1;k<CLASSES;k++){
                        float v=row[start+k];
                        if(v>high){second=high;best=k;high=v;}
                        else if(v>second)second=v;
                    }
                    if(best==0||!(high-second>=.34f))continue;
                    double denom=0;
                    for(int k=0;k<CLASSES;k++){
                        float delta=row[start+k]-high;
                        if(delta>=-8)denom+=Math.exp(delta);
                    }
                    if(!(denom>=1&&denom<2.10))continue;
                    classes[y*w+x]=(byte)best;weights[y*w+x]=(byte)Math.round(255/denom);
                }
            }
            return components(w,h,classes,weights);
        }
    }
    static Mask components(int w,int h,byte[] classes,byte[] weights){
        int[] queue=new int[w*h];
        byte[] ids=new byte[w*h];
        ArrayList<Shape> shapes=new ArrayList<>();
        for(int i=0;i<classes.length&&shapes.size()<24;i++){
            int c=classes[i]&255;
            if(c==0)continue;
            int e=1,l=w,b=h,r=-1,t=-1,score=0;
            queue[0]=i;classes[i]=0;
            for(int j=0;j<e;j++){
                int p=queue[j],x=p%w,y=p/w;
                l=Math.min(l,x);r=Math.max(r,x);b=Math.min(b,y);t=Math.max(t,y);
                score+=weights[p]&255;
                if(x>0&&classes[p-1]==c){classes[p-1]=0;queue[e++]=p-1;}
                if(x+1<w&&classes[p+1]==c){classes[p+1]=0;queue[e++]=p+1;}
                if(y>0&&classes[p-w]==c){classes[p-w]=0;queue[e++]=p-w;}
                if(y+1<h&&classes[p+w]==c){classes[p+w]=0;queue[e++]=p+w;}
            }
            double confidence=score/(255.*e);
            boolean substantial=fixed(c)&&e>=w*h/50&&t-b>=12&&r-l>=10;
            if(e<Math.max(14,w*h/650)||confidence<(substantial?.64:.68)||t-b<3||r-l<2)continue;
            int id=shapes.size()+1;
            shapes.add(new Shape(id,c,e,l,b,r,t,confidence));
            for(int j=0;j<e;j++)ids[queue[j]]=(byte)id;
        }
        return new Mask(w,h,ids,weights,Collections.unmodifiableList(shapes));
    }
}
