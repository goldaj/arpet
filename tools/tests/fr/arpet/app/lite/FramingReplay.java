package fr.arpet.app.lite;

import fr.arpet.core.RoamRange;
import fr.arpet.core.Vec2;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumMap;
import java.util.Locale;

/** Evaluate each recorded attempt independently, on unobstructed ground.
 * Times are relative to the session. The previous trial never carries into
 * the next one. This is not a forecast of the actual time in frame. */
public final class FramingReplay {
    private static double number(String value){
        double x=Double.parseDouble(value);
        if(!Double.isFinite(x))throw new IllegalArgumentException("Invalid input");
        return x;
    }

    public static void main(String[] args) throws Exception {
        int bottom=args.length>0?Integer.parseInt(args[0]):780;
        double metres=args.length>1?number(args[1]):2;
        int top=args.length>2?Integer.parseInt(args[2]):160;
        if(args.length>3||top<0||top>=bottom||bottom>1000||metres<1.50||metres>6)
            throw new IllegalArgumentException("bottom 0..1000, radius 1.5..6, top 0..1000");
        var area=new PetTouch.Area(500,top,bottom,0,0,0,0);
        var range=new RoamRange(metres);
        var reasons=new EnumMap<FreeFraming.Reason,Integer>(FreeFraming.Reason.class);
        int n=0,placed=0,original=0,visible=0,stretches=0;
        double last=-1000,first=Double.NaN,firstNew=Double.NaN;
        int previous=-1;
        var in=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.US_ASCII));
        for(String line;(line=in.readLine())!=null;){
            String[] v=line.trim().split(" +");
            if(v.length!=28)throw new IllegalArgumentException("Expected 28 fields");
            double time=number(v[0]);
            int stream=Integer.parseInt(v[1]);
            if(previous!=stream||time-last>.5||last>time){
                if(n>0)report(first,last,firstNew);
                first=time;firstNew=Double.NaN;stretches++;
            }
            n++;
            if("1".equals(v[3]))original++;
            if("1".equals(v[4]))placed++;
            long now=2_000_000_000L;
            var lens=new Vec2(number(v[6]),number(v[7]));
            var owner=new Vec2(number(v[8]),number(v[9]));
            var crop=new LiteGeometry.Crop(1,1,number(v[10]),number(v[11]),0);
            float[] matrix=new float[16];
            for(int i=0;i<16;i++)matrix[i]=(float)number(v[12+i]);
            var eye=new PlacementView(matrix,crop,lens,number(v[5]),now,stream);
            var result=FreeFraming.choose("1".equals(v[2])?eye:null,owner,now,stream,range.initial(),
                range.framed(),area,500,1000);
            reasons.merge(result.reason(),1,Integer::sum);
            if(result.point()!=null){
                visible++;
                if(!Double.isFinite(firstNew))firstNew=time;
            }
            last=time;previous=stream;
        }
        if(n==0)throw new IllegalArgumentException("No Libre placement attempts");
        report(first,last,firstNew);
        System.out.printf(Locale.ROOT,"Attempts %d stretches %d recorded %d placed %d eligible %d radius %.2f safe %d-%d %s%n",
            n,stretches,original,placed,visible,metres,top,bottom,reasons);
    }
    private static void report(double first,double last,double eligible){
        System.out.printf(Locale.ROOT,"Window %.3f through %.3f first eligible %s%n",first,last,
            Double.isFinite(eligible)?String.format(Locale.ROOT,"%.3f",eligible):"none");
    }
}
