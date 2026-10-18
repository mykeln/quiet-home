package org.myke.tv;

import android.app.*;
import android.content.*;
import android.os.*;

/** Receives screen events; never polls, holds a wake lock, or draws an overlay. */
public class ArtWakeService extends Service {
    private final Handler handler=new Handler();
    private final Runnable showArt=()->{
        PowerManager power=(PowerManager)getSystemService(POWER_SERVICE);
        if(power.isInteractive())startActivity(new Intent(this,MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP));
    };
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            handler.removeCallbacks(showArt);
            if(Intent.ACTION_SCREEN_ON.equals(intent.getAction()))handler.postDelayed(showArt,1500);
        }
    };
    @Override public void onCreate(){
        super.onCreate();
        NotificationManager manager=getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel("art_wake","Artwork on wake",NotificationManager.IMPORTANCE_MIN));
        startForeground(1,new Notification.Builder(this,"art_wake")
            .setSmallIcon(android.R.drawable.ic_menu_gallery).setContentTitle("Quiet Home")
            .setContentText("Show artwork when the TV wakes").setOngoing(true).build());
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_ON);filter.addAction(Intent.ACTION_SCREEN_OFF);
        registerReceiver(screen,filter);
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){return START_STICKY;}
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onDestroy(){handler.removeCallbacksAndMessages(null);unregisterReceiver(screen);super.onDestroy();}
}
