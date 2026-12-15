package com.cloudcoco.mteam;

import android.content.Context;
import org.json.JSONObject;

/** Uses the already-authorized encrypted session. Never signs in or stores a password. */
final class SavedConnection {
  static ApiClient create(Context context)throws Exception {
    SessionStore store=new SessionStore(context.getApplicationContext());
    String saved=store.load();
    if(saved.isEmpty())throw new ApiClient.Failure(401,"登录 NAS 后可查看实时概览");
    JSONObject session=new JSONObject(saved);
    return new ApiClient(store,session.getString("origin"));
  }
}
