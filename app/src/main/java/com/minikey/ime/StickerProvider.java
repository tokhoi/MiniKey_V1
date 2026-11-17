package com.minikey.ime;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Grants external apps read-only access to a specific sticker via commitContent. */
public class StickerProvider extends ContentProvider {
    private StickerRepository store;
    @Override public boolean onCreate() {store=new StickerRepository(getContext());return true;}
    private File resolve(Uri uri) {
        if(uri.getPathSegments().size()!=1) return null;
        File f=store.fileFor(uri.getLastPathSegment());
        return f!=null && f.isFile()?f:null;
    }
    @Override public String getType(Uri uri) {
        File f=resolve(uri);
        if(f==null) return null;
        return f.getName().endsWith(".webp")?"image/webp":"image/png";
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        if(!"r".equals(mode)) throw new FileNotFoundException("Read-only");
        File f=resolve(uri);
        if(f==null) throw new FileNotFoundException("Not found");
        return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] selectionArgs,String sortOrder) {
        File f=resolve(uri);if(f==null) return null;
        String[] fields=projection!=null?projection:new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE};
        MatrixCursor cursor=new MatrixCursor(fields);
        Object[] row=new Object[fields.length];
        for(int i=0;i<fields.length;i++) {
            if(OpenableColumns.DISPLAY_NAME.equals(fields[i])) row[i]=f.getName();
            else if(OpenableColumns.SIZE.equals(fields[i])) row[i]=f.length();
        }
        cursor.addRow(row);return cursor;
    }
    @Override public Uri insert(Uri uri,ContentValues values) {throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri,String selection,String[] selectionArgs) {throw new UnsupportedOperationException();}
    @Override public int update(Uri uri,ContentValues values,String selection,String[] selectionArgs) {throw new UnsupportedOperationException();}
}
