package com.sirdimitry.terroir;
import android.content.Context;
import android.net.Uri;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.io.*;
import java.util.*;

final class VisualAudit {
 static void require(boolean b,String m){if(!b)throw new AssertionError(m);}
 static void copy(File src,File dst)throws Exception{dst.getParentFile().mkdirs();try(InputStream in=new FileInputStream(src);OutputStream out=new FileOutputStream(dst)){byte[] b=new byte[32768];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);}}
 static String text(File f)throws Exception{try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);return out.toString("UTF-8");}}
 static void run(UiAuditRunner runner,MainActivity a)throws Exception {
   Context c=runner.getTargetContext();File fixture=new File(c.getFilesDir(),"visual-qa"),photos=new File(c.getFilesDir(),"photos");photos.mkdirs();
   JSONObject m=new JSONObject(text(new File(fixture,"manifest.json")));JSONArray rows=m.getJSONArray("rows");
   SQLiteDatabase db=MainActivity.db.getWritableDatabase();ArrayList<JSONObject> old=new ArrayList<>();ArrayList<File> created=new ArrayList<>();
   String expected=m.getString("expected"),testShop=m.getString("shop");String savedShop=runner.js("prefs.store");
   try{
    for(int i=0;i<rows.length();i++){
      JSONObject row=rows.getJSONObject(i);String id=row.getString("id");
      try(Cursor cur=db.rawQuery("SELECT * FROM entry WHERE source=? AND id=?",new String[]{row.getString("source"),id})){if(cur.moveToFirst()){JSONObject existed=new JSONObject();for(int k=0;k<cur.getColumnCount();k++)existed.put(cur.getColumnName(k),cur.isNull(k)?"":cur.getString(k));old.add(existed);}}
      MainActivity.db.put(db,row.getString("source"),row);
      File ref=new File(photos,MainActivity.imageKey(row.getString("photo"))+".jpg");
      if(!ref.exists()){copy(new File(fixture,row.getString("file")),ref);created.add(ref);}
      row.put("probe",true);
    }
    if(new File(fixture,"back.jpg").isFile()){
      for(String n:new String[]{"query.jpg","back.jpg"}){
        android.graphics.Bitmap image=a.loadBitmap(Uri.fromFile(new File(fixture,n)));try{
          long begin=android.os.SystemClock.elapsedRealtime();String txt=PaddleOcr.read(c,image);
          boolean brand=txt.toLowerCase(java.util.Locale.ROOT).contains(m.optString("expectedBrand","camiat").toLowerCase(java.util.Locale.ROOT));
          android.util.Log.i("TerroirVisualQA","native OCR lines="+txt.split("\\n").length+", image="+image.getWidth()+"x"+image.getHeight());
          if(n.equals("query.jpg"))require(brand&&BottleReader.meaningful(txt),"Native PP-OCRv5 did not confirm front producer");
          else {
             String[] decoded=a.decode(image);boolean exact=m.optString("expectedGtin").equals(WineCodes.parse(decoded[0]));
             if(!exact){String printed=BottleReader.printedGtin(a.ocrBoth(image));exact=m.optString("expectedGtin").equals(WineCodes.parse(printed));}
             require(brand||exact,"Back did not confirm identity through producer or the verified GTIN in the fallback path");
             android.util.Log.i("TerroirVisualQA","back fallback exact GTIN="+exact);
          }
          android.util.Log.i("TerroirVisualQA","native PP-OCRv5 "+n+" producer="+brand+", year context="+(!BottleReader.contextVintage(txt).isEmpty())+", ms="+(android.os.SystemClock.elapsedRealtime()-begin));
        }finally{image.recycle();}
      }
    }
    long t=android.os.SystemClock.elapsedRealtime();
    JSONObject result=a.photo(Uri.fromFile(new File(fixture,"query.jpg")),true,"visualQA");
    require(result.optString("photo").startsWith("https://terroir.local/photo/"),"Camera/gallery production photo processing did not return local image");
    created.add(new File(photos,Uri.parse(result.getString("photo")).getLastPathSegment()));
    JSONObject ranked=VisualMatcher.rank(c,result.getString("photo"),rows);
    require(ranked.getJSONArray("items").length()>0,"No visual index candidates");
    require(expected.equals(ranked.getJSONArray("items").getJSONObject(0).getString("id")),"Expected exact SKU not top1");
    long elapsed=android.os.SystemClock.elapsedRealtime()-t;
    android.util.Log.i("TerroirVisualQA","native top1 expected SKU, indexed="+ranked.optInt("indexed")+", OCR+model ms="+elapsed);
    long[] warm=new long[5];
    for(int k=0;k<warm.length;k++){long begin=android.os.SystemClock.elapsedRealtime();JSONObject again=VisualMatcher.rank(c,result.getString("photo"),rows);require(expected.equals(again.getJSONArray("items").getJSONObject(0).getString("id")),"Cached rank changed");warm[k]=android.os.SystemClock.elapsedRealtime()-begin;}
    java.util.Arrays.sort(warm);android.util.Log.i("TerroirVisualQA","warm PE rank 5 scans p50="+warm[2]+"ms p95~="+warm[4]+"ms");
    // Exercise the common acceptScanPhoto entry point invoked by both camera and gallery.
    runner.js("prefs.store="+JSONObject.quote(testShop)+";setTab('scan');window.visualShelfSize=shelf.length;acceptScanPhoto("+result.toString()+",++scanRun);true");
    for(int n=0;n<150;n++){if("true".equals(runner.js("!!visualSnapshot&&!visualSnapshot.busy")))break;Thread.sleep(400);}
    require("true".equals(runner.js("visualSnapshot.items.length>0&&String(visualSnapshot.items[0].id)==="+JSONObject.quote(expected)+"&&shelf.length===window.visualShelfSize&&!!document.querySelector('[data-act=visual-record]')")),"Visual scan UI ranking or unsolicited save");
    runner.js("setTab('shelf');setTab('scan');true");
    require("true".equals(runner.js("!!document.querySelector('[data-act=visual-record]')")),"Visual results lost on tab return");
    require("true".equals(runner.js("(()=>{let a=visualDraft({id:'1',source:'lenta',name:'Wine 2020',year:'2020',price:'900',rating:'94',barcode:'1234567890128'},{text:'Vintage 2013',photo:'local'});let b=visualDraft({name:'Wine 2020',year:'2020',rating:'94'},{text:'Since 1899',photo:'local'});return a.conflict&&a.draft.year==='2013'&&!a.draft.price&&!a.draft.rating&&!a.draft.id&&!a.draft.barcode&&b.draft.year===''&&!b.draft.rating})()")),"Unsafe year or price/rating conflict");
    require("2020".equals(BottleReader.contextVintage("Год урожая винограда: 2020"))&&BottleReader.contextVintage("Founded 1899 / Bottled 2024").isEmpty()&&BottleReader.contextVintage("Vintage 2013 / Millésime 2020").isEmpty(),"Contextual year guard");
    require("true".equals(runner.js("(()=>{let f={year:'2013',name:'Example Reserve',fieldSources:{year:'manual'}};recordEvidence(f,'year','2020','lenta');let conflicts=manualConflicts(f);if(conflicts.length!==1||f.year!=='2013')return false;f.confirmedConflicts=conflicts.map(x=>x.key);if(manualConflicts(f).length!==0)return false;f.year='2014';return manualConflicts(f).length===1})()")),"Manual conflict confirmation fingerprint");
    require("true".equals(runner.js("(()=>{makeForm({name:'Example Reserve',year:'2020',source:'lenta',price:'900',rating:'94'});$('#f-year').value='2013';readForm();saveBottle();return !!$('#overlay')&&pendingForm.year==='2013'&&manualConflicts(pendingForm).length===1})()")),"Manual mismatch did not show confirmation");
    runner.js("confirmManualConflict(false);true");require("true".equals(runner.js("tab==='form'&&pendingForm.year==='2013'&&shelf.length===window.visualShelfSize")),"Review did not preserve draft");
    require("true".equals(runner.js("(()=>{let f={volume:'0.75 L',fieldSources:{volume:'manual'}};recordEvidence(f,'volume','75 cl','lenta');return manualConflicts(f).length===0})()")),"Equivalent volume units wrongly conflict");
    runner.js("window.savedVisualShelf=JSON.stringify(shelf);makeForm({name:'QA Manual Vintage Unique',year:'2020',source:'lenta',price:'900',rating:'94'});$('#f-year').value='2013';readForm();saveBottle();true");
    require("true".equals(runner.js("!!$('#overlay')&&pendingForm.year==='2013'")),"Keep conflict prompt missing");
    runner.js("confirmManualConflict(true);true");
    for(int k=0;k<60;k++){if("true".equals(runner.js("tab==='shelf'&&shelf.some(x=>x.name==='QA Manual Vintage Unique')")))break;Thread.sleep(150);}
    require("true".equals(runner.js("(()=>{let a=shelf.filter(x=>x.name==='QA Manual Vintage Unique');return a.length===1&&a[0].year==='2013'&&!a[0].linked&&!a[0].rating&&a[0].confirmedConflicts.length===1})()")),"Confirmed manual data was not authoritatively saved");
    runner.js("shelf=JSON.parse(window.savedVisualShelf);save();setTab('shelf');true");
    runner.js("setTab('scan');true");
    // Missing image/model path must fall back to text (and must not save anything).
    JSONObject missing=new JSONObject(result.toString()).put("photo","https://terroir.local/photo/00000000-0000-0000-0000-000000000000.jpg");
    runner.js("acceptScanPhoto("+missing.toString()+",++scanRun);true");
    for(int n=0;n<150;n++){if("true".equals(runner.js("!!visualSnapshot&&!visualSnapshot.busy")))break;Thread.sleep(400);}
    require("true".equals(runner.js("visualSnapshot.unavailable&&shelf.length===window.visualShelfSize")),"Visual fallback failed");
    if(new File(fixture,"ood.jpg").isFile()){
       JSONObject unknown=a.photo(Uri.fromFile(new File(fixture,"ood.jpg")),true,"visualQA");
       if(unknown.optString("photo").startsWith("https://terroir.local/photo/")){created.add(new File(photos,Uri.parse(unknown.getString("photo")).getLastPathSegment()));
         long begin=android.os.SystemClock.elapsedRealtime();VisualMatcher.rank(c,unknown.getString("photo"),rows);
         android.util.Log.i("TerroirVisualQA","different photo with cached refs ms="+(android.os.SystemClock.elapsedRealtime()-begin));
         unknown.put("text","");runner.js("acceptScanPhoto("+unknown.toString()+",++scanRun);true");
         for(int k=0;k<150;k++){if("true".equals(runner.js("!!visualSnapshot&&!visualSnapshot.busy")))break;Thread.sleep(400);}
         require("true".equals(runner.js("shelf.length===window.visualShelfSize")),"Unverified photo saved automatically");
       }
    }
    android.util.Log.i("TerroirVisualQA","visual UI, state, vintage conflict and local-failure fallback passed");
   }finally{
     runner.js("prefs.store="+savedShop+";visualSnapshot=null;scanData={};setTab('shelf');true");
     for(int i=0;i<rows.length();i++){JSONObject r=rows.getJSONObject(i);db.delete("entry","source=? AND id=?",new String[]{r.getString("source"),r.getString("id")});}
     for(JSONObject r:old)MainActivity.db.put(db,r.getString("source"),r);
     for(File f:created)f.delete();
   }
 }
}
