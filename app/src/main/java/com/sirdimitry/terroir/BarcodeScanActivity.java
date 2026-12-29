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


/** Focused, live product-code reader. Frames are sampled in RAM, never written to disk. */
@SuppressWarnings("deprecation")
public final class BarcodeScanActivity extends Activity implements SurfaceHolder.Callback {
    private SurfaceView preview;
    private Camera camera;
    private Camera.Size previewSize;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private boolean resumed,done,surfaceReady,torch;
    private int generation,request,frames,hits,rejected,errors;
    private long elapsed,started;
    private String format="";
    private final ScanWindow window=new ScanWindow();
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
        status=new TextView(this);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);status.setText(tr("Наведи камеру на код. Не фотографируй.","Point at the code. No photo needed.","Visez le code sans prendre de photo.","Apunta al código sin hacer una foto.","Inquadra il codice senza fotografare."));status.setGravity(Gravity.CENTER_HORIZONTAL);status.setTextSize(14);status.setTextColor(0xff57564d);top.addView(status);
        FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);root.addView(top,tp);
        LinearLayout bottom=new LinearLayout(this);bottom.setPadding(dip(16),dip(8),dip(16),dip(8));bottom.setGravity(Gravity.CENTER);bottom.setBackgroundColor(0xfff5efe5);
        Button cancel=new Button(this);cancel.setText(tr("Отмена","Cancel","Annuler","Cancelar","Annulla"));cancel.setAllCaps(false);cancel.setOnClickListener(v->{Diagnostics.event("cancel");finish();});bottom.addView(cancel,new LinearLayout.LayoutParams(0,dip(56),1));
        Button flash=new Button(this);flash.setText(tr("Фонарик","Torch","Lampe","Linterna","Torcia"));flash.setAllCaps(false);flash.setOnClickListener(v->switchTorch());bottom.addView(flash,new LinearLayout.LayoutParams(0,dip(56),1));
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row=new LinearLayout(this);row.setBackgroundColor(0xfff5efe5);
        option(row,tr("Повторить","Retry","Réessayer","Reintentar","Riprova"),"retry");
        option(row,tr("Вручную","Manual","Saisie","Manual","Manuale"),"manual");
        option(row,tr("Фото","Photo","Photo","Foto","Foto"),"photo");
        panel.addView(row);panel.addView(bottom);
        root.addView(panel,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));setContentView(root);
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.CAMERA},7);
    }
    private void option(LinearLayout row,String title,String action){
        Button b=new Button(this);b.setTag(action);b.setText(title);b.setAllCaps(false);b.setTextSize(13);b.setMinHeight(dip(48));
        b.setOnClickListener(v->{
            Diagnostics.event(action);
            if(action.equals("retry")){
                releaseCamera();
                if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.CAMERA},7);
                else startIfReady();
            }else{
                done=true;setResult(RESULT_OK,new Intent().putExtra("fallback",action));releaseCamera();finish();
            }
        });
        row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
    }
    private void switchTorch(){Diagnostics.event("torch");Camera c=camera;if(c==null)return;try{Camera.Parameters p=c.getParameters();List<String> f=p.getSupportedFlashModes();if(f!=null&&f.contains(Camera.Parameters.FLASH_MODE_TORCH)){torch=!torch;p.setFlashMode(torch?Camera.Parameters.FLASH_MODE_TORCH:Camera.Parameters.FLASH_MODE_OFF);c.setParameters(p);}}catch(Exception e){Diagnostics.error("torch",e);}}
    @Override protected void onResume(){super.onResume();resumed=true;startIfReady();}
    @Override protected void onPause(){resumed=false;releaseCamera();super.onPause();}
    @Override protected void onDestroy(){releaseCamera();worker.shutdownNow();super.onDestroy();}
    @Override public void surfaceCreated(SurfaceHolder h){surfaceReady=true;startIfReady();}
    @Override public void surfaceChanged(SurfaceHolder h,int f,int w,int he){surfaceReady=true;startIfReady();}
    @Override public void surfaceDestroyed(SurfaceHolder h){surfaceReady=false;releaseCamera();}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] grants){super.onRequestPermissionsResult(r,p,grants);if(r==7){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)startIfReady();else {Diagnostics.event("permission_denied");status.setText(tr("Нет доступа к камере. Можно ввести цифры вручную.","Camera denied. Enter digits manually.","Caméra refusée. Saisissez les chiffres.","Sin cámara. Introduce los dígitos.","Fotocamera negata. Inserisci le cifre."));}}}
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
            started=SystemClock.elapsedRealtime();
            status.setText(tr("Держи весь код в рамке","Keep the whole code in view","Cadrez le code entier","Encuadra todo el código","Inquadra tutto il codice"));
            Diagnostics.event("camera_open");
            camera.setErrorCallback((err,c)->{if(c==camera)failed(new IllegalStateException());});
            main.postDelayed(this::hint,4500);
            focus();nextFrame();
        }catch(Exception e){failed(e);}
    }
    private void hint(){
        if(camera==null||done)return;
        Diagnostics.event("no_result");
        status.setText(tr("Код не прочитан. Убери блики, немного отодвинь бутылку или введи цифры вручную.",
            "No code yet. Avoid glare, move back slightly or enter digits manually.",
            "Code illisible. Évitez les reflets, reculez ou saisissez les chiffres.",
            "Sin lectura. Evita reflejos, aléjate o introduce los dígitos.",
            "Codice non letto. Evita i riflessi, allontanati o digita le cifre."));
    }
    private void focus(){
        Camera c=camera;if(c==null||done)return;
        try{
            String mode=c.getParameters().getFocusMode();
            if("auto".equals(mode)||mode.startsWith("continuous")&&SystemClock.elapsedRealtime()-started>4000){
                c.cancelAutoFocus();
                c.autoFocus((ok,source)->{
                    if(source!=camera)return;
                    Diagnostics.event(ok?"focus_ok":"focus_miss");
                    if(mode.startsWith("continuous"))try{source.cancelAutoFocus();}catch(Exception e){Diagnostics.error("focus",e);}
                });
            }
        }catch(Exception e){Diagnostics.error("focus",e);}
        main.postDelayed(this::focus,2400);
    }
    private void failed(Throwable e){
        Diagnostics.error("camera",e);releaseCamera();
        status.setText(tr("Камера недоступна. Повтори или введи код вручную.","Camera unavailable. Retry or enter manually.","Caméra indisponible. Réessayez ou saisissez le code.","Cámara no disponible. Reintenta o escribe el código.","Fotocamera non disponibile. Riprova o digita il codice."));
    }
    private void nextFrame(){
        Camera c=camera;if(c==null||done||!resumed)return;
        int token=generation,id=++request;
        Runnable timeout=()->{if(token==generation&&id==request)recover(new TimeoutException());};
        main.postDelayed(timeout,1800);
        try{c.setOneShotPreviewCallback((data,source)->{
            if(done||camera!=source||generation!=token||id!=request)return;
            main.removeCallbacks(timeout);request++;
            int w=previewSize.width,h=previewSize.height;
            long time=SystemClock.elapsedRealtime();
            try{worker.execute(()->{
                try{
                    int[] invalid={0};
                    List<String[]> decoded=BottleReader.readFrameAll(data,w,h,invalid);
                    main.post(()->{
                        if(done||!resumed||generation!=token||camera!=source)return;
                        try{
                            errors=0;frames++;elapsed+=SystemClock.elapsedRealtime()-time;rejected+=invalid[0];
                            if(!decoded.isEmpty()){hits++;format=decoded.get(0)[1];}
                            List<String[]> stable=window.confirm(decoded,id,time);
                            if(frames>=20)flush();
                            if(stable.isEmpty()){main.postDelayed(this::nextFrame,65);return;}
                            Intent reply=new Intent();reply.putExtra("barcode",stable.get(0)[0]);reply.putExtra("codeType",stable.get(0)[1]);
                            org.json.JSONArray codes=new org.json.JSONArray();
                            for(String[] item:stable)codes.put(WineStore.obj("barcode",item[0],"codeType",item[1]));
                            reply.putExtra("codes",codes.toString());setResult(RESULT_OK,reply);
                            Diagnostics.event("confirmed");done=true;releaseCamera();finish();
                        }catch(Exception e){recover(e);}
                    });
                }catch(Exception|OutOfMemoryError e){main.post(()->{if(generation==token)recover(e);});}
            });}catch(Exception e){recover(e);}
        });}catch(Exception e){main.removeCallbacks(timeout);recover(e);}
    }
    void recover(Throwable e){
        request++;window.clear();
        if(++errors>=3){failed(e);return;}
        Diagnostics.error("frame",e);main.postDelayed(this::nextFrame,180);
    }
    private void flush(){
        if(frames>0)Diagnostics.frames(frames,hits,rejected,elapsed,format);
        frames=hits=rejected=0;elapsed=0;format="";
    }
    private void releaseCamera(){
        generation++;main.removeCallbacksAndMessages(null);window.clear();flush();errors=0;torch=false;
        Camera c=camera;camera=null;
        if(c!=null){
            try{c.setOneShotPreviewCallback(null);c.stopPreview();}catch(Exception e){Diagnostics.error("stop",e);}
            try{c.release();}catch(Exception e){Diagnostics.error("release",e);}
            Diagnostics.event("camera_close");
        }
    }
}
