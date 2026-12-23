package fr.arpet.app.lite;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Intersections of finite camera contours. A tee means one segment extends
 * past the intersection on both sides. No inference about depth or occlusion. */
final class SceneJunctions {
    record Corner(double x,double y,int first,int second,boolean tee){}
    private static final int LIMIT=24;

    private SceneJunctions(){}

    private static boolean near(Corner corner,double x,double y){
        double dx=corner.x-x,dy=corner.y-y;
        return dx*dx+dy*dy<16;
    }

    static List<Corner> find(List<SceneEdges.Segment> segments){
        if(segments.size()<2)return Collections.emptyList();
        var result=new ArrayList<Corner>(LIMIT+1);
        double[] scores=new double[LIMIT+1];
        for(int i=0;i<segments.size()-1;i++){
            if(Thread.currentThread().isInterrupted())return Collections.emptyList();
            var a=segments.get(i);
            double dx=a.x1()-a.x0(),dy=a.y1()-a.y0(),len=Math.sqrt(dx*dx+dy*dy);
            if(!(len>=15&&a.strength()>0))continue;
            candidate: for(int j=i+1;j<segments.size();j++){
                var b=segments.get(j);
                double sx=b.x1()-b.x0(),sy=b.y1()-b.y0(),other=Math.sqrt(sx*sx+sy*sy);
                if(!(other>=15&&b.strength()>0))continue;
                double cross=dx*sy-dy*sx,sine=Math.abs(cross)/(len*other);
                // Below 30 degrees a one-pixel error moves the intersection
                // by more than two pixels, easily inventing a distant vertex.
                if(!(sine>=.5))continue;
                double u=b.x0()-a.x0(),v=b.y0()-a.y0();
                double t=(u*sy-v*sx)/cross,q=(u*dy-v*dx)/cross;
                // Signed distances to the nearer ends. A small negative
                // value allows for blur or loss of gradient at the junction.
                double da=Math.min(t,1-t)*len,db=Math.min(q,1-q)*other;
                if(da< -5||db< -5)continue;
                boolean endA=da<=Math.min(4,.2*len),endB=db<=Math.min(4,.2*other);
                if(!endA&&!endB)continue; // X crossing
                boolean tee=endA!=endB;
                if(tee&&Math.max(da,db)<7)continue; // too short to show a through arm
                double x=a.x0()+t*dx,y=a.y0()+t*dy;
                if(x<0||y<0)continue;
                double gap=(endA?Math.abs(da):0)+(endB?Math.abs(db):0);
                double score=sine*Math.sqrt(a.strength()*b.strength())/(1+.10*gap);
                if(!Double.isFinite(score))continue;
                // A fragmented or double contour may describe the same corner.
                // Compare coordinates in image pixels, independently of order.
                int k=0;
                while(k<result.size()&&scores[k]>=score){
                    if(near(result.get(k),x,y))continue candidate;
                    k++;
                }
                if(k>=LIMIT)continue;
                for(int p=result.size()-1;p>=k;p--){
                    if(!near(result.get(p),x,y))continue;
                    result.remove(p);
                    System.arraycopy(scores,p+1,scores,p,result.size()-p);
                }
                System.arraycopy(scores,k,scores,k+1,result.size()-k);
                scores[k]=score;
                result.add(k,new Corner(x,y,i,j,tee));
                if(result.size()>LIMIT)result.remove(LIMIT);
            }
        }
        return Collections.unmodifiableList(result);
    }
}
