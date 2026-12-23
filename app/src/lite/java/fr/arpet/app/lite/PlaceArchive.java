package fr.arpet.app.lite;

import java.io.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.*;

/** An optional private migration. Unlock locally with an existing original recording.
 * No recording, place name or plaintext signature is shipped in this container. */
final class PlaceArchive {
    private static final int MAGIC=0x41505238;
    static byte[] key(InputStream in)throws IOException,GeneralSecurityException{
        var data=new DataInputStream(in);
        byte[] chunk=new byte[65536];
        for(int i=0;i<9;i++)data.readFully(chunk);
        return MessageDigest.getInstance("SHA-256").digest(chunk);
    }
    static byte[] crypt(int mode,byte[] key,byte[] iv,byte[] data)throws GeneralSecurityException{
        var cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));
        return cipher.doFinal(data);
    }
    static PlaceBook read(InputStream source,InputStream movie)throws IOException,GeneralSecurityException{
        var in=new DataInputStream(source);
        if(in.readInt()!=MAGIC)throw new IOException("format");
        byte[] digest=key(movie),secret=null,iv=new byte[12],lock=new byte[48];
        int n=in.readUnsignedByte();
        for(int i=0;i<n;i++){
            in.readFully(iv);in.readFully(lock);
            if(secret==null)try{secret=crypt(Cipher.DECRYPT_MODE,digest,iv,lock);}
            catch(BadPaddingException other){/* not the same recording */}
        }
        if(secret==null)return null;
        in.readFully(iv);
        int size=in.readInt();
        if(size<32||size>32*1024*1024)throw new IOException("size");
        byte[] encrypted=new byte[size];in.readFully(encrypted);
        return PlaceBook.decode(crypt(Cipher.DECRYPT_MODE,secret,iv,encrypted));
    }
}
