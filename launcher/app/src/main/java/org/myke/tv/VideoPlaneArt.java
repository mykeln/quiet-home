package org.myke.tv;

import android.content.res.AssetFileDescriptor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Log;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import java.io.File;

/**
 * Shows one-frame HEVC stills through the hardware decoder, which this firmware places on the
 * video plane at the panel's native 3840×2160. Graphics layers above 1080p trigger MediaTek's
 * 4K/2K UI switching, which corrupts or misplaces the picture.
 */
final class VideoPlaneArt implements SurfaceHolder.Callback {
    interface Source { void open(MediaExtractor extractor) throws Exception; }

    private final SurfaceView view;
    private final HandlerThread thread=new HandlerThread("VideoPlaneArt");
    private final Handler decoder;
    private Surface surface;
    private Source current;
    private MediaCodec codec;
    private volatile String status="Idle";

    VideoPlaneArt(SurfaceView view){
        this.view=view;thread.start();decoder=new Handler(thread.getLooper());
        view.getHolder().addCallback(this);
    }

    static Source file(File file){return extractor->extractor.setDataSource(file.getPath());}
    static Source asset(AssetFileDescriptor descriptor){
        return extractor->extractor.setDataSource(descriptor.getFileDescriptor(),descriptor.getStartOffset(),descriptor.getLength());
    }

    void show(Source source){decoder.post(()->{current=source;render();});}

    @Override public void surfaceCreated(SurfaceHolder holder){
        Surface created=holder.getSurface();
        decoder.post(()->{surface=created;render();});
    }
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){}
    @Override public void surfaceDestroyed(SurfaceHolder holder){
        Object done=new Object();
        synchronized(done){
            decoder.post(()->{releaseCodec();surface=null;synchronized(done){done.notify();}});
            try{done.wait(2000);}catch(InterruptedException ignored){}
        }
    }

    void destroy(){decoder.post(()->{releaseCodec();thread.quitSafely();});}
    String status(){return status;}

    private void render(){
        if(surface==null||current==null)return;
        Source source=current;
        releaseCodec();
        MediaExtractor extractor=new MediaExtractor();
        try{
            source.open(extractor);
            int track=-1;MediaFormat format=null;
            for(int i=0;i<extractor.getTrackCount();i++){
                MediaFormat candidate=extractor.getTrackFormat(i);
                if(candidate.getString(MediaFormat.KEY_MIME,"").startsWith("video/")){track=i;format=candidate;break;}
            }
            if(format==null)throw new IllegalArgumentException("No video track");
            extractor.selectTrack(track);
            codec=MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME));
            codec.configure(format,surface,null,0);
            codec.start();
            boolean inputDone=false;
            MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
            long deadline=System.currentTimeMillis()+5000;
            while(System.currentTimeMillis()<deadline){
                if(!inputDone){
                    int in=codec.dequeueInputBuffer(10_000);
                    if(in>=0){
                        int size=extractor.readSampleData(codec.getInputBuffer(in),0);
                        if(size<0){codec.queueInputBuffer(in,0,0,0,MediaCodec.BUFFER_FLAG_END_OF_STREAM);inputDone=true;}
                        else{codec.queueInputBuffer(in,0,size,extractor.getSampleTime(),0);extractor.advance();}
                    }
                }
                int out=codec.dequeueOutputBuffer(info,10_000);
                if(out>=0){
                    boolean frame=info.size>0;
                    codec.releaseOutputBuffer(out,frame);
                    if(frame){status="Showing "+format.getInteger(MediaFormat.KEY_WIDTH)+"x"+format.getInteger(MediaFormat.KEY_HEIGHT);return;}
                    if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)break;
                }
            }
            throw new IllegalStateException("Decoder produced no frame");
        }catch(Exception e){
            status="Decode failed: "+e.getMessage();
            Log.e("QuietHome","Artwork decode failed",e);
            releaseCodec();
        }finally{extractor.release();}
    }

    private void releaseCodec(){
        if(codec==null)return;
        try{codec.stop();}catch(Exception ignored){}
        codec.release();codec=null;
    }
}
