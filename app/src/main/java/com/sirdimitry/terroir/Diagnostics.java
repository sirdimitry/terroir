package com.sirdimitry.terroir;

import android.content.*;
import android.os.*;
import android.util.AtomicFile;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Private JSONL. Only fixed IDs and counters cross the logging boundary. */
final class Diagnostics {
    static JSONObject obj(Object... args){
        JSONObject o=new JSONObject();
        try{for(int n=0;n<args.length;n+=2)o.put((String)args[n],args[n+1]);}catch(JSONException ignored){}
        return o;
    }
    static final int LIMIT=512*1024;
    static final long DAY=86400000L;
    static final ExecutorService io=Executors.newSingleThreadExecutor();
    static final Set<String> screens=ids("shelf taste catalog scan search settings form stores add detail report");
    static final Set<String> actions=ids("label-role-keep paper-repair guide-crop draft-same draft-new draft-cancel scan-reset guide-original add add-catalog add-manual add-menu add-record add-scan add-search atk-help back back-camera back-gallery barcode-help bug capacity catalog catalog-more check-update check-vintages choose-city choose-code choose-language choose-store choose-vintage close-sheet compare confirm-match db-delete db-import db-license db-load db-source delete-bottle detail edit excise-photo form form-camera form-gallery github-profile gs1-check guide-choose-code guide-code guide-next guide-photo guide-step label-move-front label-role-move label-role-skip language manual-conflict-keep manual-conflict-review manual-match manual-release-open motion photo-mode product-suggestion r-detail rating-detail rating-help rating-method record refresh-cat refresh-shelf report-clear report-delete report-preview report-reset report-save report-send report-share save-bottle scan scan-camera scan-code scan-gallery scan-live scan-manual scan-search search search-all search-cat settings shelf shelf-detail source-link store-clear store-refresh stores tab taste taste-kind taste-refs-toggle taste-reset taste-search taste-suggestion unlink visual-cancel visual-record");
    static final Set<String> tasks=ids("scanLabel crop labelCapture barcode bottleArt cachePic checkRelease deleteSource detail download image init lentaPage lentaSku lentaDetail lente ocr pickDb readBack report scanBarcode search status stores storesLive suggestProducts taste tasteAdvanced visualSearch web wineSensed");
    static final Set<String> lifecycle=ids("label_front label_back label_accepted label_retake label_adjust label_rotate resume pause start camera_open camera_close retry cancel photo manual torch confirmed no_result focus_ok focus_miss permission_denied");
    private static Set<String> ids(String s){return new HashSet<>(Arrays.asList(s.split(" ")));}
    private static volatile File file;
    private static volatile String screen="start";
    private static long oldest;
    private static volatile boolean damaged;
    static void init(Context c){
        file=new File(c.getFilesDir(),"events.jsonl");
        io.execute(()->{
            try{compact(file,System.currentTimeMillis(),LIMIT);}catch(Exception e){damaged=true;}
            Report.cleanup(c.getApplicationContext(),false);
        });
        event("start");
    }
    static void event(String id){
        if("label_front".equals(id)||"label_back".equals(id))screen="label";
        if("camera_open".equals(id)&&!"label".equals(screen))screen="scanner";
        if(lifecycle.contains(id))write(obj("event",id));
    }
    static void ui(String page,String action){
        if(!screens.contains(page))return;
        if(!page.equals(screen)){
            write(obj("event","screen","from",screen,"to",page));screen=page;
        }
        if(action!=null&&actions.contains(action))write(obj("event","tap","action",action));
    }
    static void task(String id,String phase,long ms){
        if(tasks.contains(id)&&Arrays.asList("start","end","error").contains(phase))
            write(obj("event","task","id",id,"phase",phase,"ms",Math.min(86400000,Math.max(0,ms))));
    }
    private static final Set<String> sources=ids("roskachestvo xwines lwin winesensed openfoodfacts lenta all");
    private static final Set<String> operations=ids("lookup download import inventory refresh request");
    private static final Set<String> results=ids("ok error partial no_match cancelled retry");
    private static final Set<String> failures=ids("none dns connect connect_timeout read read_timeout tls http_3xx http_4xx http_5xx interrupted invalid io");
    private static final Set<String> roles=ids("front back unknown");
    private static final Set<String> outcomes=ids("captured cropped cancelled failed preview visible fallback missing saved derived skipped");
    static void label(String role,String outcome,boolean front,boolean back){
        if(roles.contains(role)&&outcomes.contains(outcome))
            write(obj("event","label","role",role,"outcome",outcome,"front",front,"back",back));
    }
    static void catalog(String source,String operation,String result,int count,String failure,long ms){
        if(sources.contains(source)&&operations.contains(operation)&&results.contains(result)&&failures.contains(failure))
            write(obj("event","catalog","source",source,"operation",operation,"result",result,
                      "count",Math.max(0,count),"failure",failure,"ms",Math.max(0,Math.min(ms,86400000L))));
    }
    static void frames(int frames,int hits,int rejected,long elapsed,String format){
        String safe=format.matches("(?:EAN_8|EAN_13|UPC_A|UPC_E|DATA_MATRIX|QR_CODE|EGAIS_FSM)(?: / (?:EAN_8|EAN_13|UPC_A|UPC_E|DATA_MATRIX|QR_CODE))*")?format:"none";
        write(obj("event","frames","count",frames,"validFrames",hits,"rejectedCandidates",rejected,"decodeMs",elapsed,"format",safe));
    }
    static void error(String site,Throwable e){
        JSONArray stack=new JSONArray();
        for(StackTraceElement f:e.getStackTrace()){
            if(stack.length()>=6)break;
            if(f.getClassName().startsWith("com.sirdimitry.terroir.")){
                String owner=f.getClassName().substring("com.sirdimitry.terroir.".length()).split("\\$")[0];
                if(owner.matches("[A-Za-z]+"))stack.put(owner+":"+f.getLineNumber());
            }
        }
        String kind=e instanceof java.net.SocketTimeoutException?"timeout":e instanceof java.net.UnknownHostException?"dns":e instanceof java.net.ConnectException?"connect":e instanceof InterruptedIOException||e instanceof InterruptedException||e instanceof CancellationException?"cancelled":e instanceof IOException?"IO":e instanceof TimeoutException?"timeout":e instanceof SecurityException?"permission":e instanceof OutOfMemoryError?"memory":e instanceof IllegalArgumentException?"argument":"internal";
        write(obj("event","error","site",Arrays.asList("camera","torch","focus","stop","release","frame","bridge","ocr","export","web").contains(site)?site:"other","kind",kind,"stack",stack));
    }
    private static void write(JSONObject item){
        File f=file;if(f==null)return;
        long now=System.currentTimeMillis();
        byte[] line=(obj("time",now,"screen",screen,"data",item)+"\n").getBytes(UTF_8);
        io.execute(()->{
            try{
                if(f.length()+line.length>LIMIT||now-oldest>=DAY||oldest>now)
                    compact(f,now,f.length()+line.length>LIMIT?LIMIT*3/4:LIMIT);
                if(f.length()==0)oldest=now;
                try(FileOutputStream stream=new FileOutputStream(f,true)){stream.write(line);}
            }catch(Exception e){damaged=true;}
        });
    }
    // Called on the serial I/O executor. Preserve the last complete snapshot on failure.
    static byte[] compact(File f,long now,int cap)throws Exception{
        AtomicFile atomic=new AtomicFile(f);
        Deque<byte[]> rows=new ArrayDeque<>();int size=0;
        try(BufferedReader reader=new BufferedReader(new InputStreamReader(atomic.openRead(),UTF_8))){
            for(String line;(line=reader.readLine())!=null;){
                try{
                    long time=new JSONObject(line).getLong("time");
                    if(time<=now-DAY||time>now)continue;
                    byte[] b=(line+"\n").getBytes(UTF_8);
                    rows.add(b);size+=b.length;
                    while(size>cap)size-=rows.removeFirst().length;
                }catch(JSONException bad){damaged=true;}
            }
        }catch(FileNotFoundException e){if(f.exists())throw e;}
        ByteArrayOutputStream data=new ByteArrayOutputStream(size);
        for(byte[] b:rows)data.write(b);
        if(f.length()!=size){
            FileOutputStream out=atomic.startWrite();
            try{data.writeTo(out);atomic.finishWrite(out);}catch(Exception e){atomic.failWrite(out);throw e;}
        }
        if(f.equals(file))oldest=rows.isEmpty()?now:new JSONObject(new String(rows.peekFirst(),UTF_8)).getLong("time");
        return data.toByteArray();
    }
    static String snapshot()throws Exception{return new String(compact(file,System.currentTimeMillis(),LIMIT),UTF_8);}
    static String state(){return "screen="+screen+", logIO="+(damaged?"partial":"ok");}
    static void clear(){new AtomicFile(file).delete();oldest=0;damaged=false;}
}
