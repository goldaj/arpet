package fr.arpet.app.lite;

import android.Manifest;
import fr.arpet.app.SessionLog;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.SurfaceTexture;
import android.graphics.Rect;
import android.hardware.camera2.CaptureResult;
import android.hardware.camera2.TotalCaptureResult;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Size;
import android.util.Range;
import android.util.SizeF;
import android.view.Surface;
import java.util.Collections;

/** Camera2 preview with an optional low-resolution luminance stream. All camera lifecycle calls are serialized on the UI looper. */
final class LiteCamera {
    interface Listener {
        void optics(LiteGeometry.Optics optics);
        void error(String message);
    }
    final CameraLuma luma=new CameraLuma();
    private boolean singleStream;
    private int configurations;
    final ExposureHistory exposures=new ExposureHistory();
    private final Context context;
    private final CameraManager manager;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private CameraDevice device;
    private CameraCaptureSession session;
    private Surface surface;
    private int generation;
    private boolean running;
    LiteCamera(Context context){
        this.context=context;
        manager=(CameraManager)context.getSystemService(Context.CAMERA_SERVICE);
    }
    boolean running(){return running;}
    private record Choice(String id,CameraCharacteristics characteristics,Size size,LiteGeometry.Optics optics){}
    private Choice choose() throws CameraAccessException {
        if(manager==null)return null;
        for(String id:manager.getCameraIdList()){
            CameraCharacteristics c=manager.getCameraCharacteristics(id);
            Integer facing=c.get(CameraCharacteristics.LENS_FACING);
            if(facing==null||facing!=CameraCharacteristics.LENS_FACING_BACK)continue;
            StreamConfigurationMap map=c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if(map==null)continue;
            Size[] sizes=map.getOutputSizes(SurfaceTexture.class);
            if(sizes==null||sizes.length==0)continue;
            Size best=null;double score=Double.POSITIVE_INFINITY;
            for(Size s:sizes){
                double pixels=(double)s.getWidth()*s.getHeight();
                double cost=Math.abs(Math.log(pixels/921600.0))+
                    .55*Math.abs((double)s.getWidth()/s.getHeight()-16.0/9.0);
                if(pixels>1920*1080)cost+=3;
                if(cost<score){score=cost;best=s;}
            }
            if(best==null)continue;
            Integer orientation=c.get(CameraCharacteristics.SENSOR_ORIENTATION);
            float[] focal=c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
            return new Choice(id,c,best,optics(c,best,orientation,focal!=null&&focal.length>0?focal[0]:0,null,false));
        }
        return null;
    }
    private static LiteGeometry.Optics optics(CameraCharacteristics c,Size size,Integer degrees,
                                               float focal,Rect crop,boolean measured){
        SizeF physical=c.get(CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
        Rect full=c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        boolean valid=full!=null&&crop!=null&&full.width()>0&&full.height()>0;
        Integer clock=c.get(CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE);
        boolean realtime=clock!=null&&clock==CameraCharacteristics.SENSOR_INFO_TIMESTAMP_SOURCE_REALTIME;
        return LiteGeometry.cameraOptics(size.getWidth(),size.getHeight(),degrees==null?90:degrees,realtime,
            physical==null?0:physical.getWidth(),physical==null?0:physical.getHeight(),focal,
            valid?crop.width()/(double)full.width():1,valid?crop.height()/(double)full.height():1,measured&&valid);
    }
    void start(SurfaceTexture texture,Listener listener){
        if(running)return;
        if(context.checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            listener.error("Permission caméra nécessaire");return;
        }
        if(texture==null||texture.isReleased()){listener.error("Surface caméra indisponible");return;}
        stop();
        final int token=generation;
        try{
            Choice choice=choose();
            if(choice==null){listener.error("Aucune caméra arrière disponible");return;}
            texture.setDefaultBufferSize(choice.size().getWidth(),choice.size().getHeight());
            surface=new Surface(texture);
            listener.optics(choice.optics());
            running=true;
            manager.openCamera(choice.id(),new CameraDevice.StateCallback(){
                @Override public void onOpened(CameraDevice camera){
                    if(token!=generation||!running){camera.close();return;}
                    device=camera;
                    configure(choice,token,listener);
                }
                @Override public void onDisconnected(CameraDevice camera){
                    camera.close();
                    if(token==generation)fail("Caméra déconnectée",listener);
                }
                @Override public void onError(CameraDevice camera,int error){
                    camera.close();
                    if(token==generation)fail("Caméra indisponible ("+error+")",listener);
                }
            },handler);
        }catch(CameraAccessException|RuntimeException e){fail("Impossible d'ouvrir la caméra arrière",listener);}
    }
    /** A floor is usually much farther away than the autofocus macro range.
     * Only request a physical focus distance if this camera reports calibrated
     * units. Keep the unmodified preview request as a driver fallback. */
    private static CaptureRequest floorRequest(CameraCharacteristics c,CaptureRequest.Builder builder,
                                               CaptureRequest fallback){
        try{
            var keys=c.getAvailableCaptureRequestKeys();
            var calibration=c.get(CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION);
            var closest=c.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE);
            boolean measured=calibration!=null&&(calibration==CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_CALIBRATED||
                calibration==CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_APPROXIMATE);
            Float focus=null;
            if(measured&&closest!=null&&closest>0&&keys.contains(CaptureRequest.LENS_FOCUS_DISTANCE)&&
                contains(c.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES),CaptureRequest.CONTROL_AF_MODE_OFF)){
                focus=Math.min(.65f,closest);
                builder.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_OFF);
                builder.set(CaptureRequest.LENS_FOCUS_DISTANCE,focus);
            }
            // Avoid long exposures while walking. Prefer a variable range if
            // offered, and leave AE in charge of brightness and sensitivity.
            Range<Integer> selected=null;
            var ranges=c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
            if(ranges!=null&&keys.contains(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE)){
                for(var range:ranges){
                    if(range.getUpper()!=30||range.getLower()<20)continue;
                    if(selected==null||Math.abs(range.getLower()-24)<Math.abs(selected.getLower()-24))
                        selected=range;
                }
                if(selected!=null)builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,selected);
            }
            SessionLog.event("lite.cameraPolicy","calibration",calibration,"focusDioptres",focus,
                "intrinsics",c.get(CameraCharacteristics.LENS_INTRINSIC_CALIBRATION),
                "fpsMin",selected==null?null:selected.getLower(),"fpsMax",selected==null?null:selected.getUpper());
            return focus==null&&selected==null?fallback:builder.build();
        }catch(RuntimeException error){
            SessionLog.event("lite.cameraFallback","stage","request","error",error.getClass().getSimpleName());
            return fallback;
        }
    }
    void preferPreviewOnly(){singleStream=true;}
    private void retryPreview(Choice choice,int token,Listener listener,String stage){
        if(!running||token!=generation)return;
        if(!singleStream){
            singleStream=true;
            SessionLog.event("lite.cameraFallback","stage",stage);
            if(session!=null){session.close();session=null;}
            luma.close();
            configure(choice,token,listener);
        }else fail("Configuration caméra refusée",listener);
    }
    private void configure(Choice choice,int token,Listener listener){
        int config=++configurations;
        try{
            CaptureRequest.Builder request=device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            request.addTarget(surface);
            java.util.List<Surface> targets=Collections.singletonList(surface);
            if(!singleStream){
                var map=choice.characteristics().get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                var sz=map==null?null:CameraLuma.select(choice.size(),map.getOutputSizes(android.graphics.ImageFormat.YUV_420_888));
                if(sz!=null){
                    var extra=luma.open(sz);
                    targets=java.util.Arrays.asList(surface,extra);request.addTarget(extra);
                }else singleStream=true;
            }
            int[] af=choice.characteristics().get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
            if(contains(af,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO))
                request.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
            int[] stabilization=choice.characteristics().get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES);
            if(contains(stabilization,CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF))
                request.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_OFF);
            if(Build.VERSION.SDK_INT>=31){
                int[] modes=choice.characteristics().get(CameraCharacteristics.SCALER_AVAILABLE_ROTATE_AND_CROP_MODES);
                if(contains(modes,CaptureRequest.SCALER_ROTATE_AND_CROP_NONE))
                    request.set(CaptureRequest.SCALER_ROTATE_AND_CROP,CaptureRequest.SCALER_ROTATE_AND_CROP_NONE);
            }
            CaptureRequest fallback=request.build();
            CaptureRequest floor=floorRequest(choice.characteristics(),request,fallback);
            device.createCaptureSession(targets,new CameraCaptureSession.StateCallback(){
                @Override public void onConfigured(CameraCaptureSession s){
                    if(config!=configurations||token!=generation||!running){s.close();return;}
                    session=s;
                    var sensor=choice.characteristics().get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
                    var callback=new CameraCaptureSession.CaptureCallback(){
                        private int consecutiveFailures;
                        private boolean auto=floor==fallback;
                        void fallback(String reason){
                            if(auto||token!=generation||currentSessionEnded())return;
                            auto=true;consecutiveFailures=0;
                            SessionLog.event("lite.cameraFallback","stage",reason);
                            try{s.setRepeatingRequest(fallback,this,handler);}
                            catch(CameraAccessException|RuntimeException e){retryPreview(choice,token,listener,"preview");}
                        }
                        private boolean currentSessionEnded(){return session!=s||!running;}
                        @Override public void onCaptureFailed(CameraCaptureSession current,CaptureRequest request,
                                android.hardware.camera2.CaptureFailure failure){
                            if(token!=generation||current!=session||!running)return;
                            if(++consecutiveFailures==4)fallback("frames");
                            else if(consecutiveFailures>=8&&!singleStream)retryPreview(choice,token,listener,"streams");
                            SessionLog.event("lite.captureFailure","number",failure.getFrameNumber(),"reason",failure.getReason());
                        }
                        private float lastFocal;
                        private Rect lastCrop;
                        @Override public void onCaptureCompleted(CameraCaptureSession current,CaptureRequest r,
                                                                 TotalCaptureResult result){
                            if(token!=generation||current!=session||!running)return;
                            consecutiveFailures=0;
                            Float focal=result.get(CaptureResult.LENS_FOCAL_LENGTH);
                            Rect crop=result.get(CaptureResult.SCALER_CROP_REGION);
                            var skew=result.get(CaptureResult.SENSOR_ROLLING_SHUTTER_SKEW);
                            long rows=sensor==null||crop==null?0:ScanWarp.streamSpan(skew,sensor.height(),
                                crop.width(),crop.height(),choice.size().getWidth(),choice.size().getHeight());
                            exposures.add(result.get(CaptureResult.SENSOR_TIMESTAMP),
                                result.get(CaptureResult.SENSOR_EXPOSURE_TIME),skew,rows);
                            SessionLog.event("lite.capture","number",result.getFrameNumber(),
                                "stampNs",result.get(CaptureResult.SENSOR_TIMESTAMP),"focalMm",focal,
                                "crop",crop==null?null:new int[]{crop.left,crop.top,crop.right,crop.bottom},
                                "exposureNs",result.get(CaptureResult.SENSOR_EXPOSURE_TIME),
                                "durationNs",result.get(CaptureResult.SENSOR_FRAME_DURATION),
                                "rollingSkewNs",skew,"previewSkewNs",rows,
                                "iso",result.get(CaptureResult.SENSOR_SENSITIVITY),
                                "afMode",result.get(CaptureResult.CONTROL_AF_MODE),"af",result.get(CaptureResult.CONTROL_AF_STATE),"ae",result.get(CaptureResult.CONTROL_AE_STATE),
                                "focusDioptres",result.get(CaptureResult.LENS_FOCUS_DISTANCE),
                                "stabilization",result.get(CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE),
                                "opticalStabilization",result.get(CaptureResult.LENS_OPTICAL_STABILIZATION_MODE));
                            if(focal==null||focal<=0||crop==null||crop.isEmpty())return;
                            if(lastCrop!=null&&lastCrop.equals(crop)&&Math.abs(lastFocal-focal)<.005)return;
                            lastCrop=new Rect(crop);lastFocal=focal;
                            var c=choice.characteristics();
                            listener.optics(optics(c,choice.size(),c.get(CameraCharacteristics.SENSOR_ORIENTATION),
                                focal,crop,true));
                        }
                    };
                    try{s.setRepeatingRequest(floor,callback,handler);}
                    catch(CameraAccessException|RuntimeException e){
                        if(floor!=fallback)callback.fallback("submit");
                        else retryPreview(choice,token,listener,"submit");
                    }
                }
                @Override public void onConfigureFailed(CameraCaptureSession s){
                    s.close();if(token==generation&&config==configurations)retryPreview(choice,token,listener,"configuration");
                }
            },handler);
        }catch(CameraAccessException|RuntimeException e){if(token==generation)retryPreview(choice,token,listener,"cpu-stream");}
    }
    private static boolean contains(int[] values,int target){if(values!=null)for(int v:values)if(v==target)return true;return false;}
    private void fail(String message,Listener listener){SessionLog.event("lite.cameraError","reason",message);stop();listener.optics(null);listener.error(message);}
    void stop(){
        generation++;configurations++;running=false;exposures.clear();
        if(session!=null){session.close();session=null;}
        if(device!=null){device.close();device=null;}
        luma.close();
        if(surface!=null){surface.release();surface=null;}
    }
}
