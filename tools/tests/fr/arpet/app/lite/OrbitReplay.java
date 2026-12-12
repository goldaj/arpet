package fr.arpet.app.lite;

import fr.arpet.core.Vec2;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.HashMap;

/** Offline check-orbit.py adapter. Replay recorded proposals, not raw images.
 * Relative XZ measurements are attached to the newly estimated base.
 * Protected targets and optical heights stay in the recorded coordinate system.
 * Only the parent process receives coordinates through anonymous pipes. */
final class OrbitReplay {
    private static Vec2 point(String[] a,int i){
        return new Vec2(Double.parseDouble(a[i]),Double.parseDouble(a[i+1]));
    }
    public static void main(String[] args)throws Exception{
        var fusion=new LivePoseFusion();
        var bases=new HashMap<Long,Vec2>();
        var shown=new HashMap<Long,Vec2>();
        var reader=new BufferedReader(new InputStreamReader(System.in));
        String line;
        while((line=reader.readLine())!=null){
            String[] a=line.split(" ");
            long t=Long.parseLong(a[1]);
            switch(a[0]){
                case "reset" -> {
                    bases.clear();shown.clear();fusion.motion.clearSamples();
                    fusion.reset(Double.parseDouble(a[2]));
                }
                case "acc" -> fusion.motion.sample(t,Double.parseDouble(a[2]),Double.parseDouble(a[3]));
                case "pose" -> {
                    var p=fusion.updateImage(point(a,3),t,Long.parseLong(a[2]));
                    if(shown.put(t,p.horizontal())==null)
                        System.out.println(t+" "+p.horizontal().x()+" "+p.horizontal().z()+" "+p.height());
                }
                case "gap" -> bases.put(t,fusion.estimatedBase(t,shown.get(t)));
                case "fix" -> {
                    long reference=Long.parseLong(a[3]);
                    Vec2 xz=point(a,4);
                    double residual=Double.parseDouble(a[10]);
                    if(!a[8].equals("absolute")){
                        Vec2 origin=bases.getOrDefault(reference,shown.get(reference));
                        if(a[8].equals("pair")&&residual<=.021){
                            var confirmed=fusion.confirmedBase(reference,t,xz);
                            if(confirmed!=null)origin=confirmed;
                        }
                        xz=origin.plus(xz);
                    }
                    var pose=new AnchoredPose.Pose(xz,Double.parseDouble(a[6]));
                    boolean accepted=fusion.observe(pose,point(a,11),t,Long.parseLong(a[2]),
                        Integer.parseInt(a[7]),residual,Boolean.parseBoolean(a[9]));
                    bases.put(t,accepted?xz:fusion.estimatedBase(t,shown.get(t)));
                }
                default -> throw new IllegalArgumentException("Invalid input type");
            }
        }
    }
}
