package com.sirdimitry.terroir;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.Camera;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Focused, live product-code reader. Frames are sampled in RAM, never written to disk. */
@SuppressWarnings("deprecation")
public final class BarcodeScanActivity extends Activity implements SurfaceHolder.Callback {
    private SurfaceView preview;
    private Camera camera;
    private Camera.Size previewSize;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final AtomicBoolean reading=new AtomicBoolean();
    private boolean resumed,done,surfaceReady,torch;
    private int generation;
    private final Map<String,Integer> sightings=new HashMap<>();
    private int frames;
    static List<String[]> confirm(List<String[]> decoded,Map<String,Integer> seen){
        Map<String,Integer> next=new HashMap<>();List<String[]> stable=new ArrayList<>();
        for(String[] item:decoded){
            String key=item[0].isEmpty()?item[1]:String.format(Locale.ROOT,"%14s",item[0]).replace(' ','0');
            if(next.containsKey(key))continue;
            int n=seen.getOrDefault(key,0)+1;next.put(key,n);
            if(n>=3)stable.add(item);
        }
        seen.clear();seen.putAll(next);
        stable.sort(Comparator.comparingInt(x->x[0].isEmpty()?2:x[1].contains("DATA_MATRIX")||x[1].contains("EAN_13")||x[1].contains("UPC_A")?0:1));
        return stable;
    }
    private TextView status;
    private String lang="ru";
    private int dip(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private String tr(String ru,String en,String fr,String es,String it){switch(lang){case "en":return en;case "fr":return fr;case "es":return es;case "it":return it;default:return ru;}}
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        String l=getIntent().getStringExtra("lang");if(l!=null)lang=l;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().setStatusBarColor(0xff2d2a27);getWindow().setNavigationBarColor(0xff2d2a27);
        FrameLayout root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);
        preview=new SurfaceView(this);root.addView(preview,new FrameLayout.LayoutParams(-1,-1));preview.getHolder().addCallback(this);
        View guide=new View(this){Paint p=new Paint(3);@Override protected void onDraw(Canvas c){super.onDraw(c);float left=getWidth()*.08f,right=getWidth()*.92f,top=getHeight()*.36f,bottom=getHeight()*.64f; p.setStyle(Paint.Style.FILL);p.setColor(0x66000000);c.drawRect(0,0,getWidth(),top,p);c.drawRect(0,bottom,getWidth(),getHeight(),p);c.drawRect(0,top,left,bottom,p);c.drawRect(right,top,getWidth(),bottom,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dip(2));p.setColor(0xffe6dfc9);c.drawRect(left,top,right,bottom,p);p.setColor(0xffb56e7c);c.drawLine(left+dip(5),(top+bottom)/2,right-dip(5),(top+bottom)/2,p);}};
        root.addView(guide,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout top=new LinearLayout(this);top.setOrientation(LinearLayout.VERTICAL);top.setBackgroundColor(0xfff5efe5);top.setPadding(dip(16),dip(8),dip(16),dip(12));
        TextView title=new TextView(this);title.setText(tr("Сканер штрихкода","Barcode scanner","Scanner de codes","Escáner de códigos","Scanner codici"));title.setTextColor(0xff2d2a27);title.setTextSize(20);title.setGravity(Gravity.CENTER_HORIZONTAL);top.addView(title);
        status=new TextView(this);status.setText(tr("Наведи камеру на код. Не фотографируй.","Point at the code. No photo needed.","Visez le code sans prendre de photo.","Apunta al código sin hacer una foto.","Inquadra il codice senza fotografare."));status.setGravity(Gravity.CENTER_HORIZONTAL);status.setTextSize(14);status.setTextColor(0xff57564d);top.addView(status);
        FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);root.addView(top,tp);
        LinearLayout bottom=new LinearLayout(this);bottom.setPadding(dip(16),dip(8),dip(16),dip(8));bottom.setGravity(Gravity.CENTER);bottom.setBackgroundColor(0xfff5efe5);
        Button cancel=new Button(this);cancel.setText(tr("Отмена","Cancel","Annuler","Cancelar","Annulla"));cancel.setAllCaps(false);cancel.setOnClickListener(v->finish());bottom.addView(cancel,new LinearLayout.LayoutParams(0,dip(56),1));
        Button flash=new Button(this);flash.setText(tr("Фонарик","Torch","Lampe","Linterna","Torcia"));flash.setAllCaps(false);flash.setOnClickListener(v->switchTorch());bottom.addView(flash,new LinearLayout.LayoutParams(0,dip(56),1));
        root.addView(bottom,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));setContentView(root);
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.CAMERA},7);
    }
    private void switchTorch(){Camera c=camera;if(c==null)return;try{Camera.Parameters p=c.getParameters();List<String> f=p.getSupportedFlashModes();if(f!=null&&f.contains(Camera.Parameters.FLASH_MODE_TORCH)){torch=!torch;p.setFlashMode(torch?Camera.Parameters.FLASH_MODE_TORCH:Camera.Parameters.FLASH_MODE_OFF);c.setParameters(p);}}catch(Exception ignored){}}
    @Override protected void onResume(){super.onResume();resumed=true;startIfReady();}
    @Override protected void onPause(){resumed=false;releaseCamera();super.onPause();}
    @Override protected void onDestroy(){releaseCamera();worker.shutdownNow();super.onDestroy();}
    @Override public void surfaceCreated(SurfaceHolder h){surfaceReady=true;startIfReady();}
    @Override public void surfaceChanged(SurfaceHolder h,int f,int w,int he){surfaceReady=true;startIfReady();}
    @Override public void surfaceDestroyed(SurfaceHolder h){surfaceReady=false;releaseCamera();}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] grants){super.onRequestPermissionsResult(r,p,grants);if(r==7){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)startIfReady();else status.setText(tr("Нет доступа к камере. Можно ввести цифры вручную.","Camera denied. Enter digits manually.","Caméra refusée. Saisissez les chiffres.","Sin cámara. Introduce los dígitos.","Fotocamera negata. Inserisci le cifre."));}}
    private void startIfReady(){
        if(!resumed||!surfaceReady||camera!=null||done||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
        try{
            int id=-1;Camera.CameraInfo info=new Camera.CameraInfo();
            for(int i=0;i<Camera.getNumberOfCameras();i++){Camera.getCameraInfo(i,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){id=i;break;}}
            if(id<0)throw new IllegalStateException("Rear camera unavailable");
            Camera.getCameraInfo(id,info);camera=Camera.open(id);
            Camera.Parameters p=camera.getParameters();
            int display=getWindowManager().getDefaultDisplay().getRotation();int degrees=display==Surface.ROTATION_90?90:display==Surface.ROTATION_180?180:display==Surface.ROTATION_270?270:0;
            camera.setDisplayOrientation((info.orientation-degrees+360)%360);
            Camera.Size optimal=null;
            for(Camera.Size v:p.getSupportedPreviewSizes())if(v.width<=1920&&v.height<=1440&&(optimal==null||v.width*v.height>optimal.width*optimal.height))optimal=v;
            if(optimal!=null)p.setPreviewSize(optimal.width,optimal.height);
            p.setPreviewFormat(ImageFormat.NV21);
            List<String> focus=p.getSupportedFocusModes();
            if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            else if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
            else if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_AUTO))p.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO);
            camera.setParameters(p);previewSize=camera.getParameters().getPreviewSize();
            camera.setPreviewDisplay(preview.getHolder());camera.startPreview();
            if(Camera.Parameters.FOCUS_MODE_AUTO.equals(camera.getParameters().getFocusMode()))try{camera.autoFocus((ok,c)->{});}catch(Exception ignored){}
            nextFrame();
        }catch(Exception e){releaseCamera();status.setText(tr("Камера недоступна. Введи цифры вручную.","Camera unavailable. Enter digits manually.","Caméra indisponible.","Cámara no disponible.","Fotocamera non disponibile."));}
    }
    private void nextFrame(){
        Camera c=camera;if(c==null||done||!resumed)return;
        int token=generation;
        try{c.setOneShotPreviewCallback((data,source)->{
            if(done||camera!=source||generation!=token||!reading.compareAndSet(false,true))return;
            int w=previewSize.width,h=previewSize.height;
            worker.execute(()->{
                List<String[]> result=new ArrayList<>();try{result=BottleReader.readFrameAll(data,w,h);}catch(Exception ignored){}
                final List<String[]> decoded=result;
                main.post(()->{reading.set(false);if(done||!resumed||generation!=token||camera!=source){if(!done&&resumed&&camera!=null)nextFrame();return;}List<String[]> stable=confirm(decoded,sightings);if(!stable.isEmpty()){
                    done=true;Intent reply=new Intent();reply.putExtra("barcode",stable.get(0)[0]);reply.putExtra("codeType",stable.get(0)[1]);org.json.JSONArray codes=new org.json.JSONArray();for(String[] item:stable)codes.put(WineStore.obj("barcode",item[0],"codeType",item[1]));reply.putExtra("codes",codes.toString());setResult(RESULT_OK,reply);releaseCamera();finish();
                }else{main.postDelayed(this::nextFrame,90);}});
            });
        });}catch(Exception ignored){}
    }
    private void releaseCamera(){generation++;sightings.clear();Camera c=camera;camera=null;if(c!=null){try{c.setOneShotPreviewCallback(null);c.stopPreview();}catch(Exception ignored){}try{c.release();}catch(Exception ignored){}}}
}
