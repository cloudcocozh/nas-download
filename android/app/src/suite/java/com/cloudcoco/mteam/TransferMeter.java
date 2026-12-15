package com.cloudcoco.mteam;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import static com.cloudcoco.mteam.Studio.*;

/** Actual speed samples from the current downloader. No invented history or extra polling. */
final class TransferMeter extends LinearLayout {
  private final TextView[] numbers=new TextView[2];
  private final Trace[] traces=new Trace[2];
  private long last;
  TransferMeter(Context c){
    super(c);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
    boolean dark=SuiteTheme.get(c).dark;
    GradientDrawable panel=new GradientDrawable(GradientDrawable.Orientation.TL_BR,
        dark?new int[]{0xff142e54,0xff213450}:new int[]{0xffe1eeff,0xffd5e6ff});
    panel.setCornerRadius(d(c,21));setBackground(ripple(c,panel,21));
    setPadding(0,d(c,15),0,d(c,12));setFocusable(true);
    int color=SuiteTheme.get(c).ink;
    for(int i=0;i<2;i++){
      if(i==1){View line=new View(c);line.setBackgroundColor(dark?0xff425570:0xffbfd1e8);addView(line,new LayoutParams(d(c,1),d(c,79)));}
      LinearLayout cell=col(c);cell.setPadding(d(c,15),0,d(c,15),0);
      TextView title=label(c,i==0?"  下载速度":"  上传速度",13,color,false);
      int tone=i==0?(dark?0xff84b2ff:0xff1166ff):(dark?0xff40dfc7:0xff008c73);
      LinearLayout head=row(c);head.addView(new ReferenceUi.Glyph(c,i==0?"rx":"tx",tone),new LayoutParams(d(c,19),d(c,19)));head.addView(title);
      cell.addView(head);
      numbers[i]=label(c,"—",31,color,true);numbers[i].setGravity(Gravity.CENTER_VERTICAL);numbers[i].setLetterSpacing(-.022f);
      cell.addView(numbers[i],new LayoutParams(-1,d(c,45)));
      traces[i]=new Trace(c,tone);cell.addView(traces[i],new LayoutParams(-1,d(c,29)));
      addView(cell,new LayoutParams(0,-2,1));
    }
  }
  void sample(double down,double up,long time){
    if(time<=last)return;
    for(int i=0;i<2;i++){
      double v=i==0?down:up;
      speedLabel(numbers[i],v,33,13);traces[i].add((float)v,time);
    }
    last=time;setContentDescription("下载速度 "+numbers[0].getText()+"，上传速度 "+numbers[1].getText()+"，查看传输详情");
  }
  private static final class Trace extends View {
    final float[] values=new float[40];final long[] times=new long[40];int n;final int tint;
    final Paint paint=new Paint(3);final Path path=new Path();
    Trace(Context c,int tint){super(c);this.tint=tint;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void add(float value,long now){
      if(!Float.isFinite(value)||value<0)return;
      int k=0;
      for(int i=0;i<n;i++)if(now-times[i]<=60000&&now-times[i]>=450){times[k]=times[i];values[k++]=values[i];}
      if(k==values.length){System.arraycopy(times,1,times,0,--k);System.arraycopy(values,1,values,0,k);}
      times[k]=now;values[k]=value;n=k+1;invalidate();
    }
    protected void onDraw(Canvas c){
      if(n<1)return;
      float w=getWidth(),h=getHeight(),r=d(getContext(),2),peak=1;
      for(int i=0;i<n;i++)peak=Math.max(peak,values[i]);
      float x0=0,y0=0,first=0;path.reset();
      for(int i=0;i<n;i++){
        float x=w-r-(w-2*r)*(times[n-1]-times[i])/60000f,y=h-r-(h-3*r)*values[i]/peak;
        if(i==0){path.moveTo(x,y);first=x;}
        else path.cubicTo((x+x0)/2,y0,(x+x0)/2,y,x,y);
        x0=x;y0=y;
      }
      paint.setColor(tint);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(r*.8f);c.drawPath(path,paint);
      paint.setStyle(Paint.Style.FILL);c.drawCircle(x0,y0,r,paint);
      path.lineTo(x0,h);path.lineTo(first,h);path.close();
      paint.setShader(new LinearGradient(0,0,0,h,(tint&0xffffff)|0x99000000,tint&0xffffff,Shader.TileMode.CLAMP));c.drawPath(path,paint);paint.setShader(null);
    }
  }
}
