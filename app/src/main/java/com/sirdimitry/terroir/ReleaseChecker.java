package com.sirdimitry.terroir;

import org.json.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Foreground-only check of the public, stable GitHub release. No package installation. */
final class ReleaseChecker {
    static final long INTERVAL=60L*60*1000;
    static final String API="https://api.github.com/repos/sirdimitry/terroir/releases/latest";
    static final String RELEASES="https://github.com/sirdimitry/terroir/releases";
    static boolean due(long last,long now){return last<0||now<last||now-last>=INTERVAL;}
    static boolean shouldStart(long last,long now,boolean running,boolean manual){return !running&&(manual||due(last,now));}
    static JSONObject manualResult(JSONObject found,String installed)throws JSONException {
        if(found==null||version(installed)==null)return new JSONObject().put("status","error");
        if(found.length()==0)return new JSONObject().put("status","current").put("version",installed);
        String remote=found.optString("version"),page=found.optString("releaseUrl");
        if(!newer(installed,remote)||!page.equals(RELEASES+"/tag/v"+remote))return new JSONObject().put("status","error");
        return new JSONObject().put("status","available").put("version",remote).put("releaseUrl",page);
    }
    static JSONObject apiResult(JSONObject release,String installed)throws JSONException {
        JSONObject parsed=parse(release,installed);if(parsed.length()>0)return parsed;
        String tag=release.optString("tag_name");
        if(version(installed)!=null&&version(tag)!=null&&tag.startsWith("v")&&!release.optBoolean("draft",true)&&!release.optBoolean("prerelease",true)&&release.optString("html_url").equals(RELEASES+"/tag/"+tag)&&!newer(installed,tag))return parsed;
        // An invalid or newer inaccessible release is not evidence that the current app is up to date.
        return null;
    }
    static int[] version(String raw){if(raw==null||!raw.matches("v?[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}"))return null;String[] s=raw.replaceFirst("^v","").split("\\.");return new int[]{Integer.parseInt(s[0]),Integer.parseInt(s[1]),Integer.parseInt(s[2])};}
    static boolean newer(String current,String remote){int[] a=version(current),b=version(remote);if(a==null||b==null)return false;for(int i=0;i<3;i++)if(a[i]!=b[i])return b[i]>a[i];return false;}
    static JSONObject parse(JSONObject release,String installed)throws JSONException {
        String tag=release.optString("tag_name"),v=tag.replaceFirst("^v","");
        if(release.optBoolean("draft",true)||release.optBoolean("prerelease",true)||!newer(installed,tag)||!tag.equals("v"+v))return new JSONObject();
        String page=RELEASES+"/tag/"+tag, filename="Terroir-"+v+".apk",asset=RELEASES+"/download/"+tag+"/"+filename;
        if(!page.equals(release.optString("html_url")))return new JSONObject();
        JSONArray files=release.optJSONArray("assets");if(files==null)return new JSONObject();
        for(int i=0;i<files.length();i++){JSONObject f=files.optJSONObject(i);if(f!=null&&filename.equals(f.optString("name"))&&"uploaded".equals(f.optString("state"))&&f.optLong("size",0)>0&&asset.equals(f.optString("browser_download_url")))return new JSONObject().put("version",v).put("releaseUrl",page).put("releasesUrl",RELEASES);}
        return new JSONObject();
    }
    static JSONObject fetchApi(String installed)throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(API).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(8000);c.setReadTimeout(8000);c.setRequestProperty("Accept","application/vnd.github+json");c.setRequestProperty("User-Agent","Terroir-Android-UpdateCheck");
        try{if(c.getResponseCode()!=200)return null;try(InputStream in=c.getInputStream();ByteArrayOutputStream buffer=new ByteArrayOutputStream()){byte[] b=new byte[8192];int count,total=0;while((count=in.read(b))!=-1){total+=count;if(total>1024*1024)return null;buffer.write(b,0,count);}return apiResult(new JSONObject(new String(buffer.toByteArray(),StandardCharsets.UTF_8)),installed);}}
        finally{c.disconnect();}
    }
    static JSONObject fetch(String installed)throws Exception{JSONObject api=null;try{api=fetchApi(installed);}catch(Exception ignored){}if(api!=null)return api;return fetchPublicRelease(installed);}
    /** Public release link is also the normal human-facing GitHub route. HEAD only, no APK download. */
    static JSONObject fetchPublicRelease(String installed)throws Exception{
      HttpURLConnection latest=(HttpURLConnection)new URL(RELEASES+"/latest").openConnection();latest.setRequestMethod("HEAD");latest.setInstanceFollowRedirects(false);latest.setConnectTimeout(6000);latest.setReadTimeout(6000);String page;
      try{int status=latest.getResponseCode();if(status!=301&&status!=302&&status!=307&&status!=308)return null;String location=latest.getHeaderField("Location");if(location==null)return null;page=new URL(new URL(RELEASES+"/latest"),location).toString();}finally{latest.disconnect();}
      if(!page.startsWith(RELEASES+"/tag/v"))return null;String tag=page.substring((RELEASES+"/tag/").length());if(version(tag)==null||!tag.startsWith("v"))return null;if(!newer(installed,tag))return new JSONObject();String v=tag.substring(1),asset=RELEASES+"/download/"+tag+"/Terroir-"+v+".apk";
      HttpURLConnection file=(HttpURLConnection)new URL(asset).openConnection();file.setRequestMethod("HEAD");file.setInstanceFollowRedirects(false);file.setConnectTimeout(6000);file.setReadTimeout(6000);try{int status=file.getResponseCode();String loc=file.getHeaderField("Location");boolean allowed=false;if(loc!=null){URL target=new URL(loc);allowed="https".equals(target.getProtocol())&&("release-assets.githubusercontent.com".equals(target.getHost())||"objects.githubusercontent.com".equals(target.getHost()));}if((status==200&&file.getContentLengthLong()>0)||(status>=300&&status<400&&allowed))return new JSONObject().put("version",v).put("releaseUrl",page).put("releasesUrl",RELEASES);return null;}finally{file.disconnect();}
    }
}
