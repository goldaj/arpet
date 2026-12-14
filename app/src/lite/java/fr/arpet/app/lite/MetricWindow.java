package fr.arpet.app.lite;

import java.util.ArrayList;
import java.util.Arrays;

/** Short baseline search on raw exposures. A slow pan can have three
 * consecutive images from the same spot. Retain separated viewpoints
 * instead of letting the frame rate decide which baseline survives.
 * No generated point, masked pixel or room prediction is used as input. */
final class MetricWindow {
    private static final int CAP=14, TRIALS=7;
    private final ArrayList<MetricView> recent=new ArrayList<>(CAP);
    void clear(){recent.clear();}
    MetricView add(MetricView raw){
        long now=raw.time();
        if(!recent.isEmpty()){
            var old=recent.get(recent.size()-1);
            if(old.generation()!=raw.generation()||!raw.crop().equals(old.crop())||now-old.time()>2_000_000_000L)clear();
            else if(now<=old.time())return null;
        }
        while(!recent.isEmpty()&&now-recent.get(0).time()>2_600_000_000L)recent.remove(0);
        MetricView result=resolve(raw);
        if(recent.size()>=CAP)recent.remove(0);
        recent.add(raw);
        return result;
    }
    private MetricView resolve(MetricView raw){
        if(!raw.features().usable()||recent.isEmpty())return raw;
        var eye=raw.camera();
        int n=raw.depth().length,count=0;
        var previous=new MetricView[TRIALS];
        double[][] depths=new double[TRIALS][];
        for(int i=recent.size()-1;i>=0&&count<TRIALS;i--){
            var prior=recent.get(i);
            boolean different=true;
            for(int j=0;j<count;j++){
                if(prior.camera().centre().minus(previous[j].camera().centre()).norm()<.047){different=false;break;}
            }
            if(!different)continue;
            var located=raw.withParallax(prior);
            if(located==raw)continue;
            previous[count]=prior;
            depths[count++]=located.depth();
        }
        if(count==0)return raw;
        var next=raw.depth().clone();
        var points=new ArrayList<>(Arrays.asList(raw.samples()));
        int added=0;
        for(int i=0;i<n;i++){
            if(next[i]>0)continue;
            int votes=0;double sum=0;boolean conflict=false;
            for(int j=0;j<count;j++){
                double z=depths[j][i];if(z<=0)continue;
                if(votes!=0&&Math.abs(z-sum/votes)>.055+.047*z){conflict=true;break;}
                sum+=z;votes++;
            }
            if(conflict||votes==0)continue;
            next[i]=sum/votes;added++;
            // One correspondence can help a rigid fit. For a new room
            // sample also require agreement across three separate baselines
            // and reject a short cluster, the horizon and distant structure.
            double z=next[i];if(votes<3||z>3.8)continue;
            var f=raw.features().points()[i];var ray=eye.ray(f.x(),f.y());
            var p=eye.centre().plus(ray.times(z));
            if(p.y()<-.05||p.y()>3.0)continue;
            int live=0;
            for(int j=0;j<count;j++)if(depths[j][i]>0&&Math.abs(depths[j][i]-z)<.022+.018*z){
                double base=previous[j].camera().centre().minus(eye.centre()).cross(ray).norm()/ray.norm();
                if(base>.115*z)live++;
            }
            if(live<3)continue;
            boolean duplicate=false;
            for(var prior:points)if(prior.p().minus(p).norm()<.075){duplicate=true;break;}
            if(!duplicate)points.add(new MetricView.Sample(p,0,.865));
        }
        if(added==0)return raw;
        return new MetricView(raw.generation(),eye,raw.crop(),added>=6?Math.min(.11,raw.error()):raw.error(),
            raw.features(),next,points.toArray(new MetricView.Sample[0]),points.size()-raw.samples().length);
    }
}
