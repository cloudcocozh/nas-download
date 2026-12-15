package com.cloudcoco.nasssh;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import org.json.JSONObject;

/** Public connection defaults only. Authentication is always configured by the user. */
public final class SshDefaults {
  private SshDefaults() {}

  public static JSONObject profile(Context context) throws Exception {
    JSONObject cfg;
    try (InputStream in=context.getAssets().open("ssh-defaults.json")) {
      ByteArrayOutputStream bytes=new ByteArrayOutputStream();
      byte[] buffer=new byte[4096];
      int n;
      while((n=in.read(buffer))!=-1)bytes.write(buffer,0,n);
      cfg=new JSONObject(bytes.toString("UTF-8"));
    }
    if(cfg.optString("host").isEmpty())return null;
    JSONObject profile=new JSONObject();
    profile.put("name","我的 NAS");
    profile.put("host",cfg.getString("host"));
    profile.put("port",cfg.getInt("port"));
    profile.put("user",cfg.getString("user"));
    profile.put("tls",cfg.optBoolean("tls",true));
    profile.put("wsPath",cfg.optString("wsPath"));
    profile.put("auth","password");
    profile.put("remember",false);
    return profile;
  }
}
