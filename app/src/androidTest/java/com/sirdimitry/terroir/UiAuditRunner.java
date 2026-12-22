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
    MainActivity a; boolean quick,market;
    @Override public void onCreate(Bundle b){super.onCreate(b);quick="true".equals(b.getString("quick"));market="true".equals(b.getString("market"));start();}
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
            String script;
            try(InputStream in=getContext().getAssets().open("ui-audit.js");ByteArrayOutputStream buf=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)buf.write(b,0,n);script=buf.toString("UTF-8");}
            js(script);
            if(quick){
                String autofill=js("(()=>{let a={source:'openfoodfacts',name:'Vino',brand:'CASTILLO DE ALBAI',barcode:'8410702019323',country:'Spain',volume:'750 ml',price:1000};let f=scanAutofill([a],'08410702019323');return !!f&&f.name==='CASTILLO DE ALBAI \u2014 Vino'&&f.brand===a.brand&&f.country==='Spain'&&f.barcode==='08410702019323'&&!f.purchasePrice&&!f.uid&&scanAutofill([a,{...a,year:'2022'},{...a,year:'2023'}],a.barcode)===null&&scanAutofill([a],'9521101530001')===null})()");
                if(!"true".equals(autofill))throw new AssertionError("Autofill exact/conflict checks failed: "+autofill);
                Log.i("TerroirUIQA","AUTOFILL exact GTIN, conflicting vintages, unrelated GTIN PASS");
                size(320,640,100);
                String interactions=js("JSON.stringify(auditInteractions())");
                Log.i("TerroirUIQA","INTERACTIONS "+interactions);
                size(320,300,100);
                js("auditSetup('ru','form');document.querySelector('#f-notes').focus();nativeKeyboard(true);keepInputVisible();true");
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
            String[] views={"shelf","catalog","stores","taste","taste-results","scan","scan-results","search","detail","local-detail","form","add","settings","language","barcode-help","rating-help","suggestions"};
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
