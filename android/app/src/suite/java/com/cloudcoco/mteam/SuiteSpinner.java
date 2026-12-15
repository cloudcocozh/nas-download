package com.cloudcoco.mteam;
import android.content.Context;
import android.widget.*;

/** Spinner selection semantics with an app-owned choice dialog. */
public final class SuiteSpinner extends Spinner {
  public SuiteSpinner(Context context){super(context);}
  @Override public boolean performClick(){
    SpinnerAdapter adapter=getAdapter();if(adapter==null)return false;
    CharSequence[] labels=new CharSequence[adapter.getCount()];for(int i=0;i<labels.length;i++)labels[i]=(i==getSelectedItemPosition()?"✓  ":"")+String.valueOf(adapter.getItem(i));
    new SuiteDialog.Builder(getContext()).setTitle(getPrompt()==null?"选择选项":getPrompt()).setItems(labels,(d,i)->setSelection(i)).setNegativeButton("取消",null).show();return true;
  }
}
