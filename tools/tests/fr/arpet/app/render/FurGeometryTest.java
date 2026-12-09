package fr.arpet.app.render;

import java.util.Arrays;

public final class FurGeometryTest {
    private static void check(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    public static void main(String[] args){
        int previous=0;
        for(FurQuality quality:FurQuality.values()){
            float[] data=FurGeometry.generate(quality);
            int triangles=data.length/21;
            int expected=2*quality.latitudes*quality.longitudes+6*(quality.undercoat+quality.guardHairs);
            check(data.length%21==0 && triangles==expected,"geometry budget");
            check(triangles>previous,"quality must increase geometry");
            check(triangles<50000,"bounded geometry");
            previous=triangles;
            double maxRadius=0,minTone=Double.POSITIVE_INFINITY,maxTone=0;
            int outer=0,inner=0;
            for(int i=0;i<data.length;i+=7){
                for(int j=0;j<7;j++)check(Float.isFinite(data[i+j]),"non-finite vertex");
                double r=Math.sqrt(data[i]*data[i]+data[i+1]*data[i+1]+data[i+2]*data[i+2]);
                double n=Math.sqrt(data[i+3]*data[i+3]+data[i+4]*data[i+4]+data[i+5]*data[i+5]);
                check(r<=1.00001,"coat exceeds nominal diameter");
                check(Math.abs(n-1)<.0001,"non-unit normal");
                maxRadius=Math.max(maxRadius,r);
                if(r>.94)outer++;
                if(r<.90)inner++;
                minTone=Math.min(minTone,data[i+6]);maxTone=Math.max(maxTone,data[i+6]);
            }
            check(maxRadius>.96&&outer>100&&inner>100,"layer coverage");
            check(minTone>0&&maxTone-minTone>.4,"tone range");
            check(Arrays.equals(data,FurGeometry.generate(quality)),"non-deterministic groom");
            System.out.printf("PASS fur %s: %d body triangles, %d vertices%n",quality.name(),triangles,data.length/7);
        }
        check(FurQuality.DEFAULT==FurQuality.MEDIUM,"default quality");
        System.out.println("Fur geometry contracts: 4 passed");
    }
}
