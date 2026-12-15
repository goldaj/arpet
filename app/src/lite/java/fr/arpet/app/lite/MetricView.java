package fr.arpet.app.lite;

import fr.arpet.app.lite.SceneTriangulation.Camera;
import fr.arpet.app.lite.SceneTriangulation.V;
import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Collections;

/** Private measured exposure. The pose, bearings, descriptors and raw
 * observations always originate from the same camera frame. Unlocalized
 * RC8 signatures stay in the separate recognition index. No image bytes. */
record MetricView(long generation,Camera camera,LiteGeometry.Crop crop,double error,
                  PlacePrint.Signature features,double[] depth,Sample[] samples,int triangulated,List<RoomEdge> edges) {
    MetricView(long generation,Camera camera,LiteGeometry.Crop crop,double error,
               PlacePrint.Signature features,double[] depth,Sample[] samples,int triangulated){
        this(generation,camera,crop,error,features,depth,samples,triangulated,Collections.emptyList());
    }
    MetricView withEdges(List<SceneTracks.Line> lines,DepthSweep.View view){
        if(lines.isEmpty()||!heightInside()||view.camera().time()!=time())return this;
        return new MetricView(generation,camera,crop,error,features,depth,samples,triangulated,RoomEdge.measure(lines,view));
    }
    MetricView(long generation,Camera camera,LiteGeometry.Crop crop,double error,
               PlacePrint.Signature features,double[] depth,Sample[] samples){
        this(generation,camera,crop,error,features,depth,samples,0);
    }
    private static final int MAGIC=0x41505631;
    record Sample(V p,int label,double quality,int instance){
        Sample(V p,int label,double quality){this(p,label,quality,0);}
    }
    long time(){return camera.time();}
    private boolean heightInside(){return camera.centre().y()>.445&&camera.centre().y()<2.355;}
    boolean reliable(){return heightInside()&&error<=.13;}
    int localized(){int n=0;for(double v:depth)if(v>0)n++;return n;}
    V point(int i){
        var f=features.points()[i];
        return depth[i]<=0?null:camera.centre().plus(camera.ray(f.x(),f.y()).times(depth[i]));
    }

    static MetricView capture(long epoch,DepthSweep.View view,DepthSweep.Result stereo,PlacePrint.Signature print){
        var f=view.image();var c=view.camera();var m=view.mask();
        if(f.blurred()||c==null||f.time()!=c.time()||f.width()!=128||f.height()!=192||
                !GroundFlow.validCrop(f.crop())||Math.abs(c.fx()*f.crop().tanX()-64)>.001||
                Math.abs(c.fy()*f.crop().tanY()-96)>.001)return null;
        if(print==null||m!=null||print.size()<46)print=PlacePrint.extract(f,m,true);
        var points=new ArrayList<Sample>();
        var depths=new double[print.size()];var nearest=new double[print.size()];
        Arrays.fill(nearest,18);
        for(var p:stereo.points()){
            if(!p.checked()||p.score()<.84||p.depth()<.25||p.depth()>5||p.world().y()<-.08||p.world().y()>3.8)continue;
            int label=m==null?p.label():m.label(p.x(),p.y());
            if(SceneObjects.moving(label)||SceneObjects.moving(p.label()))continue;
            if(label==SceneObjects.SCREEN)continue; // changing imagery is not a landmark
            V predicted=c.centre().plus(c.ray(p.x(),p.y()).times(p.depth()));
            if(predicted.minus(p.world()).norm()>.025)continue;
            int id=m==null?0:m.groups()[p.y()*m.w()+p.x()]&255;
            if(id!=0&&m.objects().get(id-1).confidence()<.76){label=0;id=0;}
            points.add(new Sample(p.world(),label,p.score(),id));
            for(int i=0;i<depths.length;i++){
                var k=print.points()[i];
                int x=k.x()-p.x(),y=k.y()-p.y(),d=x*x+y*y;
                if(d>=nearest[i]||m!=null&&m.label(k.x(),k.y())!=label)continue;
                nearest[i]=d;depths[i]=p.depth();
            }
        }
        // Uncertainty, not a sensor accuracy claim. Poor support may be
        // archived without being allowed to align or rewrite a room.
        double uncertainty=.022+.06/Math.max(1,Math.sqrt(points.size()))+
            .055*Math.max(0,1-stereo.baseline()/.17);
        return new MetricView(epoch,c,f.crop(),uncertainty,print,depths,points.toArray(new Sample[0]));
    }

    /** A second oblique exposure can locate extra corners. Check unique
     * matches, reprojection, baseline, parallax and world height. These
     * triangulations may help find a pose, never vote for occupied space. */
    MetricView withParallax(MetricView old){return withParallax(old,null);}
    MetricView withParallax(MetricView old,int[] source){
        if(old==null||old.generation!=generation||time()<=old.time()||time()-old.time()>2600_000_000L||
           !crop.equals(old.crop)||!heightInside()||!old.heightInside()||!features.usable()||!old.features.usable())return this;
        V offset=old.camera.centre().minus(camera.centre());
        double base=offset.norm();
        if(base<.12||base>.78||old.camera.forward().dot(camera.forward())<.79)return this;
        var links=links(features,old.features);
        double[] next=depth.clone();int located=0;
        for(int i=0;i<links.length;i++){
            int j=links[i];if(j<0||next[i]>0)continue;
            var a=features.points()[i];var b=old.features.points()[j];
            V u=camera.ray(a.x(),a.y()),v=old.camera.ray(b.x(),b.y());
            double uu=u.dot(u),vv=v.dot(v),uv=u.dot(v),det=uu*vv-uv*uv;
            if(det<.004*uu*vv)continue;
            double du=u.dot(offset),dv=v.dot(offset);
            double t=(du*vv-dv*uv)/det,s=(du*uv-dv*uu)/det;
            if(!(t>.3&&t<4.8&&s>.3&&s<4.8))continue;
            if(old.depth[j]>0&&Math.abs(old.depth[j]-s)>.055+.05*s)continue;
            V p=camera.centre().plus(u.times(t));
            if(p.y()<-.065||p.y()>3.6||p.minus(old.camera.centre().plus(v.times(s))).norm()>.008+.007*t)continue;
            if(source!=null)source[i]=j;
            next[i]=t;located++;
        }
        if(located==0)return this;
        return new MetricView(generation,camera,crop,located>=6?Math.min(.11,error):error,features,next,samples);
    }
    static int[] links(PlacePrint.Signature a,PlacePrint.Signature b){
        int[] pair=new int[a.size()],back=new int[b.size()];
        int[] best=new int[b.size()],second=new int[b.size()];
        Arrays.fill(best,129);Arrays.fill(second,129);Arrays.fill(pair,-1);
        for(int i=0;i<a.size();i++){
            int one=129,two=129,k=-1;
            for(int j=0;j<b.size();j++){
                int d=a.points()[i].distance(b.points()[j]);
                if(d<one){two=one;one=d;k=j;}else if(d<two)two=d;
                if(d<best[j]){second[j]=best[j];best[j]=d;back[j]=i;}
                else if(d<second[j])second[j]=d;
            }
            if(k>=0&&one<=35&&one*10<two*8.6)pair[i]=k;
        }
        for(int i=0;i<pair.length;i++){
            int k=pair[i];
            if(k>=0&&(back[k]!=i||best[k]*10>=second[k]*8.6))pair[i]=-1;
        }
        return pair;
    }
    byte[] encode(){
        try{
            var b=new ByteArrayOutputStream();
            var out=new DataOutputStream(b);
            out.writeInt(edges.isEmpty()?MAGIC+2:MAGIC+3);out.writeLong(generation);out.writeLong(time());
            put(out,camera.centre());put(out,camera.right());put(out,camera.up());put(out,camera.forward());
            for(double d:new double[]{camera.cx(),camera.cy(),camera.fx(),camera.fy(),
                crop.x(),crop.y(),crop.tanX(),crop.tanY(),error})out.writeFloat((float)d);
            out.writeInt(crop.desiredRotation());
            out.writeShort(features.size());
            for(int i=0;i<features.size();i++){
                var p=features.points()[i];
                out.writeByte(p.x());out.writeByte(p.y());out.writeLong(p.first());out.writeLong(p.second());
                out.writeShort((int)Math.round(depth[i]*1000));
            }
            out.writeShort(samples.length);
            for(var p:samples){
                V d=p.p().minus(camera.centre());
                out.writeShort((int)Math.round(d.x()*1000));out.writeShort((int)Math.round(d.y()*1000));
                out.writeShort((int)Math.round(d.z()*1000));out.writeByte(p.label());
                out.writeByte((int)Math.round(255*Math.min(1,p.quality())));out.writeByte(p.instance());
            }
            out.writeByte(triangulated);
            if(!edges.isEmpty()){
                out.writeByte(edges.size());
                for(var e:edges){
                    out.writeInt(e.track());put(out,e.a());put(out,e.b());out.writeByte(e.quality());
                }
            }
            return b.toByteArray();
        }catch(IOException impossible){throw new AssertionError(impossible);}
    }
    static boolean hasEdges(byte[] data){
        return data.length>=4&&java.nio.ByteBuffer.wrap(data).getInt()==MAGIC+3;
    }
    // Cheap index for existing v1–v4 archives. Skip the fixed camera
    // header and the 18 descriptor bytes preceding each 16-bit depth.
    // Unknown formats never get a bonus. The reader still validates
    // every selected record in full before any geometric operation.
    static int support(byte[] input){
        if(input==null||input.length<112)return 0;
        var b=java.nio.ByteBuffer.wrap(input);
        int version=b.getInt(),n=b.getShort(108)&65535;
        double height=b.getFloat(24),error=b.getFloat(100);
        if(version<MAGIC||version>MAGIC+3||n>PlacePrint.CAP||input.length<112+20*n||
           !(height>.445&&height<2.355&&error>=0&&error<=.13))return 0;
        int valid=0;
        for(int i=0;i<n;i++){
            int z=b.getShort(128+20*i)&65535;
            if(z>5100)return 0;
            if(z>0)valid++;
        }
        return valid;
    }
    static MetricView decode(byte[] input)throws IOException{return decode(input,false);}
    // The plan uses the original samples inside the navigation cells.
    // The separate, bounded alignment index only needs localised features.
    static MetricView forPlan(byte[] input)throws IOException{return decode(input,false);}
    static MetricView forMatch(byte[] input)throws IOException{return decode(input,true);}
    private static MetricView decode(byte[] input,boolean plan)throws IOException{
        var in=new DataInputStream(new ByteArrayInputStream(input));
        int version=in.readInt();
        if(version<MAGIC||version>MAGIC+3)throw new IOException("version");
        long token=in.readLong(),t=in.readLong();
        var c=new Camera(t,read(in),read(in),read(in),read(in),in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat());
        var crop=new LiteGeometry.Crop(in.readFloat(),in.readFloat(),in.readFloat(),in.readFloat(),0);
        double error=in.readFloat();
        crop=new LiteGeometry.Crop(crop.x(),crop.y(),crop.tanX(),crop.tanY(),in.readInt());
        int n=in.readUnsignedShort();
        if(n>PlacePrint.CAP||!GroundFlow.validCrop(crop)||!(c.fx()>0&&c.fy()>0&&error>=0&&error<1)||
                !(Math.abs(c.fx()*crop.tanX()-64)<.01&&Math.abs(c.fy()*crop.tanY()-96)<.01)||
                !(Math.abs(c.right().dot(c.up().cross(c.forward()))+1)<.02))throw new IOException("camera");
        boolean keep=!plan||support(input)>0;
        var keys=new PlacePrint.Feature[keep?n:0];var z=new double[keys.length];
        for(int i=0;i<n;i++){
            int x=in.readUnsignedByte(),y=in.readUnsignedByte();
            if(x>=128||y>=192)throw new IOException("feature");
            long a=in.readLong(),b=in.readLong();int depth=in.readUnsignedShort();
            if(depth>5100)throw new IOException("depth");
            if(keep){keys[i]=new PlacePrint.Feature(x,y,a,b);z[i]=depth*.001;}
        }
        n=in.readUnsignedShort();if(n>1280)throw new IOException("samples");
        var pts=new Sample[plan?0:n];
        for(int i=0;i<n;i++){
            int dx=in.readShort(),dy=in.readShort(),dz=in.readShort();
            int label=in.readUnsignedByte();if(label>=SceneObjects.CLASSES||SceneObjects.moving(label))throw new IOException("label");
            int quality=in.readUnsignedByte(),instance=version==MAGIC?0:in.readUnsignedByte();
            if(!plan)pts[i]=new Sample(c.centre().plus(new V(.001*dx,.001*dy,.001*dz)),label,quality/255.,instance);
        }
        int extra=version>=MAGIC+2?in.readUnsignedByte():0;
        if(extra>n||extra>PlacePrint.CAP)throw new IOException("triangulation");
        var edges=new ArrayList<RoomEdge>();
        if(version==MAGIC+3){
            int count=in.readUnsignedByte();
            if(count>36)throw new IOException("edges");
            for(int i=0;i<count;i++){
                var e=new RoomEdge(in.readInt(),read(in),read(in),in.readUnsignedByte());
                if(e.valid())edges.add(e);
            }
        }
        if(in.available()!=0)throw new IOException("trailing data");
        return new MetricView(token,c,crop,error,new PlacePrint.Signature(keys),z,pts,plan?0:extra,Collections.unmodifiableList(edges));
    }
    private static void put(DataOutputStream out,V p)throws IOException{
        out.writeFloat((float)p.x());out.writeFloat((float)p.y());out.writeFloat((float)p.z());
    }
    private static V read(DataInputStream in)throws IOException{
        V p=new V(in.readFloat(),in.readFloat(),in.readFloat());
        if(!Double.isFinite(p.x()+p.y()+p.z()))throw new IOException("coordinates");
        return p;
    }
}
