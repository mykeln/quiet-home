package org.myke.tv;

import android.content.Context;
import android.graphics.*;
import org.json.JSONObject;
import org.json.JSONArray;
import java.io.*;
import java.net.*;
import java.util.*;

/** Bounded on-demand museum image cache; no background service or periodic requests. */
final class ArtRepository {
    private static final long CACHE_LIMIT=256L*1024*1024,FILE_LIMIT=32L*1024*1024;
    private final File directory;
    private final Context context;
    ArtRepository(Context context){this.context=context;directory=new File(context.getFilesDir(),"art-cache");directory.mkdirs();}
    File file(JSONObject entry){return new File(directory,entry.optString("id")+".jpg");}
    File obtain(JSONObject entry) throws Exception {
        File target=file(entry);
        if(target.isFile()){target.setLastModified(System.currentTimeMillis());return target;}
        // Curated builds carry their verified source images and work fully offline.
        if(entry.optBoolean("bundled",false)){
            File partial=new File(directory,target.getName()+".part");
            try{
                try(InputStream in=context.getAssets().open("art/collection/"+entry.getString("id")+".jpg");OutputStream out=new FileOutputStream(partial)){
                    byte[] buffer=new byte[32768];long total=0;int n;
                    while((n=in.read(buffer))!=-1){total+=n;if(total>FILE_LIMIT)throw new IOException("Bundled image exceeds limit");out.write(buffer,0,n);}
                }
                if(!partial.renameTo(target))throw new IOException("Cache commit failed");
                trim(target);return target;
            }finally{partial.delete();}
        }
        URL url=new URL(entry.getString("url"));
        if(!url.getProtocol().equals("https"))throw new IOException("HTTPS required");
        HttpURLConnection connection=(HttpURLConnection)url.openConnection();
        connection.setConnectTimeout(15000);connection.setReadTimeout(20000);
        connection.setRequestProperty("User-Agent","QuietHome/1.0 (personal artwork display)");
        File partial=new File(directory,target.getName()+".part");
        try{
            if(connection.getResponseCode()!=200)throw new IOException("Museum HTTP "+connection.getResponseCode());
            if(connection.getContentLengthLong()>FILE_LIMIT)throw new IOException("Image exceeds cache entry limit");
            try(InputStream in=connection.getInputStream();OutputStream out=new FileOutputStream(partial)){
                byte[] buffer=new byte[32768];long total=0;int n;
                while((n=in.read(buffer))!=-1){
                    if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();
                    total+=n;if(total>FILE_LIMIT)throw new IOException("Image exceeds limit");out.write(buffer,0,n);
                }
            }
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(partial.getPath(),bounds);
            if(bounds.outWidth<1920||bounds.outHeight<1080)throw new IOException("Source below display resolution");
            if(!partial.renameTo(target))throw new IOException("Cache commit failed");
            trim(target);return target;
        }finally{connection.disconnect();partial.delete();}
    }
    private void trim(File keep){
        File[] files=directory.listFiles((d,n)->n.endsWith(".jpg"));if(files==null)return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified));long bytes=0;
        for(File f:files)bytes+=f.length();
        for(File f:files)if(bytes>CACHE_LIMIT&&!f.equals(keep)){long size=f.length();if(f.delete())bytes-=size;}
    }
    static Bitmap decode(File file,int targetWidth,int targetHeight,JSONArray artworkBounds) throws IOException {
        BitmapRegionDecoder decoder=BitmapRegionDecoder.newInstance(file.getPath(),false);
        if(decoder==null)throw new IOException("Invalid image");
        try{
            int w=decoder.getWidth(),h=decoder.getHeight();
            Rect area=new Rect(0,0,w,h);
            if(artworkBounds!=null&&artworkBounds.length()==4){
                int left=Math.round(w*(float)artworkBounds.optDouble(0,0));
                int top=Math.round(h*(float)artworkBounds.optDouble(1,0));
                int right=Math.round(w*(float)artworkBounds.optDouble(2,1));
                int bottom=Math.round(h*(float)artworkBounds.optDouble(3,1));
                if(left<0||top<0||right>w||bottom>h||right<=left||bottom<=top)throw new IOException("Invalid artwork crop");
                area.set(left,top,right,bottom);
            }
            int cw=Math.min(area.width(),Math.round(area.height()*16f/9f)),ch=Math.min(area.height(),Math.round(area.width()*9f/16f));
            if(cw<1920||ch<1080)throw new IOException("Usable artwork crop below 1080p");
            int left=area.left+(area.width()-cw)/2,top=area.top+(area.height()-ch)/2;
            Rect crop=new Rect(left,top,left+cw,top+ch);
            BitmapFactory.Options options=new BitmapFactory.Options();options.inPreferredConfig=Bitmap.Config.ARGB_8888;
            options.inSampleSize=1;
            while(cw/(options.inSampleSize*2)>=targetWidth&&ch/(options.inSampleSize*2)>=targetHeight)options.inSampleSize*=2;
            Bitmap decoded=decoder.decodeRegion(crop,options);
            if(decoded==null)throw new IOException("Image decode failed");
            Bitmap result=Bitmap.createScaledBitmap(decoded,targetWidth,targetHeight,true);
            if(result!=decoded)decoded.recycle();return result;
        }finally{decoder.recycle();}
    }
}
