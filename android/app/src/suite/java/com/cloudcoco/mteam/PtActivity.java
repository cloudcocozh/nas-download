package com.cloudcoco.mteam;

import android.app.*;
import android.os.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

/** Native PT selection, site resources, NAS jobs and existing automation controls. */
public final class PtActivity extends Activity {
  private final ExecutorService worker = Executors.newFixedThreadPool(3);
  private final ExecutorService covers=Executors.newFixedThreadPool(2);
  private okhttp3.OkHttpClient imageTransport=ImageRequests.client();
  private final LinkedHashMap<ImageView,JSONObject> coverTargets=new LinkedHashMap<>();
  private final HashSet<String> coverPending=new HashSet<>();
  private final HashMap<String,Long> coverRetry=new HashMap<>();
  private final HashMap<String,Integer> coverFailures=new HashMap<>();
  private volatile Set<String> visibleCoverKeys=Collections.emptySet();
  private final android.util.LruCache<String,android.graphics.Bitmap> coverCache=new android.util.LruCache<String,android.graphics.Bitmap>(16384){@Override protected int sizeOf(String key,android.graphics.Bitmap value){return Math.max(1,value.getByteCount()/1024);}};
  private final Runnable visibleCovers=this::loadVisibleCovers;
  private final LinkedHashMap<String, JSONObject> selected = new LinkedHashMap<>();
  private final Handler clock = new Handler(Looper.getMainLooper());
  private ApiClient api;
  private SuiteTheme.Palette palette;
  private LinearLayout root, body, actions;
  private TextView status;
  private String site = "mteam", mode = "", query = "";
  private JSONArray directories = new JSONArray(), rows = new JSONArray();
  private boolean choosing, busy;
  private boolean allSitesSearch;
  private volatile int version;
  private boolean foreground,posting;
  private String browseSite;
  private final Map<String,Integer> savedScroll=new HashMap<>(),savedPages=new HashMap<>();
  private final Map<String,Boolean> savedMore=new HashMap<>();
  private final Map<String,JSONArray> savedCats=new HashMap<>(),savedSorts=new HashMap<>();
  private final Set<okhttp3.Call> catalogCalls=Collections.newSetFromMap(new ConcurrentHashMap<>());
  private void leaveCatalog(){
    version++;busy=false;
    for(okhttp3.Call call:catalogCalls)call.cancel();
    catalogCalls.clear();
  }
  private JSONObject catalogRead(ApiClient client,String path,int token)throws Exception{
    if(token!=version)throw new java.io.InterruptedIOException();
    final okhttp3.Call[] own=new okhttp3.Call[1];
    try{return client.call(path,null,call->{
      own[0]=call;catalogCalls.add(call);
      if(token!=version)call.cancel();
    });}finally{if(own[0]!=null)catalogCalls.remove(own[0]);}
  }
  private void rememberBrowse(){
    if(!mode.isEmpty())return;
    browseSite=site;saveFilters();
    if(rows.length()==0)return;
    siteRows.put(site,rows);savedPages.put(site,page);savedMore.put(site,more);
    savedCats.put(site,categories);savedSorts.put(site,sorts);
    savedScroll.put(site,resourceScroll==null?0:resourceScroll.getScrollY());
  }
  private void restoreBrowse(String id){
    leaveCatalog();mode="";site=id;allSitesSearch=false;query="";pendingCommand="";
    restoreFilters();rows=siteRows.getOrDefault(site,new JSONArray());
    categories=savedCats.getOrDefault(site,new JSONArray());sorts=savedSorts.getOrDefault(site,new JSONArray());
    page=savedPages.getOrDefault(site,0);more=savedMore.getOrDefault(site,false);
    render();loadSite();renderRows();
    if(directories.length()==0){connect();return;}
    if(rows.length()==0){loadResources();return;}
    final PagingScrollView current=resourceScroll;
    int pos=savedScroll.getOrDefault(site,0);
    current.post(()->current.scrollTo(0,pos));
  }
  private String presentation="";
  private String pendingCommand = "";
  private JSONObject siteStatus = new JSONObject();
  private JSONArray categories = new JSONArray(), sorts = new JSONArray();
  private String category = "", sort = "", direction = "desc";
  private boolean freeOnly, more;
  private int page, searchPending;
  private final LinkedHashMap<String,String> searchStates = new LinkedHashMap<>();
  private final HashMap<String,Integer> searchPages=new HashMap<>();
  private final HashMap<String,Boolean> searchMore=new HashMap<>();
  private PagingScrollView resourceScroll;
  private final HashMap<String,JSONArray> siteRows = new HashMap<>();

  @Override public void onCreate(Bundle saved) {
    SuiteTheme.prepare(this); super.onCreate(saved); SuiteTheme.applyWindow(this);
    palette = SuiteTheme.get(this);
    SessionStore store = new SessionStore(this);
    try {
      String origin = new JSONObject(store.load()).optString("origin", ApiClient.DEFAULT_ORIGIN);
      api = new ApiClient(store, origin);
    } catch (Exception error) { api = new ApiClient(store, ApiClient.DEFAULT_ORIGIN); }
    site = getPreferences(0).getString("site", "mteam");
    String incomingSite = getIntent().getStringExtra("site");
    if (Arrays.asList("mteam", "hdfans", "ourbits").contains(incomingSite)) site = incomingSite;
    mode = getIntent().getStringExtra("mode");
    if (mode == null) mode = "";
    if(incomingSite!=null&&mode.isEmpty())getPreferences(0).edit().putString("site",site).apply();
    restoreFilters();restoreSelection();
    if("search".equals(mode)&&getIntent().hasExtra("studio_keyword")){
      allSitesSearch=false;query=getIntent().getStringExtra("studio_keyword").trim();
    }
    render();
    connect();
  }

  @Override protected void onNewIntent(Intent intent){
    super.onNewIntent(intent);
    String target=intent.getStringExtra("site");
    if(Arrays.asList("mteam","hdfans","ourbits").contains(target)){
      setIntent(intent);switchSite(target);
    }else if(!mode.isEmpty()&&!"search".equals(mode)){
      setIntent(intent);restoreBrowse(browseSite==null?site:browseSite);
    }
  }

  private void connect() {
    if (busy) return;
    busy = true;
    try {
      SessionStore store = new SessionStore(this);
      String origin = new JSONObject(store.load()).optString("origin", ApiClient.DEFAULT_ORIGIN);
      api = new ApiClient(store, origin);
    } catch (Exception ignored) {}
    status.setText("正在连接 NAS…");
    request(() -> api.call("/pt/bootstrap", null), data -> {
      busy = false;
      api.csrf = data.getString("csrf");
      directories = data.getJSONArray("directories");
      loadSite();
      if (mode.isEmpty()) loadResources();else if("search".equals(mode)){if(!query.isEmpty())searchResources(false);else renderRows();}
      String resource = getIntent().getStringExtra("resource_id");
      if (("ourbits".equals(site)||"hdfans".equals(site)) && resource != null && resource.matches("[0-9]{1,20}")) {
        getIntent().removeExtra("resource_id");
        showDetail(json("id", resource));
      }
    });
  }

  interface Task { JSONObject run() throws Exception; }
  interface Result { void show(JSONObject data) throws Exception; }

  private void request(Task task, Result result) {
    int token = version;
    worker.execute(() -> {
      try {
        JSONObject data = task.run();
        runOnUiThread(() -> {
          if (isFinishing() || isDestroyed() || token != version) return;
          try { result.show(data); }
          catch (Exception error) { status.setText(ConnectionIssue.message(error)); }
        });
      } catch (Exception error) {
        runOnUiThread(() -> {
          if (isFinishing() || isDestroyed() || token != version) return;
          busy = false; if(resourceScroll!=null)resourceScroll.loading(false);
          status.setText(ConnectionIssue.message(error));
          if (directories.length() == 0) {
            body.removeAllViews();
            body.addView(button("重新连接", this::connect));
            body.addView(button("打开 NAS 登录", () -> startActivity(new Intent(this, MainActivity.class))));
          }
        });
      }
    });
  }

  private int dp(int value) { return SuiteTheme.dp(this, value); }
  private LinearLayout column() { LinearLayout view = new LinearLayout(this); view.setOrientation(LinearLayout.VERTICAL); return view; }
  private TextView text(String value, int size) {
    TextView view = SuiteTheme.text(this, value, size, palette.ink);
    view.setPadding(dp(4), dp(6), dp(4), dp(6)); return view;
  }
  private Button button(String title, Runnable action) {
    Button view=new Button(this);view.setText(title);ActionButtons.apply(view,false);view.setOnClickListener(v->{v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);action.run();});return view;
  }

  private TextView option(String title,Runnable action){
    TextView view=SuiteTheme.text(this,title,13,palette.muted);view.setGravity(Gravity.CENTER);view.setPadding(dp(8),0,dp(8),0);view.setMinHeight(dp(40));view.setFocusable(true);view.setTag("pt-light-option");
    view.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf((palette.accent&0xffffff)|0x22000000),null,SuiteTheme.shape(this,android.graphics.Color.WHITE,6)));view.setOnClickListener(v->action.run());return view;
  }
  private String name() { return "ourbits".equals(site) ? "OurBits" : "hdfans".equals(site) ? "HDFans" : "馒头 MTeam"; }
  private String siteName(String id){return "ourbits".equals(id)?"OurBits":"hdfans".equals(id)?"HDFans":"馒头";}
  private void restoreFilters(){
    try{JSONObject p=new JSONObject(getPreferences(0).getString("filters:"+site,"{}"));category=p.optString("category");sort=p.optString("sort");direction=p.optString("direction","desc");freeOnly=p.optBoolean("free");query="";}catch(Exception ignored){}
  }
  private void saveFilters(){getPreferences(0).edit().putString("filters:"+site,json("category",category,"sort",sort,"direction",direction,"free",freeOnly).toString()).apply();}
  private void switchSite(String next){
    if(site.equals(next)&&mode.isEmpty())return;
    rememberBrowse();getPreferences(0).edit().putString("site",next).apply();
    restoreBrowse(next);
  }
  private void allSearch(){siteSearch();searchScope("all");}
  private void siteSearch(){
    if("search".equals(mode)){EditText input=root.findViewWithTag("pt-query");if(input!=null){input.requestFocus();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(input,android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);}return;}
    if(!mode.isEmpty()){restoreBrowse(browseSite==null?site:browseSite);}
    if(directories.length()==0){status.setText("请先连接 NAS");return;}
    rememberBrowse();leaveCatalog();allSitesSearch=false;mode="search";query="";rows=new JSONArray();page=0;more=false;
    render();loadSite();
  }
  private void searchResources(boolean append){if(allSitesSearch)loadAllResources(append);else loadResources(append);}
  private void searchScope(String next){
    EditText input=root.findViewWithTag("pt-query");String word=input==null?query:input.getText().toString().trim();
    leaveCatalog();allSitesSearch="all".equals(next);if(!allSitesSearch)site=next;
    query=word;rows=new JSONArray();page=0;more=false;searchPages.clear();searchMore.clear();searchStates.clear();
    render();loadSite();if(!query.isEmpty())searchResources(false);
  }

  private void render() {
    presentation=SuiteTheme.signature(this);root = column(); root.setBackground(SuiteTheme.backdrop(this));
    root.setOnApplyWindowInsetsListener((v, i) -> {
      v.setPadding(i.getSystemWindowInsetLeft(), i.getSystemWindowInsetTop(), i.getSystemWindowInsetRight(), i.getSystemWindowInsetBottom()); return i;
    });
    TextView heading=SuiteTheme.text(this,"search".equals(mode)?"搜索":mode.isEmpty()?"PT":"brush".equals(mode)?"刷流":"签到",22,palette.ink);
    LinearLayout header=SuiteTheme.header(this,heading,this::onBackPressed,null);View genericMore=header.findViewWithTag("header-more");if(genericMore!=null)header.removeView(genericMore);
    TextView station=SuiteTheme.text(this,("search".equals(mode)&&allSitesSearch?"全部站点":siteName(site))+"  ⌄",14,palette.ink);Studio.picker(station);heading.setLayoutParams(new LinearLayout.LayoutParams(-2,dp(48)));station.setTag("pt-site-picker");station.setContentDescription("切换 PT 站点，当前 "+(allSitesSearch?"全部站点":name()));station.setOnClickListener(v->chooseSite());LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-2,dp(44));sp.leftMargin=dp(10);header.addView(station,sp);header.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
    View searchButton=ReferenceUi.action(this,"search","搜索 PT 资源，可选择单站或全部站点",this::siteSearch);searchButton.setTag("pt-all-search");if(mode.isEmpty())header.addView(searchButton,new LinearLayout.LayoutParams(dp(44),dp(48)));
    if(mode.isEmpty()||"search".equals(mode))header.addView(ReferenceUi.action(this,"sliders","PT 更多操作",this::resourceMenu),new LinearLayout.LayoutParams(dp(44),dp(48)));root.addView(header);
    status=text("正在连接 NAS…",11);status.setPadding(dp(14),dp(4),dp(12),dp(4));status.setTextColor(palette.muted);root.addView(status);status.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence t,int st,int c,int after){}public void onTextChanged(CharSequence t,int st,int before,int count){String v=t.toString();status.setVisibility(v.contains("已显示")||v.contains("独立资源")?View.GONE:View.VISIBLE);}public void afterTextChanged(android.text.Editable e){}});
    PagingScrollView scroll = new PagingScrollView(this);resourceScroll=scroll;
    scroll.paging(
        ()->{if("search".equals(mode))searchResources(false);else loadResources();},
        ()->{if("search".equals(mode))searchResources(true);else loadResources(true);},
        ()->!busy&&(mode.isEmpty()||"search".equals(mode)&&!query.isEmpty()),
        ()->!busy&&rows.length()>0&&(mode.isEmpty()?more:"search".equals(mode)&&(allSitesSearch?canSearchMore():more)),
        status);
    scroll.setOnScrollChangeListener((View.OnScrollChangeListener)(v,x,y,oldX,oldY)->{clock.removeCallbacks(visibleCovers);clock.postDelayed(visibleCovers,95);});
    body = column(); body.setPadding(dp(14), 0, dp(14), dp(12)); scroll.addView(body);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    actions = column(); root.addView(actions);
    root.addView(SuiteTheme.navigation(this, "mteam"));
    setContentView(root);
  }

  private void chooseSite() {
    if (directories.length() == 0) {
      Toast.makeText(this, "正在连接 NAS，请稍候", Toast.LENGTH_SHORT).show();
      return;
    }
    if("search".equals(mode)){
      new SuiteDialog.Builder(this).setTitle("搜索范围").setItems(new String[]{"全部站点","馒头 MTeam","HDFans","OurBits"},(d,w)->searchScope(new String[]{"all","mteam","hdfans","ourbits"}[w])).setNegativeButton("取消",null).show();return;
    }
    new SuiteDialog.Builder(this).setTitle("选择 PT 站点")
        .setItems(new String[]{"馒头 MTeam", "HDFans", "OurBits"}, (d, which) -> {
          String chosen=new String[]{"mteam", "hdfans", "ourbits"}[which];
          if("signin".equals(mode)){site=chosen;version++;busy=false;pendingCommand="";render();loadStatus();}
          else switchSite(chosen);
        }).setNegativeButton("取消", null).show();
  }

  private void loadSite() {
    body.removeAllViews(); actions.removeAllViews();
    if ("signin".equals(mode)) { loadStatus(); return; }
    if ("brush".equals(mode)) {loadStatus();return;}
    boolean global="search".equals(mode);
    LinearLayout search = new LinearLayout(this);
    EditText input = new EditText(this); input.setSingleLine(); input.setText(query);
    input.setHint(global&&allSitesSearch?"搜索馒头、HDFans、OurBits":"搜索当前站点 · "+name()); input.setTextColor(palette.ink); input.setTextSize(14);input.setTag("pt-query");input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
    ClearableSearch.attach(input);
    search.addView(input, new LinearLayout.LayoutParams(0, dp(48), 1));
    Runnable submit=()->{if(busy){Toast.makeText(this,"正在查询，请稍候",Toast.LENGTH_SHORT).show();return;}query=input.getText().toString().trim();if(global)searchResources(false);else loadResources();};
    search.addView(button(global&&allSitesSearch?"全站搜索":"搜索",submit));
    input.setOnEditorActionListener((v, action, event) -> {submit.run();return true;});
    if(global){
      body.addView(search);
      LinearLayout scopes=new LinearLayout(this);
      for(String id:new String[]{"all","mteam","hdfans","ourbits"}){
        boolean chosen=id.equals(allSitesSearch?"all":site);
        TextView pick=option(id.equals("all")?"全部":siteName(id),()->searchScope(id));
        pick.setPadding(0,0,0,0);pick.setMinHeight(dp(44));pick.setTag("scope-"+id);
        pick.setSelected(chosen);pick.setTextColor(chosen?palette.accent:palette.muted);
        if(chosen)pick.setTypeface(null,android.graphics.Typeface.BOLD);
        scopes.addView(pick,new LinearLayout.LayoutParams(0,-2,1));
      }
      body.addView(scopes);
    }
    if(!global){
      LinearLayout filters=new LinearLayout(this);filters.setPadding(0,0,0,dp(10));
      addFilter(filters,"全部",category.isEmpty()&&!freeOnly,()->{category="";freeOnly=false;loadResources();},"pt-category");
      addFilter(filters,"免费",freeOnly,()->{freeOnly=!freeOnly;loadResources();},"pt-free");
      addFilter(filters,"电影",categoryMatches("电影"),()->quickCategory("电影"),"pt-movies");
      addFilter(filters,"剧集",categoryMatches("剧集")||categoryMatches("电视剧"),()->quickCategory("剧集"),"pt-series");addFilter(filters,"更多 ⌄",false,()->chooseFilter(false),"pt-more");body.addView(filters);
      if(!category.isEmpty()&&!categoryMatches("电影")&&!categoryMatches("剧集")&&!categoryMatches("电视剧")&&!"全部分类".equals(categoryLabel())){TextView selected=option(categoryLabel()+"  ⌄",()->chooseFilter(false));selected.setTag("pt-current-category");body.addView(selected);}
    }
    status.setText(global?(allSitesSearch?"全站搜索 · 三站分别查询，结果标明来源":siteName(site)+" · 仅搜索当前站点"):name()+" · 独立资源与筛选 · 长按多选");
  }
  private void addFilter(LinearLayout parent,String label,boolean selected,Runnable run,String tag){TextView v=SuiteTheme.text(this,label,14,palette.ink);Studio.tab(v,selected);v.setTag(tag);v.setContentDescription(label);v.setSelected(selected);v.setOnClickListener(w->{if(!busy)run.run();else Toast.makeText(this,"正在加载，请稍候",Toast.LENGTH_SHORT).show();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(46),1);parent.addView(v,lp);}
  private boolean categoryMatches(String term){return !category.isEmpty()&&categoryLabel().contains(term);}
  private void quickCategory(String label){for(int i=0;i<categories.length();i++){JSONObject node=categories.optJSONObject(i);if(node!=null&&!"adult".equals(node.optString("mode"))&&(node.optString("name").equals(label)||label.equals("剧集")&&node.optString("name").equals("电视剧"))){category=node.optString("id");loadResources();return;}}chooseFilter(false);}
  private void resourceMenu(){
    if(!mode.isEmpty()&&!"search".equals(mode)){loadStatus();return;}
    if("search".equals(mode)){
      new SuiteDialog.Builder(this).setTitle("搜索选项").setItems(new String[]{"切换搜索范围","展示方式 · "+SuiteTheme.layoutLabel(this),"PT 提交记录"},(d,i)->{
        if(i==0)chooseSite();else if(i==1)DisplayModePicker.show(this,this::renderRows);else BatchJournal.show(this);
      }).setNegativeButton("关闭",null).show();return;
    }
    new SuiteDialog.Builder(this).setTitle("PT").setItems(new String[]{"全部分类","排序","搜索当前站点","展示方式 · "+SuiteTheme.layoutLabel(this),"站点功能","PT 提交记录"},(d,i)->{
      switch(i){
        case 0:chooseFilter(false);break;
        case 1:chooseFilter(true);break;
        case 2:siteSearch();break;
        case 3:DisplayModePicker.show(this,this::renderRows);break;
        case 4:siteTools();break;
        default:BatchJournal.show(this);
      }
    }).setNegativeButton("关闭",null).show();
  }
  private String optionName(JSONArray options,String id,String fallback){for(int i=0;i<options.length();i++){JSONObject item=options.optJSONObject(i);if(item!=null&&id.equals(item.optString("id")))return item.optString("name");}return fallback;}
  private String categoryLabel(){
    if(!"mteam".equals(site)||!category.startsWith("cat:"))return optionName(categories,category,"全部分类");
    String id=category;ArrayList<String> path=new ArrayList<>();HashSet<String> seen=new HashSet<>();boolean adult=false;
    while(!id.isEmpty()&&seen.add(id)){
      JSONObject node=null;for(int i=0;i<categories.length();i++){JSONObject value=categories.optJSONObject(i);if(value!=null&&id.equals(value.optString("id"))){node=value;break;}}
      if(node==null)break;path.add(0,node.optString("name"));adult|="adult".equals(node.optString("mode"));String parent=node.optString("parent_id");id=parent.isEmpty()?"":"cat:"+parent;
    }
    if(adult)path.add(0,"成人");return path.isEmpty()?"全部分类":android.text.TextUtils.join(" / ",path);
  }
  private void chooseFilter(boolean ordering){
    if(busy){Toast.makeText(this,"正在加载，请稍候",Toast.LENGTH_SHORT).show();return;}
    if(!ordering&&"mteam".equals(site)){
      new CategoryPicker(this,categories,category,(id,name)->{category=id;loadResources();}).show();return;
    }
    JSONArray options=ordering?sorts:categories;
    ArrayList<String> labels=new ArrayList<>();labels.add(ordering?"默认发布时间":"全部分类");
    for(int i=0;i<options.length();i++)labels.add(options.optJSONObject(i).optString("name"));
    if(ordering)labels.add("切换升序 / 降序");
    new SuiteDialog.Builder(this).setTitle(ordering?"资源排序":"站点分类").setItems(labels.toArray(new String[0]),(d,which)->{
      if(ordering&&which==labels.size()-1){direction="asc".equals(direction)?"desc":"asc";if(sort.isEmpty())for(int i=0;i<sorts.length();i++){JSONObject value=sorts.optJSONObject(i);String label=value.optString("name");if(label.contains("时间")||label.contains("发布")){sort=value.optString("id");break;}}}
      else {String value=which==0?"":options.optJSONObject(which-1).optString("id");if(ordering)sort=value;else category=value;}
      loadResources();
    }).setNegativeButton("取消",null).show();
  }
  private void siteTools(){
    ArrayList<String> labels=new ArrayList<>();labels.add("刷新资源");labels.add("签到与设置");
    labels.add("刷流控制");
    if("mteam".equals(site)){labels.add("女优");labels.add("论坛");}
    new SuiteDialog.Builder(this).setTitle(name()).setItems(labels.toArray(new String[0]),(d,w)->{
      if(w==0)loadResources();else if(w==1){rememberBrowse();leaveCatalog();mode="signin";render();loadStatus();}
      else if(w==2){if("mteam".equals(site))startActivity(new Intent(this,MteamControlActivity.class));else{rememberBrowse();leaveCatalog();mode="brush";render();loadStatus();}}
      else startActivity(new Intent(this,MainActivity.class).putExtra("suite_destination",w==3?"actresses":"forums"));
    }).setNegativeButton("关闭",null).show();
  }

  private void loadResources() {
    loadResources(false);
  }
  private String catalogPath(String source,int next,boolean global)throws Exception{
    return "/pt/"+source+"/search?q="+java.net.URLEncoder.encode(query,"UTF-8")+"&page="+next+
      (global?"&scope=all":"&category="+java.net.URLEncoder.encode(category,"UTF-8")+"&sort="+sort+"&direction="+direction+"&free="+(freeOnly?"1":"0"));
  }
  private void loadResources(boolean append) {
    if (busy) { Toast.makeText(this, "正在查询，请稍候", Toast.LENGTH_SHORT).show(); return; }
    busy = true; if(resourceScroll!=null)resourceScroll.loading(append); status.setText("正在查询 " + name() + "…");
    boolean searching="search".equals(mode);
    if(searching&&query.isEmpty()){busy=false;resourceScroll.loading(false);status.setText("请输入关键词");return;}
    if(!searching)saveFilters();
    String active = site;int next=append?page+1:1;
    final String path;try{path=catalogPath(active,next,searching);}catch(Exception error){busy=false;status.setText("查询参数无效");return;}
    final int ticket=version; final ApiClient client=api;
    final int y=append?resourceScroll.getScrollY():0;
    request(() -> catalogRead(client,path,ticket), data -> {
      busy = false; rows = MainActivity.mergeRows(append?rows:new JSONArray(),data.getJSONArray("items"));
      page=next;more=data.optBoolean("has_more");categories=data.optJSONArray("categories")==null?new JSONArray():data.getJSONArray("categories");sorts=data.optJSONArray("sorts")==null?new JSONArray():data.getJSONArray("sorts");if(!searching)siteRows.put(site,rows);
      loadSite(); renderRows();
      PagingScrollView view=resourceScroll;view.post(()->view.scrollTo(0,y));
      status.setText(name()+" · 已显示 " + rows.length() + " 项 · 第 "+page+" 页 · 长按多选");
    });
  }
  private void loadAllResources(){
    loadAllResources(false);
  }
  private void loadAllResources(boolean append){
    if(busy)return;
    if(append&&!canSearchMore())return;
    if(query.isEmpty()){status.setText("请输入全站搜索关键词");return;}
    if(!append){rows=new JSONArray();searchPages.clear();searchMore.clear();searchStates.clear();}
    leaveCatalog();final int token=version;busy=true;searchPending=0;
    final HashSet<String> seen=new HashSet<>();
    for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row!=null)seen.add(row.optString("site")+":"+row.optString("id"));}
    for(String id:new String[]{"mteam","hdfans","ourbits"})if(!append||searchMore.getOrDefault(id,true))searchPending++;
    renderRows();
    for(String source:new String[]{"mteam","hdfans","ourbits"}){if(append&&!searchMore.getOrDefault(source,true))continue;int next=searchPages.getOrDefault(source,0)+1;final String path;try{path=catalogPath(source,next,true);}catch(Exception error){busy=false;return;}searchStates.put(source,"查询中");worker.execute(()->{
      JSONObject answer=null;String error="";try{answer=catalogRead(api,path,token);}catch(Exception e){error=ConnectionIssue.message(e);}
      final JSONObject data=answer;final String failure=error;
      runOnUiThread(()->{if(isDestroyed()||isFinishing()||version!=token)return;
        if(data!=null){JSONArray incoming=data.optJSONArray("items");if(incoming!=null)for(int i=0;i<incoming.length();i++){JSONObject item=incoming.optJSONObject(i);if(item!=null){try{item.put("site",source);}catch(Exception ignored){}if(seen.add(source+":"+item.optString("id")))rows.put(item);}}searchPages.put(source,next);searchMore.put(source,data.optBoolean("has_more"));searchStates.put(source,"已返回");}
        else searchStates.put(source,failure);searchPending--;busy=searchPending>0;renderRows();
        StringBuilder summary=new StringBuilder("三站搜索 · "+rows.length()+" 项");
        for(String id:searchStates.keySet()){
          String result=searchStates.get(id);
          if(!"已返回".equals(result))summary.append("查询中".equals(result)?"   ":"\n").append(siteName(id)).append(" · ").append(result);
        }
        status.setText(summary);
      });
    });}status.setText("正在搜索全部三个站点…");
  }

  private static final class BoundCard {
    final LinearLayout card;
    final ImageView cover;
    final boolean selected;
    BoundCard(LinearLayout card,ImageView cover,boolean selected){
      this.card=card;this.cover=cover;this.selected=selected;
    }
  }
  private IdentityHashMap<JSONObject,BoundCard> boundCards=new IdentityHashMap<>();
  private String cardStyle="";
  private void renderRows() {
    coverTargets.clear();
    View previous = body.findViewWithTag("pt-results");
    if (previous != null) body.removeView(previous);
    LinearLayout results = column(); results.setTag("pt-results"); body.addView(results);
    if("search".equals(mode))VersionCompare.add(this,results,rows,this::showDetail);
    String display=SuiteTheme.layout(this);boolean grid="grid".equals(display),compact="list".equals(display);LinearLayout pair=null;
    String style=display+"|"+mode+"|"+site+"|"+choosing+"|"+SuiteTheme.signature(this);
    IdentityHashMap<JSONObject,BoundCard> reusable=boundCards;
    if(!style.equals(cardStyle))reusable.clear();
    cardStyle=style;boundCards=new IdentityHashMap<>();
    for (int i = 0; i < rows.length(); i++) {
      JSONObject item = rows.optJSONObject(i); if (item == null) continue;
      String key = item.optString("site",site)+":"+item.optString("id", item.optString("enclosure", String.valueOf(i)));
      BoundCard existing=reusable.remove(item);
      LinearLayout card;
      if(existing!=null && existing.selected==selected.containsKey(key)){
        card=existing.card;
        if(card.getParent() instanceof ViewGroup)((ViewGroup)card.getParent()).removeView(card);
        coverTargets.put(existing.cover,item);boundCards.put(item,existing);
      }else{
      card = column();
      
      card.setTag("pt-resource-"+key);card.setFocusable(true);card.setClipToOutline(true);
      card.setPadding(0,0,0,compact?0:dp(8));if(compact)card.setOrientation(LinearLayout.HORIZONTAL);
      android.graphics.drawable.GradientDrawable cardBg=ReferenceUi.shape(this,grid?0x00000000:palette.surface,14);if(choosing&&selected.containsKey(key))cardBg.setStroke(dp(2),palette.accent);card.setBackground(cardBg);
      ImageView cover=new ImageView(this){@Override protected void onMeasure(int w,int h){int width=MeasureSpec.getSize(w);super.onMeasure(w,MeasureSpec.makeMeasureSpec(compact?dp(104):grid?Math.round(width*1.23f):Math.round(width*.83f),MeasureSpec.EXACTLY));}};cover.setScaleType(ImageView.ScaleType.FIT_XY);cover.setBackground(ReferenceUi.shape(this,palette.surface2,14));cover.setClipToOutline(true);cover.setImageDrawable(new CoverPlaceholder(item.optBoolean("poster_checked")?"原网页暂无图片":"正在加载封面"));cover.setContentDescription("资源封面");cover.setClickable(false);
      FrameLayout image=new FrameLayout(this);image.addView(cover,new FrameLayout.LayoutParams(-1,-2));
      card.addView(image,new LinearLayout.LayoutParams(compact?dp(76):-1,compact?dp(104):-2));
      if(!compact&&item.optBoolean("free"))badge(image,"免费",Gravity.END,0xf0008763);
      String quality=VersionCompare.quality(item);
      if(!compact&&!quality.isEmpty())badge(image,quality,Gravity.START,0xcd0e192c);
      LinearLayout details=column();card.addView(details,new LinearLayout.LayoutParams(compact?0:-1,-2,compact?1:0));coverTargets.put(cover,item);android.graphics.Bitmap cached=coverCache.get(key);if(cached!=null){cover.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.setImageBitmap(cached);}
      String displayTitle=item.optString("title",item.optString("name"));
      if(grid&&mode.isEmpty()){
        String shorter=displayTitle.replaceFirst("(?i)[. _-]+(?:2160p|1080[pi]|720p|4k|8k)(?:\\b|_).*","").trim();
        if(shorter.length()>=2)displayTitle=shorter;
      }
      TextView title=text(displayTitle,15);title.setContentDescription(item.optString("title",displayTitle));title.setTypeface(null,android.graphics.Typeface.BOLD);title.setPadding(dp(grid?3:10),dp(7),dp(grid?3:10),dp(2));title.setMaxLines(grid&&mode.isEmpty()?1:2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);details.addView(title);
      if("search".equals(mode)||compact){
        TextView line=text((compact&&item.optBoolean("free")?"免费 · ":"")+siteName(item.optString("site",site))+(compact&&!quality.isEmpty()?" · "+quality:""),12);
        line.setTextColor(palette.accent);line.setPadding(dp(grid?3:10),0,0,dp(3));details.addView(line);
      }
      String size=VersionCompare.size(this,item);
      TextView meta=text(size+" · "+(item.optLong("seeders",-1)<0?"—":String.format(java.util.Locale.CHINA,"%,d",item.optLong("seeders")))+" 做种",12);meta.setPadding(dp(grid?3:10),0,dp(4),0);meta.setMaxLines(1);meta.setEllipsize(android.text.TextUtils.TruncateAt.END);meta.setTextColor(palette.muted);details.addView(meta);
      if (choosing) {
        CheckBox check = new CheckBox(this); check.setText("选择");check.setContentDescription("选择 "+item.optString("title"));check.setTextColor(palette.ink);
        check.setChecked(selected.containsKey(key));
        if(compact)details.addView(check);
        else{
          check.setText("");check.setBackground(SuiteTheme.shape(this,palette.surface,18));
          FrameLayout.LayoutParams marker=new FrameLayout.LayoutParams(dp(36),dp(36),Gravity.BOTTOM|Gravity.END);
          marker.setMargins(dp(6),dp(6),dp(6),dp(6));image.addView(check,marker);
        }
        check.setOnClickListener(v -> {
          select(key,item,check.isChecked());check.setChecked(selected.containsKey(key));
          cardBg.setStroke(check.isChecked()?dp(2):0,palette.accent);
        });
        card.setOnClickListener(v -> { check.performClick(); });
      } else card.setOnClickListener(v -> showDetail(item));
      card.setOnLongClickListener(v -> {
        choosing = true; select(key, item, true); renderRows(); return true;
      });
      boundCards.put(item,new BoundCard(card,cover,selected.containsKey(key)));
      }
      LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(grid?0:-1, -2,grid?1:0);params.bottomMargin=dp(8);
      if(grid){if(i%2==0){pair=new LinearLayout(this);results.addView(pair,new LinearLayout.LayoutParams(-1,-2));params.rightMargin=dp(10);}pair.addView(card,params);}else results.addView(card,params);
    }
    if(grid&&rows.length()%2==1&&pair!=null)pair.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
    if(rows.length()==0)results.addView(text(busy?"正在加载资源…":"search".equals(mode)?(allSitesSearch?"输入关键词，同时搜索三个站点":"输入关键词，搜索 "+siteName(site)):"暂无资源，试试调整分类或免费筛选",13));
    renderSelection();
    if(resourceScroll!=null){resourceScroll.loading(busy);resourceScroll.post(visibleCovers);}
  }
  private void badge(FrameLayout image,String label,int side,int color){
    TextView badge=SuiteTheme.text(this,label,11,android.graphics.Color.WHITE);
    badge.setPadding(dp(6),dp(2),dp(6),dp(2));badge.setBackground(SuiteTheme.shape(this,color,6));
    FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|side);
    lp.setMargins(dp(7),dp(7),dp(7),0);image.addView(badge,lp);
  }
  private void loadVisibleCovers(){
    if(!foreground||isDestroyed()||isFinishing())return;
    long nextRetry=Long.MAX_VALUE;
    HashSet<String> visible=new HashSet<>();for(Map.Entry<ImageView,JSONObject> entry:coverTargets.entrySet())if(entry.getKey().getGlobalVisibleRect(new android.graphics.Rect()))visible.add(entry.getValue().optString("site",site)+":"+entry.getValue().optString("id"));visibleCoverKeys=Collections.unmodifiableSet(visible);
    for(Map.Entry<ImageView,JSONObject> entry:new ArrayList<>(coverTargets.entrySet())){
      ImageView view=entry.getKey();JSONObject item=entry.getValue();String source=item.optString("site",site);
      if(!visible.contains(source+":"+item.optString("id"))){
        if(view.getDrawable() instanceof android.graphics.drawable.BitmapDrawable){
          view.setScaleType(ImageView.ScaleType.FIT_XY);
          view.setImageDrawable(new CoverPlaceholder("正在加载封面"));
        }
        continue;
      }
      if(item.optBoolean("poster_checked")&&item.optString("poster").isEmpty())continue;
      String key=source+":"+item.optString("id");android.graphics.Bitmap cached=coverCache.get(key);
      if(cached!=null){view.setScaleType(ImageView.ScaleType.CENTER_CROP);view.setImageBitmap(cached);continue;}
      if(coverPending.contains(key))continue;
      long remaining=coverRetry.getOrDefault(key,0L)-SystemClock.elapsedRealtime();
      if(remaining>0){
        if(remaining<nextRetry)nextRetry=remaining;
        continue;
      }
      boolean nas=Arrays.asList("hdfans","ourbits").contains(source);String url=item.optString("poster");if(!nas&&url.isEmpty()){view.setImageDrawable(new CoverPlaceholder("暂无封面"));continue;}
      coverPending.add(key);int token=version;
      covers.execute(()->{
        android.graphics.Bitmap bitmap=null;boolean missing=false;Exception failure=null;
        try{
          if(token!=version||!visibleCoverKeys.contains(key))return;
          byte[] bytes;
          if(nas){bytes=readThumbnail(key);if(bytes==null){JSONObject data=api.call("/pt/"+source+"/poster/"+item.optString("id")+"?image=1",null);missing="unavailable".equals(data.optString("status"));bytes=missing?null:android.util.Base64.decode(data.getString("image_base64"),android.util.Base64.DEFAULT);}}
          else bytes=SecureImageLoader.load(imageTransport,api.origin.toString(),url,ImageDiskCache.shared(this)).bytes;
          if(bytes!=null){android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();options.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);options.inSampleSize=1;while(options.outWidth/options.inSampleSize>700||options.outHeight/options.inSampleSize>1000)options.inSampleSize*=2;options.inJustDecodeBounds=false;bitmap=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,options);if(bitmap==null)throw new java.io.IOException("invalid_image");if(nas)saveThumbnail(key,bytes);}
        }catch(Exception error){failure=error;}
        finally{
          final android.graphics.Bitmap image=bitmap;final boolean noImage=missing;final Exception error=failure;
          runOnUiThread(()->{
            coverPending.remove(key);if(isDestroyed())return;
            if(image!=null){coverCache.put(key,image);coverRetry.remove(key);coverFailures.remove(key);}
            long delay=0;
            if(error!=null&&token==version){int count=coverFailures.getOrDefault(key,0)+1;coverFailures.put(key,count);delay=count==1?1000:count==2?4000:count==3?15000:60000;if(error instanceof ApiClient.Failure&&((ApiClient.Failure)error).status==429)delay=60000;coverRetry.put(key,SystemClock.elapsedRealtime()+delay);clock.removeCallbacks(visibleCovers);clock.post(visibleCovers);}
            for(Map.Entry<ImageView,JSONObject> current:new ArrayList<>(coverTargets.entrySet())){JSONObject row=current.getValue();if(!key.equals(row.optString("site",site)+":"+row.optString("id")))continue;ImageView target=current.getKey();target.setOnClickListener(null);target.setClickable(false);
              if(image!=null&&visibleCoverKeys.contains(key)){target.setScaleType(ImageView.ScaleType.CENTER_CROP);target.setImageBitmap(image);}
              else if(noImage){try{row.put("poster_checked",true);}catch(Exception ignored){}target.setImageDrawable(new CoverPlaceholder("原网页暂无图片"));}
              else if(error!=null)target.setImageDrawable(new CoverPlaceholder(delay<60000?"封面自动重试中":"稍后自动加载"));
            }
            if((token!=version||image==null&&error==null&&!noImage)&&resourceScroll!=null)resourceScroll.post(visibleCovers);
          });
        }
      });
    }
    if(nextRetry!=Long.MAX_VALUE){clock.removeCallbacks(visibleCovers);clock.postDelayed(visibleCovers,nextRetry);}
  }
  private boolean canSearchMore(){for(String id:new String[]{"mteam","hdfans","ourbits"})if(searchMore.getOrDefault(id,true))return true;return false;}
  private java.io.File thumbnailFile(String key)throws Exception{
    byte[] digest=java.security.MessageDigest.getInstance("SHA-256").digest((api.origin.toString()+"|"+key).getBytes(java.nio.charset.StandardCharsets.UTF_8));StringBuilder name=new StringBuilder();for(byte value:digest)name.append(String.format(java.util.Locale.ROOT,"%02x",value&255));return new java.io.File(new java.io.File(getCacheDir(),"pt-thumbnails-v1"),name+".jpg");
  }
  private byte[] readThumbnail(String key){try{java.io.File file=thumbnailFile(key);if(file.isFile()&&file.length()>0&&file.length()<1024*1024&&System.currentTimeMillis()-file.lastModified()<86400000L){byte[] bytes=java.nio.file.Files.readAllBytes(file.toPath());android.graphics.BitmapFactory.Options probe=new android.graphics.BitmapFactory.Options();probe.inJustDecodeBounds=true;android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length,probe);if(probe.outWidth>0&&probe.outHeight>0)return bytes;file.delete();}}catch(Exception ignored){}return null;}
  private void saveThumbnail(String key,byte[] bytes){java.io.File temp=null;try{java.io.File file=thumbnailFile(key);if(file.isFile()&&System.currentTimeMillis()-file.lastModified()<86400000L)return;java.io.File folder=file.getParentFile();if(!folder.isDirectory()&&!folder.mkdirs())return;temp=java.io.File.createTempFile("thumb-",".tmp",folder);try(java.io.FileOutputStream output=new java.io.FileOutputStream(temp)){output.write(bytes);}temp.renameTo(file);}catch(Exception ignored){}finally{if(temp!=null)temp.delete();}}
  private final class CoverPlaceholder extends android.graphics.drawable.Drawable {
    private final android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
    private final String label;CoverPlaceholder(){this("暂无封面");}CoverPlaceholder(String label){this.label=label;}
    @Override public void draw(android.graphics.Canvas canvas){
      android.graphics.Rect b=getBounds();float cx=b.exactCenterX(),cy=b.exactCenterY()-dp(12),r=dp(18);paint.setColor(palette.muted);paint.setAlpha(120);paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(dp(1));canvas.drawRoundRect(cx-r,cy-r,cx+r,cy+r,dp(4),dp(4),paint);
      android.graphics.Path line=new android.graphics.Path();line.moveTo(cx-r+dp(4),cy+dp(8));line.lineTo(cx-dp(5),cy-dp(2));line.lineTo(cx+dp(3),cy+dp(5));line.lineTo(cx+dp(8),cy);line.lineTo(cx+r-dp(4),cy+dp(8));canvas.drawPath(line,paint);canvas.drawCircle(cx+dp(7),cy-dp(8),dp(2),paint);paint.setStyle(android.graphics.Paint.Style.FILL);paint.setTextAlign(android.graphics.Paint.Align.CENTER);paint.setTextSize(dp(11));canvas.drawText(label,cx,cy+dp(38),paint);
    }
    @Override public void setAlpha(int alpha){}@Override public void setColorFilter(android.graphics.ColorFilter filter){}@Override public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
  }

  private String selectionScope(){return api==null?"":api.scope();}
  private void saveSelection(){SelectionDraft.save(this,"pt",selectionScope(),selected.values(),choosing);}
  private void restoreSelection(){JSONObject draft=SelectionDraft.load(this,"pt",selectionScope());JSONArray items=draft.optJSONArray("items");if(items!=null)for(int i=0;i<items.length();i++){JSONObject item=items.optJSONObject(i);if(item!=null&&!item.optString("site").isEmpty()&&!item.optString("id").isEmpty())selected.put(item.optString("site")+":"+item.optString("id"),item);}choosing=draft.optBoolean("choosing")||!selected.isEmpty();}
  private void confirmClearSelection(){if(selected.isEmpty()){choosing=false;renderRows();return;}new SuiteDialog.Builder(this).setTitle("清空已选资源？").setMessage("将取消已勾选的 "+selected.size()+" 项。翻页和刷新不会清空选择。").setNegativeButton("保留",null).setPositiveButton("清空已选",(d,w)->{selected.clear();choosing=false;saveSelection();renderRows();}).show();}
  private void select(String key, JSONObject item, boolean checked) {
    if (!checked) selected.remove(key);
    else if (selected.size() < 50 || selected.containsKey(key)){try{JSONObject snapshot=new JSONObject(item.toString());snapshot.put("site",item.optString("site",site));selected.put(key,snapshot);}catch(JSONException ignored){}}
    else Toast.makeText(this, "每批最多 50 项", Toast.LENGTH_SHORT).show();
    saveSelection();renderSelection();
  }
  private void renderSelection() {
    actions.removeAllViews();
    if (!choosing&&selected.isEmpty()) return;
    if(!selected.isEmpty()){
      long bytes=0;int known=0;HashSet<String> sources=new HashSet<>();
      for(JSONObject picked:selected.values()){
        sources.add(picked.optString("site",site));
        long size=picked.optLong("size_bytes",picked.optLong("size",0));
        if(size<=0){
          String value=picked.optString("size").toUpperCase(Locale.ROOT);
          java.util.regex.Matcher m=java.util.regex.Pattern.compile("([0-9.]+) *([KMGT])I?B").matcher(value);
          if(m.find())try{size=(long)(Double.parseDouble(m.group(1))*Math.pow(1024,1+"KMGT".indexOf(m.group(2))));}catch(NumberFormatException ignored){}
        }
        if(size>0){known++;bytes+=size;}
      }
      TextView count=option(sources.size()+" 个站点 · "+selected.size()+" 项"+
          (known>0?(known<selected.size()?" · 已知 ":" · 共 ")+android.text.format.Formatter.formatFileSize(this,bytes):"")+"   ›",()->{
        StringBuilder lines=new StringBuilder();for(JSONObject item:selected.values())lines.append(siteName(item.optString("site",site))).append(" · ").append(VersionCompare.size(this,item)).append("\n").append(item.optString("title")).append("\n\n");
        new SuiteDialog.Builder(this).setTitle("已选资源").setMessage(lines.toString().trim()).setPositiveButton("关闭",null).show();
      });count.setTag("pt-selection-total");actions.addView(count);
    }
    LinearLayout bar = new LinearLayout(this);
    bar.addView(button(choosing?"退出多选":"继续多选", () -> { choosing = !choosing;saveSelection(); renderRows(); }), new LinearLayout.LayoutParams(0, dp(48), 1));
    Button download=button("下载所选（" + selected.size() + "）", () -> confirmDownload(new ArrayList<>(selected.values())));
    ActionButtons.apply(download,true);download.setEnabled(!selected.isEmpty()&&!posting);
    bar.addView(download,new LinearLayout.LayoutParams(0,dp(48),1.6f));
    Button clear=button("清空已选",this::confirmClearSelection);clear.setTag("pt-selection-clear");bar.addView(clear,1,new LinearLayout.LayoutParams(0,dp(48),1));for(int i=0;i<bar.getChildCount();i++){View v=bar.getChildAt(i);v.setPadding(dp(3),0,dp(3),0);if(i>0)((LinearLayout.LayoutParams)v.getLayoutParams()).leftMargin=dp(6);}
    bar.setPadding(dp(8),0,dp(8),dp(6));actions.addView(bar);
  }

  private void showDetail(JSONObject item) {
    String source=item.optString("site",site);
    if("mteam".equals(source)){startActivity(new Intent(this,MainActivity.class).putExtra("search_resource_id",item.optString("id")));return;}
    if ("ourbits".equals(source)||"hdfans".equals(source)) {
      status.setText("正在读取资源详情…");
      request(() -> api.call("/pt/"+source+"/detail/" + item.getString("id"), null), data -> {
        JSONObject detail=new JSONObject(item.toString());JSONObject fetched=data.getJSONObject("item");Iterator<String> keys=fetched.keys();while(keys.hasNext()){String key=keys.next();if(!fetched.isNull(key)&&!fetched.optString(key).isEmpty())detail.put(key,fetched.get(key));}detail.put("site",source);detailDialog(detail);
      });
    } else detailDialog(item);
  }
  private void detailDialog(JSONObject item) {
    String description = item.optString("description", item.optString("subtitle"));
    new SuiteDialog.Builder(this).setTitle(item.optString("title", "资源详情"))
        .setMessage(siteName(item.optString("site",site))+" · "+VersionCompare.size(this,item)+" · "+item.optString("seeders","—")+" 做种\n"+VersionCompare.line(item)+"\n\n"+description)
        .setNegativeButton("关闭", null)
        .setPositiveButton("下载到主下载器", (d, w) -> confirmDownload(Collections.singletonList(item))).show();
  }

  private void confirmDownload(List<JSONObject> items) {
    if (items.isEmpty()) return;
    if(posting){status.setText("本批正在提交，请稍候");return;}
    if (directories.length() == 0) { status.setText("主下载器目录尚未就绪，请重新连接"); return; }
    LinearLayout box = column();
    Spinner picker = new SuiteSpinner(this);
    ArrayList<String> names = new ArrayList<>();
    for (int i = 0; i < directories.length(); i++) {
      JSONObject dir = directories.optJSONObject(i); names.add(dir.optString("name") + " · " + dir.optString("path"));
    }
    boolean adults = true;
    for (JSONObject item : items) adults &= item.optBoolean("is_adult");
    final boolean allAdult = adults;
    java.util.Set<String> sources=new java.util.HashSet<>();for(JSONObject item:items)sources.add(item.optString("site",site));final String batchSite=sources.size()==1?sources.iterator().next():"all";
    picker.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
    box.addView(text(items.size() + " 项提交到主下载器，NAS 接收后后台执行", 13));
    if (allAdult) box.addView(text("固定保存到学习资料 /study", 13));
    else {
      int count=0;for(JSONObject item:items)if(item.optBoolean("is_adult"))count++;
      if(count>0)box.addView(text(count+" 项固定到学习资料 /study，其余 "+(items.size()-count)+" 项保存至",13));
      box.addView(picker);
    }
    new SuiteDialog.Builder(this).setTitle("确认下载").setView(box).setNegativeButton("取消", null)
      .setPositiveButton("确认提交", (d, w) -> {
        if(posting)return;
        String dir = allAdult ? "study" : directories.optJSONObject(picker.getSelectedItemPosition()).optString("id");
        submitBatch(new ArrayList<>(items),batchSite,dir);
      }).show();
  }
  private void submitBatch(List<JSONObject> frozen,String source,String directory){
    final ApiClient client=api;
    final String fallback=site;
    posting=true;status.setText("正在交给 NAS…");
    worker.execute(()->{
      BatchJournal j=null;String id="";
      try{
        JSONArray batch=BatchJournal.compact(frozen,fallback);
        j=new BatchJournal(this);
        BatchJournal.Reservation token=j.prepare(batch,source,directory);
        if(!token.fresh){
          final BatchJournal history=j;
          runOnUiThread(()->{
            posting=false;if(isDestroyed()||isFinishing())return;
            if(mode.isEmpty()||"search".equals(mode))renderSelection();
            status.setText("该清单已有待确认记录，正在核对原请求");
            if(foreground)history.read(this,token.id);
          });return;
        }
        id=token.id;
        JSONObject payload=json("batch_id",id,"site",source,"items",batch,"directory_id",directory);
        JSONObject ack=client.call("/pt/download-batches",payload);
        if(!id.equals(ack.optString("batch_id",id))||ack.optInt("total",-1)!=batch.length())
          throw new java.io.IOException("回执与本次请求不符");
        j.mark(id,"NAS 已接收 · 等待主下载器",true);
        final String receipt=id;final BatchJournal history=j;
        runOnUiThread(()->{
          posting=false;if(isDestroyed()||isFinishing())return;
          for(JSONObject sent:frozen){
            String key=sent.optString("site",fallback)+":"+sent.optString("id");
            if(selected.get(key)==sent)selected.remove(key);
          }
          choosing=!selected.isEmpty();saveSelection();
          if(mode.isEmpty()||mode.equals("search"))renderRows();
          status.setText("NAS 已接收 "+batch.length()+" 项 · 可在下载记录核对");
          if(foreground)new SuiteDialog.Builder(this).setTitle("NAS 已接收")
            .setMessage("可关闭 App，NAS 会继续处理。主下载器的添加结果可在下载记录查看。")
            .setNegativeButton("关闭",null).setPositiveButton("查看结果",(d,w)->history.read(this,receipt)).show();
        });
      }catch(Exception e){
        boolean rejected=e instanceof ApiClient.Failure&&!((ApiClient.Failure)e).uncertain
            &&((ApiClient.Failure)e).status>=400&&((ApiClient.Failure)e).status<500;
        if(j!=null&&!id.isEmpty())j.mark(id,rejected?"提交被拒绝":"提交待确认",!rejected);
        runOnUiThread(()->{
          posting=false;if(isDestroyed()||isFinishing())return;
          if(mode.isEmpty()||"search".equals(mode))renderSelection();
          status.setText(ConnectionIssue.message(e)+" · 已保留选择");
          if(foreground)new SuiteDialog.Builder(this).setTitle(rejected?"未提交":"请核对提交记录")
              .setMessage(ConnectionIssue.message(e)+"\n已保留选择。核对时不会重新添加。")
              .setPositiveButton("查看记录",(d,w)->BatchJournal.show(this)).setNegativeButton("关闭",null).show();
        });
      }
    });
  }

  private void loadStatus() {
    pendingCommand = getPreferences(0).getString("command:" + site, "");
    status.setText("正在读取 " + name() + " 状态…");
    final String active = site;
    request(() -> api.call("/pt/" + active + ("hdfans".equals(active)&&"brush".equals(mode)?"/brush-status":"/status"), null), result -> {
      siteStatus = result.getJSONObject("data"); showStatus();
      status.setText(name() + " · 已更新");
    });
  }
  private void showStatus() {
    body.removeAllViews(); actions.removeAllViews();
    if ("brush".equals(mode)) {
      JSONObject transfer = siteStatus.optJSONObject("transfer");
      JSONObject policy = siteStatus.optJSONObject("policy");
      if (policy == null) { status.setText("刷流设置暂不可用"); return; }
      if (transfer != null) body.addView(text("上传 " + android.text.format.Formatter.formatFileSize(this, transfer.optLong("upload_bps"))
          + "/s · 下载 " + android.text.format.Formatter.formatFileSize(this, transfer.optLong("download_bps"))
          + "/s\n任务 " + transfer.optInt("torrents"), 14));
      body.addView(text("站点连接 " + siteStatus.optString("site_status", "未知") + "\n最近异常 " + siteStatus.optString("error", "无"), 12));
      body.addView(button(policy.optBoolean("enabled") ? "暂停自动刷流" : "启用自动刷流",
          () -> sendControl(json("action", "brush", "enabled", !policy.optBoolean("enabled")))));
      JSONObject capabilities=siteStatus.optJSONObject("capabilities");
      if(capabilities==null||capabilities.optBoolean("rotation")) body.addView(button(policy.optBoolean("rotation_enabled") ? "关闭换血" : "启用换血",
          () -> sendControl(json("action", "brush", "rotation_enabled", !policy.optBoolean("rotation_enabled")))));
      if(capabilities==null||capabilities.optBoolean("check")) body.addView(button("立即检查一次", () -> sendControl(json("action", "check"))));
      body.addView(text("种子预算 " + android.text.format.Formatter.formatFileSize(this, policy.optLong("budget_bytes"))
          + "\n最少剩余空间 " + android.text.format.Formatter.formatFileSize(this, policy.optLong("reserve_bytes"))
          + "\n最多任务 " + policy.optInt("max_torrents") + " 项"
          + "\n下载并发上限 " + policy.optInt("max_downloads") + " 项"
          + "\n只选免费资源，保留 H&R、稀缺种及未完成任务保护。", 12));
      if(!siteStatus.optString("details").isEmpty()) body.addView(text(siteStatus.optString("details"),13));
    } else {
      JSONObject settings = "ourbits".equals(site) ? siteStatus.optJSONObject("attendance_settings") : siteStatus;
      if (settings == null) settings = new JSONObject();
      SiteAttendance result=SiteAttendance.read(site,siteStatus);
      TextView summary=text(result.detail,14);summary.setTag("site-attendance-summary");
      summary.setTextColor(result.confirmed?palette.success:palette.ink);
      summary.setPadding(0,dp(8),0,dp(8));body.addView(summary);
      JSONObject outcome=siteStatus.optJSONObject("ourbits".equals(site)?"attendance":"result");
      if(outcome!=null&&!result.confirmed){
        String message=outcome.optString("message","").trim();
        if(!message.isEmpty()&&!message.equals("null"))body.addView(text("上次执行信息 · "+message,12));
      }
      Switch enabled = new Switch(this); enabled.setText("mteam".equals(site) ? "每日 API 检查与保活提醒" : "每日自动签到");
      enabled.setTextColor(palette.ink); enabled.setChecked(settings.optBoolean("enabled")); body.addView(enabled);
      EditText time = new EditText(this); time.setSingleLine(); time.setText(settings.optString("time", "08:10"));
      time.setTextColor(palette.ink); time.setHint("每日时间 HH:mm"); body.addView(time);
      body.addView(button("保存设置", () -> sendControl(json("action", "settings", "enabled", enabled.isChecked(), "time", time.getText().toString().trim()))));
      body.addView(button("mteam".equals(site) ? "立即检查" : "立即签到", () -> sendControl(json("action", "attendance"))));
    }
    body.addView(button("刷新状态", this::loadStatus));
    String previousCommand = getPreferences(0).getString("command:" + site, "");
    if (!previousCommand.isEmpty()) body.addView(button("核对上次操作", () -> pollCommand(previousCommand)));
    body.addView(button("返回站点资源",this::onBackPressed));
  }

  private JSONObject json(Object... values) {
    JSONObject data = new JSONObject();
    try { for (int i = 0; i < values.length; i += 2) data.put((String)values[i], values[i + 1]); }
    catch (JSONException error) { throw new IllegalArgumentException(error); }
    return data;
  }
  private void sendControl(JSONObject body) {
    if (!pendingCommand.isEmpty()) { status.setText("正在核对上次操作"); pollCommand(pendingCommand); return; }
    String rid = UUID.randomUUID().toString();
    final String active = site;
    try { body.put("request_id", rid); } catch (JSONException error) { return; }
    pendingCommand = rid; status.setText("正在提交…");
    getPreferences(0).edit().putString("command:" + site, rid).apply();
    request(() -> api.call("/pt/" + active + "/control", body), data -> {
      status.setText("NAS 已接收操作"); pollCommand(rid);
    });
  }
  private void pollCommand(String rid) {
    final String active = site;
    request(() -> api.call("/pt/" + active + "/commands/" + rid, null), data -> {
      if(!pendingCommand.isEmpty()&&!pendingCommand.equals(rid))return;
      String state = data.getJSONObject("command").optString("state");
      if ("complete".equals(state) || "failed".equals(state)) {
        pendingCommand = "";
        getPreferences(0).edit().remove("command:" + site).apply();
        if ("complete".equals(state)) loadStatus();
        else status.setText("操作失败，请刷新状态后重试");
      } else {
        pendingCommand=rid;status.setText("NAS 正在执行…");
        clock.postDelayed(() -> { if (foreground&&!isFinishing() && !isDestroyed() && active.equals(site)&&rid.equals(pendingCommand)) pollCommand(rid); }, 2000);
      }
    });
  }
  @Override public void onBackPressed() {
    if (choosing&&(mode.isEmpty()||"search".equals(mode))) { choosing = false;saveSelection();renderRows(); }
    else if (!mode.isEmpty()) {
      if(browseSite==null && getIntent().hasExtra("mode")){finish();return;}
      restoreBrowse(browseSite==null?site:browseSite);
    }
    else super.onBackPressed();
  }
  @Override protected void onDestroy() {
    leaveCatalog();imageTransport.dispatcher().cancelAll(); clock.removeCallbacksAndMessages(null); worker.shutdown();covers.shutdownNow(); super.onDestroy();
  }
  @Override protected void onPause(){foreground=false;saveSelection();visibleCoverKeys=Collections.emptySet();clock.removeCallbacks(visibleCovers);super.onPause();}
  @Override protected void onResume() {
    super.onResume();foreground=true;
    if(!pendingCommand.isEmpty()&&("brush".equals(mode)||"signin".equals(mode)))pollCommand(pendingCommand);
    if(status!=null&&!presentation.equals(SuiteTheme.signature(this))){palette=SuiteTheme.get(this);SuiteTheme.applyWindow(this);render();loadSite();renderRows();}
    if(resourceScroll!=null)resourceScroll.post(visibleCovers);
    if (status != null && directories.length() == 0 && !busy) connect();
  }
}
