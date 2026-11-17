package com.minikey.ime;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;


import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Sticker files are stored in app-private storage; no global file permissions. */
public final class StickerRepository {
    public static final String AUTHORITY="com.minikey.ime.stickers";
    private static final int MAX_IMAGE=6*1024*1024;
    private static final int MAX_ZIP_ENTRIES=1000;
    public static class Sticker {
        public final String id;
        public final File file;
        public final String name;
        public final boolean favorite;
        public final long lastUsed;
        Sticker(String id, File file, String name, boolean favorite, long lastUsed) {
            this.id=id;this.file=file;this.name=name;this.favorite=favorite;this.lastUsed=lastUsed;
        }
        public Uri uri() { return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(id).build(); }
        public String mime() { return id.endsWith(".webp") ? "image/webp" : "image/png"; }
    }
    private final File directory;
    private final SharedPreferences prefs;
    public StickerRepository(Context context) {
        directory=new File(context.getFilesDir(),"stickers");
        //noinspection ResultOfMethodCallIgnored
        directory.mkdirs();
        prefs=context.getSharedPreferences("stickers",Context.MODE_PRIVATE);
    }
    public File fileFor(String id) {
        if(!id.matches("[a-zA-Z0-9_-]{1,80}\\.(png|webp)")) return null;
        File f=new File(directory,id);
        try { if(!f.getCanonicalFile().getParentFile().equals(directory.getCanonicalFile())) return null; }
        catch(IOException e) {return null;}
        return f;
    }
    private static String safeDisplayName(String name) {
        if(name==null || name.isBlank()) return "Sticker";
        String n=name.replaceAll("(?i)\\.(png|webp)$", "").replace('_',' ').replace('-',' ');
        return n.length()>60?n.substring(0,60):n;
    }
    public List<Sticker> all() {
        File[] files=directory.listFiles();
        List<Sticker> list=new ArrayList<>();
        if(files==null) return list;
        for(File f:files) {
            if(!f.isFile() || fileFor(f.getName())==null) continue;
            String id=f.getName();
            String title=prefs.getString("label_"+id,safeDisplayName(id));
            list.add(new Sticker(id,f,title,prefs.getBoolean("fav_"+id,false),prefs.getLong("used_"+id,0L)));
        }
        list.sort(Comparator.comparing(a->a.name.toLowerCase(Locale.ROOT)));
        return list;
    }
    public List<Sticker> search(String phrase,boolean favoritesOnly,boolean recentOnly) {
        List<Sticker> list=new ArrayList<>();
        String p=TelexEngine.simplify(phrase==null?"":phrase).trim();
        for(Sticker s:all()) {
            if(favoritesOnly&&!s.favorite) continue;
            if(recentOnly && s.lastUsed==0) continue;
            if(!p.isEmpty() && !TelexEngine.simplify(s.name).contains(p)) continue;
            list.add(s);
        }
        if(recentOnly) list.sort((a,b)->Long.compare(b.lastUsed,a.lastUsed));
        return list;
    }
    public void rename(String id,String name) {
        if(fileFor(id)!=null && name!=null && !name.isBlank()) prefs.edit().putString("label_"+id,name.trim().substring(0,Math.min(60,name.trim().length()))).apply();
    }
    public void favorite(String id,boolean fav) { prefs.edit().putBoolean("fav_"+id,fav).apply(); }
    public void used(String id) { prefs.edit().putLong("used_"+id,System.currentTimeMillis()).apply(); }
    public boolean remove(String id) {
        File file=fileFor(id);
        if(file==null) return false;
        prefs.edit().remove("label_"+id).remove("fav_"+id).remove("used_"+id).apply();
        return file.delete();
    }
    /** Ingest from a ContentResolver stream. Only validated PNG / WebP bytes are accepted. */
    public boolean importImage(InputStream input,String originalName) throws IOException {
        byte[] bytes=readLimited(input,MAX_IMAGE);
        String extension=detectFormat(bytes);
        if(extension==null) return false;
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(bytes,0,bytes.length,bounds);
        if(bounds.outWidth<=0 || bounds.outHeight<=0 || bounds.outWidth>6000 || bounds.outHeight>6000 ||
           (long)bounds.outWidth*bounds.outHeight>24000000L) return false;
        String id=UUID.randomUUID().toString().replace("-","")+"."+extension;
        File output=fileFor(id);
        if(output==null) return false;
        try(FileOutputStream out=new FileOutputStream(output)) {out.write(bytes);}
        rename(id,safeDisplayName(originalName));
        return true;
    }
    public int importZip(InputStream raw) throws IOException {
        int added=0,entries=0;
        try(ZipInputStream zin=new ZipInputStream(raw)) {
            ZipEntry entry;
            while((entry=zin.getNextEntry())!=null) {
                if(++entries>MAX_ZIP_ENTRIES) break;
                if(entry.isDirectory()) {zin.closeEntry();continue;}
                String name=entry.getName().replace('\\','/');
                if(!name.toLowerCase(Locale.ROOT).matches(".*\\.(png|webp)")) {zin.closeEntry();continue;}
                try {
                    if(importImage(new NonClosingInputStream(zin),new File(name).getName())) added++;
                } catch(IOException ignored) { /* skip oversized/corrupt entry, continue pack */ }
                zin.closeEntry();
            }
        }
        return added;
    }
    static String detectFormat(byte[] b) {
        if(b.length>8 && (b[0]&255)==137 && b[1]==80 && b[2]==78 && b[3]==71 && b[4]==13 && b[5]==10 && b[6]==26 && b[7]==10) return "png";
        if(b.length>12 && b[0]=='R' && b[1]=='I' && b[2]=='F' && b[3]=='F' && b[8]=='W' && b[9]=='E' && b[10]=='B' && b[11]=='P') return "webp";
        return null;
    }
    static byte[] readLimited(InputStream in,int max) throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        byte[] buffer=new byte[16384];int read;
        while((read=in.read(buffer))!=-1) {
            if(out.size()+read>max) throw new IOException("Ảnh vượt giới hạn 6 MB");
            out.write(buffer,0,read);
        }
        return out.toByteArray();
    }
    private static class NonClosingInputStream extends java.io.FilterInputStream {
        NonClosingInputStream(InputStream source) { super(source); }
        @Override public void close() {} // ZipInputStream owns lifecycle
    }
    public static Bitmap thumbnail(File file,int max) {
        BitmapFactory.Options bounds=new BitmapFactory.Options(); bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getAbsolutePath(),bounds);
        int sample=1;
        while(bounds.outWidth/sample>max*2 || bounds.outHeight/sample>max*2) sample*=2;
        BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=sample;
        return BitmapFactory.decodeFile(file.getAbsolutePath(),options);
    }
}
