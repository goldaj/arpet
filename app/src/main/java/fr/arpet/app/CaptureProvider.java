package fr.arpet.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.ParcelFileDescriptor;
import android.os.ProxyFileDescriptorCallback;
import android.os.storage.StorageManager;
import android.provider.OpenableColumns;
import android.system.ErrnoException;
import android.system.OsConstants;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.UUID;

/**
 * Read-only URI grants for closed gzip prefixes. The underlying session may
 * keep growing. A seekable view avoids making another large file per clip.
 * Only app-created entries are addressable. There is no URI-to-path mapping.
 */
public final class CaptureProvider extends ContentProvider {
    private static final String STORE="capture_grants";
    private static final String[] COLUMNS={OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
    private record Entry(Uri source,String name,long length){}
    private Handler reader;

    static Uri expose(Context app,Uri source,String name,long length){
        if(length<=0||source==null)throw new IllegalArgumentException();
        String key=UUID.randomUUID().toString();
        var store=app.getSharedPreferences(STORE,Context.MODE_PRIVATE);
        var edit=store.edit();
        // Keep small, private descriptors across process recreation. Expire
        // old share metadata only, never the source files or the retry state.
        long now=System.currentTimeMillis();
        for(var item:store.getAll().entrySet()){
            if(item.getKey().endsWith(".at")&&item.getValue() instanceof Long at&&now-at>7L*86400000){
                String old=item.getKey().substring(0,item.getKey().length()-3);
                edit.remove(old).remove(old+".name").remove(old+".length").remove(old+".at");
            }
        }
        edit.putString(key,source.toString()).putString(key+".name",name)
            .putLong(key+".length",length).putLong(key+".at",now).apply();
        return new Uri.Builder().scheme("content").authority(app.getPackageName()+".captures")
            .appendPath(key).appendPath(name).build();
    }
    private Entry entry(Uri uri){
        var parts=uri.getPathSegments();
        if(parts.size()!=2)return null;
        String token=parts.get(0);
        if(token.length()!=36||token.contains("."))return null;
        var store=getContext().getSharedPreferences(STORE,Context.MODE_PRIVATE);
        String name=store.getString(token+".name",null),raw=store.getString(token,null);
        long length=store.getLong(token+".length",0);
        if(raw==null||length<=0||!parts.get(1).equals(name))return null;
        return new Entry(Uri.parse(raw),name,length);
    }
    @Override public boolean onCreate(){return true;}
    @Override public String getType(Uri uri){
        Entry e=entry(uri);
        return e==null?null:e.name.endsWith(".mp4")?"video/mp4":"application/gzip";
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
        var cursor=new MatrixCursor(projection==null?COLUMNS:projection,1);
        Entry e=entry(uri);
        if(e!=null){
            var row=cursor.newRow();
            for(String col:cursor.getColumnNames()){
                switch(col){
                    case OpenableColumns.DISPLAY_NAME -> row.add(e.name);
                    case OpenableColumns.SIZE -> row.add(e.length);
                    case "mime_type" -> row.add(getType(uri));
                    default -> row.add(null);
                }
            }
        }
        return cursor;
    }

    private synchronized Handler reader(){
        if(reader==null){
            HandlerThread thread=new HandlerThread("ARPet-export",android.os.Process.THREAD_PRIORITY_BACKGROUND);
            thread.start();
            reader=new Handler(thread.getLooper());
        }
        return reader;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        Entry e=entry(uri);
        if(e==null||!"r".equals(mode))throw new FileNotFoundException("Unknown recording");
        long token=Binder.clearCallingIdentity();
        FileInputStream input=null;
        try{
            var fd=getContext().getContentResolver().openFileDescriptor(e.source,"r");
            if(fd==null)throw new FileNotFoundException();
            input=new ParcelFileDescriptor.AutoCloseInputStream(fd);
            if(input.getChannel().size()<e.length)throw new IOException();
            return getContext().getSystemService(StorageManager.class).openProxyFileDescriptor(
                ParcelFileDescriptor.MODE_READ_ONLY,new Prefix(input,e.length),reader());
        }catch(IOException|RuntimeException failure){
            if(input!=null)try{input.close();}catch(IOException ignored){}
            throw new FileNotFoundException("Recording unavailable");
        }finally{Binder.restoreCallingIdentity(token);}
    }
    private static final class Prefix extends ProxyFileDescriptorCallback {
        private final FileInputStream stream;
        private final long length;
        Prefix(FileInputStream source,long length){stream=source;this.length=length;}
        @Override public long onGetSize(){return length;}
        @Override public int onRead(long offset,int size,byte[] data)throws ErrnoException{
            if(offset<0||size<0)throw new ErrnoException("read",OsConstants.EINVAL);
            if(offset>=length||size==0)return 0;
            int n=(int)Math.min(length-offset,size);
            ByteBuffer dst=ByteBuffer.wrap(data,0,n);
            try{
                while(dst.hasRemaining()){
                    if(stream.getChannel().read(dst,offset+dst.position())<=0)throw new IOException();
                }
                return n;
            }catch(IOException failure){throw new ErrnoException("read",OsConstants.EIO);}
        }
        @Override public void onRelease(){try{stream.close();}catch(IOException ignored){}}
    }
    @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String where,String[] args){throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String where,String[] args){throw new UnsupportedOperationException();}
}
