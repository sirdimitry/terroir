package com.sirdimitry.terroir;
import android.content.*;import android.database.*;import android.net.Uri;import android.os.*;import android.provider.OpenableColumns;import java.io.*;
public class CaptureProvider extends ContentProvider{
 public boolean onCreate(){return true;}
 File file(Uri u)throws FileNotFoundException{if(!"/capture.jpg".equals(u.getPath()))throw new FileNotFoundException();return new File(getContext().getCacheDir(),"capture.jpg");}
 public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{return ParcelFileDescriptor.open(file(u),ParcelFileDescriptor.parseMode(mode));}
 public String getType(Uri u){return "image/jpeg";}
 public Cursor query(Uri u,String[] p,String s,String[] a,String sort){String[] columns={OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};MatrixCursor c=new MatrixCursor(columns);try{File f=file(u);c.addRow(new Object[]{"capture.jpg",f.length()});}catch(Exception ignored){}return c;}
 public Uri insert(Uri u,ContentValues v){return null;}public int update(Uri u,ContentValues v,String s,String[] a){return 0;}public int delete(Uri u,String s,String[] a){return 0;}
}

