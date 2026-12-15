package com.cloudcoco.mteam;
import android.app.Activity;

final class DisplayModePicker {
  private DisplayModePicker(){}
  static void show(Activity host,Runnable changed){
    String[] keys={"xl","grid","list"},names={"超大图","大图","列表"};
    String current=SuiteTheme.layout(host);String[] choices=new String[3];
    for(int i=0;i<3;i++)choices[i]=names[i]+(keys[i].equals(current)?"  ✓":"");
    new SuiteDialog.Builder(host).setTitle("展示方式").setItems(choices,(d,i)->{
      SuiteTheme.setLayout(host,keys[i]);MteamViewPreferences250.layout(host,keys[i]);changed.run();
    }).setNegativeButton("取消",null).show();
  }
}
