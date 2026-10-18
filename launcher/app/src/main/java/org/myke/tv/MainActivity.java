package org.myke.tv;

import android.content.Context;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Keep the HOME component stable across upgrades. Home now means artwork. */
public class MainActivity extends FrameActivity {
    public static JSONObject readConfig(Context context) {
        try (InputStream in=context.getAssets().open("config.json");
             ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] buffer=new byte[4096]; int n;
            while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
            return new JSONObject(out.toString("UTF-8"));
        } catch(Exception e) { return new JSONObject(); }
    }
}
