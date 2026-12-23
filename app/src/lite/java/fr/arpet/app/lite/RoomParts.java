package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.V;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Associate observed parts, never fill in a volume. Instance numbers are
 * local to one image. Only overlapping cells can continue an identity.
 * Two possible positions remain distinct even when their shapes agree. */
final class RoomParts {
    private static double sq(double x){return x*x;}
    private static boolean adjacent(MetricView.Sample a,MetricView.Sample b){
        if(a.instance()!=b.instance()||a.label()!=b.label())return false;
        V p=a.p(),q=b.p();
        double radius=a.instance()>0?.42:.225;
        if(a.instance()==0&&Math.abs(p.y()-q.y())>.14)return false;
        return sq(p.x()-q.x())+sq(p.y()-q.y())+sq(p.z()-q.z())<radius*radius;
    }

    static void assign(RoomMemory memory,Map<Long,MetricView.Sample> hits){
        if(hits.size()<2)return;
        var keys=new ArrayList<Long>();
        for(var e:hits.entrySet()){
            var p=e.getValue();
            if(p.p().y()>.115&&p.p().y()<2.12&&p.quality()>=.86&&!SceneObjects.moving(p.label()))
                keys.add(e.getKey());
        }
        // A sparse component without a class is still an observed part.
        // Do not join disconnected furniture because a classifier merged it.
        int n=keys.size();
        var samples=new MetricView.Sample[n];
        for(int i=0;i<n;i++)samples[i]=hits.get(keys.get(i));
        boolean[] used=new boolean[n];int[] group=new int[n];
        var claimed=new HashSet<Long>();
        for(int i=0;i<n;i++){
            if(used[i])continue;
            group[0]=i;used[i]=true;int end=1;
            for(int j=0;j<end;j++){
                var a=samples[group[j]];
                for(int k=i+1;k<n;k++)if(!used[k]&&adjacent(a,samples[k])){
                    group[end++]=k;used[k]=true;
                }
            }
            if(end<2)continue;
            long existing=0,root=Long.MAX_VALUE;int repeat=0;
            boolean uncertain=false;
            for(int j=0;j<end;j++){
                long k=keys.get(group[j]);
                var c=memory.cells.get(k);root=Math.min(k,root);
                if(c.entity==0)continue;
                if(existing!=0&&existing!=c.entity){uncertain=true;break;}
                existing=c.entity;repeat++;
            }
            if(uncertain||existing==0&&end<3||existing!=0&&repeat<2&&samples[i].instance()==0)continue;
            long id=existing==0?root^(memory.cells.get(root).revision*0x9E3779B97F4A7C15L):existing;
            if(!claimed.add(id))continue;
            for(int j=0;j<end;j++){
                long k=keys.get(group[j]);
                var c=memory.cells.get(k);
                if(c.entity==0&&c.misses==0&&(c.label==0||samples[i].label()==0||c.label==samples[i].label())){
                    c.entity=id;memory.changed.add(k);
                }
            }
        }
    }

    record Summary(int parts,int tables,int seats,int changing,int possibleMoves){
        String description(){
            if(parts==0)return "";
            return "\n"+parts+" groupes de points"+(tables>0?"  ·  "+tables+" plateaux":"")+
                (seats>0?"  ·  "+seats+" assises":"")+(changing>0?"  ·  "+changing+" modifiés":"")+
                (possibleMoves>0?"  ·  "+possibleMoves+" déplacements possibles":"");
        }
    }
    private static final class Shape {
        double left=1e6,right=-1e6,near=1e6,far=-1e6,top=-1,bottom=1e6;
        int n,retired,stable,label,votes;
        final int[] count=new int[SceneObjects.CLASSES];
        void add(RoomMemory.Dot d){
            n++;if(d.disputed())retired++;else if(d.weight()>.19)stable++;
            V p=d.point();
            left=Math.min(left,p.x());right=Math.max(right,p.x());near=Math.min(near,p.z());far=Math.max(far,p.z());
            bottom=Math.min(bottom,p.y());top=Math.max(top,p.y());
            if(d.label()>0&&++count[d.label()]>votes){label=d.label();votes=count[label];}
        }
        boolean seat(){return label==SceneObjects.SOFA||label==SceneObjects.CHAIR;}
        double width(){return Math.hypot(right-left,far-near);}
        boolean similar(Shape earlier){
            return earlier.retired*4>=earlier.n*3&&earlier.votes>=4&&earlier.label==label&&
                Math.hypot(earlier.left+earlier.right-left-right,earlier.near+earlier.far-near-far)>1.12&&
                Math.abs(width()-earlier.width())<.12&&Math.abs(top-earlier.top)<.10&&
                Math.abs(bottom-earlier.bottom)<.10&&width()>.27;
        }
    }
    static Summary summarize(List<RoomMemory.Dot> dots){
        var groups=new HashMap<Long,Shape>();
        for(var d:dots)if(d.entity()!=0)groups.computeIfAbsent(d.entity(),id->new Shape()).add(d);
        int parts=0,tables=0,seats=0,changing=0,moved=0;
        var possible=new HashMap<Shape,Integer>();
        for(var a:groups.values()){
            if(a.n<3)continue;
            if(a.retired>=2)changing++;
            if(a.stable<3)continue;
            parts++;
            if(a.votes>=3&&a.width()>.28){
                if(a.seat()&&a.bottom<.65&&a.top>.28)seats++;
                if(a.label==SceneObjects.TABLE&&a.top>.26&&a.top<1.38)tables++;
            }
            if(!SceneObjects.furniture(a.label)||a.votes<4||a.retired>0)continue;
            Shape source=null;
            for(var b:groups.values())if(b!=a&&a.similar(b)){
                if(source!=null){source=null;break;}
                source=b;
            }
            if(source!=null)possible.merge(source,1,Integer::sum);
        }
        for(var v:possible.values())if(v==1)moved++;
        return new Summary(parts,tables,seats,changing,moved);
    }
}
