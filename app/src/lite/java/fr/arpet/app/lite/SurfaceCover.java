package fr.arpet.app.lite;

/** Complete the surface between independently verified stereo samples on
 * a common front. Work at half resolution and stop at appearance edges.
 * The result masks fragments only. It never feeds pose or scene geometry. */
final class SurfaceCover {
    private static final class Work {
        int[] group=new int[0],queue,tone,lo,hi,x0,x1,y0,y1,count;
        void prepare(int n){
            if(group.length<n){
                queue=new int[n];tone=new int[n];group=new int[n];
                lo=new int[n];hi=new int[n];count=new int[n];
                x0=new int[n];x1=new int[n];y0=new int[n];y1=new int[n];
            }
            java.util.Arrays.fill(group,-1);
        }
        int offer(int j,int tail,int root,int a,int seed){
            if(group[j]==-1&&Math.abs(tone[j]-a)<=11&&Math.abs(tone[j]-seed)<=25){
                group[j]=root;queue[tail++]=j;
            }
            return tail;
        }
    }
    private static final ThreadLocal<Work> WORK=ThreadLocal.withInitial(Work::new);
    static void extend(DepthSweep.View view,DepthSweep.Result stereo,byte[] field){
        if(stereo.checked()<3)return;
        var f=view.image();var cam=view.camera();var mask=view.mask();
        int w=f.width(),h=f.height(),cols=w/2,rows=h/2,n=cols*rows;
        if(w%2!=0||h%2!=0)return;
        var b=WORK.get();b.prepare(n);
        for(int y=0;y<rows;y++)for(int x=0;x<cols;x++){
            int u=x*2,v=y*2,i=y*cols+x;
            b.tone[i]=(f.at(u,v)+f.at(u+1,v)+f.at(u,v+1)+f.at(u+1,v+1)+2)>>2;
            if(mask!=null&&SceneObjects.moving(mask.label(u,v)))b.group[i]=-2;
        }
        // Grow from real anchors only. Limit contrast against the seed as
        // well as the adjacent cell, so a gradient cannot join distant objects.
        for(var p:stereo.points()){
            if(!p.checked()||p.world().y()<.21||p.depth()<.25||p.depth()>4.6||SceneObjects.moving(p.label()))continue;
            int seedDepth=field[p.y()*w+p.x()]&255;
            if(seedDepth==0||Math.abs(seedDepth*DepthMatte.STEP-p.depth())>.22+.17*p.depth())continue;
            int k=p.y()/2*cols+p.x()/2,root=b.group[k];
            if(root==-2)continue;
            if(root==-1){
                b.group[k]=root=k;b.queue[0]=k;
                b.lo[k]=Integer.MAX_VALUE;b.hi[k]=b.count[k]=0;
                b.x0[k]=w;b.y0[k]=h;b.x1[k]=b.y1[k]=0;
                for(int q=0,end=1;q<end;q++){
                    int i=b.queue[q],x=i%cols,a=b.tone[i],seed=b.tone[k];
                    if(x>0)end=b.offer(i-1,end,k,a,seed);
                    if(x+1<cols)end=b.offer(i+1,end,k,a,seed);
                    if(i>=cols)end=b.offer(i-cols,end,k,a,seed);
                    if(i+cols<n)end=b.offer(i+cols,end,k,a,seed);
                }
            }
            int d=(int)Math.ceil(p.depth()/DepthMatte.STEP);
            b.count[root]++;b.lo[root]=Math.min(b.lo[root],d);b.hi[root]=Math.max(b.hi[root],d);
            b.x0[root]=Math.min(b.x0[root],p.x());b.x1[root]=Math.max(b.x1[root],p.x());
            b.y0[root]=Math.min(b.y0[root],p.y());b.y1[root]=Math.max(b.y1[root],p.y());
        }
        for(int k=0;k<n;k++){
            int r=b.group[k];
            if(r<0||b.count[r]<3||b.hi[r]-b.lo[r]>4+b.lo[r]/8||
                b.y1[r]-b.y0[r]<6||b.x1[r]-b.x0[r]<6)continue;
            int u=(k%cols)*2,v=k/cols*2;
            if(u<b.x0[r]-8||u>b.x1[r]+8||v<b.y0[r]-6||v>b.y1[r]+12)continue;
            int far=b.hi[r]+4+b.hi[r]/16;
            // Do not turn a flat floor or an unrelated rug into a vertical occluder.
            double dy=cam.forward().y()+cam.right().y()*(u-cam.cx())/cam.fx()+cam.up().y()*(v-cam.cy())/cam.fy();
            if(cam.centre().y()+dy*far*DepthMatte.STEP<.14)continue;
            for(int y=v;y<v+2;y++)for(int x=u;x<u+2;x++){
                int pos=y*w+x;
                if(field[pos]==0&&Math.abs(f.at(x,y)-b.tone[k])<=15&&
                   (mask==null||!SceneObjects.moving(mask.label(x,y))))field[pos]=(byte)far;
            }
        }
    }
}
