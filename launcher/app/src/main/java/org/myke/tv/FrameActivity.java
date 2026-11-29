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
import android.widget.FrameLayout;
import android.widget.Toast;
import org.json.JSONObject;
import java.util.ArrayList;
import java.io.File;

/** A still-image Home screen with local solar scheduling and no network requests. */
public class FrameActivity extends Activity {
    private static final float NIGHT_LEVEL=.01f;
    private static final float NIGHT_IMAGE_GAIN=.25f;
    private ArtRotation rotation;
    private AlertDialog menu;
    private float artBrightness=-1f;
    private ArtSchedule artSchedule;
    private boolean automatic;
    private SurfaceView artwork;
    private View dimming;
    private VideoPlaneArt videoPlane;
    private VideoPlaneArt.Source currentArt;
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
        artwork=new SurfaceView(this);
        artwork.setContentDescription(config.optString("artworkCaption","Artwork"));
        videoPlane=new VideoPlaneArt(artwork);
        dimming=new View(this);
        FrameLayout layout=new FrameLayout(this);
        layout.setBackgroundColor(Color.BLACK);
        layout.addView(artwork,new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,FrameLayout.LayoutParams.MATCH_PARENT));
        layout.addView(dimming,new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(layout);
        currentArt=ArtRotation.fallback(this);
        rotation=new ArtRotation(this,config,(art,caption)->{
            currentArt=art;artwork.setContentDescription(caption);
            if(!resolutionTest)videoPlane.show(art);
        });
        showResolutionTest(getIntent().getBooleanExtra("resolutionTest",false));
    }
    /** Plays the 1-pixel line still pushed with the artwork; the lines resolve only at native panel resolution. */
    private void showResolutionTest(boolean show){
        resolutionTest=show;
        File pattern=new File(ArtRotation.stillsDirectory(this),"resolution-test.mp4");
        if(show&&pattern.isFile())videoPlane.show(VideoPlaneArt.file(pattern));
        else{resolutionTest=false;if(currentArt!=null)videoPlane.show(currentArt);}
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
            if(Math.abs(next-imageGain)>.001f){imageGain=next;if(dimming!=null)dimming.setBackgroundColor(Color.argb(Math.round(255*(1f-imageGain)),0,0,0));}
        }
    }
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)hideSystemBars();}
    private void hideSystemBars(){getWindow().getDecorView().setSystemUiVisibility(5894);}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);closeMenu();hideSystemBars();showResolutionTest(intent.getBooleanExtra("resolutionTest",false));}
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
        if(resolutionTest){showResolutionTest(false);return true;}
        if((menu==null||!menu.isShowing())&&(key==KeyEvent.KEYCODE_DPAD_RIGHT||key==KeyEvent.KEYCODE_DPAD_LEFT)){
            if(event.getRepeatCount()==0){if(key==KeyEvent.KEYCODE_DPAD_RIGHT)rotation.next();else rotation.previous();}
            return true;
        }
        if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER||key==KeyEvent.KEYCODE_MENU){if(event.getRepeatCount()==0)showControls();return true;}
        if(key==KeyEvent.KEYCODE_TV_INPUT){if(event.getRepeatCount()==0)showInputs();return true;}
        if(key==KeyEvent.KEYCODE_BACK){closeMenu();return true;}
        return super.onKeyDown(key,event);
    }
    @Override public void dump(String prefix,java.io.FileDescriptor fd,java.io.PrintWriter writer,String[] args){super.dump(prefix,fd,writer,args);writer.println("Artwork videoPlane="+videoPlane.status()+" ui="+getResources().getDisplayMetrics().widthPixels+"x"+getResources().getDisplayMetrics().heightPixels+" resolutionTest="+resolutionTest);writer.println("Art brightness automatic="+automatic+" window="+getWindow().getAttributes().screenBrightness+" imageGain="+imageGain);if(artSchedule!=null)artSchedule.dump(writer);if(rotation!=null)rotation.dump(writer);}
    @Override protected void onDestroy(){if(rotation!=null)rotation.destroy();if(artSchedule!=null)artSchedule.stop();closeMenu();videoPlane.destroy();super.onDestroy();}
}
