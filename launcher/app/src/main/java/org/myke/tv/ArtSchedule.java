package org.myke.tv;

import android.content.*;
import org.json.JSONObject;
import java.io.PrintWriter;
import java.time.*;
import java.time.format.DateTimeFormatter;

/** Receives Android clock events only while artwork is visible; no polling or alarms. */
final class ArtSchedule {
    interface Output { void set(float brightness); }
    private final Context context;
    private final Output output;
    private final SolarSchedule schedule;
    private boolean active;
    private float applied;
    private final BroadcastReceiver clock=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent intent){update();}
    };
    ArtSchedule(Context context,JSONObject config,Output output){
        this.context=context;this.output=output;
        schedule=new SolarSchedule(config.optDouble("latitude",37.95),config.optDouble("longitude",-122.55),
            config.optString("timezone","America/Los_Angeles"),(float)config.optDouble("dayBrightness",.12),
            (float)config.optDouble("nightBrightness",.04),30);
    }
    void start(){
        if(active)return;
        IntentFilter filter=new IntentFilter(Intent.ACTION_TIME_TICK);
        filter.addAction(Intent.ACTION_TIME_CHANGED);filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        context.registerReceiver(clock,filter);active=true;update();
    }
    private void update(){applied=schedule.brightness(System.currentTimeMillis());output.set(applied);}
    void stop(){if(active){context.unregisterReceiver(clock);active=false;}}
    String times(){
        long[] times=schedule.sunTimes(LocalDate.now(schedule.zone));
        DateTimeFormatter format=DateTimeFormatter.ofPattern("h:mm a").withZone(schedule.zone);
        return "Sunrise "+format.format(Instant.ofEpochMilli(times[0]))+" · Sunset "+format.format(Instant.ofEpochMilli(times[1]));
    }
    void dump(PrintWriter out){out.println("ArtSchedule active="+active+" location="+schedule.latitude+","+schedule.longitude+" timezone="+schedule.zone+" "+times()+" day="+schedule.day+" night="+schedule.night+" applied="+applied);}
}
