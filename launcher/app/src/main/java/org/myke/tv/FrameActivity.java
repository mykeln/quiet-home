package org.myke.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import android.widget.Toast;
import org.json.JSONObject;
import java.util.ArrayList;
import java.io.InputStream;

/** A still-image Home screen with local solar scheduling and no network requests. */
public class FrameActivity extends Activity {
    private static final float NIGHT_LEVEL=.01f;
    private static final float NIGHT_IMAGE_GAIN=.25f;
    private Bitmap art;
    private ArtRotation rotation;
    private boolean mat;
    private AlertDialog menu;
    private float artBrightness=-1f;
    private ArtSchedule artSchedule;
    private boolean automatic;
    private SurfaceView artwork;
    private Point artSize;
    private boolean resolutionTest;
    private float imageGain=1f, darkRoomImageGain=.5f;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        startForegroundService(new Intent(this,ArtWakeService.class));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        JSONObject config=MainActivity.readConfig(this);
        darkRoomImageGain=Math.max(.1f,Math.min(1f,(float)config.optDouble("darkRoomImageGain",.5)));
        artBrightness=getSharedPreferences("art_display",0).getFloat("brightness",(float)config.optDouble("artBrightness",-1));
        automatic=getSharedPreferences("art_display",0).getBoolean("automatic",true);
        artSchedule=new ArtSchedule(this,config.optJSONObject("solarSchedule")==null?new JSONObject():config.optJSONObject("solarSchedule"),level->{
            artBrightness=level;applyBrightness(getWindow(),level);
            if(menu!=null&&menu.isShowing()&&menu.getWindow()!=null)applyBrightness(menu.getWindow(),level);
        });
        mat=config.optBoolean("frameMat",false);
        artSize=PanelFramebufferHold.panelSize(this);
        try(InputStream in=getAssets().open("art/monet.jpg")){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inPreferredConfig=Bitmap.Config.ARGB_8888;options.inSampleSize=artSize.x>1920?1:2;
            art=BitmapFactory.decodeStream(in,null,options);
        }catch(Exception e){android.util.Log.e("QuietHome","Fallback art unavailable",e);}
        artwork=new SurfaceView(this);
        artwork.getHolder().setFixedSize(artSize.x,artSize.y);
        artwork.getHolder().addCallback(new SurfaceHolder.Callback(){
            @Override public void surfaceCreated(SurfaceHolder holder){drawArtwork();}
            @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){drawArtwork();}
            @Override public void surfaceDestroyed(SurfaceHolder holder){}
        });
        artwork.setContentDescription(config.optString("artworkCaption","Artwork"));
        setContentView(artwork);
        resolutionTest=getIntent().getBooleanExtra("resolutionTest",false);
        rotation=new ArtRotation(this,config,artSize,(bitmap,caption)->{
            art=bitmap;
            artwork.setContentDescription(caption);drawArtwork();
        });
    }
    private final Paint artPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF destination=new RectF();
    private void drawArtwork(){
        SurfaceHolder holder=artwork.getHolder();
        if(holder.getSurface()==null||!holder.getSurface().isValid())return;
        Canvas canvas=holder.lockHardwareCanvas();
        try{
            int w=canvas.getWidth(),h=canvas.getHeight();
            if(resolutionTest){drawResolutionTest(canvas,w,h);return;}
            canvas.drawColor(mat?0xffd9d5ca:Color.BLACK);
            if(art==null)return;
            float margin=mat?h*.09f:0;
            float scale=mat?Math.min((w-2*margin)/art.getWidth(),(h-2*margin)/art.getHeight())
                :Math.max((float)w/art.getWidth(),(float)h/art.getHeight());
            float aw=art.getWidth()*scale,ah=art.getHeight()*scale;
            destination.set((w-aw)/2,(h-ah)/2,(w+aw)/2,(h+ah)/2);
            canvas.drawBitmap(art,null,destination,artPaint);
            if(imageGain<1f)canvas.drawColor(Color.argb(Math.round(255*(1f-imageGain)),0,0,0));
        }finally{holder.unlockCanvasAndPost(canvas);}
    }
    /** Left half: 1-pixel lines, which survive only at native panel resolution. Right half: 2-pixel lines for comparison. */
    private static void drawResolutionTest(Canvas canvas,int w,int h){
        canvas.drawColor(Color.BLACK);
        Paint white=new Paint();white.setColor(Color.WHITE);
        for(int x=0;x<w/2;x+=2)canvas.drawRect(x,0,x+1,h/2,white);
        for(int y=h/2;y<h;y+=2)canvas.drawRect(0,y,w/2,y+1,white);
        for(int x=w/2;x<w;x+=4)canvas.drawRect(x,0,x+2,h/2,white);
        for(int y=h/2;y<h;y+=4)canvas.drawRect(w/2,y,w,y+2,white);
    }
    @Override protected void onResume(){super.onResume();rotation.start();if(automatic)artSchedule.start();else applyBrightness(getWindow(),artBrightness);hideSystemBars();}
    @Override protected void onPause(){rotation.stop();artSchedule.stop();applyBrightness(getWindow(),-1f);super.onPause();}
    private void applyBrightness(Window window,float level){
        WindowManager.LayoutParams attributes=window.getAttributes();
        attributes.screenBrightness=level<0?-1f:Math.max(.04f,Math.min(1f,level));
        window.setAttributes(attributes);
        if(window==getWindow()){
            float next=level<0?1f:Math.abs(level-NIGHT_LEVEL)<.001f?NIGHT_IMAGE_GAIN:
                darkRoomImageGain+(1f-darkRoomImageGain)*Math.max(0f,Math.min(1f,(level-.04f)/.31f));
            if(Math.abs(next-imageGain)>.001f){imageGain=next;if(artwork!=null)drawArtwork();}
        }
    }
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)hideSystemBars();}
    private void hideSystemBars(){getWindow().getDecorView().setSystemUiVisibility(5894);}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);closeMenu();hideSystemBars();resolutionTest=intent.getBooleanExtra("resolutionTest",false);drawArtwork();}
    private void closeMenu(){if(menu!=null){menu.dismiss();menu=null;}}
    private void showMenu(String title,String[] labels,android.content.DialogInterface.OnClickListener action){
        closeMenu();
        menu=new AlertDialog.Builder(this).setTitle(title).setItems(labels,action).create();
        menu.show();
        Window window=menu.getWindow();
        if(window!=null){
            applyBrightness(window,artBrightness);
            window.setBackgroundDrawable(new ColorDrawable(0xee202124));
            window.setDimAmount(.16f);
            window.setLayout(Math.round(getResources().getDisplayMetrics().widthPixels*.35f),WindowManager.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.CENTER_VERTICAL|Gravity.END);
        }
    }
    private void showControls(){
        showMenu("Quiet Home",new String[]{"Inputs","Art brightness","Next painting","About this painting","Settings","Return to artwork"},(dialog,which)->{
            if(which==0)showInputs();
            else if(which==1)showBrightness();
            else if(which==2){closeMenu();rotation.next();}
            else if(which==3)showMenu(rotation.description(),new String[]{"Return to artwork"},(d,w)->closeMenu());
            else if(which==4){closeMenu();launch(new Intent(Settings.ACTION_SETTINGS));}
            else closeMenu();
        });
    }
    private void showBrightness(){
        final float[] levels={.08f,NIGHT_LEVEL,.05f,.08f,.12f,.20f,.40f,-1f};
        String[] labels={"Sunrise / sunset — 94904","Night — pitch-black room","Very dim — 5%","Dim — 8%","Soft — 12%","Brighter room — 20%","Daylight — 40%","Use TV brightness"};
        for(int i=0;i<levels.length;i++)if((i==0&&automatic)||(i>0&&!automatic&&Math.abs(artBrightness-levels[i])<.005f))labels[i]="✓  "+labels[i];
        showMenu("Art brightness only\n"+artSchedule.times(),labels,(dialog,which)->{
            automatic=which==0;artSchedule.stop();
            artBrightness=levels[which];
            getSharedPreferences("art_display",0).edit().putBoolean("automatic",automatic).putFloat("brightness",artBrightness).apply();
            closeMenu();if(automatic)artSchedule.start();else applyBrightness(getWindow(),artBrightness);
        });
    }
    private void showInputs(){
        TvInputManager manager=(TvInputManager)getSystemService(TV_INPUT_SERVICE);
        ArrayList<TvInputInfo> inputs=new ArrayList<>();
        boolean tuner=false;
        for(TvInputInfo input:manager.getTvInputList()){
            if(input.getParentId()!=null)continue;
            if(input.getType()==TvInputInfo.TYPE_TUNER){if(tuner)continue;tuner=true;}
            inputs.add(input);
        }
        inputs.sort((a,b)->{
            boolean at=a.getType()==TvInputInfo.TYPE_TUNER,bt=b.getType()==TvInputInfo.TYPE_TUNER;
            if(at!=bt)return at?1:-1;
            return a.getId().compareTo(b.getId());
        });
        String[] labels=new String[inputs.size()];
        for(int i=0;i<inputs.size();i++){
            TvInputInfo input=inputs.get(i);
            labels[i]=input.getType()==TvInputInfo.TYPE_TUNER?"Live TV":input.getType()==TvInputInfo.TYPE_COMPOSITE?"AV":input.loadLabel(this).toString();
        }
        showMenu("Inputs",labels,(dialog,which)->{
            TvInputInfo input=inputs.get(which);
            Uri uri=input.isPassthroughInput()?TvContract.buildChannelUriForPassthroughInput(input.getId()):TvContract.buildChannelsUriForInput(input.getId());
            closeMenu();launch(new Intent(Intent.ACTION_VIEW,uri));
        });
    }
    private void launch(Intent intent){try{startActivity(intent);}catch(Exception e){Toast.makeText(this,"Unavailable on this TV",Toast.LENGTH_LONG).show();}}
    @Override public boolean onKeyDown(int key,KeyEvent event){
        if(resolutionTest){resolutionTest=false;drawArtwork();return true;}
        if((menu==null||!menu.isShowing())&&(key==KeyEvent.KEYCODE_DPAD_RIGHT||key==KeyEvent.KEYCODE_DPAD_LEFT)){
            if(event.getRepeatCount()==0){if(key==KeyEvent.KEYCODE_DPAD_RIGHT)rotation.next();else rotation.previous();}
            return true;
        }
        if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_MENU){if(event.getRepeatCount()==0)showControls();return true;}
        if(key==KeyEvent.KEYCODE_TV_INPUT){if(event.getRepeatCount()==0)showInputs();return true;}
        if(key==KeyEvent.KEYCODE_BACK){closeMenu();return true;}
        return super.onKeyDown(key,event);
    }
    @Override public void dump(String prefix,java.io.FileDescriptor fd,java.io.PrintWriter writer,String[] args){super.dump(prefix,fd,writer,args);writer.println("Artwork bitmap="+(art==null?"none":art.getWidth()+"x"+art.getHeight())+" surface="+artSize.x+"x"+artSize.y+" ui="+getResources().getDisplayMetrics().widthPixels+"x"+getResources().getDisplayMetrics().heightPixels+" resolutionTest="+resolutionTest);writer.println("Art brightness automatic="+automatic+" window="+getWindow().getAttributes().screenBrightness+" imageGain="+imageGain);if(artSchedule!=null)artSchedule.dump(writer);if(rotation!=null)rotation.dump(writer);}
    @Override protected void onDestroy(){if(rotation!=null)rotation.destroy();if(artSchedule!=null)artSchedule.stop();closeMenu();super.onDestroy();if(art!=null)art.recycle();}
}
