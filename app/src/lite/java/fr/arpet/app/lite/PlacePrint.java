package fr.arpet.app.lite;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;

/** Local binary feature constellations. No mean colour, time, EXIF,
 * geographic position or source patch is serialized. They remain sensitive
 * visual fingerprints and belong only in the app's non-backed-up storage. */
final class PlacePrint {
    static final int CAP=96;
    record Feature(int x,int y,long first,long second){
        int distance(Feature b){return Long.bitCount(first^b.first)+Long.bitCount(second^b.second);}
    }
    record Signature(Feature[] points){
        boolean usable(){return points.length>=12;}
        int size(){return points.length;}
    }
    private record Corner(int x,int y,int quality){}
    private static final int[] DX=new int[256],DY=new int[256];
    private static final Signature EMPTY=new Signature(new Feature[0]);
    static {
        var rng=new Random(8219347);
        for(int i=0;i<DX.length;i++){
            int x,y;
            do{x=rng.nextInt(15)-7;y=rng.nextInt(15)-7;}while(x*x+y*y>50||
                i%2==1&&(Math.abs(x-DX[i-1])+Math.abs(y-DY[i-1])<4));
            DX[i]=x;DY[i]=y;
        }
    }

    static Signature extract(GroundFlow.Frame f,SceneObjects.Mask mask){
        return extract(f,mask,false);
    }
    static Signature extract(GroundFlow.Frame f,SceneObjects.Mask mask,boolean detail){
        if(f.blurred()||f.width()!=128||f.height()!=192)return EMPTY;
        ArrayList<Corner> candidates=new ArrayList<>(128);
        // Local maxima survive shifts across the old fixed grid boundaries.
        // Use the weaker direction so long, straight joints cannot dominate.
        int w=f.width(),h=f.height();
        int[] scores=new int[w*h];
        for(int j=11;j<h-11;j++)for(int i=11;i<w-11;i++){
            int xx=0,yy=0,xy=0;
            for(int b=j-1;b<=j+1;b++)for(int a=i-1;a<=i+1;a++){
                int dx=f.at(a+1,b)-f.at(a-1,b),dy=f.at(a,b+1)-f.at(a,b-1);
                xx+=dx*dx;yy+=dy*dy;xy+=dx*dy;
            }
            int q=(int)(((long)xx*yy-(long)xy*xy)/(1.+xx+yy));
            if(q>(detail?530:1500))scores[j*w+i]=q;
        }
        for(int j=11;j<h-11;j++)for(int i=11;i<w-11;i++){
            int l=j*w+i,q=scores[l];
            if(q<=0||q<=scores[l-1]||q<=scores[l-w]||q<scores[l+1]||q<scores[l+w]||
               q<=scores[l-w-1]||q<=scores[l-w+1]||q<scores[l+w-1]||q<scores[l+w+1])continue;
            if(!moving(mask,i,j))candidates.add(new Corner(i,j,q));
        }
        candidates.sort(Comparator.comparingInt(Corner::quality).reversed());
        Feature[] features=new Feature[CAP];int n=0;
        // Express the pattern relative to gravity for modest camera rolls.
        float[] view=f.view();
        double angle=view!=null&&view.length>5&&Math.hypot(view[4],view[5])>.28?
            Math.atan2(-view[4],view[5]):0;
        double cos=Math.cos(angle),sin=Math.sin(angle);
        int[] offsets=new int[DX.length];
        for(int i=0;i<offsets.length;i++)offsets[i]=(int)Math.round(1.1*(cos*DX[i]-sin*DY[i]))+
            f.width()*(int)Math.round(1.1*(sin*DX[i]+cos*DY[i]));
        for(var c:candidates){
            boolean close=false;
            for(int j=0;j<n;j++)if(Math.abs(c.x-features[j].x)<5&&Math.abs(c.y-features[j].y)<5){close=true;break;}
            if(close)continue;
            int k=c.y*f.width()+c.x;
            long a=0,b=0;int energy=0;
            for(int i=0;i<128;i++){
                int d=smooth(f,k+offsets[i*2])-smooth(f,k+offsets[i*2+1]);
                energy+=Math.abs(d);
                if(d>0){
                    if(i<64)a|=1L<<i;
                    else b|=1L<<(i-64);
                }
            }
            if(energy<128*6*(detail?4:5))continue;
            features[n++]=new Feature(c.x,c.y,a,b);
            if(n>=CAP)break;
        }
        return new Signature(Arrays.copyOf(features,n));
    }
    private static boolean moving(SceneObjects.Mask mask,int x,int y){
        if(mask==null)return false;
        for(int j=y-8;j<=y+8;j+=4)for(int i=x-8;i<=x+8;i+=4)
            if(SceneObjects.moving(mask.label(i,j))||mask.label(i,j)==SceneObjects.SCREEN)return true;
        return false;
    }
    private static int smooth(GroundFlow.Frame f,int i){
        var y=f.grey();int w=f.width();
        return 2*(y[i]&255)+(y[i+1]&255)+(y[i-1]&255)+(y[i+w]&255)+(y[i-w]&255);
    }

    /** Reject ambiguous patches then vote for a common similarity transform.
     * A partial overlap with a consistent layout can win. Repeated tiles alone cannot. */
    static int consensus(Signature source,Signature dest){
        if(!source.usable()||!dest.usable())return 0;
        int n=0;
        int[] links=new int[source.size()];
        Arrays.fill(links,-1);
        int[] inverse=new int[dest.size()],cost=new int[dest.size()];
        Arrays.fill(inverse,-1);Arrays.fill(cost,129);
        for(int a=0;a<source.size();a++){
            var p=source.points[a];
            int best=129,second=129,link=-1;
            for(int b=0;b<dest.size();b++){
                int d=p.distance(dest.points[b]);
                if(d<best){second=best;link=b;best=d;}
                else if(d<second)second=d;
            }
            if(link<0||best>39||best*10>=second*9||cost[link]<=best)continue;
            if(inverse[link]>=0)links[inverse[link]]=-1;
            else n++;
            links[a]=link;inverse[link]=a;cost[link]=best;
        }
        if(n<7)return 0;
        int best=0;
        for(int i=0;i<links.length&&best<n;i++)if(links[i]>=0){
            Feature a=source.points[i],b=dest.points[links[i]];
            for(int j=i+1;j<links.length&&best<n;j++)if(links[j]>=0){
                Feature d=source.points[j],e=dest.points[links[j]];
                int x=d.x-a.x,y=d.y-a.y,u=e.x-b.x,v=e.y-b.y;
                double length=x*x+y*y;
                if(length<26*26)continue;
                double co=(u*x+v*y)/length,si=(v*x-u*y)/length,square=co*co+si*si;
                if(square<.38||square>2.65)continue;
                int count=0,tight=0,x1=128,y1=192,x2=0,y2=0;
                for(int k=0;k<links.length;k++)if(links[k]>=0){
                    var p=source.points[k];var q=dest.points[links[k]];
                    double dx=b.x+co*(p.x-a.x)-si*(p.y-a.y)-q.x;
                    double dy=b.y+si*(p.x-a.x)+co*(p.y-a.y)-q.y;
                    double error=dx*dx+dy*dy;
                    if(error<8.5*8.5){
                        count++;
                        if(error<4.5*4.5&&p.distance(q)<33)tight++;
                        x1=Math.min(x1,p.x);x2=Math.max(x2,p.x);
                        y1=Math.min(y1,p.y);y2=Math.max(y2,p.y);
                    }
                }
                if(tight>=3&&count>best&&x2-x1>=24&&y2-y1>=24)best=count;
            }
        }
        // A larger pool produces more accidental matches. In sparse
        // scenes the smaller, still spatially spread consensus can win.
        return best<8&&Math.min(source.size(),dest.size())>48?0:best;
    }
}
