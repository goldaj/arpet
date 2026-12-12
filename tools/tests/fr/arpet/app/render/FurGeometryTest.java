package fr.arpet.app.render;

import java.util.Arrays;

public final class FurGeometryTest {
    private static void check(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    private static void verifyContact(float[] data){
        PetArt.Body body=PetArt.body(data);
        float minX=1,maxX=-1,minZ=1,maxZ=-1;
        int planted=0;
        for(int i=0;i<data.length;i+=7){
            minX=Math.min(minX,data[i]);maxX=Math.max(maxX,data[i]);
            minZ=Math.min(minZ,data[i+2]);maxZ=Math.max(maxZ,data[i+2]);
            if(data[i+1]<=body.sole(0))planted++;
        }
        check(planted>20,"single-point contact");
        check(Math.abs((maxX-minX)*body.sx()-2)<1e-5,"neutral width");
        check(Math.abs((maxZ-minZ)*body.sz()-2)<1e-5,"neutral depth");
        for(float scale:new float[]{.61f,.79f,.925f,.986f,1,1.014f,1.08f}){
            for(float height:new float[]{0,.012f,.065f,.16f}){
                float radius=.24f*scale;
                float centre=body.centre(radius,height);
                float min=1,max=-1,sole=body.sole(height);
                for(int i=1;i<data.length;i+=7){
                    float y=centre+radius*body.sy()*Math.max(sole,data[i]);
                    min=Math.min(min,y);max=Math.max(max,y);
                }
                check(Math.abs(min-height)<.00001,"floating or penetrating the floor");
                if(height==0)check(Math.abs(max-.48*scale)<.00001,"calibrated height");
            }
        }
    }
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
            verifyContact(data);
            System.out.printf("PASS fur %s: %d body triangles, %d vertices%n",quality.name(),triangles,data.length/7);
        }
        check(FurQuality.DEFAULT==FurQuality.MEDIUM,"default quality");
        float[] eye=PetArt.globe();
        for(int i=0;i<eye.length;i+=7){
            double r2=eye[i]*eye[i]+eye[i+1]*eye[i+1]+eye[i+2]*eye[i+2];
            check(Math.abs(r2-1)<.00001,"globe deformed");
        }
        check(PetArt.EYE_Z+PetArt.EYE_DEPTH<1,"eye protrudes beyond coat depth");
        float exposure=1;
        for(int i=0;i<60;i++)exposure=PetArt.exposure(exposure,1.45f,1d/60);
        check(Math.abs(exposure-PetArt.exposure(1,1.45f,1))<.00001,"frame-rate dependent exposure");
        check(exposure>1.40&&exposure<1.45,"exposure transition");
        check(exposure==PetArt.exposure(exposure,Float.NaN,.1),"invalid light");
        System.out.println("PASS calibrated fur contact, globe geometry and exposure filtering");
        System.out.println("Fur geometry contracts: 7 passed");
    }
}
