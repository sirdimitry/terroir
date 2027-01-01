package com.sirdimitry.terroir;

import android.text.Html;
import org.json.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

/** Public product metadata only. Never read or replace a selected shop's price from a public page. */
final class LentaProductDetails {
    private LentaProductDetails(){}
    static boolean permitted(String sku,String page){
        if(sku==null||!sku.matches("[0-9]{1,14}")||page==null)return false;
        try{
            URI u=new URI(page);String host=u.getHost();
            return "https".equals(u.getScheme())&&("lenta.com".equals(host)||"www.lenta.com".equals(host))&&u.getPort()==-1&&u.getRawUserInfo()==null&&u.getRawQuery()==null&&u.getRawFragment()==null&&u.getRawPath().matches("/product/[A-Za-z0-9_-]+-"+sku+"/?");
        }catch(Exception e){return false;}
    }
    static JSONObject fetch(String sku,String page)throws Exception{
        if(!permitted(sku,page))throw new IOException("Product source unavailable");
        URL u=new URL(page);
        for(int i=0;i<3;i++){
            HttpURLConnection h=(HttpURLConnection)u.openConnection();
            h.setInstanceFollowRedirects(false);h.setConnectTimeout(6000);h.setReadTimeout(8000);
            h.setRequestProperty("User-Agent","Terroir/0.1 (Android wine catalog)");
            h.setRequestProperty("Accept","text/html, application/xhtml+xml");
            try{
                int code=h.getResponseCode();
                if(code>=300&&code<400){String loc=h.getHeaderField("Location");if(loc==null)throw new IOException("No product location");URL next=new URL(u,loc);if(!permitted(sku,next.toExternalForm()))throw new IOException("Product source changed");u=next;continue;}
                if(code!=200)throw new IOException("Product card unavailable");
                try(InputStream in=h.getInputStream()){return parse(sku,WineStore.read(in,3*1024*1024));}
            }finally{h.disconnect();}
        }
        throw new IOException("Product card unavailable");
    }
    static String plain(String html,int max){
        if(html==null||html.length()>100000)return "";
        String text=Html.fromHtml(html.replaceAll("(?is)<(?:script|style)\\b[^>]*>.*?</(?:script|style)>",""),Html.FROM_HTML_MODE_LEGACY).toString().replaceAll("\\s+"," ").trim();
        if(text.length()>max)text=text.substring(0,max).trim();
        return text;
    }
    static JSONObject product(Object node,String sku,int depth){
        if(depth>6)return null;
        if(node instanceof JSONArray){JSONArray a=(JSONArray)node;for(int i=0;i<Math.min(a.length(),100);i++){JSONObject p=product(a.opt(i),sku,depth+1);if(p!=null)return p;}}
        if(node instanceof JSONObject){JSONObject o=(JSONObject)node;
            String type=o.optString("@type");if(type.contains("Product")&&(sku.equals(o.optString("sku"))||sku.equals(o.optString("productID")))&&!o.optString("name").isEmpty())return o;
            if(o.has("@graph"))return product(o.opt("@graph"),sku,depth+1);
        }
        return null;
    }
    static void put(JSONObject result,String key,String value,int max)throws JSONException{
        String text=plain(value,max);if(!text.isEmpty())result.put(key,text);
    }
    static JSONObject parse(String sku,String html)throws Exception{
        if(html==null||html.length()>3*1024*1024||!sku.matches("[0-9]{1,14}"))throw new IOException("Invalid product card");
        JSONObject out=new JSONObject();out.put("id",sku);
        Matcher scripts=Pattern.compile("(?is)<script\\b[^>]*type\\s*=\\s*[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>").matcher(html);
        while(scripts.find())try{
            JSONObject p=product(new JSONTokener(scripts.group(1).trim()).nextValue(),sku,0);
            if(p==null)continue;
            put(out,"name",p.optString("name"),240);put(out,"description",p.optString("description"),1800);
            Object brand=p.opt("brand");if(brand instanceof JSONObject)put(out,"brand",((JSONObject)brand).optString("name"),150);else if(brand instanceof String)put(out,"brand",(String)brand,150);
            Object im=p.opt("image");if(im instanceof JSONArray)im=((JSONArray)im).opt(0);if(im instanceof JSONObject)im=((JSONObject)im).optString("url");
            String image=WineStore.validLentaImage(String.valueOf(im),sku);if(!image.isEmpty())out.put("photo",image);
            if(out.has("description"))return out;
        }catch(JSONException ignored){}
        // SSR product page fallback: verify displayed article number and a product heading.
        String visible=html.replaceAll("(?is)<(?:script|style)\\b[^>]*>.*?</(?:script|style)>","");
        Matcher h1=Pattern.compile("(?is)<h1\\b[^>]*>(.*?)</h1>").matcher(visible);
        String title=h1.find()?plain(h1.group(1),240):"";
        if(title.isEmpty())throw new IOException("Product title unavailable");
        String text=Html.fromHtml(visible,Html.FROM_HTML_MODE_LEGACY).toString().replaceAll("\\s+"," ");
        if(!Pattern.compile("(?iu)Артикул\\s*[:№]?\\s*"+sku+"(?![0-9])").matcher(text).find())throw new IOException("Product identity unconfirmed");
        out.put("name",title);
        Matcher headings=Pattern.compile("(?is)<h[2-6]\\b[^>]*>(.*?)</h[2-6]>").matcher(visible);
        while(headings.find())if("Описание".equalsIgnoreCase(plain(headings.group(1),100))){
            int start=headings.end(),end=headings.find()?headings.start():Math.min(visible.length(),start+20000);
            String desc=plain(visible.substring(start,Math.min(end,start+20000)),1800);
            int offer=desc.indexOf("Предложение не является");if(offer>=0)desc=desc.substring(0,offer).trim();
            if(!desc.isEmpty())out.put("description",desc);break;
        }
        if(!out.has("description"))throw new IOException("Product description unavailable");
        return out;
    }
}
