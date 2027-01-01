package com.sirdimitry.terroir;
import android.app.*;import android.os.*;import android.content.*;import android.net.Uri;import android.graphics.*;import android.provider.MediaStore;import android.webkit.*;import org.json.*;import java.io.*;import java.util.*;import java.util.concurrent.*;
import com.google.zxing.*;import com.google.zxing.common.HybridBinarizer;import com.googlecode.tesseract.android.TessBaseAPI;

public class MainActivity extends Activity {
 WebView w; boolean lastIme=false; static WineStore db; static final ExecutorService exec=Executors.newSingleThreadExecutor(), net=Executors.newSingleThreadExecutor(), artExec=Executors.newFixedThreadPool(2); private static final ExecutorService visualExec=Executors.newSingleThreadExecutor();private static final java.util.concurrent.atomic.AtomicLong visualGeneration=new java.util.concurrent.atomic.AtomicLong();private static final java.util.concurrent.atomic.AtomicBoolean visualBusy=new java.util.concurrent.atomic.AtomicBoolean(); private static final ExecutorService updateExec=Executors.newSingleThreadExecutor();private static long lastUpdateAttempt=-1;private static volatile JSONObject pendingRelease=new JSONObject();private static volatile boolean updateRunning=false;private static volatile java.lang.ref.WeakReference<MainActivity> updateActivity=new java.lang.ref.WeakReference<>(null);private static volatile String dismissedRelease="";private static final ArrayList<ManualRelease> releaseWaiters=new ArrayList<>();private boolean foreground=false;private android.net.ConnectivityManager.NetworkCallback shelfNetwork;private static String validatedNetwork=""; String pickSource="", photoReq="", liveBarcodeReq=""; boolean scanPicture; final File capture(){return new File(getCacheDir(),"capture.jpg");}
 @Override public void onCreate(Bundle b){super.onCreate(b);Diagnostics.init(getApplicationContext());getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);getWindow().setStatusBarColor(0xfff5efe5);getWindow().setNavigationBarColor(0xfff5efe5);getWindow().getDecorView().setSystemUiVisibility(0x2000|0x10);synchronized(MainActivity.class){if(db==null)db=new WineStore(getApplicationContext());}w=new WebView(this);w.setBackgroundColor(0xfff5efe5);w.getSettings().setJavaScriptEnabled(true);w.getSettings().setDomStorageEnabled(false);w.getSettings().setAllowFileAccess(false);w.getSettings().setAllowContentAccess(false);w.getSettings().setTextZoom(Math.max(100,Math.round(getResources().getConfiguration().fontScale*100)));w.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
  w.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}@Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){Uri u=r.getUrl();if("terroir.local".equals(u.getHost())&&u.getPath()!=null&&u.getPath().startsWith("/photo/")){String id=u.getLastPathSegment();if(id!=null&&id.matches("[0-9a-f-]+\\.jpg"))try{return new WebResourceResponse("image/jpeg",null,new FileInputStream(new File(getFilesDir(),"photos/"+id)));}catch(Exception ignored){}}if("terroir.local".equals(u.getHost())&&u.getPath()!=null&&u.getPath().startsWith("/art/")){String name=u.getLastPathSegment();if(name!=null&&name.matches("[0-9a-f-]+\\.png"))try{return new WebResourceResponse("image/png",null,new FileInputStream(new File(getFilesDir(),"bottle-art/"+name)));}catch(Exception ignored){}}return null;}});w.setWebChromeClient(new WebChromeClient());w.addJavascriptInterface(new Bridge(),"Terroir");setContentView(w);w.getViewTreeObserver().addOnGlobalLayoutListener(()->reportKeyboard());w.loadUrl("file:///android_asset/index.html");
 }
 @Override protected void onResume(){super.onResume();Diagnostics.event("resume");foreground=true;if(w!=null)w.evaluateJavascript("window.shelfForeground=true",null);updateActivity=new java.lang.ref.WeakReference<>(this);checkReleaseOnResume();notifyRelease();registerShelfNetwork();notifyShelfJobs();}
 @Override protected void onPause(){Diagnostics.event("pause");foreground=false;visualExec.execute(VisualMatcher::closeWhenIdle);if(w!=null)w.evaluateJavascript("window.shelfForeground=false;if(window.persistUiDraft)window.persistUiDraft()",null);unregisterShelfNetwork();if(updateActivity.get()==this)updateActivity=new java.lang.ref.WeakReference<>(null);super.onPause();}
 private void notifyShelfJobs(){notifyShelfJobs(false);}
 private void notifyShelfJobs(boolean restored){if(foreground&&w!=null)w.post(()->{if(foreground&&w!=null)w.evaluateJavascript("if(window.resumePendingShelf)window.resumePendingShelf("+restored+")",null);});}
 private void registerShelfNetwork(){if(shelfNetwork!=null)return;try{android.net.ConnectivityManager c=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);shelfNetwork=new android.net.ConnectivityManager.NetworkCallback(){@Override public void onCapabilitiesChanged(android.net.Network network,android.net.NetworkCapabilities caps){if(!caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)){if(network.toString().equals(validatedNetwork))validatedNetwork="";return;}String id=network.toString();if(!id.equals(validatedNetwork)){validatedNetwork=id;runOnUiThread(()->notifyShelfJobs(true));}}@Override public void onLost(android.net.Network network){if(network.toString().equals(validatedNetwork))validatedNetwork="";}};c.registerDefaultNetworkCallback(shelfNetwork);}catch(Exception e){shelfNetwork=null;}}
 private void unregisterShelfNetwork(){if(shelfNetwork==null)return;try{android.net.ConnectivityManager c=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);c.unregisterNetworkCallback(shelfNetwork);}catch(Exception ignored){}shelfNetwork=null;}
 private static JSONObject visibleRelease(){return dismissedRelease.equals(pendingRelease.optString("version"))?new JSONObject():pendingRelease;}
 private void notifyRelease(){if(foreground&&w!=null&&!isFinishing())w.post(()->{if(foreground&&w!=null&&!isFinishing())w.evaluateJavascript("if(window.nativeReleaseAvailable)window.nativeReleaseAvailable("+visibleRelease().toString()+")",null);});}
 private static final class ManualRelease {final java.lang.ref.WeakReference<MainActivity> activity;final String id;ManualRelease(MainActivity a,String id){activity=new java.lang.ref.WeakReference<>(a);this.id=id;}}
 private void checkReleaseOnResume(){requestRelease(false,null);}
 private void requestRelease(boolean manual,String id){
    long now=SystemClock.elapsedRealtime();
    synchronized(MainActivity.class){if(manual)releaseWaiters.add(new ManualRelease(this,id));if(!ReleaseChecker.shouldStart(lastUpdateAttempt,now,updateRunning,manual))return;lastUpdateAttempt=now;updateRunning=true;}
    updateExec.execute(()->{
       JSONObject found=null;String installed="";
       try{installed=getPackageManager().getPackageInfo(getPackageName(),0).versionName;found=ReleaseChecker.fetch(installed);}catch(Exception ignored){}
       JSONObject outcome;try{outcome=ReleaseChecker.manualResult(found,installed);}catch(JSONException ignored){outcome=WineStore.obj("status","error");}final JSONObject result=outcome;
       ArrayList<ManualRelease> waiting;
       synchronized(MainActivity.class){if(found!=null)pendingRelease=found;updateRunning=false;waiting=new ArrayList<>(releaseWaiters);releaseWaiters.clear();}
       MainActivity active=updateActivity.get();if(active!=null)active.runOnUiThread(active::notifyRelease);
       for(ManualRelease request:waiting){MainActivity a=request.activity.get();if(a!=null&&!a.isFinishing()&&!a.isDestroyed())a.finish(request.id,result);}
    });
 }
 void reportKeyboard(){if(w==null)return;boolean visible;if(Build.VERSION.SDK_INT>=30){android.view.WindowInsets in=w.getRootWindowInsets();if(in==null)return;visible=in.isVisible(android.view.WindowInsets.Type.ime());}else{Rect r=new Rect();w.getWindowVisibleDisplayFrame(r);visible=w.getRootView().getHeight()-r.bottom>100*getResources().getDisplayMetrics().density;}if(visible==lastIme)return;lastIme=visible;w.post(()->w.evaluateJavascript("if(window.nativeKeyboard)window.nativeKeyboard("+lastIme+")",null));}
 void emit(String method,String id,Object value){String js="window."+method+"("+JSONObject.quote(id)+","+ (value instanceof JSONObject||value instanceof JSONArray?value.toString():JSONObject.quote(String.valueOf(value)))+")";runOnUiThread(()->w.evaluateJavascript(js,null));}
 void finish(String id,Object obj){emit("nativeDone",id,obj);}void fail(String id,Exception e){Diagnostics.error("bridge",e);String m=e.getMessage();if(e instanceof android.database.sqlite.SQLiteDatabaseLockedException)m="Справочник занят обновлением. Подождите несколько секунд.";if(e instanceof java.net.UnknownHostException)m="Нет соединения с источником. Локальные данные сохранены.";if(m==null)m=e.getClass().getSimpleName();emit("nativeFail",id,m);}void progress(String id,int p,String t){emit("nativeProgress",id,WineStore.obj("percent",String.valueOf(p),"text",t));}
 void work(String id,Runnable r){exec.execute(()->{try{r.run();}catch(Throwable e){fail(id,e instanceof Exception?(Exception)e:new IOException("Ошибка обработки"));}});}
 interface Job{Object run()throws Exception;}
 void task(String id,Job j){exec.execute(()->{try{finish(id,j.run());}catch(Exception e){fail(id,e);}catch(OutOfMemoryError e){fail(id,new IOException("Недостаточно памяти для обработки файла"));}});}
 void artTask(String id,Job j){artExec.execute(()->{try{finish(id,j.run());}catch(Exception e){fail(id,e);}catch(OutOfMemoryError e){fail(id,new IOException("Image too large"));}});}
 void networkTask(String id,Job j){net.execute(()->{try{finish(id,j.run());}catch(Exception e){fail(id,e);}});}
 String timedOcr(Bitmap image,boolean known,boolean both)throws Exception{
    long start=SystemClock.elapsedRealtime();Diagnostics.task("ocr","start",0);
    try{
       String text=known?ocrWithKnownGtin(image):both?ocrBoth(image):ocr(image);
       Diagnostics.task("ocr","end",SystemClock.elapsedRealtime()-start);return text;
    }catch(Exception|LinkageError|OutOfMemoryError e){
       Diagnostics.error("ocr",e);Diagnostics.task("ocr","error",SystemClock.elapsedRealtime()-start);
       throw new IOException("OCR");
    }
 }
 private String labelRequest="",labelSide="unknown";
 private void cancelled(String id,String side){
    Diagnostics.label(side,"cancelled",false,false);
    emit("nativeFail",id,"Отменено");
 }
 class Bridge {
 @JavascriptInterface public void labelState(String side,String outcome,boolean front,boolean back){
    Diagnostics.label(side,outcome,front,back);
 }
 @JavascriptInterface public void labelCapture(String id,String side,String lang,String original){
    runOnUiThread(()->{
        try{
            labelRequest=id;labelSide="back".equals(side)?"back":"front";
            startActivityForResult(new Intent(MainActivity.this,LabelCameraActivity.class)
              .putExtra("role",labelSide).putExtra("lang",lang).putExtra("original",original.isEmpty()?null:original),46);
        }catch(Exception e){fail(id,e);}
    });
 }

 @JavascriptInterface public void traceUi(String page,String action){Diagnostics.ui(page,action);}
 @JavascriptInterface public void traceTask(String method,String phase,long ms){Diagnostics.task(method,phase,ms);}
 @JavascriptInterface public String reportDraft(){
    SharedPreferences p=Report.prefs(MainActivity.this);
    return Diagnostics.obj("email",p.getString("recipient",""),"text",p.getString("description",""),"time",p.getLong("time",System.currentTimeMillis())).toString();
 }
 @JavascriptInterface public boolean draftReport(String email,String text,long time){
    if(email==null||text==null||email.length()>254||text.length()>4000)return false;
    Report.prefs(MainActivity.this).edit().putString("recipient",email).putString("description",text).putLong("time",time).apply();
    return true;
 }
 @JavascriptInterface public void report(String id,String op,long time){Report.run(MainActivity.this,id,op,time);}

 @JavascriptInterface public void checkRelease(String id){requestRelease(true,id);}
 @JavascriptInterface public String appVersion(){try{String v=getPackageManager().getPackageInfo(getPackageName(),0).versionName;return v==null?"":v;}catch(Exception ignored){return "";}}
 @JavascriptInterface public String currentRelease(){return visibleRelease().toString();}
 @JavascriptInterface public void dismissRelease(String version){if(version.equals(pendingRelease.optString("version")))dismissedRelease=version;}
 @JavascriptInterface public String commitBottle(String data,String op,boolean isNew){try{return ShelfJournal.commit(getSharedPreferences("private",0),new JSONObject(data),op,isNew);}catch(Exception e){return "";}}
 @JavascriptInterface public String outstandingShelfJobs(){try{return ShelfJournal.outstanding(getSharedPreferences("private",0)).toString();}catch(Exception e){return "[]";}}
 @JavascriptInterface public String completeShelfJob(String op,String type,String data){try{return ShelfJournal.complete(getSharedPreferences("private",0),op,type,new JSONObject(data));}catch(Exception e){return "";}}
 @JavascriptInterface public void failShelfJob(String op,String reason){try{ShelfJournal.fail(getSharedPreferences("private",0),op,reason);}catch(Exception ignored){}}
 @JavascriptInterface public String getShelf(){return getSharedPreferences("private",0).getString("shelf","[]");}
 @JavascriptInterface public boolean saveShelf(String data){try{JSONArray a=new JSONArray(data);if(a.length()>10000||data.length()>5000000)return false;return getSharedPreferences("private",0).edit().putString("shelf",a.toString()).commit();}catch(Exception e){return false;}}
 @JavascriptInterface public String getUiDraft(){return getSharedPreferences("private",0).getString("draft_v1","{}");}
 @JavascriptInterface public boolean saveUiDraft(String data){try{if(data.length()>1000000||data.contains("data:image/"))return false;return getSharedPreferences("private",0).edit().putString("draft_v1",new JSONObject(data).toString()).commit();}catch(Exception e){return false;}}
 @JavascriptInterface public String prefs(){return getSharedPreferences("private",0).getString("ui","{}");}
 @JavascriptInterface public boolean savePrefs(String data){try{return getSharedPreferences("private",0).edit().putString("ui",new JSONObject(data).toString()).commit();}catch(Exception e){return false;}}
 @JavascriptInterface public void taste(String id,String kind,String grape,int body,int acid){task(id,()->db.taste(kind,grape,body,acid));}
 @JavascriptInterface public void tasteAdvanced(String id,String options){task(id,()->db.tasteAdvanced(new JSONObject(options)));}
 @JavascriptInterface public void status(String id){task(id,()->db.status());}
 @JavascriptInterface public void search(String id,String source,String query,int limit){task(id,()->db.list(source,query,limit));}
 @JavascriptInterface public void lentaPage(String id,String shop,String query,int offset,int limit){task(id,()->db.lentaPage(shop,query,offset,limit));}
 @JavascriptInterface public void lentaSku(String id,String shop,String sku){task(id,()->db.lentaSku(shop,sku));}
 @JavascriptInterface public void lentaDetail(String id,String sku,String page){task(id,()->LentaProductDetails.fetch(sku,page));}
 @JavascriptInterface public void suggestProducts(String id,String source,String shop,String query){task(id,()->db.suggestProducts(source,shop,query));}
 @JavascriptInterface public void init(String id){task(id,()->{android.content.SharedPreferences p=getSharedPreferences("private",0);ArrayList<String> req=new ArrayList<>();if(!p.getBoolean("seed_v2_attrs",false)){req.add(WineStore.RUS);req.add(WineStore.XW);}if(!p.getBoolean("seed_lwin",false))req.add(WineStore.LWIN);if(!p.getBoolean("seed_off_v1",false))req.add(WineStore.OFF);db.seedBuiltIn(req,(n,t)->progress(id,n,t));p.edit().putBoolean("seeded",true).putBoolean("seed_v2_attrs",true).putBoolean("seed_lwin",true).putBoolean("seed_off_v1",true).putBoolean("seed_lenta_v1",true).commit();JSONObject r=db.status();android.util.Log.i("TerroirQA","source counts: "+r.toString());return r;});}
 @JavascriptInterface public void wineSensed(String id,String query){networkTask(id,()->db.wineSensedOnline(query));}
 @JavascriptInterface public void download(String id,String source){task(id,()->{db.download(source,(n,t)->progress(id,n,t));return db.status();});}
 @JavascriptInterface public void deleteSource(String id,String source){task(id,()->{db.remove(source);return db.status();});}
 @JavascriptInterface public void storesLive(String id){networkTask(id,()->db.storesLive());}
 @JavascriptInterface public String storesCached(){try{return db.stores().toString();}catch(Exception e){return "[]";}}
 @JavascriptInterface public void stores(String id){task(id,()->db.stores());}
 @JavascriptInterface public void lente(String id,String shop){networkTask(id,()->{db.lenta(shop,(n,t)->progress(id,n,t));return db.status();});}
 @JavascriptInterface public void detail(String id,String item){task(id,()->db.detailR(item));}
 @JavascriptInterface public void barcode(String id,String code){networkTask(id,()->db.off(code));}
 @JavascriptInterface public String normalizeCode(String raw){return WineCodes.parse(raw);}
 @JavascriptInterface public void scanBarcode(String id,String lang){runOnUiThread(()->{liveBarcodeReq=id;try{Intent i=new Intent(MainActivity.this,BarcodeScanActivity.class);i.putExtra("lang",lang);startActivityForResult(i,44);}catch(Exception e){fail(id,e);}});}
 @JavascriptInterface public void visualSearch(String id,String photo,String candidates){
   if(!visualBusy.compareAndSet(false,true)){finish(id,new JSONObject());return;}
   long generation=visualGeneration.incrementAndGet();visualExec.execute(()->{try{if(candidates.length()>1000000)throw new IOException("candidate limit");finish(id,VisualMatcher.rank(MainActivity.this,photo,new JSONArray(candidates),()->generation!=visualGeneration.get()));}catch(Exception|LinkageError|OutOfMemoryError ex){finish(id,new JSONObject());}finally{visualBusy.set(false);}});
 }
 @JavascriptInterface public void cancelVisual(){visualGeneration.incrementAndGet();}
 @JavascriptInterface public void scanLabel(String id,String url){
    task(id,()->{
        String name=Uri.parse(url).getLastPathSegment();
        if(name==null||!name.matches("[a-f0-9-]+[.]jpg")||!url.equals("https://terroir.local/photo/"+name))throw new IOException();
        return photo(Uri.fromFile(new File(getFilesDir(),"photos/"+name)),true,id,url);
    });
 }
 @JavascriptInterface public void readBack(String id,String url){task(id,()->{Uri u=Uri.parse(url);String name=u.getLastPathSegment();if(!"terroir.local".equals(u.getHost())||name==null||!name.matches("[0-9a-f-]+\\.jpg"))throw new IOException("Invalid local image");Bitmap image=LabelProcessor.decode(MainActivity.this,Uri.fromFile(new File(getFilesDir(),"photos/"+name)));try{progress(id,25,"OCR");String[] result=decode(image);String code=result[0],text="";try{text=timedOcr(image,!code.isEmpty(),true);}catch(Exception ignored){}if(code.isEmpty()&&!BottleReader.AMBIGUOUS.equals(result[1])&&!BottleReader.EGAIS.equals(result[1]))code=BottleReader.printedGtin(text);return WineStore.obj("text",text,"barcode",code);}finally{image.recycle();}});}
 @JavascriptInterface public void bottleArt(String id,String data){artExec.execute(()->{try{finish(id,resolveArt(new JSONObject(data)));}catch(Exception e){fail(id,e);}catch(OutOfMemoryError e){Diagnostics.error("bridge",e);finish(id,WineStore.obj("retryable","true"));}});}
 @JavascriptInterface public void cachePic(String id,String url){artTask(id,()->cacheCataloguePhoto(url));}
 @JavascriptInterface public void openLink(String url){runOnUiThread(()->{try{Uri u=Uri.parse(url);if(!"https".equals(u.getScheme()))return;startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception ignored){}});}
 @JavascriptInterface public void pickDb(String id,String source){runOnUiThread(()->{if(!Arrays.asList(WineStore.RUS,WineStore.XW,WineStore.LWIN,WineStore.WS,WineStore.OFF).contains(source)){fail(id,new IOException("Источник"));return;}photoReq=id;pickSource=source;Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);try{startActivityForResult(i,41);}catch(Exception e){fail(id,e);}});}
 @JavascriptInterface public void image(String id,boolean camera,boolean scan){runOnUiThread(()->{
   photoReq=id;scanPicture=scan;
   if(camera&&checkSelfPermission(android.Manifest.permission.CAMERA)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.CAMERA},73);return;}
   launchPhoto(camera);
 });}
 }
 private void launchPhoto(boolean camera){
  try{if(camera){File f=capture();if(f.exists())f.delete();Uri uri=Uri.parse("content://"+getPackageName()+".capture/capture.jpg");Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);i.putExtra(MediaStore.EXTRA_OUTPUT,uri);i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("capture",uri));startActivityForResult(i,42);}
  else{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,43);}
  }catch(Exception e){fail(photoReq,e);}
 }
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] grants){super.onRequestPermissionsResult(r,p,grants);if(r==73){if(grants.length>0&&grants[0]==android.content.pm.PackageManager.PERMISSION_GRANTED)launchPhoto(true);else fail(photoReq,new IOException("Нет доступа к камере"));}}
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==46){
    String id=labelRequest;labelRequest="";
    if(id.isEmpty())return;
    if(result!=RESULT_OK||data==null){cancelled(id,labelSide);return;}
    String fallback=data.getStringExtra("fallback");
    if(fallback!=null){finish(id,WineStore.obj("fallback",fallback));return;}
    Diagnostics.label(labelSide,"cropped",labelSide.equals("front"),labelSide.equals("back"));
    finish(id,WineStore.obj("photo",data.getStringExtra("photo"),"original",data.getStringExtra("original"),"paper",data.getStringExtra("paper")));return;
 }if(request==45){if(result==RESULT_OK&&data!=null&&data.getData()!=null)Report.save(this,data.getData());return;}if(request==44){String req=liveBarcodeReq;liveBarcodeReq="";if(result==RESULT_OK&&data!=null){String fallback=data.getStringExtra("fallback");if("manual".equals(fallback)||"photo".equals(fallback)){finish(req,WineStore.obj("fallback",fallback));return;}String barcode=WineCodes.parse(data.getStringExtra("barcode"));if(!barcode.isEmpty()||BottleReader.EGAIS.equals(data.getStringExtra("codeType"))){JSONObject out=WineStore.obj("barcode",barcode,"codeType",data.getStringExtra("codeType"));try{JSONArray codes=new JSONArray(data.getStringExtra("codes"));out.put("codes",codes);}catch(Exception ignored){}finish(req,out);return;}}cancelled(req,"unknown");return;}final String id=photoReq,source=pickSource;final boolean scan=scanPicture;if(result!=RESULT_OK){cancelled(id,"unknown");return;}if(request==41){Uri uri=data==null?null:data.getData();if(uri==null){fail(id,new IOException("Файл не выбран"));return;}task(id,()->{File t=File.createTempFile("import-",".part",getCacheDir());try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(t)){if(in==null)throw new IOException("Не удалось открыть файл");byte[] b=new byte[65536];long sum=0;for(int n;(n=in.read(b))!=-1;){sum+=n;if(sum>350L*1024*1024)throw new IOException("Файл больше 350 МБ");out.write(b,0,n);}}try{db.importFile(source,t,(n,s)->progress(id,n,s));return db.status();}finally{t.delete();}});}else if(request==42||request==43){final Uri uri= request==42?Uri.fromFile(capture()):data==null?null:data.getData();if(uri==null){fail(id,new IOException("Нет изображения"));return;}task(id,()->photo(uri,scan,id));}}
 static String imageKey(String url)throws Exception{byte[] hash=java.security.MessageDigest.getInstance("SHA-256").digest(url.getBytes(java.nio.charset.StandardCharsets.UTF_8));StringBuilder k=new StringBuilder();for(byte b:hash)k.append(String.format(Locale.ROOT,"%02x",b&255));return k.toString();}
 JSONObject cacheCataloguePhoto(String url)throws Exception{
    Uri u=Uri.parse(url);String h=u.getHost();if(!"https".equals(u.getScheme())||h==null||!(h.equals("rskrf.ru")||h.equals("cdn.api.lenta.com")||h.equals("images.openfoodfacts.org")))throw new IOException("Image source unavailable");
    String fn=imageKey(url)+".jpg";File dir=new File(getFilesDir(),"photos");dir.mkdirs();File target=new File(dir,fn);boolean corruptCache=false;if(target.isFile()&&target.length()>200){Bitmap existing=null,cut=null;try{existing=loadBitmap(Uri.fromFile(target));cut=BottleArt.cutout(existing);JSONObject r=WineStore.obj("photo","https://terroir.local/photo/"+fn);if(cut!=null)r.put("art",writeArt(cut,url));return r;}catch(Exception invalid){corruptCache=true;/* Repair only this hashed catalogue cache file. */}finally{if(cut!=null)cut.recycle();if(existing!=null)existing.recycle();}}
    File temp=File.createTempFile("cache-image-",".part",getCacheDir()),output=null;Bitmap bitmap=null,preview=null;
    try{java.net.HttpURLConnection conn=WineStore.connection(url);try(InputStream in=conn.getInputStream();OutputStream out=new FileOutputStream(temp)){byte[] p=new byte[32768];long sum=0;for(int n;(n=in.read(p))!=-1;){sum+=n;if(sum>10*1024*1024)throw new IOException("Image too large");out.write(p,0,n);}}finally{conn.disconnect();}
       bitmap=loadBitmap(Uri.fromFile(temp));int edge=Math.max(bitmap.getWidth(),bitmap.getHeight());preview=edge>1800?Bitmap.createScaledBitmap(bitmap,Math.max(1,bitmap.getWidth()*1800/edge),Math.max(1,bitmap.getHeight()*1800/edge),true):bitmap;output=File.createTempFile("photo-",".part",dir);try(OutputStream out=new FileOutputStream(output)){Bitmap white=Bitmap.createBitmap(preview.getWidth(),preview.getHeight(),Bitmap.Config.ARGB_8888);try{Canvas canvas=new Canvas(white);canvas.drawColor(Color.WHITE);canvas.drawBitmap(preview,0,0,null);if(!white.compress(Bitmap.CompressFormat.JPEG,88,out))throw new IOException("Image encode failed");}finally{white.recycle();}}
       synchronized(MainActivity.class){if(target.isFile()&&(target.length()<=200||corruptCache)&&!target.delete())throw new IOException("Photo cache repair failed");if(!target.isFile()&&!output.renameTo(target))throw new IOException("Photo cache write failed");}JSONObject result=WineStore.obj("photo","https://terroir.local/photo/"+fn);Bitmap cut=BottleArt.cutout(bitmap);try{if(cut!=null)result.put("art",writeArt(cut,url));}finally{if(cut!=null)cut.recycle();}return result;
    }finally{temp.delete();if(output!=null)output.delete();if(preview!=null&&preview!=bitmap)preview.recycle();if(bitmap!=null)bitmap.recycle();}
 }
 // Gentle cylindrical foreshortening. Preserve all edges, including dark and gold paper.
 static Bitmap labelSurface(Bitmap src,boolean oval){
    float scale=Math.min(1f,768f/Math.max(src.getWidth(),src.getHeight()));
    int w=Math.max(1,Math.round(src.getWidth()*scale)),h=Math.max(1,Math.round(src.getHeight()*scale));
    Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
    Canvas canvas=new Canvas(out);float[] mesh=new float[33*2*2];
    for(int row=0;row<2;row++)for(int col=0;col<=32;col++){
        float x=col/16f-1;int i=(row*33+col)*2;
        mesh[i]=(float)(w*.5*(1+Math.sin(x*.69)/Math.sin(.69)));
        mesh[i+1]=h*(row==0?0:1-.029f*x*x);
    }
    canvas.drawBitmapMesh(src,32,1,mesh,0,null,0,new Paint(Paint.FILTER_BITMAP_FLAG|Paint.ANTI_ALIAS_FLAG));
    if(oval){
        Paint mask=new Paint(Paint.ANTI_ALIAS_FLAG);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        // Project the cut line with the same cylinder as the ink.
        Path outside=new Path();
        for(int i=0;i<160;i++){
            double angle=i*Math.PI/80,x=.994*Math.cos(angle),y=.5+.497*Math.sin(angle);
            float px=(float)(w*.5*(1+Math.sin(x*.69)/Math.sin(.69)));
            float py=(float)(h*y*(1-.029*x*x));
            if(i==0)outside.moveTo(px,py);else outside.lineTo(px,py);
        }
        outside.close();
        outside.setFillType(Path.FillType.INVERSE_EVEN_ODD);canvas.drawPath(outside,mask);
    }
    Paint glaze=new Paint();
    glaze.setShader(new LinearGradient(0,0,w,0,new int[]{0x35000000,0x08ffffff,0,0x40000000},new float[]{0,.25f,.58f,1},Shader.TileMode.CLAMP));
    glaze.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
    canvas.drawRect(0,0,w,h,glaze);return out;
 }
 String writeArt(Bitmap cut,String key)throws Exception{
    File dir=new File(getFilesDir(),"bottle-art");dir.mkdirs();String file=imageKey("bottle-v2|"+key)+".png";File target=new File(dir,file);
    if(key.startsWith("label4|")&&target.exists()){
        Bitmap probe=BitmapFactory.decodeFile(target.getPath());
        if(probe==null)target.delete();else probe.recycle();
    }
    if(!target.isFile()||target.length()<200){File temp=File.createTempFile("art-",".part",dir);try{try(OutputStream out=new FileOutputStream(temp)){if(!cut.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("Image encode failed");}synchronized(MainActivity.class){if(!target.isFile()&&!temp.renameTo(target))throw new IOException("Art cache write failed");}}finally{temp.delete();}}
    return "https://terroir.local/art/"+file;
 }
 /** Published, verified GTIN-to-packshot references; no external images bundled in the APK. */
 static final String ALMA_PINOT="https://www.alma-valley.ru/img/catalog/all/S_Pinot_N.png";
 static final String ALBAI="https://felixsolisavantis.com/app/uploads/2014/09/castillo-de-albai-tempranillo.png";
 JSONObject resolveArt(JSONObject wine)throws Exception{
    if("front".equals(wine.optString("photoRole"))&&wine.optString("photo").equals(wine.optString("labelPhoto"))&&!wine.optString("photo").isEmpty()){
        String paper=wine.optString("frontPaper");
        if(!"oval".equals(paper)&&!"rect".equals(paper))return WineStore.obj("missing","true");
        String name=Uri.parse(wine.getString("photo")).getLastPathSegment();
        if(name==null||!name.matches("[a-f0-9-]+[.]jpg"))return WineStore.obj("missing","true");
        Bitmap src=null,art=null;
        try{
            src=LabelProcessor.decode(this,Uri.fromFile(new File(getFilesDir(),"photos/"+name)));
            art=labelSurface(src,"oval".equals(paper));
            String url=writeArt(art,"label4|"+paper+"|"+name);
            Diagnostics.label("front","derived",true,wine.has("backPhoto"));
            return WineStore.obj("labelArt",url);
        }catch(Exception ex){
            Diagnostics.label("front","failed",true,wine.has("backPhoto"));throw ex;
        }finally{if(src!=null)src.recycle();if(art!=null)art.recycle();}
    }
    LinkedHashMap<String,String> sources=new LinkedHashMap<>();
    String code=WineCodes.parse(wine.optString("barcode"));
    String volume=wine.optString("volume").toLowerCase(Locale.ROOT).replace(',','.');
    // GTIN 8410702019323 is confirmed as Castillo de Albai Rioja Tempranillo 750 ml by retailer EAN and the maker's product page.
    if(WineCodes.variants(code).contains("8410702019323")&&(volume.isEmpty()||volume.contains("750")||volume.contains("0.75")||volume.contains("75 cl")))sources.put(ALBAI,"https://felixsolisavantis.com/en/wine/castillo-de-albai-red/");
    JSONObject linked=wine.optJSONObject("linked");
    String sku="lenta".equals(wine.optString("source"))?wine.optString("id"):linked==null?"":linked.optString("id");
    String year=wine.optString("year");
    String publicPage=wine.optString("link");if(linked!=null&&!linked.optString("link").isEmpty())publicPage=linked.optString("link");
    // Prefer the actual image selected in the catalogue. Preserve a local original
    // even if transparency extraction fails; never substitute unrelated vintages.
    String localPhoto=wine.optString("photo");
    if("lenta".equals(wine.optString("source"))&&!"front".equals(wine.optString("photoRole"))&&localPhoto.matches("https://terroir\\.local/photo/[a-f0-9-]+\\.jpg")){
      Bitmap original=null,cut=null;try{original=loadBitmap(Uri.fromFile(new File(getFilesDir(),"photos/"+Uri.parse(localPhoto).getLastPathSegment())));cut=BottleArt.cutout(original);if(cut!=null)return WineStore.obj("art",writeArt(cut,localPhoto),"artSource",publicPage);}catch(Exception ignored){}finally{if(cut!=null)cut.recycle();if(original!=null)original.recycle();}
    }
    // Match the exact catalogue SKU, including older shelf rows whose cached JPEG replaced the remote URL.
    if(!sku.isEmpty()){
      JSONArray urls=db.lentaImages(sku);LinkedHashMap<String,String> exact=new LinkedHashMap<>();
      String primary=WineStore.validLentaImage(wine.optString("catalogPhoto"),sku);
      if(primary.isEmpty())primary=WineStore.validLentaImage(wine.optString("photo"),sku);
      if(primary.isEmpty())primary=urls.optString(0);
      if(!primary.isEmpty())try{
        JSONObject cached=cacheCataloguePhoto(primary);
        JSONObject result=WineStore.obj("catalogPhoto",primary,"cachedCatalogPhoto",cached.optString("photo"));
        if(!cached.optString("art").isEmpty()){result.put("art",cached.optString("art"));result.put("artSource",publicPage);}
        return result;
      }catch(Exception ignored){/* existing alternative SKU/GTIN path below */}

      for(int i=0;i<urls.length();i++){String u=urls.optString(i);if(!u.isEmpty())exact.put(u,publicPage);}
      for(String key:Arrays.asList("catalogPhoto","photo")){String u=WineStore.validLentaImage(wine.optString(key),sku);if(!u.isEmpty()){exact.putIfAbsent(WineStore.largeLentaImage(u,sku),publicPage);exact.putIfAbsent(u,publicPage);}}
      exact.putAll(sources);sources=exact;
    }
    // Producer's full packshot is explicitly representative if the bottle year is unknown.
    if("700623".equals(sku)&&(year.isEmpty()||"2020".equals(year)))sources.put(ALMA_PINOT,"https://www.alma-valley.ru/S_Pinot_N.html");
    if(!code.isEmpty())for(String source:Arrays.asList(WineStore.LENTA,WineStore.RUS,WineStore.OFF)){
       JSONArray rows=db.list(source,code,20);
       for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);String yr=wine.optString("year"),vr=wine.optString("volume"),rr=r.optString("volume");if(!yr.isEmpty()&&!r.optString("year").isEmpty()&&!yr.equals(r.optString("year")))continue;if(!vr.isEmpty()&&!rr.isEmpty()&&!vr.equalsIgnoreCase(rr))continue;String u=r.optString("photo");if(!u.isEmpty())sources.putIfAbsent(u,r.optString("link"));}
    }
    if(code.isEmpty()&&!wine.optString("name").isEmpty()){
      JSONArray rows=db.list("",wine.optString("name"),30);
      for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);
        if(!WineStore.norm(row.optString("name")).equals(WineStore.norm(wine.optString("name"))))continue;
        if(!wine.optString("year").isEmpty()&&!wine.optString("year").equals(row.optString("year")))continue;
        if(!wine.optString("volume").isEmpty()&&!ShelfJournal.volume(wine.optString("volume")).equals(ShelfJournal.volume(row.optString("volume"))))continue;
        String u=row.optString("photo");if(!u.isEmpty())sources.putIfAbsent(u,row.optString("link"));
      }
    }
    String photo=wine.optString("photo");if(!photo.isEmpty())sources.putIfAbsent(photo,wine.optString("link"));String catalogPhoto=wine.optString("catalogPhoto");if(!catalogPhoto.isEmpty())sources.putIfAbsent(catalogPhoto,wine.optString("link"));
    int tried=0;boolean retryable=false;for(Map.Entry<String,String> candidate:sources.entrySet()){if(tried++>=6)break;Bitmap original=null,cut=null;File temp=null;try{
       Uri uri=Uri.parse(candidate.getKey());String host=uri.getHost(),last=uri.getLastPathSegment();
       if("terroir.local".equals(host)&&uri.getPath()!=null&&uri.getPath().startsWith("/photo/")&&last!=null&&last.matches("[0-9a-f-]+\\.jpg"))original=loadBitmap(Uri.fromFile(new File(getFilesDir(),"photos/"+last)));
       else if("https".equals(uri.getScheme())&&("cdn.api.lenta.com".equals(host)||"rskrf.ru".equals(host)||"images.openfoodfacts.org".equals(host)||ALBAI.equals(candidate.getKey())||ALMA_PINOT.equals(candidate.getKey()))){
          String localArt=imageKey("bottle-v2|"+candidate.getKey())+".png";File existing=new File(getFilesDir(),"bottle-art/"+localArt);if(existing.isFile()&&existing.length()>200)return WineStore.obj("art","https://terroir.local/art/"+localArt,"artSource",candidate.getValue());
          java.net.HttpURLConnection conn=WineStore.connection(candidate.getKey());temp=File.createTempFile("bottle-art-",".part",getCacheDir());try(InputStream in=conn.getInputStream();OutputStream out=new FileOutputStream(temp)){byte[] p=new byte[32768];long sum=0;for(int k;(k=in.read(p))!=-1;){sum+=k;if(sum>10*1024*1024)throw new IOException("Image too large");out.write(p,0,k);}}finally{conn.disconnect();}original=loadBitmap(Uri.fromFile(temp));
       }
       if(original==null)continue;cut=BottleArt.cutout(original);if(cut==null)continue;
       return WineStore.obj("art",writeArt(cut,candidate.getKey()),"artSource",candidate.getValue());
    }catch(java.io.IOException transientError){if(candidate.getKey().startsWith("https://")&&!candidate.getKey().startsWith("https://terroir.local/"))retryable=true;}catch(Exception ignored){}finally{if(original!=null)original.recycle();if(cut!=null)cut.recycle();if(temp!=null)temp.delete();}}
    return WineStore.obj("retryable",retryable?"true":"false","missing",sources.isEmpty()?"true":"false");
 }
 Bitmap loadBitmap(Uri u)throws Exception{BitmapFactory.Options op=new BitmapFactory.Options();op.inJustDecodeBounds=true;try(InputStream in=getContentResolver().openInputStream(u)){BitmapFactory.decodeStream(in,null,op);}int scale=1;while(Math.max(op.outWidth,op.outHeight)/scale>3200)scale*=2;op.inJustDecodeBounds=false;op.inSampleSize=Math.max(1,scale);op.inPreferredConfig=Bitmap.Config.ARGB_8888;try(InputStream in=getContentResolver().openInputStream(u)){Bitmap b=BitmapFactory.decodeStream(in,null,op);if(b==null)throw new IOException("Изображение не прочитано");return b;}}
 JSONObject photo(Uri uri,boolean scan,String req)throws Exception{return photo(uri,scan,req,null);}
 JSONObject photo(Uri uri,boolean scan,String req,String existing)throws Exception{
    Bitmap b=LabelProcessor.decode(this,uri);
    try{
     String bar="",codeType="",text="",labelYear="";
     if(scan){
      progress(req,20,"Читаю штрихкод");String[] decoded=decode(b);bar=decoded[0];codeType=decoded[1];
      if(!bar.isEmpty())codeType="PHOTO_GTIN";
      progress(req,50,"Распознаю этикетку");
      try{text=timedOcr(b,!bar.isEmpty(),false);labelYear=BottleReader.contextVintage(text);String printed=!bar.isEmpty()||BottleReader.EGAIS.equals(codeType)||BottleReader.AMBIGUOUS.equals(codeType)?"":BottleReader.printedGtin(text);if(!printed.isEmpty()){bar=printed;codeType="OCR_GTIN";}text=BottleReader.safeLabelQuery(text);if(!BottleReader.meaningful(text))text="";}catch(Exception ex){text="";}
     }
     return completePhoto(uri,req,existing,bar,codeType,text,labelYear);
    }finally{b.recycle();}
 }
 JSONObject completePhoto(Uri uri,String req,String existing,String bar,String codeType,String text,String labelYear)throws Exception{
     if(existing==null){
        File dir=new File(getFilesDir(),"photos");dir.mkdirs();
        File file=new File(dir,UUID.randomUUID()+".jpg");
        try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file)){
            byte[] buf=new byte[32768];long bytes=0;
            for(int n;(n=in.read(buf))!=-1;){if((bytes+=n)>64L*1024*1024)throw new IOException("Image size");out.write(buf,0,n);}
        }catch(Exception e){file.delete();throw e;}
        existing="https://terroir.local/photo/"+file.getName();
     }
     progress(req,100,"Готово");return WineStore.obj("photo",existing,"barcode",bar,"codeType",codeType,"text",text,"labelYear",labelYear);
 }
 String[] decode(Bitmap b){return BottleReader.read(b);}
 String ocr(Bitmap b)throws Exception {
   // Front-label recognition prefers the lightweight local Paddle models. Dense
   // back-label cues or weak text trigger independent Tesseract evidence.
   String paddle="";
   try{paddle=PaddleOcr.read(this,b);}catch(Exception|LinkageError|OutOfMemoryError ignored){}
   if(BottleReader.meaningful(paddle)&&!backTextCue(paddle))return paddle;
   try{return mergeOcr(paddle,legacyOcr(b));}catch(Exception ex){if(BottleReader.meaningful(paddle))return paddle;throw ex;}
 }
 static boolean backTextCue(String text){return java.util.regex.Pattern.compile("(?:importer|importateur|contains|sulphite|содержит|импорт[её]р|изготовител|розлив|bottled)",java.util.regex.Pattern.CASE_INSENSITIVE|java.util.regex.Pattern.UNICODE_CASE).matcher(text==null?"":text).find();}
 static String mergeOcr(String a,String b){java.util.LinkedHashSet<String> lines=new java.util.LinkedHashSet<>();for(String t:new String[]{a,b})if(t!=null)for(String line:t.split("\\r?\\n"))if(!line.trim().isEmpty())lines.add(line.trim());return String.join("\n",lines);}
 String ocrWithKnownGtin(Bitmap b)throws Exception{
   // Verified code supplies identity; do not make a successful scan wait for a
   // second expensive text engine just to re-confirm the product. Still extract
   // locally readable label fields; old offline fallback remains available.
   try{String t=PaddleOcr.read(this,b);if(BottleReader.meaningful(t))return t;}catch(Exception|LinkageError|OutOfMemoryError ignored){}
   return legacyOcr(b);
 }
 String ocrBoth(Bitmap b)throws Exception{
   String a="";try{a=PaddleOcr.read(this,b);}catch(Exception|LinkageError|OutOfMemoryError ignored){}
   try{return mergeOcr(a,legacyOcr(b));}catch(Exception ex){if(BottleReader.meaningful(a))return a;throw ex;}
 }
 String legacyOcr(Bitmap b)throws Exception {File root=new File(getFilesDir(),"ocr"),td=new File(root,"tessdata");td.mkdirs();String[] langs={"rus","eng","fra","ita","spa","por","deu"};for(String l:langs){File f=new File(td,l+".traineddata");if(f.length()>100000)continue;try(InputStream in=getAssets().open(l+".traineddata");OutputStream out=new FileOutputStream(f)){byte[] p=new byte[32768];for(int n;(n=in.read(p))!=-1;)out.write(p,0,n);}}TessBaseAPI api=new TessBaseAPI();try{if(!api.init(root.getAbsolutePath(),"rus+eng+fra+ita+spa+por+deu"))throw new IOException("OCR");api.setPageSegMode(11);String best="";double bestScore=-1;
     for(int angle:new int[]{0,270,90,180}){
      Bitmap view=b;
      if(angle!=0){Matrix matrix=new Matrix();matrix.postRotate(angle);view=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),matrix,true);}
      try{api.setImage(view);String candidate=api.getUTF8Text();if(candidate==null)candidate="";int confidence=api.meanConfidence();double score=confidence*Math.sqrt(Math.min(350,BottleReader.safeLabelQuery(candidate).length()));
       if(score>bestScore){bestScore=score;best=candidate;}if(confidence>=78&&BottleReader.safeLabelQuery(candidate).length()>60)break;
      }finally{if(view!=b)view.recycle();}
     }
     return best.trim();}finally{api.recycle();}}
 @Override public void onBackPressed(){w.evaluateJavascript("window.handleBack&&window.handleBack()",r->{if("false".equals(r)||"null".equals(r))super.onBackPressed();});}
}







