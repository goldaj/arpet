package fr.arpet.app;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Random;

/** Synthetic recordings only. A failed transfer must never publish an extra byte. */
public final class ClipCopyTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    private static final class Source extends ByteArrayInputStream {
        Source(byte[] bytes){super(bytes);}
        @Override public int read(byte[] b,int off,int len){
            check(b.length<=128*1024&&len>0,"invalid buffer");
            return super.read(b,off,Math.min(1907,len));
        }
        @Override public void close(){throw new AssertionError("closed source");}
    }
    private static final class Sink extends ByteArrayOutputStream {
        @Override public void close(){throw new AssertionError("closed destination");}
    }
    private static IOException failure(InputStream in,OutputStream out,long size){
        try{ClipCopy.transfer(in,out,size);}
        catch(IOException expected){return expected;}
        throw new AssertionError("unexpected transfer success");
    }

    public static void main(String[] args)throws IOException{
        for(int size:new int[]{1,128*1024,3*128*1024+17}){
            byte[] data=new byte[size];
            new Random(size).nextBytes(data);
            Sink output=new Sink();
            ClipCopy.transfer(new Source(data),output,size);
            check(Arrays.equals(data,output.toByteArray()),"changed recording");
        }
        byte[] data={1,2,3,0,5};
        Source journal=new Source(data);
        Sink snapshot=new Sink();
        ClipCopy.prefix(journal,snapshot,3);
        check(Arrays.equals(snapshot.toByteArray(),new byte[]{1,2,3}),"included later events");
        check(journal.available()==2,"read beyond journal snapshot");
        try{
            ClipCopy.prefix(journal,new Sink(),3);
            throw new AssertionError("short journal accepted");
        }catch(EOFException expected){}
        Source input=new Source(data);
        Sink output=new Sink();
        failure(input,output,-1);
        failure(input,output,0);
        failure(null,output,1);
        failure(input,null,1);
        check(input.available()==data.length&&output.size()==0,"touched invalid transfer");
        check(failure(new Source(data),output,Long.MAX_VALUE) instanceof EOFException,"truncation");
        check(output.size()==data.length,"invented bytes");
        output.reset();
        failure(input,output,3);
        check(Arrays.equals(output.toByteArray(),new byte[]{1,2,3}),"copied beyond limit");
        check(input.available()==1,"read beyond excess probe");
        output.reset();
        failure(new InputStream(){
            boolean called;
            @Override public int read(){throw new AssertionError("retried stalled source");}
            @Override public int read(byte[] b,int off,int len){
                check(!called,"unbounded retry");called=true;return 0;
            }
        },output,3);
        check(output.size()==0,"wrote on stalled read");
        IOException error=new IOException("synthetic I/O failure");
        check(failure(new InputStream(){
            @Override public int read()throws IOException{throw error;}
        },output,1)==error,"lost source error");
        check(failure(new Source(data),new OutputStream(){
            @Override public void write(int b)throws IOException{throw error;}
        },data.length)==error,"lost destination error");
        System.out.println("Clip copy checks: exact bytes, bounds, stream ownership and I/O errors passed");
    }
}
