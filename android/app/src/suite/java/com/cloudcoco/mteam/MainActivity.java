package com.cloudcoco.mteam;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.net.URLEncoder;
import java.util.*;
import java.util.concurrent.*;
import okhttp3.*;
import org.json.*;

public final class MainActivity extends Activity {
  private int INK, BLUE, MUTED, BG;
  private SuiteTheme.Palette palette;
  private String appearance = "";
  private LinearLayout suiteNav;
  private void readAppearance() {
    palette = SuiteTheme.get(this); INK = palette.ink; BLUE = palette.accent;
    MUTED = palette.muted; BG = palette.bg; appearance = SuiteTheme.signature(this);
  }
  private String pausedSession250;
  @Override protected void onResume() {
    super.onResume(); downloadResumed=true;
    if(sessions!=null&&pausedSession250!=null&&!pausedSession250.equals(sessions.load())){pausedSession250=null;reloadChangedSession250();return;}
    refreshAppearance(); scheduleDownloadRefresh(); retryMissingImages();
  }
  private final android.os.Handler downloadClock=new android.os.Handler(android.os.Looper.getMainLooper());
  private boolean downloadResumed, downloadScrolling;
  private Runnable downloadRefresh;
  private final Runnable downloadTick=new Runnable(){public void run(){
    if(downloadVisible() && !downloadScrolling && !getWindow().getDecorView().hasWindowFocus()) { scheduleDownloadRefresh(); return; }
    if(downloadVisible() && !downloadScrolling && downloadRefresh!=null)downloadRefresh.run();
    scheduleDownloadRefresh();
  }};
  private boolean downloadVisible(){return downloadResumed && tab==3 && !detail && content!=null && tabs[3]!=null && tabs[3].getParent()==content;}
  private void scheduleDownloadRefresh(){downloadClock.removeCallbacks(downloadTick);if(downloadVisible())downloadClock.postDelayed(downloadTick,5000);}
  @Override protected void onPause(){downloadResumed=false;downloadScrolling=false;downloadClock.removeCallbacks(downloadTick);if(pager!=null)pager.cancel();saveViewState250();if(sessions!=null)pausedSession250=sessions.load();super.onPause();}
  @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&downloadVisible()&&applyDeferredDownload250!=null)applyDeferredDownload250.run();}
  @Override public void onConfigurationChanged(android.content.res.Configuration config) {
    super.onConfigurationChanged(config); refreshAppearance();
  }
  void refreshAppearance() {
    if (!appearance.equals(SuiteTheme.signature(this))) {
      SuiteTheme.Palette previous = palette;
      SuiteTheme.prepare(this); readAppearance(); SuiteTheme.applyWindow(this);
      MteamAppearance.refresh(shell, previous, palette);
      if(shell!=null)shell.setBackground(SuiteTheme.backdrop(this));
      for (View cached : tabs) MteamAppearance.refresh(cached, previous, palette);
      if (forums != null) forums.refreshAppearance(previous, palette);
      if (actresses != null) actresses.refreshAppearance(previous, palette);
      for (int i = 0; i < 2; i++) if (tabs[i] != null) {
        View old = tabs[i]; int y = lists[i].scroll == null ? 0 : lists[i].scroll.getScrollY();
        captureDraft(lists[i]); tabs[i] = buildList(i);
        if (old.getParent() == content) { content.removeView(old); content.addView(tabs[i], new LinearLayout.LayoutParams(-1, -1)); }
        final ScrollView sc = lists[i].scroll; sc.post(() -> sc.scrollTo(0, y));
      }
      if (bootstrap != null && tab < 2 && !detail && !actressesShown) bindSearch(tab);
      if(searchShown)openResourceSearch();
      if(tabs[4]!=null){View old=tabs[4];int y=((ScrollView)old).getScrollY();tabs[4]=buildMe();if(old.getParent()==content){content.removeView(old);content.addView(tabs[4],new LinearLayout.LayoutParams(-1,-1));}tabs[4].post(()->((ScrollView)tabs[4]).scrollTo(0,y));}
      updateModuleNav(); updateSuiteNav();SuiteTheme.applyWindow(this);
    }
  }
  private void updateSuiteNav() {
    if (suiteNav == null || shell == null) return;
    shell.removeView(suiteNav); suiteNav = SuiteTheme.navigation(this, tab == 3 ? "downloads" : "mteam"); shell.addView(suiteNav);
  }
  private final ExecutorService executor = Executors.newFixedThreadPool(3);
  private PosterLoader posters;
  private DownloadCoverLoader downloadCovers;
  private final OkHttpClient images = ImageRequests.client();
  private final android.util.LruCache<String, Bitmap> imageCache =
      new android.util.LruCache<String, Bitmap>(16 * 1024) {
        protected int sizeOf(String k, Bitmap b) {
          return b.getByteCount() / 1024;
        }
      };
  private ApiClient api;
  private SessionStore sessions;
  private JSONObject bootstrap;
  private LinearLayout shell, content, nav, searchArea;
  private final View[] tabs = new View[5];
  private ForumBrowser forums;
  private ActressBrowser actresses;
  private boolean actressesShown;
  private String ptSection="";
  private boolean searchShown, restoreSearch; private int searchTab;
  private InteractivePager pager;
  private ResourcePresenceLoader resourcePresence;
  private java.util.function.IntConsumer downloadSelectFilter;
  private Dialog commentsDialog;
  private int tab = 0, generation = 0;
  private int downloadFilter = 0;
  private String homeTaskDetail="";
  private String downloadQuery="",downloadSource="",downloadSort="original",pendingDownloadHash="";
  private String downloaderId="1";
  private final Set<String> selectedDownloads=new LinkedHashSet<>();
  private Runnable selectionChanged, saveDownloadPosition, applyDeferredDownload250;
  private ListView activeDownloadList;
  private TextView submissionStatus;
  private Button submissionRecovery;
  private String submissionMessage="";
  private Runnable downloadFocus;
  private FrameLayout downloadPages;
  private java.util.function.IntFunction<View> downloadPreview;
  private boolean detail = false, submitting = false;
  private int detailVersion = 0;
  private String pendingSearchDetail="";private boolean returnToSearch;
  private boolean detailLoading;
  private String detailId = "";
  private Button detailRefresh;
  private RichContentView richView;
  private TextView heading;
  private final ListState[] lists = {new ListState(), new ListState()};

  private static final class BrowseRun {volatile boolean cancelled;volatile okhttp3.Call call;void cancel(){cancelled=true;if(call!=null)call.cancel();}}
  private static final class ListState {
     BrowseRun searchRun;boolean searchSubmitted;Button stopSearch,contentType,returnAll;
    JSONArray rows = new JSONArray();
    String query = "", category = "", sort = "created", direction = "desc", contentFilter="all";
    String draft = ""; int selectionStart, selectionEnd; EditText input;
    ScrollView scroll;
    boolean free = false, more = false, busy = false, replacementPending = false;
    int page = 0, version = 0; int restoreY=-1;
    LinearLayout items;
    TextView status;
    final ResourceBatch batch = new ResourceBatch();
  }

  static final class ResourceBatch {
    final LinkedHashMap<String, JSONObject> selected = new LinkedHashMap<>();
    LinearLayout bar;
    Runnable redraw;
    boolean choosing, hasRows;
    String summary = "", report = "";
  }

  private static final class ResourceBatchRun {
    final ResourceBatch owner;
    final List<JSONObject> items;
    final String directory;
    final StringBuilder report = new StringBuilder();
    int next, added, exists, failed;
    ResourceBatchRun(ResourceBatch owner, String directory) {
      this.owner = owner;
      this.directory = directory;
      this.items = new ArrayList<>(owner.selected.values());
    }
  }

  private ResourceBatchRun resourceBatchRun;

  interface Work {
    JSONObject run(ApiClient client) throws Exception;
  }

  interface Done {
    void run(JSONObject data) throws Exception;
  }

  @Override
  public void onCreate(Bundle b) {
    SuiteTheme.prepare(this);
    super.onCreate(b);
    readAppearance(); SuiteTheme.applyWindow(this);
    sessions = new SessionStore(this);
    String base = getPreferences(0).getString("origin", ApiClient.DEFAULT_ORIGIN);
    try {
      api = new ApiClient(sessions, base);
    } catch (Exception e) {
      api = new ApiClient(sessions, ApiClient.DEFAULT_ORIGIN);
    }
    restoreViewState250();
    if (b != null) {
      returnToSearch=b.getBoolean("returnToSearch");pendingSearchDetail=b.getString("searchDetail", "");
      tab = b.getInt("tab", 0);restoreSearch=b.getBoolean("searchShown");searchTab=b.getInt("searchTab",0);
      ptSection=b.getString("ptSection","");downloadFilter = Math.max(0, Math.min(3, b.getInt("downloadFilter", 0)));downloaderId=DownloadScope250.valid(b.getString("downloaderId","1"));
      downloadQuery=b.getString("downloadQuery","");downloadSource=b.getString("downloadSource","");downloadSort=b.getString("downloadSort","original");
      for (int i = 0; i < 2; i++) {
        ListState s = lists[i];
        try {
          s.rows = new JSONArray(b.getString("rows" + i, "[]"));
        } catch (Exception ignored) {
        }
        s.page = b.containsKey("rows" + i) ? b.getInt("page" + i) : 0;
        s.query = b.getString("q" + i, "");
        s.draft = b.getString("draft" + i, s.query); s.selectionStart = b.getInt("selectionStart" + i, s.draft.length()); s.selectionEnd=b.getInt("selectionEnd" + i,s.selectionStart);
        s.sort = b.getString("sort" + i, "created"); s.direction = b.getString("direction" + i, "desc");
        s.category = b.getString("cat" + i, "");
        s.contentFilter = MteamContentType.filter(b.getString("contentFilter" + i, "all"));
        s.free = b.getBoolean("free" + i);
        s.more = b.containsKey("rows" + i) && b.getBoolean("more" + i);
      }
    }
    consumeSuiteDestination();
    loading();
    if ("unconfigured.invalid".equals(api.origin.host())) login(); else loadBootstrap();
  }

  private void consumeSuiteDestination() {
    String incoming=getIntent().getStringExtra("search_resource_id");if(incoming!=null&&incoming.matches("[0-9]{1,20}")){pendingSearchDetail=incoming;returnToSearch=true;getIntent().removeExtra("search_resource_id");if(bootstrap!=null){openDetail(incoming);pendingSearchDetail="";}return;}
    String focusHash=getIntent().getStringExtra("existing_task_hash");
    String rawDownloader=getIntent().getStringExtra("existing_downloader_id");
    String homeHash=getIntent().getStringExtra("studio_task_detail");
    getIntent().removeExtra("studio_task_detail");
    homeTaskDetail="1".equals(rawDownloader)&&homeHash!=null&&homeHash.matches("(?i)[a-f0-9]{40}|[a-f0-9]{64}")?homeHash:"";
    if(rawDownloader!=null&&!Arrays.asList("1","2","3","4").contains(rawDownloader)){Toast.makeText(this,"无法确认链接所属下载器",Toast.LENGTH_LONG).show();return;}
    if(rawDownloader!=null||focusHash!=null){String incomingDownloader=DownloadScope250.valid(rawDownloader);if(!incomingDownloader.equals(downloaderId)){saveViewState250();downloaderId=incomingDownloader;restoreDownloadView250();tabs[3]=null;selectedDownloads.clear();}getIntent().removeExtra("existing_downloader_id");}
    if(getIntent().hasExtra("existing_download_filter")){pendingDownloadHash="";downloadFilter=Math.max(0,Math.min(2,getIntent().getIntExtra("existing_download_filter",2)));downloadQuery="";downloadSource="";tabs[3]=null;getIntent().removeExtra("existing_download_filter");}
    if(focusHash!=null&&focusHash.matches("(?:[a-fA-F0-9]{40}|[a-fA-F0-9]{64})")){pendingDownloadHash=focusHash.toLowerCase(Locale.ROOT);getIntent().removeExtra("existing_task_hash");downloadFilter=2;downloadQuery=pendingDownloadHash;downloadSource="";}
    boolean rebuildSection=!ptSection.isEmpty();String destination = getIntent().getStringExtra(SuiteNavigation.DESTINATION);if(focusHash!=null||rawDownloader!=null)destination="downloads";
    if("actresses".equals(destination)||"forums".equals(destination)){
      ptSection=destination;getIntent().removeExtra(SuiteNavigation.DESTINATION);tab="forums".equals(destination)?2:0;
      if(bootstrap!=null&&content!=null)home();return;
    }
    if(destination!=null)ptSection="";
    if ("downloads".equals(destination) || "resources".equals(destination)||"account".equals(destination)) {
      getIntent().removeExtra(SuiteNavigation.DESTINATION);
      tab = "downloads".equals(destination) ? 3 : "account".equals(destination)?4:0;
      if (bootstrap != null && content != null) {if(rebuildSection){tabs[3]=null;home();}else switchTab(tab);if(tab==3&&downloadFocus!=null)downloadFocus.run();}
    }
  }

  @Override protected void onNewIntent(Intent intent) {
    super.onNewIntent(intent);
    setIntent(intent);
    consumeSuiteDestination();
  }

  @Override
  protected void onSaveInstanceState(Bundle b) {
    super.onSaveInstanceState(b);
    b.putBoolean("returnToSearch",returnToSearch);b.putString("searchDetail",returnToSearch && detail ? detailId : pendingSearchDetail);
    b.putString("ptSection",ptSection);b.putInt("tab", tab);b.putBoolean("searchShown",searchShown);b.putInt("searchTab",searchTab);
    b.putString("downloaderId",downloaderId);b.putInt("downloadFilter", downloadFilter);b.putString("downloadQuery",downloadQuery);b.putString("downloadSource",downloadSource);b.putString("downloadSort",downloadSort);
    for (int i = 0; i < 2; i++) {
      ListState s = lists[i];
      boolean savedRows = !s.replacementPending && s.rows.toString().length() < 200000;
      if (savedRows) b.putString("rows" + i, s.rows.toString());
      b.putInt("page" + i, savedRows ? s.page : 0);
      captureDraft(s); b.putString("draft"+i,s.draft); b.putInt("selectionStart"+i,s.selectionStart); b.putInt("selectionEnd"+i,s.selectionEnd);
      b.putString("q" + i, s.query);
      b.putString("sort" + i, s.sort); b.putString("direction" + i, s.direction);
      b.putString("cat" + i, s.category);
      b.putString("contentFilter" + i, s.contentFilter);
      b.putBoolean("free" + i, s.free);
      b.putBoolean("more" + i, savedRows && s.more);
    }
  }

  private int dp(int n) {
    return Math.round(n * getResources().getDisplayMetrics().density);
  }

  private LinearLayout column() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  private LinearLayout row() {
    LinearLayout l = new LinearLayout(this);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  private GradientDrawable bg(int color, int radius) {
    if(!"classic".equals(palette.skin))return SuiteTheme.shape(this,color,radius);
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(dp(radius));
    return d;
  }

  private TextView text(String s, int size, int color) {
    TextView t = new TextView(this);
    t.setText(s);
    t.setTextSize(size);
    t.setTextColor(color);
    t.setPadding(0, dp(4), 0, dp(4));
    return t;
  }

  private Button button(String label, Runnable run) {
    Button b = new Button(this); b.setText(label); b.setAllCaps(false);
    MteamAppearance.flatButton(b); b.setOnClickListener(v -> run.run()); return b;
  }

  private void root() {
    if(pager!=null)pager.cancel();
    suiteNav = null;
    shell = column();
    shell.setBackground(SuiteTheme.backdrop(this));
    shell.setPadding(0,0,0,0);
    shell.setOnApplyWindowInsetsListener(
        (v, in) -> {
          v.setPadding(
              0, in.getSystemWindowInsetTop(), 0, in.getSystemWindowInsetBottom());
          return in;
        });
    
    setContentView(shell);
    shell.requestApplyInsets();
  }

  private void loading() {
    root();
    shell.addView(text("馒头口袋", 28, BLUE));
    shell.addView(text("正在连接你的 NAS…", 14, MUTED));
    shell.addView(new ProgressBar(this));
  }

  void request(Work work, Done done, Runnable failure) {
    request(work, done, failure, true);
  }

  private void request(Work work, Done done, Runnable failure, boolean returnToLogin) {
    request(work, done, failure, returnToLogin, () -> true);
  }

  private void request(Work work, Done done, Runnable failure, boolean returnToLogin, java.util.function.BooleanSupplier current) {
    request(work,done,failure,returnToLogin,current,false);
  }
  private void request(Work work, Done done, Runnable failure, boolean returnToLogin, java.util.function.BooleanSupplier current, boolean quiet) {
    int epoch = generation;
    ApiClient captured = api;
    executor.execute(
        () -> {
          try {
            JSONObject result = work.run(captured);
            runOnUiThread(
                () -> {
                  if (isFinishing() || epoch != generation || !current.getAsBoolean()) return;
                  try {
                    done.run(result);
                  } catch (Exception e) {
                    if(!quiet)error(e);
                    if (failure != null) failure.run();
                  }
                });
          } catch (Exception e) {
            runOnUiThread(
                () -> {
                  if (isFinishing() || epoch != generation || !current.getAsBoolean()) return;
                  if (returnToLogin
                      && e instanceof ApiClient.Failure
                      && ((ApiClient.Failure) e).status == 401) {
                    generation++;
                    login();
                    return;
                  }
                  if(!quiet)error(e);
                  if (failure != null) failure.run();
                });
          }
        });
  }

  private void error(Exception e) {
    new com.cloudcoco.mteam.SuiteDialog.Builder(this)
        .setTitle("暂时无法完成")
        .setMessage(ConnectionIssue.message(e))
        .setPositiveButton("知道了", null)
        .show();
  }

  private void loadBootstrap() {
    request(
        client -> client.call("/bootstrap", null),
        data -> {
          String nextIdentity=receiptScope250(api.origin.toString(),accountKey250(data));
          String previousIdentity=getPreferences(0).getString("verified_account_scope250","");
          bootstrap = data;
          if(!nextIdentity.equals(previousIdentity)){
            generation++;SuiteNotifications.resetObservations(this);clearDownloadSession250();Arrays.fill(tabs,null);
            for(ListState state:lists){state.version++;state.rows=new JSONArray();state.page=0;state.busy=false;state.replacementPending=false;}
            restoreDownloadView250();if(!pendingDownloadHash.isEmpty()){downloadFilter=2;downloadQuery=pendingDownloadHash;downloadSource="";}
          }
          getPreferences(0).edit().putString("verified_account_scope250",nextIdentity).apply();
          submissionMessage=getPreferences(0).contains(receiptKey250("pending_submission"))?"上次提交等待确认 · 核对上次提交可恢复":"";
          api.csrf = data.getString("csrf");
          home();if(!pendingSearchDetail.isEmpty()){String id=pendingSearchDetail;pendingSearchDetail="";openDetail(id);}
        },
        () -> {
          shell.addView(
              button(
                  "重新连接",
                  () -> {
                    loading();
                    loadBootstrap();
                  }));
          shell.addView(button("更换账号或地址", this::login));
        });
  }

  private void login() {
    clearDownloadSession250();
    clearRichView();
    if (forums != null) { forums.dispose(); forums = null; }
    if (actresses != null) { actresses.dispose(); actresses = null; }
    actressesShown = false;
    if (commentsDialog != null) commentsDialog.dismiss();
    generation++;
    api.transport.dispatcher().cancelAll();
    submitting = false;
    for (ListState state : lists) {
      state.version++;
      state.rows = new JSONArray();
      state.page = 0;
      state.busy = false;
    }
    root();
    bootstrap = null;
    Arrays.fill(tabs, null);
    detail = false;
    ScrollView loginScroll = new ScrollView(this);
    LinearLayout loginForm = column();
    loginScroll.addView(loginForm);
    shell.addView(loginScroll, new LinearLayout.LayoutParams(-1, -1));
    shell = loginForm;
    heading = text("你好，欢迎回来", 26, INK);
    shell.addView(heading);
    shell.addView(text("连接 NAS，浏览馒头，把下载留给家里。", 14, MUTED));
    EditText host = input("NAS HTTPS 地址", false),
        user = input("NAS-tools 用户名", false),
        pass = input("NAS-tools 密码", true);
    host.setHint("https://nas.example.org");
    if (!"unconfigured.invalid".equals(api.origin.host())) host.setText(api.origin.toString());
    shell.addView(host);
    shell.addView(user);
    shell.addView(pass);
    TextView info = text("会话经 Android 安全密钥加密保存。密码不会保存。", 12, MUTED);
    shell.addView(info);
    Button go = button("连接并登录", () -> {});
    go.setOnClickListener(
        v -> {
          try {
            ApiClient.validateOrigin(host.getText().toString());
            if (user.getText().toString().trim().isEmpty() || pass.getText().length() == 0)
              throw new Exception("请输入用户名与密码");
            api.clear();SuiteNotifications.resetObservations(this);
            if(downloadCovers!=null){downloadCovers.close();downloadCovers=null;}
            api = new ApiClient(sessions, host.getText().toString());
            JSONObject body =
                new JSONObject()
                    .put("username", user.getText().toString().trim())
                    .put("password", pass.getText().toString());
            go.setEnabled(false);
            request(
                client -> client.call("/login", body),
                data -> {
                  SuiteNotifications.resetObservations(this);pass.setText("");
                  getPreferences(0).edit().putString("origin", api.origin.toString()).apply();
                  loading();
                  loadBootstrap();
                },
                () -> go.setEnabled(true),
                false);
          } catch (Exception e) {
            error(e);
          }
        });
    shell.addView(go);
  }

  private EditText input(String hint, boolean password) {
    EditText e = new EditText(this);
    e.setHint(hint); e.setTextColor(INK); e.setHintTextColor(MUTED);
    e.setTextSize(16);
    e.setSingleLine();
    e.setMinHeight(dp(52));
    e.setInputType(password ? 129 : 1);
    e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    if(!password && hint.contains("搜索")) ClearableSearch.attach(e);
    return e;
  }

  private void home() {
    if(!ptSection.isEmpty()){sectionHome();return;}
    root();
    heading = text("馒头 ▾",19,INK); heading.setOnClickListener(v -> SuiteNavigation.mteam(this));
    shell.addView(SuiteTheme.header(this,heading,this::onBackPressed,()->switchTab(4)));
    searchArea=row();
    content = column(); nav=row();
    nav.addView(compactButton("资源",()->switchTab(0)),new LinearLayout.LayoutParams(0,dp(48),1));
    nav.addView(compactButton("女优",this::openActresses),new LinearLayout.LayoutParams(0,dp(48),1));
    nav.addView(compactButton("论坛",()->switchTab(2)),new LinearLayout.LayoutParams(0,dp(48),1));
    View searchIcon=SuiteTheme.icon(this,1,"搜索馒头资源",this::openResourceSearch);searchIcon.setTag("resource-search");nav.addView(searchIcon,new LinearLayout.LayoutParams(dp(48),dp(48)));
    shell.addView(nav);
    shell.addView(searchArea,new LinearLayout.LayoutParams(-1,dp(48)));
    shell.addView(content, new LinearLayout.LayoutParams(-1, 0, 1));
    suiteNav = SuiteTheme.navigation(this, tab == 3 ? "downloads" : "mteam"); shell.addView(suiteNav);
    switchTab(tab);if(restoreSearch){restoreSearch=false;openResourceSearch();}
  }

  private void sectionHome(){
    root();heading=text("PT",25,INK);LinearLayout header=SuiteTheme.header(this,heading,this::finishSection,null);View more=header.findViewWithTag("header-more");if(more!=null)header.removeView(more);
    TextView station=SuiteTheme.text(this,"馒头",14,INK);ReferenceUi.chip(station,false);station.setOnClickListener(v->finishSection());header.addView(station,new LinearLayout.LayoutParams(-2,dp(36)));
    View menu=ReferenceUi.action(this,"more","馒头页面选项",()->new SuiteDialog.Builder(this).setTitle("馒头").setItems(new String[]{ptSection.equals("actresses")?"展示方式："+SuiteTheme.layoutLabel(this):"刷新版块","签到与设置","刷流控制"},(d,w)->{if(w==0){if(ptSection.equals("actresses"))DisplayModePicker.show(this,()->{if(actresses!=null)actresses.refreshLayout();});else if(forums!=null)forums.loadForums();}else if(w==1)startActivity(new Intent(this,PtActivity.class).putExtra("site","mteam").putExtra("mode","signin"));else startActivity(new Intent(this,MteamControlActivity.class));}).setNegativeButton("关闭",null).show());header.addView(menu,new LinearLayout.LayoutParams(dp(44),dp(48)));shell.addView(header);
    LinearLayout modes=row();modes.setTag("pt-section-tabs");modes.setPadding(dp(16),dp(8),dp(16),dp(12));for(String key:new String[]{"actresses","forums"}){Button chip=new Button(this);chip.setText(key.equals("actresses")?"女优":"论坛");chip.setTag("pt-section-"+key);ReferenceUi.chip(chip,key.equals(ptSection));chip.setOnClickListener(v->{ptSection=key;sectionHome();});LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(36),1);if(modes.getChildCount()>0)lp.leftMargin=dp(12);modes.addView(chip,lp);}shell.addView(modes);
    searchArea=row();nav=row();nav.setVisibility(View.GONE);content=column();content.setPadding(dp(12),0,dp(12),0);shell.addView(content,new LinearLayout.LayoutParams(-1,0,1));suiteNav=SuiteTheme.navigation(this,"mteam");shell.addView(suiteNav);
    if(ptSection.equals("actresses")){tab=0;showActressesContent();}else{tab=2;actressesShown=false;if(forums==null){forums=new ForumBrowser(this,api.origin.toString());forums.loadForums();}if(forums.getParent() instanceof ViewGroup)((ViewGroup)forums.getParent()).removeView(forums);content.addView(forums,new LinearLayout.LayoutParams(-1,-1));}
  }
  private void finishSection(){SuiteNavigation.mteam(this);finish();}
  private void switchTab(int n) {
    if(n==2&&ptSection.isEmpty()){ptSection="forums";sectionHome();return;}
    int old=actressesShown?1:tab==2?2:0;int next=n==2?2:n==0?0:old;
    UiMotion.swap(content,()->switchTabContent(n),Integer.compare(next,old));
  }
  private void switchTabContent(int n) {
    closeSearchInput();
    if (tab < 2) captureDraft(lists[tab]);
    actressesShown = false;
    clearRichView();
    detailVersion++;
    detail = false;
    tab = n;
    heading.setText(n == 3 ? "下载" : n == 4 ? "账户" : "馒头");
    searchArea.setVisibility(View.GONE);
    nav.setVisibility(n == 3 || n == 4 ? View.GONE : View.VISIBLE);
    if(n < 2) bindSearch(n);
    content.removeAllViews();
    View picker=shell.findViewWithTag("download-scope-selector");if(picker!=null)picker.setVisibility(n==3?View.VISIBLE:View.GONE);
    View searchIcon=shell.findViewWithTag("download-filter-toggle");if(searchIcon!=null)searchIcon.setVisibility(n==3?View.VISIBLE:View.GONE);
    heading.setLayoutParams(new LinearLayout.LayoutParams(n==3?-2:0,dp(48),n==3?0:1));
    heading.setClickable(n!=3);
    if (tabs[n] == null) {
      if (n == 2) {
        if (forums != null) forums.dispose();
        forums = new ForumBrowser(this, api.origin.toString());
        tabs[n] = forums;
        forums.loadForums();
      } else tabs[n] = n < 2 ? buildList(n) : n == 3 ? buildDownloads() : buildMe();
    }
    if(tabs[n].getParent() instanceof ViewGroup)((ViewGroup)tabs[n].getParent()).removeView(tabs[n]);content.addView(tabs[n], new LinearLayout.LayoutParams(-1, -1));
    retryMissingImages();
    updateSuiteNav();
    updateModuleNav();
    scheduleDownloadRefresh();
  }

  private void updateModuleNav() {
    if(nav==null)return; int selected=actressesShown?1:tab==2?2:0;
    for(int i=0;i<Math.min(3,nav.getChildCount());i++) MteamAppearance.tabButton((Button)nav.getChildAt(i),i==selected);
  }

  private void bindSearch(int index) { if(searchArea!=null)searchArea.setVisibility(View.GONE); }
  private void closeSearchInput() {
    if(!searchShown)return;
    ListState s=lists[searchTab];captureDraft(s);
    if(s.input!=null)((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(s.input.getWindowToken(),0);
    s.input=null;searchShown=false;
  }
  private void openResourceSearch() {UiMotion.swap(content,this::showResourceSearchContent,1);}
  private void showResourceSearchContent() {
    if(searchShown)closeSearchInput();searchTab=tab<2?tab:0;searchShown=true;
    ListState s=lists[searchTab];heading.setText("搜索馒头");nav.setVisibility(View.GONE);searchArea.setVisibility(View.GONE);content.removeAllViews();
    LinearLayout page=column();page.setPadding(dp(4),dp(14),dp(4),0);
    LinearLayout bar=row();bar.setBackground(bg(palette.surface2,14));bar.setPadding(dp(10),0,dp(4),0);
    bar.addView(MteamAppearance.searchIcon(this),new LinearLayout.LayoutParams(dp(20),dp(20)));
    EditText q=input("搜索馒头资源",false);q.setTextSize(15);q.setSingleLine();q.setBackground(null);q.setText(s.draft);q.setSelection(Math.min(s.selectionStart,s.draft.length()),Math.min(s.selectionEnd,s.draft.length()));q.setImeOptions(3);s.input=q;
    bar.addView(q,new LinearLayout.LayoutParams(0,dp(50),1));
    Runnable submit=()->{captureDraft(s);s.query=s.draft.trim();s.searchSubmitted=true;saveHistory(s.query);int target=searchTab;closeSearchInput();switchTab(target);loadList(s,true);};
    Button go=compactButton("搜索",submit);go.setTag("resource-search-submit");bar.addView(go,new LinearLayout.LayoutParams(dp(54),dp(50)));q.setOnEditorActionListener((v,action,event)->{submit.run();return true;});page.addView(bar);
    LinearLayout historyHeader=row();historyHeader.addView(DashboardUi.section(this,"最近搜索"),new LinearLayout.LayoutParams(0,-2,1));
    historyHeader.addView(compactButton("清除",()->{getPreferences(0).edit().remove("history").apply();openResourceSearch();}),new LinearLayout.LayoutParams(dp(48),dp(48)));page.addView(historyHeader);
    ScrollView historyScroll=new ScrollView(this);LinearLayout entries=column();historyScroll.addView(entries);page.addView(historyScroll,new LinearLayout.LayoutParams(-1,0,1));
    try {JSONArray history=new JSONArray(getPreferences(0).getString("history","[]"));for(int i=0;i<history.length();i++){final String term=history.optString(i);if(!term.trim().isEmpty()){LinearLayout historyRow=row();View entry=DashboardUi.action(this,term,"",1,false,()->{q.setText(term);submit.run();});historyRow.addView(entry,new LinearLayout.LayoutParams(0,-2,1));Button remove=compactButton("×",()->{removeHistory(term);entries.removeView(historyRow);if(entries.getChildCount()==0)entries.addView(text("搜索过的关键词会保留在这里",13,MUTED));});remove.setTextSize(20);remove.setContentDescription("删除搜索记录："+term);remove.setTag("delete-history-"+term);historyRow.addView(remove,new LinearLayout.LayoutParams(dp(48),dp(48)));entries.addView(historyRow);};}}catch(Exception ignored){}
    if(entries.getChildCount()==0)entries.addView(text("搜索过的关键词会保留在这里",13,MUTED));
    content.addView(page,new LinearLayout.LayoutParams(-1,-1));
  }
  private String sortCaption(ListState s) { return sortLabel(s.sort)+(s.direction.equals("desc")?" ↓":" ↑"); }
  private void sortMenu(ListState s,Button label) {
    PopupMenu menu=new com.cloudcoco.mteam.SuitePopup(this,label);String[] keys={"created","seeders","size","completed"};
    for(int i=0;i<keys.length;i++)menu.getMenu().add(0,i,0,sortLabel(keys[i])+(keys[i].equals(s.sort)?"  ✓":""));
    menu.getMenu().add(1,4,1,"降序 ↓"+(s.direction.equals("desc")?"  ✓":""));
    menu.getMenu().add(1,5,1,"升序 ↑"+(s.direction.equals("asc")?"  ✓":""));
    menu.setOnMenuItemClickListener(item->{if(item.getItemId()<4)s.sort=keys[item.getItemId()];else s.direction=item.getItemId()==4?"desc":"asc";
      label.setText(sortCaption(s));loadList(s,true);return true;});menu.show();
  }

  private Button compactButton(String label, Runnable action) {
    Button b=button(label,action); b.setMinHeight(0); b.setMinimumHeight(0); b.setTextSize(12);
    b.setMinWidth(0); b.setMinimumWidth(0); b.setPadding(dp(4),0,dp(4),0);
    b.setLayoutParams(new LinearLayout.LayoutParams(-1,dp(48))); return b;
  }
  private static void captureDraft(ListState s) {
    if(s.input!=null) { s.draft=s.input.getText().toString(); s.selectionStart=Math.max(0,s.input.getSelectionStart()); s.selectionEnd=Math.max(0,s.input.getSelectionEnd()); }
  }
  private static void resetCategory(ListState s, String category) {
    s.version++; s.busy=false; s.replacementPending=false; s.category=category; s.page=0; s.rows=new JSONArray(); s.more=false;
  }
  private View buildList(int index) {
    ListState s = lists[index];
    LinearLayout wrap = column();
    LinearLayout filters = row();
    Button category = compactButton("", () -> {}); category.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
    JSONArray cats = bootstrap.optJSONArray("categories");
    ArrayList<String> names = new ArrayList<>(), ids = new ArrayList<>();
    names.add("全部分类");
    ids.add("");
    if (cats != null)
      for (int i = 0; i < cats.length(); i++) {
        JSONObject c = cats.optJSONObject(i);
        if (c != null) {
          names.add(c.optString("name"));
          ids.add(c.optString("id"));
        }
      }
    category.setTextSize(12); category.setMaxLines(1); category.setEllipsize(android.text.TextUtils.TruncateAt.END);
    int selected = ids.indexOf(s.category);
    category.setText(names.get(Math.max(0, selected)) + " ▾");
    filters.addView(category, new LinearLayout.LayoutParams(0, dp(48), 1));
    CheckBox free = new CheckBox(this);
    free.setText("只看免费"); free.setTextSize(11); free.setTextColor(INK); free.setMinHeight(dp(48)); free.setPadding(0,0,0,0);
    free.setButtonTintList(new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{palette.accent,palette.muted}));
    free.setChecked(s.free);

    category.setOnClickListener(v -> chooseCategory(s, category, cats));
    free.setOnCheckedChangeListener(
        (b, c) -> {
          s.free = c;
          loadList(s, true);
        });
    Button order=compactButton(sortCaption(s),()->{}); order.setTextSize(12); order.setContentDescription("资源排序字段");
    order.setOnClickListener(v -> sortMenu(s,order));
    
    order.setSingleLine();order.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    filters.addView(order,new LinearLayout.LayoutParams(0,dp(48),1));
    Button layout=compactButton(MteamViewPreferences250.label(this)+" ▾",()->{});layout.setContentDescription("资源展示方式");layout.setTag("resource-layout");
    layout.setOnClickListener(v->{PopupMenu menu=new com.cloudcoco.mteam.SuitePopup(this,layout);String[] values={"xl","grid","list"},labels={"超大图","大图","列表"};for(int i=0;i<values.length;i++)menu.getMenu().add(0,i,i,labels[i]+(values[i].equals(MteamViewPreferences250.layout(this))?" ✓":""));menu.setOnMenuItemClickListener(item->{MteamViewPreferences250.layout(this,values[item.getItemId()]);rebuildResourceView250(index);return true;});menu.show();});
    layout.setSingleLine();layout.setAutoSizeTextTypeUniformWithConfiguration(9,12,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    filters.addView(layout,new LinearLayout.LayoutParams(0,dp(48),.8f));filters.addView(free,new LinearLayout.LayoutParams(-2,dp(48)));
    LinearLayout secondary=row();secondary.setTag("mteam-secondary-controls");
    Button toggleFilters=compactButton("筛选与展示 ▾",()->{boolean open=filters.getVisibility()!=View.VISIBLE;filters.setVisibility(open?View.VISIBLE:View.GONE);MteamViewPreferences250.prefs(this).edit().putBoolean("expanded"+index,open).apply();});
    Button presets=compactButton("筛选预设",()->showResourcePresets250(index));presets.setTag("mteam-presets");secondary.addView(toggleFilters,new LinearLayout.LayoutParams(0,dp(48),1));
    s.contentType=compactButton("",()->{});s.contentType.setTag("mteam-content-type");s.contentType.setSingleLine(true);secondary.addView(s.contentType,new LinearLayout.LayoutParams(0,dp(48),1));updateContentType(s);
    s.contentType.setOnClickListener(v->{PopupMenu menu=new com.cloudcoco.mteam.SuitePopup(this,s.contentType);String[] choices={"all","censored","uncensored","unknown"};
      for(int i=0;i<choices.length;i++)menu.getMenu().add(0,i,i,MteamContentType.filterLabel(choices[i])).setCheckable(true).setChecked(choices[i].equals(s.contentFilter));
      menu.setOnMenuItemClickListener(item->{s.contentFilter=choices[item.getItemId()];updateContentType(s);renderRows(s);s.scroll.scrollTo(0,0);return true;});menu.show();});
    secondary.addView(presets,new LinearLayout.LayoutParams(0,dp(48),1));wrap.addView(secondary);wrap.addView(filters);filters.setVisibility(MteamViewPreferences250.prefs(this).getBoolean("expanded"+index,true)?View.VISIBLE:View.GONE);
    LinearLayout resultStatus=row();
    s.status = text("", 11, MUTED); s.status.setPadding(0,0,0,dp(3));
    resultStatus.addView(s.status,new LinearLayout.LayoutParams(0,-2,1));
    s.returnAll=compactButton("返回全部",()->returnAllResources(s));s.returnAll.setTag("mteam-show-all-resources");
    s.returnAll.setContentDescription("清除关键词并返回全部资源");
    LinearLayout.LayoutParams returnAllParams=new LinearLayout.LayoutParams(dp(84),dp(40));
    resultStatus.addView(s.returnAll,returnAllParams);wrap.addView(resultStatus,new LinearLayout.LayoutParams(-1,dp(44)));
    s.returnAll.setVisibility(s.query.isEmpty()?View.GONE:View.VISIBLE);
    s.stopSearch=compactButton("停止搜索",()->stopResourceSearch(s));s.stopSearch.setTag("mteam-stop-search");wrap.addView(s.stopSearch,new LinearLayout.LayoutParams(-1,dp(48)));s.stopSearch.setVisibility(s.busy&&s.searchSubmitted?View.VISIBLE:View.GONE);
    PagingScrollView scroll = new PagingScrollView(this); s.scroll = scroll;
    scroll.paging(() -> loadList(s, true), () -> loadList(s, false), () -> !s.busy,
        () -> s.more && !s.busy && !s.replacementPending, s.status);
    s.items = column();
    scroll.addView(s.items);
    wrap.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    bindResourceBatch(s.batch, wrap, () -> renderRows(s));
    renderRows(s);
    if(s.page>0&&s.restoreY>=0){int y=s.restoreY;s.restoreY=-1;scroll.post(()->scroll.scrollTo(0,y));}
    if (s.page == 0 && !s.busy && !s.replacementPending) loadList(s, true);
    return wrap;
  }

  private void chooseCategory(ListState state, Button label, JSONArray categories) {
    new CategoryPicker(this, categories, state.category, (id, name) -> {
      state.category = id; state.contentFilter="all";label.setText(name + " ▾"); updateContentType(state);loadList(state, true);
    }).show();
  }

  private void updateContentType(ListState state){
    if(state.contentType==null)return;JSONArray categories=bootstrap.optJSONArray("categories");
    boolean show=!state.query.isEmpty()||MteamContentType.adult(categories,state.category)||!"all".equals(state.contentFilter);
    state.contentType.setVisibility(show?View.VISIBLE:View.GONE);
    state.contentType.setText(MteamContentType.filterLabel(state.contentFilter)+" ▾");
    state.contentType.setContentDescription("筛选搜索结果类型："+MteamContentType.filterLabel(state.contentFilter));
  }

  private void openActresses() {
    if(ptSection.isEmpty()){ptSection="actresses";sectionHome();return;}
    int old=actressesShown?1:tab==2?2:0;
    UiMotion.swap(content,this::showActressesContent,Integer.compare(1,old));
  }
  private void showActressesContent() {
    closeSearchInput();clearRichView(); detailVersion++; detail = false; actressesShown = true;
    if (actresses == null) {
      actresses = new ActressBrowser(this, () -> {if(ptSection.isEmpty())switchTab(tab);else finishSection();});
      actresses.loadDirectory();
    }
    if(!ptSection.isEmpty())ptSection="actresses";heading.setText(ptSection.isEmpty()?"馒头":"PT"); searchArea.setVisibility(View.GONE); nav.setVisibility(ptSection.isEmpty()?View.VISIBLE:View.GONE); updateModuleNav(); content.removeAllViews();
    if(actresses.getParent() instanceof ViewGroup)((ViewGroup)actresses.getParent()).removeView(actresses);content.addView(actresses, new LinearLayout.LayoutParams(-1, -1));
  }

  private String enc(String s) {
    try {
      return URLEncoder.encode(s, "UTF-8");
    } catch (Exception e) {
      return "";
    }
  }

  private void loadList(ListState s, boolean reset) {
    if(reset&&posters!=null)posters.retryFailed();
    if (!reset && (!s.more || s.busy || s.replacementPending)) return;
    if (reset) s.replacementPending = true;
    if(s.searchRun!=null)s.searchRun.cancel();final BrowseRun searchRun=new BrowseRun();s.searchRun=searchRun;
    int version = ++s.version;
    int page = reset ? 1 : s.page + 1;
    String path =
        "/browse?q="
            + enc(s.query)
            + "&page="
            + page
            + "&category="
            + enc(s.category)
            + "&free="
            + (s.free ? 1 : 0) + "&sort=" + enc(s.sort) + "&direction=" + enc(s.direction) + "&paging=page";
    s.busy = true;
    ((PagingScrollView)s.scroll).loading(!reset);
    s.status.setText("正在加载…");
    if(s.stopSearch!=null)s.stopSearch.setVisibility(s.searchSubmitted?View.VISIBLE:View.GONE);
    request(
        client -> client.call(path, null,call->{searchRun.call=call;if(searchRun.cancelled)call.cancel();}),
        data -> {
          if (version != s.version || searchRun.cancelled) return;
          s.busy = false; ((PagingScrollView)s.scroll).loading(false);
          if(s.stopSearch!=null)s.stopSearch.setVisibility(View.GONE);
          JSONArray rows = data.getJSONArray("items");
          if(reset&&s.searchSubmitted&&rows.length()==0){s.searchSubmitted=false;s.replacementPending=false;s.rows=new JSONArray();s.page=0;s.more=false;if(tab<2&&lists[tab]==s&&!detail&&!actressesShown&&!searchShown){showResourceSearchContent();Toast.makeText(this,"没有找到资源，请修改关键词重试",Toast.LENGTH_SHORT).show();}return;}
          s.searchSubmitted=false;
          int previousCount = reset ? 0 : s.rows.length();
          s.rows = mergeRows(reset ? new JSONArray() : s.rows, rows);
          if (reset) s.rows = orderedRows(s.rows, s.sort, s.direction);
          s.page = data.optInt("page", page);
          s.more = data.optBoolean("has_more");
          s.replacementPending = false;
          renderRows(s, previousCount);
          if (reset && s.scroll != null){int restore=s.restoreY;s.restoreY=-1;s.scroll.post(()->s.scroll.scrollTo(0,Math.max(0,restore)));}
          if(s.rows.length()==0)s.status.setText("没有找到资源，试试其他关键词或筛选。");
        },
        () -> {
          if (version == s.version) {
            s.busy = false; ((PagingScrollView)s.scroll).loading(false);
            if(s.stopSearch!=null)s.stopSearch.setVisibility(View.GONE);
            s.searchSubmitted=false;s.status.setText("加载失败 · 已保留内容，下拉刷新或继续上拉重试");
          }
        },true,()->!searchRun.cancelled&&version==s.version,false);
  }

  private void stopResourceSearch(ListState s){
    if(!s.busy||!s.searchSubmitted)return;s.version++;if(s.searchRun!=null)s.searchRun.cancel();s.busy=false;s.replacementPending=false;s.searchSubmitted=false;if(s.scroll instanceof PagingScrollView)((PagingScrollView)s.scroll).loading(false);if(s.stopSearch!=null)s.stopSearch.setVisibility(View.GONE);showResourceSearchContent();Toast.makeText(this,"搜索已停止",Toast.LENGTH_SHORT).show();
  }

  private void returnAllResources(ListState s){
    if(s==null||s.query.isEmpty())return;
    s.query="";s.draft="";s.selectionStart=0;s.selectionEnd=0;s.searchSubmitted=false;s.restoreY=0;
    if(s.input!=null)s.input.setText("");
    updateContentType(s);loadList(s,true);
  }

  static JSONArray mergeRows(JSONArray old, JSONArray incoming) {
    LinkedHashMap<String, JSONObject> unique = new LinkedHashMap<>();
    for (JSONArray source : new JSONArray[]{old, incoming}) for (int i=0;i<source.length();i++) {
      JSONObject item=source.optJSONObject(i);
      if(item!=null && !item.optString("id").isEmpty())unique.putIfAbsent(item.optString("id"),item);
    }
    JSONArray result=new JSONArray();for(JSONObject item:unique.values())result.put(item);return result;
  }
  private void renderRows(ListState s) { renderRows(s, 0); }
  private void renderRows(ListState s, int start) {
    updateContentType(s);
    if(s.returnAll!=null)s.returnAll.setVisibility(s.query.isEmpty()?View.GONE:View.VISIBLE);
    JSONArray shown=MteamContentType.select(bootstrap.optJSONArray("categories"),s.rows,s.contentFilter);
    updateResourceBatch(s.batch, shown.length() > 0);
    if(!"all".equals(s.contentFilter))start=0;
    if(start==0)s.items.removeAllViews();
    LinearLayout pair = null;
    if(start>0 && "grid".equals(MteamViewPreferences250.layout(this)) && s.items.getChildCount()>0) {
      pair=(LinearLayout)s.items.getChildAt(s.items.getChildCount()-1);
      if(pair.getChildCount()==2 && "poster-spacer".equals(pair.getChildAt(1).getTag()))pair.removeViewAt(1);
    }
    for (int i = start; i < shown.length(); i++) {
      JSONObject item = shown.optJSONObject(i); if (item == null) continue;
      View card = resource(item, s.batch);
      if ("grid".equals(MteamViewPreferences250.layout(this))) {
        if (pair == null || pair.getChildCount() == 2) {
          pair = row(); pair.setGravity(Gravity.TOP); s.items.addView(pair, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
        cell.setMargins(dp(3), 0, dp(3), dp(palette.gap)); pair.addView(card, cell);
      } else s.items.addView(card);
    }
    if (pair != null && pair.getChildCount() == 1) { View spacer=new View(this);spacer.setTag("poster-spacer");pair.addView(spacer,new LinearLayout.LayoutParams(0,1,1)); }
    if(shown.length()==0&&!"all".equals(s.contentFilter)){TextView empty=text("已加载结果中没有“"+MteamContentType.filterLabel(s.contentFilter)+"”资源。"+(s.more?"继续上拉加载，或切换全部类型。":"可切换全部类型查看。"),13,MUTED);empty.setTag("content-filter-empty");empty.setPadding(0,dp(20),0,dp(20));s.items.addView(empty);}
    s.status.setText(s.busy ? "正在加载…" : s.replacementPending ? "新筛选尚未完成 · 保留上次内容，下拉重试" : s.rows.length() == 0 ? "" : ("all".equals(s.contentFilter)?"已显示 "+s.rows.length()+" 项":"已加载 "+s.rows.length()+" 项 · 当前显示 "+shown.length()+" 项") + " · 第 " + s.page + " 页" + (s.more ? "" : " · 已到底"));
  }

  // Upstream orders the full result set; refresh dynamic numeric counts within the loaded window.
  static JSONArray orderedRows(JSONArray source, String key, String direction) {
    ArrayList<JSONObject> rows=new ArrayList<>();
    for(int i=0;i<source.length();i++) { JSONObject item=source.optJSONObject(i); if(item!=null) rows.add(item); }
    rows.sort((a,b)->{ Double x=sortValue(a,key), y=sortValue(b,key);
      if(x==null)return y==null?0:1; if(y==null)return -1;
      int c=Double.compare(x,y); return "asc".equals(direction)?c:-c;
    });
    JSONArray result=new JSONArray(); for(JSONObject row:rows)result.put(row); return result;
  }
  private static Double sortValue(JSONObject row,String key) {
    Object raw=row.opt(key); if(raw==null || raw==JSONObject.NULL)return null;
    if("created".equals(key)) {
      String value=String.valueOf(raw).trim().replace(' ', 'T');
      try { return (double)java.time.Instant.parse(value).toEpochMilli(); } catch(Exception ignored) {}
      try { return (double)java.time.OffsetDateTime.parse(value).toInstant().toEpochMilli(); } catch(Exception ignored) {}
      try { return (double)java.time.LocalDateTime.parse(value).toInstant(java.time.ZoneOffset.UTC).toEpochMilli(); } catch(Exception ignored) {}
      try { return (double)java.time.LocalDate.parse(value).atStartOfDay().toInstant(java.time.ZoneOffset.UTC).toEpochMilli(); } catch(Exception ignored) {}
      return null;
    }
    try { double value=Double.parseDouble(String.valueOf(raw)); return Double.isFinite(value)&&value>=0?value:null; } catch(Exception ignored) { return null; }
  }

  static String sortLabel(String key) {
    return "seeders".equals(key) ? "做种人数" : "size".equals(key) ? "文件大小" : "completed".equals(key) ? "完成人数" : "发布时间";
  }
  void appendResource(LinearLayout target,JSONObject item,ResourceBatch batch) {
    if(!"grid".equals(MteamViewPreferences250.layout(this))){target.addView(resource(item,batch));return;}
    LinearLayout pair=target.getChildCount()==0?null:(LinearLayout)target.getChildAt(target.getChildCount()-1);
    if(pair==null||!"resource-pair".equals(pair.getTag())||!"resource-spacer".equals(pair.getChildAt(1).getTag())){pair=row();pair.setGravity(Gravity.TOP);pair.setTag("resource-pair");target.addView(pair);}
    else pair.removeViewAt(1);
    LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-2,1);cell.setMargins(dp(3),0,dp(3),dp(10));pair.addView(resource(item,batch),cell);
    if(pair.getChildCount()==1){View spacer=new View(this);spacer.setTag("resource-spacer");pair.addView(spacer,new LinearLayout.LayoutParams(0,1,1));}
  }
  View resource(JSONObject item) { return resource(item, null); }

  private View resource(JSONObject item, ResourceBatch batch) {
    String layout=MteamViewPreferences250.layout(this);boolean image=!"list".equals(layout);
    LinearLayout card=image?column():row();card.setTag("resource-"+layout);
    card.setPadding(0,dp(4),0,dp(6));card.setGravity(Gravity.CENTER_VERTICAL);
    LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.bottomMargin=dp(8);card.setLayoutParams(cp);
    ImageView poster=image?new ImageView(this){@Override protected void onMeasure(int w,int h){int width=MeasureSpec.getSize(w);super.onMeasure(w,MeasureSpec.makeMeasureSpec("xl".equals(layout)?Math.round(width*.83f):Math.round(width*1.5f),MeasureSpec.EXACTLY));}}:new ImageView(this);
    poster.setContentDescription(item.optString("title")+" 海报");poster.setScaleType(ImageView.ScaleType.CENTER_CROP);poster.setBackground(bg(palette.surface2,8));poster.setClipToOutline(true);
    card.addView(poster,new LinearLayout.LayoutParams(image?-1:dp(56),image?-2:dp(80)));loadPoster(poster,item.optString("poster"));
    LinearLayout words=column();words.setPadding(image?0:dp(10),image?dp(5):0,0,0);
    card.addView(words,image?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));
    TextView title=text(item.optString("title"),14,INK);title.setPadding(0,0,0,dp(3));title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setTypeface(null,Typeface.BOLD);words.addView(title);
    LinearLayout metadata=row();TextView badge=new ResourceBadge(this,promotionLabel(item),false,10);badge.setTag("resource-promotion");metadata.addView(badge);
    String kind=MteamContentType.kind(bootstrap.optJSONArray("categories"),item);
    if(!"normal".equals(kind)){TextView type=new ResourceBadge(this,MteamContentType.filterLabel(kind),false,10);type.setTag("resource-content-type");type.setContentDescription("资源类型："+type.getText());LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.leftMargin=dp(4);metadata.addView(type,lp);}
    TextView meta=text("  "+size(item.optDouble("size")),11,MUTED);meta.setSingleLine();meta.setEllipsize(android.text.TextUtils.TruncateAt.END);metadata.addView(meta,new LinearLayout.LayoutParams(0,-2,1));words.addView(metadata);
    TextView peers=text("↑ "+item.optString("seeders","0")+"   ↓ "+item.optString("leechers","0")+"   完成 "+item.optString("completed","0"),11,MUTED);peers.setPadding(0,0,0,0);words.addView(peers);
    TextView presence=text("",10,MUTED);presence.setTag("resource-presence");presence.setMinHeight(dp(22));presence.setMaxLines(1);presence.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(presence);
    if(resourcePresence==null)resourcePresence=new ResourcePresenceLoader(this,api);resourcePresence.bind(presence,item);
    card.setOnClickListener(v->openDetail(item.optString("id")));card.setFocusable(true);
    if (batch != null) card.setOnLongClickListener(v -> {
      if (resourceBatchRun != null) return true;
      changeResourceSelection(batch, item, true);
      batch.redraw.run();
      return true;
    });
    if (batch != null && batch.choosing) {
      String id = item.optString("id");
      CheckBox check = new CheckBox(this);
      check.setTag("mteam-batch-resource");
      check.setText("选择");
      check.setTextColor(INK);
      check.setTextSize(12);
      check.setButtonTintList(android.content.res.ColorStateList.valueOf(BLUE));
      check.setContentDescription("选择 " + item.optString("title"));
      check.setChecked(batch.selected.containsKey(id));
      check.setEnabled(resourceBatchRun == null && !id.isEmpty());
      words.addView(check, 0, new LinearLayout.LayoutParams(-1, dp(48)));
      check.setOnClickListener(v -> {
        changeResourceSelection(batch, item, check.isChecked());
        check.setChecked(batch.selected.containsKey(id));
      });
      card.setOnClickListener(v -> { if (check.isEnabled()) check.performClick(); });
    }
    return card;
  }

  void clearPoster(ImageView view){if(posters!=null)posters.unbind(view);view.setOnClickListener(null);view.setClickable(false);}
  void loadPoster(ImageView view, String url) {
    if (posters == null) posters = new PosterLoader(getWindow().getDecorView(), images, ImageDiskCache.shared(this), imageCache);
    posters.bind(view, api.origin.toString(), url);
  }
  private void retryMissingImages(){if(downloadCovers!=null)downloadCovers.retryUnresolved();if(posters!=null)posters.retryFailed();}

  void bindResourceBatch(ResourceBatch batch, LinearLayout page, Runnable redraw) {
    batch.bar = column();
    batch.redraw = redraw;
    page.addView(batch.bar, new LinearLayout.LayoutParams(-1, -2));
    renderResourceBatch(batch);
  }

  void updateResourceBatch(ResourceBatch batch, boolean hasRows) {
    batch.hasRows = hasRows;
    renderResourceBatch(batch);
  }

  private void changeResourceSelection(ResourceBatch batch, JSONObject item, boolean selected) {
    String id = item.optString("id");
    if (resourceBatchRun != null || id.isEmpty()) return;
    if (!selected) batch.selected.remove(id);
    else if (batch.selected.size() < 50 || batch.selected.containsKey(id)) {
      batch.selected.put(id, item);
      batch.choosing = true;
    } else Toast.makeText(this, "每批最多选择 50 项", Toast.LENGTH_SHORT).show();
    renderResourceBatch(batch);
  }

  private void renderResourceBatch(ResourceBatch batch) {
    if (batch.bar == null) return;
    batch.bar.removeAllViews();
    if (resourceBatchRun != null && resourceBatchRun.owner == batch) {
      ResourceBatchRun run = resourceBatchRun;
      batch.bar.addView(text("正在向 NAS 提交 " + run.items.size() + " 项", 13, INK));
      ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
      progress.setIndeterminate(true);

      batch.bar.addView(progress, new LinearLayout.LayoutParams(-1, dp(14)));
      return;
    }
    if (!batch.summary.isEmpty()) {
      Button result = compactButton(batch.summary + " · 查看", () -> new SuiteDialog.Builder(this)
          .setTitle("批量下载结果").setMessage(batch.report).setPositiveButton("关闭", null).show());
      result.setTag("mteam-batch-result");
      batch.bar.addView(result, new LinearLayout.LayoutParams(-1, dp(42)));
    }
    boolean pending = getPreferences(0).contains(receiptKey250("pending_submission"));
    if (pending) {
      Button recovery = compactButton(submitting ? "正在处理原请求…" : "核对上次提交", this::recoverSubmission250);
      recovery.setTag("mteam-batch-recover");
      recovery.setEnabled(!submitting);
      batch.bar.addView(recovery, new LinearLayout.LayoutParams(-1, dp(44)));
    }
    if (getPreferences(0).contains(batchKey())) {
      batch.bar.addView(compactButton("NAS 批量记录", this::readNasBatch), new LinearLayout.LayoutParams(-1, dp(40)));
    }
    if (!batch.choosing&&batch.selected.isEmpty()) return;
    LinearLayout actions = row();
    batch.bar.addView(actions, new LinearLayout.LayoutParams(-1, dp(48)));
    Button mode = compactButton(batch.choosing?"退出多选":"继续多选", () -> {
      if (resourceBatchRun != null) { Toast.makeText(this, "另一批正在提交", Toast.LENGTH_SHORT).show(); return; }
      batch.choosing = !batch.choosing;
      // Leaving selection mode retains unsubmitted resources.
      batch.redraw.run();
    });
    mode.setTag("mteam-batch-mode");
    actions.addView(mode, new LinearLayout.LayoutParams(0, -1, 1));
    Button clear=compactButton("清空已选",()->{if(resourceBatchRun!=null)return;new SuiteDialog.Builder(this).setTitle("清空已选资源？").setMessage("将取消 "+batch.selected.size()+" 项勾选。").setNegativeButton("保留",null).setPositiveButton("清空已选",(d,w)->{batch.selected.clear();batch.choosing=false;batch.redraw.run();}).show();});clear.setTag("mteam-batch-clear");actions.addView(clear,new LinearLayout.LayoutParams(0,-1,1));
    {
      Button submit = compactButton("下载所选（" + batch.selected.size() + "）", () -> confirmResourceBatch(batch));
      submit.setTag("mteam-batch-submit");
      submit.setEnabled(!batch.selected.isEmpty());
      submit.setAlpha(submit.isEnabled() ? 1f : .55f);
      actions.addView(submit, new LinearLayout.LayoutParams(0, -1, 2));
    }
  }

  private void confirmResourceBatch(ResourceBatch batch) {
    if (submitting || resourceBatchRun != null) {
      Toast.makeText(this, "正在处理下载请求，请稍候", Toast.LENGTH_SHORT).show();
      return;
    }
    if (batch.selected.isEmpty()) return;
    if (getPreferences(0).contains(receiptKey250("pending_submission"))) {
      Toast.makeText(this, "请先核对上次提交", Toast.LENGTH_LONG).show();
      return;
    }
    final int epoch = generation;
    JSONArray dirs = bootstrap.optJSONArray("directories");
    if (dirs == null || dirs.length() == 0) { error(new Exception("主下载器没有可用目录")); return; }
    LinearLayout box = column();
    Spinner selector = downloadDirectoryPicker(dirs);
    int adultCount = 0;
    JSONArray categories = bootstrap.optJSONArray("categories");
    for (JSONObject item : batch.selected.values()) {
      String category = item.optString("category");
      if (category.matches("[0-9]{1,20}")) category = "cat:" + category;
      if (MteamContentType.adult(categories, category)
          || (item.optBoolean("download_policy_verified") && item.optBoolean("is_adult"))) adultCount++;
    }
    final boolean allAdult = adultCount == batch.selected.size();
    String studyDirectory = "";
    for (int i = 0; i < dirs.length(); i++) {
      JSONObject directory = dirs.optJSONObject(i);
      if (directory != null && "study".equals(directory.optString("id"))
          && "/study".equals(directory.optString("path"))) studyDirectory = directory.optString("id");
    }
    final String fixedDirectory = studyDirectory;
    if (adultCount > 0 && fixedDirectory.isEmpty()) {
      error(new ApiClient.Failure(409, "学习资料目录不可用，请检查 NAS 下载目录"));
      return;
    }
    if (adultCount > 0) box.addView(text("成人资源 " + adultCount + " 项 · 固定保存到学习资料 /study", 13, INK));
    if (!allAdult) {
      box.addView(text("普通资源保存目录（成人资源固定存入学习资料）", 13, MUTED));
      box.addView(selector);
    }
    StringBuilder preview = new StringBuilder();
    for (JSONObject item : batch.selected.values()) {
      if (preview.length() > 0) preview.append("\n");
      preview.append("• ").append(item.optString("title", item.optString("id")));
    }
    box.addView(text(preview.toString(), 13, INK));
    new SuiteDialog.Builder(this).setTitle("确认批量下载 · " + batch.selected.size() + " 项")
        .setView(box).setNegativeButton("取消", null).setPositiveButton("确认提交", (dialog, which) -> {
          if (epoch != generation || submitting || resourceBatchRun != null || batch.selected.isEmpty()) return;
          if (getPreferences(0).contains(receiptKey250("pending_submission"))) {
            Toast.makeText(this, "请先核对上次提交", Toast.LENGTH_LONG).show();
            return;
          }
          JSONObject directory = dirs.optJSONObject(selector.getSelectedItemPosition());
          if (!allAdult && directory == null) return;
          ResourceBatchRun run = new ResourceBatchRun(batch,
              allAdult ? fixedDirectory : directory.optString("id"));
          resourceBatchRun = run;
          batch.summary = ""; batch.report = "";
          batch.redraw.run();
          sendResourceBatchItem(run);
        }).show();
  }

  private String batchKey() { return receiptKey250("nas_batch"); }

  private void sendResourceBatchItem(ResourceBatchRun run) {
    JSONArray ids = new JSONArray();
    for (JSONObject item : run.items) ids.put(item.optString("id"));
    JSONObject body = new JSONObject();
    try {
      JSONObject saved = new JSONObject(getPreferences(0).getString(batchKey(), "{}"));
      String id = run.directory.equals(saved.optString("directory_id"))
          && ids.toString().equals(saved.optString("ids")) ? saved.optString("batch_id") : "";
      if (id.isEmpty()) id = UUID.randomUUID().toString();
      body.put("batch_id", id).put("ids", ids).put("directory_id", run.directory);
      if (!getPreferences(0).edit().putString(batchKey(), body.toString()).commit())
        throw new IllegalStateException("无法保存批次编号");
    } catch (Exception failure) {
      resourceBatchRun = null;
      error(failure);
      run.owner.redraw.run();
      return;
    }
    request(client -> client.call("/download-batches", body), data -> {
      run.owner.selected.clear();
      run.owner.choosing = false;
      finishBatchRequest(run, data);
    }, () -> finishBatchRequest(run, null), false);
  }

  private void finishBatchRequest(ResourceBatchRun run, JSONObject data) {
    resourceBatchRun = null;
    run.owner.redraw.run();
    if (data != null) showNasBatch(data);
    else Toast.makeText(this, "接收结果待确认，可打开 NAS 批量记录核对", Toast.LENGTH_LONG).show();
  }

  private void readNasBatch() {
    try {
      JSONObject saved = new JSONObject(getPreferences(0).getString(batchKey(), ""));
      request(client -> client.call("/download-batches/" + saved.getString("batch_id"), null),
          this::showNasBatch, null, false);
    } catch (JSONException failure) { error(failure); }
  }

  private void showNasBatch(JSONObject data) {
    JSONArray results = data.optJSONArray("results");
    int count = results == null ? 0 : results.length();
    StringBuilder report = new StringBuilder("NAS 已处理 " + count + " / " + data.optInt("total") + " 项");
    for (int i = 0; i < count; i++) {
      JSONObject row = results.optJSONObject(i);
      if (row == null) continue;
      String state = row.optString("status");
      report.append("\n").append(row.optString("id")).append(" · ")
          .append("added".equals(state) ? "已添加" : "exists".equals(state) ? "已存在"
              : "failed".equals(state) ? "提交失败" : "结果待确认");
    }
    new SuiteDialog.Builder(this).setTitle(data.optBoolean("done") ? "NAS 批量结果" : "NAS 正在后台处理")
        .setMessage(report.toString()).setNegativeButton("关闭", null)
        .setPositiveButton("刷新", (d, w) -> readNasBatch()).show();
  }

  private void refreshResourceBatchBars() {
    for (ListState state : lists) renderResourceBatch(state.batch);
    if (actresses != null && actresses.resourceBatch() != null) renderResourceBatch(actresses.resourceBatch());
  }

  private Spinner downloadDirectoryPicker(JSONArray dirs) {
    Spinner selector = new SuiteSpinner(this);
    ArrayList<String> labels = new ArrayList<>();
    for (int i = 0; i < dirs.length(); i++) {
      JSONObject d = dirs.optJSONObject(i);
      labels.add(d.optString("name") + " · " + d.optString("path"));
    }
    selector.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, labels));
    return selector;
  }

  private void openDetail(String id) {
    if (detail && detailLoading && id.equals(detailId)) return;
    boolean refreshing = detail && richView != null && id.equals(detailId);
    final int token = ++detailVersion;
    detailLoading = true; detailId = id; detail = true;
    heading.setText("资源详情"); searchArea.setVisibility(View.GONE); nav.setVisibility(View.GONE);
    final TextView status = text("正在加载资源详情…", 15, MUTED);
    final Button retry = button("重试加载", () -> openDetail(id)); retry.setEnabled(false);
    if (refreshing) {
      if (detailRefresh != null) { detailRefresh.setText("正在刷新…"); detailRefresh.setEnabled(false); }
    } else {
      clearRichView(); content.removeAllViews();
      LinearLayout pending = column(); pending.setPadding(dp(12),dp(12),dp(12),dp(12));
      pending.addView(button("‹ 返回列表", this::backToList));
      pending.addView(status); pending.addView(new ProgressBar(this)); pending.addView(retry);
      content.addView(pending, new LinearLayout.LayoutParams(-1,-1));
    }
    request(
        client -> client.call("/detail/" + enc(id), null),
        data -> {
          if (token != detailVersion) return;
          JSONObject item = data.getJSONObject("item");
          detailLoading = false;
          detail = true;
          heading.setText("资源详情"); searchArea.setVisibility(View.GONE); nav.setVisibility(View.GONE);
          content.removeAllViews();
          LinearLayout page = column();
          LinearLayout actions = row();
          actions.addView(compactButton("‹ 返回列表", this::backToList), new LinearLayout.LayoutParams(0, dp(48), 1));
          detailRefresh = compactButton("刷新详情", () -> openDetail(id));
          actions.addView(detailRefresh, new LinearLayout.LayoutParams(0, dp(48), 1));
          actions.addView(compactButton("查看评论", () -> openComments(id)),new LinearLayout.LayoutParams(0,dp(48),1));
          page.addView(actions);
          clearRichView();
          richView = new RichContentView(this, api.origin.toString(), RichDocument.detail(item), this::openContentLink);
          page.addView(richView, new LinearLayout.LayoutParams(-1, 0, 1));
          Button download = button("下载到 NAS 主下载器", () -> confirmDownload(item));
          download.setTag("primary-action"); download.setTextColor(palette.surface);
          ActionButtons.apply(download,true);
          page.addView(download);
          {
            ResourceBatch batch = actressesShown && actresses != null && actresses.resourceBatch() != null
                ? actresses.resourceBatch() : lists[tab < 2 ? tab : 0].batch;
            Button queue = compactButton("", () -> {});
            queue.setTag("mteam-detail-batch");
            Runnable caption = () -> queue.setText(batch.selected.containsKey(id) ? "移出批量下载" : "加入批量下载");
            caption.run();
            queue.setOnClickListener(v -> {
              if (resourceBatchRun != null) { Toast.makeText(this, "一批任务正在提交", Toast.LENGTH_SHORT).show(); return; }
              changeResourceSelection(batch, item, !batch.selected.containsKey(id));
              caption.run();
              if (batch.redraw != null) batch.redraw.run();
              if ((returnToSearch || tab >= 2) && batch.selected.containsKey(id)) {
                returnToSearch = false;
                switchTab(0);
              }
            });
            page.addView(queue);
          }
          submissionStatus=text(submissionMessage,12,MUTED);submissionStatus.setTag("submission-inline-status");page.addView(submissionStatus);
          submissionRecovery=compactButton("核对上次提交",()->{if(getPreferences(0).contains(receiptKey250("pending_submission")))recoverSubmission250();else {saveViewState250();downloaderId="1";restoreDownloadView250();tabs[3]=null;switchTab(3);}});submissionRecovery.setTag("submission-recover");page.addView(submissionRecovery);updateSubmission250(submissionMessage);
          content.addView(page, new LinearLayout.LayoutParams(-1, -1));UiMotion.enter(page);
        },
        () -> {
          detailLoading = false;
          if (refreshing && detailRefresh != null) { detailRefresh.setText("刷新详情"); detailRefresh.setEnabled(true); }
          else {
            status.setText("详情加载失败，可重试或返回列表"); retry.setEnabled(true);
            ViewGroup pending = (ViewGroup)status.getParent();
            if (pending != null) for (int i=0;i<pending.getChildCount();i++)
              if (pending.getChildAt(i) instanceof ProgressBar) pending.getChildAt(i).setVisibility(View.GONE);
          }
        }, true, () -> token == detailVersion && detail);
  }

  void cancelPendingDetail() { detailVersion++; detailLoading=false; }

  private void backToList() {
    if(returnToSearch){finish();return;}
    if (detail) {
      detailLoading=false;
      detail = false;
      if (actressesShown) openActresses(); else switchTab(tab);
    }
  }

  private void openComments(String id) {
    openPostDialog(id, false);
  }

  private void openPostDialog(String id, boolean topic) {
    if (commentsDialog != null) commentsDialog.dismiss();
    ForumBrowser reader = new ForumBrowser(this, api.origin.toString());
    Dialog dialog = new Dialog(this);
    commentsDialog = dialog;
    LinearLayout page = column();
    page.setPadding(dp(12), dp(12), dp(12), dp(12)); page.setBackgroundColor(palette.bg);
    page.addView(button("‹ 返回上一页", dialog::dismiss));
    page.addView(reader, new LinearLayout.LayoutParams(-1, 0, 1));
    dialog.setContentView(page);
    dialog.setOnDismissListener(d -> { reader.dispose(); commentsDialog = null; });
    dialog.show();
    if (dialog.getWindow() != null) dialog.getWindow().setLayout(-1, -1);
    if (topic) reader.openTopicStandalone(id); else reader.openComments(id);
  }

  void openContentLink(String raw) {
    android.net.Uri uri = android.net.Uri.parse(raw);
    String path = uri.getPath() == null ? "" : uri.getPath();
    if (TransportPolicy.siteOrigin(raw) && uri.getQuery() == null && path.matches("/detail/[0-9]+")) {
      if (commentsDialog != null) commentsDialog.dismiss();
      openDetail(path.substring(8)); return;
    }
    if (TransportPolicy.siteOrigin(raw) && uri.getQuery() == null && path.matches("/forum/t/[0-9]+")) {
      openPostDialog(path.substring(9), true); return;
    }
    if (TransportPolicy.sitePageOrigin(raw)) { openMenuUrl(raw); return; }
    if (TransportPolicy.publicExternalLink(raw)) {
      new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("打开外部参考链接？").setMessage(uri.getHost())
          .setNegativeButton("取消", null).setPositiveButton("打开", (d,w) -> {
            try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); } catch (ActivityNotFoundException e) { error(new Exception("没有可用的浏览器")); }
          }).show();
    } else Toast.makeText(this, "含令牌或不受支持的链接不能向外转发", Toast.LENGTH_LONG).show();
  }

  private void confirmDownload(JSONObject item) {
    final int confirmationEpoch=generation;final String confirmationOwner=receiptKey250("pending_submission");
    if (submitting || resourceBatchRun != null) {
      Toast.makeText(this, "正在确认上次提交结果，请稍候", Toast.LENGTH_LONG).show();
      return;
    }
    if (!item.optBoolean("download_policy_verified", false)
        || !(item.opt("is_adult") instanceof Boolean)) {
      error(new Exception(item.optString("download_policy_error", "无法确认资源分类，请刷新详情后再下载")));
      return;
    }
    final boolean adult = item.optBoolean("is_adult");
    JSONArray dirs = bootstrap.optJSONArray("directories");
    if (dirs == null || dirs.length() == 0) {
      error(new Exception("主下载器没有可用目录"));
      return;
    }
    int studyIndex = -1;
    for (int i = 0; i < dirs.length(); i++) {
      JSONObject directory = dirs.optJSONObject(i);
      if (directory != null && "study".equals(directory.optString("id"))
          && "/study".equals(directory.optString("path"))) studyIndex = i;
    }
    if (adult && (studyIndex < 0 || !"study".equals(item.optString("download_directory_id")))) {
      error(new Exception("学习资料目录尚未就绪，请重新连接 NAS 后再试"));
      return;
    }
    LinearLayout box = column();
    box.setPadding(dp(20), 0, dp(20), 0);
    box.addView(text(item.optString("title"), 16, INK));
    box.addView(
        text(
            "大小："
                + size(item.optDouble("size"))
                + "\n目标："
                + bootstrap.optJSONObject("downloader").optString("name")
                + "（主下载器）",
            14,
            MUTED));
    Spinner selector = downloadDirectoryPicker(dirs);
    if (adult) {
      selector.setSelection(studyIndex);
      selector.setEnabled(false);
      box.addView(text("成人分类固定保存到：学习资料 · /study", 14, INK));
    }
    box.addView(selector);
    new com.cloudcoco.mteam.SuiteDialog.Builder(this)
        .setTitle("确认下载")
        .setView(box)
        .setNegativeButton("取消", null)
        .setPositiveButton(
            "确认添加",
            (dialog, which) -> {
              if(confirmationEpoch!=generation||!confirmationOwner.equals(receiptKey250("pending_submission"))){updateSubmission250("账号会话已变化，请重新打开资源确认下载");return;}
              if (submitting || resourceBatchRun != null) return;
              if (getPreferences(0).contains(receiptKey250("pending_submission"))) {
                recoverSubmission250();
                return;
              }
              String directoryId = adult ? "study" : dirs.optJSONObject(selector.getSelectedItemPosition()).optString("id");
              startResourceDownload(item.optString("id"), directoryId, (status, failure) -> {
                if (failure instanceof ApiClient.Failure && ((ApiClient.Failure)failure).status == 401) login();
              });
            })
        .show();
  }

  private static boolean confirmedResourceRejection(Exception error) {
    if (!(error instanceof ApiClient.Failure)) return false;
    ApiClient.Failure failure = (ApiClient.Failure)error;
    // Only explicit pre-add rejections can release an original receipt.
    if (failure.uncertain) return false;
    return failure.status == 401
        || "SESSION_EXPIRED".equals(failure.code) && failure.status == 403
        || "SITE_RATE_LIMITED".equals(failure.code) && failure.status == 429
        || "INVALID_REQUEST".equals(failure.code) && failure.status == 400
        || "DOWNLOADER_READ_FAILED".equals(failure.code) && failure.status == 409
            && failure.getMessage().contains("剩余空间不足");
  }

  private void startResourceDownload(String id, String directory, java.util.function.BiConsumer<String, Exception> done) {
    String owner = receiptKey250("pending_submission");
    String pendingLedger = receiptKey250("pending_submission_ledger");
    if (receiptAccount250().isEmpty()) {
      Exception failure = new ApiClient.Failure(409, "账号校验信息未就绪，请重新连接 NAS");
      updateSubmission250(ConnectionIssue.message(failure));
      done.accept("", failure);
      return;
    }
    android.content.SharedPreferences prefs = getPreferences(0);
    String prefix = "request:" + api.origin + ":";
    String ledger = prefix + receiptAccount250() + ":" + id + ":" + directory;
    String requestId = prefs.getString(ledger, "");
    if (requestId.isEmpty() && !legacySiteAccount250().isEmpty()) {
      String legacy = prefix + legacySiteAccount250() + ":" + id + ":" + directory;
      String legacyId = prefs.getString(legacy, "");
      if (!legacyId.isEmpty()) { ledger = legacy; requestId = legacyId; }
    }
    boolean checkOnly = !requestId.isEmpty();
    if (!checkOnly) requestId = UUID.randomUUID().toString();
    final String key = ledger;
    final String request = requestId;
    final JSONObject body = new JSONObject();
    try {
      body.put("id", id).put("directory_id", directory).put("request_id", request);
      if (!prefs.edit().putString(key, request).putString(owner, body.toString())
          .putString(pendingLedger, key).commit())
        throw new ApiClient.Failure(409, "无法保存提交回执，本次未发送");
    } catch (Exception failure) {
      updateSubmission250(ConnectionIssue.message(failure));
      done.accept("", failure);
      return;
    }
    submitting = true;
    updateSubmission250(checkOnly ? "正在核对上次提交…" : "正在提交到主下载器…");
    int epoch = generation;
    ApiClient client = api;
    executor.execute(() -> {
      String status = "";
      Exception failure = null;
      try {
        JSONObject data = checkOnly ? client.call("/download-status/" + request, null) : client.downloadWithConfirmation(body);
        status = data.optString("status");
        if (!"added".equals(status) && !"exists".equals(status))
          throw new ApiClient.Failure(409, "NAS 尚未确认原请求", true);
      } catch (Exception error) { failure = error; }
      final String result = status;
      final Exception outcome = failure;
      runOnUiThread(() -> {
        if ((isFinishing() && resourceBatchRun == null) || epoch != generation || !owner.equals(receiptKey250("pending_submission"))) return;
        submitting = false;
        boolean rejected = !checkOnly && confirmedResourceRejection(outcome);
        if (outcome == null || rejected)
          prefs.edit().remove(key).remove(owner).remove(pendingLedger).apply();
        if (outcome == null) updateSubmission250("exists".equals(result)
            ? "任务已存在 · 可在主下载器查看" : "已加入主下载器 · 可在下载页查看进度");
        else updateSubmission250((rejected ? "提交失败 · " : "等待原请求确认 · ") + ConnectionIssue.message(outcome));
        done.accept(result, outcome);
      });
    });
  }

  static String receiptScope250(String origin,String account){return java.util.UUID.nameUUIDFromBytes((origin+"\n"+account).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();}
  static String accountKey250(JSONObject data){String key=data==null?"":data.optString("account_key","");return key.matches("[a-f0-9]{64}")?key:"";}
  private String receiptAccount250(){return accountKey250(bootstrap);}
  private String legacySiteAccount250(){JSONObject profile=bootstrap==null?null:bootstrap.optJSONObject("profile");return profile==null?"":profile.optString("username","");}
  private boolean currentReceiptLedger250(String ledger){return !receiptAccount250().isEmpty()&&(ledger.startsWith("request:"+api.origin+":"+receiptAccount250()+":")||(!legacySiteAccount250().isEmpty()&&ledger.startsWith("request:"+api.origin+":"+legacySiteAccount250()+":")));}
  private String downloadViewKey250(String id){String accountScope=bootstrap==null?getPreferences(0).getString("verified_account_scope250",""):receiptScope250(api.origin.toString(),receiptAccount250());return "downloads:"+accountScope+":"+id;}
  private String receiptKey250(String kind){return kind+":"+receiptScope250(api==null?"":api.origin.toString(),receiptAccount250());}
  private void clearDownloadSession250(){

    resourceBatchRun = null;
    submitting = false;
    for (ListState state : lists) {
      ResourceBatch batch = state.batch;
      batch.selected.clear(); batch.choosing = false; batch.hasRows = false;
      batch.summary = ""; batch.report = ""; batch.bar = null; batch.redraw = null;
    }
    if (actresses != null) { actresses.dispose(); actresses = null; actressesShown = false; }
    selectedDownloads.clear();downloadClock.removeCallbacks(downloadTick);downloadRefresh=null;downloadFocus=null;downloadPreview=null;downloadSelectFilter=null;selectionChanged=null;saveDownloadPosition=null;applyDeferredDownload250=null;activeDownloadList=null;
    batchInFlight250=false;mutationRevision250++;downloadPageVersion250++;downloadScrolling=false;submissionMessage="";submissionStatus=null;submissionRecovery=null;
    if(downloadCovers!=null){downloadCovers.close();downloadCovers=null;}
  }
  private void reloadChangedSession250(){
    generation++;api.transport.dispatcher().cancelAll();clearDownloadSession250();clearRichView();Arrays.fill(tabs,null);
    for(ListState state:lists){state.version++;state.rows=new JSONArray();state.page=0;state.busy=false;state.replacementPending=false;}
    String saved=sessions.load();if(saved.isEmpty()){login();return;}
    try{String origin=new JSONObject(saved).getString("origin");api=new ApiClient(sessions,origin);getPreferences(0).edit().putString("origin",origin).apply();bootstrap=null;loading();loadBootstrap();}
    catch(Exception e){login();}
  }

  private void rebuildResourceView250(int index){
    ListState state=lists[index];int y=state.scroll==null?0:state.scroll.getScrollY();View old=tabs[index];tabs[index]=buildList(index);
    if(old!=null&&old.getParent()==content){content.removeView(old);content.addView(tabs[index],new LinearLayout.LayoutParams(-1,-1));}
    state.scroll.post(()->state.scroll.scrollTo(0,y));
  }
  private JSONObject resourceViewState250(ListState state)throws JSONException{
    return new JSONObject().put("category",state.category).put("sort",state.sort).put("direction",state.direction).put("free",state.free).put("query",state.query).put("contentFilter",state.contentFilter).put("scroll",state.scroll==null?0:state.scroll.getScrollY());
  }
  private void applyResourceState250(ListState state,JSONObject value){if(value==null)value=new JSONObject();state.category=value.optString("category","");state.sort=value.optString("sort","created");state.direction=value.optString("direction","desc");state.free=value.optBoolean("free");state.query=value.optString("query","");state.contentFilter=MteamContentType.filter(value.optString("contentFilter"));state.draft=state.query;state.restoreY=value.optInt("scroll",-1);}
  private void showResourcePresets250(int index){
    JSONObject presets=MteamViewPreferences250.read(this,"presets:"+index);ArrayList<String> names=new ArrayList<>();names.add("保存当前筛选…");names.add("恢复默认筛选");for(Iterator<String> it=presets.keys();it.hasNext();)names.add(it.next());
    new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("馒头筛选预设").setItems(names.toArray(new String[0]),(dialog,which)->{
      if(which==0){EditText name=input("预设名称",false);new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("保存当前筛选").setView(name).setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{String label=name.getText().toString().trim();if(label.isEmpty()||label.length()>40){Toast.makeText(this,"请输入 1 至 40 字的名称",Toast.LENGTH_SHORT).show();return;}try{presets.put(label,resourceViewState250(lists[index]));MteamViewPreferences250.write(this,"presets:"+index,presets);}catch(Exception ignored){}}).show();return;}
      if(which==1){applyResourceState250(lists[index],new JSONObject());rebuildResourceView250(index);loadList(lists[index],true);return;}
      String label=names.get(which);new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle(label).setItems(new String[]{"应用预设","删除预设"},(d,w)->{if(w==1){presets.remove(label);MteamViewPreferences250.write(this,"presets:"+index,presets);}else{applyResourceState250(lists[index],presets.optJSONObject(label));rebuildResourceView250(index);loadList(lists[index],true);}}).show();
    }).setNegativeButton("关闭",null).show();
  }
  private JSONObject downloadViewState250()throws JSONException{return new JSONObject().put("filter",downloadFilter).put("query",downloadQuery).put("source",downloadSource).put("sort",downloadSort);}
  private void restoreDownloadView250(){JSONObject value=MteamViewPreferences250.read(this,downloadViewKey250(downloaderId));downloadFilter=Math.max(0,Math.min(3,value.optInt("filter",0)));downloadQuery=value.optString("query","");downloadSource=value.optString("source","");downloadSort=value.optString("sort","original");}
  private void restoreViewState250(){downloaderId=DownloadScope250.valid(MteamViewPreferences250.prefs(this).getString("downloader","1"));restoreDownloadView250();for(int i=0;i<2;i++)applyResourceState250(lists[i],MteamViewPreferences250.read(this,"resource:"+i));}
  private void saveViewState250(){
    MteamViewPreferences250.prefs(this).edit().putString("downloader",downloaderId).apply();if(saveDownloadPosition!=null)saveDownloadPosition.run();else try{MteamViewPreferences250.write(this,downloadViewKey250(downloaderId),downloadViewState250());}catch(Exception ignored){}
    for(int i=0;i<2;i++)try{if(lists[i].scroll!=null)MteamViewPreferences250.write(this,"resource:"+i,resourceViewState250(lists[i]));}catch(Exception ignored){}
  }
  private void updateSubmission250(String value) {
    submissionMessage = value;
    if (submissionStatus != null) {
      submissionStatus.setText(value);
      submissionStatus.setVisibility(value.isEmpty() ? View.GONE : View.VISIBLE);
    }
    if (submissionRecovery != null) {
      submissionRecovery.setVisibility(value.isEmpty() ? View.GONE : View.VISIBLE);
      submissionRecovery.setText(getPreferences(0).contains(receiptKey250("pending_submission"))
          ? "核对上次提交" : "查看主下载器");
      submissionRecovery.setEnabled(!submitting);
    }
    refreshResourceBatchBars();
  }

  private void recoverSubmission250() {
    if (submitting || resourceBatchRun != null) return;
    final String owner = receiptKey250("pending_submission");
    final String ledgerKey = receiptKey250("pending_submission_ledger");
    final android.content.SharedPreferences prefs = getPreferences(0);
    final String ledger = prefs.getString(ledgerKey, "");
    if (!currentReceiptLedger250(ledger)) {
      updateSubmission250("无法确认原请求所属账号，请回原 NAS 账号检查回执");
      return;
    }
    final JSONObject pending;
    try { pending = new JSONObject(prefs.getString(owner, "")); pending.getString("request_id"); }
    catch (JSONException error) { updateSubmission250("没有可恢复的原请求"); return; }
    submitting = true;
    updateSubmission250("正在核对上次提交…");
    final int epoch = generation;
    final ApiClient client = api;
    executor.execute(() -> {
      String message;
      boolean confirmed = false;
      try {
        JSONObject result = client.call("/download-status/" + pending.optString("request_id"), null);
        String status = result.optString("status");
        confirmed = "added".equals(status) || "exists".equals(status);
        message = confirmed ? "NAS 已确认原请求 · 可在主下载器查看任务" : "原请求仍待确认";
      } catch (Exception error) { message = "原请求尚未确认 · " + ConnectionIssue.message(error); }
      final String statusMessage = message;
      final boolean resolved = confirmed;
      runOnUiThread(() -> {
        if (isFinishing() || generation != epoch || !owner.equals(receiptKey250("pending_submission"))) return;
        submitting = false;
        if (resolved) {
          prefs.edit().remove(ledger).remove(owner).remove(ledgerKey).apply();
          for (ListState state : lists) resolveBatchReceipt(state.batch, pending.optString("id"), statusMessage);
          if (actresses != null && actresses.resourceBatch() != null)
            resolveBatchReceipt(actresses.resourceBatch(), pending.optString("id"), statusMessage);
        }
        updateSubmission250(statusMessage);
        Toast.makeText(this, statusMessage, Toast.LENGTH_LONG).show();
      });
    });
  }

  private void resolveBatchReceipt(ResourceBatch batch, String id, String message) {
    if (batch.selected.remove(id) == null) return;
    if (batch.summary.contains("待确认")) {
      batch.summary = "原请求已确认 · 剩余勾选 " + batch.selected.size() + " 项";
      batch.report = message + "\n\n" + batch.report;
    }
    if (batch.selected.isEmpty()) batch.choosing = false;
    if (batch.redraw != null) batch.redraw.run();
  }

  private void toggleDownloadSelection250(JSONObject item){String hash=item.optString("hash");if(selectedDownloads.contains(hash))selectedDownloads.remove(hash);else if(selectedDownloads.size()<100)selectedDownloads.add(hash);else Toast.makeText(this,"每批最多选择 100 个任务",Toast.LENGTH_SHORT).show();if(selectionChanged!=null)selectionChanged.run();}
  private void confirmBatch250(JSONObject frozen,TextView status,Runnable done){
    final int confirmationEpoch=generation;final String confirmationOwner=receiptKey250("pending_batch");
    Runnable confirmed=()->{if(confirmationEpoch!=generation||!confirmationOwner.equals(receiptKey250("pending_batch"))){status.setText("账号会话已变化，请重新选择任务确认");return;}executeBatch250(frozen,status,done);};
    LinearLayout box=column();box.setPadding(dp(20),0,dp(20),0);JSONArray hashes=frozen.optJSONArray("hashes");String action=frozen.optString("action");
    box.addView(text(DownloadScope250.name(frozen.optString("downloader_id"))+" · 已冻结 "+hashes.length()+" 个任务\n后续刷新或筛选不会改变本次操作范围。",14,INK));
    TextView exact=text(hashes.toString(),11,MUTED);exact.setTextIsSelectable(true);ScrollView identities=new ScrollView(this);identities.addView(exact);box.addView(identities,new LinearLayout.LayoutParams(-1,dp(100)));
    CheckBox files=new CheckBox(this);files.setText("同时永久删除已下载文件");files.setMinHeight(dp(48));if("delete".equals(action))box.addView(files);
    new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("delete".equals(action)?"确认批量删除":"pause".equals(action)?"确认批量暂停":"确认批量继续").setView(box).setNegativeButton("取消",null).setPositiveButton("确认",(d,w)->{
      try{frozen.put("delete_files",files.isChecked()).put("confirm_delete_files",files.isChecked());}catch(Exception ignored){}
      if(files.isChecked())new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("永久删除任务和文件？").setMessage("将删除 "+DownloadScope250.name(frozen.optString("downloader_id"))+" 中已冻结的 "+hashes.length()+" 个任务及文件，无法恢复。").setNegativeButton("取消",null).setPositiveButton("删除任务和文件",(d2,w2)->confirmed.run()).show();
      else confirmed.run();
    }).show();
  }
  private boolean batchInFlight250;private int mutationRevision250,downloadPageVersion250;
  private void executeBatch250(JSONObject frozen,TextView status,Runnable done){
    if(batchInFlight250)return;
    if(receiptAccount250().isEmpty()){status.setText("账号校验信息未就绪，请在设置检查连接和后端版本");return;}
    if(getPreferences(0).contains(receiptKey250("pending_batch"))){status.setText("上次操作尚未确认 · 点击检查原回执，不会重新发送");return;}
    if(!getPreferences(0).edit().putString(receiptKey250("pending_batch"),frozen.toString()).putString(receiptKey250("pending_batch_origin"),api.origin.toString()).commit()){status.setText("无法保存操作回执，本次未发送");return;}
    batchInFlight250=true;mutationRevision250++;status.setText("正在发送已冻结的操作…");final String receiptOwner=receiptKey250("pending_batch");final int epoch=generation;final ApiClient captured=api;
    executor.execute(()->{try{JSONObject result=captured.call("/task-batch",frozen);runOnUiThread(()->{if(isFinishing()||epoch!=generation||!receiptOwner.equals(receiptKey250("pending_batch")))return;batchInFlight250=false;finishBatch250(result,status,done);});}catch(Exception e){runOnUiThread(()->{if(isFinishing()||epoch!=generation||!receiptOwner.equals(receiptKey250("pending_batch")))return;batchInFlight250=false;status.setText("操作结果未确认 · "+ConnectionIssue.message(e)+"；点击检查回执，不会自动重试");done.run();});}});
  }
  private void finishBatch250(JSONObject result,TextView status,Runnable done){
    String state=result.optString("status");JSONArray results=result.optJSONArray("results");boolean uncertain=!"accepted".equals(state)&&!"rejected".equals(state);StringBuilder detail=new StringBuilder(DownloadScope250.result(result));
    if(results!=null)for(int i=0;i<results.length();i++){JSONObject row=results.optJSONObject(i);if(row==null)continue;String itemState=row.optString("status");if("uncertain".equals(itemState))uncertain=true;if(!"accepted".equals(itemState))detail.append("\n").append(row.optString("hash")).append(" · ").append(itemState).append(" ").append(row.optString("error_code",""));}
    if(!uncertain)getPreferences(0).edit().remove(receiptKey250("pending_batch")).apply();status.setText(detail.toString());done.run();
  }
  private void recoverBatch250(TextView status,Runnable done){
    if(batchInFlight250)return;if(!api.origin.toString().equals(getPreferences(0).getString(receiptKey250("pending_batch_origin"),api.origin.toString()))){status.setText("待确认操作属于原服务器；请连接原服务器后检查回执");return;}try{JSONObject pending=new JSONObject(getPreferences(0).getString(receiptKey250("pending_batch"),"{}"));String id=pending.getString("request_id");final String receiptOwner=receiptKey250("pending_batch");batchInFlight250=true;status.setText("正在检查原操作回执…");request(client->client.call("/task-batch-status/"+id,null),result->{batchInFlight250=false;finishBatch250(result,status,done);},()->{batchInFlight250=false;status.setText("原操作仍未确认；保留回执，不会自动重试");},false,()->receiptOwner.equals(receiptKey250("pending_batch")),true);}catch(Exception e){status.setText("没有待确认的操作回执");}
  }
  static String taskDiagnosis250(JSONObject result){
    JSONObject sections=result.optJSONObject("sections");StringBuilder text=new StringBuilder();String[] keys={"peers","trackers","disk","properties"},labels={"连接与 Peer","Tracker","磁盘","排队与属性"};
    for(int i=0;i<keys.length;i++){JSONObject part=sections==null?null:sections.optJSONObject(keys[i]);text.append(labels[i]).append("\n");if(part==null||!("ok".equals(part.optString("status"))||"available".equals(part.optString("status"))))text.append("暂不可用；无法确认原因");else text.append(diagnosisValues250(part.opt("data")));text.append("\n\n");}
    return text.append("连接数为零不等于连接故障；排队由下载器名额决定。Tracker 正常也不保证立即上传。磁盘余量仅表示该下载器报告的文件系统空间，不是单任务实际占用。").toString();
  }
  private static String diagnosisValues250(Object data){if(data==null||data==JSONObject.NULL)return "未提供观测值";if(data instanceof JSONArray){JSONArray values=(JSONArray)data;StringBuilder out=new StringBuilder();for(int i=0;i<Math.min(20,values.length());i++)out.append(diagnosisValues250(values.opt(i))).append("\n");return out.length()==0?"未观察到记录":out.toString();}if(data instanceof JSONObject){JSONObject values=(JSONObject)data;StringBuilder out=new StringBuilder();for(Iterator<String> it=values.keys();it.hasNext();){String key=it.next();if(key.toLowerCase(Locale.ROOT).matches(".*(url|token|passkey|password|secret|ip_address).*"))continue;out.append(diagnosisLabel250(key)).append("：").append(diagnosisValue250(key,values.opt(key))).append("\n");}return out.length()==0?"未提供观测值":out.toString();}if("downloader_default_save_filesystem".equals(String.valueOf(data)))return "默认保存目录所在文件系统（不代表任务目录已验证）";if(data instanceof Boolean)return Boolean.TRUE.equals(data)?"是":"否";return String.valueOf(data);}
  static String diagnosisValue250(String key,Object value){
    if(value==null||value==JSONObject.NULL)return "未提供观测值";
    if(value instanceof Number){double n=((Number)value).doubleValue();if(!Double.isFinite(n)||n<0)return "未提供观测值";
      if(Arrays.asList("free_bytes","free_space","free_space_on_disk","total_uploaded","total_downloaded","total_size").contains(key)){
        String[] units={"B","KiB","MiB","GiB","TiB"};int unit=0;while(n>=1024&&unit<units.length-1){n/=1024;unit++;}return String.format(Locale.CHINA,unit==0?"%.0f %s":"%.2f %s",n,units[unit]);
      }
      if("addition_date".equals(key)||"completion_date".equals(key)){if(n<=0||n>Long.MAX_VALUE/1000d)return "尚未记录";return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm z",Locale.CHINA).format(new java.util.Date((long)(n*1000)))+"（手机时区）";}
      if("eta".equals(key)||"time_elapsed".equals(key)||"seeding_time".equals(key)){if("eta".equals(key)&&n==8640000)return "暂无可靠估算";long sec=(long)n;long days=sec/86400,hours=(sec%86400)/3600,minutes=(sec%3600)/60;return days>0?days+" 天 "+hours+" 小时":hours>0?hours+" 小时 "+minutes+" 分钟":minutes>0?minutes+" 分钟 "+sec%60+" 秒":sec+" 秒";}
    }
    if("status".equals(key)&&value instanceof String){String status=(String)value;if("ok".equals(status))return "可读取";if("error".equals(status))return "该项读取失败";if("unknown".equals(status))return "暂未确认";}
    return diagnosisValues250(value);
  }
  private static String diagnosisLabel250(String key){switch(key){case "count":return "数量";case "connected":return "已连接";case "seeds":case "num_seeds":return "做种连接";case "peers":case "num_leechs":return "下载连接";case "free_bytes":case "free_space":case "free_space_on_disk":return "可用空间";case "task_path_verified":return "任务目录已验证";case "explanation":return "观测说明";case "scope":return "观测范围";case "downloading_count":return "下载连接数";case "uploading_count":return "上传连接数";case "peers_total":return "已知下载节点";case "seeds_total":return "已知做种节点";case "total_uploaded":return "累计上传";case "total_downloaded":return "累计下载";case "time_elapsed":return "已运行";case "seeding_time":return "已做种";case "addition_date":return "添加时间";case "completion_date":return "完成时间";case "priority":return "排队优先级";case "queueing":return "排队开关";case "status":return "状态";case "message":return "说明";case "host":return "主机";case "total":return "总数";case "eta":return "预计剩余";case "availability":return "可用度";case "total_size":return "任务总大小";default:return key;}}

  private static boolean downloadComplete(JSONObject item) {
    double progress = item.optDouble("progress", 0);
    return !Double.isNaN(progress) && !Double.isInfinite(progress) && progress >= 1;
  }

  private static boolean downloadPaused(JSONObject item) {
    String state = item.optString("state").toLowerCase(Locale.ROOT);
    return state.startsWith("paused") || state.startsWith("stopped") || state.equals("stoped");
  }

  static String downloadCompletionTime(JSONObject item) {
    if (!downloadComplete(item)) return "尚未完成";
    double seconds = item.optDouble("completion_on", Double.NaN);
    if (!Double.isFinite(seconds) || seconds <= 0 || seconds > 253402300799L || seconds != Math.floor(seconds)) return "未记录";
    return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
        .format(new java.util.Date((long) seconds * 1000));
  }

  private void updateDownloadStatusVisibility(TextView status,boolean failed){if(status.getParent() instanceof View)((View)status.getParent()).setVisibility(failed?View.VISIBLE:View.GONE);}
  private View buildDownloads() {
    LinearLayout wrap = column();wrap.setPadding(dp(14),dp(2),dp(14),0);
    final String scope=downloaderId;final int viewVersion=++downloadPageVersion250;
    // A new list must not inherit an interrupted gesture from the previous downloader.
    downloadScrolling=false;
    selectedDownloads.clear();
    Button scopePicker=compactButton(DownloadScope250.name(scope).replace(" 下载器","")+"  ⌄",()->{});
    scopePicker.setTag("download-scope-selector");scopePicker.setSingleLine(true);scopePicker.setEllipsize(android.text.TextUtils.TruncateAt.END);scopePicker.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
    scopePicker.setContentDescription("选择下载器，当前："+DownloadScope250.name(scope));
    Studio.picker(scopePicker);
    LinearLayout header=(LinearLayout)shell.findViewWithTag("suite-header");
    for(String tag:new String[]{"download-scope-selector","download-filter-toggle","download-header-gap"}){
      View stale=header.findViewWithTag(tag);if(stale!=null)header.removeView(stale);
    }
    LinearLayout.LayoutParams scopeParams=new LinearLayout.LayoutParams(-2,dp(44));scopeParams.leftMargin=dp(10);
    header.addView(scopePicker,header.indexOfChild(heading)+1,scopeParams);
    View spacer=new View(this);spacer.setTag("download-header-gap");
    header.addView(spacer,header.indexOfChild(scopePicker)+1,new LinearLayout.LayoutParams(0,1,1));
    scopePicker.setOnClickListener(v->{PopupMenu menu=new com.cloudcoco.mteam.SuitePopup(this,scopePicker);for(String id:new String[]{"1","2","3","4"})menu.getMenu().add(0,Integer.parseInt(id),Integer.parseInt(id),DownloadScope250.name(id)).setCheckable(true).setChecked(scope.equals(id));
      menu.setOnMenuItemClickListener(choice->{String id=String.valueOf(choice.getItemId());if(scope.equals(id))return true;saveViewState250();homeTaskDetail="";downloaderId=id;restoreDownloadView250();selectedDownloads.clear();tabs[3]=null;switchTab(3);return true;});menu.show();});
    TextView status = text(DownloadScope250.name(scope)+" · 正在读取…", 11, MUTED);status.setGravity(Gravity.CENTER_VERTICAL);status.setMaxLines(2);status.setTag("download-freshness");
    long[] updatedAt={0};boolean[] readFailed={false};String[] lastReadFailure={""};String[] downloaderName={DownloadScope250.name(scope)};
    Runnable fresh=()->{String age=updatedAt[0]==0?"尚未更新":Math.max(0,(android.os.SystemClock.elapsedRealtime()-updatedAt[0])/1000)+" 秒前更新";
      updateDownloadStatusVisibility(status,readFailed[0]);status.setText(readFailed[0]?"连接暂时失败 · 已保留列表\n"+lastReadFailure[0]+" · "+age:downloaderName[0]+" · "+age);};
    LinearLayout toolbar=row();toolbar.addView(status,new LinearLayout.LayoutParams(0,dp(48),1));
    toolbar.setVisibility(View.GONE);wrap.addView(toolbar);
    TransferMeter summary=new TransferMeter(this);summary.setTag("download-summary");wrap.addView(summary,new LinearLayout.LayoutParams(-1,-2));
    LinearLayout filterBox=column();filterBox.setTag("download-search-panel");filterBox.setVisibility(View.GONE);wrap.addView(filterBox);
    EditText query=input("搜索下载名称或任务哈希",false);query.setTag("download-query");query.setTextSize(13);query.setText(downloadQuery);filterBox.addView(query,new LinearLayout.LayoutParams(-1,dp(48)));
    LinearLayout options=row();Button source=compactButton("全部站点 ▾",()->{}),sort=compactButton("列表顺序 ▾",()->{});source.setText((downloadSource.isEmpty()?"全部站点":downloadSource)+" ▾");sort.setText((downloadSort.equals("added")?"最近添加":downloadSort.equals("upload")?"上传速度":downloadSort.equals("size")?"体积从大到小":"列表顺序")+" ▾");source.setTag("download-site-filter");sort.setTag("download-sort");options.addView(source,new LinearLayout.LayoutParams(0,dp(48),1));options.addView(sort,new LinearLayout.LayoutParams(0,dp(48),1));filterBox.addView(options);
    LinearLayout filters = row();
    HorizontalScrollView filterScroll=new HorizontalScrollView(this);filterScroll.setTag("download-filter-scroll");filterScroll.setFillViewport(true);filterScroll.setHorizontalScrollBarEnabled(true);filterScroll.setHorizontalFadingEdgeEnabled(true);filterScroll.setFadingEdgeLength(dp(12));filterScroll.setContentDescription("下载状态筛选，可左右滑动查看全部分类");
    filterScroll.addView(filters,new FrameLayout.LayoutParams(-1,-2));wrap.addView(filterScroll,new LinearLayout.LayoutParams(-1,-2));
    Button[] filterButtons = new Button[4];
    String[] labels = {"下载中", "做种", "全部", "暂停"};
    filters.setTag("download-filters");
    JSONArray[] snapshot = {null};
    Set<String> busy = new HashSet<>();
    int[] revision = {0};
    boolean[] reading = {false}, refreshPending={false};
    Runnable[] deferredRead = {null};
    applyDeferredDownload250=()->{if(scope.equals(downloaderId)&&viewVersion==downloadPageVersion250&&!downloadScrolling&&getWindow().getDecorView().hasWindowFocus()&&deferredRead[0]!=null){Runnable apply=deferredRead[0];deferredRead[0]=null;apply.run();}};
    ListView list=new ListView(this);activeDownloadList=list;list.setTag("download-task-list");
    list.setDivider(new android.graphics.drawable.ColorDrawable(palette.border));list.setDividerHeight(1);Studio.panel(list,20);
    list.setSelector(android.R.color.transparent);
    list.setOnScrollListener(new AbsListView.OnScrollListener(){public void onScroll(AbsListView v,int f,int n,int total){}public void onScrollStateChanged(AbsListView v,int state){if(viewVersion!=downloadPageVersion250||activeDownloadList!=v||!downloadVisible())return;downloadScrolling=state!=SCROLL_STATE_IDLE;if(!downloadScrolling&&applyDeferredDownload250!=null)applyDeferredDownload250.run();}});
    list.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){}public void onViewDetachedFromWindow(View v){if(viewVersion==downloadPageVersion250&&activeDownloadList==v)downloadScrolling=false;}});
    TextView empty=text("",14,MUTED);empty.setGravity(Gravity.CENTER);
    FrameLayout listFrame=new FrameLayout(this);downloadPages=listFrame;listFrame.addView(list,new FrameLayout.LayoutParams(-1,-2));listFrame.addView(empty,new FrameLayout.LayoutParams(-1,-1));list.setEmptyView(empty);
    wrap.addView(listFrame,new LinearLayout.LayoutParams(-1,0,1));
    ArrayList<JSONObject> visibleItems=new ArrayList<>();boolean[] resetScroll={false};
    Button refresh = button("刷新进度", () -> {});ActionButtons.flat(refresh);
    if(!downloadQuery.isEmpty()||!downloadSource.isEmpty())filterBox.setVisibility(View.VISIBLE);
    View filterToggle=ReferenceUi.action(this,"search","查找下载任务",()->{filterBox.setVisibility(filterBox.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);});filterToggle.setTag("download-filter-toggle");header.addView(filterToggle,header.indexOfChild(spacer)+1,new LinearLayout.LayoutParams(dp(44),dp(48)));
    toolbar.addView(refresh,new LinearLayout.LayoutParams(-2,dp(48)));
    Button retentionHistory=compactButton("记录",()->new SuiteDialog.Builder(this).setTitle("下载记录")
      .setItems(new String[]{"PT 提交记录","转入永久保存记录"},(d,i)->{if(i==0)BatchJournal.show(this);else showRetentionHistory();})
      .setNegativeButton("关闭",null).show());retentionHistory.setTag("retention-history");toolbar.addView(retentionHistory,new LinearLayout.LayoutParams(-2,dp(48)));
    TextView batchState=text("长按任务进入多选（最多 100 项）",12,MUTED);batchState.setTag("download-batch-status");wrap.addView(batchState,wrap.indexOfChild(listFrame));batchState.setVisibility(View.GONE);
    LinearLayout batchBar=row();batchBar.setTag("download-batch-controls");wrap.addView(batchBar,wrap.indexOfChild(listFrame));
    Runnable[] render = new Runnable[1], load = new Runnable[1];
    Runnable refreshAfterAction=()->{if(!scope.equals(downloaderId)||viewVersion!=downloadPageVersion250)return;revision[0]++;deferredRead[0]=null;refreshPending[0]=true;selectedDownloads.clear();render[0].run();load[0].run();};
    for(String operation:new String[]{"pause","resume","delete"}){Button action=compactButton(operation.equals("pause")?"暂停":operation.equals("resume")?"继续":"删除",()->{
      try{JSONObject frozen=DownloadScope250.freeze(scope,new ArrayList<>(selectedDownloads),operation,false);confirmBatch250(frozen,batchState,refreshAfterAction);}catch(Exception e){batchState.setText(e.getMessage());}
    });action.setTag("download-batch-"+operation);batchBar.addView(action,new LinearLayout.LayoutParams(0,dp(48),1));}
    Button clear=compactButton("退出",()->{selectedDownloads.clear();render[0].run();});batchBar.addView(clear,new LinearLayout.LayoutParams(0,dp(48),1));batchBar.setVisibility(View.GONE);
    Button recoverBatch=compactButton("检查操作回执",()->recoverBatch250(batchState,refreshAfterAction));recoverBatch.setTag("download-batch-recover");wrap.addView(recoverBatch,wrap.indexOfChild(listFrame));recoverBatch.setVisibility(getPreferences(0).contains(receiptKey250("pending_batch"))?View.VISIBLE:View.GONE);
    batchState.setOnClickListener(v->{if(getPreferences(0).contains(receiptKey250("pending_batch")))recoverBatch250(batchState,refreshAfterAction);});
    selectionChanged=()->render[0].run();
    java.util.function.BiConsumer<JSONObject, String> runAction = (item, action) -> {
      if(!selectedDownloads.isEmpty()){toggleDownloadSelection250(item);return;}
      try {
        JSONObject frozen=DownloadScope250.freeze(scope,Collections.singletonList(item.optString("hash")),action,"delete".equals(action));
        executeBatch250(frozen,batchState,()->{recoverBatch.setVisibility(getPreferences(0).contains(receiptKey250("pending_batch"))?View.VISIBLE:View.GONE);refreshAfterAction.run();});
      }catch(Exception e){batchState.setText(e.getMessage());}

    };
    BaseAdapter adapter=new BaseAdapter(){
      public int getCount(){return visibleItems.size();}
      public Object getItem(int position){return visibleItems.get(position);}
      public long getItemId(int position){return position;}
      public View getView(int position,View recycled,ViewGroup parent){DownloadTaskCard card=recycled instanceof DownloadTaskCard?(DownloadTaskCard)recycled:new DownloadTaskCard(busy,runAction,false);card.bind(visibleItems.get(position));return card;}
    };
    list.setAdapter(adapter);
    render[0] = () -> {
      batchBar.setVisibility(selectedDownloads.isEmpty()?View.GONE:View.VISIBLE);batchState.setVisibility(selectedDownloads.isEmpty()?View.GONE:View.VISIBLE);
      recoverBatch.setVisibility(getPreferences(0).contains(receiptKey250("pending_batch"))?View.VISIBLE:View.GONE);
      if(!selectedDownloads.isEmpty())batchState.setText("已冻结选择 "+selectedDownloads.size()+" 项 · "+DownloadScope250.name(scope));
      int oldPosition=resetScroll[0]?0:list.getFirstVisiblePosition();
      String anchor=!resetScroll[0]&&oldPosition<visibleItems.size()?visibleItems.get(oldPosition).optString("hash"):null;
      int offset=resetScroll[0]||list.getChildCount()==0?0:list.getChildAt(0).getTop();
      resetScroll[0]=false;visibleItems.clear();
      JSONArray items = snapshot[0];
      java.util.List<JSONObject> matches=DownloadScope250.select(items,2,downloadQuery,downloadSource,"original");
      int total=matches.size(),completed=0;for(JSONObject item:matches)if(downloadComplete(item))completed++;
      double[] sums=DownloadListModel.summary(items);
      if(items!=null)summary.sample(sums[0],sums[1],updatedAt[0]);
      summary.setOnClickListener(v->new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle(DownloadScope250.name(scope)+"传输概况").setMessage("统计范围："+DownloadScope250.name(scope)+"全部任务\n下载速度："+size(sums[0])+"/s\n上传速度："+size(sums[1])+"/s\n正在传输："+(int)sums[2]+" 个\n全部任务："+(int)sums[3]+" 个\n已完成："+(int)sums[4]+" 个\n已下载数据："+size(sums[5])+"\n\n统计来自最近一次成功读取。").setPositiveButton("关闭",null).show());
      int[] counts = {DownloadScope250.select(items,0,downloadQuery,downloadSource,"original").size(),DownloadScope250.select(items,1,downloadQuery,downloadSource,"original").size(),total,DownloadScope250.select(items,3,downloadQuery,downloadSource,"original").size()};
      for (int i = 0; i < 4; i++) {
        filterButtons[i].setText(labels[i]);filterButtons[i].setTooltipText(counts[i]+" 个任务");
        Studio.tab(filterButtons[i],i==downloadFilter);
        filterButtons[i].setContentDescription(labels[i]+"，"+counts[i]+" 个任务；长按查看完整数量");
        filterButtons[i].setOnLongClickListener(v->{new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("下载任务数量").setMessage("未完成："+counts[0]+"\n已完成·做种："+counts[1]+"\n全部："+counts[2]).setPositiveButton("知道了",null).show();return true;});
      }
      empty.setText(items==null?(readFailed[0]?"读取暂时失败，将自动重试。":""):total==0?DownloadScope250.name(scope)+"目前没有任务。":downloadFilter==0?"目前没有正在下载的任务。":downloadFilter==3?"目前没有暂停任务。":"目前没有做种任务。");
      visibleItems.addAll(DownloadScope250.select(items,downloadFilter,downloadQuery,downloadSource,downloadSort));
      if(items!=null&&visibleItems.isEmpty()&&(!downloadQuery.isEmpty()||!downloadSource.isEmpty()))empty.setText("没有匹配任务，试试清除搜索或站点筛选。");
      adapter.notifyDataSetChanged();
      int position=Math.min(oldPosition,Math.max(0,visibleItems.size()-1));
      if(anchor!=null)for(int i=0;i<visibleItems.size();i++)if(anchor.equals(visibleItems.get(i).optString("hash"))){position=i;break;}
      final int restoredPosition=position;list.post(()->list.setSelectionFromTop(restoredPosition,offset));
    };
    query.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence t,int st,int count,int after){}public void afterTextChanged(android.text.Editable e){}public void onTextChanged(CharSequence t,int st,int before,int count){downloadQuery=t.toString();resetScroll[0]=true;render[0].run();}});
    source.setOnClickListener(v->{PopupMenu menu=new com.cloudcoco.mteam.SuitePopup(this,source);java.util.List<String> sites=new ArrayList<>();sites.add("");if(snapshot[0]!=null)for(int i=0;i<snapshot[0].length();i++){JSONObject item=snapshot[0].optJSONObject(i);if(item!=null&&!sites.contains(DownloadListModel.site(item)))sites.add(DownloadListModel.site(item));}
      for(int i=0;i<sites.size();i++)menu.getMenu().add(0,i,i,i==0?"全部站点":sites.get(i));menu.setOnMenuItemClickListener(chosen->{downloadSource=sites.get(chosen.getItemId());source.setText((downloadSource.isEmpty()?"全部站点":downloadSource)+" ▾");resetScroll[0]=true;render[0].run();return true;});menu.show();});
    sort.setOnClickListener(v->{PopupMenu menu=new com.cloudcoco.mteam.SuitePopup(this,sort);String[] keys={"original","added","upload","size"},captions={"列表顺序","最近添加","上传速度","体积从大到小"};for(int i=0;i<keys.length;i++)menu.getMenu().add(0,i,i,captions[i]);menu.setOnMenuItemClickListener(chosen->{downloadSort=keys[chosen.getItemId()];sort.setText(captions[chosen.getItemId()]+" ▾");resetScroll[0]=true;render[0].run();return true;});menu.show();});
    downloadFocus=()->{if(viewVersion!=downloadPageVersion250)return;if(!pendingDownloadHash.isEmpty()){query.setText(pendingDownloadHash);filterBox.setVisibility(View.VISIBLE);resetScroll[0]=true;render[0].run();pendingDownloadHash="";}};
    int[] filterPositions={0,0,0,0},filterOffsets={0,0,0,0};
    JSONObject savedPosition=MteamViewPreferences250.read(this,downloadViewKey250(scope));
    for(int i=0;i<4;i++){filterPositions[i]=savedPosition.optInt("position"+i,0);filterOffsets[i]=savedPosition.optInt("offset"+i,0);}
    boolean[] restorePosition={true};
    saveDownloadPosition=()->{filterPositions[downloadFilter]=list.getFirstVisiblePosition();filterOffsets[downloadFilter]=list.getChildCount()==0?0:list.getChildAt(0).getTop();try{JSONObject state=downloadViewState250();for(int i=0;i<4;i++)state.put("position"+i,filterPositions[i]).put("offset"+i,filterOffsets[i]);MteamViewPreferences250.write(this,downloadViewKey250(scope),state);}catch(Exception ignored){}};
    downloadPreview=choice->{LinearLayout preview=column();preview.setPadding(0,0,0,0);preview.setBackground(SuiteTheme.backdrop(this));int shown=0;java.util.List<JSONObject> previewItems=DownloadScope250.select(snapshot[0],choice,downloadQuery,downloadSource,downloadSort);for(int n=Math.min(filterPositions[choice],Math.max(0,previewItems.size()-1));n<previewItems.size();n++){JSONObject item=previewItems.get(n);if(shown++>=10)break;View card=downloadCard(item,busy,runAction,true);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);preview.addView(card,lp);}if(shown==0)preview.addView(text("此分类暂无任务",14,MUTED));else preview.scrollTo(0,Math.max(0,-filterOffsets[choice]));return preview;};
    downloadSelectFilter=choice->{
      if(choice<0||choice>3||choice==downloadFilter)return;
      int previous=downloadFilter;filterPositions[previous]=list.getFirstVisiblePosition();
      filterOffsets[previous]=list.getChildCount()==0?0:list.getChildAt(0).getTop();
      UiMotion.swap(listFrame,()->{downloadFilter=choice;resetScroll[0]=true;render[0].run();
        list.post(()->list.setSelectionFromTop(Math.min(filterPositions[choice],Math.max(0,visibleItems.size()-1)),filterOffsets[choice]));
        filterScroll.post(()->{Button chosen=filterButtons[choice];chosen.requestRectangleOnScreen(new android.graphics.Rect(0,0,chosen.getWidth(),chosen.getHeight()),true);});},Integer.compare(choice,previous));
    };
    for (int i : new int[]{0,1,3,2}) {
      final int choice = i;
      Button filter = button(labels[i], () -> {
        downloadSelectFilter.accept(choice);
      });
      filter.setTextSize(12);filter.setMinWidth(dp(48));filter.setMinimumWidth(dp(48));filter.setMinHeight(dp(48));filter.setMinimumHeight(dp(48));
      // Let the strip scroll when system font scaling needs more room. Never shrink user text.
      filter.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);filter.setSingleLine(true);filter.setMaxLines(1);filter.setHorizontallyScrolling(true);filter.setEllipsize(null);
      filter.setTag("download-filter-"+i);
      filter.setPadding(dp(4), dp(8), dp(4), dp(8)); filter.setAllCaps(false);
      filterButtons[i] = filter;
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
      lp.setMargins(0,dp(5),0,dp(10)); filters.addView(filter, lp);
    }
    render[0].run();
    load[0] = () -> {
      if (reading[0] || !busy.isEmpty() || batchInFlight250) return;
      if(deferredRead[0]!=null){Runnable apply=deferredRead[0];deferredRead[0]=null;apply.run();return;}
      refreshPending[0]=false;reading[0] = true; refresh.setEnabled(false);
      int expected = revision[0], expectedMutation=mutationRevision250;final long requestStartedAt=System.currentTimeMillis();
      String[] failureMessage={""};
      request(client -> {try{return client.call("/downloads?downloader_id="+scope, null);}catch(Exception e){failureMessage[0]=ConnectionIssue.message(e);throw e;}}, data -> {
        reading[0] = false; refresh.setEnabled(true);
        if (expected != revision[0] || expectedMutation!=mutationRevision250 || !scope.equals(downloaderId)){if(refreshPending[0]&&scope.equals(downloaderId))load[0].run();return;} // Replace an old in-flight read after mutation.
        JSONArray items = data.getJSONArray("items");
        String returnedScope=data.getJSONObject("downloader").optString("id",scope);if(!scope.equals(returnedScope))throw new Exception("下载器响应范围不匹配");
        for(int i=0;i<items.length();i++){JSONObject entry=items.optJSONObject(i);if(entry!=null)entry.put("downloader_id",scope);}
        String name = data.getJSONObject("downloader").optString("name");
        Runnable apply=()->{if(expected!=revision[0]||expectedMutation!=mutationRevision250||!scope.equals(downloaderId)||viewVersion!=downloadPageVersion250)return;snapshot[0]=items;downloaderName[0]=name;updatedAt[0]=android.os.SystemClock.elapsedRealtime();readFailed[0]=false;fresh.run();render[0].run();downloadFocus.run();
          if(!homeTaskDetail.isEmpty()&&"1".equals(scope)&&tab==3&&list.isAttachedToWindow()&&hasWindowFocus()){
            String target=homeTaskDetail;homeTaskDetail="";
            JSONObject match=null;
            for(int i=0;i<items.length();i++){
              JSONObject job=items.optJSONObject(i);
              if(job!=null&&target.equalsIgnoreCase(job.optString("hash"))){match=job;break;}
            }
            if(match==null)Toast.makeText(MainActivity.this,"主下载器中已找不到这项任务",Toast.LENGTH_SHORT).show();
            else showDownloadInfo(match);
          }
          SuiteNotifications.observe(MainActivity.this,scope,items,data.optJSONObject("summary"),requestStartedAt);
          if(restorePosition[0]){restorePosition[0]=false;filterScroll.post(()->{Button chosen=filterButtons[downloadFilter];chosen.requestRectangleOnScreen(new android.graphics.Rect(0,0,chosen.getWidth(),chosen.getHeight()),true);});list.post(()->list.setSelectionFromTop(Math.min(filterPositions[downloadFilter],Math.max(0,visibleItems.size()-1)),filterOffsets[downloadFilter]));}};
        if(downloadScrolling||!getWindow().getDecorView().hasWindowFocus())deferredRead[0]=apply;else apply.run();
      }, () -> {
        reading[0] = false; refresh.setEnabled(true);
        if (expected == revision[0]&&scope.equals(downloaderId)) {readFailed[0]=true;lastReadFailure[0]=failureMessage[0];fresh.run();render[0].run();}if(refreshPending[0]&&scope.equals(downloaderId))load[0].run();
      }, true, () -> scope.equals(downloaderId)&&viewVersion==downloadPageVersion250, true);
    };
    View more=shell.findViewWithTag("header-more");if(more!=null)more.setOnClickListener(v->{PopupMenu menu=new SuitePopup(this,more);String[] names={"刷新进度","查找与筛选","留存记录","账号与连接"};for(int i=0;i<names.length;i++)menu.getMenu().add(0,i,i,names[i]);menu.setOnMenuItemClickListener(item->{switch(item.getItemId()){case 0:retryMissingImages();load[0].run();break;case 1:filterBox.setVisibility(filterBox.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);break;case 2:showRetentionHistory();break;default:switchTab(4);}return true;});menu.show();});
    refresh.setOnClickListener(v -> {retryMissingImages();load[0].run();});
    downloadRefresh=()->{fresh.run();load[0].run();}; load[0].run(); return wrap;
  }

  private View downloadCard(JSONObject item,Set<String> busy,java.util.function.BiConsumer<JSONObject,String> action){return downloadCard(item,busy,action,false);}
  private View downloadCard(JSONObject item,Set<String> busy,java.util.function.BiConsumer<JSONObject,String> action,boolean preview){DownloadTaskCard card=new DownloadTaskCard(busy,action,preview);card.bind(item);return card;}
  private final class DownloadTaskCard extends LinearLayout {
    JSONObject item;final Set<String> busy;final java.util.function.BiConsumer<JSONObject,String> action;final boolean preview;
     final ImageView cover;final TextView title,volume,speeds,eta,state,completedAt,percentage;final ResourceBadge site;final ProgressBar progress;final Button delete,toggle,retain;
    String coverKey="";
    DownloadTaskCard(Set<String> busy,java.util.function.BiConsumer<JSONObject,String> action,boolean preview){
      super(MainActivity.this);this.busy=busy;this.action=action;this.preview=preview;setOrientation(VERTICAL);setPadding(dp(13),dp(13),dp(3),dp(13));setBackgroundColor(palette.surface);setLayoutParams(new AbsListView.LayoutParams(-1,-2));
      LinearLayout top=row();cover=new ImageView(MainActivity.this);cover.setTag("download-cover");cover.setScaleType(ImageView.ScaleType.CENTER_CROP);cover.setBackground(bg(palette.surface2,11));cover.setClipToOutline(true);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(dp(66),dp(79));cp.rightMargin=dp(12);top.addView(cover,cp);
      LinearLayout words=column();title=text("",16,INK);title.setTypeface(null,Typeface.BOLD);title.setPadding(0,0,0,dp(6));title.setSingleLine();title.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(title);
      LinearLayout progressRow=row();progress=new ProgressBar(MainActivity.this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);android.graphics.drawable.GradientDrawable track=ReferenceUi.shape(MainActivity.this,palette.border,5),fill=ReferenceUi.shape(MainActivity.this,palette.accent,5);android.graphics.drawable.ClipDrawable clip=new android.graphics.drawable.ClipDrawable(fill,Gravity.LEFT,android.graphics.drawable.ClipDrawable.HORIZONTAL);android.graphics.drawable.LayerDrawable layers=new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{track,clip});layers.setId(0,android.R.id.background);layers.setId(1,android.R.id.progress);progress.setProgressDrawable(layers);progressRow.addView(progress,new LinearLayout.LayoutParams(0,dp(6),1));percentage=text("",12,MUTED);percentage.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);percentage.setPadding(dp(8),0,0,0);progressRow.addView(percentage,new LinearLayout.LayoutParams(dp(42),dp(22)));
      volume=text("",12,MUTED);volume.setTag("download-volume");volume.setPadding(0,0,0,dp(3));volume.setSingleLine();volume.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(volume);words.addView(progressRow);speeds=text("",11,MUTED);eta=text("",11,MUTED);state=text("",11,MUTED);completedAt=text("",11,MUTED);site=new ResourceBadge(MainActivity.this,"",true,10);top.addView(words,new LinearLayout.LayoutParams(0,-2,1));addView(top);
      setOnClickListener(v->{if(selectedDownloads.isEmpty())showDownloadInfo(item);else toggleDownloadSelection250(item);});
      title.setOnClickListener(v->{if(selectedDownloads.isEmpty())showDownloadInfo(item);else toggleDownloadSelection250(item);});state.setOnClickListener(v->{if(selectedDownloads.isEmpty())showDownloadInfo(item);else toggleDownloadSelection250(item);});
      completedAt.setTag("download-completion-time");
      View.OnLongClickListener select=v->{if(preview)return false;toggleDownloadSelection250(item);return true;};setOnLongClickListener(select);title.setOnLongClickListener(select);state.setOnLongClickListener(select);cover.setOnLongClickListener(select);
      LinearLayout controls=row();delete=button("删除",()->{JSONObject selected=item;if(!selectedDownloads.isEmpty()){toggleDownloadSelection250(selected);return;}final int confirmationEpoch=generation;final String confirmationOwner=receiptKey250("pending_batch");new com.cloudcoco.mteam.SuiteDialog.Builder(MainActivity.this).setTitle("删除任务和数据？").setMessage(selected.optString("name")+"\n\n将同时删除 qBittorrent 任务和已下载数据，无法恢复。").setNegativeButton("取消",null).setPositiveButton("删除任务和数据",(d,w)->{if(confirmationEpoch==generation&&confirmationOwner.equals(receiptKey250("pending_batch")))action.accept(selected,"delete");else Toast.makeText(MainActivity.this,"账号会话已变化，请重新确认任务",Toast.LENGTH_LONG).show();}).show();});
      toggle=new Button(MainActivity.this){
        @Override protected void onDraw(android.graphics.Canvas canvas){
          Studio.pauseIcon(canvas,MainActivity.this,getWidth(),getHeight(),item!=null&&downloadPaused(item));
        }
      };
      toggle.setStateListAnimator(null);toggle.setBackground(Studio.ripple(this.getContext(),null,22));toggle.setPadding(0,0,0,0);
      toggle.setOnClickListener(v->{if(selectedDownloads.isEmpty())action.accept(item,downloadPaused(item)?"resume":"pause");else toggleDownloadSelection250(item);});
      controls.addView(delete,new LinearLayout.LayoutParams(0,dp(48),1));controls.addView(toggle,new LinearLayout.LayoutParams(0,dp(48),1));
      retain=compactButton("转入永久保存",()->openRetention(item));retain.setTag("download-retain");retain.setTextSize(ActionButtons.TEXT_SP);retain.setTextColor(SuiteDialog.foreground(palette.accent,palette.surface2));retain.setBackground(bg(palette.surface2,palette.radius));LinearLayout.LayoutParams retainParams=new LinearLayout.LayoutParams(0,dp(48),1.5f);retainParams.leftMargin=dp(6);controls.addView(retain,retainParams);controls.removeView(toggle);LinearLayout.LayoutParams toggleLp=new LinearLayout.LayoutParams(dp(46),dp(48));toggleLp.leftMargin=dp(1);top.addView(toggle,toggleLp);
    }
    void update(TextView view,String value){if(!value.contentEquals(view.getText()))view.setText(value);}
    void bind(JSONObject next){
      item=next;String hash=next.optString("hash");setTag(hash);setBackground(bg(selectedDownloads.contains(hash)?palette.surface2:palette.surface,palette.radius));update(title,(selectedDownloads.contains(hash)?"☑ ":"")+Studio.shortName(next.optString("name")));title.setContentDescription(next.optString("name"));update(volume,Studio.meta(next));volume.setContentDescription(downloadVolume(next)+"  "+size(next.optDouble("download_speed",0))+"/s");update(speeds,"↓ "+size(next.optDouble("download_speed",0))+"/s · ↑ "+size(next.optDouble("upload_speed",0))+"/s");
      String owner=next.optString("downloader_id",downloaderId);retain.setVisibility(!"1".equals(owner)&&selectedDownloads.isEmpty()?View.VISIBLE:View.GONE);retain.setEnabled(!preview&&!busy.contains(hash));
      double value=next.optDouble("progress",0);if(!Double.isFinite(value))value=0;int position=(int)(Math.max(0,Math.min(1,value))*1000);if(progress.getProgress()!=position)progress.setProgress(position);update(percentage,Math.round(position/10f)+"%");
      String label=taskStateLabel(next.optString("state"));update(state,label+"  ⓘ");state.setContentDescription("任务详情："+label);String source=DownloadListModel.site(next);site.setVisibility(source.equals("来源未识别")?View.GONE:View.VISIBLE);if(!source.contentEquals(site.getText())){site.setText(source);site.setContentDescription("站点："+source);site.refresh();}
      update(toggle,selectedDownloads.isEmpty()?taskActionLabel(downloadComplete(next),downloadPaused(next)):selectedDownloads.contains(hash)?"取消选择":"选择");delete.setEnabled(!preview&&!busy.contains(hash));toggle.setEnabled(!preview&&!busy.contains(hash));
      JSONObject retention=next.optJSONObject("retention");if(retention!=null){retain.setText("查看留存进度");delete.setEnabled(false);toggle.setEnabled(false);toggle.setText("留存保护中");}else retain.setText("转入永久保存");toggle.setContentDescription(toggle.getText());toggle.setText("");toggle.invalidate();
       boolean complete=downloadComplete(next);completedAt.setVisibility(complete?View.VISIBLE:View.GONE);update(completedAt,complete?"完成时间："+downloadCompletionTime(next):"");
       eta.setVisibility(complete?View.GONE:View.VISIBLE);update(eta,complete?"":downloadEtaText(next));eta.setContentDescription(complete?"":downloadEtaText(next));
      String key=next.optString("downloader_id","1")+"|"+hash+"|"+next.optString("poster","");if(!coverKey.equals(key)){coverKey=key;cover.setImageResource(android.R.drawable.ic_menu_gallery);cover.setContentDescription("下载封面 · "+next.optString("name"));if(!preview){if(downloadCovers==null)downloadCovers=new DownloadCoverLoader(MainActivity.this,api);downloadCovers.bind(cover,next);}}
    }
  }
  private void openRetention(JSONObject item){
    if(item==null||!selectedDownloads.isEmpty())return;
    try{
      JSONObject frozen=new JSONObject(item.toString());String did=frozen.optString("downloader_id",downloaderId);frozen.put("downloader_id",did);
      final int epoch=generation;final String key=receiptKey250("retention:"+did+":"+frozen.optString("hash"));
      RetentionTransfer.show(this,api,frozen,key,()->{if(downloadRefresh!=null)downloadRefresh.run();},()->!isFinishing()&&epoch==generation&&key.equals(receiptKey250("retention:"+did+":"+frozen.optString("hash"))));
    }catch(JSONException e){Toast.makeText(this,"任务信息无效，请刷新后重试",Toast.LENGTH_SHORT).show();}
  }
  private void showRetentionHistory(){
    final int epoch=generation;
    request(client->client.call("/retentions",null),data->{
      JSONArray jobs=data.optJSONArray("items");if(jobs==null||jobs.length()==0){new SuiteDialog.Builder(this).setTitle("留存记录").setMessage("还没有留存任务。在刷流任务卡上点击「转入永久保存」即可开始。").setPositiveButton("知道了",null).show();return;}
      String[] labels=new String[jobs.length()];for(int i=0;i<jobs.length();i++){JSONObject job=jobs.getJSONObject(i);labels[i]=job.optString("name",job.optString("hash"))+"\n"+job.optString("message");}
      new SuiteDialog.Builder(this).setTitle("留存记录").setItems(labels,(dialog,index)->{if(epoch!=generation)return;JSONObject job=jobs.optJSONObject(index);if(job==null)return;String key=receiptKey250("retention:"+job.optString("downloader_id")+":"+job.optString("hash"));getSharedPreferences("nas_retention",0).edit().putString(key,job.toString()).commit();openRetention(job);}).setNegativeButton("关闭",null).show();
    },()->new SuiteDialog.Builder(this).setTitle("留存记录").setMessage("暂时无法读取留存记录，请检查连接和后端版本。").setPositiveButton("知道了",null).show(),false,()->epoch==generation,true);
  }
  private void showDownloadInfo(JSONObject item){
    String state=item.optString("state"), explanation;
    switch(state){
      case "queuedUP":explanation="已下载完成，正在等待下载器分配做种名额。";break;
      case "stalledUP":explanation="已参与做种，目前没有正在传输的上传连接；不代表任务被暂停。";break;
      case "queuedDL":explanation="正在等待下载器分配下载名额。";break;
      case "stalledDL":explanation="任务未暂停，正在等待可下载的连接。";break;
      default:explanation=taskStateLabel(state);
    }
    final String explanationText=explanation;
    final JSONObject frozen;try{frozen=new JSONObject(item.toString());frozen.put("downloader_id",item.optString("downloader_id",downloaderId));}catch(JSONException e){return;}
    final String scope=DownloadScope250.valid(frozen.optString("downloader_id"));final int epoch=generation;
    String host=item.optString("host_save_path","");if(host.equals("null"))host="";
    final String mapped=host;final JSONObject[] resource={null};final String[] diagnosis={"正在读取连接、Tracker 与磁盘诊断…"};
    LinearLayout content=column();final RichContentView[] page={null};
    Runnable render=()->{int y=page[0]==null?0:page[0].getScrollY();if(page[0]!=null){content.removeView(page[0]);page[0].destroy();}
      page[0]=new RichContentView(this,api.origin.toString(),RichDocument.task(frozen,resource[0],explanationText,diagnosis[0]),this::openContentLink);
      page[0].setTag("task-resource-content");page[0].restoreReadingPosition(y);
      content.addView(page[0],new LinearLayout.LayoutParams(-1,0,1));};
    if(!"1".equals(scope)){Button save=compactButton("转入永久保存",()->openRetention(frozen));ReferenceUi.chip(save,false);content.addView(save,new LinearLayout.LayoutParams(-1,dp(40)));}
    render.run();TaskDetailsDialog shown=new TaskDetailsDialog(this,content,mapped.isEmpty()?"复制下载器路径":"复制 NAS 路径",()->{
      ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(android.content.ClipData.newPlainText("保存目录",mapped.isEmpty()?frozen.optString("save_path"):mapped));Toast.makeText(this,"路径已复制",Toast.LENGTH_SHORT).show();
    });
    final Runnable[] load={null};load[0]=()->{
      shown.getButton(-1).setEnabled(false);diagnosis[0]="正在读取连接、Tracker 与磁盘诊断…";render.run();
      request(client->client.call("/task-resource?downloader_id="+scope+"&hash="+enc(frozen.optString("hash")),null),data->{if(data.optJSONObject("item")==null&&resource[0]!=null&&resource[0].optJSONObject("item")!=null){Toast.makeText(this,data.optString("message","刷新暂不可用，保留已有资料"),Toast.LENGTH_LONG).show();}else resource[0]=data;render.run();shown.getButton(-1).setEnabled(true);},()->{
        try{if(resource[0]==null||resource[0].optJSONObject("item")==null)resource[0]=new JSONObject().put("message","原网页资料读取失败，请检查连接或后端版本后重试");else Toast.makeText(this,"刷新失败，保留已读取的资料",Toast.LENGTH_SHORT).show();}catch(JSONException ignored){}render.run();shown.getButton(-1).setEnabled(true);
      },false,()->shown.isShowing()&&epoch==generation,true);
      request(client->client.call("/task-detail?downloader_id="+scope+"&hash="+enc(frozen.optString("hash")),null),data->{diagnosis[0]=taskDiagnosis250(data);render.run();},()->{diagnosis[0]="诊断读取失败；当前状态无法证明具体故障原因。";render.run();},false,()->shown.isShowing()&&epoch==generation,true);
    };
    shown.setOnDismissListener(d->{if(page[0]!=null){content.removeView(page[0]);page[0].destroy();page[0]=null;}});shown.show();shown.getButton(-1).setOnClickListener(v->load[0].run());load[0].run();
  }

  static String downloadCount(int count){
    if(count<10000)return Integer.toString(count);
    double unit=count>=100000000?100000000d:10000d;
    return String.format(Locale.CHINA,"%.1f",count/unit).replaceAll("\\.0$","")+(count>=100000000?"亿":"万");
  }

  static String downloadVolume(JSONObject item) {
    double p=item.optDouble("progress",0);if(!Double.isFinite(p))p=0;p=Math.max(0,Math.min(1,p));
    double total=item.optDouble("size",0);String percent=String.format(Locale.CHINA,"%.1f%%",p>=1?100:Math.min(99.9,p*100));
    if(!Double.isFinite(total)||total<=0)return percent+" · 大小待获取";
    double done=item.optDouble("completed_bytes",Double.NaN);boolean estimated=!Double.isFinite(done)||done<0;
    if(estimated)done=total*p;done=Math.max(0,Math.min(total,done));
    return percent+" · "+(estimated&&p>0&&p<1?"约 ":"")+size(done)+" / "+size(total);
  }

  static String downloadEtaText(JSONObject item){
    if(item==null)return "剩余时间：暂不可估";
    double progress=item.optDouble("progress",0);if(!Double.isFinite(progress))progress=0;
    if(progress>=1)return "";
    String state=item.optString("state","").toLowerCase(Locale.ROOT);
    if(state.startsWith("paused")||state.startsWith("stopped")||state.equals("stoped"))return "剩余时间：任务已暂停";
    if("queuedDl".equalsIgnoreCase(item.optString("state")))return "剩余时间：等待下载";
    double seconds=firstNumber(item,"eta","time_remaining","remaining_time");
    if(!validEta(seconds)){
      double total=firstPositive(item,"size","total_size","selected_size");
      double done=firstNonNegative(item,"completed_bytes","downloaded");
      double speed=firstPositive(item,"download_speed","dlspeed");
      if(total>0&&speed>0){
        double remaining=Double.isFinite(done)?Math.max(0,total-done):total*(1-Math.max(0,Math.min(1,progress)));
        seconds=remaining/speed;
      }
    }
    if(!validEta(seconds))return "剩余时间：暂不可估";
    return "预计剩余："+formatEta(seconds);
  }

  private static double firstNumber(JSONObject item,String...keys){for(String key:keys){Object raw=item.opt(key);if(raw==null||raw==JSONObject.NULL)continue;double value;
      try{value=raw instanceof Number?((Number)raw).doubleValue():Double.parseDouble(String.valueOf(raw));}catch(Exception ignored){continue;}
      if(Double.isFinite(value))return value;}return Double.NaN;}
  private static double firstPositive(JSONObject item,String...keys){for(String key:keys){double n=firstNumber(item,key);if(Double.isFinite(n)&&n>0)return n;}return Double.NaN;}
  private static double firstNonNegative(JSONObject item,String...keys){for(String key:keys){double n=firstNumber(item,key);if(Double.isFinite(n)&&n>=0)return n;}return Double.NaN;}
  private static boolean validEta(double seconds){return Double.isFinite(seconds)&&seconds>0&&seconds<8640000;}
  private static String formatEta(double seconds){long total=(long)Math.ceil(seconds);if(total<60)return "少于 1 分钟";long minutes=(total+59)/60;long days=minutes/1440,hours=(minutes%1440)/60,rest=minutes%60;
    if(days>0)return days+" 天"+(hours>0?" "+hours+" 小时":"");
    if(hours>0)return hours+" 小时"+(rest>0?" "+rest+" 分钟":"");
    return minutes+" 分钟";}

  static String taskActionLabel(boolean complete,boolean paused) { return (paused?"继续":"暂停")+(complete?"做种":"下载"); }
  static String taskStateLabel(String state) {
    switch(state){case "queuedUP":return "排队做种";case "uploading":case "forcedUP":return "正在做种";case "stalledUP":return "做种中 · 暂无上传";case "pausedUP":case "stoppedUP":return "做种已暂停";case "queuedDL":return "等待下载";case "downloading":case "forcedDL":return "正在下载";case "stalledDL":return "等待连接";case "pausedDL":case "stoppedDL":return "下载已暂停";case "checkingUP":case "checkingDL":case "checkingResumeData":return "正在校验";case "metaDL":return "获取种子信息";case "error":return "任务错误";case "missingFiles":return "文件缺失";default:return state;}
  }
  private View buildMe() {
    ScrollView scroll = new ScrollView(this);
    LinearLayout body = column();
    scroll.addView(body);
    JSONObject profile=bootstrap.optJSONObject("profile");if(profile==null)profile=new JSONObject();
    LinearLayout identity=DashboardUi.card(this);identity.addView(DashboardUi.identity(this,profile.optString("username","我的账号")));DashboardUi.add(body,identity,12);
    LinearLayout stats=DashboardUi.card(this);
    String[] labels={"上传量","下载量","分享率","魔力值"};String[] values={profile.has("uploaded")?size(profile.optDouble("uploaded")):"—",profile.has("downloaded")?size(profile.optDouble("downloaded")):"—",profile.optString("ratio","—"),profile.optString("bonus","—")};
    for(int i=0;i<4;i+=2){LinearLayout pair=row();for(int j=i;j<i+2;j++)pair.addView(DashboardUi.metric(this,labels[j],values[j],j==0?palette.success:INK),new LinearLayout.LayoutParams(0,-2,1));stats.addView(pair);}DashboardUi.add(body,stats,4);
    body.addView(DashboardUi.section(this,"站点与服务"));
    LinearLayout services=DashboardUi.card(this);services.addView(DashboardUi.action(this,"女优目录","浏览人物与关联资源",8,false,this::openActresses));
    services.addView(DashboardUi.action(this,"馒头网页登录 / 每日保活","打开 NAS 专用浏览器",6,false,()->SuiteNavigation.nasBrowser(this)));
    services.addView(DashboardUi.action(this,"全站栏目","资源、论坛与更多站点功能",7,false,this::openSiteMenu));DashboardUi.add(body,services,4);
    body.addView(DashboardUi.section(this,"连接与账户"));TextView server=text("服务器 · "+api.origin+"\n下载目标 · NAS 主下载器",12,MUTED);server.setTextIsSelectable(true);server.setPadding(dp(12),dp(8),dp(12),dp(12));body.addView(server);
    body.addView(
        DashboardUi.action(this,
            "刷新账号资料","更新站点账户数据",8,false,
            () -> {
              loading();
              Arrays.fill(tabs, null);
              loadBootstrap();
            }));
    body.addView(
        DashboardUi.action(this,
            "清除搜索记录","只清除本机搜索历史",1,false,
            () -> {
              getPreferences(0).edit().remove("history").apply();
              Toast.makeText(this, "搜索记录已清除", Toast.LENGTH_SHORT).show();
            }));
    body.addView(
        DashboardUi.action(this,
            "退出登录 / 更换服务器","管理本机登录",8,true,
            () ->
                new com.cloudcoco.mteam.SuiteDialog.Builder(this)
                    .setTitle("退出登录？")
                    .setMessage("会清除本机 NAS 会话。原站网页的独立登录不受影响。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton(
                        "退出",
                        (d, w) -> {
                          generation++;
                          api.clear();SuiteNotifications.resetObservations(this);
                          for (ListState s : lists) {
                            s.rows = new JSONArray();
                            s.page = 0;
                            s.busy = false;
                          }
                          login();
                        })
                    .show()));

    return scroll;
  }

  private void openSite(String id) {
    startActivity(new Intent(this, SiteActivity.class).putExtra("id", id));
  }

  private void openSiteMenu() {
    request(client -> client.call("/site-menu", null), data -> {
      JSONArray items = data.optJSONArray("items");
      LinearLayout box = column(); box.setPadding(dp(16), 0, dp(16), 0);
      box.addView(text("资源与论坛在 App 内阅读；其他栏目保留站点完整功能，使用独立站点登录。", 13, MUTED));
      EditText query = input("搜索全站栏目…", false); box.addView(query);
      ScrollView scroll = new ScrollView(this); LinearLayout rows = column(); scroll.addView(rows);
      box.addView(scroll, new LinearLayout.LayoutParams(-1, dp(380)));
      AlertDialog dialog = new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("全站栏目").setView(box).setNegativeButton("关闭", null).create();
      HashMap<String, JSONObject> byId = new HashMap<>();
      if (items != null) for (int i = 0; i < items.length(); i++) { JSONObject m = items.optJSONObject(i); if(m != null) byId.put(m.optString("id"), m); }
      Runnable render = () -> {
        rows.removeAllViews(); String filter = query.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (items != null) for (int i = 0; i < items.length(); i++) {
          JSONObject m = items.optJSONObject(i); if (m == null) continue;
          String title = m.optString("title"), parent = m.optString("parent_id"), path = title;
          for (int depth = 0; depth < 6 && byId.containsKey(parent); depth++) {
            JSONObject p = byId.get(parent); path = p.optString("title") + " / " + path; parent = p.optString("parent_id");
          }
          if (!path.toLowerCase(Locale.ROOT).contains(filter)) continue;
          String url = m.optString("url");
          if (url.isEmpty()) { rows.addView(text(path, 14, MUTED)); continue; }
          rows.addView(button(path, () -> { dialog.dismiss(); openMenuUrl(url); }));
        }
        if (rows.getChildCount() == 0) rows.addView(text("没有匹配的栏目", 14, MUTED));
      };
      query.addTextChangedListener(new android.text.TextWatcher() {
        public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
        public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
        public void afterTextChanged(android.text.Editable e) { }
      }); render.run(); dialog.show();
    }, null);
  }

  private void openMenuUrl(String raw) {
    android.net.Uri u = android.net.Uri.parse(raw);
    if (!TransportPolicy.sitePageOrigin(raw)) { error(new Exception("站点返回的栏目地址不受支持")); return; }
    String path = u.getPath() == null ? "" : u.getPath();
    if (TransportPolicy.siteOrigin(raw) && (path.equals("/showcase") || path.equals("/showcase/"))) { openActresses(); return; }
    if (TransportPolicy.siteOrigin(raw) && u.getQuery() == null && path.equals("/forums")) { switchTab(2); return; }
    if (TransportPolicy.siteOrigin(raw) && u.getQuery() == null && (path.equals("/browse") || path.matches("/browse/(normal|adult|movie|tvshow|music|anime)"))) {
      ListState s = lists[0]; resetCategory(s, path.equals("/browse") ? "" : path.substring(8)); tabs[0] = null; switchTab(0); return;
    }
    startActivity(new Intent(this, SiteActivity.class).putExtra("url", raw));
  }

  private void removeHistory(String term){
    try{JSONArray previous=new JSONArray(getPreferences(0).getString("history","[]")),next=new JSONArray();for(int i=0;i<previous.length();i++)if(!term.equals(previous.optString(i)))next.put(previous.get(i));getPreferences(0).edit().putString("history",next.toString()).apply();}catch(JSONException ignored){}
  }
  private void saveHistory(String q) {
    if (q.isEmpty()) return;
    try {
      JSONArray old = new JSONArray(getPreferences(0).getString("history", "[]")),
          next = new JSONArray();
      next.put(q);
      for (int i = 0; i < old.length() && next.length() < 12; i++)
        if (!q.equals(old.getString(i))) next.put(old.getString(i));
      getPreferences(0).edit().putString("history", next.toString()).apply();
    } catch (Exception ignored) {
    }
  }

  private void history(EditText q, Runnable search) {
    try {
      JSONArray a = new JSONArray(getPreferences(0).getString("history", "[]"));
      String[] values = new String[a.length()];
      for (int i = 0; i < a.length(); i++) values[i] = a.getString(i);
      if (values.length == 0) {
        Toast.makeText(this, "还没有搜索记录", Toast.LENGTH_SHORT).show();
        return;
      }
      new com.cloudcoco.mteam.SuiteDialog.Builder(this)
          .setTitle("最近搜索")
          .setItems(
              values,
              (d, i) -> {
                q.setText(values[i]);
                search.run();
              })
          .setNegativeButton("取消", null)
          .show();
    } catch (Exception ignored) {
    }
  }

  static String size(double n) {
    if (!Double.isFinite(n) || n < 0) return "—";
    String[] units = {"B", "KB", "GB", "TB"};
    if (n < 1024) return String.format(Locale.CHINA, "%.0f B", n);
    if (n < 1048576) return String.format(Locale.CHINA, "%.1f KB", n / 1024);
    if (n < 1073741824) return String.format(Locale.CHINA, "%.1f MB", n / 1048576);
    return String.format(
        Locale.CHINA,
        "%.2f %s",
        n / (n >= 1099511627776.0 ? 1099511627776.0 : 1073741824),
        n >= 1099511627776.0 ? units[3] : units[2]);
  }

  private View pagePreview(int index){
    if(tab==3&&downloadPreview!=null)return downloadPreview.apply(index);
    View cached=index==1?actresses:tabs[index==2?2:0];
    if(cached!=null&&cached.getParent()==null)return cached;
    LinearLayout preview=column();preview.setGravity(Gravity.CENTER);preview.setBackground(SuiteTheme.backdrop(this));
    preview.addView(text(index==1?"女优":index==2?"论坛":"资源",22,INK));
    preview.addView(text("松开后加载页面",12,MUTED));return preview;
  }
  @Override public boolean dispatchTouchEvent(MotionEvent event) {
    if(pager==null)pager=new InteractivePager(new InteractivePager.Host(){
      public ViewGroup container(){return tab==3?downloadPages:content;}
      public int currentPage(){if(!ptSection.isEmpty())return ptSection.equals("actresses")?0:1;return tab==3?(downloadFilter==3?2:downloadFilter==2?3:downloadFilter):actressesShown?1:tab==2?2:0;}
      public int pageCount(){return !ptSection.isEmpty()?2:tab==3?4:3;}
      public View previewPage(int index){if(!ptSection.isEmpty())return pagePreview(index==0?1:2);return pagePreview(tab==3?(index==2?3:index==3?2:index):index);}
      public void commitPage(int index){if(!ptSection.isEmpty()){ptSection=index==0?"actresses":"forums";sectionHome();return;}if(tab==3){downloadScrolling=false;if(downloadSelectFilter!=null)downloadSelectFilter.accept(index==2?3:index==3?2:index);}else if(index==1)openActresses();else switchTab(index==2?2:0);}
      public void cancelChildTouch(MotionEvent event){MainActivity.super.dispatchTouchEvent(event);}
    });
    boolean eligible=bootstrap!=null&&!detail&&!searchShown&&(actressesShown||tab==0||tab==2||tab==3);
    if(pager.onTouchEvent(event,eligible))return true;
    return super.dispatchTouchEvent(event);
  }
  static String promotionLabel(JSONObject item){
    String code=item.optString("discount","");String label=item.optString("promotion","");
    if(code.equals("_2X_FREE")||label.contains("双倍")&&label.contains("免费"))return "2× FREE";
    if(item.optBoolean("free")||code.equals("FREE")||label.equals("免费"))return "FREE";
    if(code.equals("_2X_PERCENT_50")||label.contains("双倍")&&label.contains("半价"))return "2× / 50%";
    if(code.equals("PERCENT_50")||label.equals("半价"))return "50%";
    if(code.equals("_2X")||label.equals("双倍上传"))return "2× 上传";
    if(code.equals("NORMAL"))return "普通";
    if(code.equals("PERCENT_70"))return "30%";
    return label.isEmpty()?"优惠未标注":label;
  }
  @Override
  public void onBackPressed() {
    if(!ptSection.isEmpty()&&!detail&&!searchShown){if(actressesShown&&actresses!=null&&actresses.back())return;if(tab==2&&forums!=null&&forums.back())return;finishSection();return;}
    if(searchShown){int target=searchTab;closeSearchInput();switchTab(target);}
    else if (detail) backToList();
    else if (actressesShown) { if (!actresses.back()) switchTab(tab); }
    else if (tab == 2 && forums != null && forums.back()) { }
    else if (bootstrap != null && tab != 0) switchTab(0);
    else SuiteNavigation.home(this);
  }

  @Override
  protected void onDestroy() {
    if(pager!=null)pager.cancel();if(resourcePresence!=null)resourcePresence.close();
    downloadClock.removeCallbacksAndMessages(null);downloadRefresh=null;
    clearRichView();
    if (forums != null) forums.dispose();
    if (actresses != null) actresses.dispose();
    if (commentsDialog != null) commentsDialog.dismiss();
    if (resourceBatchRun == null) { generation++; executor.shutdownNow(); }
    if (posters != null) posters.close();
    if (downloadCovers != null) downloadCovers.close();
    images.dispatcher().cancelAll();
    if (api != null && resourceBatchRun == null) api.transport.dispatcher().cancelAll();
    super.onDestroy();
  }

  private void clearRichView() {
    if (richView == null) return;
    if (richView.getParent() instanceof android.view.ViewGroup)
      ((android.view.ViewGroup) richView.getParent()).removeView(richView);
    richView.destroy();
    richView = null;
  }
}

