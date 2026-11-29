package org.myke.tv;

import android.content.*;
import android.os.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** Persistent no-repeat rotation over the 4K stills stored on the TV, with one timer and no network work. */
final class ArtRotation {
    interface Output { void show(VideoPlaneArt.Source art,String caption); }
    static final long INTERVAL=10*60*1000L;
    private final Context context;
    private final JSONArray entries;
    private final List<String> ids=new ArrayList<>();
    private final SharedPreferences saved;
    private final Output output;
    private final File stills;
    private final ShuffleHistory history;
    private final ViewingTrail trail;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Random random=new Random();
    private boolean active,loaded,loading;
    private int current=-1,generation;
    private long changed;
    private String status="Starting";
    private final Runnable advance=this::next;
    ArtRotation(Context context,JSONObject config,Output output){
        this.context=context;this.output=output;stills=stillsDirectory(context);
        JSONArray catalog;
        try(InputStream in=context.getAssets().open("art/catalog.json")){
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;
            while((n=in.read(b))!=-1)bytes.write(b,0,n);
            catalog=new JSONArray(bytes.toString(StandardCharsets.UTF_8.name()));
        }catch(Exception e){catalog=new JSONArray();android.util.Log.e("QuietHome","Catalog unavailable",e);}
        entries=catalog;
        for(int i=0;i<entries.length();i++)ids.add(entries.optJSONObject(i).optString("id"));
        saved=context.getSharedPreferences("art_rotation",0);
        current=ids.indexOf(saved.getString("currentId",""));changed=saved.getLong("changed",0);
        history=new ShuffleHistory(saved.getStringSet("seen",Collections.emptySet()));
        history.seen.retainAll(ids);
        List<String> visited=new ArrayList<>();
        try{JSONArray list=new JSONArray(saved.getString("trail","[]"));for(int i=0;i<list.length();i++)visited.add(list.getString(i));}catch(Exception ignored){}
        ViewingTrail restored=new ViewingTrail(visited,saved.getInt("trailPosition",visited.size()-1));
        String currentId=current<0?"":ids.get(current);
        if(!restored.current().equals(currentId)||!ids.containsAll(visited)){
            visited.clear();if(!currentId.isEmpty())visited.add(currentId);
            restored=new ViewingTrail(visited,visited.size()-1);
        }
        trail=restored;
    }
    void start(){
        if(active)return;active=true;
        long now=System.currentTimeMillis();if(changed>now){changed=now;saved.edit().putLong("changed",changed).apply();}
        if(!loaded)load(true,-1);else if(now-changed>=INTERVAL)next();else schedule();
    }
    void stop(){active=false;loading=false;generation++;handler.removeCallbacks(advance);}
    void destroy(){stop();worker.shutdownNow();}
    void next(){if(active&&!loading){handler.removeCallbacks(advance);load(false,trail.next());}}
    void previous(){if(active&&!loading&&trail.previous()>=0){handler.removeCallbacks(advance);load(false,trail.previous());}}
    private void schedule(){
        handler.removeCallbacks(advance);
        if(active&&entries.length()>1)handler.postDelayed(advance,Math.max(1,INTERVAL-(System.currentTimeMillis()-changed)));
    }
    private void load(boolean resume,int trailTarget){
        if(!active)return;
        final int request=++generation;
        final String previous=current<0?"":ids.get(current);
        final ShuffleHistory selection=new ShuffleHistory(history.seen);
        final boolean restore=resume&&current>=0;
        final int restoreIndex=current;
        status="Loading";loading=true;
        worker.execute(()->{
            VideoPlaneArt.Source result=null;int chosen=-1;Set<String> failed=new HashSet<>();
            for(int attempt=0;attempt<3;attempt++){
                int index=trailTarget>=0?ids.indexOf(trail.items.get(trailTarget)):restore&&attempt==0?restoreIndex:selection.choose(ids,previous,failed,random);
                if(trailTarget>=0&&attempt>0)break;
                if(index<0)break;
                File still=new File(stills,ids.get(index)+".mp4");
                if(still.isFile()){result=VideoPlaneArt.file(still);chosen=index;break;}
                failed.add(ids.get(index));android.util.Log.w("QuietHome","4K still missing "+still);
            }
            // Always show the bundled art if first-run network access fails.
            if(result==null&&resume)result=fallback(context);
            final VideoPlaneArt.Source art=result;final int index=chosen;
            handler.post(()->{
                if(!active||request!=generation)return;
                loading=false;
                if(art==null){status="Keeping artwork; 4K stills missing";handler.postDelayed(advance,INTERVAL);return;}
                loaded=true;
                if(index>=0){
                    boolean same=index==current;
                    current=index;
                    if(!resume||!same||changed==0)changed=System.currentTimeMillis();
                    if(trailTarget>=0)trail.move(trailTarget);
                    else if(!resume||!same||trail.position<0){
                        trail.append(ids.get(index));
                        history.displayed(ids.get(index),ids);
                    }else if(!history.seen.contains(ids.get(index)))history.displayed(ids.get(index),ids);
                    saved.edit().putString("currentId",ids.get(index)).putLong("changed",changed).putStringSet("seen",new HashSet<>(history.seen)).putString("trail",new JSONArray(trail.items).toString()).putInt("trailPosition",trail.position).apply();
                    output.show(art,entries.optJSONObject(index).optString("caption"));status="Ready";
                    schedule();
                }else{
                    output.show(art,"Claude Monet · Water Lilies, 1906");status="Bundled fallback";handler.postDelayed(advance,INTERVAL);
                }
            });
        });
    }
    static File stillsDirectory(Context context){return new File(context.getExternalFilesDir(null),"art-4k");}
    static VideoPlaneArt.Source fallback(Context context){
        try{return VideoPlaneArt.asset(context.getAssets().openFd("art/fallback-4k.mp4"));}
        catch(IOException e){android.util.Log.e("QuietHome","Bundled 4K fallback missing",e);return null;}
    }
    String description(){return (current<0?"Water Lilies":entries.optJSONObject(current).optString("title"))+"\n"+history.seen.size()+" of "+entries.length()+" paintings shown";}
    void dump(PrintWriter out){out.println("ArtRotation active="+active+" count="+entries.length()+" stills="+(stills.list()==null?0:stills.list().length)+" current="+(current<0?"fallback":ids.get(current))+" seen="+history.seen.size()+" changed="+changed+" next="+(changed+INTERVAL)+" trail="+trail.position+"/"+trail.items.size()+" status="+status);}
}
