package com.sirdimitry.terroir;

import android.database.sqlite.SQLiteDatabase;
import java.io.*;
import java.net.*;
import java.util.concurrent.TimeUnit;
import org.json.*;

/** Offline instrumentation. No real network traffic or personal data. */
final class NetworkAudit {
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);}

    private static void fails(IOException cause,int expected,String kind)throws Exception{
        int[] calls={0};
        try{
            WineStore.fetch(WineStore.WS,()->{calls[0]++;throw cause;});
            throw new AssertionError("Unexpected successful request");
        }catch(IOException caught){
            check(cause==caught&&expected==calls[0]&&WineStore.failure(caught).equals(kind),"request "+kind);
        }
    }

    static void run(MainActivity a)throws Exception{
        check(a.getPackageName().endsWith(".qa"),"test package only");
        fails(new WineStore.OpenTimeout(new SocketTimeoutException("QA_FORBIDDEN")),2,"connect_timeout");
        fails(new SocketTimeoutException("QA_FORBIDDEN"),2,"read_timeout");
        fails(new WineStore.HttpFailure(503,true),1,"http_5xx");
        fails(new WineStore.HttpFailure(404,false),1,"http_4xx");
        fails(new WineStore.HttpFailure(429,false),1,"http_4xx");
        fails(new InterruptedIOException("QA_FORBIDDEN"),1,"interrupted");
        int[] calls={0};
        int result=WineStore.fetch(WineStore.RUS,()->{
            if(++calls[0]==1)throw new WineStore.HttpFailure(502,false);
            return 7;
        });
        check(result==7&&calls[0]==2,"second GET");
        SQLiteDatabase database=MainActivity.db.getWritableDatabase();
        File fixture=File.createTempFile("rollback",".json",a.getCacheDir());
        try(FileWriter writer=new FileWriter(fixture)){writer.write("{\"response\":[]}");}
        try{
            check(MainActivity.db.count(database,WineStore.RUS)>0,"seed required");
            int before=MainActivity.db.count(database,WineStore.RUS);
            try{
                MainActivity.db.importFile(WineStore.RUS,fixture,(n,t)->{});
                throw new AssertionError("Empty import accepted");
            }catch(IOException expected){
                check(MainActivity.db.count(database,WineStore.RUS)==before,"retained inventory");
            }
        }finally{fixture.delete();}
        Diagnostics.label("front","captured",true,false);
        Diagnostics.label("QA_FORBIDDEN","captured",true,false);
        Diagnostics.catalog("QA_FORBIDDEN","lookup","ok",1,"none",10);
        Diagnostics.catalog(WineStore.XW,"lookup","ok",1,"QA_FORBIDDEN",10);
        String log=Diagnostics.io.submit(Diagnostics::snapshot).get(10,TimeUnit.SECONDS);
        check(log.contains("connect_timeout")&&log.contains("read_timeout")&&log.contains("http_5xx")
            &&log.contains("cancelled")&&!log.contains("QA_FORBIDDEN"),"diagnostic allowlist");
        android.util.Log.i("TerroirUIQA","INVENTORY RETRY CANCEL PRIVACY PASS");
    }
}
