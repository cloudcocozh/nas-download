package com.cloudcoco.mteam;

import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.net.URLEncoder;
import java.util.*;
import org.json.*;

/** Native board and topic navigation; only the post body uses the isolated local rich renderer. */
final class ForumBrowser extends LinearLayout {
  private final MainActivity host;
  private final String origin;
  private final ArrayDeque<View> back = new ArrayDeque<>();
  private int epoch;
  private boolean disposed;
  private RichContentView document;
  private final android.content.SharedPreferences reading;
  private String activeDocumentKey="";

  ForumBrowser(MainActivity activity, String nasOrigin) {
    super(activity); host = activity; origin = nasOrigin; setOrientation(VERTICAL);
    reading=activity.getSharedPreferences("forum_reading_250_"+Integer.toHexString(nasOrigin.hashCode()),0);
  }
  void refreshAppearance(SuiteTheme.Palette old, SuiteTheme.Palette next) {
    MteamAppearance.refresh(this, old, next);
    for (View page : back) MteamAppearance.refresh(page, old, next);
    retintCards(this,next);for(View page:back)retintCards(page,next);
  }
  private void retintCards(View view,SuiteTheme.Palette p){if(view.getTag()!=null&&(view.getTag().toString().startsWith("forum-board-")||view.getTag().toString().startsWith("forum-topic-"))){view.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf((p.accent&0xffffff)|0x16000000),SuiteTheme.shape(host,p.surface,13),SuiteTheme.shape(host,0xffffffff,13)));}if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++)retintCards(((ViewGroup)view).getChildAt(i),p);}
  private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
  private LinearLayout col() { LinearLayout v = new LinearLayout(host); v.setOrientation(VERTICAL); return v; }
  private LinearLayout row() { LinearLayout v = new LinearLayout(host); v.setGravity(Gravity.CENTER_VERTICAL); return v; }
  private TextView text(String value, int size) {
    TextView v = new TextView(host); v.setText(value); v.setTextColor(SuiteTheme.get(host).ink); v.setTextSize(size);
    v.setIncludeFontPadding(false);v.setPadding(0,dp(5),0,dp(5));return v;
  }
  private TextView muted(String value,int size){TextView v=text(value,size);v.setTextColor(SuiteTheme.get(host).muted);return v;}
  private Button button(String title, Runnable action) {
    Button b=new Button(host);b.setText(title);ActionButtons.flat(b);b.setLayoutParams(new LayoutParams(-1,ActionButtons.height(host,1)));b.setOnClickListener(v->action.run());return b;
  }

  private LinearLayout toolbar(String title,String backLabel,Runnable goBack){
    LinearLayout bar=row();bar.setPadding(0,dp(4),0,dp(4));
    if(goBack!=null){View backButton=SuiteTheme.icon(host,5,backLabel,goBack);bar.addView(backButton,new LayoutParams(dp(48),dp(48)));}
    TextView name=text(title,17);name.setTypeface(null,Typeface.BOLD);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);bar.addView(name,new LayoutParams(0,-2,1));return bar;
  }
  private LinearLayout card(){LinearLayout v=col();v.setPadding(dp(12),dp(10),dp(12),dp(10));v.setBackground(SuiteTheme.shape(host,SuiteTheme.get(host).surface,13));LayoutParams lp=new LayoutParams(-1,-2);lp.bottomMargin=dp(9);v.setLayoutParams(lp);return v;}
  private void clickable(View card,boolean enabled,Runnable action){
    card.setEnabled(enabled);card.setFocusable(enabled);card.setClickable(enabled);card.setOnClickListener(enabled?v->action.run():null);
    if(enabled)card.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x163c618a),SuiteTheme.shape(host,SuiteTheme.get(host).surface,13),SuiteTheme.shape(host,0xffffffff,13)));
  }
  private View boardCard(JSONObject f){
    boolean allowed=f.optBoolean("can_browse",true);String name=f.optString("name");
    LinearLayout card=card();card.setTag("forum-board-"+f.optString("id"));LinearLayout top=row();
    FrameLayout icon=new FrameLayout(host);icon.setBackground(ReferenceUi.shape(host,SuiteTheme.get(host).surface2,10));icon.addView(new ReferenceUi.Glyph(host,"forum",SuiteTheme.get(host).accent),new FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER));top.addView(icon,new LayoutParams(dp(40),dp(40)));
    LinearLayout title=col();title.setPadding(dp(11),0,dp(8),0);TextView label=text(name,15);label.setTypeface(null,Typeface.BOLD);title.addView(label);top.addView(title,new LayoutParams(0,-2,1));if(allowed)top.addView(new ReferenceUi.Glyph(host,"chevron",SuiteTheme.get(host).muted),new LayoutParams(dp(16),dp(20)));else top.addView(muted("锁定",11));card.addView(top);
    String description=f.optString("description");if(!description.isEmpty()){TextView note=muted(description,12);note.setMaxLines(2);note.setEllipsize(android.text.TextUtils.TruncateAt.END);note.setPadding(0,dp(10),0,dp(6));card.addView(note);}
    LinearLayout counts=row();counts.addView(muted("主题 "+f.optString("topics","0"),11),new LayoutParams(0,-2,1));counts.addView(muted("回复 "+f.optString("posts","0"),11));card.addView(counts);
    if(!allowed)card.addView(muted("当前账号无浏览权限",11));clickable(card,allowed,()->openForum(f.optString("id"),name));return card;
  }
  private TextView badge(String label){TextView v=text(label,10);v.setTextColor(SuiteTheme.get(host).accent);v.setPadding(dp(6),dp(3),dp(6),dp(3));v.setBackground(SuiteTheme.shape(host,SuiteTheme.get(host).surface2,4));return v;}
  private View topicCard(JSONObject t){
    LinearLayout card=card();card.setTag("forum-topic-"+t.optString("id"));
    if(t.optBoolean("sticky")||t.optBoolean("locked")){LinearLayout flags=row();if(t.optBoolean("sticky"))flags.addView(badge("置顶"));if(t.optBoolean("locked")){LayoutParams lp=new LayoutParams(-2,-2);lp.leftMargin=t.optBoolean("sticky")?dp(6):0;flags.addView(badge("锁定"),lp);}card.addView(flags);}
    TextView title=text(t.optString("title"),15);title.setTypeface(null,Typeface.BOLD);title.setLineSpacing(dp(2),1);title.setPadding(0,dp(8),0,dp(8));card.addView(title);
    LinearLayout metadata=row();TextView author=muted(t.optString("author"),11);author.setSingleLine();author.setEllipsize(android.text.TextUtils.TruncateAt.END);metadata.addView(author,new LayoutParams(0,-2,1));metadata.addView(muted(t.optString("updated",t.optString("created")),10));card.addView(metadata);
    card.addView(muted("回复 "+t.optString("replies","0")+"    浏览 "+t.optString("views","0"),11));clickable(card,true,()->openTopic(t.optString("id"),t.optString("title")));return card;
  }
  private ScrollView scroll(LinearLayout target, LinearLayout body) {
    ScrollView s = new ScrollView(host);s.setClipToPadding(false);s.setPadding(0,dp(5),0,dp(3)); s.addView(body); target.addView(s, new LayoutParams(-1, 0, 1)); return s;
  }
  private void show(View page, boolean push) {
    epoch++;
    if (push && getChildCount() > 0) back.push(getChildAt(0));
    UiMotion.swap(this,()->{removeAllViews(); addView(page, new LayoutParams(-1, -1));},push?1:-1);
  }
  boolean back() {
    if (back.isEmpty()) return false;
    clearDocument(); show(back.pop(), false); return true;
  }
  void dispose() { disposed = true; epoch++; clearDocument(); back.clear(); }
  private void clearDocument() {
    if (document != null) {
      if(!activeDocumentKey.isEmpty())reading.edit().putInt(activeDocumentKey,document.getScrollY()).apply();
      if (document.getParent() instanceof ViewGroup) ((ViewGroup) document.getParent()).removeView(document);
      document.destroy(); document = null;
    }
  }
  private String enc(String v) { try { return URLEncoder.encode(v, "UTF-8"); } catch (Exception e) { return ""; } }

  void loadForums() {
    LinearLayout page = col(), boards = col();
    TextView status = text("正在读取论坛版块…", 14);
    LinearLayout bar=toolbar("论坛版块",null,null);bar.addView(ReferenceUi.action(host,"refresh","刷新版块",this::loadForums),new LayoutParams(dp(44),dp(44)));page.addView(bar);
    status.setTextColor(SuiteTheme.get(host).muted);status.setTextSize(11);page.addView(status);scroll(page,boards);show(page,false);
    final int token = epoch;
    host.request(client -> client.call("/forums", null), data -> {
      if (disposed || token != epoch) return;
      JSONArray items = data.optJSONArray("items"), groups = data.optJSONArray("groups");
      Map<String, String> names = new LinkedHashMap<>();
      if (groups != null) for (int i=0; i<groups.length(); i++) {
        JSONObject g=groups.optJSONObject(i); if(g!=null) names.put(g.optString("id"),g.optString("name"));
      }
      if(items!=null) for(int i=0;i<items.length();i++) {
        JSONObject f=items.optJSONObject(i); if(f!=null && !names.containsKey(f.optString("group_id"))) names.put(f.optString("group_id"),"其他版块");
      }
      int count=0;
      for(Map.Entry<String,String> group:names.entrySet()) {
        boolean header=false;
        if(items==null) continue;
        for(int i=0;i<items.length();i++) {
          JSONObject f=items.optJSONObject(i);
          if(f==null || !group.getKey().equals(f.optString("group_id"))) continue;
          if(!header) { TextView h=muted(group.getValue(),12);h.setTypeface(null,Typeface.BOLD);h.setPadding(dp(3),dp(13),0,dp(10));boards.addView(h);header=true; }
          boards.addView(boardCard(f)); count++;
        }
      }
      status.setText(count==0?"没有可浏览的版块。":"论坛 · "+count+" 个版块");
    },()->{if(token==epoch)status.setText("版块读取失败，请刷新重试。");});
  }

  private void openForum(String id,String name) {
    LinearLayout page=col(), rows=col();
    page.addView(toolbar(name,"返回版块",this::back));
    LinearLayout search=row();search.setPadding(dp(10),0,dp(4),0);search.setBackground(SuiteTheme.shape(host,SuiteTheme.get(host).surface2,12)); EditText query=new EditText(host);query.setTextSize(13);query.setTextColor(SuiteTheme.get(host).ink);query.setHintTextColor(SuiteTheme.get(host).muted);query.setBackground(null);query.setSingleLine();query.setHint("搜索此版块主题…");ClearableSearch.attach(query);
    search.addView(query,new LayoutParams(0,dp(48),1));page.addView(search);
    TextView status=muted("",11);status.setPadding(dp(2),dp(9),0,dp(4));page.addView(status); ScrollView scroll=scroll(page,rows);
    LinearLayout actions=row(); Button refresh=button("刷新",()->{}),next=button("加载更多",()->{});
    actions.setBackground(SuiteTheme.shape(host,SuiteTheme.get(host).surface,12));actions.addView(refresh,new LayoutParams(0,dp(48),1));actions.addView(next,new LayoutParams(0,dp(48),1));page.addView(actions);
    show(page,true);
    final String listKey="list:"+id;final int restoreY=reading.getInt(listKey+":y",0),restorePages=Math.min(20,reading.getInt(listKey+":pages",1));
    final boolean[] restoring={true};final int[] current={0}, version={0}; final boolean[] busy={false}; final String[] keyword={reading.getString(listKey+":query","")};query.setText(keyword[0]);
    scroll.setOnScrollChangeListener((View.OnScrollChangeListener)(v,x,y,ox,oy)->{if(!restoring[0])reading.edit().putInt(listKey+":y",y).apply();});
    final java.util.function.Consumer<Boolean>[] loader=new java.util.function.Consumer[1];
    java.util.function.Consumer<Boolean> load=reset->{
      if(busy[0]&&!reset)return; busy[0]=true;next.setEnabled(false);
      int requestVersion=++version[0],wanted=reset?1:current[0]+1; status.setText("正在读取主题…");
      String path="/forum/"+enc(id)+"?page="+wanted+"&q="+enc(keyword[0]);
      host.request(client->client.call(path,null),data->{
        if(disposed||requestVersion!=version[0])return;
        busy[0]=false;if(reset){rows.removeAllViews();scroll.scrollTo(0,0);}
        JSONArray items=data.optJSONArray("items");
        if(items!=null)for(int i=0;i<items.length();i++){
          JSONObject t=items.optJSONObject(i);if(t==null)continue;
          rows.addView(topicCard(t));
        }
        current[0]=data.optInt("page",wanted);status.setText("第 "+current[0]+" 页 · 共 "+data.optString("total","—")+" 个主题");
        next.setEnabled(data.optBoolean("has_more"));next.setText(data.optBoolean("has_more")?"加载更多":"已经到底了");
        if(rows.getChildCount()==0)rows.addView(text("未找到主题。",14));
        reading.edit().putString(listKey+":query",keyword[0]).putInt(listKey+":pages",current[0]).apply();
        if(restoring[0]&&current[0]<restorePages&&data.optBoolean("has_more")){loader[0].accept(false);}else if(restoring[0]){scroll.post(()->{scroll.scrollTo(0,restoreY);restoring[0]=false;});}
      },()->{if(requestVersion==version[0]){busy[0]=false;status.setText("主题读取失败，已保留内容。");next.setEnabled(true);}});
    };
    loader[0]=load;
    Runnable searchNow=()->{restoring[0]=false;keyword[0]=query.getText().toString().trim();((android.view.inputmethod.InputMethodManager)host.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(query.getWindowToken(),0);query.clearFocus();load.accept(true);};
    search.addView(button("搜索",searchNow),new LayoutParams(dp(52),dp(48)));query.setImeOptions(3);query.setOnEditorActionListener((v,a,event)->{searchNow.run();return true;});
    refresh.setOnClickListener(v->{restoring[0]=false;load.accept(true);});next.setOnClickListener(v->load.accept(false));load.accept(true);
  }

  static String forumDocument(String body){
    String css="<style>body{padding:0 2px!important;font-size:16px}.forum-post{padding:16px 14px;margin:0 0 10px;border:1px solid #dce2e8;border-radius:12px}.forum-byline{display:flex;align-items:center;gap:10px;margin-bottom:16px}.forum-avatar{display:flex;align-items:center;justify-content:center;width:34px;height:34px;border-radius:10px;background:#e5edf6;color:#3c618a;font-size:14px;flex-shrink:0}.forum-person{flex:1;min-width:0}.forum-person strong{font-size:13px}.forum-date{font-size:10px;margin-top:3px}.forum-floor{font-size:11px;white-space:nowrap}.forum-post .rich{line-height:1.8}.forum-post .rich>p:first-child{margin-top:0}.forum-post blockquote{margin:14px 0;padding:12px 14px;border-left:4px solid #abc8d8;border-radius:4px;font-size:14px;line-height:1.7}.forum-post pre{font:inherit;white-space:pre-wrap}.forum-lazy-image{display:block;min-height:48px;padding:14px;margin:10px 0;border:1px dashed #abc8d8;border-radius:8px;text-decoration:none}</style>";
    return RichDocument.wrap(lazyImages(body)).replace("</head>",css+"</head>");
  }
  static String lazyImages(String html){
    java.util.regex.Matcher images=java.util.regex.Pattern.compile("(?is)<img\\b[^>]*>").matcher(html);StringBuffer out=new StringBuffer();
    while(images.find()){java.util.regex.Matcher src=java.util.regex.Pattern.compile("(?is)\\bsrc\\s*=\\s*([\"'])(.*?)\\1").matcher(images.group());String replacement="<span class='meta'>图片地址不可用</span>";
      if(src.find()){String escaped=RichDocument.escape(src.group(2).replace("&amp;","&"));replacement="<a class='forum-lazy-image' data-lazy-image=\""+escaped+"\" href=\""+escaped+"\">▧ 点按加载图片 · 可缩放 / 重试</a>";}
      images.appendReplacement(out,java.util.regex.Matcher.quoteReplacement(replacement));}
    images.appendTail(out);return out.toString();
  }
  private void openTopic(String id,String title) { openPosts("/topic/"+enc(id),title,true); }
  void openTopicStandalone(String id) { openPosts("/topic/"+enc(id),"论坛主题",false); }
  void openComments(String id) { openPosts("/comments/"+enc(id),"资源评论",false); }

  private void openPosts(String route,String title,boolean push) {
    LinearLayout page=col(), holder=col();
    page.addView(toolbar(title,push?"返回主题列表":null,push?this::back:null));
    TextView status=muted("",11);page.addView(status);page.addView(holder,new LayoutParams(-1,0,1));
    LinearLayout actions=row();Button prev=button("上一页",()->{}),refresh=button("刷新",()->{}),next=button("下一页",()->{});
    actions.addView(prev,new LayoutParams(0,-2,1));actions.setBackground(SuiteTheme.shape(host,SuiteTheme.get(host).surface,12));actions.addView(refresh,new LayoutParams(0,dp(48),1));actions.addView(next,new LayoutParams(0,dp(48),1));page.addView(actions);show(page,push);
    final int token=epoch;final int[] current={Math.max(1,reading.getInt(route+":page",1))},version={0};
    java.util.function.Consumer<Integer> load=wanted->{
      int requestVersion=++version[0];prev.setEnabled(false);next.setEnabled(false);refresh.setEnabled(false);status.setText("正在读取内容…");
      host.request(client->client.call(route+"?page="+wanted,null),data->{
        if(disposed||token!=epoch||requestVersion!=version[0])return;
        StringBuilder html=new StringBuilder();JSONArray items=data.optJSONArray("items");
        if(items!=null)for(int i=0;i<items.length();i++){
          JSONObject p=items.optJSONObject(i);if(p==null)continue;
          String author=p.optString("author","访客");String initial=author.isEmpty()?"访":author.substring(0,author.offsetByCodePoints(0,1));
          html.append("<article class='forum-post'><header class='forum-byline'><span class='forum-avatar' aria-hidden='true'>").append(RichDocument.escape(initial))
              .append("</span><div class='forum-person'><strong>").append(RichDocument.escape(author)).append("</strong><div class='meta forum-date'>")
              .append(RichDocument.escape(p.optString("created"))).append("</div></div><span class='meta forum-floor'>")
              .append(RichDocument.escape(p.optString("floor",String.valueOf(i+1)))).append(" 楼</span></header>");
          String body=p.optString("body_html");html.append("<div class='rich'>").append(body.isEmpty()?"<pre>"+RichDocument.escape(p.optString("body"))+"</pre>":body).append("</div>");
          if(!p.optString("edited").isEmpty())html.append("<p class='meta'>编辑于 ").append(RichDocument.escape(p.optString("edited"))).append("</p>");
          html.append("</article>");
        }
        if(items==null||items.length()==0)html.append("<p>暂无内容。</p>");
        RichDocument.appendErrors(html,data.optJSONArray("section_errors"));
        clearDocument();holder.removeAllViews();document=new RichContentView(host,origin,forumDocument(html.toString()),host::openContentLink);holder.addView(document,new LayoutParams(-1,-1));
        activeDocumentKey=route+":y:"+wanted;document.restoreReadingPosition(reading.getInt(activeDocumentKey,0));final String readingKey=activeDocumentKey;document.observeReadingPosition(y->reading.edit().putInt(readingKey,y).apply());reading.edit().putInt(route+":page",wanted).apply();
        current[0]=data.optInt("page",wanted);status.setText("第 "+current[0]+" 页 · 共 "+data.optString("total","—")+" 条");
        prev.setEnabled(current[0]>1);next.setEnabled(data.optBoolean("has_more"));refresh.setEnabled(true);
      },()->{if(token==epoch&&requestVersion==version[0]){status.setText("内容读取失败，已保留上一页。请刷新重试。");prev.setEnabled(current[0]>1);next.setEnabled(false);refresh.setEnabled(true);}});
    };
    prev.setOnClickListener(v->load.accept(current[0]-1));next.setOnClickListener(v->load.accept(current[0]+1));refresh.setOnClickListener(v->load.accept(current[0]));load.accept(current[0]);
  }
}
