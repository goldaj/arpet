package fr.arpet.app.lite;

import android.content.ContentUris;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;
import android.provider.MediaStore;
import android.util.AtomicFile;
import java.io.*;
import java.security.GeneralSecurityException;

/** Private, append-only per angle. A single transaction commits a late assignment,
 * the migration from RC7 or an import. Only explicit forgetting removes views. */
final class PlaceVault implements AutoCloseable {
    private final Context app;
    private SQLiteDatabase db;
    private final AtomicFile old;
    private final File path;
    PlaceVault(Context app){
        this.app=app;var root=app.getNoBackupFilesDir();
        path=new File(root,"visits.db");old=new AtomicFile(new File(root,"places.v1"));
    }
    private boolean done(String id){
        try(var c=db.rawQuery("SELECT 1 FROM imports WHERE id=?",new String[]{id})){return c.moveToFirst();}
    }
    PlaceBook open()throws IOException{
        db=SQLiteDatabase.openOrCreateDatabase(path,null);
        db.execSQL("CREATE TABLE IF NOT EXISTS rooms(name TEXT PRIMARY KEY, visits INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS angles(name TEXT, idx INTEGER, print BLOB NOT NULL, PRIMARY KEY(name,idx))");
        db.execSQL("CREATE TABLE IF NOT EXISTS imports(id TEXT PRIMARY KEY)");
        var book=new PlaceBook();
        if(!done("legacy")){
            try(var in=old.openRead()){
                var bytes=new ByteArrayOutputStream();byte[] part=new byte[4096];
                for(int n;(n=in.read(part))>0;){
                    if(bytes.size()+n>PlaceBook.MAX_BYTES)throw new IOException("size");
                    bytes.write(part,0,n);
                }
                book=PlaceBook.decode(bytes.toByteArray());
            }catch(FileNotFoundException empty){/* first use */}
            commit(book,"legacy");
        }else{
            try(var c=db.rawQuery("SELECT name, visits FROM rooms ORDER BY rowid",null)){
                while(c.moveToNext()){
                    var p=book.getOrCreate(c.getString(0));
                    p.savedVisits=p.visits=c.getInt(1);
                }
            }
            try(var c=db.rawQuery("SELECT name,idx,print FROM angles ORDER BY name,idx",null)){
                while(c.moveToNext()){
                    var p=book.find(c.getString(0));
                    if(p==null||p.saved!=c.getInt(1))throw new IOException("angle");
                    p.views.add(new PlaceBook.View(c.getBlob(2)));p.saved++;
                }
            }
        }
        old.delete();book.startVisit();
        return book;
    }
    void commit(PlaceBook book,String mark){
        db.beginTransaction();
        try{
            for(var p:book.places){
                if(p.savedVisits!=p.visits)db.execSQL("INSERT OR REPLACE INTO rooms VALUES(?,?)",new Object[]{p.name,p.visits});
                for(int j=p.saved;j<p.views.size();j++)
                    db.execSQL("INSERT INTO angles VALUES(?,?,?)",new Object[]{p.name,j,p.views.get(j).bytes});
            }
            if(mark!=null)db.execSQL("INSERT OR IGNORE INTO imports VALUES(?)",new Object[]{mark});
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
        for(var p:book.places){p.saved=p.views.size();p.savedVisits=p.visits;}
    }
    void forget(String name){
        db.beginTransaction();
        try{
            String where=name==null?null:"name=?";
            String[] args=name==null?null:new String[]{name};
            db.delete("angles",where,args);db.delete("rooms",where,args);
            // Never resurrect a forgotten room from a previously delivered recovery.
            db.execSQL("INSERT OR IGNORE INTO imports VALUES('visit8')");
            db.setTransactionSuccessful();
        }finally{db.endTransaction();}
    }
    // Only the private build can contain this envelope. No storage permission,
    // gallery scan or upload. On Android 10+ use only our own original RC7 clips.
    int recover(PlaceBook book)throws IOException,GeneralSecurityException{
        if(done("visit8"))return 0;
        try(var test=app.getAssets().open("visit.bin")){if(test.read()<0)return 0;}
        catch(FileNotFoundException absent){return 0;}
        if(Build.VERSION.SDK_INT<29)return -1;
        var collection=MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        var resolver=app.getContentResolver();
        try(var c=resolver.query(collection,new String[]{"_id"},
                "relative_path=? AND _display_name LIKE ? AND owner_package_name=?",
                new String[]{"Movies/ARPet/","ARPet-v1.0.0-rc.7-c25-%.mp4",app.getPackageName()},"date_added DESC")){
            if(c==null)return -1;
            while(c.moveToNext()){
                var uri=ContentUris.withAppendedId(collection,c.getLong(0));
                try{
                    int added=readMovie(book,uri);
                    if(added>=0)return added;
                }catch(EOFException|FileNotFoundException skip){/* incomplete movie */}
            }
        }
        return -1;
    }
    int readMovie(PlaceBook book,android.net.Uri uri)throws IOException,GeneralSecurityException{
        if(done("visit8"))return 0;
        try(var in=app.getContentResolver().openInputStream(uri);
            var source=app.getAssets().open("visit.bin")){
            if(in==null)return -1;
            var recovered=PlaceArchive.read(source,in);
            if(recovered==null)return -1;
            int before=book.views();
            for(var place:recovered.places){
                var target=book.getOrCreate(place.name);
                // The authenticated archive was already deduplicated. Compare
                // only against angles recorded on the device before this import.
                var batch=new java.util.ArrayList<PlaceBook.View>();
                for(var view:place.views)if(target.compare(view,view.print(),true)>=0)batch.add(view);
                target.views.addAll(batch);
            }
            commit(book,"visit8");
            return book.views()-before;
        }
    }
    @Override public void close(){if(db!=null){db.close();db=null;}}
}
