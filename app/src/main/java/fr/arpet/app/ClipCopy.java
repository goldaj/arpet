package fr.arpet.app;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Copy exactly one known-size recording. The caller owns both streams and
 * must discard any partial destination if the source changes or I/O fails. */
final class ClipCopy {
    private ClipCopy(){}

    static void transfer(InputStream input,OutputStream output,long expectedBytes)throws IOException{
        prefix(input,output,expectedBytes);
        if(input.read()!=-1)throw new IOException("Clip exceeds expected size");
    }

    /** The journal writer can append further gzip members while exporting. */
    static void prefix(InputStream input,OutputStream output,long expectedBytes)throws IOException{
        if(expectedBytes<=0)throw new IOException("Invalid clip size");
        if(input==null||output==null)throw new IOException("Missing clip stream");
        byte[] buffer=new byte[(int)Math.min(128*1024,expectedBytes)];
        long remaining=expectedBytes;
        while(remaining>0){
            int requested=(int)Math.min(remaining,buffer.length);
            int count=input.read(buffer,0,requested);
            if(count<0)throw new EOFException("Truncated clip");
            if(count==0||count>requested)throw new IOException("Invalid clip read");
            output.write(buffer,0,count);
            remaining-=count;
        }
    }
}
