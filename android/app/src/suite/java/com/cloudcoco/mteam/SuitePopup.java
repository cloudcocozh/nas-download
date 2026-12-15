package com.cloudcoco.mteam;
import android.content.Context;
import android.view.*;
import android.widget.PopupMenu;

/** Existing menu model, presented in the same app-owned choice sheet. */
public final class SuitePopup extends PopupMenu {
  private final Context context;private final View anchor;
  private OnMenuItemClickListener selected;private OnDismissListener dismissed;
  public SuitePopup(Context c,View v){super(c,v);context=c;anchor=v;}
  @Override public void setOnMenuItemClickListener(OnMenuItemClickListener listener){selected=listener;}
  @Override public void setOnDismissListener(OnDismissListener listener){dismissed=listener;}
  @Override public void show(){
    Menu menu=getMenu();java.util.ArrayList<MenuItem> visible=new java.util.ArrayList<>();for(int i=0;i<menu.size();i++)if(menu.getItem(i).isVisible())visible.add(menu.getItem(i));
    CharSequence[] labels=new CharSequence[visible.size()];for(int i=0;i<labels.length;i++){MenuItem item=visible.get(i);labels[i]=(item.isChecked()?"✓  ":"")+item.getTitle();}
    CharSequence title=anchor.getContentDescription();if(title==null&&anchor instanceof android.widget.TextView)title=((android.widget.TextView)anchor).getText();
    new SuiteDialog.Builder(context).setTitle(title==null?"选择选项":title).setItems(labels,(d,i)->{MenuItem item=visible.get(i);if(item.isEnabled()){if(selected!=null)selected.onMenuItemClick(item);else menu.performIdentifierAction(item.getItemId(),0);}}).setNegativeButton("关闭",null).setOnDismissListener(d->{if(dismissed!=null)dismissed.onDismiss(this);}).show();
  }
}
