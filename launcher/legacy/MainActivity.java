package org.myke.tv;

import android.app.Activity;
import android.animation.ValueAnimator;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.media.tv.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.animation.OvershootInterpolator;
import android.widget.*;
import androidx.recyclerview.widget.*;
import org.json.*;
import java.io.*;
import java.text.*;
import java.util.*;

public class MainActivity extends Activity {
    FrameLayout root, scene, moving, popup;
    TextView clock, date, hero, hint;
    TextView[] pills = new TextView[3];
    Tile[] dockViews = new Tile[4];
    ArrayList<App> dock = new ArrayList<>(), apps = new ArrayList<>();
    ArrayList<TvInputInfo> inputs = new ArrayList<>();
    ArrayList<TextView> inputRows = new ArrayList<>();
    RecyclerView grid;
    GridLayoutManager layout;
    Highlight highlight;
    Glow glow;
    Typeface regular, light;
    JSONObject config;
    Drawable frameBanner;
    int zone=1, dockIndex=0, gridIndex=0, topIndex=0, inputIndex=0;
    float unit=1;
    Handler handler=new Handler();
    View previous;
    boolean built=false;
    final Runnable tick=new Runnable(){public void run(){updateClock();handler.postDelayed(this,60000-System.currentTimeMillis()%60000);}};
    final BroadcastReceiver networkReceiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){updateWifi();}};
    static class App {
        String id, name; Drawable banner; int color=0xff6f8296;
        App(String i,String n){id=i;name=n;}
    }
    public static JSONObject readConfig(Context c) {
        try(InputStream in=c.getAssets().open("config.json");ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);return new JSONObject(new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8));}
        catch(Exception e){return new JSONObject();}
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);getWindow().getDecorView().setSystemUiVisibility(5894);
        config=readConfig(this);
        regular=Typeface.createFromAsset(getAssets(),"fonts/Outfit-Regular.ttf");light=Typeface.createFromAsset(getAssets(),"fonts/Outfit-Light.ttf");
        unit=getResources().getDisplayMetrics().widthPixels/960f;
        zone=getPreferences(0).getInt("zone",1);dockIndex=getPreferences(0).getInt("dock",0);gridIndex=getPreferences(0).getInt("grid",0);
        loadApps();build();built=true;
        registerReceiver(networkReceiver,new IntentFilter(WifiManager.NETWORK_STATE_CHANGED_ACTION));
    }
    @Override protected void onResume(){super.onResume();if(built){reloadTiles();updateWifi();handler.post(tick);root.postDelayed(()->refresh(false),250);}}
    @Override protected void onPause(){super.onPause();handler.removeCallbacks(tick);saveFocus();}
    @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);unregisterReceiver(networkReceiver);super.onDestroy();}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);if(popup!=null)closeInputs();reloadTiles();root.post(()->refresh(false));}
    void reloadTiles(){loadApps();for(int i=0;i<4;i++)dockViews[i].bind(dock.get(i));grid.getAdapter().notifyDataSetChanged();}
    void saveFocus(){getPreferences(0).edit().putInt("zone",zone).putInt("dock",dockIndex).putInt("grid",gridIndex).apply();}
    int u(float n){return Math.round(n*unit);}
    GradientDrawable glass(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(u(radius));return d;}
    void put(FrameLayout parent,View v,float x,float y,float w,float h){FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(u(w),u(h));p.leftMargin=u(x);p.topMargin=u(y);parent.addView(v,p);}
    TextView text(String s,float size,int color,boolean thin){TextView v=new TextView(this);v.setText(s);v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,u(size));v.setTextColor(color);v.setTypeface(thin?light:regular);v.setGravity(Gravity.CENTER_VERTICAL);v.setIncludeFontPadding(false);return v;}
    void loadApps(){
        apps.clear();dock.clear();PackageManager pm=getPackageManager();
        Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        HashMap<String,App> found=new HashMap<>();
        for(ResolveInfo r:pm.queryIntentActivities(query,0)){
            String id=r.activityInfo.packageName;if(id.equals(getPackageName())||found.containsKey(id))continue;
            App a=new App(id,r.loadLabel(pm).toString());
            try{a.banner=r.activityInfo.loadBanner(pm);if(a.banner==null)a.banner=r.loadIcon(pm);}catch(Exception ignored){}
            a.color=sample(a.banner);found.put(id,a);
        }
        JSONArray order=config.optJSONArray("dock");String[] defaults={"com.netflix.ninja","com.plexapp.android","frame","blank"};
        for(int i=0;i<4;i++){
            String id=order==null?defaults[i]:order.optString(i,"blank");App a=found.remove(id);
            if(a==null)a=new App(id,id.equals("frame")?"Frame":id.equals("blank")?"":id.equals("com.plexapp.android")?"Plex":id);
            if(id.equals("frame")){a.color=0xff7c8f74;try{if(frameBanner==null){try(InputStream in=getAssets().open(config.optString("artwork","art/monet.jpg"))){BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=4;frameBanner=new BitmapDrawable(getResources(),BitmapFactory.decodeStream(in,null,options));}}a.banner=frameBanner;}catch(Exception ignored){}}
            if(id.equals("com.plexapp.android")&&a.banner==null)a.color=0xffd5a52b;
            if(id.equals("frame"))a.color=sample(a.banner);
            dock.add(a);
        }
        apps.addAll(found.values());apps.sort((a,b)->a.name.compareToIgnoreCase(b.name));
        gridIndex=Math.min(gridIndex,Math.max(0,apps.size()-1));
    }
    int sample(Drawable d){
        if(d==null)return 0xff7893a8;
        Bitmap b=Bitmap.createBitmap(24,14,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);d.setBounds(0,0,24,14);d.draw(c);
        int best=0xff7893a8;float score=0;float[] hsv=new float[3];
        for(int y=0;y<14;y++)for(int x=0;x<24;x++){int color=b.getPixel(x,y);Color.colorToHSV(color,hsv);float s=hsv[1]*hsv[2];if(s>score){score=s;best=color;}}
        b.recycle();return best;
    }
    void build(){
        root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);root.setFocusableInTouchMode(true);setContentView(root);root.requestFocus();
        String wallpaper=config.optString("wallpaper","");if(!wallpaper.isEmpty())try{ImageView bg=new ImageView(this);bg.setImageDrawable(Drawable.createFromStream(getAssets().open(wallpaper),null));bg.setScaleType(ImageView.ScaleType.CENTER_CROP);put(root,bg,0,0,960,540);}catch(Exception ignored){}
        glow=new Glow();put(root,glow,0,0,960,540);
        TextView greeting=text(config.optString("greeting"),17,0xffb3b4b9,false);put(root,greeting,44,30,430,28);
        clock=text("",72,0xfff6f6f7,true);put(root,clock,40,65,420,85);
        date=text("",17,0xff9a9ba3,false);put(root,date,44,164,420,26);
        String[] labels={"↳  Inputs","Wi-Fi","⚙  Settings"};float[] xs={516,632,804},ws={106,162,112};
        for(int i=0;i<3;i++){pills[i]=text(labels[i],14,0xffe0e0e5,false);pills[i].setGravity(Gravity.CENTER);pills[i].setBackground(glass(0xcc1b1d21,20));put(root,pills[i],xs[i],35,ws[i],38);}
        scene=new FrameLayout(this);scene.setClipChildren(true);put(root,scene,0,220,960,320);
        moving=new FrameLayout(this);moving.setClipChildren(true);put(scene,moving,0,0,960,860);
        hero=text(dock.get(dockIndex).name,46,0xffefeff2,true);put(moving,hero,48,57,800,60);
        TextView sub=text("YOUR EVENING, AT HOME",10,0xff85858d,false);sub.setLetterSpacing(.18f);put(moving,sub,50,31,600,18);
        View band=new View(this);band.setBackground(glass(0xee141518,24));put(moving,band,40,152,880,126);
        for(int i=0;i<4;i++){dockViews[i]=new Tile();dockViews[i].bind(dock.get(i));put(moving,dockViews[i],56+i*216,164,200,112);}
        hint=text("⌄   All apps",12,0xff6f7079,false);hint.setGravity(Gravity.CENTER);put(moving,hint,400,294,160,20);
        TextView all=text("All apps",25,0xffdedee4,true);put(moving,all,48,320,800,36);
        grid=new RecyclerView(this);grid.setClipToPadding(false);grid.setPadding(u(8),u(10),u(8),u(28));grid.setOverScrollMode(View.OVER_SCROLL_NEVER);grid.setItemAnimator(null);grid.setFocusable(false);
        layout=new GridLayoutManager(this,4);grid.setLayoutManager(layout);grid.setAdapter(new AppAdapter());put(moving,grid,40,360,880,300);
        highlight=new Highlight();put(root,highlight,0,0,960,540);highlight.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        updateClock();updateWifi();
    }
    void updateClock(){if(clock==null)return;Date now=new Date();clock.setText(new SimpleDateFormat("h:mm",Locale.US).format(now));date.setText(new SimpleDateFormat("EEEE, MMMM d",Locale.US).format(now));}
    void updateWifi(){if(pills[1]==null)return;String name="Wi-Fi";try{WifiManager w=(WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);String ssid=w.getConnectionInfo().getSSID();if(ssid!=null&&!ssid.equals("<unknown ssid>"))name=ssid.replace("\"","");else if(!w.isWifiEnabled())name="Wi-Fi off";}catch(Exception ignored){}pills[1].setText("◉  "+name);}
    class RoundedImage extends ImageView {
        final Path clip=new Path();
        RoundedImage(){super(MainActivity.this);}
        @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);clip.reset();clip.addRoundRect(0,0,w,h,u(13),u(13),Path.Direction.CW);}
        @Override public void draw(Canvas c){int save=c.save();c.clipPath(clip);super.draw(c);c.restoreToCount(save);}
    }
    class Tile extends FrameLayout {
        View artwork;TextView label;
        Tile(){super(MainActivity.this);setClipChildren(false);setFocusable(false);}
        void bind(App a){
            removeAllViews();
            if(a.banner!=null){ImageView image=new RoundedImage();image.setImageDrawable(a.banner);image.setScaleType(ImageView.ScaleType.CENTER_CROP);artwork=image;}
            else{TextView word=text(a.name,a.id.equals("com.plexapp.android")?36:22,a.id.equals("com.plexapp.android")?0xffe5b22c:0xffeeeeee,false);word.setGravity(Gravity.CENTER);artwork=word;}
            artwork.setBackground(glass(a.id.equals("blank")?0xff191a1d:0xff202125,13));artwork.setClipToOutline(true);put(this,artwork,4,3,192,86);
            label=text(a.name,12,0xffd4d4db,false);label.setGravity(Gravity.CENTER);label.setAlpha(0);put(this,label,-4,96,208,18);
            setContentDescription(a.name.isEmpty()?"Empty dock slot":a.name);
        }
        void focus(boolean yes){artwork.animate().scaleX(yes?1.045f:1).scaleY(yes?1.045f:1).setDuration(180).start();label.setAlpha(yes?1:0);}
    }
    class Holder extends RecyclerView.ViewHolder{Tile tile;Holder(Tile t){super(t);tile=t;}}
    class AppAdapter extends RecyclerView.Adapter<Holder>{
        public Holder onCreateViewHolder(ViewGroup p,int type){Tile t=new Tile();t.setLayoutParams(new RecyclerView.LayoutParams(u(216),u(134)));return new Holder(t);}
        public void onBindViewHolder(Holder h,int pos){h.tile.bind(apps.get(pos));h.tile.focus(zone==2&&pos==gridIndex);}
        public int getItemCount(){return apps.size();}
    }
    void refresh(boolean animate){
        saveFocus();float ty=zone==2?-360:0;
        grid.setVisibility(zone==2?View.VISIBLE:View.INVISIBLE);
        moving.animate().cancel();
        if(animate&&moving.getTranslationY()!=u(ty)){
            moving.animate().translationY(u(ty)).setDuration(240).setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(()->refresh(false)).start();
        }else moving.setTranslationY(u(ty));
        hero.setText(dock.get(dockIndex).name);glow.setColor(dock.get(dockIndex).color);glow.setAlpha(zone==2?.15f:1);glow.invalidate();
        for(int i=0;i<4;i++)dockViews[i].focus(zone==1&&i==dockIndex);
        if(previous instanceof Tile)((Tile)previous).focus(false);
        if(zone==2){
            layout.scrollToPositionWithOffset((gridIndex/4)*4,0);
            grid.post(()->{View v=layout.findViewByPosition(gridIndex);if(v instanceof Tile){((Tile)v).focus(true);previous=v;moveHighlight(((Tile)v).artwork,animate);} });
        }else{View v=zone==0?pills[topIndex]:dockViews[dockIndex].artwork;previous=null;moveHighlight(v,animate);}
    }
    void moveHighlight(View v,boolean animate){
        if(v==null)return;
        float x=v.getLeft(),y=v.getTop();
        ViewParent parent=v.getParent();
        while(parent instanceof View && parent!=root){View pv=(View)parent;x+=pv.getLeft()+pv.getTranslationX()-pv.getScrollX();y+=pv.getTop()+pv.getTranslationY()-pv.getScrollY();parent=pv.getParent();}
        float scale=v.getParent() instanceof Tile?1.045f:1;
        float dx=v.getWidth()*(scale-1)/2,dy=v.getHeight()*(scale-1)/2;
        RectF r=new RectF(x-dx-u(5),y-dy-u(5),x+v.getWidth()+dx+u(5),y+v.getHeight()+dy+u(5));
        highlight.move(r,animate);
        root.setContentDescription(v.getParent() instanceof Tile?((Tile)v.getParent()).getContentDescription():v.getContentDescription());
    }
    @Override public boolean dispatchKeyEvent(KeyEvent e){
        int k=e.getKeyCode();boolean nav=k==19||k==20||k==21||k==22||k==23||k==66||k==4;
        if(!nav)return super.dispatchKeyEvent(e);if(e.getAction()!=KeyEvent.ACTION_DOWN)return true;
        if(popup!=null){if(k==4){closeInputs();return true;}if(k==19)inputIndex=Math.max(0,inputIndex-1);if(k==20)inputIndex=Math.min(inputs.size()-1,inputIndex+1);if(k==23||k==66){switchInput();return true;}if(!inputRows.isEmpty())moveHighlight(inputRows.get(inputIndex),true);return true;}
        if(k==4){zone=1;refresh(true);return true;}
        if(k==23||k==66){if(zone==0){if(topIndex==0)showInputs();else launch(new Intent(topIndex==1?Settings.ACTION_WIFI_SETTINGS:Settings.ACTION_SETTINGS));}else open(zone==1?dock.get(dockIndex):apps.get(gridIndex));return true;}
        if(zone==0){if(k==21)topIndex=Math.max(0,topIndex-1);if(k==22)topIndex=Math.min(2,topIndex+1);if(k==20)zone=1;}
        else if(zone==1){if(k==21)dockIndex=Math.max(0,dockIndex-1);if(k==22)dockIndex=Math.min(3,dockIndex+1);if(k==19){zone=0;topIndex=Math.min(dockIndex,2);}if(k==20&&!apps.isEmpty()){zone=2;gridIndex=Math.min(dockIndex,apps.size()-1);}}
        else{int col=gridIndex%4;if(k==21&&col>0)gridIndex--;if(k==22&&col<3&&gridIndex+1<apps.size())gridIndex++;if(k==19){if(gridIndex<4){zone=1;dockIndex=col;}else gridIndex-=4;}if(k==20&&gridIndex+4<apps.size())gridIndex+=4;}
        refresh(true);return true;
    }
    void open(App a){
        if(a.id.equals("blank"))return;
        if(a.id.equals("frame")){launch(new Intent(this,FrameActivity.class));return;}
        Intent i=getPackageManager().getLeanbackLaunchIntentForPackage(a.id);if(i==null)i=getPackageManager().getLaunchIntentForPackage(a.id);
        if(i==null)i=new Intent(Intent.ACTION_VIEW,Uri.parse("market://details?id="+a.id));launch(i);
    }
    void launch(Intent i){try{startActivity(i);}catch(Exception ex){Toast.makeText(this,"This action is unavailable on this TV",Toast.LENGTH_LONG).show();android.util.Log.e("QuietHome","Launch failed",ex);}}
    void showInputs(){
        TvInputManager manager=(TvInputManager)getSystemService(TV_INPUT_SERVICE);inputs.clear();inputRows.clear();
        boolean tuner=false;
        for(TvInputInfo i:manager.getTvInputList()){
            if(i.getParentId()!=null)continue;
            if(i.getType()==TvInputInfo.TYPE_TUNER){if(tuner)continue;tuner=true;}
            inputs.add(i);
        }
        inputs.sort((a,b)->{if(a.getType()==TvInputInfo.TYPE_TUNER)return 1;if(b.getType()==TvInputInfo.TYPE_TUNER)return -1;return a.getId().compareTo(b.getId());});
        if(inputs.isEmpty()){Toast.makeText(this,"No TV inputs found",Toast.LENGTH_LONG).show();return;}
        popup=new FrameLayout(this);popup.setBackground(glass(0xfa24262b,18));put(root,popup,516,88,256,inputs.size()*42+16);highlight.bringToFront();
        for(int n=0;n<inputs.size();n++){TvInputInfo i=inputs.get(n);String label=i.getType()==TvInputInfo.TYPE_TUNER?"Live TV":i.loadLabel(this).toString();if(i.getType()==TvInputInfo.TYPE_COMPOSITE)label="AV";TextView t=text(label,16,0xfff1f1f5,false);t.setPadding(u(14),0,0,0);t.setContentDescription(label);put(popup,t,10,8+n*42,236,38);inputRows.add(t);}
        inputIndex=0;popup.post(()->moveHighlight(inputRows.get(0),true));
    }
    void closeInputs(){root.removeView(popup);popup=null;refresh(true);}
    void switchInput(){TvInputInfo i=inputs.get(inputIndex);Uri uri=i.isPassthroughInput()?TvContract.buildChannelUriForPassthroughInput(i.getId()):TvContract.buildChannelsUriForInput(i.getId());closeInputs();launch(new Intent(Intent.ACTION_VIEW,uri));}
    class Glow extends View {
        int color;Paint p=new Paint(3);Glow(){super(MainActivity.this);setColor(0xff993344);}
        void setColor(int next){if(color==next)return;color=next;int transparent=color&0xffffff;int visible=(color&0xffffff)|0x3a000000;p.setShader(new RadialGradient(u(290),u(390),u(300),new int[]{visible,transparent},null,Shader.TileMode.CLAMP));invalidate();}
        protected void onDraw(Canvas c){c.drawRect(0,0,getWidth(),getHeight(),p);}
    }
    class Highlight extends View {
        RectF rect=new RectF();Paint p=new Paint(3);ValueAnimator animator;
        final LinearGradient fill=new LinearGradient(0,0,0,1,new int[]{0x33ffffff,0x08ffffff},null,Shader.TileMode.CLAMP);
        final Matrix shaderMatrix=new Matrix();
        Highlight(){super(MainActivity.this);setFocusable(false);}
        void move(RectF target,boolean animate){if(animator!=null)animator.cancel();if(!animate||rect.isEmpty()){rect.set(target);invalidate();return;}RectF from=new RectF(rect);animator=ValueAnimator.ofFloat(0,1);animator.setDuration(290);animator.setInterpolator(new OvershootInterpolator(.7f));animator.addUpdateListener(a->{float f=(float)a.getAnimatedValue();rect.set(from.left+(target.left-from.left)*f,from.top+(target.top-from.top)*f,from.right+(target.right-from.right)*f,from.bottom+(target.bottom-from.bottom)*f);invalidate();});animator.start();}
        protected void onDraw(Canvas c){p.setStyle(Paint.Style.FILL);p.setColor(Color.WHITE);shaderMatrix.setScale(1,Math.max(1,rect.height()));shaderMatrix.postTranslate(0,rect.top);fill.setLocalMatrix(shaderMatrix);p.setShader(fill);c.drawRoundRect(rect,u(17),u(17),p);p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(u(1));p.setColor(0x77ffffff);c.drawRoundRect(rect,u(17),u(17),p);}
    }
}
