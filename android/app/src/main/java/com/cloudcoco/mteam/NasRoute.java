package com.cloudcoco.mteam;

import android.app.Activity;
import android.content.Context;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;

/** The public app never probes another person's network or overrides DNS. */
final class NasRoute {
  static void init(Context c) {}
  static String pathLabel(HttpUrl u) {return "HTTPS 已连接";}
  static String report(){return "系统 DNS · HTTPS 证书校验已开启";}
  static void show(Activity a){
    new SuiteDialog.Builder(a).setTitle("连接线路").setMessage(report()+"\n使用你填写的地址。请在系统网络设置中配置局域网或 VPN。").setPositiveButton("关闭",null).show();
  }
  static OkHttpClient client(OkHttpClient base,HttpUrl origin){
    return base.newBuilder().addInterceptor(chain->{
      if("unconfigured.invalid".equals(chain.request().url().host()))throw new java.io.IOException("请先设置服务地址");
      return chain.proceed(chain.request());
    }).build();
  }
}
