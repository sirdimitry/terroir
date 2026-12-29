package com.sirdimitry.terroir;

import android.content.*;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.charset.StandardCharsets.UTF_8;

final class Report {
    static File dir(Context c){return new File(c.getCacheDir(),"reports");}
    static void cleanup(Context c,boolean all){
        File[] files=dir(c).listFiles();if(files==null)return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
        int n=0;
        for(File f:files)if(all||System.currentTimeMillis()-f.lastModified()>=Diagnostics.DAY||++n>3)f.delete();
    }
    static SharedPreferences prefs(Context c){return c.getSharedPreferences("bugReport",0);}
    static boolean address(String s){return s.length()<=254&&android.util.Patterns.EMAIL_ADDRESS.matcher(s).matches();}
    static String summary(Context c,long time)throws Exception{
        PackageInfo info=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
        return "Terroir "+info.versionName+" ("+info.versionCode+")\n"+Build.MODEL+" · Android "+Build.VERSION.RELEASE+
            " (API "+Build.VERSION.SDK_INT+")\n"+java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).toOffsetDateTime()+
            "\n"+Diagnostics.state()+" · events.jsonl (24 h, ZIP)";
    }
    static Intent create(Context c,String recipient,String description,long time)throws Exception{
        if(!recipient.isEmpty()&&!address(recipient)||description.length()>4000)throw new IllegalArgumentException();
        String summary=summary(c,time),log=Diagnostics.snapshot();
        File d=dir(c);if(!d.isDirectory()&&!d.mkdirs())throw new IOException();
        File file=new File(d,"Terroir-"+UUID.randomUUID()+".zip");
        try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(file))){
            entry(zip,"events.jsonl",log);entry(zip,"summary.txt",summary);entry(zip,"description.txt",description);
        }catch(Exception e){file.delete();throw e;}
        cleanup(c,false);
        Uri uri=Uri.parse("content://"+c.getPackageName()+".reports/"+file.getName());
        String version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;
        Intent send=new Intent(Intent.ACTION_SEND).setType("application/zip")
            .putExtra(Intent.EXTRA_SUBJECT,"[Terroir "+version+"] Bug report — "+Build.MODEL)
            .putExtra(Intent.EXTRA_TEXT,summary+"\n\n"+description)
            .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        if(!recipient.isEmpty())send.putExtra(Intent.EXTRA_EMAIL,new String[]{recipient});
        send.setClipData(ClipData.newRawUri("Terroir ZIP",uri));
        return send;
    }
    private static void entry(ZipOutputStream z,String name,String value)throws IOException{
        z.putNextEntry(new ZipEntry(name));z.write(value.getBytes(UTF_8));z.closeEntry();
    }
    static Intent chooser(Context c,Intent send,boolean mail){
        if(!mail){
            send.removeExtra(Intent.EXTRA_SUBJECT);
            send.removeExtra(Intent.EXTRA_TEXT);
        }
        if(mail){
            android.content.pm.PackageManager pm=c.getPackageManager();
            Set<String> email=new HashSet<>();
            for(android.content.pm.ResolveInfo app:pm.queryIntentActivities(new Intent(Intent.ACTION_SENDTO,Uri.parse("mailto:")),0))
                email.add(app.activityInfo.packageName);
            List<Intent> targets=new ArrayList<>();
            for(String pkg:email){
                Intent target=new Intent(send).setPackage(pkg);
                if(target.resolveActivity(pm)!=null)targets.add(target);
            }
            if(!targets.isEmpty()){
                Intent choice=Intent.createChooser(targets.remove(0),"Terroir ZIP");
                if(!targets.isEmpty())choice.putExtra(Intent.EXTRA_INITIAL_INTENTS,targets.toArray(new Intent[0]));
                return choice;
            }
            // No mail handler. Never give the recipient to an unrelated share target.
            send.removeExtra(Intent.EXTRA_EMAIL);
            send.removeExtra(Intent.EXTRA_SUBJECT);
            send.removeExtra(Intent.EXTRA_TEXT);
        }
        return Intent.createChooser(send,"Terroir ZIP");
    }
    static void run(MainActivity a,String id,String op,long time){
        Diagnostics.io.execute(()->{
            try{
                SharedPreferences p=prefs(a);
                switch(op){
                    case "preview":
                        String log=Diagnostics.snapshot();
                        a.finish(id,summary(a,time)+"\n\n"+log);return;
                    case "delete":cleanup(a,true);a.finish(id,"ok");return;
                    case "clear":Diagnostics.clear();cleanup(a,true);a.finish(id,"ok");return;
                    case "share":case "send":case "save":
                        Intent intent=create(a,op.equals("send")?p.getString("recipient",""):"",p.getString("description",""),time);
                        a.runOnUiThread(()->{
                            try{
                                if(op.equals("save")){
                                    Uri uri=intent.getParcelableExtra(Intent.EXTRA_STREAM);
                                    p.edit().putString("pending",uri.toString()).apply();
                                    a.startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/zip")
                                        .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"Terroir.zip"),45);
                                }else a.startActivity(chooser(a,intent,op.equals("send")));
                                a.finish(id,"ok");
                            }catch(Exception e){Diagnostics.error("export",e);a.finish(id,"error");}
                        });return;
                    default:a.finish(id,"error");
                }
            }catch(Exception e){Diagnostics.error("export",e);a.finish(id,"error");}
        });
    }
    static void save(MainActivity a,Uri target){
        Diagnostics.io.execute(()->{
            try(FileInputStream in=new FileInputStream(ReportFileProvider.resolve(a,Uri.parse(prefs(a).getString("pending",""))));
                OutputStream out=a.getContentResolver().openOutputStream(target)){
                byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
            }catch(Exception e){
                Diagnostics.error("export",e);
                a.runOnUiThread(()->a.w.evaluateJavascript("toast(reportText(9))",null));
            }
        });
    }
}
