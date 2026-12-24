package com.sirdimitry.terroir;
import android.database.sqlite.SQLiteDatabase;
import org.json.*;
import java.util.*;

/** Transactional fixture: no catalogue rows or revision survive the test. */
final class CatalogAudit {
 static void ensure(boolean test,String text){if(!test)throw new AssertionError(text);}
 static void run(MainActivity a)throws Exception{
  WineStore db=a.db;SQLiteDatabase d=db.getWritableDatabase();
  final String shop="998812",other="998813",prefix="TerroirPageFixture";
  d.beginTransaction();try{
   for(int i=0;i<603;i++)db.put(d,"lenta",WineStore.obj("id",String.valueOf(997000000+i),"name",prefix,"shop",shop,"price","1299","volume","0.75 l","year","2021"));
   db.put(d,"lenta",WineStore.obj("id","997000999","name",prefix,"shop",other,"price","1"));
   db.mark(d,"lenta",0,"shop "+shop);
   Set<String> seen=new HashSet<>();long revision=0;
   for(int offset=0;offset<603;offset+=100){JSONObject page=db.lentaPage(shop,prefix,offset,100);JSONArray items=page.getJSONArray("items");ensure(page.getInt("total")==603,"Page total must include rows beyond 500 and exclude other shop");ensure(page.getInt("offset")==offset,"Offset mismatch");if(offset==0)revision=page.getLong("revision");ensure(page.getLong("revision")==revision,"Revision mismatch");for(int i=0;i<items.length();i++){JSONObject row=items.getJSONObject(i);ensure(shop.equals(row.getString("shop")),"Wrong shop");ensure(seen.add(row.getString("id")),"Duplicate across catalogue pages");}}
   ensure(seen.size()==603,"Not all catalogue items reachable");
   JSONArray exact=db.lentaSku(shop,"997000602");ensure(exact.length()==1&&"1299".equals(exact.getJSONObject(0).getString("price")),"Exact SKU beyond first 500 failed");
   ensure(db.lentaSku(shop,"997000999").length()==0,"Exact SKU returned other shop");
  }finally{d.endTransaction();}
 }
}
