package com.sirdimitry.terroir;
import android.content.*; import android.database.Cursor; import android.database.sqlite.*; import org.json.*; import java.io.*; import java.net.*; import java.text.Normalizer; import java.util.*; import java.util.zip.*;

final class WineStore extends SQLiteOpenHelper {
 static final String RUS="roskachestvo", XW="xwines", LWIN="lwin", WS="winesensed", OFF="openfoodfacts", LENTA="lenta";
 static final String[] COL={"id","name","barcode","brand","grapes","country","region","year","body","acidity","kind","photo","rating","description","link","volume","price","regular","stock","shop","seen","key","abv","pairing","elaborate","sweetness"};
 static final String RUS_URL="https://rskrf.ru/rest/1/products/wine", X_URL="https://drive.usercontent.google.com/download?id=1my7LdDN2eNT7l7hJERH42EQ_TZikfrWu&export=download&confirm=t", WS_URL="https://ndownloader.figshare.com/files/41226051";
 final Context c;
 WineStore(Context c){super(c,"terroir_sources.db",null,2);this.c=c;}
 public void onCreate(SQLiteDatabase d){StringBuilder s=new StringBuilder("CREATE TABLE entry(source TEXT NOT NULL");for(String x:COL)s.append(",").append(x).append(" TEXT");s.append(",PRIMARY KEY(source,id))");d.execSQL(s.toString());d.execSQL("CREATE INDEX entry_barcode ON entry(barcode)");d.execSQL("CREATE INDEX entry_source ON entry(source)");d.execSQL("CREATE TABLE state(source TEXT PRIMARY KEY, updated INTEGER, count INTEGER, bytes INTEGER, note TEXT)");}
 public void onUpgrade(SQLiteDatabase d,int oldv,int newv){if(oldv<2){for(String col:new String[]{"abv","pairing","elaborate","sweetness"})d.execSQL("ALTER TABLE entry ADD COLUMN "+col+" TEXT");}}
 @Override public void onOpen(SQLiteDatabase d){super.onOpen(d);if(!d.isReadOnly())d.execSQL("CREATE TABLE IF NOT EXISTS lenta_images(id TEXT PRIMARY KEY,urls TEXT NOT NULL)");}
 static String validLentaImage(String value,String sku){
     try{URI u=URI.create(value);String path=u.getPath();if("https".equals(u.getScheme())&&"cdn.api.lenta.com".equalsIgnoreCase(u.getHost())&&u.getUserInfo()==null&&sku.matches("[0-9]+")&&path!=null&&path.contains("/photo/"+sku+"/"))return u.toString();}catch(Exception ignored){}
     return "";
 }
 static JSONArray imageCandidates(JSONObject item,String sku){
     LinkedHashSet<String> out=new LinkedHashSet<>();JSONArray images=item.optJSONArray("images");ArrayList<JSONObject> ordered=new ArrayList<>();
     if(images!=null)for(int i=0;i<images.length();i++){JSONObject j=images.optJSONObject(i);if(j!=null)ordered.add(j);}
     ordered.sort(Comparator.comparingInt(x->x.optInt("position",999)));
     for(JSONObject image:ordered){
       for(String key:Arrays.asList("pathLarge","pathOriginal","pathMedium","pathPreview","pathIcon","url","imgUrl","thumbnail")){
          String u=validLentaImage(val(image,key),sku);if(!u.isEmpty()){out.add(u);break;}
       }
     }
     for(String key:Arrays.asList("imageUrl","imgUrl","thumbnail","photo")){String u=validLentaImage(val(item,key),sku);if(!u.isEmpty())out.add(u);}
     return new JSONArray(out);
 }
 static String largeLentaImage(String u,String sku){String safe=validLentaImage(u,sku);return safe.replaceFirst("/resample/webp/(?:100|250|500)x(?:100|250|500)/photo/","/resample/webp/900x900/photo/");}
 JSONArray lentaImages(String sku)throws Exception{
     JSONArray out=new JSONArray();if(!sku.matches("[0-9]+"))return out;SQLiteDatabase d=getReadableDatabase();LinkedHashSet<String> urls=new LinkedHashSet<>();
     try(Cursor cur=d.rawQuery("SELECT urls FROM lenta_images WHERE id=?",new String[]{sku})){if(cur.moveToFirst()){JSONArray a=new JSONArray(cur.getString(0));for(int i=0;i<a.length();i++){String u=validLentaImage(a.optString(i),sku);if(!u.isEmpty())urls.add(u);}}}
     try(Cursor cur=d.rawQuery("SELECT photo FROM entry WHERE source='lenta' AND id=?",new String[]{sku})){if(cur.moveToFirst()){String u=validLentaImage(cur.getString(0),sku);if(!u.isEmpty()){urls.add(largeLentaImage(u,sku));urls.add(u);}}}
     for(String u:urls)out.put(u);return out;
 }
 interface Progress{void report(int n,String text);}
 static String norm(String x){if(x==null)return "";return Normalizer.normalize(x.toLowerCase(Locale.ROOT),Normalizer.Form.NFD).replaceAll("\\p{M}","").replace('ё','е').replaceAll("[^\\p{L}\\p{N}]+"," ").trim();}
 static String year(String x){java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?:19|20)\\d{2}").matcher(x);String y="";while(m.find())y=m.group();return y;}
 static String val(JSONObject o,String k){Object v=o.opt(k);return v==null||v==JSONObject.NULL?"":String.valueOf(v);}
 static JSONObject obj(String... args){JSONObject j=new JSONObject();try{for(int i=0;i<args.length;i+=2)j.put(args[i],args[i+1]);}catch(Exception e){throw new IllegalStateException(e);}return j;}
 static String escLike(String x){return x.replace("\\","\\\\").replace("%","\\%").replace("_","\\_");}
 void put(SQLiteDatabase d,String source,JSONObject o)throws Exception {String id=val(o,"id"),n=val(o,"name");if(id.isEmpty()||n.isEmpty())return;if(source.equals(RUS)||source.equals(LENTA)){String k=norm(n);if(source.equals(RUS)&&val(o,"country").isEmpty())o.put("country","Russia");if(val(o,"kind").isEmpty()){String kind=k.contains("игрист")?"Sparkling":k.contains("красн")?"Red":k.contains("белое")?"White":k.contains("розов")?"Rosé":"";o.put("kind",kind);}if(val(o,"sweetness").isEmpty()){String sweet=k.contains("полуслад")?"Полусладкое":k.contains("полусух")?"Полусухое":k.contains("экстра брют")?"Экстра брют":k.contains("брют")?"Брют":k.contains("сладк")?"Сладкое":k.contains("сух")?"Сухое":"";o.put("sweetness",sweet);}}ContentValues v=new ContentValues();v.put("source",source);for(String k:COL)v.put(k,val(o,k));v.put("key",norm(n+" "+val(o,"brand")+" "+val(o,"grapes")+" "+val(o,"country")+" "+val(o,"region")+" "+val(o,"year")));d.insertWithOnConflict("entry",null,v,SQLiteDatabase.CONFLICT_REPLACE);}
 void mark(SQLiteDatabase d,String source,long bytes,String note){ContentValues v=new ContentValues();v.put("source",source);v.put("updated",System.currentTimeMillis());v.put("bytes",bytes);v.put("count",count(d,source));v.put("note",note);d.insertWithOnConflict("state",null,v,SQLiteDatabase.CONFLICT_REPLACE);}
 int count(SQLiteDatabase d,String source){try(Cursor a=d.rawQuery("SELECT count(*) FROM entry WHERE source=?",new String[]{source})){a.moveToFirst();return a.getInt(0);}}
 JSONObject status()throws Exception {JSONObject r=new JSONObject();try(Cursor a=getReadableDatabase().rawQuery("SELECT source,updated,count,bytes,note FROM state",null)){while(a.moveToNext())r.put(a.getString(0),new JSONObject().put("updated",a.getLong(1)).put("count",a.getInt(2)).put("bytes",a.getLong(3)).put("note",a.getString(4)));}for(String source:Arrays.asList(RUS,XW,LWIN,LENTA,OFF,WS)){
    JSONObject row=r.optJSONObject(source);
    Diagnostics.catalog(source,"inventory",row==null?"no_match":"ok",row==null?0:row.optInt("count"),"none",0);
 }return r;}
 void remove(String source){SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{d.delete("entry","source=?",new String[]{source});d.delete("state","source=?",new String[]{source});d.setTransactionSuccessful();}finally{d.endTransaction();}}
 static String romanQuery(String value){String[] ru={"щ","ш","ч","ж","ю","я","ц","х","а","б","в","г","д","е","з","и","й","к","л","м","н","о","п","р","с","т","у","ф","ы","э","ь","ъ"};String[] en={"sch","sh","ch","zh","yu","ya","ts","h","a","b","v","g","d","e","z","i","i","k","l","m","n","o","p","r","s","t","u","f","y","e","",""};String result=value;for(int i=0;i<ru.length;i++)result=result.replace(ru[i],en[i]);return result;}
 static LinkedHashSet<String> queryVariants(String token){LinkedHashSet<String> out=new LinkedHashSet<>();out.add(token);String roman=romanQuery(token);if(!roman.equals(token)&&!roman.isEmpty()){out.add(roman);out.add(roman.replace('k','c'));}String[][] names={{"каберне","cabernet"},{"карменер","карменьер","карменерь","carmenere"},{"шардоне","chardonnay"},{"совиньон","sauvignon"},{"блан","blanc"},{"мерло","merlot"},{"рислинг","riesling"},{"пино","pinot"},{"нуар","noir"},{"гриджо","grigio"},{"шираз","shiraz","сира","syrah"},{"мальбек","malbec"},{"шато","chateau"},{"темпранильо","tempranillo"},{"санта","santa"},{"сан","san"},{"саперави","saperavi"},{"мускат","muscat"},{"пинотаж","pinotage"},{"кьянти","chianti"}};for(String[] group:names){boolean hit=false;for(String n:group)if(n.equals(token)||((token.length()>=2)&&n.startsWith(token)&&token.length()<=4))hit=true;if(hit){for(String n:group)out.add(n);}}out.remove("");return out;}
 static void appendSearch(StringBuilder where,ArrayList<String> params,String query,boolean prefixBarcode){String cleaned=norm(query);LinkedHashSet<String> codes=WineCodes.variants(query);if(!codes.isEmpty()){where.append(" AND (barcode IN (").append(String.join(",",Collections.nCopies(codes.size(),"?"))).append(")");params.addAll(codes);String alias=WineCodes.lentaId(query);if(!alias.isEmpty()){where.append(" OR (source='lenta' AND id=? AND (barcode IS NULL OR barcode=''))");params.add(alias);}where.append(")");return;}if(query!=null&&query.matches("\\d{8,14}")){where.append(" AND barcode=?");params.add(query);return;}if(prefixBarcode&&query!=null&&query.matches("\\d{1,7}")){where.append(" AND (barcode LIKE ? OR key LIKE ?)");params.add(query+"%");params.add("%"+query+"%");return;}if(cleaned.isEmpty())return;String[] tokens=cleaned.split(" ");for(String token:tokens){ArrayList<String> clauses=new ArrayList<>();for(String v:queryVariants(token)){clauses.add("key LIKE ? ESCAPE '\\'");params.add("%"+escLike(v)+"%");}if(!clauses.isEmpty())where.append(" AND (").append(String.join(" OR ",clauses)).append(")");}}
 private JSONArray lookup(String source,Fetch<JSONArray> work)throws Exception{
    long start=now();
    try{
       JSONArray rows=work.run();
       Diagnostics.catalog(source,"lookup",rows.length()==0?"no_match":"ok",rows.length(),"none",now()-start);
       return rows;
    }catch(Exception e){
       String reason=failure(e);
       Diagnostics.catalog(source,"lookup",reason.equals("interrupted")?"cancelled":"error",0,reason,now()-start);
       throw e;
    }
 }
 JSONArray list(String source,String q,int limit)throws Exception{
    return lookup(source==null||source.isEmpty()?"all":source,()->localList(source,q,limit));
 }
 private JSONArray localList(String source,String q,int limit)throws Exception{SQLiteDatabase d=getReadableDatabase();ArrayList<String> params=new ArrayList<>();StringBuilder where=new StringBuilder("1");if(source!=null&&!source.isEmpty()){where.append(" AND source=?");params.add(source);}appendSearch(where,params,q,false);String order="source='roskachestvo' DESC,source='lenta' DESC,name COLLATE NOCASE";JSONArray out=new JSONArray();try(Cursor a=d.query("entry",null,where.toString(),params.toArray(new String[0]),null,null,order,String.valueOf(Math.min(500,Math.max(1,limit))))){while(a.moveToNext()){JSONObject j=new JSONObject();for(int i=0;i<a.getColumnCount();i++)j.put(a.getColumnName(i),a.isNull(i)?"":a.getString(i));if(LENTA.equals(val(j,"source"))&&val(j,"barcode").isEmpty()){String checked=WineCodes.lentaGtin(val(j,"id"));if(!checked.isEmpty())j.put("barcode",checked);}out.put(j);}}
 // Public product reference is useful even if this shop has no downloaded row.
 // Deliberately omit year, price, stock and shop: no live availability is asserted.
 if(out.length()==0&&LENTA.equals(source)&&"640978".equals(WineCodes.lentaId(q))&&!hasLentaSku(d,"640978"))out.put(obj("source",LENTA,"id","640978","name","Champagne Camiat et Fils Tradition","brand","Camiat et Fils","kind","Sparkling","country","France","volume","0.75 L","barcode","3770024790009","link","https://lenta.com/product/vino-igristoe-tradition-vyderzh-bryut-bel-franciya-075l-640978/","price","","stock","","shop","","seen",""));
 return out;}
 JSONObject lentaPage(String shop,String q,int offset,int size)throws Exception{
  if(shop==null||!shop.matches("[0-9]+"))return new JSONObject().put("items",new JSONArray()).put("total",0).put("offset",0).put("revision",0);
  int start=Math.max(0,offset),limit=Math.max(1,Math.min(500,size));SQLiteDatabase d=getReadableDatabase();
  ArrayList<String> args=new ArrayList<>();args.add(shop);StringBuilder where=new StringBuilder("source='lenta' AND shop=?");appendSearch(where,args,q,false);
  String[] params=args.toArray(new String[0]);JSONArray items=new JSONArray();long revision=0;int total=0;
  d.beginTransactionNonExclusive();try{
   try(Cursor cur=d.rawQuery("SELECT count(*) FROM entry WHERE "+where,params)){if(cur.moveToFirst())total=cur.getInt(0);}
   try(Cursor cur=d.query("entry",null,where.toString(),params,null,null,"name COLLATE NOCASE,id",limit+" OFFSET "+start)){while(cur.moveToNext())items.put(lentaRow(cur));}
   try(Cursor cur=d.rawQuery("SELECT updated FROM state WHERE source='lenta'",null)){if(cur.moveToFirst())revision=cur.getLong(0);}
   d.setTransactionSuccessful();
  }finally{d.endTransaction();}
  return new JSONObject().put("items",items).put("total",total).put("offset",start).put("revision",revision);
 }
 JSONObject lentaRow(Cursor cur)throws Exception{JSONObject row=new JSONObject();for(int i=0;i<cur.getColumnCount();i++)row.put(cur.getColumnName(i),cur.isNull(i)?"":cur.getString(i));if(val(row,"barcode").isEmpty()){String checked=WineCodes.lentaGtin(val(row,"id"));if(!checked.isEmpty())row.put("barcode",checked);}return row;}
 JSONArray lentaSku(String shop,String sku)throws Exception{JSONArray out=new JSONArray();if(shop==null||sku==null||!shop.matches("[0-9]+")||!sku.matches("[0-9]+"))return out;try(Cursor cur=getReadableDatabase().query("entry",null,"source='lenta' AND shop=? AND id=?",new String[]{shop,sku},null,null,null,"1")){if(cur.moveToFirst())out.put(lentaRow(cur));}return out;}
 boolean hasLentaSku(SQLiteDatabase d,String id){try(Cursor cur=d.rawQuery("SELECT 1 FROM entry WHERE source='lenta' AND id=? LIMIT 1",new String[]{id})){return cur.moveToFirst();}}
 JSONArray suggestProducts(String source,String shop,String q)throws Exception{JSONArray out=new JSONArray();String cleaned=norm(q);if(cleaned.isEmpty()||cleaned.length()>150)return out;ArrayList<String> args=new ArrayList<>();StringBuilder where=new StringBuilder("1");if("lenta".equals(source)){if(!shop.matches("\\d+"))return out;where.append(" AND source='lenta' AND shop=?");args.add(shop);}else if(shop.matches("\\d+")){where.append(" AND (source<>'lenta' OR shop=?)");args.add(shop);}else where.append(" AND source<>'lenta'");appendSearch(where,args,q,true);String literal="%"+escLike(cleaned)+"%",word="% "+escLike(cleaned)+"%";args.add(escLike(cleaned)+"%");args.add(word);args.add(literal);String sql="SELECT name,brand,source,shop FROM entry WHERE "+where+" ORDER BY CASE WHEN key LIKE ? ESCAPE '\\' THEN 0 WHEN key LIKE ? ESCAPE '\\' THEN 1 WHEN key LIKE ? ESCAPE '\\' THEN 2 ELSE 3 END,source='lenta' DESC,name COLLATE NOCASE LIMIT 70";HashSet<String> seen=new HashSet<>();try(Cursor cur=getReadableDatabase().rawQuery(sql,args.toArray(new String[0]))){while(cur.moveToNext()&&out.length()<8){String n=cur.getString(0);if(n==null||!seen.add(norm(n)))continue;out.put(obj("name",n,"brand",cur.getString(1),"source",cur.getString(2),"shop",cur.getString(3)));}}return out;}

 JSONArray taste(String kind,String grape,int body,int acid)throws Exception {String[] bodies={"Very light-bodied","Light-bodied","Medium-bodied","Full-bodied","Very full-bodied"};String[] acids={"Low","Medium","High"};ArrayList<String> args=new ArrayList<>();String where="source='xwines' AND body=? AND acidity=?";args.add(bodies[Math.max(0,Math.min(4,body-1))]);args.add(acids[Math.max(0,Math.min(2,acid-1))]);if(!kind.isEmpty()){where+=" AND kind=?";args.add(kind);}if(!grape.trim().isEmpty()){where+=" AND lower(grapes) LIKE ?";args.add("%"+grape.toLowerCase(Locale.ROOT)+"%");}JSONArray a=new JSONArray();try(Cursor cur=getReadableDatabase().query("entry",null,where,args.toArray(new String[0]),null,null,"name COLLATE NOCASE","100")){while(cur.moveToNext()){JSONObject j=new JSONObject();for(int i=0;i<cur.getColumnCount();i++)j.put(cur.getColumnName(i),cur.isNull(i)?"":cur.getString(i));a.put(j);}}return a;}
 JSONArray tasteAdvanced(JSONObject f)throws Exception{
  String[] bodies={"Very light-bodied","Light-bodied","Medium-bodied","Full-bodied","Very full-bodied"};
  String[] acids={"Low","Medium","High"};
  boolean closest=f.optBoolean("closest",false);ArrayList<String> rankArgs=new ArrayList<>();ArrayList<String> ranks=new ArrayList<>();ArrayList<String> args=new ArrayList<>();StringBuilder where=new StringBuilder("1");int body=f.optInt("body",0),acid=f.optInt("acid",0);
  String lo=f.optString("minPrice").trim().replace(',','.'),hi=f.optString("maxPrice").trim().replace(',','.');boolean availability=f.optBoolean("inStock",false),budget=!lo.isEmpty()||!hi.isEmpty();
  if(budget||availability){String shop=f.optString("shop");if(!shop.matches("\\d+"))throw new IOException("Выберите магазин");where.append(" AND source='lenta' AND shop=?");args.add(shop);}
  if(!budget&&!availability){String shop=f.optString("shop");if(shop.matches("\\d+")){where.append(" AND (source<>'lenta' OR shop=?)");args.add(shop);}else where.append(" AND source<>'lenta'");}
  if(budget){double min=lo.isEmpty()?0:parsePrice(lo),max=hi.isEmpty()?Double.POSITIVE_INFINITY:parsePrice(hi);if(min>max)throw new IOException("Цена от не может превышать цену до");where.append(" AND price<>'' AND CAST(price AS REAL)>0");if(!lo.isEmpty()){where.append(" AND CAST(price AS REAL)>=?");args.add(String.valueOf(min));}if(!hi.isEmpty()){where.append(" AND CAST(price AS REAL)<=?");args.add(String.valueOf(max));}}
  if(availability)where.append(" AND stock<>'' AND CAST(stock AS REAL)>0");
  if(body>0&&body<=5){if(closest){ranks.add("CASE WHEN body=? THEN 0 WHEN body IS NULL OR body='' THEN 3 ELSE 1 END");rankArgs.add(bodies[body-1]);}else{where.append(" AND body=?");args.add(bodies[body-1]);}}
  if(acid>0&&acid<=3){if(closest){ranks.add("CASE WHEN acidity=? THEN 0 WHEN acidity IS NULL OR acidity='' THEN 3 ELSE 1 END");rankArgs.add(acids[acid-1]);}else{where.append(" AND acidity=?");args.add(acids[acid-1]);}}
  for(String col:new String[]{"kind","sweetness"}){String v=f.optString(col).trim();if(!v.isEmpty()){if(closest&&col.equals("sweetness")){ranks.add("CASE WHEN sweetness=? THEN 0 WHEN sweetness IS NULL OR sweetness='' THEN 3 ELSE 1 END");rankArgs.add(v);}else{where.append(" AND ").append(col).append("=?");args.add(v);}}}
  String grapes=f.optString("grape").trim();if(!grapes.isEmpty()){
    String[][] aliases={{"Карменер","Карменьер","Карменерь","Карменньер","Carmenère","Carmenere"},{"Рислинг","Рислинг рейнский","Riesling"},{"Каберне Совиньон","Cabernet Sauvignon"},{"Каберне Фран","Cabernet Franc"},{"Мерло","Merlot"},{"Шардоне","Chardonnay"},{"Совиньон Блан","Sauvignon Blanc"},{"Пино Нуар","Pinot Noir"},{"Пино Гриджо","Pinot Grigio"},{"Пино Гри","Pinot Gris"},{"Саперави","Saperavi"},{"Мальбек","Malbec"},{"Темпранильо","Tempranillo"},{"Шираз","Сира","Syrah","Shiraz"},{"Мускат","Muscat"},{"Санджовезе","Sangiovese"},{"Неббиоло","Nebbiolo"},{"Гевюрцтраминер","Gewürztraminer"},{"Гренаш","Гарнача","Grenache","Garnacha"},{"Зинфандель","Примитиво","Zinfandel","Primitivo"}};
    LinkedHashSet<String> variants=new LinkedHashSet<>();variants.add(grapes.toLowerCase(Locale.ROOT));variants.add(norm(grapes));for(String[] group:aliases){boolean match=false;for(String alias:group)if(norm(alias).equals(norm(grapes)))match=true;if(match)for(String alias:group){variants.add(alias.toLowerCase(Locale.ROOT));variants.add(norm(alias));}}
    ArrayList<String> real=new ArrayList<>(),title=new ArrayList<>();for(String v:variants)if(!v.isEmpty()){real.add("lower(grapes) LIKE ?");args.add("%"+v+"%");}for(String v:variants)if(!v.isEmpty()){title.add("key LIKE ?");args.add("%"+norm(v)+"%");}where.append(" AND ((grapes IS NOT NULL AND grapes<>'' AND (").append(String.join(" OR ",real)).append(")) OR ((grapes IS NULL OR grapes='') AND (").append(String.join(" OR ",title)).append(")))");
  }
  String country=f.optString("country").trim();if(!country.isEmpty()){
   String[][] countries={{"россия","Russia","RU"},{"франция","France","FR"},{"италия","Italy","IT"},{"испания","Spain","ES"},{"португалия","Portugal","PT"},{"грузия","Georgia","GE"},{"германия","Germany","DE"},{"чили","Chile","CL"},{"аргентина","Argentina","AR"},{"сша","United States","US"},{"австралия","Australia","AU"},{"новая зеландия","New Zealand","NZ"},{"юар","South Africa","ZA"},{"австрия","Austria","AT"}};
   String en=country,code=country;for(String[] a:countries)if(norm(country).equals(a[0])||country.equalsIgnoreCase(a[1])||country.equalsIgnoreCase(a[2])){en=a[1];code=a[2];break;}
   where.append(" AND (lower(country) LIKE ? OR upper(country)=? OR key LIKE ?)");args.add("%"+en.toLowerCase(Locale.ROOT)+"%");args.add(code.toUpperCase(Locale.ROOT));args.add("%"+norm(country)+"%");
  }
  for(String field:new String[]{"region","maker"}){String v=f.optString(field).trim();if(!v.isEmpty()){where.append(" AND key LIKE ?");args.add("%"+norm(v)+"%");}}
  String yr=f.optString("year").trim();if(!yr.isEmpty()){if(!yr.matches("(?:19|20)\\d{2}"))throw new IOException("Год должен содержать четыре цифры");where.append(" AND year LIKE ?");args.add("%"+yr+"%");}
  String max=f.optString("abv").replace(',','.').trim();if(!max.isEmpty()){double x=Double.parseDouble(max);if(!Double.isFinite(x)||x<0||x>100)throw new IOException("Некорректная крепость");where.append(" AND trim(abv) GLOB '[0-9]*' AND trim(abv) NOT GLOB '*[^0-9.,]*' AND replace(abv,',','.') NOT LIKE '%.%.%' AND CAST(replace(abv,',','.') AS REAL)<=?");args.add(String.valueOf(x));}
  String blend=f.optString("blend");if(!blend.isEmpty()){if(closest){ranks.add("CASE WHEN elaborate LIKE ? THEN 0 WHEN elaborate IS NULL OR elaborate='' THEN 3 ELSE 1 END");rankArgs.add(blend+"%");}else{where.append(" AND elaborate LIKE ?");args.add(blend+"%");}}
  String food=f.optString("food");if(!food.isEmpty()){String p="%"+food.toLowerCase(Locale.ROOT)+"%";if(closest){ranks.add("CASE WHEN lower(pairing) LIKE ? THEN 0 WHEN pairing IS NULL OR pairing='' THEN 3 ELSE 1 END");rankArgs.add(p);}else{where.append(" AND lower(pairing) LIKE ?");args.add(p);}}
  String order=budget?"CAST(price AS REAL),name COLLATE NOCASE":"source='lenta' DESC,source='roskachestvo' DESC,source='xwines' DESC,name COLLATE NOCASE";if(closest&&!ranks.isEmpty()){order="("+String.join("+",ranks)+"),"+order;args.addAll(rankArgs);}JSONArray out=new JSONArray();try(Cursor cur=getReadableDatabase().rawQuery("SELECT * FROM entry WHERE "+where+" ORDER BY "+order+" LIMIT 150",args.toArray(new String[0]))){while(cur.moveToNext()){JSONObject j=new JSONObject();for(int i=0;i<cur.getColumnCount();i++)j.put(cur.getColumnName(i),cur.isNull(i)?"":cur.getString(i));out.put(j);}}return out;
 }
 static double parsePrice(String x)throws IOException{if(!x.matches("[0-9]{1,8}(?:\\.[0-9]{1,2})?"))throw new IOException("Введите корректную цену");double n=Double.parseDouble(x);if(!Double.isFinite(n)||n<0)throw new IOException("Введите корректную цену");return n;}
 static long now(){return android.os.SystemClock.elapsedRealtime();}
 static final class HttpFailure extends IOException {
    final int status;
    final boolean waitRequested;
    HttpFailure(int status,boolean waitRequested){
       super("Источник временно недоступен (HTTP "+status+"). Локальная база сохранена.");
       this.status=status;this.waitRequested=waitRequested;
    }
 }
 static final class OpenTimeout extends SocketTimeoutException {
    OpenTimeout(SocketTimeoutException cause){super("Connection timed out");initCause(cause);}
 }
 static String failure(Exception e){
    if(e instanceof HttpFailure){
       int status=((HttpFailure)e).status;
       return status>=500?"http_5xx":status>=400?"http_4xx":status>=300?"http_3xx":"invalid";
    }
    if(e instanceof OpenTimeout)return "connect_timeout";
    if(e instanceof SocketTimeoutException)return "read_timeout";
    if(e instanceof InterruptedException||e instanceof InterruptedIOException||e instanceof java.util.concurrent.CancellationException)return "interrupted";
    if(e instanceof UnknownHostException)return "dns";
    if(e instanceof ConnectException||e instanceof NoRouteToHostException)return "connect";
    if(e instanceof javax.net.ssl.SSLException)return "tls";
    if(e instanceof EOFException||e instanceof SocketException)return "read";
    return e instanceof IOException?"io":"invalid";
 }
 static void checkInterrupted()throws InterruptedIOException{
    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");
 }
 interface Fetch<T>{T run()throws Exception;}
 // GETs only. Never replay a database mutation, a user cancellation or a rate-limit response.
 static <T> T fetch(String source,Fetch<T> get)throws Exception{
    long started=now();
    for(int attempt=0;;attempt++){
       try{checkInterrupted();return get.run();}
       catch(Exception e){
          String kind=failure(e);
          boolean transientFailure=e instanceof SocketTimeoutException||e instanceof ConnectException||
              e instanceof EOFException||e instanceof SocketException;
          if(e instanceof HttpFailure){
             HttpFailure h=(HttpFailure)e;
             transientFailure=!h.waitRequested&&(h.status==502||h.status==503||h.status==504);
          }
          boolean retry=attempt==0&&transientFailure&&!Thread.currentThread().isInterrupted()
              &&now()-started<(WS.equals(source)?6500:16000);
          String result=retry?"retry":"interrupted".equals(kind)?"cancelled":"error";
          if(OFF.equals(source)&&e instanceof HttpFailure&&((HttpFailure)e).status==404)result="no_match";
          Diagnostics.catalog(source,"request",result,0,kind,now()-started);
          if(!retry)throw e;
          try{Thread.sleep(400);}catch(InterruptedException cancelled){
             Thread.currentThread().interrupt();
             Diagnostics.catalog(source,"request","cancelled",0,"interrupted",now()-started);
             throw new InterruptedIOException("Cancelled");
          }
       }
    }
 }
 static HttpURLConnection connection(String url)throws Exception {
    URL u=new URL(url);HashSet<String> seen=new HashSet<>();String host=u.getHost();
    boolean interactive="datasets-server.huggingface.co".equalsIgnoreCase(host);
    for(int attempt=0;attempt<5;attempt++){
       checkInterrupted();
       if(!u.getProtocol().equals("https"))throw new IOException("HTTPS required");
       if(!seen.add(u.toExternalForm()))throw new IOException("Сайт повторно перенаправляет запрос. Проверьте сеть/VPN; старая база сохранена.");
       HttpURLConnection h=(HttpURLConnection)u.openConnection();
       boolean transfer=false;
       try{
          h.setInstanceFollowRedirects(false);
          h.setConnectTimeout(interactive?5000:15000);
          h.setReadTimeout(interactive?8000:30000);
          h.setRequestProperty("User-Agent","Terroir/0.1 (Android wine catalog; https://github.com/sirdimitry/terroir)");
          h.setRequestProperty("Accept","application/json, */*");
          try{h.connect();}catch(SocketTimeoutException ex){throw new OpenTimeout(ex);}
          int code=h.getResponseCode();
          if(code==200){transfer=true;return h;}
          if(code>=300&&code<400){
             String loc=h.getHeaderField("Location");
             if(loc==null)throw new HttpFailure(code,false);
             URL next=new URL(u,loc);String nextHost=next.getHost();
             if(!nextHost.equalsIgnoreCase(host)&&!nextHost.equalsIgnoreCase("drive.usercontent.google.com")&&!nextHost.equalsIgnoreCase("drive.google.com"))throw new IOException("Неожиданное перенаправление сайта. Локальная база сохранена.");
             u=next;continue;
          }
          throw new HttpFailure(code,h.getHeaderField("Retry-After")!=null);
       }finally{if(!transfer)h.disconnect();}
    }
    throw new IOException("Слишком много перенаправлений сайта. Проверьте доступ через сеть/VPN.");
 }
 static String read(InputStream is,int max)throws Exception{ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[32768];for(int n;(n=is.read(buf))!=-1;){if(b.size()+n>max)throw new IOException("File exceeds size limit");b.write(buf,0,n);}return b.toString("UTF-8");}
 static JSONObject json(String source,String url)throws Exception{
    return fetch(source,()->{
       HttpURLConnection h=connection(url);
       try(InputStream is=h.getInputStream()){return new JSONObject(read(is,20*1024*1024));}
       finally{h.disconnect();}
    });
 }
 private void update(String source,String op,Fetch<Void> work)throws Exception{
    long start=now();
    try{work.run();}
    catch(Exception e){
       String reason=failure(e);
       Diagnostics.catalog(source,op,reason.equals("interrupted")?"cancelled":"error",0,reason,now()-start);
       throw e;
    }
    // A diagnostic read must not turn a committed update into a reported failure.
    try{Diagnostics.catalog(source,op,"ok",count(getReadableDatabase(),source),"none",now()-start);}
    catch(RuntimeException ignored){}
 }
 void download(String source,Progress pg)throws Exception{
    update(source,"download",()->{downloadSource(source,pg);return null;});
 }
 private void downloadSource(String source,Progress pg)throws Exception{
    if(source.equals(WS))throw new IOException("WineSensed используется онлайн.");
    if(source.equals(LWIN)){atlas(pg);return;}
    if(source.equals(OFF))throw new IOException("Open Food Facts: поиск по штрихкоду и импорт CSV; общей локальной выгрузки вин нет.");
    String url=source.equals(RUS)?RUS_URL:source.equals(XW)?X_URL:null;
    if(url==null)throw new IOException("Откройте официальный сайт и импортируйте CSV/XLSX.");
    File tmp=File.createTempFile("dataset-",".part",c.getCacheDir());
    try{
       fetch(source,()->{
          HttpURLConnection h=connection(url);
          try(InputStream is=h.getInputStream();OutputStream os=new FileOutputStream(tmp)){
             long length=h.getContentLengthLong(),sum=0;int last=-1;
             byte[] b=new byte[65536];
             for(int n;(n=is.read(b))!=-1;){
                checkInterrupted();sum+=n;
                if(sum>350L*1024*1024)throw new IOException("Файл слишком большой");
                os.write(b,0,n);
                int progress=length>0?(int)(sum*72/length):0;
                if(progress!=last){last=progress;pg.report(progress,"Загрузка "+(sum/1024/1024)+" МБ");}
             }
             if(sum==0||length>=0&&sum!=length)throw new EOFException("Неполная загрузка. Старые данные сохранены.");
          }finally{h.disconnect();}
          return null;
       });
       checkInterrupted();importSource(source,tmp,pg);
    }finally{tmp.delete();}
 }
 void seedBuiltIn(List<String> required,Progress pg)throws Exception{ArrayList<String> base=new ArrayList<>(required);base.remove(OFF);base.remove(LENTA);if(!base.isEmpty())seedArtifact(base,"terroir-seed.sqlite",pg);if(required.contains(OFF))seedArtifact(Collections.singletonList(OFF),"terroir-off-seed.sqlite",pg);}
 void seedArtifact(List<String> required,String asset,Progress pg)throws Exception{
   if(required.isEmpty())return;
   File target=c.getDatabasePath("terroir_sources.db");target.getParentFile().mkdirs();
   File tmp=File.createTempFile("terroir-seed-",".sqlite",target.getParentFile());
   try{
    pg.report(5,"Распаковываю локальные справочники");
    try(InputStream in=c.getAssets().open(asset);OutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);}
    if(!target.exists()){if(!tmp.renameTo(target))throw new IOException("Не удалось инициализировать справочник");pg.report(100,"Справочники готовы");return;}
    SQLiteDatabase d=getWritableDatabase();d.execSQL("ATTACH DATABASE ? AS seed",new Object[]{tmp.getAbsolutePath()});
    try{
      d.beginTransaction();
      try{for(String source:required){if(!Arrays.asList(RUS,XW,LWIN,OFF,LENTA).contains(source))continue;if(source.equals(LENTA)&&count(d,LENTA)>0)continue;d.execSQL((source.equals(OFF)?"INSERT OR IGNORE":"INSERT OR REPLACE")+" INTO entry SELECT * FROM seed.entry WHERE source=?",new Object[]{source});d.execSQL("INSERT OR REPLACE INTO state SELECT * FROM seed.state WHERE source=?",new Object[]{source});d.execSQL("UPDATE state SET count=(SELECT count(*) FROM entry WHERE entry.source=state.source) WHERE source=?",new Object[]{source});}d.setTransactionSuccessful();}finally{d.endTransaction();}
    }finally{d.execSQL("DETACH DATABASE seed");}
    pg.report(100,"Справочники готовы");
   }finally{tmp.delete();}
 }
 JSONArray wineSensedOnline(String q)throws Exception {
    long start=now();
    try{
       return wineSensedRows(q,start);
    }catch(Exception e){
       String reason=failure(e);
       Diagnostics.catalog(WS,"lookup",reason.equals("interrupted")?"cancelled":"error",0,reason,now()-start);
       throw e;
    }
 }
 private JSONArray wineSensedRows(String q,long start)throws Exception {
   q=q.trim();if(q.length()<3||q.length()>150)throw new IOException("Уточните краткое название для онлайн-поиска.");
   String url="https://datasets-server.huggingface.co/search?dataset=christopher%2Fwinesensed&config=wines&split=train&query="+URLEncoder.encode(q,"UTF-8")+"&offset=0&length=10";
   JSONObject j=json(WS,url);
   JSONArray rows=j.optJSONArray("rows"),out=new JSONArray();if(rows==null)throw new IOException("WineSensed returned no searchable result set");
   HashSet<String> seen=new HashSet<>();boolean partial=false;
   for(int i=0;i<rows.length();i++){
    JSONObject wrapper=rows.optJSONObject(i),r=wrapper==null?null:wrapper.optJSONObject("row");
    if(r==null){partial=true;continue;}
    String name=val(r,"wine"),id=val(r,"vintage_id");
    if(name.isEmpty()||id.isEmpty()){partial=true;continue;}
    if(!seen.add(id))continue;
    JSONObject o=obj("source",WS,"id",id,"name",name,"year",val(r,"year"),"grapes",val(r,"grape"),"country",val(r,"country"),"region",val(r,"region"),"rating",val(r,"rating"),"link","https://huggingface.co/datasets/christopher/winesensed");out.put(o);}
   if(partial&&out.length()==0)throw new IOException("WineSensed returned no searchable result set");
   Diagnostics.catalog(WS,"lookup",partial?"partial":out.length()==0?"no_match":"ok",out.length(),partial?"invalid":"none",now()-start);
   return out;
 }
 void importAsset(String s,String name,Progress p)throws Exception{File tmp=File.createTempFile("seed-",".data",c.getCacheDir());try(InputStream in=c.getAssets().open(name);OutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[65536];for(int n;(n=in.read(b))!=-1;)out.write(b,0,n);}try{importFile(s,tmp,p);}finally{tmp.delete();}}
 void importFile(String source,File f,Progress pg)throws Exception {
    update(source,"import",()->{importSource(source,f,pg);return null;});
 }
 private void importSource(String source,File f,Progress pg)throws Exception {SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{d.delete("entry","source=?",new String[]{source});if(source.equals(RUS)){JSONArray a;try(InputStream in=new FileInputStream(f)){a=new JSONObject(read(in,30*1024*1024)).getJSONArray("response");}for(int i=0;i<a.length();i++){JSONObject item=a.getJSONObject(i);String n=val(item,"name");put(d,source,obj("id",val(item,"id"),"name",n,"year",year(n),"barcode",val(item,"barcode"),"rating",val(item,"rating")));} }else{boolean zip;try(InputStream is=new FileInputStream(f)){zip=is.read()==80&&is.read()==75;}if(zip){try(ZipFile z=new ZipFile(f)){if(z.getEntry("xl/workbook.xml")!=null){xlsx(d,source,z,pg);}else {ZipEntry selected=null;Enumeration<? extends ZipEntry> it=z.entries();while(it.hasMoreElements()){ZipEntry e=it.nextElement();String n=e.getName().toLowerCase(Locale.ROOT);if(!n.startsWith("__macosx/")&&n.endsWith(".csv")&&(source.equals(WS)?n.contains("images_reviews_attributes"):source.equals(XW)?n.contains("wines"):true)){selected=e;break;}}if(selected==null)throw new IOException("Нет нужного CSV в архиве");try(InputStream in=z.getInputStream(selected)){csv(d,source,in,pg);}}}}else try(InputStream in=new FileInputStream(f)){csv(d,source,in,pg);}}int n=count(d,source);if(n==0)throw new IOException("В файле нет распознанных записей");mark(d,source,f.length(),source.equals(WS)?"Личный индекс 108 описанных образцов; исходный архив не содержит названий.":source.equals(LWIN)?"LWIN by Liv-ex (CC BY 4.0), Open Wine Atlas, 21.10.2026":"Локальный справочник");checkInterrupted();pg.report(100,n+" записей");d.setTransactionSuccessful();}finally{d.endTransaction();}}
 static final class CSV implements Closeable{final PushbackReader r;final char sep;CSV(InputStream in,char sep)throws Exception{r=new PushbackReader(new BufferedReader(new InputStreamReader(in,"UTF-8"),65536));this.sep=sep;}List<String> row()throws IOException{ArrayList<String> list=new ArrayList<>();StringBuilder s=new StringBuilder();boolean quoted=false,any=false;for(int v;(v=r.read())!=-1;){any=true;char ch=(char)v;if(ch=='"'){if(quoted){int n=r.read();if(n=='"')s.append('"');else{quoted=false;if(n!=-1)r.unread(n);}}else if(s.length()==0)quoted=true;else s.append(ch);}else if(!quoted&&ch==sep){list.add(s.toString());s.setLength(0);}else if(!quoted&&ch=='\n'){list.add(s.toString());return list;}else if(!quoted&&ch=='\r'){}else s.append(ch);if(s.length()>4000000)throw new IOException("CSV field too large");}if(!any&&s.length()==0&&list.isEmpty())return null;list.add(s.toString());return list;}public void close()throws IOException{r.close();}}
 static Map<String,String> rowMap(List<String> h,List<String> row){HashMap<String,String> m=new HashMap<>();for(int i=0;i<h.size()&&i<row.size();i++)m.put(norm(h.get(i).replace("\uFEFF","")).replace(" ",""),row.get(i));return m;}
 static String first(Map<String,String> m,String...keys){for(String k:keys){String v=m.get(norm(k).replace(" ",""));if(v!=null&&!v.trim().isEmpty()&&!v.equalsIgnoreCase("nan"))return v.trim();}return "";}
 void csv(SQLiteDatabase d,String source,InputStream in,Progress pg)throws Exception{BufferedInputStream bis=new BufferedInputStream(in,65536);bis.mark(65536);ByteArrayOutputStream head=new ByteArrayOutputStream();for(int v;(v=bis.read())!=-1&&v!='\n'&&head.size()<64000;)head.write(v);bis.reset();String h=head.toString("UTF-8");char sep=h.indexOf('\t')>=0?'\t':h.indexOf(';')>=0&&h.indexOf(',')<0?';':',';try(CSV csv=new CSV(bis,sep)){List<String> headers=csv.row();if(headers==null)throw new IOException("Пустой CSV");int i=0;List<String> row;while((row=csv.row())!=null){importRow(d,source,rowMap(headers,row),++i);if(i%5000==0)pg.report(75,"Индексирую "+i);}}}
 void importRow(SQLiteDatabase d,String s,Map<String,String> m,int i)throws Exception {String id,name,brand="",grapes="",country="",region="",yr="",kind="",body="",acidity="",barcode="",photo="",rating="",volume="",link="",abv="",pairing="",elaborate="";switch(s){
 case XW:id=first(m,"WineID");name=first(m,"WineName");brand=first(m,"WineryName");grapes=first(m,"Grapes");country=first(m,"Country");region=first(m,"RegionName");yr=first(m,"Vintages");kind=first(m,"Type");body=first(m,"Body");acidity=first(m,"Acidity");link=first(m,"Website");abv=first(m,"ABV");pairing=first(m,"Harmonize");elaborate=first(m,"Elaborate");break;
 case WS:id=first(m,"vintage_id");name=first(m,"wine");brand=first(m,"winery");grapes=first(m,"grape");country=first(m,"country");region=first(m,"region");yr=first(m,"year");rating=first(m,"rating");if(name.isEmpty()&&(!grapes.isEmpty()||!country.isEmpty()))name="WineSensed №"+id;break;
 case LWIN:id=first(m,"LWIN","LWIN7","LWIN 7");name=first(m,"DISPLAY NAME","DisplayName","Wine","WineName","NAME");brand=first(m,"Producer Name","ProducerName","Producer");if(name.isEmpty())name=(brand+" "+first(m,"Wine","WineName","ProductName")).trim();country=first(m,"Country");region=first(m,"Region","SubRegion");kind=first(m,"Colour","Color","Type");break;
 case OFF:id=barcode=first(m,"code","barcode");name=first(m,"product_name","product_name_ru","name","product_name_en");brand=first(m,"brands");country=first(m,"countries");volume=first(m,"quantity");photo=first(m,"image_front_url","image_url");String cat=first(m,"categories","categories_tags","categories_en");if(!cat.isEmpty()&&!norm(cat).matches(".*\\b(wine|wines|vino|vins|vin|вино|вина|weine|wein)\\b.*"))return;break;
 default: return;}
 if(id.isEmpty()||name.isEmpty())return;put(d,s,obj("id",id,"name",name,"brand",brand,"grapes",grapes,"country",country,"region",region,"year",yr,"kind",kind,"body",body,"acidity",acidity,"barcode",barcode,"photo",photo,"rating",rating,"volume",volume,"link",link,"abv",abv,"pairing",pairing,"elaborate",elaborate));}
 void xlsx(SQLiteDatabase d,String source,ZipFile z,Progress pg)throws Exception{if(!source.equals(LWIN))throw new IOException("XLSX поддерживается для LWIN");ArrayList<String> shared=new ArrayList<>();ZipEntry sh=z.getEntry("xl/sharedStrings.xml");if(sh!=null){try(InputStream in=z.getInputStream(sh)){org.xmlpull.v1.XmlPullParser p=android.util.Xml.newPullParser();p.setInput(in,"UTF-8");StringBuilder s=null;for(int ev=p.getEventType();ev!=1;ev=p.next()){if(ev==2&&p.getName().equals("si"))s=new StringBuilder();else if(ev==2&&p.getName().equals("t")&&s!=null)s.append(p.nextText());else if(ev==3&&p.getName().equals("si")&&s!=null){shared.add(s.toString());s=null;}}}}ZipEntry sheet=z.getEntry("xl/worksheets/sheet1.xml");if(sheet==null)throw new IOException("Не найден лист XLSX");try(InputStream in=z.getInputStream(sheet)){org.xmlpull.v1.XmlPullParser p=android.util.Xml.newPullParser();p.setInput(in,"UTF-8");List<String> header=null;ArrayList<String> row=null;int col=0,i=0;String type="",value="";for(int ev=p.getEventType();ev!=1;ev=p.next()){if(ev==2){String tag=p.getName();if(tag.equals("row"))row=new ArrayList<>();else if(tag.equals("c")&&row!=null){String ref=p.getAttributeValue(null,"r");col=0;if(ref!=null)for(int j=0;j<ref.length()&&Character.isLetter(ref.charAt(j));j++)col=col*26+ref.charAt(j)-'A'+1;col=Math.max(0,col-1);type=p.getAttributeValue(null,"t");value="";}else if((tag.equals("v")||tag.equals("t"))&&row!=null){String v=p.nextText();if("s".equals(type)&&tag.equals("v")){try{v=shared.get(Integer.parseInt(v));}catch(Exception ex){v="";}}value+=v;}}else if(ev==3){String tag=p.getName();if(tag.equals("c")&&row!=null){if(col<200){while(row.size()<=col)row.add("");row.set(col,value);}}else if(tag.equals("row")&&row!=null){if(header==null){for(String v:row)if(norm(v).replace(" ","").equals("lwin")){header=row;break;}}else{importRow(d,source,rowMap(header,row),++i);if(i%5000==0)pg.report(75,"Индексирую "+i);}row=null;}}}}}
 void atlas(Progress pg)throws Exception {
   pg.report(4,"Загрузка открытой выгрузки Wine Atlas");
   JSONObject wines=json(LWIN,"https://raw.githubusercontent.com/doma17-wc/open-wine-atlas/main/web/data/wines.json");pg.report(40,"Загрузка производителей");
   JSONObject makers=json(LWIN,"https://raw.githubusercontent.com/doma17-wc/open-wine-atlas/main/web/data/producers.json");
   JSONArray w=wines.getJSONArray("w"),p=makers.getJSONArray("p");if(w.length()<1000)throw new IOException("Недостаточная выгрузка LWIN");
   SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{d.delete("entry","source=?",new String[]{LWIN});
   for(int i=0;i<w.length();i++){JSONArray x=w.getJSONArray(i),pr=p.getJSONArray(x.getInt(1));String brand=pr.getString(0),country=pr.getString(1),kind=x.getString(3);kind="r".equals(kind)?"Red":"w".equals(kind)?"White":"p".equals(kind)?"Rosé":"s".equals(kind)?"Sparkling":"";put(d,LWIN,obj("id",x.getString(4),"name",brand+" "+x.getString(0),"brand",brand,"country",country,"kind",kind));if(i%5000==0)pg.report(50+40*i/w.length(),"Индексирую "+i);}
   checkInterrupted();mark(d,LWIN,0,"LWIN by Liv-ex (CC BY 4.0), Open Wine Atlas, "+wines.optString("date"));d.setTransactionSuccessful();}finally{d.endTransaction();}pg.report(100,w.length()+" записей");
 }
 JSONArray stores()throws Exception{android.util.AtomicFile f=new android.util.AtomicFile(new File(c.getFilesDir(),"lenta-stores.json"));try(InputStream in=f.openRead()){JSONArray a=new JSONArray(read(in,10*1024*1024));if(a.length()>0)return a;}catch(Exception ignored){}return new JSONArray();}
 JSONArray storesLive()throws Exception{try{JSONArray a;HttpURLConnection h=connection("https://integration.api.lenta.com/v1/stores?retailBrand=lo");try(InputStream in=h.getInputStream()){Object j=new JSONTokener(read(in,10*1024*1024)).nextValue();a=j instanceof JSONArray?(JSONArray)j:((JSONObject)j).optJSONArray("stores");}finally{h.disconnect();}if(a==null||a.length()==0)throw new IOException("Неожиданный формат списка магазинов");android.util.AtomicFile f=new android.util.AtomicFile(new File(c.getFilesDir(),"lenta-stores.json"));FileOutputStream stream=f.startWrite();try{stream.write(a.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));f.finishWrite(stream);}catch(Exception ex){f.failWrite(stream);throw ex;}return a;}catch(Exception network){throw new IOException("Список не обновился. Локальный список магазинов сохранён.");}}
 static final String[] LENTA_WINES={"22541","17042"};
 void lenta(String store,Progress pg)throws Exception{
    update(LENTA,"refresh",()->{refreshLenta(store,pg);return null;});
 }
 private void refreshLenta(String store,Progress pg)throws Exception{
    if(!store.matches("\\d+"))throw new IOException("Неверный магазин");
    LinkedHashMap<String,JSONObject> results=new LinkedHashMap<>();LinkedHashMap<String,JSONArray> imageRows=new LinkedHashMap<>();
    for(int cat=0;cat<LENTA_WINES.length;cat++){
     String url="https://integration.api.lenta.com/catalog/v1/items?stores="+store+"&channel=locc&retailBrand=lo&categoryId="+LENTA_WINES[cat]+"&limit=100&offset=";
     int offset=0,total;
     do{
      JSONObject j=json(LENTA,url+offset);JSONArray a=j.optJSONArray("items");if(a==null||j.optInt("total",-1)<0)throw new IOException("Нет каталога");
      total=j.optInt("total",0);
      if(a.length()==0&&offset<total)throw new IOException("Неполный каталог. Старые данные сохранены.");
      for(int i=0;i<a.length();i++){
       JSONObject v=a.getJSONObject(i),prices=v.optJSONObject("prices"),w=v.optJSONObject("weight");
       String n=val(v,"name"),id=val(v,"id");JSONArray candidates=imageCandidates(v,id);String img=candidates.optString(0);JSONArray imgs=v.optJSONArray("images");if(!img.isEmpty()&&imgs!=null){for(int k=0;k<imgs.length();k++){JSONObject pic=imgs.optJSONObject(k);if(pic!=null&&img.equals(validLentaImage(val(pic,"pathLarge"),id))){String medium=validLentaImage(val(pic,"pathMedium"),id);if(!medium.isEmpty())img=medium;break;}}}imageRows.put(id,candidates);
       if(!store.equals(val(v,"storeId")))throw new IOException("Каталог другого магазина. Старые данные сохранены.");
       if(n.isEmpty()||id.isEmpty()||prices==null)continue;
       // The parent sparkling category also contains recommended cider and soft drinks.
       String normalized=norm(n);
       if(cat==1&&!normalized.startsWith("вино ")&&!normalized.startsWith("шампанское "))continue;
       String price=String.format(Locale.ROOT,"%.2f",prices.optDouble("price",0)/100),regular=String.format(Locale.ROOT,"%.2f",prices.optDouble("priceRegular",0)/100);
       String barcode=WineCodes.parse(val(v,"barcode"));if(barcode.isEmpty())barcode=WineCodes.parse(val(v,"gtin"));if(barcode.isEmpty())barcode=WineCodes.parse(val(v,"ean"));if(barcode.isEmpty())barcode=WineCodes.lentaGtin(id);
       JSONObject row=obj("id",id,"name",n,"year",year(n),"photo",img,"volume",w==null?"":val(w,"package"),"price",price,"regular",regular,"description",prices.optBoolean("isLoyaltyCardPrice")?"Цена с картой Ленты.":"Цена каталога.","stock",val(v,"count"),"shop",store,"seen",String.valueOf(System.currentTimeMillis()),"link","https://lenta.com/product/"+val(v,"slug")+"/","barcode",barcode);
       if(cat==1)row.put("kind","Sparkling");results.put(id,row);
      }
      offset+=a.length();pg.report(Math.min(95,cat*48+(total>0?Math.min(47,offset*47/total):47)),(cat==0?"Тихие вина: ":"Игристые вина: ")+offset+" из "+total);
      if(a.length()==0)break;if(offset>5000)throw new IOException("Слишком большой каталог");
     }while(offset<total);
    }
    if(results.isEmpty())throw new IOException("В этом магазине каталог пуст");
    SQLiteDatabase d=getWritableDatabase();d.beginTransaction();try{
      d.delete("entry","source=?",new String[]{LENTA});for(JSONObject v:results.values()){put(d,LENTA,v);String id=val(v,"id");JSONArray urls=imageRows.get(id);if(urls!=null&&urls.length()>0){ContentValues im=new ContentValues();im.put("id",id);im.put("urls",urls.toString());d.insertWithOnConflict("lenta_images",null,im,SQLiteDatabase.CONFLICT_REPLACE);}}checkInterrupted();mark(d,LENTA,0,"Магазин "+store);d.setTransactionSuccessful();
    }finally{d.endTransaction();}
    pg.report(100,results.size()+" позиций");
 }
 JSONObject detailR(String id)throws Exception{if(!id.matches("\\d+"))throw new IOException("ID");JSONObject o=json(RUS,"https://rskrf.ru/rest/1/product/"+id+"/").getJSONObject("response");return obj("id",id,"name",val(o,"title"),"brand",val(o,"manufacturer"),"rating",val(o,"total_rating"),"description",val(o,"description"),"photo",val(o,"thumbnail"),"link",val(o,"product_link"),"year",year(val(o,"title")));}
 JSONObject off(String code)throws Exception{
    JSONArray result=lookup(OFF,()->{
       JSONObject row=offRow(code);
       return row.length()==0?new JSONArray():new JSONArray().put(row);
    });
    return result.length()==0?new JSONObject():result.getJSONObject(0);
 }
 private JSONObject offRow(String code)throws Exception{LinkedHashSet<String> variants=WineCodes.variants(code);if(variants.isEmpty())throw new IOException("Неверный штрихкод");JSONObject j=null;for(String candidate:variants){JSONObject r;try{r=json(OFF,"https://world.openfoodfacts.org/api/v2/product/"+candidate+"?fields=code,product_name,product_name_ru,brands,countries,quantity,image_front_url,categories_tags");}catch(IOException ex){if(ex.getMessage()!=null&&ex.getMessage().contains("HTTP 404"))continue;throw ex;}if(r.optInt("status")==1){j=r;code=candidate;break;}}if(j==null)return new JSONObject();JSONObject v=j.getJSONObject("product");String n=val(v,"product_name_ru");if(n.isEmpty())n=val(v,"product_name");JSONObject o=obj("id",code,"name",n,"barcode",code,"brand",val(v,"brands"),"country",val(v,"countries"),"volume",val(v,"quantity"),"photo",val(v,"image_front_url"),"link","https://world.openfoodfacts.org/product/"+code);SQLiteDatabase d=getWritableDatabase();put(d,OFF,o);mark(d,OFF,0,"Локальный кэш поиска по штрихкоду");o.put("source",OFF);return o;}
}









