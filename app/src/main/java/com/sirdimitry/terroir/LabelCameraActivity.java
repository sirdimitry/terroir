package com.sirdimitry.terroir;

import android.Manifest;
import android.app.Activity;
import java.io.IOException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** Guided capture, followed by a non-destructive local perspective editor. */
@SuppressWarnings("deprecation")
public final class LabelCameraActivity extends Activity implements SurfaceHolder.Callback {
    private static final int PAPER=0xfff5efe5, INK=0xff2d2a27, WINE=0xff792f43;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private FrameLayout stage;
    private SurfaceView surface;
    private TextView status,title;
    private LinearLayout controls;
    private Guide guide;
    private Button torch,shutter;
    private Bitmap source,proof;
    private Camera camera;
    private boolean ready,active,working,shooting,light,back;
    private boolean enhance=true,compare,oval,selected,restoring;
    private static float[] inset(){return new float[]{.18f,.31f,.82f,.31f,.82f,.73f,.18f,.73f};}
    private String outlineHint(){
        return selected?tr("Проверь края бумаги и надписи","Check paper edges and lettering","Vérifiez les bords et le texte","Revisa bordes y texto","Controlla bordi e testo"):
            tr("Коснись бумаги или подвинь углы. Убери из рамки стекло и руки.",
               "Tap the paper or drag the corners. Exclude glass and hands.",
               "Touchez le papier ou déplacez les coins. Évitez le verre et les mains.",
               "Toca la etiqueta o mueve las esquinas. Excluye el vidrio y las manos.",
               "Tocca la carta o sposta gli angoli. Escludi vetro e mani.");
    }
    private void rotateSelection(){
        float[] rotated=new float[8];
        for(int i=0;i<8;i+=2){rotated[(i+2)%8]=1-quad[i+1];rotated[(i+3)%8]=quad[i];}
        quad=rotated;
    }
    private void disableActions(){
        for(int i=0;i<controls.getChildCount();i++){
            LinearLayout row=(LinearLayout)controls.getChildAt(i);
            for(int k=0;k<row.getChildCount();k++){
                View action=row.getChildAt(k);
                if(action instanceof Button){
                    action.setEnabled(false);action.setAlpha(.45f);
                }
            }
        }
    }
    private void locate(float x,float y){
        if(back||working)return;
        float u=x,v=y;
        for(int i=0;x>=0&&i<turns;i++){float old=u;u=v;v=1-old;}
        final float tx=u,ty=v;
        working=true;status.setText("…");Bitmap image=source;
        disableActions();
        worker.execute(()->{
            PaperOutline candidate=null;
            try{candidate=PaperOutline.detect(this,image,tx,ty);}
            catch(RuntimeException|OutOfMemoryError ex){Diagnostics.error("camera",ex);}
            PaperOutline found=candidate;
            main.post(()->{
                if(isDestroyed()||isFinishing())return;
                working=false;
                topArc=bottomArc=0;
                if(found!=null&&!(turns!=0&&found.topArc>0)){topArc=found.topArc;bottomArc=found.bottomArc;quad=found.corners;for(int i=0;i<turns;i++)rotateSelection();oval=found.oval;selected=true;}
                else if(x>=0){
                    float cx=Math.max(.31f,Math.min(.69f,x)),cy=Math.max(.2f,Math.min(.8f,y));
                    quad=new float[]{cx-.3f,cy-.19f,cx+.3f,cy-.19f,cx+.3f,cy+.19f,cx-.3f,cy+.19f,cx-.3f,cy+.19f};
                    selected=false;
                }
                guide.invalidate();controls();status.setText(outlineHint());
            });
        });
    }
    private int warmth,brightness;
    private int lang,turns,session;
    private String original;
    private float topArc,bottomArc;
    private float[] quad=LabelProcessor.bounds();
    private String tr(String... options){return options[lang];}
    private int dp(int d){return Math.round(d*getResources().getDisplayMetrics().density);}
    private String failure(){return tr("Не удалось. Повтори или выбери фото","Try again or choose a photo","Réessayez ou choisissez une photo","Reintenta o elige una foto","Riprova o scegli una foto");}
    private String instruction(){return tr("Перетащи углы к краям этикетки","Drag the corners to the label edges","Ajustez les coins à l’étiquette","Ajusta las esquinas a la etiqueta","Trascina gli angoli sui bordi");}
    private String center(){return tr("Выровняй этикетку по сетке • касание для фокуса","Align with grid • tap to focus","Alignez sur la grille • touchez pour la mise au point","Alinea con la cuadrícula • toca para enfocar","Allinea alla griglia • tocca per mettere a fuoco");}
    private String dim(){return tr("Темно • добавь света без бликов","Low light • add soft light","Trop sombre • ajoutez de la lumière diffuse","Poca luz • usa luz difusa","Poca luce • usa luce diffusa");}
    private String blur(){return tr("Проверь резкость • держи телефон неподвижно","Check sharpness • hold still","Vérifiez la netteté • ne bougez pas","Comprueba el enfoque • no te muevas","Verifica la nitidezza • tieni fermo il telefono");}
    private String adjust(){return tr("Коррекция","Adjust","Correction","Ajuste","Correzione");}
    private TextView text(int size){
        TextView v=new TextView(this);v.setTextColor(INK);v.setTextSize(size);v.setGravity(Gravity.CENTER);
        v.setPadding(dp(6),dp(2),dp(6),dp(2));return v;
    }
    private LinearLayout row(){
        LinearLayout row=new LinearLayout(this);
        controls.addView(row,new LinearLayout.LayoutParams(-1,-2));return row;
    }
    private Button button(LinearLayout row,String tag,String label,boolean primary,Runnable action){
        Button b=new Button(this);b.setTag(tag);b.setAllCaps(false);b.setText(label);
        b.setMinHeight(dp(48));b.setMinimumHeight(dp(48));b.setMinWidth(0);b.setMinimumWidth(0);
        b.setPadding(dp(4),dp(3),dp(4),dp(3));b.setTextSize(14);
        b.setTextColor(primary?Color.WHITE:WINE);
        GradientDrawable bg=new GradientDrawable();bg.setCornerRadius(dp(14));bg.setColor(primary?WINE:0xffebe1d6);
        b.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x33792f43),bg,null));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(4),dp(4),dp(4),dp(4));
        row.addView(b,lp);
        b.setOnClickListener(v->{if(!working&&!shooting&&active)action.run();});return b;
    }
    private void step(LinearLayout line,boolean temperature){
        int value=temperature?warmth:brightness,limit=temperature?6:8;
        String tag=temperature?"temp":"light";
        String name=temperature?tr("Температура","Temperature","Température","Temperatura","Temperatura"):
            tr("Яркость","Brightness","Luminosité","Brillo","Luminosità");
        for(int delta:new int[]{-1,1}){
            if(delta==1){
                TextView caption=text(14);
                caption.setText(name+"  "+(value>0?"+":"")+value);
                line.addView(caption,new LinearLayout.LayoutParams(0,-1,2.4f));
            }
            Button control=button(line,tag+(delta<0?"Down":"Up"),delta<0?"−":"+",false,()->{
                if(temperature)warmth+=delta;else brightness+=delta;
                Diagnostics.event("label_adjust");render(false);
            });
            control.setTextSize(20);control.setContentDescription(name+" "+control.getText());
            control.setEnabled(!compare&&value*delta<limit);
            control.setAlpha(control.isEnabled()?1f:.38f);
        }
    }
    private void proofControls(){
        step(row(),true);step(row(),false);
        LinearLayout actions=row();
        button(actions,"preview",tr("Углы","Corners","Coins","Esquinas","Angoli"),false,()->{
            compare=false;discardProof();controls();status.setText(instruction());
        });
        button(actions,"reset",tr("Сброс","Reset","Réinitialiser","Restablecer","Ripristina"),false,()->{
            warmth=brightness=0;compare=false;render(false);
        });
        button(actions,"compare",compare?tr("После","After","Après","Después","Dopo"):tr("До","Before","Avant","Antes","Prima"),false,()->{
            compare=!compare;render(false);
        });
        Button accept=button(actions,"accept",tr("Готово","Apply","Valider","Aplicar","Applica"),true,()->{
            if(!back&&!selected){compare=false;discardProof();controls();status.setText(outlineHint());return;}
            render(true);
        });
        accept.setEnabled(!compare&&(back||selected));accept.setAlpha(accept.isEnabled()?1f:.4f);
        String hint=compare?tr("До коррекции","Before correction","Avant correction","Antes del ajuste","Prima della correzione"):
            tr("Жёлтый оттенок? Уменьши температуру","Yellow cast? Lower the temperature","Teinte jaune ? Baissez la température","¿Tono amarillo? Baja la temperatura","Tono giallo? Riduci la temperatura");
        status.setText(!back&&!selected?outlineHint():hint);guide.setContentDescription(hint);
    }
    private void controls(){
        controls.removeAllViews();
        if(proof!=null){proofControls();return;}
        LinearLayout first=row(),second=row();
        if(source==null){
            torch=button(first,"flash",tr("Фонарь","Torch","Lampe","Linterna","Torcia"),false,this::torch);
            torch.setEnabled(false);torch.setAlpha(.45f);
            shutter=button(first,"shutter",tr("Снять","Capture","Capturer","Capturar","Scatta"),true,this::capture);
            shutter.setEnabled(false);
            button(first,"gallery",tr("Галерея","Gallery","Galerie","Galería","Galleria"),false,()->fallback("gallery"));
            button(second,"camera",tr("Системная камера","System camera","Caméra système","Cámara del sistema","Fotocamera di sistema"),false,()->fallback("camera"));
        }else{

            button(first,"rotate",tr("Повернуть","Rotate","Tourner","Girar","Ruota"),false,()->{
                Diagnostics.event("label_rotate");
                discardProof();turns=(turns+1)%4;
                if(topArc>0){topArc=bottomArc=0;selected=false;}
                rotateSelection();guide.invalidate();controls();status.setText(instruction());
            });
            button(first,"enhance",adjust()+(enhance?" ✓":" –"),enhance,()->{
                Diagnostics.event("label_adjust");enhance=!enhance;
                controls();
            });
            button(first,"preview",tr("Свет и цвет","Light & color","Lumière","Luz y color","Luce e colore"),false,()->render(false));
            button(second,"retake",tr("Переснять","Retake","Reprendre","Repetir","Ripeti"),false,()->{
                Diagnostics.event("label_retake");discardProof();source=null;original=null;turns=warmth=brightness=0;selected=oval=restoring=false;
                topArc=bottomArc=0;quad=LabelProcessor.bounds();controls();surface.setVisibility(View.VISIBLE);requestCamera();
            });
            if(!back){
                button(second,"shape",oval?tr("Овал ✓","Oval ✓","Ovale ✓","Óvalo ✓","Ovale ✓"):tr("Овал","Oval","Ovale","Óvalo","Ovale"),oval,()->{
                    topArc=bottomArc=0;oval=!oval;guide.invalidate();controls();
                });
                LinearLayout extra=row();
                button(extra,"photoOnly",tr("Сохранить без макета","Photo only","Photo seule","Solo foto","Solo foto"),false,()->{
                    setResult(RESULT_OK,new Intent().putExtra("photo",original).putExtra("original",original).putExtra("paper",""));finish();
                });
                button(extra,"accept",tr("Проверить","Review","Vérifier","Revisar","Verifica"),true,()->{
                    if(!selected){status.setText(outlineHint());return;}
                    render(false);
                });
            }else button(second,"accept",tr("Готово","Use photo","Valider","Usar foto","Usa foto"),true,()->render(true));
        }
        button(second,"cancel",tr("Отмена","Cancel","Annuler","Cancelar","Annulla"),false,this::onBackPressed);
        guide.setContentDescription(source==null?center():proof==null?instruction():adjust());
    }
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        lang=Math.max(0,Arrays.asList("ru","en","fr","es","it").indexOf(getIntent().getStringExtra("lang")));
        back="back".equals(getIntent().getStringExtra("role"));
        Diagnostics.event(back?"label_back":"label_front");
        original=saved==null?getIntent().getStringExtra("original"):saved.getString("original");
        if(saved!=null){
            warmth=saved.getInt("warmth");brightness=saved.getInt("brightness");turns=saved.getInt("turns");enhance=saved.getBoolean("enhance");
            if(original!=null&&LabelProcessor.valid(saved.getFloatArray("quad"))){
                topArc=saved.getFloat("topArc");bottomArc=saved.getFloat("bottomArc");quad=saved.getFloatArray("quad");restoring=true;selected=saved.getBoolean("selected");oval=saved.getBoolean("oval");
            }
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(INK);getWindow().setNavigationBarColor(INK);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(PAPER);
        title=text(18);title.setTypeface(Typeface.SERIF,Typeface.BOLD);
        title.setText(back?tr("02   Контрэтикетка","02   Back label","02   Contre-étiquette","02   Contraetiqueta","02   Retroetichetta"):
            tr("01   Лицевая этикетка","01   Front label","01   Étiquette avant","01   Etiqueta frontal","01   Etichetta frontale"));
        root.addView(title);
        stage=new FrameLayout(this);stage.setBackgroundColor(0xff191817);
        root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        surface=new SurfaceView(this);surface.getHolder().addCallback(this);stage.addView(surface);
        guide=new Guide();stage.addView(guide,new FrameLayout.LayoutParams(-1,-1));
        status=text(14);status.setText(center());status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(status);
        controls=new LinearLayout(this);controls.setOrientation(LinearLayout.VERTICAL);controls.setPadding(dp(4),0,dp(4),dp(4));
        ScrollView scroll=new ScrollView(this){
            @Override protected void onMeasure(int width,int height){
                super.onMeasure(width,MeasureSpec.makeMeasureSpec(Math.round(getResources().getDisplayMetrics().heightPixels*.40f),MeasureSpec.AT_MOST));
            }
        };
        scroll.addView(controls);root.addView(scroll);
        controls();setContentView(root);
        if(original!=null){surface.setVisibility(View.GONE);load(null);}
        else requestCamera();
    }
    private void requestCamera(){
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA},7);
        else start();
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);out.putString("original",original);out.putFloatArray("quad",quad);
        out.putFloat("topArc",topArc);out.putFloat("bottomArc",bottomArc);
        out.putBoolean("selected",selected);out.putBoolean("oval",oval);out.putInt("warmth",warmth);out.putInt("brightness",brightness);out.putBoolean("enhance",enhance);out.putInt("turns",turns);
    }
    @Override public void onConfigurationChanged(Configuration c){
        super.onConfigurationChanged(c);
        if(!shooting){close();stage.post(this::start);}
        guide.invalidate();
    }

    private void fallback(String mode){setResult(RESULT_OK,new Intent().putExtra("fallback",mode));finish();}
    @Override public void onRequestPermissionsResult(int code,String[] permissions,int[] grants){
        super.onRequestPermissionsResult(code,permissions,grants);
        if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)start();
        else status.setText(tr("Нет доступа к камере • выбери фото","Camera denied • choose a photo","Accès refusé • choisissez une photo","Sin permiso • elige una foto","Accesso negato • scegli una foto"));
    }
    @Override protected void onResume(){super.onResume();active=true;start();}
    @Override protected void onPause(){active=false;close();super.onPause();}
    @Override protected void onDestroy(){close();worker.shutdownNow();super.onDestroy();}
    @Override public void surfaceCreated(SurfaceHolder holder){ready=true;start();}
    @Override public void surfaceChanged(SurfaceHolder holder,int f,int w,int h){start();}
    @Override public void surfaceDestroyed(SurfaceHolder holder){ready=false;close();}
    private void close(){
        session++;shooting=false;light=false;
        Camera c=camera;camera=null;
        if(c==null)return;
        try{c.stopPreview();}catch(RuntimeException e){Diagnostics.error("stop",e);}
        try{c.release();}catch(RuntimeException e){Diagnostics.error("release",e);}
        Diagnostics.event("camera_close");
    }
    private void cameraError(Throwable e){
        Diagnostics.error("camera",e);close();status.setText(failure());
        shutter.setText(tr("Повторить","Retry","Réessayer","Reintentar","Riprova"));shutter.setEnabled(true);
    }
    private static Camera.Size size(List<Camera.Size> sizes,int cap,float target){
        Camera.Size best=null;double score=Double.MAX_VALUE;
        for(Camera.Size s:sizes){
            double value=Math.abs(s.width/(double)s.height-target)*2+Math.abs(Math.log(s.width/(double)cap));
            if(s.width>cap)value+=2;
            if(value<score){score=value;best=s;}
        }
        return best;
    }
    private void start(){
        if(!active||!ready||camera!=null||working||original!=null||isFinishing()||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
        try{
            Camera.CameraInfo info=new Camera.CameraInfo();int id=0;
            for(;id<Camera.getNumberOfCameras();id++){
                Camera.getCameraInfo(id,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK)break;
            }
            if(id==Camera.getNumberOfCameras())throw new IOException();
            Camera c=camera=Camera.open(id);
            int degrees=(info.orientation+360-90*getWindowManager().getDefaultDisplay().getRotation())%360;
            c.setDisplayOrientation(degrees);
            Camera.Parameters p=c.getParameters();
            Camera.Size still=size(p.getSupportedPictureSizes(),3264,4f/3);
            Camera.Size view=size(p.getSupportedPreviewSizes(),1440,still.width/(float)still.height);
            p.setRotation(degrees);p.setPictureSize(still.width,still.height);p.setPreviewSize(view.width,view.height);
            p.setJpegQuality(96);
            List<String> modes=p.getSupportedFocusModes();
            if(modes!=null){
                if(modes.contains("continuous-picture"))p.setFocusMode("continuous-picture");
                else if(modes.contains("auto"))p.setFocusMode("auto");
            }
            c.setParameters(p);c.setErrorCallback((err,src)->{if(src==camera)cameraError(new IOException());});
            float ratio=degrees%180==0?view.width/(float)view.height:view.height/(float)view.width;
            int w=Math.min(stage.getWidth(),Math.round(stage.getHeight()*ratio)),h=Math.round(w/ratio);
            if(w>0)surface.setLayoutParams(new FrameLayout.LayoutParams(w,h,Gravity.CENTER));
            c.setPreviewDisplay(surface.getHolder());c.startPreview();
            Diagnostics.event("camera_open");
            boolean flash=p.getSupportedFlashModes()!=null&&p.getSupportedFlashModes().contains("torch");
            torch.setEnabled(flash);torch.setAlpha(flash?1:.45f);
            shutter.setEnabled(true);stage.post(()->{stage.requestLayout();controls.requestLayout();});status.setText(center());
            guide.invalidate();inspect(c);
            if("auto".equals(p.getFocusMode()))focus();
        }catch(Exception e){cameraError(e);}
    }
    private void inspect(Camera c){
        if(c!=camera||shooting)return;
        try{c.setOneShotPreviewCallback((data,src)->{
            if(src!=camera||shooting||data==null)return;
            long total=0;int samples=0;
            for(int i=0;i<data.length/2;i+=239){total+=data[i]&255;samples++;}
            if(total<samples*58)status.setText(dim());
            else if(status.getText().equals(dim()))status.setText(center());
            main.postDelayed(()->inspect(src),1600);
        });}catch(RuntimeException e){Diagnostics.error("camera",e);}
    }
    private void torch(){
        if(camera==null)return;
        try{
            Camera.Parameters p=camera.getParameters();p.setFlashMode(light?"off":"torch");camera.setParameters(p);
            light=!light;torch.setText(tr("Фонарь","Torch","Lampe","Linterna","Torcia")+(light?" ✓":""));Diagnostics.event("torch");
        }catch(Exception e){Diagnostics.error("torch",e);status.setText(failure());}
    }
    private void focus(){
        if(shooting||camera==null)return;
        try{
            camera.cancelAutoFocus();
            camera.autoFocus((ok,c)->{
                if(camera!=c||shooting)return;
                status.setText(ok?center():blur());Diagnostics.event(ok?"focus_ok":"focus_miss");
                main.postDelayed(()->{if(camera==c&&!shooting)try{c.cancelAutoFocus();}catch(RuntimeException e){Diagnostics.error("focus",e);}},1800);
            });
        }catch(Exception e){Diagnostics.error("focus",e);}
    }
    private void capture(){
        if(camera==null){requestCamera();return;}
        shooting=true;int token=session;status.setText("…");
        main.postDelayed(()->{if(token==session&&shooting)cameraError(new TimeoutException());},7500);
        try{
            camera.takePicture(null,null,(data,c)->{
                if(camera!=c||token!=session||!shooting)return;
                if(data==null){cameraError(new IOException());return;}
                close();surface.setVisibility(View.GONE);load(data);
            });
        }catch(Exception e){cameraError(e);}
    }
    private void load(byte[] data){
        working=true;status.setText("…");String existing=original;
        worker.execute(()->{
            try{
                String url=data==null?existing:LabelProcessor.store(this,data,null);
                Bitmap image=LabelProcessor.decode(this,Uri.fromFile(LabelProcessor.local(this,url)));
                int quality=LabelProcessor.quality(image);
                main.post(()->{
                    if(isDestroyed()||isFinishing()){image.recycle();return;}
                    working=false;original=url;source=image;
                    if(!back&&!restoring)quad=inset();
                    controls();guide.invalidate();
                    if(!back&&!restoring){locate(-1,-1);return;}
                    status.setText((quality==1?dim()+"\n":quality==2?blur()+"\n":"")+instruction());
                });
            }catch(Exception|OutOfMemoryError e){
                Diagnostics.error("camera",e);
                main.post(()->{
                    if(isDestroyed()||isFinishing())return;
                    working=false;original=null;surface.setVisibility(View.VISIBLE);start();status.setText(failure());
                });
            }
        });
    }
    @Override public void onBackPressed(){
        if(proof!=null){
            if(!working){compare=false;discardProof();controls();status.setText(instruction());}
        }else{Diagnostics.event("cancel");setResult(RESULT_CANCELED);finish();}
    }
    private void discardProof(){proof=null;guide.invalidate();}
    private void render(boolean save){
        working=true;disableActions();status.setText("…");
        float[] q=quad.clone();
        // Map oriented corners back to the original axes; the homography performs the rotation too.
        for(int i=0;i<8;i+=2)for(int j=0;j<turns;j++){
            float x=q[i];q[i]=q[i+1];q[i+1]=1-x;
        }
        Bitmap input=source,cached=save?proof:null;boolean correct=enhance&&!compare;
        int temp=compare?0:warmth,lightness=compare?0:brightness;
        long start=SystemClock.elapsedRealtime();Diagnostics.task("crop","start",0);
        worker.execute(()->{
            try{
                Bitmap out=cached==null?LabelProcessor.crop(input,q,correct,temp,lightness,topArc,bottomArc):cached;
                String url=save?LabelProcessor.store(this,null,out):null;
                Diagnostics.task("crop","end",SystemClock.elapsedRealtime()-start);
                main.post(()->{
                    if(isDestroyed()||isFinishing())return;
                    working=false;
                    if(save){
                        Diagnostics.event("label_accepted");
                        setResult(RESULT_OK,new Intent().putExtra("photo",url).putExtra("original",original).putExtra("paper",back?"":oval?"oval":"rect"));finish();
                    }else{
                        proof=out;guide.invalidate();controls();
                    }
                });
            }catch(Exception|OutOfMemoryError e){
                Diagnostics.error("camera",e);Diagnostics.task("crop","error",SystemClock.elapsedRealtime()-start);
                main.post(()->{
                    if(isDestroyed()||isFinishing())return;
                    working=false;compare=false;discardProof();controls();status.setText(failure());
                });
            }
        });
    }
    private final class Guide extends View {
        final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final RectF rect=new RectF();
        int drag=-1;
        Guide(){super(LabelCameraActivity.this);setTag("corners");setFocusable(true);setClickable(true);}
        float x(int i){return rect.left+quad[i]*rect.width();}
        float y(int i){return rect.top+quad[i+1]*rect.height();}
        @Override public boolean performClick(){super.performClick();if(source==null)focus();return true;}
        @Override public boolean onTouchEvent(MotionEvent event){
            if(working||shooting||proof!=null)return false;
            if(source==null)return super.onTouchEvent(event);
            if(rect.isEmpty())return false;
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    drag=-1;double distance=dp(36);
                    for(int i=0;i<8;i+=2){
                        double near=Math.hypot(event.getX()-x(i),event.getY()-y(i));
                        if(near<distance){drag=i;distance=near;}
                    }
                    break;
                case MotionEvent.ACTION_MOVE:
                    if(drag>=0){
                        float[] next=quad.clone();
                        next[drag]=Math.min(1,Math.max(0,(event.getX()-rect.left)/rect.width()));
                        next[drag+1]=Math.min(1,Math.max(0,(event.getY()-rect.top)/rect.height()));
                        if(LabelProcessor.valid(next)){quad=next;selected=true;invalidate();status.setText(instruction());}
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if(drag<0&&rect.contains(event.getX(),event.getY())&&!back)
                        locate((event.getX()-rect.left)/rect.width(),(event.getY()-rect.top)/rect.height());
                    drag=-1;invalidate();break;
                case MotionEvent.ACTION_CANCEL:drag=-1;invalidate();break;
            }
            return true;
        }
        @Override protected void onDraw(Canvas c){
            int w=getWidth(),h=getHeight();if(w<1||h<1)return;
            pen.setStyle(Paint.Style.STROKE);pen.setColor(PAPER);pen.setStrokeWidth(dp(1));
            if(source==null){
                float rw=Math.min(w*.8f,h*.79f),rh=Math.min(h*.78f,rw*1.22f);
                rect.set((w-rw)/2,(h-rh)/2,(w+rw)/2,(h+rh)/2);
                c.save();c.clipOutRect(rect);c.drawColor(0x55000000);c.restore();
                pen.setShadowLayer(dp(2),0,0,0xcc000000);
                c.drawRoundRect(rect,dp(9),dp(9),pen);
                pen.setColor(0x99ffffff);
                for(int k=1;k<=2;k++){
                    float cx=rect.left+rw*k/3,cy=rect.top+rh*k/3;
                    c.drawLine(rect.left,cy,rect.right,cy,pen);c.drawLine(cx,rect.top,cx,rect.bottom,pen);
                }
                pen.setStrokeWidth(dp(2));pen.setColor(0xffffb1c2);
                c.drawLine(w/2f-dp(18),h/2f,w/2f+dp(18),h/2f,pen);pen.clearShadowLayer();return;
            }
            Bitmap image=proof==null?source:proof;
            int angle=proof==null?turns:0;
            int iw=image.getWidth(),ih=image.getHeight();
            float pad=proof==null?dp(22):dp(4);
            float scale=Math.min((w-2*pad)/(angle%2==0?iw:ih),(h-2*pad)/(angle%2==0?ih:iw));
            if(scale<=0)return;
            Matrix m=new Matrix();m.setTranslate(-iw/2f,-ih/2f);m.postRotate(angle*90);m.postScale(scale,scale);m.postTranslate(w/2f,h/2f);
            rect.set(0,0,iw,ih);m.mapRect(rect);pen.setAlpha(255);
            c.save();
            if(proof!=null&&oval){Path border=new Path();border.addOval(rect,Path.Direction.CW);c.clipPath(border);}
            c.drawBitmap(image,m,pen);c.restore();
            if(proof!=null)return;
            Path path=new Path();path.moveTo(x(0),y(0));
            for(int i=2;i<8;i+=2)path.lineTo(x(i),y(i));path.close();
            if(oval||topArc>0){
                Matrix ovalMatrix=new Matrix();
                if(ovalMatrix.setPolyToPoly(new float[]{0,0,1,0,1,1,0,1},0,
                    new float[]{x(0),y(0),x(2),y(2),x(4),y(4),x(6),y(6)},0,4)){
                    path.reset();
                    if(oval)path.addOval(0,0,1,1,Path.Direction.CW);
                    else{
                        path.moveTo(0,topArc*PaperOutline.bend(0));
                        for(int i=1;i<=80;i++)path.lineTo(i/80f,topArc*PaperOutline.bend(i/80f));
                        for(int i=80;i>=0;i--)path.lineTo(i/80f,1-bottomArc*PaperOutline.bend(i/80f));
                        path.close();
                    }
                    path.transform(ovalMatrix);
                }
            }
            c.save();c.clipOutPath(path);c.drawColor(0x88000000);c.restore();
            pen.setColor(0xfffda2af);pen.setStrokeWidth(dp(2));c.drawPath(path,pen);
            for(int i=0;i<8;i+=2){
                pen.setStyle(Paint.Style.FILL);pen.setColor(i==drag?WINE:PAPER);c.drawCircle(x(i),y(i),dp(10),pen);
                pen.setStyle(Paint.Style.STROKE);pen.setColor(i==drag?PAPER:WINE);c.drawCircle(x(i),y(i),dp(10),pen);
            }
        }
    }
}
