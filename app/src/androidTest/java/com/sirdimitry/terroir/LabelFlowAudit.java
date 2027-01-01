package com.sirdimitry.terroir;

import android.app.*;
import android.graphics.*;
import android.os.*;
import android.view.*;
import java.io.*;
import org.json.*;

final class LabelFlowAudit {
    static void check(boolean ok,String step){if(!ok)throw new AssertionError(step);}
    static void waitFor(UiAuditRunner r,String expr)throws Exception{
        for(int i=0;i<100;i++){if("true".equals(r.js("!!("+expr+")")))return;Thread.sleep(150);}
        throw new AssertionError(expr);
    }
    static void shot(UiAuditRunner r,String file)throws Exception{
        Thread.sleep(650);
        Bitmap screen=r.getUiAutomation().takeScreenshot();
        try(FileOutputStream out=new FileOutputStream(new File(r.a.getFilesDir(),file+".png"))){
            screen.compress(Bitmap.CompressFormat.PNG,100,out);
        }finally{screen.recycle();}
    }
    static String fixture(MainActivity a,int color,String title)throws Exception{
        Bitmap bmp=Bitmap.createBitmap(620,760,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bmp);c.drawColor(color);
        Paint p=new Paint(3);p.setTextAlign(Paint.Align.CENTER);p.setColor(0xff291828);
        p.setStrokeWidth(8);p.setStyle(Paint.Style.STROKE);c.drawRect(25,25,595,735,p);
        p.setStyle(Paint.Style.FILL);p.setTextSize(84);p.setTypeface(Typeface.SERIF);
        c.drawText(title,310,320,p);p.setTextSize(42);c.drawText("BRUT   •   0.0%",310,520,p);
        c.drawCircle(310,158,38,p);
        return LabelProcessor.store(a,null,bmp);
    }
    static void press(UiAuditRunner r,Activity activity,String tag)throws Exception{
        boolean[] ready={false};
        for(int i=0;i<70&&!ready[0];i++){
            Thread.sleep(150);
            r.runOnMainSync(()->{
                View v=activity.getWindow().getDecorView().findViewWithTag(tag);
                if(v!=null&&v.isShown()&&v.isEnabled())ready[0]=v.performClick();
            });
        }
        check(ready[0],tag);
    }
    static void run(UiAuditRunner r,MainActivity a,String stage)throws Exception{
        check(a.getPackageName().endsWith(".qa"),"qa only");
        if(stage.equals("codes")){CodeAudit.run();return;}
        if(stage.startsWith("paper")){PaperAudit.run(r,a,stage);return;}
        if(stage.equals("lighting")){LightingAudit.run(r,a);return;}
        if(stage.equals("recovery")){
            String gold=fixture(a,0xffdfae56,"LUMINA");
            String back=fixture(a,0xff454852,"VERSO");
            JSONObject item=new JSONObject().put("photo",gold).put("photoRole","front").put("frontPaper","rect").put("labelPhoto",gold).put("backPhoto",back);
            String url=a.resolveArt(item).getString("labelArt");
            File art=new File(new File(a.getFilesDir(),"bottle-art"),android.net.Uri.parse(url).getLastPathSegment());
            try(FileOutputStream broken=new FileOutputStream(art)){broken.write(new byte[512]);}
            check(url.equals(a.resolveArt(item).getString("labelArt")),"derivative identity");
            Bitmap repaired=BitmapFactory.decodeFile(art.getPath());
            check(repaired!=null&&repaired.getPixel(180,400)!=Color.BLACK,"corrupt cache regeneration");
            check(Color.alpha(repaired.getPixel(0,repaired.getHeight()-1))==0&&Color.alpha(repaired.getPixel(310,repaired.getHeight()-2))>240,"curvature");
            repaired.recycle();
            r.js("window.fixture="+item.toString()+";window.broken={...fixture,labelArt:'https://terroir.local/art/abcd.png',labelArtKey:labelKey(fixture)};setTab('scan');$('#main').innerHTML=shelfBottleHTML(broken);true");
            waitFor(r,"$('.lost-label')&&!$('.paper')");
            r.js("$('#main').innerHTML=shelfBottleHTML({photoRole:'front',photo:'https://terroir.local/photo/abcd.jpg'});true");
            waitFor(r,"$('.lost-label')");
            check("true".equals(r.js("!shelfBottleHTML({backPhoto:fixture.backPhoto,backRole:'back',backText:'Chardonnay 2020'}).includes(fixture.backPhoto)")),"back used as front");
            r.js("setTab('scan');scanData={photo:fixture.photo,photoRole:'front',barcode:'8410702019323',ocrText:'Lumina',frontOriginal:fixture.photo};renderScan();records=[{name:'Catalogue QA',source:'lenta',barcode:scanData.barcode,photo:'https://example.invalid/fixture.jpg'}];openRecord(0);$('[data-act=add-record]').click();true");
            waitFor(r,"pendingForm.photo===fixture.photo&&pendingForm.photoRole==='front'&&pendingForm.catalogPhoto.includes('fixture.jpg')");
            r.js("installFormCode(pendingForm,{barcode:'3770024790009'});true");
            waitFor(r,"$('[data-act=draft-new]')");
            r.js("$('[data-act=draft-new]').click();true");
            waitFor(r,"!pendingForm.photo&&!pendingForm.frontOriginal&&pendingForm.barcode==='3770024790009'");
            return;
        }
        if(stage.equals("engine")){
            LabelProcessorAudit.run(a);NetworkAudit.run(a);
            String url=fixture(a,0xffeeeeee,"QA");
            File original=LabelProcessor.local(a,url);
            JSONObject result=a.completePhoto(android.net.Uri.fromFile(original),"qa",null,"8410702019323","OCR_GTIN","","");
            File copy=LabelProcessor.local(a,result.getString("photo"));
            check(!copy.equals(original)&&java.util.Arrays.equals(java.nio.file.Files.readAllBytes(copy.toPath()),java.nio.file.Files.readAllBytes(original.toPath())),"OCR photo branch");
            return;
        }
        r.js("prefs.lang='ru';prefs.labelPhoto=true;setTab('scan');true");
        if(stage.equals("camera")){
            Instrumentation.ActivityMonitor m=r.addMonitor(LabelCameraActivity.class.getName(),null,false);
            r.js("$('[data-act=scan-camera]').click();true");
            Activity camera=r.waitForMonitorWithTimeout(m,6000);r.removeMonitor(m);
            check(camera!=null,"camera entry");Thread.sleep(4000);shot(r,"camera");
            android.app.UiAutomation ui=r.getUiAutomation();
            ui.setRotation(UiAutomation.ROTATION_FREEZE_90);Thread.sleep(1700);
            shot(r,"landscape");
            ui.setRotation(UiAutomation.ROTATION_FREEZE_0);Thread.sleep(2000);
            ui.setRotation(UiAutomation.ROTATION_UNFREEZE);
            press(r,camera,"shutter");press(r,camera,"enhance");shot(r,"editor");
            press(r,camera,"preview");Thread.sleep(1200);press(r,camera,"preview");press(r,camera,"cancel");
            waitFor(r,"!busy.scan");return;
        }
        if(stage.equals("restore")){
            r.js("window.shelfForeground=false;setTab('shelf');window.sample=shelf.filter(x=>x.frontOriginal&&x.backOriginal&&x.frontPaper).at(-1);true");
            waitFor(r,"sample?.labelArt&&sample?.frontOriginal&&sample?.backOriginal");
            JSONObject item=new JSONObject(r.js("sample"));
            Bitmap photo=BitmapFactory.decodeFile(LabelProcessor.local(a,item.getString("frontOriginal")).getPath());
            check(photo!=null,"missing saved front original");
            check(Color.red(photo.getPixel(180,400))>200&&Color.blue(photo.getPixel(180,400))<130,"gold original");
            check(!item.getString("backPhoto").equals(item.getString("photo")),"separate sides");
            for(int n:new int[]{10,20,30,50}){
                r.js("prefs.capacity="+n+";shelf=[sample,...shelf.filter(x=>x!==sample)];renderShelf();true");
                waitFor(r,"$('.shelf-art .paper')&&!$('.shelf-art .shelf-packshot')&&$('.paper').getBoundingClientRect().width>12");
                if(n==10)shot(r,"shelf");
            }
            r.js("$('[data-act=shelf-detail]').click();true");waitFor(r,"$('.hero .paper')");shot(r,"detail");
            r.js("$('[data-act=edit]').click();true");waitFor(r,"document.querySelectorAll('.side-review img').length===2");
            Instrumentation.ActivityMonitor m=r.addMonitor(LabelCameraActivity.class.getName(),null,false);
            r.js("$('[data-act=guide-crop]').click();true");
            Activity editor=r.waitForMonitorWithTimeout(m,6000);r.removeMonitor(m);
            check(editor!=null,"edit entry");press(r,editor,"enhance");shot(r,"crop");press(r,editor,"cancel");
            waitFor(r,"!busy.photo");
            for(String lang:new String[]{"ru","en","fr","es","it"}){
                r.js("prefs.lang='"+lang+"';renderForm();true");
                waitFor(r,"document.querySelectorAll('.side-review img').length===2&&document.documentElement.scrollWidth<=innerWidth+2");
            }
            return;
        }
        String front=fixture(a,0xffdfae56,"LUMINA"),back=fixture(a,0xffdee3d5,"VERSO");
        // Unique synthetic GTIN per run so existing fixtures do not trigger duplicate detection.
        String stem="2"+String.format(java.util.Locale.ROOT,"%011d",System.currentTimeMillis()%100000000000L);
        int digit=0;while(!WineCodes.valid(stem+digit))digit++;
        r.js("window.testCode='"+stem+digit+"';true");
        r.js("window.qaFront='"+front+"';window.qaBack='"+back+"';window.qaTracked=tracked;window.qaLookup=scanLookup;window.qaResult={barcode:testCode,codeType:'EAN_13'};tracked=async(m,...args)=>m==='scanBarcode'?qaResult:m==='labelCapture'?{paper:'rect',photo:args[1]==='front'?qaFront:qaBack,original:args[1]==='front'?qaFront:qaBack}:m==='scanLabel'?{barcode:testCode,codeType:'OCR_GTIN',text:'LUMINA'}:m==='readBack'?{text:'Contains sulphites 0.0% Vol'}:qaTracked(m,...args);scanLookup=async()=>{};scanData={};renderScan();$('[data-act=scan-camera]').click();true");
        waitFor(r,"scanData.photo===qaFront");
        r.js("$('[data-act=scan-live]').click();true");
        waitFor(r,"scanData.codeType==='EAN_13'&&scanData.photo===qaFront&&scanData.ocrText==='LUMINA'");
        r.js("qaResult.codes=[qaResult,{barcode:'3770024790009'}];verifyCodes=async()=>{};$('[data-act=scan-live]').click();true");
        waitFor(r,"scanConflicts.length===2");
        r.js("$('[data-act=choose-code]').click();true");waitFor(r,"!scanConflicts.length&&scanData.photo===qaFront");
        r.js("qaResult={barcode:'3770024790009'};$('[data-act=scan-live]').click();true");waitFor(r,"$('[data-act=draft-new]')");
        r.js("$('[data-act=draft-same]').click();true");
        waitFor(r,"scanData.barcode==='3770024790009'&&scanData.photo===qaFront&&scanData.ocrText==='LUMINA'");
        r.js("qaResult={barcode:testCode};$('[data-act=scan-live]').click();true");waitFor(r,"$('[data-act=draft-new]')");
        r.js("window.oldScan=scanData;$('[data-act=draft-new]').click();true");waitFor(r,"!scanData.photo&&!scanData.ocrText&&scanData.barcode===testCode");
        r.js("scanData={...oldScan,barcode:testCode,photoCode:testCode};renderScan();$('[data-act=scan-manual]').click();true");waitFor(r,"pendingForm.photo===qaFront");
        r.js("document.querySelectorAll('[data-act=guide-step]')[1].click();$('[data-act=guide-photo]').click();true");
        waitFor(r,"pendingForm.backPhoto===qaBack&&pendingForm.photo===qaFront");
        r.js("$('#f-name').value='Lumina Brut';$('#f-abv').value='0.0';$('#f-year').value='2024';$('#f-kind').value='Sparkling';$('[data-act=save-bottle]').click();true");
        waitFor(r,"tab==='shelf'&&shelf.some(x=>x.photo===qaFront&&x.backPhoto===qaBack&&x.labelArt)");
        Thread.sleep(500);
    }
}
