package com.sirdimitry.terroir;

import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

/** A durable receipt per deliberate save; retries can finish metadata, never add bottles. */
final class ShelfJournal {
    static JSONArray array(SharedPreferences p,String key)throws JSONException{return new JSONArray(p.getString(key,"[]"));}
    static int index(JSONArray a,String uid){for(int i=0;i<a.length();i++)if(uid.equals(a.optJSONObject(i).optString("uid")))return i;return -1;}
    static JSONArray upsert(JSONArray shelf,JSONObject bottle)throws JSONException{
        String uid=bottle.optString("uid");if(uid.isEmpty())throw new JSONException("Missing bottle ID");int at=index(shelf,uid);if(at>=0)shelf.put(at,bottle);else shelf.put(bottle);return shelf;
    }
    static boolean remotePhoto(String u){return u.startsWith("https://cdn.api.lenta.com/")||u.startsWith("https://rskrf.ru/")||u.startsWith("https://images.openfoodfacts.org/");}
    static boolean pending(JSONObject j){return "pending".equals(j.optString("photoState"))||"pending".equals(j.optString("linkState"))||"pending".equals(j.optString("enrichState"));}
    static String norm(String x){return java.text.Normalizer.normalize(x==null?"":x,java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
    static String volume(String v){java.util.regex.Matcher m=java.util.regex.Pattern.compile("([0-9]+(?:[.,][0-9]+)?)\\s*(ml|cl|l|\u043c\u043b|\u043b)$",java.util.regex.Pattern.CASE_INSENSITIVE|java.util.regex.Pattern.UNICODE_CASE).matcher(v.trim());if(!m.find())return norm(v);double n=Double.parseDouble(m.group(1).replace(',','.'));String unit=m.group(2).toLowerCase(Locale.ROOT);return String.valueOf(Math.round(n*(unit.equals("l")||unit.equals("\u043b")?1000:unit.equals("cl")?10:1)));}
    static boolean sameBottle(JSONObject a,JSONObject b){
        if(!norm(a.optString("year")).equals(norm(b.optString("year")))||!volume(a.optString("volume")).equals(volume(b.optString("volume"))))return false;
        String x=WineCodes.parse(a.optString("barcode")),y=WineCodes.parse(b.optString("barcode"));if(!x.isEmpty()&&!y.isEmpty())return WineCodes.variants(x).contains(y);
        String an=norm(a.optString("name")),bn=norm(b.optString("name"));return !an.isEmpty()&&an.equals(bn)&&norm(a.optString("brand")).equals(norm(b.optString("brand")));
    }
    static JSONArray onlyPending(JSONArray jobs)throws JSONException{JSONArray out=new JSONArray();for(int i=0;i<jobs.length();i++){JSONObject j=jobs.getJSONObject(i);if(pending(j))out.put(j);}return out;}
    static String result(JSONArray shelf,boolean duplicate,String uid)throws JSONException{return new JSONObject().put("shelf",shelf).put("duplicate",duplicate).put("uid",uid).toString();}
    static String identity(JSONObject b){return String.join("|",b.optString("name"),b.optString("barcode"),b.optString("year"),b.optString("volume"),b.optString("kind"));}
    static synchronized String commit(SharedPreferences p,JSONObject bottle,String op,boolean isNew)throws JSONException{
        JSONArray shelf=array(p,"shelf"),jobs=array(p,"shelfOps");String uid=bottle.optString("uid");if(uid.isEmpty()||op.isEmpty())return "";
        for(int i=0;i<jobs.length();i++){JSONObject j=jobs.getJSONObject(i);if(op.equals(j.optString("op"))){return uid.equals(j.optString("uid"))?result(shelf,false,uid):"";}}
        int existing=index(shelf,uid);if(isNew&&existing>=0)return result(shelf,false,uid);if(!isNew&&existing<0)return "";
        for(int i=0;i<shelf.length();i++){JSONObject other=shelf.getJSONObject(i);if(!uid.equals(other.optString("uid"))&&sameBottle(other,bottle))return result(shelf,true,other.optString("uid"));}
        if(shelf.length()>=10000&&existing<0)return "";upsert(shelf,bottle);
        for(int i=0;i<jobs.length();i++){JSONObject j=jobs.getJSONObject(i);if(uid.equals(j.optString("uid"))){j.put("photoState","superseded");j.put("linkState","superseded");j.put("enrichState","superseded");}}
        String photo=bottle.optString("photo");boolean link=bottle.optJSONObject("linked")==null&&!"lenta".equals(bottle.optString("source"))&&!bottle.optString("year").isEmpty()&&!bottle.optString("volume").isEmpty();
        boolean enrich=!bottle.optString("source").isEmpty()&&!identity(bottle).equals(bottle.optString("enrichmentKey"));
        if(remotePhoto(photo)||link||enrich)jobs.put(new JSONObject().put("op",op).put("uid",uid).put("created",System.currentTimeMillis()).put("photoUrl",photo).put("photoState",remotePhoto(photo)?"pending":"done").put("linkState",link?"pending":"done").put("enrichState",enrich?"pending":"done").put("identity",identity(bottle)).put("name",bottle.optString("name")).put("year",bottle.optString("year")).put("volume",bottle.optString("volume")).put("attempts",0));
        jobs=onlyPending(jobs);if(shelf.toString().length()>5000000)return "";
        return p.edit().putString("shelf",shelf.toString()).putString("shelfOps",jobs.toString()).commit()?result(shelf,false,uid):"";
    }
    static synchronized JSONArray outstanding(SharedPreferences p)throws JSONException{JSONArray a=array(p,"shelfOps"),out=new JSONArray();for(int i=0;i<a.length();i++){JSONObject j=a.getJSONObject(i);if(pending(j))out.put(j);}return out;}
    static synchronized String complete(SharedPreferences p,String op,String type,JSONObject patch)throws JSONException{
        if(!type.equals("photo")&&!type.equals("link")&&!type.equals("enrich"))return "";JSONArray shelf=array(p,"shelf"),jobs=array(p,"shelfOps");String state=type+"State";
        for(int i=0;i<jobs.length();i++){JSONObject j=jobs.getJSONObject(i);if(!op.equals(j.optString("op")))continue;if(!"pending".equals(j.optString(state)))return shelf.toString();int at=index(shelf,j.optString("uid"));String outcome="obsolete";
            if(at>=0){JSONObject b=shelf.getJSONObject(at);if(type.equals("photo")&&j.optString("photoUrl").equals(b.optString("photo"))){String image=patch.optString("photo");if(!image.matches("https://terroir\\.local/photo/[a-f0-9-]+\\.jpg"))return "";if(remotePhoto(j.optString("photoUrl"))&&b.optString("catalogPhoto").isEmpty())b.put("catalogPhoto",j.optString("photoUrl"));b.put("photo",image);if("lenta".equals(b.optString("source"))&&!"front".equals(b.optString("photoRole")))b.put("photoRole","catalog");if(b.optString("artKey").contains(j.optString("photoUrl")))b.put("artKey",b.optString("artKey").replace(j.optString("photoUrl"),image));String art=patch.optString("art");if(art.matches("https://terroir\\.local/art/[a-f0-9-]+\\.png")&&b.optString("art").isEmpty()){b.put("art",art);b.put("artSource",b.optString("link"));b.put("artKey",String.join("|",b.optString("barcode"),b.optString("catalogPhoto",image),b.optString("year"),b.optString("volume"),"",b.optJSONObject("linked")==null?b.optString("id"):b.optJSONObject("linked").optString("id")));}outcome="done";}else if(type.equals("link")&&b.optJSONObject("linked")==null&&j.optString("name").equals(b.optString("name"))&&j.optString("year").equals(b.optString("year"))&&j.optString("volume").equals(b.optString("volume"))){JSONObject linked=patch.optJSONObject("linked");if(linked!=null)b.put("linked",linked);outcome="done";}else if(type.equals("enrich")&&j.optString("identity").equals(identity(b))){JSONObject fields=patch.optJSONObject("fields"),sources=patch.optJSONObject("sources"),provenance=b.optJSONObject("fieldSources");if(provenance==null)provenance=new JSONObject();if(fields!=null)for(String k:Arrays.asList("brand","grapes","country","region","year","volume","kind","abv","sweetness","body","acidity","pairing","elaborate","description","photo","barcode")){if(b.optString(k).isEmpty()&&!fields.optString(k).isEmpty()){b.put(k,fields.optString(k));if(sources!=null)provenance.put(k,sources.optString(k));}}b.put("fieldSources",provenance).put("enrichmentKey",identity(b));if(remotePhoto(b.optString("photo"))&&!b.optString("photo").equals(j.optString("photoUrl"))){j.put("photoUrl",b.optString("photo")).put("photoState","pending");}if(b.optJSONObject("linked")==null&&!"lenta".equals(b.optString("source"))&&!b.optString("year").isEmpty()&&!b.optString("volume").isEmpty()){j.put("name",b.optString("name")).put("year",b.optString("year")).put("volume",b.optString("volume")).put("linkState","pending");}outcome="done";}}
            j.put(state,outcome).put("updated",System.currentTimeMillis());return p.edit().putString("shelf",shelf.toString()).putString("shelfOps",onlyPending(jobs).toString()).commit()?shelf.toString():"";
        }return shelf.toString();
    }
    static synchronized void fail(SharedPreferences p,String op,String reason)throws JSONException{JSONArray jobs=array(p,"shelfOps");for(int i=0;i<jobs.length();i++){JSONObject j=jobs.getJSONObject(i);if(op.equals(j.optString("op"))&&pending(j)){j.put("attempts",j.optInt("attempts")+1).put("lastAttempt",System.currentTimeMillis()).put("lastError",reason==null?"Unknown":reason.substring(0,Math.min(160,reason.length())));break;}}p.edit().putString("shelfOps",jobs.toString()).commit();}
}
