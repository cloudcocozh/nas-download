package com.cloudcoco.mteam;

import android.app.Activity;
import android.content.Intent;

/** All destinations are internal to this APK; reordering keeps module state alive. */
public final class SuiteNavigation {
  public static final String DEFAULT_ORIGIN = "";
  static final String DESTINATION = "suite_destination";

  private SuiteNavigation() {}

  public static void home(Activity from) { open(from, SuiteActivity.class, null); }
  public static void downloads(Activity from) { open(from, MainActivity.class, "downloads"); }
  public static void downloads(Activity from,String id) {
    if(!NotificationRules.validId(id))return;
    from.startActivity(new Intent(from,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra(DESTINATION,"downloads").putExtra("existing_downloader_id",id));
  }
  public static void mteam(Activity from) { open(from, PtActivity.class, null); }
  public static void ptSite(Activity from,String site){from.startActivity(new Intent(from,PtActivity.class).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("site",site));}
  public static void settings(Activity from) { open(from, SettingsActivity.class, null); }
  public static void search(Activity from) { open(from, com.nastool.mobile.MainActivity.class, null); }
  public static void ssh(Activity from) { open(from, com.cloudcoco.nasssh.MainActivity.class, null); }
  public static void nasBrowser(Activity from) {
    from.startActivity(new Intent(from,NasBrowserActivity.class));
  }

  public static void modules(Activity a) {
    new com.cloudcoco.mteam.SuiteDialog.Builder(a).setTitle("切换模块").setItems(new String[]{"主界面","PT","NAS 搜索","SSH 终端","下载管理","设置"},(d,i)->{switch(i){case 0:home(a);break;case 1:mteam(a);break;case 2:search(a);break;case 3:ssh(a);break;case 4:downloads(a);break;default:settings(a);}}).setNegativeButton("取消",null).show();
  }
  private static void open(Activity from, Class<?> activity, String destination) {
    Intent intent = new Intent(from, activity);
    intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    if (destination != null) intent.putExtra(DESTINATION, destination);
    from.startActivity(intent);
  }
}
