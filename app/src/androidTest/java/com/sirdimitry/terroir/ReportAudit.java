package com.sirdimitry.terroir;

import android.content.*;
import android.net.Uri;
import android.os.Build;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class ReportAudit {
    static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}
    static List<String[]> one(String s){return Collections.singletonList(new String[]{s,"EAN_13"});}
    static void entry(UiAuditRunner r,MainActivity a,String stage)throws Exception{
        r.js("setTab('settings');$('[data-act=bug]').click();true");
        if("restore".equals(stage)){
            check("true".equals(r.js("$('#bug-text').value==='DRAFT_TEST'")),"process restore");
            Report.prefs(a).edit().clear().commit();return;
        }
        check(BottleReader.fromResult(new Result("]d212345670",null,null,BarcodeFormat.DATA_MATRIX)).isEmpty(),"AIM serial");
        r.js("$('#bug-text').value='DRAFT_TEST';$('#bug-text').dispatchEvent(new Event('input'));$('[data-act=report-preview]').click();true");
        Thread.sleep(800);
        check("true".equals(r.js("$('#bug-preview').textContent.includes('events.jsonl')&&!$('#bug-preview').textContent.includes('DRAFT_TEST')")),"preview");
        android.app.UiAutomation ui=r.getUiAutomation();
        try{
            ui.setRotation(android.app.UiAutomation.ROTATION_FREEZE_90);Thread.sleep(1200);
            check("true".equals(r.js("$('#bug-text').value==='DRAFT_TEST'&&innerWidth>innerHeight")),"landscape");
            ui.setRotation(android.app.UiAutomation.ROTATION_FREEZE_0);Thread.sleep(900);
            r.js("$('[data-act=report-share]').click();true");
            Thread.sleep(1800);
            android.view.accessibility.AccessibilityNodeInfo node=ui.getRootInActiveWindow();
            String pkg=node==null?"":String.valueOf(node.getPackageName());
            check(pkg.contains("intentresolver")||pkg.equals("android"),"chooser "+pkg);
            ui.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK);
        }finally{ui.setRotation(android.app.UiAutomation.ROTATION_UNFREEZE);}
    }
    static void run(UiAuditRunner r,MainActivity a)throws Exception{
        String code="8410702019323";
        ScanWindow win=new ScanWindow();
        for(String pattern:new String[]{"111","101011011","110110110"}){
            win.clear();int count=0;
            for(int i=0;i<pattern.length();i++){
                boolean hit=pattern.charAt(i)=='1';if(hit)count++;
                List<String[]> got=win.confirm(hit?one(code):Collections.emptyList(),i,i*210);
                check(got.isEmpty()==(count<3),"missed frame "+pattern);
                if(count==3)break;
            }
        }
        win.clear();
        for(int i=0;i<5;i++)check(win.confirm(one("8410702019324"),i,i).isEmpty(),"checksum");
        List<String[]> duplicates=Arrays.asList(one(code).get(0),one("0"+code).get(0));
        check(win.confirm(duplicates,6,6).isEmpty()&&win.confirm(duplicates,6,7).isEmpty()&&win.confirm(duplicates,7,9).isEmpty(),"duplicates");
        check(win.confirm(one("3770024790009"),8,10).isEmpty()&&win.confirm(one(code),9,11).isEmpty(),"conflict");
        check(win.confirm(one(code),10,5000).isEmpty()&&win.confirm(one(code),11,5100).isEmpty(),"expired");
        win.clear();check(win.confirm(one(code),12,5200).isEmpty(),"restart");
        try{BottleReader.readFrameAll(null,640,480);throw new AssertionError("bad callback");}catch(IllegalArgumentException expected){}
        BitMatrix bits=new MultiFormatWriter().encode(code,BarcodeFormat.EAN_13,640,220);
        byte[] y=new byte[640*220],rot=new byte[y.length],cut=new byte[y.length];
        for(int j=0;j<220;j++)for(int i=0;i<640;i++){
            int v=0;
            for(int x=i-1;x<=i+1;x++)v+=bits.get(Math.max(0,Math.min(639,x)),j)?0:85;
            y[j*640+i]=rot[i*220+219-j]=(byte)v;
            cut[j*640+i]=(byte)(i<180?255:v);
        }
        for(int i=0;i<2;i++){
            List<String[]> result=BottleReader.readFrameAll(i==0?y:rot,i==0?640:220,i==0?220:640);
            check(result.size()==1&&result.get(0)[0].equals(code),"blur/rotate "+i);
        }
        check(BottleReader.readFrameAll(cut,640,220).isEmpty(),"partial EAN");
        android.database.sqlite.SQLiteDatabase db=MainActivity.db.getWritableDatabase();
        db.beginTransaction();
        try{
            for(String v:new String[]{"0","0.0","","unknown","0,5"})
                db.execSQL("INSERT INTO entry(source,id,name,key,abv) VALUES('qa',?,'qaairen','qaairen',?)",new Object[]{"qa"+v,v});
            check(MainActivity.db.tasteAdvanced(new JSONObject().put("maker","qaairen").put("abv","0")).length()==2,"zero ABV filter");
        }finally{db.endTransaction();}
        check("true".equals(r.js("(()=>{auditSetup('en','form');pendingForm={name:'QA',abv:0};renderForm();return backLabelFields('0.0% Vol Alcohol Free','').abv==='0'&&$('#f-abv').value==='0'&&String(readForm().abv)==='0'})()")),"zero ABV form");
        for(String lang:new String[]{"en","ru","es","it","fr"}){
            check("true".equals(r.js("(()=>{auditSetup('"+lang+"','settings');$('[data-act=bug]').click();let ok=!!$('#bug-text')&&!!$('[data-act=report-share]')&&!!$('[data-act=report-save]')&&$('.sheet').scrollWidth<=$('.sheet').clientWidth+2;closeSheet(true);return ok})()")),"report "+lang);
        }
        check("true".equals(r.js("(()=>{openReport();$('#bug-text').value='QA_ONLY';saveReport();closeSheet(true);openReport();let ok=$('#bug-text').value==='QA_ONLY';closeSheet(true);return ok})()")),"draft");
        Diagnostics.ui("scan","QA_ONLY");Diagnostics.error("QA_ONLY",new IOException("https://example.invalid/?key=QA_ONLY"));
        Diagnostics.frames(10,4,1,50,code);
        Diagnostics.io.submit(()->{
            long now=System.currentTimeMillis();
            File f=File.createTempFile("audit",".jsonl",a.getCacheDir());
            try(FileWriter out=new FileWriter(f)){
                out.write("{\"time\":"+(now-Diagnostics.DAY)+"}\n");
                for(int n=0;n<100;n++)out.write("{\"time\":"+now+",\"i\":"+n+"}\n");
            }
            String all=new String(Diagnostics.compact(f,now,Diagnostics.LIMIT),UTF_8);
            check(!all.contains(""+(now-Diagnostics.DAY)),"24h");
            check(Diagnostics.compact(f,now,300).length<=300&&f.length()<=300,"size");f.delete();
            String email="qa@example.invalid";
            Intent i=Report.create(a,email,"QA_ONLY",now);
            check(i.getAction().equals(Intent.ACTION_SEND)&&i.getStringExtra(Intent.EXTRA_SUBJECT).equals("[Terroir "+a.new Bridge().appVersion()+"] Bug report — "+Build.MODEL)&&email.equals(i.getStringArrayExtra(Intent.EXTRA_EMAIL)[0]),"mail");
            check((i.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0&&i.getClipData()!=null,"grant");
            Uri uri=i.getParcelableExtra(Intent.EXTRA_STREAM);
            int files=0;
            try(ZipInputStream in=new ZipInputStream(a.getContentResolver().openInputStream(uri))){
                for(ZipEntry e;(e=in.getNextEntry())!=null;){
                    files++;ByteArrayOutputStream buf=new ByteArrayOutputStream();byte[] b=new byte[2048];
                    for(int n;(n=in.read(b))!=-1;)buf.write(b,0,n);
                    String text=buf.toString("UTF-8");
                    check(!text.contains(email)&&!text.contains(code)&&text.contains("QA_ONLY")==e.getName().equals("description.txt"),"privacy "+e.getName());
                }
            }
            check(files==3&&!Report.create(a,"","",now).hasExtra(Intent.EXTRA_EMAIL),"share");
            try{ReportFileProvider.resolve(a,Uri.parse("content://"+a.getPackageName()+".reports/../events.jsonl"));throw new AssertionError("traversal");}catch(FileNotFoundException expected){}
            Report.cleanup(a,true);Diagnostics.clear();check(Diagnostics.snapshot().isEmpty(),"clear");
            return true;
        }).get();
        Report.prefs(a).edit().clear().commit();
        android.app.Instrumentation.ActivityMonitor monitor=r.addMonitor(BarcodeScanActivity.class.getName(),null,false);
        r.js("auditSetup('en','scan');$('[data-act=scan-live]').click();true");
        BarcodeScanActivity scan=(BarcodeScanActivity)r.waitForMonitorWithTimeout(monitor,6000);
        check(scan!=null,"scan entry");
        r.removeMonitor(monitor);
        Thread.sleep(800);
        r.runOnMainSync(()->{
            android.view.View root=scan.getWindow().getDecorView();
            scan.recover(new IOException());scan.recover(new IOException());scan.recover(new IOException());
            root.findViewWithTag("retry").performClick();
        });
        Thread.sleep(500);
        r.runOnMainSync(()->scan.getWindow().getDecorView().findViewWithTag("manual").performClick());
        Thread.sleep(800);
        check("true".equals(r.js("tab==='scan'&&!busy.scan&&document.activeElement.id==='barcode'")),"manual recovery");
        android.util.Log.i("TerroirUIQA","REPORT SCANNER ABV PASS");
    }
}
