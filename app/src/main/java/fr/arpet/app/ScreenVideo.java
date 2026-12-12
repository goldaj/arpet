package fr.arpet.app;

import android.content.ContentValues;
import android.content.Context;
import android.media.MediaRecorder;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.view.Surface;
import java.io.File;
import java.io.IOException;

/** Silent H.264 recording. Only publish a complete file after MediaRecorder.stop().
 * File operations run on the service's serial worker. */
final class ScreenVideo {
    static final int FPS=30, BITRATE=4_000_000;
    static final String DIRECTORY=Environment.DIRECTORY_MOVIES+"/ARPet";
    private static final String MIME="video/mp4";
    private final Context app;
    final String name;
    final int width,height;
    private ParcelFileDescriptor fd;
    private Uri pending;
    private Uri published;
    Uri published(){return published;}
    private File legacy;
    private MediaRecorder recorder;
    private Surface surface;

    ScreenVideo(Context app,int sourceWidth,int sourceHeight){
        this.app=app;
        name="ARPet-"+SessionLog.id()+"-"+SessionLog.elapsedMs()+".mp4";
        // Keep the main GL surface at full resolution. Bound only encoder load.
        double scale=Math.min(1,1280.0/Math.max(sourceWidth,sourceHeight));
        width=align(sourceWidth*scale);height=align(sourceHeight*scale);
    }
    private static int align(double value){return 16*Math.max(1,(int)Math.round(value/16));}

    @SuppressWarnings("deprecation")
    private void open() throws IOException {
        if(Build.VERSION.SDK_INT>=29){
            ContentValues row=new ContentValues();
            row.put(MediaStore.Video.Media.DISPLAY_NAME,name);
            row.put(MediaStore.Video.Media.MIME_TYPE,MIME);
            row.put(MediaStore.Video.Media.RELATIVE_PATH,DIRECTORY);
            row.put(MediaStore.Video.Media.IS_PENDING,1);
            pending=app.getContentResolver().insert(
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),row);
            if(pending==null)throw new IOException("MediaStore unavailable");
            fd=app.getContentResolver().openFileDescriptor(pending,"w");
            if(fd==null)throw new IOException("No video descriptor");
        }else{
            File dir=new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),"ARPet");
            if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("No movie directory");
            // Do not touch an existing recording. Keep the partial file out of galleries.
            legacy=File.createTempFile(".arpet-",".partial",dir);
            fd=ParcelFileDescriptor.open(legacy,ParcelFileDescriptor.MODE_WRITE_ONLY);
        }
    }

    @SuppressWarnings("deprecation")
    void prepare(MediaRecorder.OnErrorListener onError,MediaRecorder.OnInfoListener onInfo) throws IOException {
        open();
        recorder=Build.VERSION.SDK_INT>=31?new MediaRecorder(app):new MediaRecorder();
        recorder.setOnErrorListener(onError);
        recorder.setOnInfoListener(onInfo);
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
        recorder.setVideoSize(width,height);
        recorder.setVideoFrameRate(FPS);
        recorder.setVideoEncodingBitRate(BITRATE);
        recorder.setOutputFile(fd.getFileDescriptor());
        recorder.prepare();
        surface=recorder.getSurface();
    }
    Surface surface(){return surface;}
    void start(){recorder.start();}

    private long publish() throws IOException {
        long size=fd.getStatSize();
        fd.close();fd=null;
        if(size<=0)throw new IOException("Empty recording");
        if(Build.VERSION.SDK_INT>=29){
            ContentValues values=new ContentValues();
            values.put(MediaStore.Video.Media.IS_PENDING,0);
            if(app.getContentResolver().update(pending,values,null,null)!=1)
                throw new IOException("MediaStore update failed");
            published=pending;
            pending=null;
        }else{
            File target=new File(legacy.getParentFile(),name);
            if(target.exists()||!legacy.renameTo(target))throw new IOException("Could not publish recording");
            legacy=null;
            published=Uri.fromFile(target);
            MediaScannerConnection.scanFile(app,new String[]{target.getPath()},new String[]{MIME},null);
        }
        return size;
    }

    long finish(boolean started) throws IOException {
        try{
            try{
                // Android explicitly throws here for a recording stopped before
                // the first frame. Leave such files unpublished and discard them.
                if(started)recorder.stop();
            }finally{
                if(surface!=null)surface.release();
                if(recorder!=null)recorder.release();
            }
            return started?publish():0;
        }finally{
            if(fd!=null)try{fd.close();}catch(IOException ignored){}
            if(pending!=null)app.getContentResolver().delete(pending,null,null);
            if(legacy!=null&&!legacy.delete())throw new IOException("Partial video cleanup failed");
        }
    }
}
