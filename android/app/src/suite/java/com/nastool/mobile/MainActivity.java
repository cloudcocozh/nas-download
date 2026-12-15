package com.nastool.mobile;

import com.nasdownload.app.R;
import com.cloudcoco.mteam.Studio;
import com.cloudcoco.mteam.ReferenceUi;
import com.cloudcoco.mteam.SuiteNavigation;
import com.cloudcoco.mteam.SuiteTheme;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.widget.PopupMenu;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableString;
import android.text.InputType;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final long CACHE_AGE = 12L * 60 * 60 * 1000;
    private static final String DEFAULT_DOWNLOAD_SETTING = "1";

    private FrameLayout root;
    private FrameLayout content;
    private LinearLayout bottomBar;
    private final List<NavItem> navButtons = new ArrayList<>();
    private String currentTop = "search";

    private SecureStore secureStore;
    private CacheStore cacheStore;
    private SearchStateStore searchStateStore;
    private ApiClient apiClient;
    private NastoolRepository repository;
    private ImageLoader imageLoader;
    private SearchPreviews2510 searchPreviews;
    private Dialog activeSearchDetail;

    private String appearanceSignature;
    private Runnable currentRenderer;
    private boolean appearanceRebuild;
    private EditText searchDraft;
    private EditText loginServer, loginUsername, loginPassword;
    private String[] searchTypeDraft;
    private SearchViewPreferences250 searchView;
    private final java.util.Set<String> expandedVersions = new java.util.HashSet<>();
    private int searchDisplayLimit=80;
    private String sortKey = "promotion";
    private boolean sortAscending;
    private LinearLayout suiteShell;
    private LinearLayout activeSearchResults;
    private LinearLayout batchBar;
    private Runnable redrawBatchCards;
    private boolean selectingDownloads;
    private final LinkedHashMap<String, JSONObject> batchSelection = new LinkedHashMap<>();
    private final java.util.Set<String> batchHandled = new java.util.HashSet<>();
    private DownloadBatch downloadBatch;
    private String batchSummary = "", batchReport = "";

    private static final class DownloadBatch {
        final List<JSONObject> items;
        final StringBuilder report = new StringBuilder();
        int processed, submitted, rejected, uncertain;
        DownloadBatch(List<JSONObject> items) { this.items = items; }
    }
    private final java.util.Map<String, JSONObject> presenceCache = new java.util.HashMap<>();
    private final java.util.Map<String, Long> presenceAt = new java.util.HashMap<>();
    private static final long PRESENCE_TTL_MS=45000;
    private LinearLayout presenceTarget;
    private final android.os.Handler presenceClock=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable presenceRefresh=()->{if(hasWindowFocus()&&presenceTarget!=null&&presenceTarget.isAttachedToWindow()&&presenceTarget.isShown())requestDownloadPresence();};
    private final java.util.Map<String, List<TextView>> presenceViews = new java.util.HashMap<>();
    private JSONArray presenceWanted = new JSONArray();
    private boolean presencePending;
    private long presenceGeneration;
    private String retainedSearchType;
    private final java.util.Map<String, LinearLayout> genericTargets = new java.util.HashMap<>();
    private boolean searchBusy;
    private String partialSearchBody="";private JSONObject partialSearchMedia;
    private long searchStarted;
    private String pendingSearchLabel="",pendingSearchKeyword="";
    private final android.os.Handler searchClock=new android.os.Handler(android.os.Looper.getMainLooper());
    private TextView searchElapsed;
    private final Runnable clockTick=new Runnable(){public void run(){if(!searchBusy)return;if(searchElapsed!=null)searchElapsed.setText("已等待 "+((android.os.SystemClock.elapsedRealtime()-searchStarted)/1000)+" 秒 · 可切换页面，结果会保留");searchClock.postDelayed(this,1000);}};
    private final NasRequestState requestState = new NasRequestState();
    private Button loginButton;
    private TextView loginError;
    private String loginErrorMessage = "";

    @Override public void onCreate(Bundle state) {
        SuiteTheme.prepare(this);
        super.onCreate(state);
        AppTheme.bind(this);
        searchView=new SearchViewPreferences250(this);
        sortKey=getPreferences(0).getString("resource_sort","promotion");sortAscending=getPreferences(0).getBoolean("resource_sort_ascending",false);
        appearanceSignature = SuiteTheme.signature(this);
        SuiteTheme.applyWindow(this);
        Window window = getWindow();
        window.setStatusBarColor(AppTheme.BG);
        window.setNavigationBarColor(AppTheme.BG_DEEP);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        secureStore = new SecureStore(this);restoreSearchSelection();
        cacheStore = new CacheStore(this);
        searchStateStore = new SearchStateStore(this);
        apiClient = new ApiClient();
        apiClient.setSessionStore(secureStore);
        repository = new NastoolRepository(apiClient);
        imageLoader = new ImageLoader(this);
        searchPreviews = new SearchPreviews2510(this,repository,imageLoader);
        root = new FrameLayout(this);
        root.setBackgroundColor(AppTheme.BG);
        // Keep suite navigation outside the replaceable page, including login and unlock.
        suiteShell = AppTheme.column(this);
        suiteShell.setBackgroundColor(AppTheme.BG);
        suiteShell.addView(root, new LinearLayout.LayoutParams(-1, 0, 1f));
        suiteShell.addView(SuiteTheme.navigation(this, "search"));
        suiteShell.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override public android.view.WindowInsets onApplyWindowInsets(View v, android.view.WindowInsets insets) {
                v.setPadding(0, insets.getSystemWindowInsetTop(), 0, insets.getSystemWindowInsetBottom());
                return insets;
            }
        });
        setContentView(suiteShell);

        if (secureStore.hasStoredCredentials() && secureStore.isBiometricEnabled()) {
            showBiometricUnlock();
        } else if (secureStore.hasCredentials()) {
            connectSavedCredentials();
        } else {
            showLogin();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        refreshAppearance();
        presenceClock.post(presenceRefresh);
        if(imageLoader!=null)imageLoader.retryFailed();
    }
    @Override protected void onPause(){saveSearchSelection();presenceClock.removeCallbacks(presenceRefresh);super.onPause();}
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused)presenceClock.post(presenceRefresh);else presenceClock.removeCallbacks(presenceRefresh);}

    @Override public void onConfigurationChanged(android.content.res.Configuration configuration) {
        super.onConfigurationChanged(configuration);
        refreshAppearance();
    }

    private void refreshAppearance() {
        if (root == null || SuiteTheme.signature(this).equals(appearanceSignature)) return;
        appearanceSignature = SuiteTheme.signature(this);
        SuiteTheme.prepare(this);
        AppTheme.bind(this);
        SuiteTheme.applyWindow(this);
        root.setBackgroundColor(AppTheme.BG);
        suiteShell.setBackgroundColor(AppTheme.BG);
        suiteShell.removeViewAt(1);
        suiteShell.addView(SuiteTheme.navigation(this, "search"));
        String draft = searchDraft == null ? null : searchDraft.getText().toString();
        String type = searchTypeDraft == null ? null : searchTypeDraft[0];
        retainedSearchType = type;
        if (bottomBar != null) {
            bottomBar.setBackgroundColor(AppTheme.BG_DEEP);
            for (NavItem item : navButtons) {
                int color = currentTop.equals(item.key) ? AppTheme.PRIMARY : AppTheme.MUTED;
                item.icon.setColorFilter(color); item.label.setTextColor(color);
            }
        }
        appearanceRebuild = true;
        try {
            if (currentRenderer != null) currentRenderer.run();
            if (draft != null && searchDraft != null) searchDraft.setText(draft);
            if (type != null && searchTypeDraft != null) searchTypeDraft[0] = type;
        } finally { appearanceRebuild = false; retainedSearchType = null; }
    }

    @Override public void onBackPressed() {
        if(searchBusy&&"search".equals(currentTop)){stopSearch();return;}
        if (content != null && !"search".equals(currentTop)) {
            selectTop("search");
            return;
        }
        SuiteNavigation.home(this);
    }

    private void showConnecting() {
        currentRenderer = () -> showConnecting();
        root.removeAllViews();
        LinearLayout box = AppTheme.column(this);
        box.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-1, -1);
        root.addView(box, params);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.ic_suite);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        box.addView(logo, AppTheme.lp(AppTheme.dp(this, 64), AppTheme.dp(this, 64)));
        TextView title = AppTheme.text(this, "正在连接", 22, AppTheme.TEXT, true);
        title.setGravity(Gravity.CENTER);
        box.addView(title, AppTheme.lp(-1, AppTheme.dp(this, 62)));
        ProgressBar progress = new ProgressBar(this);
        progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(AppTheme.PRIMARY));
        box.addView(progress, AppTheme.lp(AppTheme.dp(this, 34), AppTheme.dp(this, 34)));
        TextView hint = AppTheme.text(this, "正在验证 NAStool 会话与服务状态", 13, AppTheme.MUTED, false);
        hint.setGravity(Gravity.CENTER);
        box.addView(hint, AppTheme.lp(-1, AppTheme.dp(this, 58)));
    }

    private void connectSavedCredentials() {
        if (!secureStore.hasCredentials()) {
            showLogin();
            return;
        }
        showConnecting();
        connect(secureStore.get("server"), secureStore.get("username"), secureStore.get("password"), null, null);
    }

    private void showBiometricUnlock() {
        currentRenderer = () -> showBiometricUnlock();
        root.removeAllViews();
        LinearLayout page = AppTheme.column(this);
        page.setGravity(Gravity.CENTER);
        page.setPadding(AppTheme.dp(this, 30), AppTheme.dp(this, 40), AppTheme.dp(this, 30), AppTheme.dp(this, 40));
        root.addView(page, new FrameLayout.LayoutParams(-1, -1));

        TextView mark = AppTheme.text(this, "◎", 42, AppTheme.CYAN, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(AppTheme.shape(AppTheme.SURFACE_2, 24, this));
        page.addView(mark, AppTheme.lp(AppTheme.dp(this, 86), AppTheme.dp(this, 86)));
        TextView title = AppTheme.text(this, BiometricPolicy.unlockTitle(), 23, AppTheme.TEXT, true);
        title.setGravity(Gravity.CENTER);
        page.addView(title, AppTheme.lp(-1, AppTheme.dp(this, 58)));
        TextView hint = AppTheme.text(this, "验证后自动连接\n" + secureStore.get("server"), 13, AppTheme.MUTED, false);
        hint.setGravity(Gravity.CENTER);
        page.addView(hint, AppTheme.lp(-1, AppTheme.dp(this, 58)));
        final Button retry = AppTheme.button(this, BiometricPolicy.unlockButton(), true);
        Button passwordLogin = AppTheme.button(this, BiometricPolicy.passwordFallback(), false);
        page.addView(retry, AppTheme.lp(-1, AppTheme.dp(this, 52)));
        page.addView(AppTheme.spacer(this, 10));
        page.addView(passwordLogin, AppTheme.lp(-1, AppTheme.dp(this, 52)));
        retry.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { requestStartupBiometric(); }
        });
        passwordLogin.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showLogin(); }
        });
        if (!appearanceRebuild) requestStartupBiometric();
    }

    private void requestStartupBiometric() {
        BiometricHelper.authenticate(this, "进入 NASTool Mobile", new BiometricHelper.Callback() {
            @Override public void onSuccess() { connectSavedCredentials(); }
            @Override public void onCancel() { /* Keep the unlock page and its password fallback visible. */ }
            @Override public void onError(String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void showLogin() {
        content = null;
        currentTop = "search";
        root.removeAllViews();
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout page = AppTheme.column(this);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(AppTheme.dp(this, 22), AppTheme.dp(this, 58), AppTheme.dp(this, 22), AppTheme.dp(this, 34));
        scroll.addView(page, new ScrollView.LayoutParams(-1, -2));

        TextView mark = AppTheme.text(this, "N", 28, AppTheme.TEXT, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(AppTheme.gradient(AppTheme.PRIMARY, AppTheme.PRIMARY_DARK, 18, this));
        mark.setElevation(AppTheme.dp(this, 5));
        page.addView(mark, AppTheme.lp(AppTheme.dp(this, 64), AppTheme.dp(this, 64)));
        TextView brand = AppTheme.text(this, "NASTool", 30, AppTheme.TEXT, true);
        brand.setGravity(Gravity.CENTER);
        page.addView(brand, AppTheme.lp(-1, AppTheme.dp(this, 62)));
        TextView intro = AppTheme.text(this, "连接你的私人媒体中心", 14, AppTheme.MUTED, false);
        intro.setGravity(Gravity.CENTER);
        page.addView(intro, AppTheme.lp(-1, AppTheme.dp(this, 28)));
        page.addView(AppTheme.spacer(this, 28));

        LinearLayout card = AppTheme.card(this);
        page.addView(card, AppTheme.lp(-1, -2));
        TextView cardTitle = AppTheme.text(this, "登录服务器", 21, AppTheme.TEXT, true);
        card.addView(cardTitle, AppTheme.lp(-1, AppTheme.dp(this, 38)));
        TextView cardHint = AppTheme.text(this, "首次使用请登录 NAStool；独立旧版的账号不会自动迁入。连接信息仅在本机加密保存，与 MTeam 登录分别管理。", 12, AppTheme.MUTED, false);
        cardHint.setLineSpacing(0, 1.2f);
        card.addView(cardHint, AppTheme.lp(-1, -2));
        card.addView(AppTheme.spacer(this, 20));

        final EditText server = AppTheme.input(this, "HTTPS 服务器地址", false);
        server.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        String savedServer = secureStore.get("server");
        server.setText(savedServer.isEmpty() ? SuiteNavigation.DEFAULT_ORIGIN : savedServer);
        card.addView(server, AppTheme.lp(-1, AppTheme.dp(this, 52)));
        card.addView(AppTheme.spacer(this, 10));
        final EditText username = AppTheme.input(this, "用户名", false);
        username.setText(secureStore.get("username"));
        card.addView(username, AppTheme.lp(-1, AppTheme.dp(this, 52)));
        card.addView(AppTheme.spacer(this, 10));
        final EditText password = AppTheme.input(this, "密码", true);
        // Never reveal a previously stored password in an editable field.
        password.setText("");
        currentRenderer = () -> {
            String sv=server.getText().toString(), uv=username.getText().toString(), pv=password.getText().toString();
            showLogin();
            loginServer.setText(sv); loginUsername.setText(uv); loginPassword.setText(pv);
        };
        loginServer=server; loginUsername=username; loginPassword=password;
        card.addView(password, AppTheme.lp(-1, AppTheme.dp(this, 52)));
        card.addView(AppTheme.spacer(this, 16));
        final TextView error = AppTheme.text(this, "", 12, AppTheme.DANGER, false);
        error.setVisibility(View.GONE);
        card.addView(error, AppTheme.lp(-1, -2));
        final Button connectButton = AppTheme.button(this, "连接并进入", true);
        loginButton = connectButton; loginError = error;
        refreshLoginControls();
        card.addView(connectButton, AppTheme.lp(-1, AppTheme.dp(this, 52)));
        connectButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                connect(server.getText().toString(), username.getText().toString(), password.getText().toString(), connectButton, error);
            }
        });

        page.addView(AppTheme.spacer(this, 18));
        TextView security = AppTheme.text(this, "远程连接使用 HTTPS。搜索提交后可在统一主下载页查看任务。", 12, AppTheme.MUTED, false);
        security.setGravity(Gravity.CENTER);
        page.addView(security, AppTheme.lp(-1, -2));

    }

    private void connect(final String server, final String username, final String password,
                         final Button button, final TextView errorView) {
        if (requestState.loginInFlight()) return;
        if (server.trim().isEmpty() || username.trim().isEmpty() || password.isEmpty()) {
            if (errorView != null) {
                errorView.setText("请填写服务器地址、用户名和密码");
                errorView.setVisibility(View.VISIBLE);
            } else showLogin();
            return;
        }
        if (!requestState.beginLogin()) return;
        loginErrorMessage = "";
        refreshLoginControls();
        repository.login(server.trim(), username.trim(), password, new NastoolRepository.Callback() {
            @Override public void onResult(NastoolRepository.Result result) {
                requestState.finishLogin();
                if (isFinishing() || isDestroyed()) return;
                refreshLoginControls();
                if (result.ok) {
                    try {
                        secureStore.saveCredentials(apiClient.getBaseUrl(), username.trim(), password,
                                apiClient.getBearerToken());
                    } catch (Exception secureError) {
                        Toast.makeText(MainActivity.this, "凭据安全保存失败，请重试", Toast.LENGTH_LONG).show();
                        showLogin();
                        return;
                    }
                    showApp();
                } else {
                    loginErrorMessage = result.message + attemptSummary(result);
                    if (button == null) {
                        showLogin();
                    }
                    refreshLoginControls();
                }
            }
        });
    }

    private void refreshLoginControls() {
        boolean pending = requestState.loginInFlight();
        for (EditText input : new EditText[]{loginServer, loginUsername, loginPassword})
            if (input != null) input.setEnabled(!pending);
        if (loginButton != null) {
            loginButton.setEnabled(!pending);
            loginButton.setText(pending ? "正在连接…" : "连接并进入");
        }
        if (loginError != null) {
            loginError.setText(loginErrorMessage);
            loginError.setVisibility(loginErrorMessage.isEmpty() ? View.GONE : View.VISIBLE);
        }
    }

    private void showApp() {
        if(batchSelection.isEmpty())restoreSearchSelection();root.removeAllViews();
        LinearLayout shell = AppTheme.column(this);
        root.addView(shell, new FrameLayout.LayoutParams(-1, -1));
        content = new FrameLayout(this);
        // This is a vertical LinearLayout: weight distributes HEIGHT, so the content
        // must keep MATCH_PARENT width. AppTheme.weighted() is for horizontal rows and
        // deliberately uses width=0; using it here collapsed every page to zero width.
        shell.addView(content, new LinearLayout.LayoutParams(-1, 0, 1f));
        navButtons.clear();
        selectTop(getIntent().getBooleanExtra("reference_settings",false)?"settings":"search");getIntent().removeExtra("reference_settings");
    }

    private static final class NavItem {
        final String key;
        final LinearLayout root;
        final ImageView icon;
        final TextView label;
        NavItem(String key, LinearLayout root, ImageView icon, TextView label) {
            this.key = key; this.root = root; this.icon = icon; this.label = label;
        }
    }

    private void addNav(final String key, String label, int iconResource) {
        final LinearLayout item = AppTheme.column(this);
        item.setTag(key);
        item.setGravity(Gravity.CENTER);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(AppTheme.MUTED);
        TextView text = AppTheme.text(this, label, 12, AppTheme.MUTED, true);
        text.setGravity(Gravity.CENTER);
        item.addView(text, AppTheme.lp(-1, AppTheme.dp(this, 34)));
        LinearLayout.LayoutParams params = AppTheme.weighted(1, -1);
        params.setMargins(AppTheme.dp(this, 3), 0, AppTheme.dp(this, 3), 0);
        bottomBar.addView(item, params);
        navButtons.add(new NavItem(key, item, icon, text));
        item.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { selectTop(key); }
        });
    }

    private void selectTop(String key) {
        if ("downloads".equals(key)) {
            SuiteNavigation.downloads(this);
            return;
        }
        currentTop = key;
        for (NavItem button : navButtons) {
            boolean selected = key.equals(button.key);
            int tint = selected ? AppTheme.PRIMARY : AppTheme.MUTED;
            button.icon.setColorFilter(tint);
            button.label.setTextColor(tint);
            button.root.setBackground(null);
        }
        if ("search".equals(key)) showSearch();
        else if ("home".equals(key)) showHome();
        else if ("automation".equals(key)) showAutomation("subscriptions");
        else if ("more".equals(key)) showMore();
        else showSettings();
        com.cloudcoco.mteam.UiMotion.enter(content);
    }

    private static final class Screen {
        final LinearLayout root;
        final LinearLayout body;
        Screen(LinearLayout root, LinearLayout body) { this.root = root; this.body = body; }
    }

    private Screen screen(String title, String subtitle) {
        activeSearchResults = null;
        batchBar = null;
        redrawBatchCards = null;
        content.removeAllViews();
        LinearLayout page = AppTheme.column(this);
        page.setBackground(SuiteTheme.backdrop(this));
        content.addView(page, new FrameLayout.LayoutParams(-1, -1));

        boolean searchPage="NAS 搜索".equals(title);
        TextView heading=AppTheme.text(this,searchPage?"搜索":title+" ▾",19,AppTheme.TEXT,true);heading.setTag("nas-navigation-menu");heading.setContentDescription(title+"，打开 NAS 功能菜单");
        heading.setOnClickListener(v->{PopupMenu menu=new com.cloudcoco.mteam.SuitePopup(this,heading);String[] keys={"search","home","automation","more","settings"},labels={"搜索","概览","订阅","工具箱","NAS 设置"};
            for(int i=0;i<keys.length;i++)menu.getMenu().add(0,i,i,labels[i]);menu.setOnMenuItemClickListener(item->{selectTop(keys[item.getItemId()]);return true;});menu.show();});
        LinearLayout toolbar=SuiteTheme.header(this,heading,this::onBackPressed,null);
        if(searchPage){
            View more=toolbar.findViewWithTag("header-more");if(more!=null)toolbar.removeView(more);
            View history=ReferenceUi.action(this,"history","最近搜索",()->showSearchHistoryDialog(searchDraft,searchTypeDraft,null,null,null,activeSearchResults));
            history.setTag("nas-search-history");
            toolbar.addView(history,new LinearLayout.LayoutParams(dp(44),dp(48)));
        }
        page.addView(toolbar);
        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        // Same vertical-weight rule as the app shell: fill the available height without
        // collapsing the scrollable page horizontally.
        page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout body = AppTheme.column(this);
        body.setPadding(AppTheme.dp(this, 12), AppTheme.dp(this, 4), AppTheme.dp(this, 12), AppTheme.dp(this, 20));
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        return new Screen(page, body);
    }

    private void showHome() {
        currentRenderer = () -> showHome();
        Screen screen = screen("首页", "NAStool 运行概览");
        LinearLayout hero = AppTheme.card(this);
        hero.setBackground(AppTheme.gradient(AppTheme.SURFACE_2, AppTheme.SURFACE, 24, this));
        hero.setElevation(AppTheme.dp(this, 2));
        screen.body.addView(hero, AppTheme.lp(-1, -2));
        LinearLayout heroTop = AppTheme.row(this);
        hero.addView(heroTop, AppTheme.lp(-1, AppTheme.dp(this, 34)));
        heroTop.addView(AppTheme.chip(this, "● 已连接", AppTheme.SUCCESS), AppTheme.lp(-2, AppTheme.dp(this, 28)));
        TextView server = AppTheme.text(this, shortServer(), 11, AppTheme.MUTED, false);
        server.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        heroTop.addView(server, AppTheme.weighted(1, -1));
        hero.addView(AppTheme.spacer(this, 14));
        hero.addView(AppTheme.text(this, "你好，" + secureStore.get("username"), 27, AppTheme.TEXT, true), AppTheme.lp(-1, AppTheme.dp(this, 38)));
        TextView desc = AppTheme.text(this, "搜索、订阅与下载，一切都已就绪。", 13, AppTheme.MUTED, false);
        hero.addView(desc, AppTheme.lp(-1, AppTheme.dp(this, 32)));

        screen.body.addView(AppTheme.spacer(this, 18));
        LinearLayout quick = AppTheme.row(this);
        screen.body.addView(quick, AppTheme.lp(-1, AppTheme.dp(this, 88)));
        addQuick(quick, R.drawable.nas_ic_nav_search, "找影片", "search");
        addQuick(quick, R.drawable.nas_ic_nav_download, "下载中", "downloads");
        addQuick(quick, R.drawable.nas_ic_nav_automation, "订阅", "automation");

        TextView section = sectionTitle("服务概览", "自动刷新");
        screen.body.addView(section, AppTheme.lp(-1, AppTheme.dp(this, 58)));
        final LinearLayout data = AppTheme.column(this);
        screen.body.addView(data, AppTheme.lp(-1, -2));
        loadGeneric(NastoolRepository.Operation.DASHBOARD, new JSONObject(), "dashboard", data, "dashboard");
    }

    private void addQuick(LinearLayout row, int iconResource, String label, final String target) {
        LinearLayout box = AppTheme.column(this);
        box.setGravity(Gravity.CENTER);
        box.setBackground(AppTheme.shape(AppTheme.SURFACE, 18, this));
        box.setElevation(AppTheme.dp(this, 1));
        LinearLayout.LayoutParams params = AppTheme.weighted(1, -1);
        params.setMargins(AppTheme.dp(this, 3), 0, AppTheme.dp(this, 3), 0);
        row.addView(box, params);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconResource);
        icon.setColorFilter(AppTheme.PRIMARY);
        box.addView(icon, AppTheme.lp(AppTheme.dp(this, 24), AppTheme.dp(this, 36)));
        TextView t = AppTheme.text(this, label, 12, AppTheme.TEXT, true);
        t.setGravity(Gravity.CENTER);
        box.addView(t, AppTheme.lp(-1, AppTheme.dp(this, 26)));
        box.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { selectTop(target); }
        });
    }

    private boolean directMode;
    private int dp(int n){return AppTheme.dp(this,n);}
    private void styleMode(Button button,boolean active,String icon) {
        SuiteTheme.Palette palette=SuiteTheme.get(this);
        int color=active?Studio.blue(this):Studio.dim(this);
        button.setTextColor(color);button.setTextSize(14);button.setAllCaps(false);
        button.setStateListAnimator(null);button.setMinWidth(0);button.setMinimumWidth(0);
        button.setBackground(Studio.ripple(this,active?ReferenceUi.shape(this,palette.surface,11):null,11));
        button.setSelected(active);button.setPadding(0,0,0,0);button.setGravity(Gravity.CENTER);
        int size=dp(17);
        ReferenceUi.Glyph glyph=new ReferenceUi.Glyph(this,icon,color);
        android.graphics.Bitmap image=android.graphics.Bitmap.createBitmap(size,size,android.graphics.Bitmap.Config.ARGB_8888);
        glyph.layout(0,0,size,size);glyph.draw(new android.graphics.Canvas(image));
        android.text.SpannableString caption=new android.text.SpannableString("   "+("film".equals(icon)?"影视搜索":"站点直搜"));
        caption.setSpan(new android.text.style.ImageSpan(this,image,android.text.style.ImageSpan.ALIGN_BOTTOM),0,1,33);
        button.setText(caption);
    }
    private void recentChips(LinearLayout bar) {
        bar.removeAllViews();JSONArray history=searchStateStore.history();
        if(history.length()==0)bar.addView(Studio.label(this,"暂无搜索记录",13,Studio.dim(this),false));
        for(int i=0;i<Math.min(10,history.length());i++){
            JSONObject item=history.optJSONObject(i);if(item==null)continue;
            LinearLayout chip=Studio.row(this);Studio.panel(chip,18);chip.setPadding(dp(11),0,dp(11),0);
            chip.setForeground(Studio.ripple(this,null,18));chip.setFocusable(true);
            chip.addView(new ReferenceUi.Glyph(this,"history",Studio.dim(this)),new LinearLayout.LayoutParams(dp(14),dp(14)));
            TextView word=Studio.label(this," "+item.optString("keyword"),13,AppTheme.TEXT,false);
            word.setSingleLine();word.setMaxWidth(dp(156));word.setEllipsize(android.text.TextUtils.TruncateAt.END);chip.addView(word);
            chip.setOnClickListener(v->selectSearchHistory(item));
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(36));lp.rightMargin=dp(8);bar.addView(chip,lp);
        }
    }
    private void showSearch() {
        currentRenderer = () -> showSearch();
        Screen screen = screen("NAS 搜索", "");screen.body.setPadding(dp(14),dp(3),dp(14),dp(16));
        batchBar = AppTheme.column(this);
        batchBar.setPadding(AppTheme.dp(this, 12), 0, AppTheme.dp(this, 12), 0);
        screen.root.addView(batchBar, AppTheme.lp(-1, -2));
        renderBatchBar();
        if(searchBusy){activeSearchResults=AppTheme.column(this);screen.body.addView(activeSearchResults,AppTheme.lp(-1,-2));showSearchProgress(activeSearchResults);renderPartialSearch(activeSearchResults);return;}
        if ("torrent".equals(searchStateStore.stage()) && !searchStateStore.torrentBody().isEmpty()) {
            JSONObject media = parseObject(searchStateStore.selectedMedia());
            TextView context = AppTheme.text(this, nonEmpty(first(media, "title", "name", "media_name"), searchStateStore.keyword()), 16, AppTheme.TEXT, true);
            context.setMaxLines(2);
            screen.body.addView(context, AppTheme.lp(-1, -2));
            activeSearchResults = AppTheme.column(this);
            screen.body.addView(activeSearchResults, AppTheme.lp(-1, -2));
            renderTorrentSearchResults(activeSearchResults, media, searchStateStore.torrentBody());
            return;
        }
        String draftQuery = searchDraft == null ? searchStateStore.keyword() : searchDraft.getText().toString();
        final String restoredType = normalizeMediaType(retainedSearchType != null ? retainedSearchType
                : searchTypeDraft == null ? searchStateStore.type() : searchTypeDraft[0]);
        final String[] selectedType = {"all"};
        searchTypeDraft = selectedType;
        final EditText query = AppTheme.input(this, "搜索片名、年份或清晰度", false);
        query.setText(draftQuery);
        searchDraft = query;
        query.setSelection(query.getText().length());
        query.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        LinearLayout field=Studio.row(this);Studio.panel(field,16);
        field.setPadding(dp(13),0,dp(2),0);
        field.addView(new ReferenceUi.Glyph(this,"search",Studio.dim(this)),new LinearLayout.LayoutParams(dp(19),dp(19)));
        query.setBackground(null);query.setTextSize(14);query.setPadding(dp(8),0,dp(4),0);query.setSingleLine(true);
        query.setTextColor(SuiteTheme.get(this).ink);query.setHintTextColor(Studio.dim(this));
        field.addView(query,AppTheme.weighted(1,dp(50)));
        screen.body.addView(field,AppTheme.lp(-1,dp(50)));
        screen.body.addView(AppTheme.spacer(this,10));
        LinearLayout buttons=Studio.row(this);buttons.setBackground(ReferenceUi.shape(this,SuiteTheme.get(this).border,14));
        buttons.setPadding(dp(3),dp(3),dp(3),dp(3));screen.body.addView(buttons,AppTheme.lp(-1,dp(46)));
        Button searchMedia=AppTheme.button(this,"影视搜索",true),directSearch=AppTheme.button(this,"站点直搜",false);
        searchMedia.setContentDescription("影视搜索");directSearch.setContentDescription("站点直搜，馒头、HDFans、OurBits");
        directSearch.setTag("site-direct-search");searchMedia.setTag("media-search");
        buttons.addView(searchMedia,AppTheme.weighted(1,-1));buttons.addView(directSearch,AppTheme.weighted(1,-1));
        Runnable style=()->{styleMode(searchMedia,!directMode,"film");styleMode(directSearch,directMode,"pt");};
        style.run();
        Runnable submit=()->{if(query.getText().toString().trim().isEmpty()){query.requestFocus();toast("请输入搜索关键词");return;}(directMode?directSearch:searchMedia).performClick();};
        field.addView(ReferenceUi.action(this,"arrow","开始搜索",submit),new LinearLayout.LayoutParams(dp(44),dp(48)));
        screen.body.addView(AppTheme.spacer(this,7));
        LinearLayout recent=Studio.row(this);recent.setPadding(dp(3),0,0,0);
        TextView recents=Studio.label(this,"最近搜索",18,SuiteTheme.get(this).ink,true);
        recents.setOnClickListener(v->showSearchHistoryDialog(query,selectedType,null,null,null,activeSearchResults));
        recent.addView(recents,new LinearLayout.LayoutParams(0,-2,1));
        TextView clear=Studio.label(this,"清空",13,Studio.blue(this),true);clear.setGravity(Gravity.CENTER);
        clear.setTag("clear-search-history");clear.setVisibility(searchStateStore.history().length()==0?View.GONE:View.VISIBLE);
        clear.setBackground(Studio.ripple(this,null,12));
        clear.setOnClickListener(v->new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("清空最近搜索？")
          .setMessage("仅删除本机的搜索记录，已选资源会保留。").setNegativeButton("取消",null)
          .setPositiveButton("清空",(dialog,which)->{searchStateStore.clearHistory();updateSearchHistorySummary();}).show());
        recent.addView(clear,new LinearLayout.LayoutParams(dp(44),dp(48)));recent.setMinimumHeight(dp(48));screen.body.addView(recent);
        HorizontalScrollView historyScroll=new HorizontalScrollView(this);historyScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips=Studio.row(this);chips.setTag("recent-chips");recentChips(chips);
        historyScroll.addView(chips,new FrameLayout.LayoutParams(-2,dp(46)));screen.body.addView(historyScroll);
        screen.body.addView(AppTheme.spacer(this,8));
        final LinearLayout results = AppTheme.column(this);
        activeSearchResults = results;
        screen.body.addView(results, AppTheme.lp(-1, -2));
        String stage = searchStateStore.stage();
        if ("torrent".equals(stage) && !searchStateStore.torrentBody().isEmpty()) {
            renderTorrentSearchResults(results, parseObject(searchStateStore.selectedMedia()),
                    searchStateStore.torrentBody());
        } else if ("media".equals(stage) && !searchStateStore.mediaBody().isEmpty()) {
            renderMediaSearchResults(results, searchStateStore.mediaBody());
        } else {
            results.addView(new com.cloudcoco.mteam.StudioShelf(this,query),AppTheme.lp(-1,-2));
        }
        searchMedia.setOnClickListener(v->{
            directMode=false;style.run();String keyword=query.getText().toString().trim();
            if(keyword.isEmpty()){query.requestFocus();return;}
            performUnifiedSearch(keyword,results);
        });
        directSearch.setOnClickListener(v->{
            directMode=true;style.run();String keyword=query.getText().toString().trim();
            if(keyword.isEmpty()){query.requestFocus();return;}
            JSONObject item=new JSONObject();
            try{item.put("title",keyword).put("type","all").put("direct_search",true);}catch(Exception ignored){}
            performTorrentSearch(item,results);
        });
        query.setOnEditorActionListener((v,id,event)->{submit.run();return true;});
    }

    private void showSearchHistoryDialog(final EditText query, final String[] selectedType,
                                         final TextView movie, final TextView tv, final TextView anime,
                                         final LinearLayout results) {
        ScrollView scroll=new ScrollView(this);LinearLayout rows=AppTheme.column(this);scroll.addView(rows);rows.setPadding(AppTheme.dp(this,12),0,AppTheme.dp(this,12),0);
        final AlertDialog dialog=new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("最近搜索").setView(scroll).setNegativeButton("关闭",null).setNeutralButton("清空全部",null).create();
        JSONArray history=searchStateStore.history();
        for(int i=0;i<history.length();i++){
            final JSONObject item=history.optJSONObject(i);if(item==null)continue;final String keyword=item.optString("keyword"),type=normalizeMediaType(item.optString("type"));
            LinearLayout row=AppTheme.row(this);Button select=AppTheme.button(this,keyword+"  ·  "+mediaTypeLabel(type),false);select.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);select.setTextSize(13);select.setMaxLines(2);row.addView(select,AppTheme.weighted(1,AppTheme.dp(this,52)));
            select.setOnClickListener(v->{dialog.dismiss();selectSearchHistory(item);});
            Button delete=AppTheme.button(this,"×",false);delete.setTextSize(20);delete.setMinWidth(0);delete.setMinimumWidth(0);delete.setPadding(0,0,0,0);delete.setContentDescription("删除搜索记录："+keyword+"，"+mediaTypeLabel(type));delete.setTag("delete-nas-history-"+type+"-"+keyword);row.addView(delete,AppTheme.lp(AppTheme.dp(this,48),AppTheme.dp(this,52)));
            delete.setOnClickListener(v->{searchStateStore.removeHistory(keyword,type);rows.removeView(row);updateSearchHistorySummary();if(rows.getChildCount()==0)rows.addView(AppTheme.text(this,"暂无搜索记录",13,AppTheme.MUTED,false));});rows.addView(row);
        }
        dialog.setOnShowListener(v->{dialog.getWindow().setLayout(-1,-2);dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(button->{searchStateStore.clearHistory();rows.removeAllViews();rows.addView(AppTheme.text(this,"暂无搜索记录",13,AppTheme.MUTED,false));updateSearchHistorySummary();});});dialog.show();
    }
    private void updateSearchHistorySummary(){
        if(content==null)return;
        LinearLayout recent=content.findViewWithTag("recent-chips");if(recent!=null)recentChips(recent);
        View clear=content.findViewWithTag("clear-search-history");if(clear!=null)clear.setVisibility(searchStateStore.history().length()==0?View.GONE:View.VISIBLE);
    }
    private void selectSearchHistory(JSONObject item){
        if(searchBusy){toast("当前搜索进行中，请稍候");return;}
                        if (item == null || activeSearchResults == null || content == null || isFinishing() || isDestroyed()) return;
                        requestState.nextSearch();
                        String keyword = item.optString("keyword").trim();
                        String type = normalizeMediaType(item.optString("type"));
                        // Dialogs can outlive a uiMode rebuild. Resolve the current form, not captured views.
                        if (searchDraft != null) searchDraft.setText(keyword);
                        searchTypeDraft = new String[]{type};
                        performUnifiedSearch(keyword, activeSearchResults);

    }

    private TextView typeChip(String label, boolean selected) {
        TextView chip = AppTheme.text(this, label, 13, selected ? AppTheme.TEXT : AppTheme.MUTED, true);
        chip.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams p = AppTheme.weighted(1, -1);
        p.setMargins(AppTheme.dp(this, 3), 0, AppTheme.dp(this, 3), 0);
        chip.setLayoutParams(p);
        styleType(chip, selected);
        return chip;
    }

    private void styleType(TextView chip, boolean selected) {
        chip.setTextColor(selected ? AppTheme.TEXT : AppTheme.MUTED);
        chip.setBackground(AppTheme.shape(selected ? AppTheme.SURFACE_2 : AppTheme.SURFACE, 12, this));
        chip.setElevation(0);
    }

    private Button segmentButton(String label, boolean selected) {
        Button button = AppTheme.button(this, label, false);
        button.setTextColor(selected ? AppTheme.TEXT : AppTheme.MUTED);
        button.setBackground(AppTheme.shape(selected ? AppTheme.SURFACE_2 : AppTheme.SURFACE, 13, this));
        button.setElevation(0);
        return button;
    }

    private void performUnifiedSearch(final String keyword, final LinearLayout target) {
        if(!beginSearch(keyword,"正在查询影片和 PT 资源",target))return;
        final long generation=requestState.nextSearch();
        collectUnifiedFilms(keyword,target,generation,new JSONArray(),0);
    }
    private void collectUnifiedFilms(final String keyword,final LinearLayout target,final long generation,
                                     final JSONArray films,final int step) {
        JSONObject payload=new JSONObject();
        try {payload.put("keyword",keyword).put("title",keyword).put("type",step==0?"movie":"tv");}catch(Exception ignored){}
        repository.fetch(NastoolRepository.Operation.MEDIA_SEARCH,payload,result->{
            if(!requestState.acceptsSearch(generation)||isFinishing()||isDestroyed())return;
            if(result.ok){JSONArray rows=findArray(parseJson(result.body));if(rows!=null)for(int i=0;i<rows.length();i++)films.put(rows.opt(i));}
            if(step==0){collectUnifiedFilms(keyword,target,generation,films,1);return;}
            finishSearch();
            JSONObject media=new JSONObject();
            try {media.put("title",keyword).put("unified_search",true).put("unified_films",films); searchStateStore.saveMedia(keyword,"movie",new JSONObject().put("data",films).toString());}catch(Exception ignored){}
            performTorrentSearch(media,activeSearchResults==null?target:activeSearchResults);
        });
    }

    private void performMediaSearch(final String keyword, final String type, final LinearLayout target) {
        if(!beginSearch(keyword,"正在查询影片资料",target))return;
        final long generation = requestState.nextSearch();
        searchStateStore.addHistory(keyword, type);

        JSONObject payload = new JSONObject();
        try { payload.put("keyword", keyword).put("title", keyword).put("type", type); } catch (Exception ignored) {}
        repository.fetch(NastoolRepository.Operation.MEDIA_SEARCH, payload, new NastoolRepository.Callback() {
            @Override public void onResult(NastoolRepository.Result result) {
                if (!requestState.acceptsSearch(generation) || isFinishing() || isDestroyed()) return;
                finishSearch();
                LinearLayout visible = activeSearchResults == null ? target : activeSearchResults;
                visible.removeAllViews();
                if (!result.ok) { showSearchFailure(visible,"影片搜索失败",result,()->performMediaSearch(keyword,type,visible)); return; }
                JSONArray found=findArray(parseJson(result.body));
                if(found==null||found.length()==0){returnToSearchInput(keyword,type,"没有找到影片，请修改关键词或直接搜索 PT");return;}
                cacheStore.put(mediaCacheKey(keyword, type), result.body);
                searchStateStore.saveMedia(keyword, type, result.body);
                if(activeSearchResults!=null)showSearch();
            }
        });
    }

    private void renderMediaSearchResults(final LinearLayout target, String body) {
        target.removeAllViews();
        JSONArray list = findArray(parseJson(body));
        if (list == null || list.length() == 0) {
            showEmpty(target, "没有找到影片", "可尝试简化关键词或直接搜索 PT");
            return;
        }
        addLayoutPicker(target,()->renderMediaSearchResults(target,body));
        LinearLayout pair=null;int limit=Math.min(list.length(),40);
        for(int i=0;i<limit;i++){final JSONObject item=asObject(list.opt(i));View card=searchResourceCard(item,item,false,()->performTorrentSearch(item,target));pair=appendSearchCard(target,pair,card,i,limit);}
    }

    private void performTorrentSearch(final JSONObject media, final LinearLayout target) {
        if(!beginSearch(first(media,"title","name","media_name"),first(media,"tmdbid","tmdb_id","id").isEmpty()?"正在读取站点资源":"正在查询站点并精确匹配影片",target))return;
        resetDownloadPresence();
        final long generation = requestState.nextSearch();
        final String mediaTitle = first(media, "title", "name", "media_name");
        final boolean directPtSearch = first(media, "tmdbid", "tmdb_id", "id").isEmpty();
        final String activeKeyword = directPtSearch || searchStateStore.keyword().isEmpty()
                ? mediaTitle : searchStateStore.keyword();
        final String activeType = normalizeMediaType(nonEmpty(first(media, "type", "media_type"), searchStateStore.type()));
        searchStateStore.addHistory(activeKeyword, activeType);

        final JSONObject payload = new JSONObject();
        try {
            payload.put("keyword", mediaTitle).put("title", mediaTitle)
                    .put("type", first(media, "type", "media_type"))
                    .put("tmdbid", first(media, "tmdbid", "tmdb_id", "id")).put("direct_search",media.optBoolean("direct_search"));
        } catch (Exception ignored) {}
        partialSearchMedia=media;
        repository.searchProgressively(payload, result->{
            if(!requestState.acceptsSearch(generation)||isFinishing()||isDestroyed())return;
            partialSearchBody=result.body;
            if(activeSearchResults!=null)renderPartialSearch(activeSearchResults);
        }, new NastoolRepository.Callback() {
            @Override public void onResult(NastoolRepository.Result result) {
                if (!requestState.acceptsSearch(generation) || isFinishing() || isDestroyed()) return;
                finishSearch();
                if (!result.ok) {
                    if(media.optBoolean("unified_search")&&partialSearchBody.isEmpty()) {
                        try {
                            JSONObject failed=new JSONObject().put("data",new JSONArray()).put("done",true).put("unified_error",result.message);
                            searchStateStore.saveTorrent(activeKeyword,activeType,media,failed.toString());
                            showSearch();
                        } catch(Exception ignored) {}
                        return;
                    }
                    LinearLayout visible=activeSearchResults==null?target:activeSearchResults;
                    if(!partialSearchBody.isEmpty()){
                        try{JSONObject partial=new JSONObject(partialSearchBody).put("message",result.message).put("interrupted",true);searchStateStore.saveTorrent(activeKeyword,activeType,media,partial.toString());if(activeSearchResults!=null)showSearch();}catch(Exception ignored){}
                    }else showSearchFailure(visible,"PT 资源搜索未完成",result,()->performTorrentSearch(media,visible));
                    return;
                }
                JSONArray found=findTorrentArray(parseJson(result.body));
                if((found==null||found.length()==0)&&!media.optBoolean("unified_search")&&!media.optBoolean("direct_search")){returnToSearchInput(activeKeyword,activeType,"没有找到资源，请修改关键词重试");return;}
                SearchAnchor anchor=captureSearchAnchor(activeSearchResults);
                searchStateStore.saveTorrent(activeKeyword, activeType, media, result.body);
                if (activeSearchResults != null) {showSearch();restoreSearchAnchor(anchor,activeSearchResults);}
            }
        });
    }

    private String siteFilter="全部";
    private String lastSearchTitle="";
    private void renderTorrentSearchResults(final LinearLayout target, final JSONObject media, final String body) {
        target.removeAllViews();
        redrawBatchCards = null;
        renderBatchBar();
        presenceTarget=target;
        presenceViews.clear();
        presenceWanted = new JSONArray();
        if(media.optBoolean("unified_search")) {
            Button again=AppTheme.button(this,"修改关键词",false);
            target.addView(again,AppTheme.lp(-1,AppTheme.dp(this,48)));
            again.setOnClickListener(v->{if(searchBusy||downloadBatch!=null)return;resetBatchViews();searchStateStore.showInput(first(media,"title","name"),"movie");showSearch();});
            JSONArray films=media.optJSONArray("unified_films");
            if(films!=null&&films.length()>0){
                target.addView(AppTheme.text(this,"匹配影片 · 点击查看精确资源",16,AppTheme.TEXT,true));
                for(int i=0;i<Math.min(films.length(),8);i++){
                    final JSONObject film=asObject(films.opt(i));
                    target.addView(searchResourceCard(film,film,false,()->performTorrentSearch(film,target)));
                }
            }
            target.addView(AppTheme.text(this,"PT 资源",16,AppTheme.TEXT,true));
            if(parseObject(body).has("unified_error")) {
                target.addView(AppTheme.text(this,"PT 查询未完成，影片结果已保留",13,AppTheme.MUTED,false));
                Button retry=AppTheme.button(this,"重试 PT 查询",false);
                target.addView(retry,AppTheme.lp(-1,AppTheme.dp(this,48)));
                retry.setOnClickListener(v->performTorrentSearch(media,target));
            }
        } else if(media.optBoolean("direct_search")){
            TextView scope=AppTheme.text(this,"站点直搜 · 馒头、HDFans、OurBits",13,AppTheme.MUTED,false);target.addView(scope);
            Button edit=AppTheme.button(this,"修改关键词",false);target.addView(edit,AppTheme.lp(-1,AppTheme.dp(this,48)));edit.setOnClickListener(v->{if(searchBusy||downloadBatch!=null)return;resetBatchViews();searchStateStore.showInput(first(media,"title","name"),"movie");showSearch();});
        } else {
        TextView back = AppTheme.text(MainActivity.this, "‹ 返回影片搜索结果", 13, AppTheme.CYAN, true);
        back.setPadding(0, AppTheme.dp(MainActivity.this, 8), 0, AppTheme.dp(MainActivity.this, 14));
        target.addView(back, AppTheme.lp(-1, AppTheme.dp(MainActivity.this, 48)));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if(searchBusy||downloadBatch!=null){toast("请等待当前查询或提交完成");return;}
                resetBatchViews();
                searchStateStore.showMediaStage();
                requestState.nextSearch();
                showSearch();
            }
        });
        }
        renderSiteProgress(target,body);
        // NAStool groups PT results by site; flatten each site's torrent_list.
        JSONArray list = findTorrentArray(parseJson(body));
        if (list == null || list.length() == 0) {
            boolean pending=parseObject(body).has("done")&&!parseObject(body).optBoolean("done");
            LinearLayout emptyTarget=target; if(media.optBoolean("unified_search")){emptyTarget=AppTheme.column(this);target.addView(emptyTarget);} showEmpty(emptyTarget, pending?"等待其他站点返回资源":"没有可用 PT 资源", pending?"已有结果会自动出现在这里":"请检查站点状态或更换关键词");
            return;
        }
        searchPreviews.enrich(list);
        String current=first(media,"title","name");
        if(!lastSearchTitle.equals(current)){siteFilter="全部";lastSearchTitle=current;}
        LinearLayout filters=AppTheme.row(this);
        for(String scope:new String[]{"全部","馒头","HDFans","OurBits"}){
            boolean chosen=scope.equals(siteFilter);
            TextView tab=AppTheme.text(this,scope,13,chosen?AppTheme.CYAN:AppTheme.MUTED,chosen);
            tab.setGravity(android.view.Gravity.CENTER);tab.setTag("nas-results-"+scope);
            tab.setSelected(chosen);tab.setBackgroundResource(android.R.drawable.list_selector_background);
            tab.setOnClickListener(v->{siteFilter=scope;searchDisplayLimit=80;renderTorrentSearchResults(target,media,body);});
            filters.addView(tab,AppTheme.weighted(1,AppTheme.dp(this,44)));
        }
        target.addView(filters);
        if(!siteFilter.equals("全部")){
            JSONArray filtered=new JSONArray();
            for(int i=0;i<list.length();i++){
                JSONObject row=list.optJSONObject(i);
                if(row!=null&&siteFilter.equals(com.cloudcoco.mteam.VersionCompare.site(row)))filtered.put(row);
            }
            list=filtered;
            if(list.length()==0){
                target.addView(AppTheme.text(this,siteFilter+" 暂无返回结果，可切换到全部",13,AppTheme.MUTED,false));return;
            }
        }
        int totalResources=list.length();
        list=SearchContentType259.select(list,searchView.contentType());
        String count="all".equals(searchView.contentType())?totalResources+" 个资源":list.length()+" / "+totalResources+" 个资源";
        target.addView(AppTheme.text(this,count,13,AppTheme.MUTED,false),AppTheme.lp(-1,AppTheme.dp(this,28)));
        LinearLayout sorting = AppTheme.row(this);
        Button type=AppTheme.button(this,SearchContentType259.label(searchView.contentType())+" ▾",false);type.setTag("nas-resource-type");compactPicker(type);
        LinearLayout.LayoutParams typeParams=AppTheme.weighted(1,AppTheme.dp(this,48));typeParams.rightMargin=AppTheme.dp(this,4);sorting.addView(type,typeParams);
        type.setOnClickListener(v->{PopupMenu menu=new com.cloudcoco.mteam.SuitePopup(this,type);String[] keys={"all","censored","uncensored","unknown"};
            for(int i=0;i<keys.length;i++)menu.getMenu().add(0,i,i,SearchContentType259.label(keys[i])).setCheckable(true).setChecked(keys[i].equals(searchView.contentType()));
            menu.setOnMenuItemClickListener(item->{searchView.contentType(keys[item.getItemId()]);searchDisplayLimit=80;renderTorrentSearchResults(target,media,body);return true;});menu.show();});
        Button sort = AppTheme.button(this, TorrentOrder.label(sortKey) + ("promotion".equals(sortKey)?"":sortAscending ? " ↑" : " ↓") + "  ▾", false);
        compactPicker(sort);
        sorting.addView(sort, AppTheme.lp(-2, AppTheme.dp(this, 48)));
        addLayoutPicker(sorting,()->renderTorrentSearchResults(target,media,body));target.addView(sorting);
        sort.setTag("nas-resource-sort");
        sort.setOnClickListener(v->{PopupMenu menu=new com.cloudcoco.mteam.SuitePopup(this,sort);
            String[] labels={"优惠优先 · FREE → 30% → 50% → 普通","做种数 · 从多到少","做种数 · 从少到多","体积 · 从大到小","体积 · 从小到大","发布时间 · 从新到旧","发布时间 · 从旧到新","完成数 · 从多到少","完成数 · 从少到多"};
            int selected="promotion".equals(sortKey)?0:1+java.util.Arrays.asList("seeders","size","created","completed").indexOf(sortKey)*2+(sortAscending?1:0);
            for(int i=0;i<labels.length;i++)menu.getMenu().add(0,i,i,labels[i]).setCheckable(true).setChecked(i==selected);
            menu.setOnMenuItemClickListener(choice->{int which=choice.getItemId();sortKey=which==0?"promotion":new String[]{"seeders","size","created","completed"}[(which-1)/2];sortAscending=which>0&&(which-1)%2==1;
                getPreferences(0).edit().putString("resource_sort",sortKey).putBoolean("resource_sort_ascending",sortAscending).apply();
                renderTorrentSearchResults(target,media,body);return true;});menu.show();
        });
        TextView scope = AppTheme.text(this, ("promotion".equals(sortKey)?"同优惠按做种数排序 · 未标注优惠置后":"按本次搜索结果排序") + (list.length() > searchDisplayLimit ? " · 分批显示，可加载更多" : ""), 11, AppTheme.MUTED, false);
        target.addView(scope, AppTheme.lp(-1, AppTheme.dp(this, 28)));
        if(list.length()==0){TextView empty=AppTheme.text(this,"当前结果中没有“"+SearchContentType259.label(searchView.contentType())+"”资源。可切换全部类型"+(parseObject(body).optBoolean("done",true)?"或重新搜索。":"，或等待其他站点返回。"),13,AppTheme.MUTED,false);empty.setTag("search-type-empty");target.addView(empty,AppTheme.lp(-1,-2));return;}
        list = TorrentOrder.sort(list, sortKey, sortAscending);
        com.cloudcoco.mteam.VersionCompare.add(this,target,list,item->openSearchResource(media,item));
        Runnable redraw=()->{SearchAnchor anchor=captureSearchAnchor(target);renderTorrentSearchResults(target,media,body);restoreSearchAnchor(anchor,target);};
        redrawBatchCards = redraw;
        renderBatchBar();
        int limit=Math.min(list.length(),searchDisplayLimit);
        java.util.Map<String, List<CheckBox>> checks = new java.util.HashMap<>();
        LinearLayout pair=null;
        for(int i=0;i<limit;i++){
            JSONObject torrent=asObject(list.opt(i));
            LinearLayout card=(LinearLayout)searchResourceCard(torrent,media,true,()->openSearchResource(media,torrent));
            card.setOnLongClickListener(v -> {
                if (downloadBatch != null) return true;
                String key = downloadKey(torrent);
                if (key.isEmpty() || batchHandled.contains(key)) return false;
                if (!batchSelection.containsKey(key) && batchSelection.size() >= 50) {
                    toast("每批最多选择 50 项");
                    return true;
                }
                batchSelection.put(key, torrent);
                selectingDownloads = true;saveSearchSelection();
                redraw.run();
                return true;
            });
            if(selectingDownloads) addBatchCheck(card,torrent,checks);
            pair=appendSearchCard(target,pair,card,i,limit);
            presenceWanted.put(DownloadPresence.request(torrent));
        }
        if(limit<list.length()){Button more=AppTheme.button(this,"加载更多资源（还有 "+(list.length()-limit)+" 个）",false);target.addView(more,AppTheme.lp(-1,AppTheme.dp(this,48)));more.setOnClickListener(v->{searchDisplayLimit+=80;redraw.run();});}
        requestDownloadPresence();
    }

    private void compactPicker(Button button){
        button.setTextSize(com.cloudcoco.mteam.ActionButtons.TEXT_SP);button.setSingleLine(true);button.setGravity(Gravity.CENTER);
        button.setMinHeight(AppTheme.dp(this,48));button.setMinimumHeight(AppTheme.dp(this,48));
        button.setPadding(AppTheme.dp(this,10),0,AppTheme.dp(this,10),0);button.setIncludeFontPadding(false);
    }
    private void addLayoutPicker(LinearLayout parent,Runnable redraw){
        Button layout=AppTheme.button(this,searchView.layoutLabel()+" ▾",false);layout.setTag("nas-resource-layout");compactPicker(layout);LinearLayout.LayoutParams pickerParams=AppTheme.lp(-2,AppTheme.dp(this,48));pickerParams.leftMargin=AppTheme.dp(this,4);parent.addView(layout,pickerParams);
        layout.setOnClickListener(v->{PopupMenu menu=new com.cloudcoco.mteam.SuitePopup(this,layout);String[] values={"xl","grid","list"},labels={"超大图","大图","列表"};for(int i=0;i<3;i++)menu.getMenu().add(0,i,i,labels[i]+(values[i].equals(searchView.layout())?" ✓":""));menu.setOnMenuItemClickListener(item->{searchView.layout(values[item.getItemId()]);redraw.run();return true;});menu.show();});
    }
    private LinearLayout appendSearchCard(LinearLayout target,LinearLayout pair,View card,int index,int total){
        if("grid".equals(searchView.layout())){if(index%2==0){pair=AppTheme.row(this);pair.setGravity(Gravity.TOP);target.addView(pair,AppTheme.lp(-1,-2));}LinearLayout.LayoutParams lp=AppTheme.weighted(1,-2);lp.setMargins(AppTheme.dp(this,3),0,AppTheme.dp(this,3),AppTheme.dp(this,12));pair.addView(card,lp);if(index==total-1&&index%2==0)pair.addView(new Space(this),AppTheme.weighted(1,1));}
        else {LinearLayout.LayoutParams lp=AppTheme.lp(-1,-2);lp.bottomMargin=AppTheme.dp(this,12);target.addView(card,lp);}return pair;
    }
    private View searchResourceCard(JSONObject item,JSONObject media,boolean torrent,Runnable action){
        String layout=searchView.layout();boolean image=!layout.equals("list");LinearLayout card=image?AppTheme.column(this):AppTheme.row(this);card.setTag("nas-resource-"+layout);card.setGravity(Gravity.CENTER_VERTICAL);
        ImageView posterView=image?new ImageView(this){protected void onMeasure(int w,int h){super.onMeasure(w,MeasureSpec.makeMeasureSpec(Math.round(MeasureSpec.getSize(w)*(layout.equals("xl")?.83f:1.5f)),MeasureSpec.EXACTLY));}}:new ImageView(this);
        posterView.setScaleType(ImageView.ScaleType.CENTER_CROP);posterView.setBackground(SuiteTheme.shape(this,AppTheme.SURFACE_2,8));posterView.setClipToOutline(true);posterView.setContentDescription("资源海报");card.addView(posterView,AppTheme.lp(image?-1:AppTheme.dp(this,56),image?-2:AppTheme.dp(this,80)));String url=poster(item);if(url.isEmpty())url=poster(media);if(!url.isEmpty())imageLoader.load(url,posterView);else {posterView.setImageResource(android.R.drawable.ic_menu_gallery);posterView.setContentDescription("暂无封面");}
        if(torrent&&url.isEmpty())searchPreviews.bind(item,posterView,()->{TextView badge=card.findViewWithTag("search-content-type-badge");if(badge!=null){String kind=SearchContentType259.kind(item);badge.setText(SearchContentType259.label(kind));badge.setVisibility("normal".equals(kind)?View.GONE:View.VISIBLE);}});
        LinearLayout words=AppTheme.column(this);words.setPadding(image?0:AppTheme.dp(this,10),image?AppTheme.dp(this,5):0,0,0);card.addView(words,image?AppTheme.lp(-1,-2):AppTheme.weighted(1,-2));
        TextView title=AppTheme.text(this,nonEmpty(first(item,"title","name","torrent_name","media_name"),"未命名资源"),14,AppTheme.TEXT,true);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);words.addView(title);
        String site=first(item,"site","site_name"),promo=promotionLabel(item);String meta=torrent?(site.isEmpty()?"来源未标注":site)+(promo.isEmpty()?"":" · "+promo):joinMeta(item,new String[]{"year","type","vote_average","rating"});
        if(torrent){LinearLayout badges=AppTheme.row(this);badges.setPadding(0,AppTheme.dp(this,5),0,AppTheme.dp(this,5));
            TextView source=new com.cloudcoco.mteam.ResourceBadge(this,site.isEmpty()?"来源未标注":site,true,11);source.setTag("search-site-badge");source.setMaxWidth(AppTheme.dp(this,132));FrameLayout siteBox=new FrameLayout(this);siteBox.addView(source,new FrameLayout.LayoutParams(-2,-2));badges.addView(siteBox,AppTheme.weighted(1,-2));
            TextView offer=new com.cloudcoco.mteam.ResourceBadge(this,promo,false,10);offer.setTag("search-promotion-badge");LinearLayout.LayoutParams bp=AppTheme.lp(-2,-2);bp.leftMargin=AppTheme.dp(this,6);badges.addView(offer,bp);words.addView(badges);
        }else{TextView status=AppTheme.text(this,meta,11,AppTheme.MUTED,false);status.setPadding(0,AppTheme.dp(this,5),0,AppTheme.dp(this,3));words.addView(status);}
        if(torrent){String kind=SearchContentType259.kind(item);if(!"normal".equals(kind)){TextView typeBadge=new com.cloudcoco.mteam.ResourceBadge(this,SearchContentType259.label(kind),false,10);typeBadge.setTag("search-content-type-badge");typeBadge.setContentDescription("资源类型："+typeBadge.getText());LinearLayout.LayoutParams badgeParams=AppTheme.lp(-2,-2);badgeParams.bottomMargin=AppTheme.dp(this,3);words.addView(typeBadge,badgeParams);}
            words.addView(AppTheme.text(this,first(item,"size","filesize","file_size")+"   ↑ "+nonEmpty(first(item,"seeders","seeder"),"—")+"   ↓ "+nonEmpty(first(item,"peers","leechers"),"—"),11,AppTheme.MUTED,false));
            String presenceKey=DownloadPresence.key(item);TextView existing=AppTheme.text(this,"",11,AppTheme.MUTED,false);
            existing.setTag("search-download-presence");existing.setGravity(Gravity.CENTER_VERTICAL);existing.setMaxLines(3);
            words.addView(existing,AppTheme.lp(-1,AppTheme.dp(this,58)));
            if(!presenceKey.isEmpty()){List<TextView> same=presenceViews.get(presenceKey);if(same==null){same=new ArrayList<>();presenceViews.put(presenceKey,same);}same.add(existing);}
            bindDownloadPresence(existing,presenceKey.isEmpty()?DownloadPresence.unknown("资源缺少精确种子标识"):cachedPresence(presenceKey));
        }
        card.setTag(com.nasdownload.app.R.id.search_resource_identity,nonEmpty(DownloadPresence.key(item),first(item,"site","site_name")+"|"+first(item,"page_url","pageurl")+"|"+first(item,"title","name","torrent_name")));
        card.setFocusable(true);card.setOnClickListener(v->action.run());return card;
    }
    private void resetDownloadPresence() {
        presenceGeneration++; presenceCache.clear();presenceAt.clear(); presenceViews.clear(); presenceWanted=new JSONArray();presenceTarget=null;presenceClock.removeCallbacks(presenceRefresh);
        // Keep any old read in flight; its receipt is ignored, then the latest set is read.
    }
    private JSONObject cachedPresence(String key){Long at=presenceAt.get(key);return at!=null&&android.os.SystemClock.elapsedRealtime()-at<PRESENCE_TTL_MS?presenceCache.get(key):null;}

    private void requestDownloadPresence() {
        if(presencePending || repository==null || isFinishing() || isDestroyed())return;
        JSONArray batch=new JSONArray();java.util.Set<String> keys=new java.util.HashSet<>();
        for(int i=0;i<presenceWanted.length() && batch.length()<80;i++){
            JSONObject item=presenceWanted.optJSONObject(i);String key=item==null?"":item.optString("key");
            if(!key.isEmpty()&&cachedPresence(key)==null&&keys.add(key))batch.put(item);
        }
        if(batch.length()==0){presenceClock.removeCallbacks(presenceRefresh);presenceClock.postDelayed(presenceRefresh,PRESENCE_TTL_MS);return;}
        presencePending=true;long generation=presenceGeneration;
        repository.lookupDownloadPresence(batch,result->{
            presencePending=false;
            if(isFinishing()||isDestroyed())return;
            if(generation==presenceGeneration){
                for(String key:keys){presenceCache.put(key,DownloadPresence.unknown("下载记录暂不可用"));presenceAt.put(key,android.os.SystemClock.elapsedRealtime());}
                JSONArray rows=result.ok?parseObject(result.body).optJSONArray("items"):null;
                if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);if(row!=null&&keys.contains(row.optString("key")))presenceCache.put(row.optString("key"),row);}
                for(String key:keys){List<TextView> views=presenceViews.get(key);if(views!=null)for(TextView view:views)bindDownloadPresence(view,presenceCache.get(key));}
            }
            // A slow-site result may have arrived while this single bounded batch was in flight.
            requestDownloadPresence();
        });
    }

    private void bindDownloadPresence(TextView view,JSONObject presence){
        List<JSONObject> matches=DownloadPresence.matches(presence);
        view.setText(DownloadPresence.text(presence));
        view.setTextColor(matches.isEmpty()?AppTheme.MUTED:AppTheme.SUCCESS);
        String reason=presence==null?"":presence.optString("reason");
        view.setContentDescription(DownloadPresence.text(presence)+(reason.isEmpty()?"":"。"+reason)+(matches.isEmpty()?"":"。点击查看已有任务"));
        view.setOnClickListener(null);view.setClickable(false);view.setFocusable(!matches.isEmpty());
        if(!matches.isEmpty())view.setOnClickListener(v->{
            if(matches.size()==1){openExistingDownload(matches.get(0));return;}
            String[] labels=new String[matches.size()];for(int i=0;i<labels.length;i++){JSONObject match=matches.get(i);labels[i]=nonEmpty(first(match,"site","downloader_name"),"下载器 "+match.optString("downloader_id"))+" · "+DownloadPresence.label(match);}
            new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("已有下载任务").setItems(labels,(dialog,index)->openExistingDownload(matches.get(index))).setNegativeButton("取消",null).show();
        });
    }

    private void openExistingDownload(JSONObject match){
        if("1".equals(match.optString("downloader_id"))){
            startActivity(new Intent(this,com.cloudcoco.mteam.MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT|Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .putExtra("suite_destination","downloads").putExtra("existing_downloader_id","1")
                    .putExtra("existing_task_hash",match.optString("hash")));return;
        }
        String hash=match.optString("hash"),url=match.optString("downloader_url");
        boolean valid=false;try{android.net.Uri uri=android.net.Uri.parse(url);valid=("https".equals(uri.getScheme())||"http".equals(uri.getScheme()))&&uri.getHost()!=null&&uri.getUserInfo()==null&&uri.getQuery()==null&&uri.getFragment()==null;}catch(Exception ignored){}
        AlertDialog.Builder dialog=new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle(nonEmpty(first(match,"site","downloader_name"),"下载器 "+match.optString("downloader_id"))+" · 已有任务")
                .setMessage(DownloadPresence.label(match)+"\n\n种子哈希："+hash+(valid?"\n\n打开刷流下载器后可按此哈希定位。":"\n\n下载器地址未知，可复制哈希定位任务。"))
                .setNegativeButton("关闭",null).setNeutralButton("复制哈希",(d,w)->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);clipboard.setPrimaryClip(android.content.ClipData.newPlainText("种子哈希",hash));toast("哈希已复制");});
        if(valid)dialog.setPositiveButton("打开刷流下载器",(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}catch(android.content.ActivityNotFoundException error){toast("没有可用浏览器");}});
        dialog.show();
    }

    static String mteamDetailId(JSONObject torrent){
        for(String key:new String[]{"page_url","pageurl","url"}){String raw=torrent.optString(key);try{android.net.Uri u=android.net.Uri.parse(raw);if("https".equals(u.getScheme())&&"kp.m-team.cc".equals(u.getHost())&&u.getUserInfo()==null&&u.getQuery()==null&&u.getFragment()==null&&u.getPath()!=null&&u.getPath().matches("/detail/[0-9]{1,20}"))return u.getLastPathSegment();}catch(Exception ignored){}}return "";
    }
    private void openSearchResource(JSONObject media,JSONObject torrent){
        try {
            android.net.Uri page = android.net.Uri.parse(torrent.optString("page_url"));
            String tid = page.getQueryParameter("id");
            if ("https".equals(page.getScheme()) && ("ourbits.club".equals(page.getHost())||torrent.optBoolean("pt_direct")&&"hdfans.org".equals(page.getHost()))
                    && "/details.php".equals(page.getPath()) && tid != null && tid.matches("[0-9]{1,20}")) {
                startActivity(new Intent(this, com.cloudcoco.mteam.PtActivity.class)
                    .putExtra("site", "hdfans.org".equals(page.getHost())?"hdfans":"ourbits").putExtra("resource_id", tid));
                return;
            }
        } catch (Exception ignored) {}
        String id=mteamDetailId(torrent);if(!id.isEmpty()){startActivity(new Intent(this,com.cloudcoco.mteam.MainActivity.class).putExtra("search_resource_id",id));return;}
        if(activeSearchDetail!=null)activeSearchDetail.dismiss();
        final Dialog detail=new Dialog(this);activeSearchDetail=detail;LinearLayout page=AppTheme.column(this);page.setBackground(SuiteTheme.backdrop(this));page.setPadding(AppTheme.dp(this,12),AppTheme.dp(this,12),AppTheme.dp(this,12),AppTheme.dp(this,12));
        page.addView(SuiteTheme.header(this,AppTheme.text(this,"资源详情",19,AppTheme.TEXT,true),detail::dismiss,null));ScrollView scroll=new ScrollView(this);LinearLayout body=AppTheme.column(this);scroll.addView(body);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout summary=AppTheme.column(this);body.addView(summary);renderSearchDetail(summary,media,torrent);
        String hid=SearchPreviews2510.id(torrent);
        LinearLayout state=AppTheme.column(this);body.addView(state);
        if(!hid.isEmpty()){
            Button full=AppTheme.button(this,"查看站点完整详情",false);LinearLayout.LayoutParams fp=AppTheme.lp(-1,AppTheme.dp(this,48));fp.topMargin=AppTheme.dp(this,10);fp.bottomMargin=AppTheme.dp(this,10);body.addView(full,fp);
            full.setOnClickListener(v->{try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://hdfans.org/details.php?id="+hid)));}catch(android.content.ActivityNotFoundException e){toast("没有可用浏览器");}});
        }
        Button download=AppTheme.button(this,"下载到 NAS 主下载器",true);download.setTag("nas-download-resource");download.setOnClickListener(v->confirmDownload(torrent));page.addView(download,AppTheme.lp(-1,AppTheme.dp(this,48)));
        String key = downloadKey(torrent);
        boolean[] selectionChanged = {false};
        if (!key.isEmpty() && !batchHandled.contains(key)) {
            Button queue = AppTheme.button(this, batchSelection.containsKey(key) ? "移出批量下载" : "加入批量下载", false);
            queue.setOnClickListener(v -> {
                if (downloadBatch != null) { toast("一批任务正在提交"); return; }
                if (batchSelection.containsKey(key)) batchSelection.remove(key);
                else if (batchSelection.size() < 50) batchSelection.put(key, torrent);
                else { toast("每批最多选择 50 项"); return; }
                selectingDownloads = !batchSelection.isEmpty();
                selectionChanged[0] = true;
                queue.setText(batchSelection.containsKey(key) ? "移出批量下载" : "加入批量下载");
            });
            page.addView(queue, AppTheme.lp(-1, AppTheme.dp(this, 48)));
        }
        detail.setContentView(page);
        detail.setOnDismissListener(d -> {
            if (activeSearchDetail == detail) activeSearchDetail = null;
            if (selectionChanged[0] && redrawBatchCards != null && !isFinishing() && !isDestroyed()) redrawBatchCards.run();
        });
        detail.show();detail.getWindow().setLayout(-1,-1);com.cloudcoco.mteam.UiMotion.enter(page);
        if(!hid.isEmpty())loadSearchDetail(detail,state,summary,media,torrent);
    }

    private void loadSearchDetail(Dialog detail,LinearLayout state,LinearLayout summary,JSONObject media,JSONObject torrent){
        state.removeAllViews();state.addView(AppTheme.text(this,"正在读取站点图片和完整介绍…",12,AppTheme.MUTED,false),AppTheme.lp(-1,AppTheme.dp(this,40)));
        searchPreviews.get(torrent,(data,error)->{if(!detail.isShowing()||isFinishing())return;state.removeAllViews();
            if(data!=null){SearchPreviews2510.merge(torrent,data);renderSearchDetail(summary,media,torrent);}
            else{state.addView(AppTheme.text(this,error,12,AppTheme.MUTED,false));Button retry=AppTheme.button(this,"重试读取详情",false);state.addView(retry,AppTheme.lp(-1,AppTheme.dp(this,48)));retry.setOnClickListener(v->loadSearchDetail(detail,state,summary,media,torrent));}
        });
    }

    private void renderSearchDetail(LinearLayout body,JSONObject media,JSONObject torrent){
        body.removeAllViews();String cover=poster(torrent);addPoster(body,cover.isEmpty()?media:torrent,-1,230);
        TextView title=AppTheme.text(this,first(torrent,"title","name","torrent_name"),20,AppTheme.TEXT,true);title.setTextIsSelectable(true);title.setPadding(0,AppTheme.dp(this,16),0,AppTheme.dp(this,12));body.addView(title);
        String[][] fields={{"来源","site","site_name"},{"体积","size","filesize"},{"做种人数","seeders","seeder"},{"下载人数","peers","leechers"},{"发布时间","pubdate","created","date"},{"分类","category_label"},{"资源介绍","description","subtitle","smallDescr"}};
        for(String[] field:fields){String value=first(torrent,java.util.Arrays.copyOfRange(field,1,field.length));if(value.isEmpty())continue;body.addView(AppTheme.text(this,field[0],11,AppTheme.MUTED,false));TextView text=AppTheme.text(this,android.text.Html.fromHtml(value.replace("\n","<br>"),android.text.Html.FROM_HTML_MODE_LEGACY).toString(),14,AppTheme.TEXT,false);text.setTextIsSelectable(true);text.setPadding(0,AppTheme.dp(this,5),0,AppTheme.dp(this,13));body.addView(text);}
        JSONArray pictures=torrent.optJSONArray("images");if(pictures!=null)for(int i=0;i<Math.min(4,pictures.length());i++){String url=pictures.optString(i);if(url.isEmpty()||url.equals(cover))continue;try{addPoster(body,new JSONObject().put("poster",url),-1,210);}catch(Exception ignored){}}
        String promo=promotionLabel(torrent);if(!promo.isEmpty())body.addView(new com.cloudcoco.mteam.ResourceBadge(this,promo,false,11),AppTheme.lp(-2,-2));
    }

    private LinearLayout torrentRow(JSONObject item) {
        boolean compact = AppTheme.compact(this);
        LinearLayout row = AppTheme.row(this);
        int pad = AppTheme.dp(this, compact ? 8 : 12);
        row.setPadding(pad, pad, pad, pad);
        row.setBackground(AppTheme.shape(AppTheme.SURFACE, AppTheme.radius(this), this));
        LinearLayout words = AppTheme.column(this);
        LinearLayout.LayoutParams textParams = AppTheme.weighted(1, -2);
        textParams.rightMargin = AppTheme.dp(this, 10); row.addView(words, textParams);
        TextView title = AppTheme.text(this, nonEmpty(first(item, "title", "name", "torrent_name"), "未命名资源"), compact ? 13 : 14, AppTheme.TEXT, true);
        title.setMaxLines(2); title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        words.addView(title, AppTheme.lp(-1, -2));
        String site = first(item, "site", "site_name");
        String size = first(item, "size", "filesize", "file_size");
        String seeds = first(item, "seeders", "seeder", "seed");
        String promotion = promotionLabel(item);
        String meta = (site.isEmpty() ? "" : site + " · ") + size + (seeds.isEmpty() ? "" : " · ↑ " + seeds);
        TextView details = AppTheme.text(this, meta, 11, AppTheme.MUTED, false);
        details.setSingleLine(true); details.setEllipsize(android.text.TextUtils.TruncateAt.END);
        details.setPadding(0, AppTheme.dp(this, 5), 0, 0); words.addView(details);
        if (!promotion.isEmpty()) {
            TextView promo = AppTheme.text(this, promotion, 10, promotionColor(promotion), true);
            promo.setPadding(0, AppTheme.dp(this, 4), 0, 0); words.addView(promo);
        }
        row.setMinimumHeight(AppTheme.dp(this, compact ? 76 : 88));
        return row;
    }

    private static String downloadKey(JSONObject resource) {
        String id = first(resource, "id", "ID", "result_id");
        if (!id.isEmpty()) return "id:" + id;
        String link = first(resource, "enclosure", "download_url", "download", "url");
        return link.isEmpty() ? "" : "link:" + link;
    }

    private void addBatchCheck(LinearLayout card, JSONObject torrent, java.util.Map<String, List<CheckBox>> checks) {
        String key = downloadKey(torrent);
        CheckBox check = new CheckBox(this);
        check.setTag("nas-batch-select-resource");
        String name = first(torrent, "title", "name", "torrent_name");
        boolean available = !key.isEmpty() && !batchHandled.contains(key);
        check.setText(available ? "选择" : key.isEmpty() ? "无法提交" : "已处理");
        check.setTextSize(12);
        check.setTextColor(AppTheme.TEXT);
        check.setButtonTintList(android.content.res.ColorStateList.valueOf(AppTheme.CYAN));
        check.setContentDescription(check.getText() + " " + name);
        check.setChecked(batchSelection.containsKey(key));
        check.setEnabled(available && downloadBatch == null);
        ((LinearLayout)card.getChildAt(1)).addView(check, 0, AppTheme.lp(-1, AppTheme.dp(this, 48)));
        checks.computeIfAbsent(key, unused -> new ArrayList<>()).add(check);
        check.setOnClickListener(v -> {
            if (downloadBatch == null) {
                if (!check.isChecked()) batchSelection.remove(key);
                else if (batchSelection.size() < 50) batchSelection.put(key, torrent);
                else toast("每批最多选择 50 项");
            }
            for (CheckBox same : checks.get(key)) same.setChecked(batchSelection.containsKey(key));
            saveSearchSelection();renderBatchBar();
        });
        card.setOnClickListener(v -> { if (check.isEnabled()) check.performClick(); });
    }

    private void renderBatchBar() {
        if (batchBar == null) return;
        batchBar.removeAllViews();
        if (downloadBatch != null) {
            DownloadBatch batch = downloadBatch;
            batchBar.addView(AppTheme.text(this, "正在提交第 " + (batch.processed + 1)
                    + " / " + batch.items.size() + " 项 · 已提交 " + batch.submitted, 13, AppTheme.TEXT, true));
            ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
            progress.setMax(batch.items.size());
            progress.setProgress(batch.processed);
            batchBar.addView(progress, AppTheme.lp(-1, AppTheme.dp(this, 16)));
            return;
        }
        if (!batchSummary.isEmpty()) {
            Button result = AppTheme.button(this, batchSummary + " · 查看", false);
            result.setTextSize(12);
            result.setOnClickListener(v -> showResultDialog("批量下载结果", batchReport));
            batchBar.addView(result, AppTheme.lp(-1, AppTheme.dp(this, 44)));
        }
        if (getPreferences(0).contains(batchRecordKey())) {
            Button record = AppTheme.button(this, "NAS 批量记录", false);
            record.setOnClickListener(v -> readNasBatch());
            batchBar.addView(record, AppTheme.lp(-1, AppTheme.dp(this, 40)));
        }
        if (redrawBatchCards == null || !selectingDownloads&&batchSelection.isEmpty()) return;
        LinearLayout row = AppTheme.row(this);
        batchBar.addView(row, AppTheme.lp(-1, AppTheme.dp(this, 48)));
        Button mode = AppTheme.button(this, selectingDownloads?"退出多选":"继续多选", false);
        mode.setTag("nas-batch-download-mode");
        mode.setOnClickListener(v -> {
            selectingDownloads = !selectingDownloads;
            saveSearchSelection();
            redrawBatchCards.run();
        });
        row.addView(mode, AppTheme.weighted(1, -1));
        {
            Button clear=AppTheme.button(this,"清空已选",false);clear.setOnClickListener(v->new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("清空已选资源？").setMessage("将取消 "+batchSelection.size()+" 项勾选。").setNegativeButton("保留",null).setPositiveButton("清空已选",(d,w)->{clearBatchSelection();if(redrawBatchCards!=null)redrawBatchCards.run();showSearch();}).show());row.addView(clear,AppTheme.weighted(1,-1));
            Button submit = AppTheme.button(this, "下载所选（" + batchSelection.size() + "）", true);
            submit.setTag("nas-batch-download-submit");
            submit.setEnabled(!batchSelection.isEmpty());
            submit.setAlpha(submit.isEnabled() ? 1f : .55f);
            submit.setOnClickListener(v -> confirmDownloadBatch());
            row.addView(submit, AppTheme.weighted(2, -1));
        }
    }

    private void confirmDownloadBatch() {
        if (downloadBatch != null || batchSelection.isEmpty()) return;
        if (searchBusy) { toast("请等待搜索完成后提交"); return; }
        if (singleDownloadPending) { toast("正在提交上一条下载，请稍候"); return; }
        StringBuilder preview = new StringBuilder("将 ").append(batchSelection.size())
                .append(" 项资源逐条提交到主下载器。");
        for (JSONObject item : batchSelection.values())
            preview.append("\n\n• ").append(nonEmpty(first(item, "title", "name", "torrent_name"), "未命名资源"));
        new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("确认批量下载")
                .setMessage(preview.toString())
                .setNegativeButton("取消", null).setPositiveButton("确认提交", (d, w) -> {
                    if (downloadBatch != null || singleDownloadPending || searchBusy || batchSelection.isEmpty()) return;
                    batchSummary = ""; batchReport = "";
                    downloadBatch = new DownloadBatch(new ArrayList<>(batchSelection.values()));
                    if (redrawBatchCards != null) redrawBatchCards.run();
                    sendNextBatchItem(downloadBatch);
                }).show();
    }

    private String batchRecordKey() { return "nas_search_batch:" + apiClient.getBaseUrl(); }

    private void sendNextBatchItem(DownloadBatch batch) {
        renderBatchBar();
        JSONArray rows = new JSONArray();
        for (JSONObject item : batch.items) {
            JSONObject payload = downloadPayload(item);
            try {
                payload.put("content_type", SearchContentType259.kind(item));
                payload.put("category_label", first(item, "category_label"));
            } catch (org.json.JSONException failure) {
                downloadBatch = null; renderBatchBar(); toast("无法读取资源分类"); return;
            }
            rows.put(payload);
        }
        JSONObject body = new JSONObject();
        try {
            JSONObject saved = parseObject(getPreferences(0).getString(batchRecordKey(), "{}"));
            String id = rows.toString().equals(saved.optString("search")) ? saved.optString("batch_id") : "";
            body.put("batch_id", id.isEmpty() ? java.util.UUID.randomUUID().toString() : id);
            body.put("search", rows);
            if (!getPreferences(0).edit().putString(batchRecordKey(), body.toString()).commit())
                throw new IllegalStateException();
        } catch (Exception failure) {
            downloadBatch = null; renderBatchBar(); toast("无法保存批次编号"); return;
        }
        repository.nasBatch(body, "", result -> {
            downloadBatch = null;
            if (isFinishing() || isDestroyed()) return;
            if (result.ok) {
                for(JSONObject sent:batch.items)batchSelection.remove(downloadKey(sent));selectingDownloads=!batchSelection.isEmpty();saveSearchSelection();
                showNasBatch(parseObject(result.body));
            } else toast(result.message);
            if (redrawBatchCards != null) redrawBatchCards.run();
            else renderBatchBar();
        });
    }

    private void readNasBatch() {
        String id = parseObject(getPreferences(0).getString(batchRecordKey(), "{}")).optString("batch_id");
        if (id.isEmpty()) return;
        repository.nasBatch(null, id, result -> {
            if (isFinishing() || isDestroyed()) return;
            if (result.ok) showNasBatch(parseObject(result.body));
            else toast(result.message);
        });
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
                .append("added".equals(state) ? "已提交" : "failed".equals(state) ? "提交失败" : "结果待确认");
        }
        new com.cloudcoco.mteam.SuiteDialog.Builder(this)
            .setTitle(data.optBoolean("done") ? "NAS 批量结果" : "NAS 正在后台处理")
            .setMessage(report.toString()).setNegativeButton("关闭", null)
            .setPositiveButton("刷新", (d, w) -> readNasBatch()).show();
    }

    private void resetBatchViews(){redrawBatchCards=null;batchSummary="";batchReport="";renderBatchBar();}
    private String searchSelectionScope(){return secureStore==null||!secureStore.hasCredentials()?"":secureStore.get("server")+"|"+secureStore.get("username");}
    private void saveSearchSelection(){com.cloudcoco.mteam.SelectionDraft.save(this,"nas",searchSelectionScope(),batchSelection.values(),selectingDownloads);}
    private void restoreSearchSelection(){org.json.JSONObject draft=com.cloudcoco.mteam.SelectionDraft.load(this,"nas",searchSelectionScope());org.json.JSONArray rows=draft.optJSONArray("items");if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject item=rows.optJSONObject(i);if(item!=null&&!downloadKey(item).isEmpty())batchSelection.put(downloadKey(item),item);}selectingDownloads=draft.optBoolean("choosing")||!batchSelection.isEmpty();}
    private void clearBatchSelection() {
        selectingDownloads = false;
        batchSelection.clear();saveSearchSelection();
        batchHandled.clear();
        redrawBatchCards = null;
        batchSummary = ""; batchReport = "";
        renderBatchBar();
    }

    private boolean singleDownloadPending;

    private void confirmDownload(final JSONObject torrent) {
        if (downloadBatch != null || singleDownloadPending) { toast("正在提交下载，请稍候"); return; }
        String name = first(torrent, "title", "name", "torrent_name");
        new com.cloudcoco.mteam.SuiteDialog.Builder(this)
                .setTitle("确认下载")
                .setMessage(name + "\n\n目标：主下载器（下载设置 ID 1）\n不会提交到刷流下载器 ID 2。")
                .setNegativeButton("取消", null)
                .setPositiveButton("开始下载", (dialog, which) -> {
                    if (downloadBatch != null || singleDownloadPending) return;
                    singleDownloadPending = true;
                    toast("正在提交到主下载 ID 1…");
                    sendDownload(repository, torrent, result -> {
                        singleDownloadPending = false;
                        if (isFinishing() || isDestroyed()) return;
                        if (result.ok) {
                            cacheStore.removePrefix("downloads.");
                            toast("已提交到主下载 ID 1");
                            selectTop("downloads");
                        } else showResultDialog("主下载提交结果", result.message + attemptSummary(result));
                    });
                }).show();
    }

    private static JSONObject downloadPayload(JSONObject torrent) {
        String resultId = first(torrent, "id", "ID", "result_id");
        String settingId = DEFAULT_DOWNLOAD_SETTING;
        JSONObject payload = new JSONObject();
        try {
            payload.put("setting", settingId);
            payload.put("dl_setting", settingId);
            payload.put("download_setting", settingId);
            payload.put("downloader", "1");
            payload.put("downloader_id", "1");
            if (!resultId.isEmpty()) {
                payload.put("id", resultId);
            } else {
                payload.put("title", first(torrent, "title", "name", "torrent_name"));
                payload.put("enclosure", first(torrent, "enclosure", "download_url", "download", "url"));
                payload.put("site", first(torrent, "site", "site_name"));
                payload.put("description", first(torrent, "description", "subtitle"));
                payload.put("page_url", first(torrent, "page_url", "pageurl", "detail_url"));
                payload.put("size", first(torrent, "size_bytes", "size"));
                payload.put("seeders", first(torrent, "seeders"));
                payload.put("uploadvolumefactor", factorText(torrent, true));
                payload.put("downloadvolumefactor", factorText(torrent, false));
            }
        } catch (Exception ignored) {}

        return payload;
    }

    static void sendDownload(NastoolRepository repository, JSONObject torrent, NastoolRepository.Callback callback) {
        JSONObject payload = downloadPayload(torrent);
        if (!payload.optString("id").isEmpty()) {
            repository.fetch(NastoolRepository.Operation.DOWNLOAD_RESOURCE, payload, callback);
        } else if (!first(payload, "enclosure").isEmpty()) {
            repository.invokeActions(new String[]{"download_link"}, payload, callback);
        } else {
            callback.onResult(new NastoolRepository.Result(false, "", "资源缺少结果 ID 或种子链接，请重新搜索。", "", java.util.Collections.emptyList()));
        }
    }

    private void showAutomation(final String section) {
        currentRenderer = () -> showAutomation(section);
        String subtitle = "subscriptions".equals(section) ? "订阅与追更规则" : "brush".equals(section) ? "自动刷流任务" : "PT 站点连接";
        Screen screen = screen("订阅与自动化", subtitle);
        HorizontalScrollView h = new HorizontalScrollView(this); h.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs = AppTheme.row(this); h.addView(tabs, new HorizontalScrollView.LayoutParams(-2, AppTheme.dp(this, 48)));
        addAutomationTab(tabs, "subscriptions", "订阅", section);
        addAutomationTab(tabs, "brush", "自动刷流", section);
        addAutomationTab(tabs, "sites", "站点", section);
        screen.body.addView(h, AppTheme.lp(-1, AppTheme.dp(this, 46)));
        screen.body.addView(sectionTitle(subtitle, "来自 NAStool 服务端"), AppTheme.lp(-1, AppTheme.dp(this, 64)));
        LinearLayout list = AppTheme.column(this);
        screen.body.addView(list, AppTheme.lp(-1, -2));
        NastoolRepository.Operation op = "subscriptions".equals(section) ? NastoolRepository.Operation.SUBSCRIPTIONS
                : "brush".equals(section) ? NastoolRepository.Operation.AUTO_BRUSH : NastoolRepository.Operation.SITES;
        loadGeneric(op, new JSONObject(), "automation." + section, list, section);
    }

    private void addAutomationTab(LinearLayout parent, final String key, String label, String selected) {
        Button button = segmentButton(label, key.equals(selected));
        LinearLayout.LayoutParams p = AppTheme.lp(AppTheme.dp(this, 112), -1); p.setMargins(0, 0, AppTheme.dp(this, 8), 0);
        parent.addView(button, p);
        button.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showAutomation(key); }});
    }

    private void showMore() {
        currentRenderer = () -> showMore();
        Screen screen = screen("更多功能", "管理、服务与设置");
        TextView title = sectionTitle("NAStool 工具箱", "第一版核心功能");
        screen.body.addView(title, AppTheme.lp(-1, AppTheme.dp(this, 52)));
        addMoreRow(screen.body,
                moreItem("近期下载", "手动 / 刷流历史", "recent"),
                moreItem("站点管理", "PT 站点状态", "sites"));
        addMoreRow(screen.body,
                moreItem("媒体整理", "转移与识别", "organize"),
                moreItem("服务状态", "组件健康检查", "services"));
        addMoreRow(screen.body,
                moreItem("订阅管理", "电影与剧集", "subscriptions"),
                moreItem("自动刷流", "任务与队列", "brush"));
        addMoreRow(screen.body,
                moreItem("设置", "连接与本地缓存", "settings"), null);
    }

    private LinearLayout moreItem(String title, String subtitle, final String key) {
        LinearLayout card = AppTheme.card(this);
        ImageView icon = new ImageView(this);
        icon.setImageResource(moreIconResource(key));
        icon.setColorFilter(AppTheme.PRIMARY);
        card.addView(icon, AppTheme.lp(AppTheme.dp(this, 24), AppTheme.dp(this, 36)));
        card.addView(AppTheme.text(this, title, 16, AppTheme.TEXT, true), AppTheme.lp(-1, AppTheme.dp(this, 30)));
        card.addView(AppTheme.text(this, subtitle, 11, AppTheme.MUTED, false), AppTheme.lp(-1, AppTheme.dp(this, 25)));
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if ("recent".equals(key)) showRecent(1);
                else if ("sites".equals(key)) showSimpleModule("站点管理", "PT 站点连接与状态", NastoolRepository.Operation.SITES, "sites");
                else if ("organize".equals(key)) showOrganize();
                else if ("services".equals(key)) showSimpleModule("服务状态", "NAStool 组件健康检查", NastoolRepository.Operation.SERVICES, "services");
                else if ("subscriptions".equals(key) || "brush".equals(key)) { currentTop = "automation"; showAutomation(key); }
                else showSettings();
            }
        });
        return card;
    }

    private void addMoreRow(LinearLayout body, LinearLayout first, LinearLayout second) {
        LinearLayout row = AppTheme.row(this);
        body.addView(row, AppTheme.lp(-1, AppTheme.dp(this, 142)));
        LinearLayout.LayoutParams left = AppTheme.weighted(1, -1); left.setMargins(0, AppTheme.dp(this, 5), AppTheme.dp(this, 5), AppTheme.dp(this, 5));
        row.addView(first, left);
        if (second != null) {
            LinearLayout.LayoutParams right = AppTheme.weighted(1, -1); right.setMargins(AppTheme.dp(this, 5), AppTheme.dp(this, 5), 0, AppTheme.dp(this, 5));
            row.addView(second, right);
        } else {
            Space filler = new Space(this); row.addView(filler, AppTheme.weighted(1, -1));
        }
    }

    private void showRecent(final int mode) {
        currentRenderer = () -> showRecent(mode);
        Screen screen = screen("近期下载", mode == 1 ? "手动下载历史" : "刷流近期下载");
        LinearLayout tabs = AppTheme.row(this);
        screen.body.addView(tabs, AppTheme.lp(-1, AppTheme.dp(this, 46)));
        Button manual = segmentButton("手动下载", mode == 1);
        Button brush = segmentButton("刷流近期", mode == 2);
        LinearLayout.LayoutParams a = AppTheme.weighted(1, -1); a.setMargins(0, 0, AppTheme.dp(this, 5), 0);
        LinearLayout.LayoutParams b = AppTheme.weighted(1, -1); b.setMargins(AppTheme.dp(this, 5), 0, 0, 0);
        tabs.addView(manual, a); tabs.addView(brush, b);
        manual.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showRecent(1); }});
        brush.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showRecent(2); }});
        screen.body.addView(sectionTitle("下载记录", "封面缓存 30 天"), AppTheme.lp(-1, AppTheme.dp(this, 64)));
        LinearLayout list = AppTheme.column(this); screen.body.addView(list, AppTheme.lp(-1, -2));
        JSONObject payload = new JSONObject(); try { payload.put("downloader", String.valueOf(mode)); } catch (Exception ignored) {}
        loadGeneric(NastoolRepository.Operation.RECENT, payload, "recent." + mode, list, "recent");
    }

    private void showSimpleModule(String title, String subtitle, NastoolRepository.Operation op, String key) {
        currentRenderer = () -> showSimpleModule(title, subtitle, op, key);
        Screen screen = screen(title, subtitle);
        Button back = AppTheme.button(this, "‹ 返回更多", false);
        screen.body.addView(back, AppTheme.lp(-1, AppTheme.dp(this, 48)));
        back.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showMore(); }});
        screen.body.addView(sectionTitle(title, "实时读取服务端"), AppTheme.lp(-1, AppTheme.dp(this, 62)));
        LinearLayout list = AppTheme.column(this); screen.body.addView(list, AppTheme.lp(-1, -2));
        loadGeneric(op, new JSONObject(), key, list, key);
    }

    private void showOrganize() {
        currentRenderer = () -> showOrganize();
        Screen screen = screen("媒体整理", "转移、识别与入库");
        LinearLayout warning = AppTheme.card(this);
        warning.addView(AppTheme.text(this, "整理任务由服务器执行", 16, AppTheme.TEXT, true), AppTheme.lp(-1, AppTheme.dp(this, 30)));
        warning.addView(AppTheme.text(this, "App 仅触发 NAStool 现有整理流程，不直接访问 NAS 文件。", 12, AppTheme.MUTED, false), AppTheme.lp(-1, -2));
        warning.addView(AppTheme.spacer(this, 12));
        Button run = AppTheme.button(this, "立即执行一次整理", true);
        warning.addView(run, AppTheme.lp(-1, AppTheme.dp(this, 46)));
        screen.body.addView(warning, AppTheme.lp(-1, -2));
        final LinearLayout list = AppTheme.column(this);
        screen.body.addView(sectionTitle("整理任务", "最近状态"), AppTheme.lp(-1, AppTheme.dp(this, 62)));
        screen.body.addView(list, AppTheme.lp(-1, -2));
        loadGeneric(NastoolRepository.Operation.ORGANIZE, new JSONObject(), "organize", list, "organize");
        run.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                new com.cloudcoco.mteam.SuiteDialog.Builder(MainActivity.this).setTitle("执行媒体整理？")
                        .setMessage("将调用 NAStool 已配置的媒体整理流程。")
                        .setNegativeButton("取消", null)
                        .setPositiveButton("执行", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface dialog, int which) {
                                JSONObject runPayload = new JSONObject();
                                try { runPayload.put("item", "pttransfer"); } catch (Exception ignored) {}
                                repository.invokeActions(new String[]{"sch", "media_transfer", "start_transfer", "run_media_organize"}, runPayload, new NastoolRepository.Callback() {
                                    @Override public void onResult(NastoolRepository.Result result) {
                                        if (result.ok) { toast("整理任务已提交"); cacheStore.clear(); showOrganize(); }
                                        else showResultDialog("提交失败", result.message + attemptSummary(result));
                                    }
                                });
                            }
                        }).show();
            }
        });
    }

    private void showSettings() {
        currentRenderer = () -> showSettings();
        Screen screen = screen("NAStool 设置", "主下载器、连接与安全");
        Button appearance = AppTheme.button(this, "全局外观 · 风格与明暗", false);
        appearance.setOnClickListener(v -> SuiteNavigation.settings(this));
        addCard(screen.body, appearance);
        LinearLayout serverCard = AppTheme.card(this);
        serverCard.addView(AppTheme.text(this, "当前服务器", 15, AppTheme.TEXT, true), AppTheme.lp(-1, AppTheme.dp(this, 30)));
        serverCard.addView(AppTheme.text(this, apiClient.getBaseUrl(), 13, AppTheme.PRIMARY, false), AppTheme.lp(-1, AppTheme.dp(this, 28)));
        serverCard.addView(AppTheme.text(this, "用户  " + secureStore.get("username"), 12, AppTheme.MUTED, false), AppTheme.lp(-1, AppTheme.dp(this, 26)));
        String transport = apiClient.getBaseUrl().startsWith("https://") ? "HTTPS 加密连接" : "HTTP 局域网兼容模式";
        serverCard.addView(AppTheme.chip(this, transport, apiClient.getBaseUrl().startsWith("https") ? AppTheme.SUCCESS : AppTheme.WARNING), AppTheme.lp(-2, AppTheme.dp(this, 30)));
        screen.body.addView(serverCard, AppTheme.lp(-1, -2));
        screen.body.addView(AppTheme.spacer(this, 14));

        LinearLayout targetCard = AppTheme.card(this);
        targetCard.addView(AppTheme.text(this, "搜索下载目标", 15, AppTheme.TEXT, true), AppTheme.lp(-1, AppTheme.dp(this, 30)));
        targetCard.addView(AppTheme.text(this, "固定使用 NAStool 下载设置 ID 1（主下载）。ID 2 仅供刷流任务使用。", 12, AppTheme.MUTED, false), AppTheme.lp(-1, -2));
        targetCard.addView(AppTheme.spacer(this, 10));
        targetCard.addView(AppTheme.chip(this, "主下载 · ID 1", AppTheme.SUCCESS), AppTheme.lp(-2, AppTheme.dp(this, 30)));
        screen.body.addView(targetCard, AppTheme.lp(-1, -2));
        screen.body.addView(AppTheme.spacer(this, 14));

        LinearLayout security = AppTheme.card(this);
        security.addView(AppTheme.text(this, "本机安全", 15, AppTheme.TEXT, true), AppTheme.lp(-1, AppTheme.dp(this, 30)));
        security.addView(AppTheme.text(this, "服务器、用户名和密码使用 Android Keystore AES-GCM 加密保存；安装包内不包含任何密码。", 12, AppTheme.MUTED, false), AppTheme.lp(-1, -2));
        security.addView(AppTheme.spacer(this, 10));
        final boolean biometricEnabled = secureStore.isBiometricEnabled();
        security.addView(AppTheme.chip(this,
                (biometricEnabled ? "● " : "○ ") + BiometricPolicy.protectionStatus(biometricEnabled),
                biometricEnabled ? AppTheme.SUCCESS : AppTheme.MUTED), AppTheme.lp(-2, AppTheme.dp(this, 30)));
        screen.body.addView(security, AppTheme.lp(-1, -2));
        screen.body.addView(AppTheme.spacer(this, 14));

        Button test = AppTheme.button(this, "检查服务状态", true);
        final Button biometric = AppTheme.button(this,
                BiometricPolicy.protectionAction(biometricEnabled), false);
        Button clear = AppTheme.button(this, "清空基础缓存与封面", false);
        Button switchServer = AppTheme.button(this, "退出登录 / 更换服务器地址", false);
        switchServer.setTextColor(AppTheme.DANGER);
        screen.body.addView(test, AppTheme.lp(-1, AppTheme.dp(this, 50)));
        screen.body.addView(AppTheme.spacer(this, 10));
        screen.body.addView(biometric, AppTheme.lp(-1, AppTheme.dp(this, 50)));
        screen.body.addView(AppTheme.spacer(this, 10));
        screen.body.addView(clear, AppTheme.lp(-1, AppTheme.dp(this, 50)));
        screen.body.addView(AppTheme.spacer(this, 10));
        screen.body.addView(switchServer, AppTheme.lp(-1, AppTheme.dp(this, 50)));
        test.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { showSimpleModule("服务状态", "NAStool 组件健康检查", NastoolRepository.Operation.SERVICES, "services"); }});
        biometric.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleBiometric(); }
        });
        clear.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            resetDownloadPresence();
            cacheStore.clear();
            requestState.nextSearch();
            searchStateStore.clear();
            imageLoader.clearDisk();
            toast("缓存与搜索记录已清空");
        }});
        switchServer.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { confirmLogoutAndChange(); }
        });
    }

    private void toggleBiometric() {
        if (!BiometricHelper.isAvailable(this)) {
            if (secureStore.isBiometricEnabled()) {
                secureStore.setBiometricEnabled(false);
                toast("生物识别验证已关闭");
                showSettings();
            } else {
                Toast.makeText(this, BiometricHelper.unavailableReason(this), Toast.LENGTH_LONG).show();
            }
            return;
        }
        final boolean enable = !secureStore.isBiometricEnabled();
        BiometricHelper.authenticate(this, enable ? "确认开启生物识别登录" : "确认关闭生物识别登录", new BiometricHelper.Callback() {
            @Override public void onSuccess() {
                secureStore.setBiometricEnabled(enable);
                toast(enable ? "生物识别验证已开启" : "生物识别验证已关闭");
                showSettings();
            }
            @Override public void onCancel() {}
            @Override public void onError(String message) { Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show(); }
        });
    }

    private void confirmLogoutAndChange() {
        if (downloadBatch != null || singleDownloadPending) { toast("正在提交下载，请稍候"); return; }
        new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle("退出登录 / 更换地址")
                .setMessage("退出后会保留当前地址和用户名便于修改，但会清除密码、会话和生物识别开关。")
                .setNegativeButton("取消", null)
                .setNeutralButton("清除全部", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        secureStore.clear();
                        finishLogout();
                    }
                })
                .setPositiveButton("退出并换址", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        secureStore.clearPasswordAndBiometric();
                        finishLogout();
                    }
                }).show();
    }

    private void finishLogout() {
        clearBatchSelection();
        resetDownloadPresence();
        requestState.nextSearch();
        searchDraft = null; searchTypeDraft = null; activeSearchResults = null;
        cacheStore.clear();
        searchStateStore.clear();
        apiClient.clearSession();
        currentTop = "search";
        showLogin();
    }

    private void loadGeneric(final NastoolRepository.Operation operation, final JSONObject payload,
                             final String cacheKey, final LinearLayout target, final String mode) {
        genericTargets.put(cacheKey, target);
        String cached = cacheStore.get(cacheKey, CACHE_AGE);
        if (!cached.isEmpty()) renderGeneric(target, cached, mode);
        else showSkeleton(target, "正在从 NAStool 加载…");
        if (appearanceRebuild) return;
        repository.fetch(operation, payload, new NastoolRepository.Callback() {
            @Override public void onResult(NastoolRepository.Result result) {
                if (result.ok) {
                    cacheStore.put(cacheKey, result.body);
                    renderGeneric(genericTargets.get(cacheKey), result.body, mode);
                } else if (cacheStore.get(cacheKey, CACHE_AGE).isEmpty()) {
                    LinearLayout visible = genericTargets.get(cacheKey);
                    visible.removeAllViews(); showError(visible, "数据加载失败", result);
                }
            }
        });
    }

    private void renderGeneric(LinearLayout target, String body, String mode) {
        if(target==null)return;
        target.removeAllViews();
        Object parsed = parseJson(body);
        JSONArray array = findArray(parsed);
        if("brush".equals(mode)){
            boolean insights=parsed instanceof JSONObject&&((JSONObject)parsed).optBoolean("brush_insights");
            if(!insights)target.addView(AppTheme.text(this,"刷流统计未知：服务暂不可用，以下保留原有任务状态。",12,AppTheme.MUTED,false));
            if(array!=null&&array.length()>0){for(int i=0;i<Math.min(array.length(),100);i++)addCard(target,brushInsightCard(asObject(array.opt(i)),insights));return;}
            showEmpty(target,"刷流状态未知","服务端尚未提供可核实的站点统计");return;
        }
        if (array != null && array.length() > 0) {
            int limit = Math.min(array.length(), 100);
            for (int i = 0; i < limit; i++) addCard(target, mediaCard(asObject(array.opt(i)), false));
            return;
        }
        if (parsed instanceof JSONObject) {
            JSONObject object = unwrapObject((JSONObject) parsed);
            if (object != null && object.length() > 0) {
                renderObjectSummary(target, object, mode);
                return;
            }
        }
        showEmpty(target, "暂无数据", "服务器已连接，但当前模块没有返回记录");
    }

    private LinearLayout brushInsightCard(JSONObject site,boolean measured){
        LinearLayout card=AppTheme.card(this);card.setTag("brush-insight-card");
        card.addView(AppTheme.text(this,nonEmpty(first(site,"name","site","task_name"),"刷流站点"),15,AppTheme.TEXT,true));
        String state=measured?BrushInsights.state(site):nonEmpty(first(site,"status"),"状态未知");
        TextView stateView=AppTheme.text(this,state,12,AppTheme.MUTED,false);stateView.setPadding(0,AppTheme.dp(this,6),0,AppTheme.dp(this,8));card.addView(stateView);
        TextView metrics=AppTheme.text(this,BrushInsights.compact(site),12,AppTheme.TEXT,false);metrics.setTag("brush-insight-metrics");metrics.setLineSpacing(AppTheme.dp(this,5),1);card.addView(metrics);
        Button explanation=segmentButton("查看统计说明",false);explanation.setOnClickListener(v->showResultDialog("刷流统计说明",BrushInsights.summary(site)));card.addView(explanation,AppTheme.lp(-1,AppTheme.dp(this,48)));
        if(!measured&&!first(site,"quality").isEmpty())card.addView(AppTheme.text(this,first(site,"quality"),11,AppTheme.MUTED,false));
        return card;
    }

    private LinearLayout mediaCard(JSONObject item, boolean torrent) {
        LinearLayout card = AppTheme.card(this);
        LinearLayout row = AppTheme.row(this);
        card.addView(row, AppTheme.lp(-1, -2));
        boolean posterLayout = !torrent && AppTheme.poster(this);
        if (posterLayout) { row.setOrientation(LinearLayout.VERTICAL); addPoster(row, item, -1, 180); }
        else if (!poster(item).isEmpty() && !(torrent && AppTheme.compact(this))) addPoster(row, item, torrent ? 60 : 72, torrent ? 76 : 102);
        LinearLayout info = AppTheme.column(this);
        LinearLayout.LayoutParams ip = posterLayout ? AppTheme.lp(-1, -2) : AppTheme.weighted(1, -2);
        if (!posterLayout && !poster(item).isEmpty() && !(torrent && AppTheme.compact(this))) ip.setMargins(AppTheme.dp(this, 13), 0, 0, 0);
        row.addView(info, ip);
        String title = nonEmpty(first(item, "title", "name", "media_name", "torrent_name", "site_name", "task_name", "query_name"), "未命名项目");
        TextView titleView = AppTheme.text(this, title, 15, AppTheme.TEXT, true);
        titleView.setMaxLines(2);
        titleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(titleView, AppTheme.lp(-1, -2));
        info.addView(AppTheme.spacer(this, 7));
        String meta = joinMeta(item, new String[]{"year", "type", "site", "site_name", "size", "seeders", "peers", "state", "status", "progress", "episodes", "quality"});
        if (meta.isEmpty()) meta = compactJson(item);
        TextView subtitle = AppTheme.text(this, meta, 12, AppTheme.MUTED, false);
        subtitle.setMaxLines(2);
        subtitle.setLineSpacing(0, 1.15f);
        info.addView(subtitle, AppTheme.lp(-1, -2));
        String badgeText = first(item, "type", "state", "status", "site");
        String promotion = torrent ? promotionLabel(item) : "";
        if ((torrent || posterLayout) && (!badgeText.isEmpty() || !promotion.isEmpty())) {
            card.addView(AppTheme.spacer(this, 10));
            LinearLayout badges = AppTheme.row(this);
            card.addView(badges, AppTheme.lp(-1, AppTheme.dp(this, 29)));
            if (!badgeText.isEmpty()) {
                badges.addView(AppTheme.chip(this, badgeText, stateColor(badgeText)), AppTheme.lp(-2, -1));
            }
            if (!promotion.isEmpty()) {
                TextView promo = AppTheme.chip(this, promotion, promotionColor(promotion));
                LinearLayout.LayoutParams pp = AppTheme.lp(-2, -1);
                pp.setMargins(AppTheme.dp(this, badgeText.isEmpty() ? 0 : 8), 0, 0, 0);
                badges.addView(promo, pp);
            }
        }
        return card;
    }

    private static String factorText(JSONObject item, boolean upload) {
        return first(item, upload ? new String[]{"uploadvalue", "uploadvolumefactor", "upload_volume_factor", "upload_factor"}
                : new String[]{"downloadvalue", "downloadvolumefactor", "download_volume_factor", "download_factor"});
    }

    private String promotionLabel(JSONObject item) {return Promotion.of(item).label;}

    private double factor(JSONObject item, boolean upload, double fallback) {
        String value = factorText(item, upload);
        try { return value.isEmpty() ? fallback : Double.parseDouble(value); }
        catch (Exception ignored) { return fallback; }
    }

    private boolean near(double left, double right) { return Math.abs(left - right) < .001d; }

    private int promotionColor(String promotion) {
        return promotion.contains("FREE") ? AppTheme.SUCCESS : promotion.contains("2X") ? AppTheme.WARNING : AppTheme.CYAN;
    }

    private void renderObjectSummary(LinearLayout target, JSONObject object, String mode) {
        Iterator<String> keys = object.keys();
        int count = 0;
        while (keys.hasNext() && count < 40) {
            String key = keys.next();
            Object value = object.opt(key);
            if (value instanceof JSONObject || value instanceof JSONArray) continue;
            LinearLayout line = AppTheme.card(this);
            LinearLayout row = AppTheme.row(this); line.addView(row, AppTheme.lp(-1, AppTheme.dp(this, 48)));
            String label = humanKey(key);
            row.addView(AppTheme.text(this, label, 13, AppTheme.MUTED, false), AppTheme.weighted(1, -1));
            TextView val = AppTheme.text(this, String.valueOf(value), 15, statusColor(String.valueOf(value)), true);
            val.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            row.addView(val, AppTheme.lp(-2, -1));
            addCard(target, line);
            count++;
        }
        if (count == 0) showEmpty(target, "已连接", "模块返回了结构化数据，但暂无可展示字段");
    }

    private void addPoster(LinearLayout parent, JSONObject item, int width, int height) {
        String url = poster(item);
        if (url.isEmpty()) return;
        ImageView image = new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(AppTheme.shape(AppTheme.SURFACE_2, 10, this));
        image.setClipToOutline(true);
        parent.addView(image, AppTheme.lp(width < 0 ? width : AppTheme.dp(this, width), AppTheme.dp(this, height)));
        imageLoader.load(url, image);
    }

    private boolean beginSearch(String keyword,String label,LinearLayout target){
        if(searchBusy){toast("当前搜索进行中，请稍候，不必重复点击");return false;}
        if(downloadBatch!=null||singleDownloadPending){toast("正在提交下载，请稍候");return false;}
        resetBatchViews();
        partialSearchBody="";partialSearchMedia=null;searchDisplayLimit=80;expandedVersions.clear();
        searchBusy=true;searchStarted=android.os.SystemClock.elapsedRealtime();pendingSearchKeyword=keyword;pendingSearchLabel=label;
        if(searchDraft!=null)((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(searchDraft.getWindowToken(),0);
        showSearchProgress(target);searchClock.removeCallbacks(clockTick);searchClock.post(clockTick);return true;
    }
    private void showSearchProgress(LinearLayout target){
        target.removeAllViews();LinearLayout card=AppTheme.card(this);ProgressBar spinner=new ProgressBar(this);card.addView(spinner,AppTheme.lp(AppTheme.dp(this,28),AppTheme.dp(this,28)));
        TextView title=AppTheme.text(this,pendingSearchLabel,15,AppTheme.TEXT,true);title.setPadding(0,AppTheme.dp(this,12),0,AppTheme.dp(this,8));card.addView(title);
        card.addView(AppTheme.text(this,pendingSearchKeyword,13,AppTheme.MUTED,false));searchElapsed=AppTheme.text(this,"已等待 0 秒",12,AppTheme.MUTED,false);searchElapsed.setTag("search-elapsed");searchElapsed.setPadding(0,AppTheme.dp(this,10),0,0);card.addView(searchElapsed);
        Button stop=AppTheme.button(this,"停止搜索",false);stop.setTag("stop-search");stop.setOnClickListener(v->stopSearch());card.addView(stop,AppTheme.lp(-1,AppTheme.dp(this,48)));target.addView(card);com.cloudcoco.mteam.UiMotion.enter(card);
    }
    private void renderSiteProgress(LinearLayout target,String body){
        JSONObject data=parseObject(body);JSONArray sites=data.optJSONArray("sites");if(sites==null)return;
        StringBuilder summary=new StringBuilder();
        for(int i=0;i<sites.length();i++){JSONObject site=sites.optJSONObject(i);if(site==null)continue;
            if(summary.length()>0)summary.append("  ·  ");String state=site.optString("state");
            summary.append(site.optString("name")).append(" ").append("pending".equals(state)?"查询中":"error".equals(state)?"读取失败":"empty".equals(state)?"未返回资源":site.optInt("count")+" 条");if(!site.optString("warning").isEmpty())summary.append("（").append(site.optString("warning")).append("）");}
        TextView status=AppTheme.text(this,summary.toString(),12,AppTheme.MUTED,false);status.setTag("search-site-progress");status.setPadding(0,AppTheme.dp(this,8),0,AppTheme.dp(this,8));target.addView(status);
        if(data.optBoolean("interrupted")||data.optJSONArray("data")==null||data.optJSONArray("data").length()==0){String message=data.optString("message");if(!message.isEmpty())target.addView(AppTheme.text(this,message,12,AppTheme.MUTED,false));}
    }
    private static final class SearchAnchor {String key;int top,y;}
    private ScrollView searchScroll(View view){if(view==null)return null;android.view.ViewParent p=view.getParent();while(p instanceof View){if(p instanceof ScrollView)return (ScrollView)p;p=p.getParent();}return null;}
    private void searchCards(View v,java.util.List<View> cards){if(v.getTag(com.nasdownload.app.R.id.search_resource_identity) instanceof String)cards.add(v);if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)searchCards(((ViewGroup)v).getChildAt(i),cards);}
    private SearchAnchor captureSearchAnchor(View target){
        SearchAnchor anchor=new SearchAnchor();ScrollView scroll=searchScroll(target);if(scroll==null)return anchor;anchor.y=scroll.getScrollY();
        java.util.List<View> cards=new java.util.ArrayList<>();searchCards(target,cards);int[] origin=new int[2];scroll.getLocationOnScreen(origin);
        for(View card:cards){int[] pos=new int[2];card.getLocationOnScreen(pos);if(pos[1]+card.getHeight()>origin[1]){anchor.key=(String)card.getTag(com.nasdownload.app.R.id.search_resource_identity);anchor.top=pos[1]-origin[1];break;}}return anchor;
    }
    private void restoreSearchAnchor(SearchAnchor anchor,View target){
        ScrollView scroll=searchScroll(target);if(scroll==null)return;
        scroll.post(()->{java.util.List<View> cards=new java.util.ArrayList<>();searchCards(target,cards);int[] origin=new int[2];scroll.getLocationOnScreen(origin);
            if(anchor.key!=null)for(View card:cards)if(anchor.key.equals(card.getTag(com.nasdownload.app.R.id.search_resource_identity))){int[] pos=new int[2];card.getLocationOnScreen(pos);scroll.scrollBy(0,pos[1]-origin[1]-anchor.top);return;}scroll.scrollTo(0,anchor.y);});
    }
    private void renderPartialSearch(LinearLayout target){
        if(partialSearchBody.isEmpty()||partialSearchMedia==null)return;
        View old=target.findViewWithTag("partial-search-results");
        SearchAnchor anchor=captureSearchAnchor(target);
        if(old!=null)target.removeView(old);
        LinearLayout rows=AppTheme.column(this);rows.setTag("partial-search-results");target.addView(rows);
        renderTorrentSearchResults(rows,partialSearchMedia,partialSearchBody);
        // The back action must not cancel a pending query or permit a duplicate.
        if(rows.getChildCount()>0)rows.getChildAt(0).setVisibility(View.GONE);
        restoreSearchAnchor(anchor,target);
    }
    private void returnToSearchInput(String keyword,String type,String message){
        searchStateStore.showInput(keyword,type);if(searchDraft!=null)searchDraft.setText(keyword);searchTypeDraft=new String[]{normalizeMediaType(type)};
        partialSearchBody="";partialSearchMedia=null;
        if("search".equals(currentTop)){showSearch();if(activeSearchResults!=null)showEmpty(activeSearchResults,message,"关键词已保留，可直接重新搜索");}toast(message);
    }
    private void stopSearch(){if(!searchBusy)return;requestState.nextSearch();repository.cancelSearch();finishSearch();returnToSearchInput(pendingSearchKeyword,searchTypeDraft==null?searchStateStore.type():searchTypeDraft[0],"搜索已停止");}
    private void finishSearch(){searchBusy=false;searchClock.removeCallbacks(clockTick);searchElapsed=null;}
    private void showSearchFailure(LinearLayout target,String title,NastoolRepository.Result result,Runnable retry){
        target.removeAllViews();showError(target,title,result);Button button=AppTheme.button(this,"重新搜索",false);button.setOnClickListener(v->retry.run());target.addView(button,AppTheme.lp(-1,AppTheme.dp(this,48)));
        Button edit=AppTheme.button(this,"修改关键词",false);edit.setOnClickListener(v->{searchStateStore.showMediaStage();showSearch();});target.addView(edit,AppTheme.lp(-1,AppTheme.dp(this,48)));
    }

    private void showSkeleton(LinearLayout target, String message) {
        target.removeAllViews();
        LinearLayout banner = AppTheme.card(this);
        LinearLayout row = AppTheme.row(this);
        ProgressBar progress = new ProgressBar(this); progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(AppTheme.PRIMARY));
        row.addView(progress, AppTheme.lp(AppTheme.dp(this, 32), AppTheme.dp(this, 32)));
        TextView text = AppTheme.text(this, message, 13, AppTheme.MUTED, false);
        LinearLayout.LayoutParams p = AppTheme.weighted(1, AppTheme.dp(this, 42)); p.setMargins(AppTheme.dp(this, 12), 0, 0, 0);
        row.addView(text, p); banner.addView(row, AppTheme.lp(-1, AppTheme.dp(this, 42)));
        target.addView(banner, AppTheme.lp(-1, AppTheme.dp(this, 74)));
        for (int i = 0; i < 3; i++) {
            Space card = new Space(this); card.setBackground(AppTheme.shape(AppTheme.SURFACE, 20, this));
            LinearLayout.LayoutParams cp = AppTheme.lp(-1, AppTheme.dp(this, 94)); cp.setMargins(0, AppTheme.dp(this, 6), 0, AppTheme.dp(this, 6));
            target.addView(card, cp);
        }
    }

    private void showEmpty(LinearLayout target, String title, String subtitle) {
        target.removeAllViews();
        LinearLayout empty = AppTheme.card(this); empty.setGravity(Gravity.CENTER);
        TextView icon = AppTheme.text(this, "○", 28, AppTheme.MUTED, false); icon.setGravity(Gravity.CENTER);
        empty.addView(icon, AppTheme.lp(-1, AppTheme.dp(this, 48)));
        TextView t = AppTheme.text(this, title, 16, AppTheme.TEXT, true); t.setGravity(Gravity.CENTER);
        empty.addView(t, AppTheme.lp(-1, AppTheme.dp(this, 34)));
        TextView s = AppTheme.text(this, subtitle, 12, AppTheme.MUTED, false); s.setGravity(Gravity.CENTER);
        empty.addView(s, AppTheme.lp(-1, AppTheme.dp(this, 34)));
        target.addView(empty, AppTheme.lp(-1, AppTheme.dp(this, 150)));
    }

    private void showError(LinearLayout target, String title, NastoolRepository.Result result) {
        LinearLayout card = AppTheme.card(this);
        card.setBackground(AppTheme.shape(AppTheme.SURFACE, 20, this));
        card.addView(AppTheme.text(this, title, 16, AppTheme.DANGER, true), AppTheme.lp(-1, AppTheme.dp(this, 34)));
        TextView message = AppTheme.text(this, result.message, 12, AppTheme.TEXT, false); message.setLineSpacing(0, 1.2f);
        card.addView(message, AppTheme.lp(-1, -2));
        card.addView(AppTheme.spacer(this, 10));
        TextView detail = AppTheme.text(this, "兼容接口尝试" + attemptSummary(result), 11, AppTheme.MUTED, false);
        detail.setLineSpacing(0, 1.18f); detail.setTextIsSelectable(true);
        card.addView(detail, AppTheme.lp(-1, -2));
        target.addView(card, AppTheme.lp(-1, -2));
    }

    private void addCard(LinearLayout parent, View card) {
        LinearLayout.LayoutParams params = AppTheme.lp(-1, -2);
        params.setMargins(0, 0, 0, AppTheme.dp(this, SuiteTheme.get(this).gap));
        parent.addView(card, params);
    }

    private TextView sectionTitle(String title, String trailing) {
        String value = title + "\n" + trailing;
        SpannableString styled = new SpannableString(value);
        int detailStart = title.length() + 1;
        styled.setSpan(new ForegroundColorSpan(AppTheme.MUTED), detailStart, value.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        styled.setSpan(new RelativeSizeSpan(.78f), detailStart, value.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView view = AppTheme.text(this, "", 16, AppTheme.TEXT, true);
        view.setText(styled);
        view.setLineSpacing(AppTheme.dp(this, 3), 1f);
        return view;
    }

    private String shortServer() {
        String value = apiClient.getBaseUrl().replace("https://", "").replace("http://", "");
        return value.length() > 28 ? value.substring(0, 28) + "…" : value;
    }

    private String attemptSummary(NastoolRepository.Result result) {
        if (result.attempts == null || result.attempts.isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        int start = Math.max(0, result.attempts.size() - 5);
        for (int i = start; i < result.attempts.size(); i++) out.append("\n• ").append(result.attempts.get(i));
        return out.toString();
    }

    private Object parseJson(String text) {
        try { return new JSONTokener(text).nextValue(); } catch (Exception ignored) { return null; }
    }

    private JSONObject parseObject(String text) {
        try { return new JSONObject(text); } catch (Exception ignored) { return new JSONObject(); }
    }

    private String mediaCacheKey(String keyword, String type) {
        return "search.media." + normalizeMediaType(type) + "." + keyword.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeMediaType(String raw) {
        String value = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (value.contains("anime") || value.contains("动漫") || value.contains("动画")) return "anime";
        if (value.equals("tv") || value.contains("电视剧") || value.contains("剧集") || value.contains("series")) return "tv";
        return "movie";
    }

    private String mediaTypeLabel(String type) {
        if ("tv".equals(type)) return "电视剧";
        if ("anime".equals(type)) return "动漫";
        return "电影";
    }

    private JSONArray findArray(Object value) {
        if (value instanceof JSONArray) return (JSONArray) value;
        if (!(value instanceof JSONObject)) return null;
        JSONObject object = (JSONObject) value;
        String[] preferred = {"result", "data", "list", "items", "Items", "results", "torrents", "downloads", "medias", "subscriptions", "sites", "tasks", "records", "history"};
        for (String key : preferred) {
            Object child = object.opt(key);
            if (child instanceof JSONArray) return (JSONArray) child;
        }
        for (String key : preferred) {
            Object child = object.opt(key);
            if (child instanceof JSONObject) {
                JSONArray nested = findArray(child);
                if (nested != null) return nested;
            }
        }
        return null;
    }

    private JSONArray findTorrentArray(Object value) {
        JSONArray output = new JSONArray();
        collectTorrentItems(value, output);
        if (output.length() > 0) return output;
        return findArray(value);
    }

    private void collectTorrentItems(Object value, JSONArray output) {
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            JSONArray direct = object.optJSONArray("torrent_list");
            if (direct != null) {
                for (int i = 0; i < direct.length(); i++) {
                    Object valueItem=direct.opt(i);
                    if(valueItem instanceof JSONObject)try{
                        JSONObject copy=new JSONObject(valueItem.toString());
                        if(first(copy,"site","site_name").isEmpty())copy.put("site",first(object,"site","site_name"));
                        output.put(copy);
                    }catch(Exception ignored){output.put(valueItem);}else output.put(valueItem);
                }
                return;
            }
            Iterator<String> keys = object.keys();
            while (keys.hasNext()) collectTorrentItems(object.opt(keys.next()), output);
        } else if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            for (int i = 0; i < array.length(); i++) collectTorrentItems(array.opt(i), output);
        }
    }

    private JSONObject unwrapObject(JSONObject object) {
        for (String key : new String[]{"result", "data", "status", "system"}) {
            if (object.opt(key) instanceof JSONObject) return (JSONObject) object.opt(key);
        }
        return object;
    }

    private JSONObject asObject(Object value) {
        if (value instanceof JSONObject) return (JSONObject) value;
        JSONObject wrapper = new JSONObject();
        try { wrapper.put("title", String.valueOf(value)); } catch (Exception ignored) {}
        return wrapper;
    }

    private static String first(JSONObject object, String... keys) {
        for (String key : keys) {
            Object value = object.opt(key);
            if (value != null && value != JSONObject.NULL) {
                String text = String.valueOf(value).trim();
                if (!text.isEmpty() && !"null".equalsIgnoreCase(text)) return text;
            }
        }
        return "";
    }

    private String poster(JSONObject object) {
        String value = first(object, "image", "poster", "poster_url", "poster_path", "cover", "backdrop");
        if (value.startsWith("//")) return (apiClient.getBaseUrl().startsWith("https") ? "https:" : "http:") + value;
        if (value.startsWith("/")) return apiClient.getBaseUrl() + value;
        return value;
    }

    private String joinMeta(JSONObject object, String[] keys) {
        StringBuilder out = new StringBuilder();
        for (String key : keys) {
            String value = first(object, key);
            if (value.isEmpty()) continue;
            if (out.length() > 0) out.append("  ·  ");
            out.append(value);
        }
        return out.toString();
    }

    private String compactJson(JSONObject object) {
        Iterator<String> keys = object.keys();
        StringBuilder out = new StringBuilder();
        int count = 0;
        while (keys.hasNext() && count < 4) {
            String key = keys.next(); Object value = object.opt(key);
            if (value instanceof JSONObject || value instanceof JSONArray || value == null) continue;
            if (out.length() > 0) out.append("  ·  ");
            out.append(humanKey(key)).append(' ').append(value); count++;
        }
        return out.toString();
    }

    private String humanKey(String key) {
        if ("download_speed".equals(key)) return "下载速度";
        if ("upload_speed".equals(key)) return "上传速度";
        if ("version".equals(key)) return "版本";
        if ("status".equals(key)) return "状态";
        if ("total".equals(key) || "count".equals(key)) return "总数";
        if ("running".equals(key)) return "运行中";
        return key.replace('_', ' ');
    }

    private float parseProgress(JSONObject item) {
        String raw = first(item, "progress", "percent", "completion").replace("%", "");
        try {
            float value = Float.parseFloat(raw);
            if (value > 0 && value <= 1) value *= 100;
            return Math.max(0, Math.min(100, value));
        } catch (Exception ignored) { return 0; }
    }

    private boolean isVisibleDownloadTask(JSONObject item) {
        String raw = first(item, "state", "status").toLowerCase(Locale.ROOT);
        if (raw.contains("upload") || raw.contains("seed") || raw.contains("complete")) return false;
        return parseProgress(item) < 100f || raw.contains("download") || raw.contains("pauseddl")
                || raw.contains("stop") || raw.contains("queue") || raw.contains("stall")
                || raw.contains("meta") || raw.contains("check");
    }

    private boolean isPausedState(String state) {
        String lower = state == null ? "" : state.toLowerCase(Locale.ROOT);
        return lower.contains("stop") || lower.contains("pause") || lower.contains("暂停");
    }

    private String downloadStateLabel(String state) {
        String raw = state == null ? "" : state.trim();
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("pause") || lower.contains("stop") || lower.contains("暂停")) return "已暂停";
        if (lower.contains("queue") || lower.contains("排队")) return "排队等待";
        if (lower.contains("stall") || lower.contains("meta") || lower.contains("connect") || lower.contains("等待连接")) return "等待连接";
        if (lower.contains("check") || lower.contains("校验")) return "校验中";
        if (lower.contains("error") || lower.contains("fail") || lower.contains("错误") || lower.contains("失败")) return "下载错误";
        if (lower.contains("download") || lower.contains("forceddl") || lower.contains("下载")) return "正在下载";
        return raw.isEmpty() ? "正在下载" : raw;
    }

    private boolean matchesBrushFilter(JSONObject item, String filter) {
        if ("all".equals(filter)) return true;
        String state = first(item, "state", "status", "category").toLowerCase(Locale.ROOT);
        if ("downloading".equals(filter)) return state.contains("download") || state.contains("下载中") || state.contains("forceddl");
        if ("connecting".equals(filter)) return state.contains("stall") || state.contains("connect") || state.contains("等待连接") || state.contains("metadl");
        return state.contains("queue") || state.contains("排队") || state.contains("paused") || state.contains("waiting");
    }

    private String brushFilterLabel(String filter) {
        if ("downloading".equals(filter)) return "正在下载";
        if ("connecting".equals(filter)) return "等待连接";
        if ("queued".equals(filter)) return "排队等待";
        return "全部刷流任务";
    }

    private int stateColor(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.contains("error") || lower.contains("fail") || lower.contains("失败") || lower.contains("离线")) return AppTheme.DANGER;
        if (lower.contains("queue") || lower.contains("wait") || lower.contains("等待") || lower.contains("暂停")) return AppTheme.WARNING;
        if (lower.contains("run") || lower.contains("active") || lower.contains("下载") || lower.contains("在线") || lower.contains("ok")) return AppTheme.SUCCESS;
        return AppTheme.PRIMARY;
    }

    private int statusColor(String value) { return stateColor(value); }

    private int moreIconResource(String key) {
        if ("recent".equals(key)) return R.drawable.nas_ic_nav_download;
        if ("sites".equals(key)) return R.drawable.nas_ic_more_sites;
        if ("organize".equals(key)) return R.drawable.nas_ic_more_organize;
        if ("services".equals(key)) return R.drawable.nas_ic_more_status;
        if ("subscriptions".equals(key) || "brush".equals(key)) return R.drawable.nas_ic_nav_automation;
        return R.drawable.nas_ic_more_settings;
    }

    private String nonEmpty(String value, String fallback) { return value == null || value.trim().isEmpty() ? fallback : value; }
    @Override protected void onDestroy(){if(repository!=null){repository.cancelSearch();repository.closeMetadata();}if(activeSearchDetail!=null)activeSearchDetail.dismiss();if(searchPreviews!=null)searchPreviews.close();if(imageLoader!=null)imageLoader.close();searchClock.removeCallbacks(clockTick);presenceClock.removeCallbacksAndMessages(null);presenceViews.clear();presenceTarget=null;super.onDestroy();}
    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_SHORT).show(); }
    private void showResultDialog(String title, String message) { new com.cloudcoco.mteam.SuiteDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("知道了", null).show(); }
}


