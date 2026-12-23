package fr.arpet.app.lite;

import java.util.ArrayDeque;

/** Number of new ray observations written in a trailing three-second
 * window. The same place can be seen twice. Only a drawn plan counts
 * distinct vertices. Drop stale results even if the worker has stopped. */
final class RoomRate {
    private static final long WINDOW=3_000_000_000L;
    private record Sample(long write,int observations){}
    private final ArrayDeque<Sample> recent=new ArrayDeque<>();
    private int count;
    synchronized void clear(){recent.clear();count=0;}
    private void expire(long now){
        while(!recent.isEmpty()&&now-recent.peekFirst().write>=WINDOW)
            count-=recent.removeFirst().observations;
    }
    synchronized void add(long now,int observations){
        if(observations<=0)return;
        expire(now);
        recent.addLast(new Sample(now,observations));count+=observations;
    }
    synchronized String label(long now){
        expire(now);
        if(count==0)return "";
        return (count<3?"<1":Integer.toString((count+1)/3))+" mes./s";
    }
}
