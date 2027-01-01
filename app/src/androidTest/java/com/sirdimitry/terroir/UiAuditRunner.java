package com.sirdimitry.terroir;
import android.app.*;
import android.content.*;
import android.os.*;
import android.util.Log;
import android.widget.FrameLayout;
import org.json.*;
import java.util.concurrent.*;
import java.io.*;
public class UiAuditRunner extends Instrumentation {
    String labelStage;
    String reportStage;
    MainActivity a; boolean quick,market,releaseLive,visual,sourceLive;
    @Override public void onCreate(Bundle b){super.onCreate(b);labelStage=b.getString("labels");reportStage=b.getString("report");quick="true".equals(b.getString("quick"));market="true".equals(b.getString("market"));releaseLive="true".equals(b.getString("releaseLive"));visual="true".equals(b.getString("visual"));sourceLive="true".equals(b.getString("sourceLive"));start();}
    String js(String script)throws Exception{
        CountDownLatch latch=new CountDownLatch(1);
        String[] result={null};
        runOnMainSync(()->a.w.evaluateJavascript(script,x->{result[0]=x;latch.countDown();}));
        if(!latch.await(20,TimeUnit.SECONDS))throw new RuntimeException("JS timeout");
        return result[0];
    }
    void size(int w,int h,int zoom)throws Exception{
        runOnMainSync(()->{float d=a.getResources().getDisplayMetrics().density;a.w.setLayoutParams(new FrameLayout.LayoutParams((int)(w*d),(int)(h*d)));a.w.getSettings().setTextZoom(zoom);});
        Thread.sleep(250);
    }
    @Override public void onStart(){
        Bundle out=new Bundle();
        try {
            Intent i=new Intent(getTargetContext(),MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            a=(MainActivity)startActivitySync(i);
            String loaded="";
            for(int n=0;n<100;n++){loaded=js("typeof render==='function' && typeof DICT==='object' && !busy.init");if("true".equals(loaded))break;Thread.sleep(500);}
            if(!"true".equals(loaded))throw new RuntimeException("UI not ready");
            if(labelStage!=null){
                LabelFlowAudit.run(this,a,labelStage);
                out.putString("stream","LABEL "+labelStage+" PASS");finish(Activity.RESULT_OK,out);return;
            }
            String script;
            try(InputStream in=getContext().getAssets().open("ui-audit.js");ByteArrayOutputStream buf=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)buf.write(b,0,n);script=buf.toString("UTF-8");}
            if(reportStage==null)js(script);
            if(reportStage!=null){
                ReportAudit.entry(this,a,reportStage);
                out.putString("stream","REPORT "+reportStage+" PASS");finish(Activity.RESULT_OK,out);return;
            }
            if(sourceLive){
                JSONObject state=MainActivity.db.status();
                for(String source:new String[]{"lenta","roskachestvo","xwines","lwin","openfoodfacts"}){
                    JSONArray hits=MainActivity.db.list(source,"Barefoot Merlot",10);
                    Log.i("TerroirSourceQA",source+" count="+state.optJSONObject(source)+" manual query matches="+hits.length());
                }
                js("makeForm({name:'Espumante Moscatel',brand:'Casa Perini',year:'2013',fieldSources:{year:'manual'}});checkVintages();true");
                for(int n=0;n<150;n++){if("true".equals(js("!!pendingForm._vintageDone&&!pendingForm._vintageBusy")))break;Thread.sleep(500);}
                String actual=js("JSON.stringify({done:!!pendingForm._vintageDone,manualYear:pendingForm.year,partial:!!pendingForm._vintagePartial,failed:pendingForm._vintageFailed||[],options:(pendingForm._vintageOptions||[]).length})");
                JSONObject verified=new JSONObject((String)new JSONTokener(actual).nextValue());
                Log.i("TerroirSourceQA",actual);if(!verified.optBoolean("done")||!"2013".equals(verified.optString("manualYear"))||verified.optInt("options")<2)throw new AssertionError("Live manual catalogue lookup lost user vintage or candidate years");out.putString("stream","SOURCE MANUAL QA "+actual);finish(Activity.RESULT_OK,out);return;
            }
            if(visual){VisualAudit.run(this,a);out.putString("stream","VISUAL QA PASS");finish(Activity.RESULT_OK,out);return;}
            if(releaseLive){
                String expected=getTargetContext().getPackageManager().getPackageInfo(getTargetContext().getPackageName(),0).versionName;
                String[] parts=expected.split("[.]");
                String oldVersion=parts[0]+"."+parts[1]+"."+Math.max(0,Integer.parseInt(parts[2])-1);
                JSONObject release=ReleaseChecker.fetch(oldVersion);if(release==null||!release.optString("version").equals(expected)||!release.optString("releaseUrl").equals(ReleaseChecker.RELEASES+"/tag/v"+expected))throw new AssertionError("Previous installed version cannot find published release: "+release);
                String banner=js("(()=>{nativeReleaseAvailable("+release.toString()+");let el=document.querySelector('#update-banner');return !!el&&el.dataset.version==="+JSONObject.quote(expected)+"&&!!el.querySelector('.update-open')})()");
                if(!"true".equals(banner))throw new AssertionError("Live update banner failed: "+banner);
                Log.i("TerroirUIQA","LIVE GitHub version "+expected+" found from "+oldVersion+", banner and release page PASS");
                out.putString("stream","LIVE GITHUB RELEASE BANNER PASS");finish(Activity.RESULT_OK,out);return;
            }
            if(quick){
                ReportAudit.run(this,a);
                String guideRegression=js("(()=>{auditSetup('en','form');pendingForm={name:'Draft'};renderForm();let f=pendingForm;let ok=document.querySelectorAll('.guide-steps button').length===3&&document.querySelectorAll('[data-act=guide-photo]').length===2&&!!$('#f-notes').closest('details')&&!!$('.form-save');let pic={photo:'https://terroir.local/photo/a.jpg'},info={text:'Importer company; 750 ml; 12% vol',barcode:''};renderRoleDecision(f,'front','back',pic,info);ok=ok&&!!$('[data-act=label-role-move]');resolveLabelRole(false);ok=ok&&!f.photo&&!f.backPhoto;renderRoleDecision(f,'front','back',pic,info);resolveLabelRole(true);ok=ok&&!f.photo&&f.backPhoto===pic.photo;renderRoleDecision(f,'front','back',{photo:'https://terroir.local/photo/b.jpg'},info);ok=ok&&!$('[data-act=label-role-move]');resolveLabelRole(true);ok=ok&&f.backPhoto===pic.photo;let codes=normalizedScannedCodes({codes:[{barcode:'8410702019323'},{barcode:'08410702019323'},{barcode:'9521101530001'}]});ok=ok&&codes.length===2&&codeChoiceHTML(codes,'guide-choose-code').includes('guide-choose-code');auditSetup('en','scan');scanData={};renderScan();$('#scanQuery').value='770 Miles';$('[data-act=scan-manual]').click();ok=ok&&pendingForm.name==='770 Miles';auditSetup('en','scan');let prior=prefs.labelPhoto;prefs.labelPhoto=false;scanData={codeType:'EGAIS_FSM'};renderScan();ok=ok&&!!$('[data-act=excise-photo]')&&!$('[data-act=scan-camera]');prefs.labelPhoto=prior;scanData={};return ok})()");
                if(!"true".equals(guideRegression))throw new AssertionError("Guided entry regression: "+guideRegression);
                Log.i("TerroirUIQA","GUIDE skip/move/occupied role, typed name, EGAIS fallback, normalized shared code choices PASS");
                CatalogAudit.run(a);
                js("window.catalogQA=null;auditCatalogueRegression().then(r=>window.catalogQA=r);true");
                String catalogQA="null";
                for(int n=0;n<100;n++){catalogQA=js("window.catalogQA");if(!"null".equals(catalogQA))break;Thread.sleep(150);}
                if(!"true".equals(catalogQA))throw new AssertionError("Catalogue regression: "+catalogQA);
                Log.i("TerroirUIQA","CATALOGUE 603 unique shop rows, exact SKU beyond 500, old price/results on failure, navigation and identity guard PASS");
                js("window.combinedQA=null;auditCombinedCatalogues().then(r=>window.combinedQA=r);true");
                String combinedQA="null";
                for(int n=0;n<100;n++){combinedQA=js("window.combinedQA");if(!"null".equals(combinedQA))break;Thread.sleep(150);}
                if(!"true".equals(combinedQA))throw new AssertionError("Combined catalogue reconciliation: "+combinedQA);
                Log.i("TerroirUIQA","COMBINED CATALOGUES all six sources, Lenta priority / price, personal originals and partial UI PASS");
                String sku="123456",safe="https://lenta.com/product/sample-bottle-123456/";
                if(!LentaProductDetails.permitted(sku,safe)||LentaProductDetails.permitted(sku,"https://lenta.com/product/sample-bottle-123457/")||LentaProductDetails.permitted(sku,"https://evil.example/product/sample-bottle-123456/")||LentaProductDetails.permitted(sku,safe+"?redirect=x"))throw new AssertionError("Unsafe product detail URL");
                String ld="<script type=\"application/ld+json\">{\"@type\":\"Product\",\"sku\":\"123456\",\"name\":\"Synthetic Wine\",\"description\":\"Sample description\",\"offers\":{\"price\":999}}</script>";
                JSONObject decoded=LentaProductDetails.parse(sku,ld);
                if(!decoded.optString("description").equals("Sample description")||decoded.has("price"))throw new AssertionError("Lenta structured description / price separation");
                String html="<h1>Synthetic Wine</h1><div>Артикул</div><div>123456</div><h2>Описание</h2><p>Sample description</p><h2>Отзывы</h2><p>Different text</p>";
                JSONObject visible=LentaProductDetails.parse(sku,html);
                if(!visible.optString("description").equals("Sample description"))throw new AssertionError("Lenta visible description extraction");
                boolean mismatch=false;try{LentaProductDetails.parse("123457",html);}catch(IOException expectedMismatch){mismatch=true;}
                if(!mismatch)throw new AssertionError("Mismatched public card accepted");
                Log.i("TerroirUIQA","LENTA product metadata JSON-LD/visible section, exact SKU and no public page price PASS");

                String installed=getTargetContext().getPackageManager().getPackageInfo(getTargetContext().getPackageName(),0).versionName;
                String versionCheck=js("(()=>{let expected="+JSONObject.quote(installed)+";if(b.appVersion()!==expected||installedVersion()!==expected)return false;for(let lang of ['ru','en','fr','es','it']){auditSetup(lang,'settings');let row=$('#app-version');if(!row||row.querySelector('strong').textContent!==expected||row.querySelector('span').textContent!==T('\\u0412\\u0435\\u0440\\u0441\\u0438\\u044f \\u043f\\u0440\\u0438\\u043b\\u043e\\u0436\\u0435\\u043d\\u0438\\u044f')||row.getBoundingClientRect().width>innerWidth)return false}auditSetup('ru','shelf');return true})()");
                if(!"true".equals(versionCheck))throw new AssertionError("Visible version in five settings locales failed: "+versionCheck);
                Log.i("TerroirUIQA","SETTINGS actual installed version "+installed+" in five locales PASS");
                if(!ReleaseChecker.shouldStart(500,501,false,true)||ReleaseChecker.shouldStart(500,501,false,false)||ReleaseChecker.shouldStart(500,501,true,true)||ReleaseChecker.shouldStart(-1,0,true,false))throw new AssertionError("Manual force/coalescing gate failed");
                if(!ReleaseChecker.manualResult(null,installed).optString("status").equals("error")||!ReleaseChecker.manualResult(new JSONObject(),installed).optString("status").equals("current"))throw new AssertionError("Manual result mapping failed");
                String pending=js("(()=>{auditSetup('ru','settings');window.qaCallBefore=call;window.qaUpdateCalls=0;call=(m,...args)=>m==='checkRelease'?(++window.qaUpdateCalls,new Promise(resolve=>window.qaResolveUpdate=resolve)):window.qaCallBefore(m,...args);checkUpdates();checkUpdates();let q=$('[data-act=check-update]');return q.disabled&&q.getAttribute('aria-busy')==='true'&&window.qaUpdateCalls===1})()");
                if(!"true".equals(pending))throw new AssertionError("Manual busy/deduplication failed");
                js("window.qaResolveUpdate({status:'current',version:"+JSONObject.quote(installed)+"});true");Thread.sleep(120);
                String current=js("(()=>{if(checkingRelease||$('[data-act=check-update]').disabled||!$('#update-check-status .update-current')||manualReleaseResult.status!=='current')return false;checkUpdates();window.qaResolveUpdate({status:'error'});return true})()");
                if(!"true".equals(current))throw new AssertionError("Manual current status failed");
                Thread.sleep(120);
                String offline=js("(()=>{if(checkingRelease||!$('#update-check-status .update-error')||$('#update-check-status .update-current'))return false;checkUpdates();window.qaResolveUpdate({status:'available',version:'0.1.98',releaseUrl:'https://github.com/sirdimitry/terroir/releases/tag/v0.1.98'});return true})()");
                if(!"true".equals(offline))throw new AssertionError("Manual offline status failed");
                Thread.sleep(120);
                String available=js("(()=>{let ok=!checkingRelease&&!!$('#update-check-status [data-act=manual-release-open]')&&!!$('#update-banner')&&manualReleaseURL(manualReleaseResult)==='https://github.com/sirdimitry/terroir/releases/tag/v0.1.98'&&window.qaUpdateCalls===3;call=window.qaCallBefore;manualReleaseResult=null;actionFeedback('check-update');window.nativeReleaseAvailable({});paintUpdateCheck();return ok})()");
                if(!"true".equals(available))throw new AssertionError("Manual available/status/banner failed");
                Log.i("TerroirUIQA","MANUAL UPDATE force, single active request, current/offline/available, trusted link and banner PASS");
                String v="0.1.99",tag="v"+v,page=ReleaseChecker.RELEASES+"/tag/"+tag,filename="Terroir-"+v+".apk";
                JSONObject asset=new JSONObject().put("name",filename).put("size",123).put("state","uploaded").put("browser_download_url",ReleaseChecker.RELEASES+"/download/"+tag+"/"+filename);
                JSONObject rel=new JSONObject().put("tag_name",tag).put("draft",false).put("prerelease",false).put("html_url",page).put("assets",new JSONArray().put(asset));
                if(!ReleaseChecker.parse(rel,"0.1.16").optString("version").equals(v)||ReleaseChecker.parse(rel,v).length()!=0||!ReleaseChecker.newer("0.1.9","v0.1.10")||ReleaseChecker.newer("0.2.0","v0.1.99")||ReleaseChecker.newer("0.1.16","v0.1.17-beta"))throw new AssertionError("Version compare failed");
                if(!ReleaseChecker.manualResult(ReleaseChecker.apiResult(rel,"0.1.16"),"0.1.16").optString("status").equals("available")||!ReleaseChecker.manualResult(ReleaseChecker.apiResult(rel,v),v).optString("status").equals("current"))throw new AssertionError("Valid API result status failed");
                asset.put("size",0);if(ReleaseChecker.apiResult(rel,"0.1.16")!=null)throw new AssertionError("Unusable new release reported current");asset.put("size",123);
                rel.put("prerelease",true);if(ReleaseChecker.parse(rel,"0.1.16").length()!=0)throw new AssertionError("Prerelease accepted");rel.put("prerelease",false);asset.put("browser_download_url","https://example.com/evil.apk");if(ReleaseChecker.parse(rel,"0.1.16").length()!=0)throw new AssertionError("Unexpected asset URL accepted");asset.put("browser_download_url",ReleaseChecker.RELEASES+"/download/"+tag+"/"+filename);asset.put("size",0);if(ReleaseChecker.parse(rel,"0.1.16").length()!=0)throw new AssertionError("Missing APK accepted");
                if(!ReleaseChecker.due(-1,0)||ReleaseChecker.due(500,500+ReleaseChecker.INTERVAL-1)||!ReleaseChecker.due(500,500+ReleaseChecker.INTERVAL))throw new AssertionError("Foreground interval check failed");
                size(320,640,130);String banner=js("(()=>{let r={version:'0.1.99',releaseUrl:'https://github.com/sirdimitry/terroir/releases/tag/v0.1.99'};nativeReleaseAvailable(r);const p=document.querySelector('#update-banner');if(!p||p.getBoundingClientRect().width>innerWidth||!p.querySelector('.update-open'))return false;nativeReleaseAvailable(r);if(document.querySelectorAll('#update-banner').length!==1)return false;p.querySelector('.update-later').click();nativeReleaseAvailable(r);return !document.querySelector('#update-banner')})()");if(!"true".equals(banner))throw new AssertionError("Update banner/dismiss failed "+banner);
                Log.i("TerroirUIQA","UPDATE numeric versions, stable uploaded APK, trusted links, hourly foreground gate, banner and dismissal PASS");
                android.graphics.Bitmap mock=android.graphics.Bitmap.createBitmap(240,800,android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Canvas c=new android.graphics.Canvas(mock);android.graphics.Paint paint=new android.graphics.Paint();paint.setColor(0xff243020);c.drawRect(92,10,148,220,paint);c.drawRoundRect(35,210,205,785,40,40,paint);paint.setColor(0xffeee0c0);c.drawRect(45,390,195,590,paint);
                android.graphics.Bitmap cut=BottleArt.cutout(mock);if(cut==null||cut.getHeight()<=cut.getWidth()*2)throw new AssertionError("Bottle crop failed");cut.recycle();mock.recycle();
                android.graphics.Bitmap rect=android.graphics.Bitmap.createBitmap(300,420,android.graphics.Bitmap.Config.ARGB_8888);rect.eraseColor(0xff936b42);if(BottleArt.cutout(rect)!=null)throw new AssertionError("Photograph incorrectly identified as whole bottle");rect.recycle();
                try(InputStream packshot=getContext().getAssets().open("qa-albai.png")){android.graphics.Bitmap original=android.graphics.BitmapFactory.decodeStream(packshot);android.graphics.Bitmap result=BottleArt.cutout(original);if(result==null)throw new AssertionError("Official bottle crop failed");Log.i("TerroirUIQA","BOTTLE packshot cutout PASS "+result.getWidth()+"x"+result.getHeight());result.recycle();original.recycle();}catch(FileNotFoundException optional){}
                android.graphics.Bitmap labelMock=android.graphics.Bitmap.createBitmap(320,480,android.graphics.Bitmap.Config.ARGB_8888);labelMock.eraseColor(0xff75523a);android.graphics.Canvas labelCanvas=new android.graphics.Canvas(labelMock);paint.setColor(0xffe6dac7);labelCanvas.drawRoundRect(80,60,240,420,12,12,paint);android.graphics.Bitmap labelCrop=BottleArt.label(labelMock);if(labelCrop==null||labelCrop.getWidth()>175||labelCrop.getHeight()>375)throw new AssertionError("Front label crop retained surrounding background");labelCrop.recycle();labelMock.recycle();
                try(InputStream packshot=getContext().getAssets().open("qa-alma.png")){android.graphics.Bitmap actual=android.graphics.BitmapFactory.decodeStream(packshot);android.graphics.Bitmap art=BottleArt.cutout(actual);if(art==null||art.getHeight()<=art.getWidth()*2)throw new AssertionError("ALMA producer full packshot could not be verified");Log.i("TerroirUIQA","ALMA actual producer packshot PASS "+art.getWidth()+"x"+art.getHeight());art.recycle();actual.recycle();}catch(FileNotFoundException optional){}
                for(String fixture:new String[]{"qa-miles.webp","qa-afrikaa.webp"})try(InputStream raw=getContext().getAssets().open(fixture)){android.graphics.Bitmap actual=android.graphics.BitmapFactory.decodeStream(raw);android.graphics.Bitmap art=BottleArt.cutout(actual);if(art==null||art.getHeight()<=art.getWidth()*2)throw new AssertionError("Public CDN whole bottle rejected "+fixture);android.graphics.Bitmap white=android.graphics.Bitmap.createBitmap(actual.getWidth(),actual.getHeight(),android.graphics.Bitmap.Config.ARGB_8888);android.graphics.Canvas cv=new android.graphics.Canvas(white);cv.drawColor(0xffffffff);cv.drawBitmap(actual,0,0,null);android.graphics.Bitmap cached=BottleArt.cutout(white);if(cached==null)throw new AssertionError("White cache lost bottle "+fixture);Log.i("TerroirUIQA","CDN "+fixture+" alpha and white cache full packshot PASS "+art.getWidth()+"x"+art.getHeight());cached.recycle();white.recycle();art.recycle();actual.recycle();}catch(FileNotFoundException optional){}
                for(String fixture:new String[]{"qa-info1.webp","qa-info2.webp"})try(InputStream raw=getContext().getAssets().open(fixture)){android.graphics.Bitmap actual=android.graphics.BitmapFactory.decodeStream(raw);if(BottleArt.cutout(actual)!=null)throw new AssertionError("Infographic accepted "+fixture);actual.recycle();Log.i("TerroirUIQA","CDN infographic rejected PASS "+fixture);}catch(FileNotFoundException optional){}
                String testSku="987654";JSONObject imageItem=new JSONObject().put("images",new JSONArray().put(new JSONObject().put("position",2).put("pathLarge","https://cdn.api.lenta.com/resample/webp/900x900/photo/987654/second.png")).put(new JSONObject().put("position",1).put("pathLarge","https://evil.example/photo/987654/fake.png").put("pathMedium","https://cdn.api.lenta.com/resample/webp/500x500/photo/987654/first.png")).put(new JSONObject().put("position",3).put("pathLarge","https://cdn.api.lenta.com/resample/webp/900x900/photo/987653/wrongsku.png")));
                JSONArray urls=WineStore.imageCandidates(imageItem,testSku);if(urls.length()!=2||!urls.getString(0).contains("first.png")||!WineStore.largeLentaImage(urls.getString(0),testSku).contains("/900x900/"))throw new AssertionError("Image URL validation/order");
                android.database.sqlite.SQLiteDatabase local=a.db.getWritableDatabase();android.content.ContentValues meta=new android.content.ContentValues();meta.put("id",testSku);meta.put("urls",urls.toString());local.insertWithOnConflict("lenta_images",null,meta,android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE);try{JSONArray localImages=a.db.lentaImages(testSku);if(localImages.length()!=2||!localImages.getString(0).contains("first.png"))throw new AssertionError("Exact SKU image lookup without GTIN failed");}finally{local.delete("lenta_images","id=?",new String[]{testSku});}
                String[][] realSku={{"691532","qa-miles.webp","https://cdn.api.lenta.com/resample/webp/900x900/photo/691532/3ab1c045-f959-471c-a466-b31c85331480.png"},{"630980","qa-afrikaa.webp","https://cdn.api.lenta.com/resample/webp/900x900/photo/630980/b8ad2df2-ede1-47eb-a00d-ad417f164c78.png"}};
                for(String[] product:realSku)try(InputStream raw=getContext().getAssets().open(product[1])){android.graphics.Bitmap img=android.graphics.BitmapFactory.decodeStream(raw),crop=BottleArt.cutout(img);String expectedArt=a.writeArt(crop,product[2]);crop.recycle();img.recycle();String before=null;try(android.database.Cursor cur=local.rawQuery("SELECT urls FROM lenta_images WHERE id=?",new String[]{product[0]})){if(cur.moveToFirst())before=cur.getString(0);}
                    android.content.ContentValues meta2=new android.content.ContentValues();meta2.put("id",product[0]);meta2.put("urls",new JSONArray().put(product[2]).toString());local.insertWithOnConflict("lenta_images",null,meta2,android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE);
                    try{JSONObject result=a.resolveArt(new JSONObject().put("source","lenta").put("id",product[0]).put("photo","https://terroir.local/photo/00000000-0000-0000-0000-000000000000.jpg"));if(!expectedArt.equals(result.optString("art")))throw new AssertionError("Exact SKU art recovery without EAN or good cached photo "+product[0]);Log.i("TerroirUIQA","Actual catalogue SKU "+product[0]+" offline art recovery PASS");}finally{if(before==null)local.delete("lenta_images","id=?",new String[]{product[0]});else{meta2.put("urls",before);local.insertWithOnConflict("lenta_images",null,meta2,android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE);}}
                }catch(FileNotFoundException optional){}
                // Reproduce the user's shelf symptom: the correct catalogue photo exists,
                // but the separate transparent art is absent or unreadable.
                String catalogUrl="https://cdn.api.lenta.com/resample/webp/900x900/photo/630980/b8ad2df2-ede1-47eb-a00d-ad417f164c78.png";
                android.graphics.Bitmap fixture=null;try(InputStream raw=getContext().getAssets().open("qa-afrikaa.webp")){fixture=android.graphics.BitmapFactory.decodeStream(raw);}catch(FileNotFoundException optional){}
                if(fixture==null){fixture=android.graphics.Bitmap.createBitmap(240,800,android.graphics.Bitmap.Config.ARGB_8888);fixture.eraseColor(0xff75472e);}
                File photoDir=new File(a.getFilesDir(),"photos");photoDir.mkdirs();File photoFile=new File(photoDir,"a24b24c24d24.jpg");
                try{
                    try(FileOutputStream file=new FileOutputStream(photoFile)){if(!fixture.compress(android.graphics.Bitmap.CompressFormat.JPEG,90,file))throw new AssertionError("Fixture JPEG");}
                    fixture.recycle();
                    String row="{uid:'qa-photo',id:'630980',source:'lenta',name:'AFRIKAA PARK Pinotage',kind:'Red',photoRole:'catalog',photo:'https://terroir.local/photo/a24b24c24d24.jpg',catalogPhoto:"+JSONObject.quote(catalogUrl)+"}";
                    String fallback=js("(()=>{auditSetup('ru','shelf');window.shelfForeground=false;let o="+row+";shelf=[o];prefs.capacity=10;renderShelf();let imgs=shelfCataloguePhotos(o);let src=$('.catalog-fallback');let wrong={...o,id:'630981',photo:'',catalogPhoto:"+JSONObject.quote(catalogUrl)+"};let front={...o,photoRole:'front'};let mismatch={...o,year:'2013',linked:{id:'630980',year:'2020'}};return imgs.length===2&&src&&src.src===o.photo&&!shelfCataloguePhotos(wrong).length&&shelfCataloguePhotos(front).length===1&&!shelfCataloguePhotos(mismatch).length})()");
                    if(!"true".equals(fallback))throw new AssertionError("Exact catalogue source fallback "+fallback);
                    Thread.sleep(800);
                    String rendered=js("(()=>{let img=$('.catalog-fallback');return !!img&&img.complete&&img.naturalWidth>0&&img.parentElement.classList.contains('packshot-ready')&&getComputedStyle(img).visibility==='visible'&&getComputedStyle(img.parentElement.querySelector('svg')).visibility==='hidden'})()");
                    if(!"true".equals(rendered))throw new AssertionError("Actual cached catalogue picture missing on shelf "+rendered);
                    String detail=js("(()=>{current=shelf[0];tab='detail';renderDetail();return !!$('.hero .catalog-fallback')})()");
                    if(!"true".equals(detail))throw new AssertionError("Shelf detail lost original");
                    Thread.sleep(500);
                    if(!"true".equals(js("!!$('.hero .catalog-fallback')&&$('.hero .catalog-fallback').naturalWidth>0")))throw new AssertionError("Detail original failed to load");
                    String noCut=js("(()=>{let o=shelf[0];o.art='https://terroir.local/art/abcd1234.png';o.artKey=artKey(o);renderDetail();let raw=$('.hero .catalog-fallback');let cut=$('.hero .cutout');if(!raw||!cut)return false;shelfPackshotLoaded(raw);shelfPackshotFailed(cut);return raw.parentElement.classList.contains('packshot-ready')&&!raw.parentElement.classList.contains('cutout-ready')&&getComputedStyle(raw).visibility==='visible'})()");
                    if(!"true".equals(noCut))throw new AssertionError("Broken cutout hid correct catalogue photo "+noCut);
                    Log.i("TerroirUIQA","REAL catalogue-photo shelf and detail fallback, wrong SKU/year rejection, corrupt cutout PASS");
                    String ownFront=js("(()=>{let o=shelf[0];o.photoRole='front';o.frontPaper='rect';o.frontOriginal='https://terroir.local/photo/ab3123.jpg';o.labelArt='https://terroir.local/art/abcd1234.png';o.labelArtKey=labelKey(o);let key=catalogueRef(o).key;o.catalogImageCache={key,photo:o.photo};renderDetail();return !!$('.hero .personal-glass')&&!!$('.hero .catalog-fallback')&&o.frontOriginal.endsWith('ab3123.jpg')})()");
                    if(!"true".equals(ownFront))throw new AssertionError("Catalog image must overlay a personal front");
                    Thread.sleep(800);
                    String preferred=js("(()=>{let img=$('.hero .catalog-fallback');return img.naturalWidth>0&&img.parentElement.classList.contains('packshot-ready')&&getComputedStyle(img.parentElement.querySelector('svg')).visibility==='hidden'})()");
                    if(!"true".equals(preferred))throw new AssertionError("Catalog priority not visible");
                    String restore=js("(()=>{let img=$('.hero .catalog-fallback');img.dataset.next='[]';shelfPackshotFailed(img);return getComputedStyle($('.hero .shelf-art svg')).visibility==='visible'&&shelf[0].photoRole==='front'&&shelf[0].frontOriginal.endsWith('ab3123.jpg')})()");
                    if(!"true".equals(restore))throw new AssertionError("Personal fallback lost after catalog failure");
                    Log.i("TerroirUIQA","CATALOGUE PRIORITY actual cached photo over personal front and failure restores personal art PASS");

                }finally{js("window.shelfForeground=true");photoFile.delete();}
                Log.i("TerroirUIQA","SKU images ordering, unsafe/wrong SKU rejection, original URL and lookup without GTIN PASS");
                Log.i("TerroirUIQA","BOTTLE silhouette and rectangular photo rejection PASS");
                String label=js("(()=>{let f=backLabelFields('750 ml / 75 cl 13.5% vol Vintage 2022','8410702019323');let bad=backLabelFields('2025 30% grapes 750 ml 187 ml','');return f.volume==='750 ml'&&f.abv==='13.5'&&f.year==='2022'&&f.barcode==='8410702019323'&&!bad.volume&&!bad.abv&&!bad.year})()");if(!"true".equals(label))throw new AssertionError("Back label extraction: "+label);
                String shelfRepair=js("(()=>{let o={name:'\\u0412\\u0438\\u043d\\u043e \\u0433\\u0435\\u043e\\u0433\\u0440\\u0430\\u0444\\u0438\\u0447\\u0435\\u0441\\u043a\\u043e\\u0433\\u043e \\u043d\\u0430\\u0438\\u043c\\u0435\\u043d\\u043e\\u0432\\u0430\\u043d\\u0438\\u044f \\u00abExample Reserve\\u00bb 2020',year:'2013',rating:'3.95',volume:'750 ml',barcode:'12345670',backPhoto:'https://terroir.local/photo/00000000-0000-0000-0000-000000000000.jpg',backText:'EXAMPLE\\nRESERVE\\n2013\\nSAUVIGNON'};let shown=shownName(o);let front=labelRole(o.backText,'')==='front';let back=labelRole('Contains sulphites\\nImporter\\n750 ml\\n12% vol','12345670')==='back';let distant={...o,year:'2020',shop:'9988'};prefs.store='9988';let f={year:'2013',fieldSources:{year:'manual'}};setYearFromLabel(f,'2020');return shown==='Example Reserve 2013'&&!ratingCompatible(o)&&front&&back&&labelPhotoFor(o)===o.backPhoto&&!confirmedLenta(o,distant)&&f.year==='2013'&&!shelfBottleHTML({...o,photo:'https://cdn.api.lenta.com/example.jpg'}).includes('cdn.api.lenta.com')})()");if(!"true".equals(shelfRepair))throw new AssertionError("Shelf vintage and label repair "+shelfRepair);
                for(int[] layout:new int[][]{{320,640,100},{393,800,100},{540,960,110}}){size(layout[0],layout[1],layout[2]);for(String locale:new String[]{"ru","en","fr","es","it"}){String guide=js("(()=>{auditSetup('"+locale+"','form');let f=pendingForm;let ok=true;for(let i=0;i<3;i++){f.guideStep=i;renderForm();let g=$('.label-guide');ok=ok&&!!g&&g.getBoundingClientRect().right<=innerWidth+2&&g.querySelectorAll('.guide-steps button').length===3}return ok})()");if(!"true".equals(guide))throw new AssertionError("Label steps layout "+locale+" "+layout[0]);}}
                for(int width:new int[]{320,393,540}){size(width,800,100);String shelfLayout=js("(()=>{auditSetup('ru','shelf');let o={uid:'demo-a',name:'\\u0412\\u0438\\u043d\\u043e \\u0433\\u0435\\u043e\\u0433\\u0440\\u0430\\u0444\\u0438\\u0447\\u0435\\u0441\\u043a\\u043e\\u0433\\u043e \\u043d\\u0430\\u0438\\u043c\\u0435\\u043d\\u043e\\u0432\\u0430\\u043d\\u0438\\u044f \\u00abExample Reserve\\u00bb 2020',year:'2013',kind:'White',linked:{shop:'9988',price:'999.99',year:'2013'}};shelf=[o,{...o,uid:'demo-b',name:'Example Pinot Noir',year:'',photo:'https://cdn.api.lenta.com/example.jpg'},{...o,uid:'demo-c',name:'Example Tempranillo',year:'2021',linked:null}];prefs.capacity=10;renderShelf();let price=$('.bottle .price strong');let name=$('.bottle .name');let vintage=$('.bottle .shelf-vintage');return name.textContent==='Example Reserve'&&vintage.textContent==='2013'&&price&&price.getBoundingClientRect().width<=price.parentElement.getBoundingClientRect().width+3&&getComputedStyle(price).whiteSpace==='nowrap'&&document.documentElement.scrollWidth<=innerWidth+3})()");if(!"true".equals(shelfLayout))throw new AssertionError("Shelf layout width "+width+" "+shelfLayout);}
                String count=js("(()=>{prefs.lang='ru';return bottleCount(1)==='1 \\u0431\\u0443\\u0442\\u044b\\u043b\\u043a\\u0430'&&bottleCount(2)==='2 \\u0431\\u0443\\u0442\\u044b\\u043b\\u043a\\u0438'&&bottleCount(11)==='11 \\u0431\\u0443\\u0442\\u044b\\u043b\\u043e\\u043a'&&bottleCount(22)==='22 \\u0431\\u0443\\u0442\\u044b\\u043b\\u043a\\u0438'})()");if(!"true".equals(count))throw new AssertionError("Bottle count inflection "+count);
                // Capacity is a layout density, not only a slot limit. Test all five modes
                // on narrow/wide screens and enlarged text, retaining the actual item count.
                int densityChecks=0;
                for(int[] layout:new int[][]{{320,640,100},{393,800,100},{540,960,100},{320,640,150},{430,820,130},{700,420,100}}){
                    size(layout[0],layout[1],layout[2]);
                    for(String locale:new String[]{"ru","en","fr","es","it"}){
                        String density=js("(()=>{auditSetup('"+locale+"','shelf');window.shelfForeground=false;shelf=Array.from({length:52},(_,i)=>({uid:'density-'+i,name:'ABRAU ESTATES Cabernet Sauvignon Reserve '+i,kind:'Red',year:'2021',linked:{id:String(i),shop:'9988',price:i%2?'499.99':'123456.78',year:'2021'}}));prefs.store='9988';let sizes=[];for(let [cap,cols] of [[10,2],[20,3],[30,4],[50,5],['all',5]]){prefs.capacity=cap;renderShelf();let grid=$('.shelf'),cells=[...grid.children],first=cells[0].getBoundingClientRect();let count=cells.filter(x=>Math.abs(x.getBoundingClientRect().top-first.top)<2).length;let colsCSS=getComputedStyle(grid).gridTemplateColumns.split(' ').length;let contained=cells.every(x=>{let r=x.getBoundingClientRect();return [...x.querySelectorAll('.name,.price,.price strong,.shelf-art')].every(el=>{let a=el.getBoundingClientRect();return a.left>=r.left-3&&a.right<=r.right+3})});let ok=Number(grid.dataset.cols)===cols&&colsCSS===cols&&count===cols&&cells.length===(cap==='all'?52:cap)&&contained&&document.documentElement.scrollWidth<=innerWidth+3;sizes.push(Math.round($('.shelf-art').getBoundingClientRect().height));if(!ok)return JSON.stringify({cap,cols,colsCSS,count,contained,width:innerWidth,scroll:document.documentElement.scrollWidth});}return sizes[0]>sizes[1]&&sizes[1]>sizes[2]&&sizes[2]>sizes[3]?'pass':JSON.stringify(sizes)})()");
                        if(!"\"pass\"".equals(density))throw new AssertionError("Shelf density "+locale+" "+layout[0]+"@"+layout[2]+" "+density);
                        densityChecks+=5;
                    }
                }
                size(320,640,100);
                js("(()=>{auditSetup('ru','shelf');window.shelfForeground=false;shelf=Array.from({length:8},(_,i)=>({uid:'preview-'+i,name:['ABRAU ESTATES Cabernet','AFRIKAA PARK Pinotage','Alma Valley Pinot Noir','Castillo de Albai Reserve'][i%4],kind:i%2?'White':'Red',year:'2021',linked:{shop:'9988',price:'699.99',year:'2021'}}));prefs.store='9988';prefs.capacity=50;renderShelf();return true})()");
                Thread.sleep(700);android.graphics.Bitmap preview=getUiAutomation().takeScreenshot();
                if(preview!=null){try(FileOutputStream file=new FileOutputStream(new File(a.getCacheDir(),"density-50-qa.png"))){preview.compress(android.graphics.Bitmap.CompressFormat.PNG,100,file);}preview.recycle();}
                js("window.shelfForeground=true;true");
                Log.i("TerroirUIQA","SHELF DENSITY "+densityChecks+" responsive mode checks PASS; 2/3/4/5 columns, unchanged real photo logic.");
                String retry=js("(()=>{let p={key:'x',nextAt:1000,final:false};let permanent={key:'x',nextAt:1000,final:true,missing:false,catalogRevision:'1'};return !shouldRetryArt(p,'x',500,false,'1')&&shouldRetryArt(p,'x',500,true,'1')&&shouldRetryArt(p,'x',1001,false,'1')&&!shouldRetryArt(permanent,'x',2000,true,'1')&&shouldRetryArt(permanent,'x',2000,false,'2')&&shouldRetryArt(p,'y',500,false,'1')})()");if(!"true".equals(retry))throw new AssertionError("Artwork retry gate "+retry);
                Log.i("TerroirUIQA","Artwork retry persistent gate, network restoration, no retry after confirmed invalid artwork PASS");
                Log.i("TerroirUIQA","SHELF vintage repair, wrong rating suppression, manual field preservation, front/back classification, catalog photo rejection, 15 guide layout checks PASS");
                android.content.SharedPreferences journal=getTargetContext().getSharedPreferences("qa-journal",0);journal.edit().clear().commit();
                JSONObject bottle=new JSONObject().put("uid","qa-bottle-1").put("name","Wine").put("brand","Winery").put("barcode","8410702019323").put("year","2022").put("volume","750 ml").put("source","lenta").put("photo","https://cdn.api.lenta.com/slow.jpg");bottle.put("enrichmentKey",ShelfJournal.identity(bottle));
                JSONObject saved=new JSONObject(ShelfJournal.commit(journal,bottle,"qa-op-1",true));if(saved.getJSONArray("shelf").length()!=1||ShelfJournal.outstanding(journal).length()!=1)throw new AssertionError("Journal atomic commit failed");
                ShelfJournal.fail(journal,"qa-op-1","timeout");if(!ShelfJournal.outstanding(journal).getJSONObject(0).optString("lastError").equals("timeout"))throw new AssertionError("Failure reason missing");
                ShelfJournal.commit(journal,bottle,"qa-op-1",true);JSONObject duplicate=new JSONObject(bottle.toString()).put("uid","qa-bottle-2").put("volume","0.75 L");JSONObject rejected=new JSONObject(ShelfJournal.commit(journal,duplicate,"qa-op-2",true));if(!rejected.optBoolean("duplicate")||rejected.getJSONArray("shelf").length()!=1)throw new AssertionError("Duplicate wine accepted");
                JSONArray finished=new JSONArray(ShelfJournal.complete(journal,"qa-op-1","photo",new JSONObject().put("photo","https://terroir.local/photo/11111111-1111-1111-1111-111111111111.jpg")));if(finished.length()!=1||ShelfJournal.outstanding(journal).length()!=0||!finished.getJSONObject(0).optString("photo").startsWith("https://terroir.local/")||!finished.getJSONObject(0).optString("catalogPhoto").equals("https://cdn.api.lenta.com/slow.jpg"))throw new AssertionError("Journal not cleaned after completion");
                JSONObject other=new JSONObject(bottle.toString()).put("uid","qa-bottle-3").put("year","2023").put("photo","");other.remove("enrichmentKey");JSONObject distinct=new JSONObject(ShelfJournal.commit(journal,other,"qa-op-3",true));if(distinct.optBoolean("duplicate")||distinct.getJSONArray("shelf").length()!=2)throw new AssertionError("Distinct vintage rejected");
                JSONArray enriched=new JSONArray(ShelfJournal.complete(journal,"qa-op-3","enrich",new JSONObject().put("fields",new JSONObject().put("country","Spain").put("brand","WrongBrand")).put("sources",new JSONObject().put("country","roskachestvo"))));if(!enriched.getJSONObject(1).optString("country").equals("Spain")||!enriched.getJSONObject(1).optString("brand").equals("Winery")||ShelfJournal.outstanding(journal).length()!=0)throw new AssertionError("Enrichment overwrote user field or left job");
                journal.edit().clear().commit();Log.i("TerroirUIQA","JOURNAL persistent timeout, idempotent retry, exact duplicate, distinct vintage, completion cleanup, missing-only fields PASS");
                String fakeMark=String.join("",java.util.Collections.nCopies(150,"A"));
                com.google.zxing.Result mark=new com.google.zxing.Result(fakeMark,null,null,com.google.zxing.BarcodeFormat.DATA_MATRIX);
                if(!BottleReader.excise(mark)||!BottleReader.fromResult(mark).isEmpty())throw new AssertionError("EGAIS serial leaked");
                com.google.zxing.Result serial=new com.google.zxing.Result("12345670",null,null,com.google.zxing.BarcodeFormat.DATA_MATRIX);
                if(!BottleReader.fromResult(serial).isEmpty())throw new AssertionError("2D serial treated as GTIN");
                com.google.zxing.Result upce=new com.google.zxing.Result("04252614",null,null,com.google.zxing.BarcodeFormat.UPC_E);
                if(!BottleReader.fromResult(upce).equals("042100005264"))throw new AssertionError("UPC-E expansion");
                if(!"640978".equals(WineCodes.lentaId("03770024790009"))||!"3770024790009".equals(WineCodes.lentaGtin("640978"))||!WineCodes.lentaId("12345670").isEmpty())throw new AssertionError("Verified catalogue crosswalk");
                JSONArray catalogMatch=a.db.list(WineStore.LENTA,"3770024790009",10);
                if(catalogMatch.length()<1||!"640978".equals(catalogMatch.getJSONObject(0).optString("id"))||!"3770024790009".equals(catalogMatch.getJSONObject(0).optString("barcode")))throw new AssertionError("GTIN product retrieval failed");
                JSONObject ref=catalogMatch.getJSONObject(0);if(ref.optString("shop").isEmpty()&&(!ref.optString("price").isEmpty()||!ref.optString("year").isEmpty()||!ref.optString("stock").isEmpty()))throw new AssertionError("Invented reference properties");
                Log.i("TerroirUIQA","SCAN stable frames, EGAIS serial isolation, UPC-E expansion PASS");
                android.graphics.Bitmap linear=MarketAudit.image("8410702019323",com.google.zxing.BarcodeFormat.EAN_13),matrix=MarketAudit.image("(01)09521101530001(21)DEMO",com.google.zxing.BarcodeFormat.DATA_MATRIX);android.graphics.Bitmap combined=android.graphics.Bitmap.createBitmap(1100,600,android.graphics.Bitmap.Config.ARGB_8888);combined.eraseColor(0xffffffff);android.graphics.Canvas multiCanvas=new android.graphics.Canvas(combined);multiCanvas.drawBitmap(linear,50,180,null);multiCanvas.drawBitmap(matrix,580,50,null);int mw=combined.getWidth(),mh=combined.getHeight();int[] pix=new int[mw*mh];combined.getPixels(pix,0,mw,0,0,mw,mh);byte[] gray=new byte[pix.length];for(int pixel=0;pixel<gray.length;pixel++)gray[pixel]=(byte)(pix[pixel]&255);java.util.List<String[]> found=BottleReader.readFrameAll(gray,mw,mh);linear.recycle();matrix.recycle();combined.recycle();java.util.HashSet<String> seenCodes=new java.util.HashSet<>();for(String[] code:found)seenCodes.add(code[0]);if(!seenCodes.contains("8410702019323")||!seenCodes.contains("09521101530001"))throw new AssertionError("Multiple distinct codes not found: "+seenCodes);java.util.LinkedHashMap<String,String[]> aliases=new java.util.LinkedHashMap<>();BottleReader.remember(aliases,"8410702019323","EAN_13");BottleReader.remember(aliases,"08410702019323","DATA_MATRIX");if(aliases.size()!=1)throw new AssertionError("Duplicate GTIN variants not merged");Log.i("TerroirUIQA","MULTI-CODE EAN and Data Matrix conflict, equivalent numbers merged PASS");
                String saveCheck=js("(()=>{auditSetup('ru','form');let commitOrig=commitShelfDraft,prefsOrig=savePrefs,retryOrig=window.resumePendingShelf;try{commitShelfDraft=(f)=>JSON.stringify({shelf:[f],duplicate:false});savePrefs=()=>{};window.resumePendingShelf=()=>{};shelf=[];pendingForm={...fixtureWine,photo:'https://cdn.api.lenta.com/slow.jpg'};tab='form';call=()=>new Promise(()=>{});renderForm();saveBottle();if(shelf.length!==1||tab!=='shelf'||shelf[0].linked.id!=='qa1'||shelf[0].purchasePrice!=='123456.78')return false;let a=shelf[0];pendingForm={name:'Typed'};tab='form';renderForm();applyManualRecord(fixtureWine);return pendingForm.name===fixtureWine.name&&pendingForm.brand===fixtureWine.brand&&pendingForm.linked.id==='qa1'&&pendingForm.purchasePrice==='123456.78'&&shelf[0]===a}catch(e){return String(e)}finally{commitShelfDraft=commitOrig;savePrefs=prefsOrig;window.resumePendingShelf=retryOrig}})()");if(!"true".equals(saveCheck))throw new AssertionError("Shelf immediate save/manual autofill: "+saveCheck);
                String feedback=js("(()=>{let commitOrig=commitShelfDraft,prefsOrig=savePrefs,retryOrig=window.resumePendingShelf;try{savePrefs=()=>{};window.resumePendingShelf=()=>{};markSavedBottle('');shelf=[];pendingForm={name:'QA wine',volume:'750 ml'};tab='form';renderForm();let saveButton=$('[data-act=save-bottle]');commitShelfDraft=()=>'';saveBottle();if(tab!=='form'||shelf.length||!$('.toast-error')||saveButton.dataset.feedback!=='error'||$('.toast-success'))return false;commitShelfDraft=f=>JSON.stringify({shelf:[f],uid:f.uid,duplicate:false});saveBottle();if(tab!=='shelf'||shelf.length!==1||!$('.toast-success .toast-mark')||!$('.bottle.just-saved'))return false;let existing=shelf[0];markSavedBottle('');pendingForm={name:'QA wine',volume:'750 ml'};tab='form';renderForm();commitShelfDraft=f=>JSON.stringify({shelf:[existing],uid:existing.uid,duplicate:true});saveBottle();if(tab!=='shelf'||shelf.length!==1||$('.toast-success')||$('.bottle.just-saved'))return false;actionFeedback('refresh-shelf','busy');let btn=$('[data-act=refresh-shelf]');if(btn.dataset.feedback!=='busy'||btn.getAttribute('aria-busy')!=='true')return false;actionFeedback('refresh-shelf','success');if(btn.dataset.feedback!=='success'||btn.hasAttribute('aria-busy'))return false;actionFeedback('refresh-shelf','error');if(btn.dataset.feedback!=='error')return false;actionFeedback('refresh-shelf');return !btn.hasAttribute('data-feedback')}catch(e){return String(e)}finally{commitShelfDraft=commitOrig;savePrefs=prefsOrig;window.resumePendingShelf=retryOrig;actionFeedback('save-bottle');markSavedBottle('')}})()");
                if(!"true".equals(feedback))throw new AssertionError("Micro-interaction save/error/duplicate/refresh states: "+feedback);
                Log.i("TerroirUIQA","FEEDBACK confirmed commit only, no duplicate check, error retry, busy/success/error states PASS");
                String navCheck=js("(()=>{auditSetup('ru','catalog');activeRoot='catalog';rootPages={};catalogState={shop:'9988',query:'Cab',items:[fixtureWine]};catalogQuery='draft';renderCatalog();let calls=0;call=()=>{calls++;return Promise.resolve([])};switchRoot('taste');$('#taste-grape').value='Carmenere';switchRoot('catalog');let ok=$('#catq').value==='draft'&&!!$('#catalog-results .wine-item')&&calls===0;switchRoot('taste');ok=ok&&$('#taste-grape').value==='Carmenere';switchRoot('shelf');makeForm({name:'Draft'});$('#f-name').value='Draft two';switchRoot('catalog');switchRoot('shelf');return ok&&tab==='form'&&$('#f-name').value==='Draft two'})()");if(!"true".equals(navCheck))throw new AssertionError("Navigation persistence: "+navCheck);
                Log.i("TerroirUIQA","SHELF immediate save, default catalog price, cross-tab search/results/draft retention and back label extraction PASS");
                String draft=js("(()=>{let original=b.getUiDraft();try{auditSetup('ru','taste');activeRoot='taste';rootPages={};history=[];$('#taste-advanced').open=true;$('#taste-abv').value='12.5';$('#taste-food').value='Fish';rememberTaste();$('#taste-advanced').open=false;rememberTaste();switchRoot('scan');$('#scanQuery').value='Typed wine';switchRoot('shelf');makeForm({name:'Draft wine',photo:'https://terroir.local/photo/0000.jpg',backPhoto:'data:image/jpeg;base64,private'});$('#f-name').value='Edited draft wine';persistUiDraft();let saved=JSON.parse(b.getUiDraft());if(saved.pages.shelf.screen.pendingForm.name!=='Edited draft wine'||saved.pages.shelf.screen.pendingForm.backPhoto||saved.pages.shelf.screen.pendingForm.photo!=='https://terroir.local/photo/0000.jpg'||saved.taste.abv!=='12.5'||saved.taste.food!=='Fish'||saved.tasteAdvancedOpen||saved.scanData.text!=='Typed wine')return false;tab='shelf';pendingForm=null;taste=emptyTaste();scanData={};rootPages={};restoreUiDraft();render();if(tab!=='form'||$('#f-name').value!=='Edited draft wine'||taste.abv!=='12.5'||scanData.text!=='Typed wine')return false;switchRoot('taste');return !$('#taste-advanced').open&&$('#taste-abv').value==='12.5'&&$('#taste-food').value==='Fish'}finally{clearTimeout(uiDraftTimer);b.saveUiDraft(original)}})()");if(!"true".equals(draft))throw new AssertionError("Native UI draft/advanced filters: "+draft);
                String overview=js("(()=>{auditSetup('ru','scan');scanDetailsOpen=false;scanSnapshot={steps:[['lenta','Lenta'],['xwines','X-Wines']],states:{lenta:{text:'Done',n:100},xwines:{text:'Pending',n:null}},summary:'Checking',items:[],running:true};showCompletedScan(scanSnapshot);if($('#scan-source-details').open||$('#scan-total-count').textContent!=='1 / 2')return false;scanSnapshot.states.xwines={text:'Unavailable',n:0,error:true};scanStage('xwines','Unavailable',0,true);return $('#scan-total-count').textContent==='2 / 2'&&$('#scan-total-bar').style.width==='100%'&&!!$('#scan-status-xwines').classList.contains('danger')})()");if(!"true".equals(overview))throw new AssertionError("Compact scan progress: "+overview);
                Log.i("TerroirUIQA","DRAFT local native restore, photo reference only, collapsed advanced filters retain values, compact multi-source progress PASS");
                String autofill=js("(()=>{let a={source:'openfoodfacts',name:'Vino',brand:'CASTILLO DE ALBAI',barcode:'8410702019323',country:'Spain',volume:'750 ml',price:1000};let f=scanAutofill([a],'08410702019323');return !!f&&f.name==='CASTILLO DE ALBAI \u2014 Vino'&&f.brand===a.brand&&f.country==='Spain'&&f.barcode==='08410702019323'&&!f.purchasePrice&&!f.uid&&scanAutofill([a,{...a,year:'2022'},{...a,year:'2023'}],a.barcode)===null&&scanAutofill([a],'9521101530001')===null})()");
                if(!"true".equals(autofill))throw new AssertionError("Autofill exact/conflict checks failed: "+autofill);
                Log.i("TerroirUIQA","AUTOFILL exact GTIN, conflicting vintages, unrelated GTIN PASS");
                size(320,640,100);
                String interactions=js("JSON.stringify(auditInteractions())");
                Log.i("TerroirUIQA","INTERACTIONS "+interactions);
                size(320,300,100);
                js("auditSetup('ru','form');document.querySelector('#f-notes').closest('details')?.setAttribute('open','');document.querySelector('#f-notes').focus();nativeKeyboard(true);keepInputVisible();true");
                Thread.sleep(400);
                String keyboard=js("JSON.stringify(auditKeyboard())");
                Log.i("TerroirUIQA","KEYBOARD "+keyboard);
                out.putString("stream","INTERACTIONS "+interactions+" KEYBOARD "+keyboard);
                JSONObject ir=new JSONObject((String)new JSONTokener(interactions).nextValue());
                JSONObject kr=new JSONObject((String)new JSONTokener(keyboard).nextValue());
                finish(ir.getBoolean("ok")&&kr.getBoolean("ok")?Activity.RESULT_OK:Activity.RESULT_CANCELED,out);return;
            }
            if(market){
                MarketAudit.run(a);
                out.putString("stream","MARKET AND GS1 PASS");
                finish(Activity.RESULT_OK,out);return;
            }
            int total=0,errors=0;
            int[][] sizes={{320,640,100},{375,700,100},{430,820,100},{700,420,100},{320,640,130},{430,820,150}};
            String[] langs={"ru","en","fr","es","it"};
            String[] views={"shelf","catalog","stores","taste","taste-advanced","taste-results","scan","scan-results","scan-source-details","visual-results","manual-conflict","vintage-choices","search","detail","local-detail","form","add","settings","language","barcode-help","rating-help","suggestions"};
            for(int[] s:sizes){size(s[0],s[1],s[2]);for(String lang:langs){for(String view:views){
                if(!"true".equals(js("auditSetup("+JSONObject.quote(lang)+","+JSONObject.quote(view)+")")))throw new RuntimeException("UI setup failed "+view+" "+lang);
                Thread.sleep(55);
                String raw=js("JSON.stringify(auditMeasure())");
                JSONObject data=new JSONObject((String)new JSONTokener(raw).nextValue());total++; JSONArray issues=data.getJSONArray("issues");
                if(issues.length()>0){errors+=issues.length();Log.w("TerroirUIQA",s[0]+"x"+s[1]+"@"+s[2]+" "+lang+" "+view+" "+data.toString());}
            }}}
            out.putString("stream","UI MATRIX: "+total+" screens, "+errors+" geometry warnings");
            Log.i("TerroirUIQA","UI MATRIX: "+total+" screens, "+errors+" geometry warnings");
            finish(errors==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,out);
        }catch(Throwable e){Log.e("TerroirUIQA","Failed",e);out.putString("stream",e.toString());finish(Activity.RESULT_CANCELED,out);}
    }
}
