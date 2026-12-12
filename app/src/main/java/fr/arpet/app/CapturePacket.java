package fr.arpet.app;

import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** A recording and the last closed byte of its own journal at video.result.
 * Never consult the current session when delivering or retrying a recording. */
final class CapturePacket {
    static final String VIDEO="video/mp4", LOG="application/gzip", ARCHIVE="application/zip";
    final Uri source,log;
    final String name,logName,zipName;
    final long bytes,logBytes;

    CapturePacket(Uri source,String name,long bytes,Uri log,long logBytes){
        this.source=source;
        this.name=name;
        this.bytes=bytes;
        this.log=logBytes>0?log:null;
        this.logBytes=this.log==null?0:logBytes;
        String stem=name.endsWith(".mp4")?name.substring(0,name.length()-4):name;
        logName=stem+".jsonl.gz";
        zipName=stem+".zip";
    }
    boolean paired(){return log!=null;}

    Intent forDrive(Context app){
        Uri movie=ContentResolver.SCHEME_CONTENT.equals(source.getScheme())?source:
            CaptureProvider.expose(app,source,name,bytes);
        Intent send=new Intent(paired()?Intent.ACTION_SEND_MULTIPLE:Intent.ACTION_SEND)
            .setPackage("com.google.android.apps.docs").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if(paired()){
            Uri journal=CaptureProvider.expose(app,log,logName,logBytes);
            var pair=new ArrayList<Uri>(2);
            pair.add(movie);
            pair.add(journal);
            var data=new ClipData("AR Pet",new String[]{VIDEO,LOG},new ClipData.Item(movie));
            data.addItem(new ClipData.Item(journal));
            send.setClipData(data);
            send.setType("*/*").putParcelableArrayListExtra(Intent.EXTRA_STREAM,pair);
        }else{
            send.setType(VIDEO).putExtra(Intent.EXTRA_STREAM,movie);
            send.setClipData(ClipData.newRawUri("Vidéo AR Pet",movie));
        }
        return send;
    }

    private void transfer(ContentResolver resolver,OutputStream out,boolean journal)throws IOException{
        try(var in=resolver.openInputStream(journal?log:source)){
            if(journal)ClipCopy.prefix(in,out,logBytes);
            else ClipCopy.transfer(in,out,bytes);
        }
    }

    private void child(ContentResolver resolver,Uri parent,boolean journal,ArrayList<Uri> created)throws IOException{
        Uri target=DocumentsContract.createDocument(resolver,parent,journal?LOG:VIDEO,journal?logName:name);
        if(target==null||target.equals(source)||target.equals(log)||target.equals(parent)||created.contains(target))
            throw new IOException("Invalid new document");
        created.add(target);
        try(var output=resolver.openOutputStream(target,"w")){
            transfer(resolver,output,journal);
        }
    }

    private void folder(ContentResolver resolver,Uri tree)throws IOException{
        Uri parent=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
        var created=new ArrayList<Uri>(2);
        try{
            if(paired())child(resolver,parent,true,created);
            child(resolver,parent,false,created);
        }catch(IOException|RuntimeException failure){
            // Only remove children created by this attempt. A provider can
            // refuse deletion, so do not claim remote atomicity.
            for(Uri uri:created)try{DocumentsContract.deleteDocument(resolver,uri);}
                catch(IOException|RuntimeException ignored){}
            throw failure;
        }
    }

    private void single(ContentResolver resolver,Uri target)throws IOException{
        if(target.equals(source)||target.equals(log))throw new IOException();
        try(var row=resolver.query(target,new String[]{DocumentsContract.Document.COLUMN_SIZE},null,null,null)){
            if(row!=null&&row.moveToFirst()&&!row.isNull(0)&&row.getLong(0)>0)
                throw new IOException("Destination occupied");
        }
        try(var out=resolver.openOutputStream(target,"w")){
            if(out==null)throw new IOException();
            if(!paired()){
                transfer(resolver,out,false);
                return;
            }
            // One ACTION_CREATE_DOCUMENT grant allows only one output.
            // MP4 and gzip are already compressed. Stream them without recompressing.
            try(var zip=new ZipOutputStream(out)){
                zip.setLevel(0);
                zip.putNextEntry(new ZipEntry(logName));
                transfer(resolver,zip,true);
                zip.closeEntry();
                zip.putNextEntry(new ZipEntry(name));
                transfer(resolver,zip,false);
                zip.closeEntry();
            }
        }
    }
    String copy(ContentResolver resolver,Uri target,boolean tree){
        try{
            if(tree)folder(resolver,target);
            else single(resolver,target);
            return null;
        }catch(IOException|RuntimeException failure){return failure.getClass().getSimpleName();}
    }
}
