package org.myke.tv;

import android.content.Context;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.view.*;

/**
 * Keeps one transparent panel-sized layer on screen so MediaTek's 4K/2K UI coexistence never
 * shrinks the framebuffer back to 1080p; that shrink leaves every app drawn into a quarter of the panel.
 */
final class PanelFramebufferHold {
    private final Context context;
    private SurfaceView layer;
    PanelFramebufferHold(Context context){this.context=context;}

    static Point panelSize(Context context){
        Display.Mode mode=context.getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getMode();
        return new Point(mode.getPhysicalWidth(),mode.getPhysicalHeight());
    }

    void attach(){
        Point panel=panelSize(context);
        if(layer!=null||panel.x<=1920)return;
        layer=new SurfaceView(context);
        layer.getHolder().setFormat(PixelFormat.TRANSLUCENT);
        layer.getHolder().setFixedSize(panel.x,panel.y);
        layer.getHolder().addCallback(new SurfaceHolder.Callback(){
            @Override public void surfaceCreated(SurfaceHolder holder){
                Canvas canvas=holder.lockCanvas();
                if(canvas==null)return;
                canvas.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);
                holder.unlockCanvasAndPost(canvas);
            }
            @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){}
            @Override public void surfaceDestroyed(SurfaceHolder holder){}
        });
        WindowManager.LayoutParams params=new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE|WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        params.setTitle("QuietHomePanelFramebufferHold");
        try{context.getSystemService(WindowManager.class).addView(layer,params);}
        catch(RuntimeException e){layer=null;android.util.Log.e("QuietHome","Panel framebuffer hold unavailable",e);}
    }

    void detach(){
        if(layer==null)return;
        context.getSystemService(WindowManager.class).removeView(layer);
        layer=null;
    }

    boolean attached(){return layer!=null;}
}
