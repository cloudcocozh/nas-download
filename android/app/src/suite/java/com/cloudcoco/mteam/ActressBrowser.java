package com.cloudcoco.mteam;

import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.*;
import java.net.URLEncoder;
import org.json.*;

/** Native showcase directory. Retained pages preserve query, loaded rows and scroll on return. */
final class ActressBrowser extends LinearLayout {
  private final MainActivity host;
  private final Runnable close;
  private final Page directory;
  private Page resources;
  private boolean disposed;
  private JSONArray directoryItems=new JSONArray();

  private final class Page {
    final LinearLayout view = col(), rows = col(), intro = col();
    final TextView status = text("", 13);
    final PagingScrollView scroll = new PagingScrollView(host);
    final String actressId;
    final MainActivity.ResourceBatch batch = new MainActivity.ResourceBatch();
    JSONArray resourceRows = new JSONArray();
    String query = "";
    int page, version, count;
    boolean busy, more, replacementPending;
    Page(String id, String title) {
      actressId = id;
      if(!id.isEmpty()) view.addView(button("‹ 返回女优目录", () -> { if (!back()) close.run(); }));
      if(!id.isEmpty())view.addView(text(title,16));
      if (id.isEmpty()) {
        LinearLayout search = row();search.setPadding(dp(12),0,dp(4),0);search.setBackground(ReferenceUi.shape(host,SuiteTheme.get(host).surface2,12)); EditText input = new EditText(host);input.setBackground(null);input.setTextSize(14);input.setTextColor(SuiteTheme.get(host).ink);input.setHintTextColor(SuiteTheme.get(host).muted);
        input.setSingleLine(); input.setHint("搜索姓名、别名…");ClearableSearch.attach(input); input.setImeOptions(3);
        search.addView(input, new LayoutParams(0, dp(44), 1));
        Runnable find = () -> {
          query = input.getText().toString().trim();
          ((InputMethodManager)host.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(), 0);
          load(this, true);
        };
        search.addView(ReferenceUi.action(host,"search","搜索女优姓名与别名",find),new LayoutParams(dp(44),dp(44))); input.setOnEditorActionListener((v, a, event) -> { find.run(); return true; });
        view.addView(search);
      }
      view.addView(status); LinearLayout body = col(); body.addView(intro); body.addView(rows); scroll.addView(body);
      view.addView(scroll, new LayoutParams(-1, 0, 1));
      if (!id.isEmpty()) host.bindResourceBatch(batch, view, () -> renderResources(this));
      scroll.paging(() -> load(this, true), () -> load(this, false), () -> !disposed && !busy,
          () -> !disposed && more && !busy && !replacementPending, status);
    }
  }

  ActressBrowser(MainActivity activity, Runnable onClose) {
    super(activity); host = activity; close = onClose; setOrientation(VERTICAL);
    directory = new Page("", "女优目录"); show(directory);
  }
  void loadDirectory() { load(directory, true); }
  void refreshAppearance(SuiteTheme.Palette old, SuiteTheme.Palette next) {
    MteamAppearance.refresh(directory.view, old, next);refreshLayout();
    if (resources != null) {
      MteamAppearance.refresh(resources.view, old, next);
      renderResources(resources);
    }
  }
  private void renderResources(Page page) {
    page.rows.removeAllViews();
    for (int i = 0; i < page.resourceRows.length(); i++) {
      JSONObject item = page.resourceRows.optJSONObject(i);
      if (item != null) host.appendResource(page.rows, item, page.batch);
    }
    host.updateResourceBatch(page.batch, page.resourceRows.length() > 0);
  }
  MainActivity.ResourceBatch resourceBatch() { return resources == null ? null : resources.batch; }
  private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
  private LinearLayout col() { LinearLayout v = new LinearLayout(host); v.setOrientation(VERTICAL); return v; }
  private LinearLayout row() { LinearLayout v = new LinearLayout(host); v.setGravity(Gravity.CENTER_VERTICAL); return v; }
  private TextView text(String value, int size) {
    TextView v = new TextView(host); v.setText(value); v.setTextSize(size); v.setTextColor(SuiteTheme.get(host).ink);
    v.setPadding(dp(8), dp(7), dp(8), dp(7)); return v;
  }
  private Button button(String title, Runnable click) {
    Button v = new Button(host); v.setText(title); MteamAppearance.flatButton(v); v.setAllCaps(false); v.setOnClickListener(b -> click.run()); return v;
  }
  private String enc(String value) { try { return URLEncoder.encode(value, "UTF-8"); } catch (Exception e) { return ""; } }
  private void show(Page page) { UiMotion.swap(this,()->{removeAllViews(); addView(page.view, new LayoutParams(-1, -1));},page.actressId.isEmpty()?-1:1); }
  boolean back() {
    host.cancelPendingDetail();
    if (resources == null) return false;
    resources.version++; resources = null; show(directory); return true;
  }
  void dispose() { disposed = true; directory.version++; if (resources != null) resources.version++; }
  private void open(JSONObject actress) {
    host.cancelPendingDetail();
    resources = new Page(actress.optString("id"), actress.optString("name", "女优资源"));
    show(resources); load(resources, true);
  }
  void refreshLayout(){int y=directory.scroll.getScrollY();directory.rows.removeAllViews();for(int i=0;i<directoryItems.length();i++)actorCard(directory.rows,directoryItems.optJSONObject(i),true);directory.scroll.post(()->directory.scroll.scrollTo(0,y));if(resources!=null)renderResources(resources);}
  private void actorCard(LinearLayout target,JSONObject item,boolean clickable){
    if(item==null)return;String layout=SuiteTheme.layout(host);boolean grid=clickable&&"grid".equals(layout),list=!clickable||"list".equals(layout);
    LinearLayout card=list?row():col();card.setTag("pt-actress-"+item.optString("id"));card.setPadding(list?dp(10):0,list?dp(10):0,list?dp(10):0,dp(10));card.setClipToOutline(true);android.graphics.drawable.GradientDrawable bg=ReferenceUi.shape(host,SuiteTheme.get(host).surface,12);bg.setStroke(dp(1),SuiteTheme.get(host).border);card.setBackground(bg);
    ImageView poster=new ImageView(host){@Override protected void onMeasure(int w,int h){int width=MeasureSpec.getSize(w);super.onMeasure(w,MeasureSpec.makeMeasureSpec(list?dp(88):grid?Math.round(width*1.15f):Math.round(width*.83f),MeasureSpec.EXACTLY));}};poster.setTag("actress-cover");poster.setScaleType(ImageView.ScaleType.CENTER_CROP);poster.setBackgroundColor(SuiteTheme.get(host).surface2);poster.setContentDescription(item.optString("name")+" 照片");card.addView(poster,new LayoutParams(list?dp(64):-1,-2));String image=item.optString("poster");if(!image.isEmpty())host.loadPoster(poster,image);else poster.setImageDrawable(ReferenceUi.placeholder(host));
    LinearLayout words=col();words.setPadding(dp(10),dp(7),dp(10),0);card.addView(words,new LayoutParams(list?0:-1,-2,list?1:0));TextView name=text(item.optString("name"),15);name.setTypeface(null,android.graphics.Typeface.BOLD);name.setPadding(0,0,0,dp(4));name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(name);String alias=item.optString("alias");if(!alias.isEmpty()){TextView sub=text(alias,12);sub.setTextColor(SuiteTheme.get(host).muted);sub.setPadding(0,0,0,dp(3));sub.setMaxLines(1);sub.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(sub);}TextView count=text("关联资源 "+item.optString("count","—"),11);count.setPadding(0,0,0,0);count.setTextColor(SuiteTheme.get(host).muted);words.addView(count);
    if(clickable){card.setFocusable(true);card.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x222563eb),bg,null));card.setOnClickListener(v->open(item));}
    LayoutParams lp=new LayoutParams(grid?0:-1,-2,grid?1:0);lp.bottomMargin=dp(10);if(grid){LinearLayout pair=null;if(target.getChildCount()>0){View last=target.getChildAt(target.getChildCount()-1);if("actress-grid-row".equals(last.getTag())&&((LinearLayout)last).getChildCount()==2&&"actress-spacer".equals(((LinearLayout)last).getChildAt(1).getTag())){pair=(LinearLayout)last;pair.removeViewAt(1);}}if(pair==null){pair=row();pair.setGravity(Gravity.TOP);pair.setTag("actress-grid-row");target.addView(pair,new LayoutParams(-1,-2));lp.rightMargin=dp(5);}else lp.leftMargin=dp(5);pair.addView(card,lp);if(pair.getChildCount()==1){View spacer=new View(host);spacer.setTag("actress-spacer");pair.addView(spacer,new LayoutParams(0,1,1));}}else target.addView(card,lp);
  }
  private void load(Page p, boolean reset) {
    if (disposed || (!reset && (!p.more || p.busy || p.replacementPending))) return;
    if (reset) p.replacementPending = true;
    p.busy = true; p.scroll.loading(!reset); p.status.setText("正在读取…");
    int version = ++p.version, wanted = reset ? 1 : p.page + 1;
    String path = p.actressId.isEmpty() ? "/actresses?q=" + enc(p.query) + "&page=" + wanted
        : "/actress/" + enc(p.actressId) + "?page=" + wanted;
    host.request(client -> client.call(path, null), data -> {
      if (disposed || version != p.version) return;
      JSONArray items = data.getJSONArray("items");
      if (reset) { p.rows.removeAllViews(); p.intro.removeAllViews(); p.count = 0; p.resourceRows = new JSONArray(); p.scroll.scrollTo(0, 0); }
      JSONObject actress = data.optJSONObject("actress");
      if (reset && actress != null) {
        actorCard(p.intro, actress, false);
        String description = actress.optString("description");
        if (description.isEmpty()) description = android.text.Html.fromHtml(actress.optString("description_html"), android.text.Html.FROM_HTML_MODE_COMPACT).toString();
        if (!description.trim().isEmpty()) p.intro.addView(text(description, 14));
      }
      if (p.actressId.isEmpty()) {
        directoryItems=MainActivity.mergeRows(reset?new JSONArray():directoryItems,items);
        for (int i = 0; i < items.length(); i++) {
          JSONObject item = items.optJSONObject(i);
          if (item == null || item.optString("id").isEmpty()) continue;
          actorCard(p.rows, item, true);
          p.count++;
        }
      } else {
        int previous = p.resourceRows.length();
        p.resourceRows = MainActivity.mergeRows(p.resourceRows, items);
        for (int i = previous; i < p.resourceRows.length(); i++)
          host.appendResource(p.rows, p.resourceRows.optJSONObject(i), p.batch);
        p.count = p.resourceRows.length();
      }
      p.page = data.optInt("page", wanted); p.more = data.optBoolean("has_more"); p.busy = false; p.scroll.loading(false); p.replacementPending = false;
      if (!p.actressId.isEmpty()) host.updateResourceBatch(p.batch, p.resourceRows.length() > 0);
      p.status.setText(p.count == 0 ? (p.actressId.isEmpty() ? "没有找到匹配的女优。" : "暂无关联资源。")
          : "已显示 " + p.count + " 项 · 第 " + p.page + " 页 · 共 " + data.optString("total", "—") + " 项" + (p.more ? "" : " · 已到底"));
    }, () -> {
      if (disposed || version != p.version) return;
      p.busy = false; p.scroll.loading(false); p.status.setText("读取失败，已保留当前内容，下拉刷新或继续上拉重试。");
    });
  }
}
