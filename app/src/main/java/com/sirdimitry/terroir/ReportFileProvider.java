package com.sirdimitry.terroir;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Single-directory, read-only FileProvider for generated archives. No capture or data access. */
public final class ReportFileProvider extends ContentProvider {
    public boolean onCreate(){return true;}
    static File resolve(Context c,Uri uri)throws FileNotFoundException{
        String name=uri.getLastPathSegment();
        if(!"content".equals(uri.getScheme())||!(c.getPackageName()+".reports").equals(uri.getAuthority())||
            name==null||!name.matches("Terroir-[a-f0-9-]{36}\\.zip")||!("/"+name).equals(uri.getPath()))throw new FileNotFoundException();
        File file=new File(Report.dir(c),name);
        if(!file.isFile()||System.currentTimeMillis()-file.lastModified()>=Diagnostics.DAY)throw new FileNotFoundException();
        return file;
    }
    public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
        if(!"r".equals(mode))throw new FileNotFoundException();
        return ParcelFileDescriptor.open(resolve(getContext(),uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public String getType(Uri uri){return "application/zip";}
    public Cursor query(Uri uri,String[] projection,String s,String[] args,String sort){
        if(projection==null)projection=new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor cursor=new MatrixCursor(projection);
        try{
            File f=resolve(getContext(),uri);MatrixCursor.RowBuilder row=cursor.newRow();
            for(String col:projection)row.add(OpenableColumns.SIZE.equals(col)?Long.valueOf(f.length()):OpenableColumns.DISPLAY_NAME.equals(col)?f.getName():null);
        }catch(FileNotFoundException ignored){}
        return cursor;
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
