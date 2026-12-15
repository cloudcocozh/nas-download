package com.cloudcoco.nasssh;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.drawable.ColorDrawable;
import android.os.*;
import android.security.keystore.*;
import android.util.Base64;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import com.jcraft.jsch.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import org.json.*;
import com.cloudcoco.mteam.SuiteTheme;

public class MainActivity extends Activity {
  // Same package/UID as SSH 0.4.3: retain its private ciphertext and Keystore key in place.
  private static final String PREFERENCES = "MainActivity";
  private static final String KEY_ALIAS = "profiles";
  private SharedPreferences preferences(){return getSharedPreferences(PREFERENCES,MODE_PRIVATE);}
  private final Handler ui = new Handler(Looper.getMainLooper());
  private WebView terminal;
  private TextView status;
  private LinearLayout root;
  private LinearLayout suiteNavigation;
  private LinearLayout suiteHeader;
  private String appearanceSignature = "";
  private JSONArray profiles = new JSONArray();
  private int selected = 0;
  private boolean configLoadFailed;
  private Spinner hosts;
  private volatile SshService ssh;
  private boolean bound, destroyed, viewAttached, notificationPending, reconnectAfterPermission;
  private final SshService.Listener sessionView=new SshService.Listener(){
    public void snapshot(String text,String history){ui.post(()->{
      if(destroyed||terminal==null||!unlocked)return;
      state(text);
      if(ssh!=null)terminal.evaluateJavascript("setHost("+JSONObject.quote(ssh.name())+","+JSONObject.quote(ssh.user())+","+JSONObject.quote(ssh.host())+")",null);
      terminal.evaluateJavascript("syncSession("+JSONObject.quote(history)+")",null);
    });}
    public void output(String text){MainActivity.this.output(text);}
    public void status(String text){MainActivity.this.state(text);}
    public boolean trust(String message,int token){return MainActivity.this.trust(message,token);}
  };
  private final ServiceConnection serviceConnection=new ServiceConnection(){
    public void onServiceConnected(ComponentName name,IBinder binder){
      ssh=((SshService.LocalBinder)binder).service();attachSession();startDefault();
    }
    public void onServiceDisconnected(ComponentName name){ssh=null;viewAttached=false;state("后台连接服务已结束 · 请重新打开应用");}
  };
  private void attachSession(){if(ssh!=null&&opened&&unlocked&&!viewAttached){viewAttached=true;ssh.attach(sessionView);ssh.resize(cols,rows);}}
  private void detachSession(){if(ssh!=null&&viewAttached)ssh.detach(sessionView);viewAttached=false;}
  private boolean opened = false;
  private volatile boolean unlocked = false;
  private boolean authBusy=false, foreground=false, credentialFlow=false;
  private final ArrayList<AlertDialog> visibleDialogs=new ArrayList<>();
  private Runnable authSuccess;
  private android.os.CancellationSignal authCancel;

  private int cols = 80, rows = 24;

  @Override
  public void onCreate(Bundle state) {
    SuiteTheme.prepare(this);
    super.onCreate(state);
    unlocked=!preferences().getBoolean("appLock",false);
    SuiteTheme.applyWindow(this);
    try { Security.removeProvider("BC"); Security.addProvider(new org.bouncycastle.jce.provider.BouncyCastleProvider()); load(); }
    catch(Exception e){configLoadFailed=true;toast("原 SSH 配置读取失败，已保留原始数据；请勿卸载应用或清除数据");}
    root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(SuiteTheme.get(this).bg);setContentView(root);root.setVisibility(unlocked?View.VISIBLE:View.INVISIBLE);applyPrivacy();
    root.setOnApplyWindowInsetsListener((v,i)->{root.setPadding(0,i.getSystemWindowInsetTop(),0,i.getSystemWindowInsetBottom());return i;});
    status=new TextView(this);hosts=new com.cloudcoco.mteam.SuiteSpinner(this);refresh();
    terminal=new WebView(this);terminal.setBackgroundColor(SuiteTheme.get(this).bg);
    terminal.getSettings().setJavaScriptEnabled(true);terminal.getSettings().setAllowFileAccess(false);terminal.getSettings().setAllowContentAccess(false);terminal.getSettings().setBlockNetworkLoads(true);
    terminal.addJavascriptInterface(new Bridge(),"Android");
    terminal.setWebViewClient(new WebViewClient(){
      public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
      public void onPageFinished(WebView v,String url){
        applyAppearance(true);
        applyUiSettings();
        if(!opened){opened=true;attachSession();if(unlocked)startDefault();}
      }
    });
    root.addView(terminal,new LinearLayout.LayoutParams(-1,0,1));terminal.loadUrl("file:///android_asset/terminal.html");
    applyAppearance(true);
    bound=bindService(new Intent(this,SshService.class),serviceConnection,BIND_AUTO_CREATE);
  }

  private AlertDialog.Builder dialogBuilder(){return new com.cloudcoco.mteam.SuiteDialog.Builder(this){@Override public AlertDialog create(){AlertDialog d=super.create();visibleDialogs.add(d);d.setOnDismissListener(x->visibleDialogs.remove(d));d.setOnShowListener(x->styleDialog(d));return d;}};}

  private static String color(int value){int alpha=android.graphics.Color.alpha(value);if(alpha==255)return String.format(Locale.ROOT,"#%06x",value&0xffffff);return String.format(Locale.ROOT,"#%02x%02x%02x%02x",android.graphics.Color.red(value),android.graphics.Color.green(value),android.graphics.Color.blue(value),alpha);}
  private void applyAppearance(boolean force){
    if(root==null)return;
    String next=SuiteTheme.signature(this);
    if(!force&&next.equals(appearanceSignature))return;
    appearanceSignature=next;
    SuiteTheme.prepare(this);
    SuiteTheme.applyWindow(this);
    SuiteTheme.Palette palette=SuiteTheme.get(this);
    root.setBackground(SuiteTheme.backdrop(this));
    if(suiteHeader!=null)root.removeView(suiteHeader);
    suiteHeader=SuiteTheme.header(this,SuiteTheme.text(this,"终端",19,palette.ink),this::onBackPressed,null);root.addView(suiteHeader,0);
    if(suiteNavigation!=null)root.removeView(suiteNavigation);
    suiteNavigation=SuiteTheme.navigation(this,"ssh");
    root.addView(suiteNavigation,new LinearLayout.LayoutParams(-1,-2));
    if(terminal!=null){
      terminal.setBackgroundColor(palette.bg);
      try{
        JSONObject theme=new JSONObject().put("style",palette.style).put("skin",palette.skin).put("dark",palette.dark)
            .put("bg",color(palette.bg)).put("surface",color(palette.surface)).put("surface2",color(palette.surface2))
            .put("ink",color(palette.ink)).put("muted",color(palette.muted)).put("accent",color(palette.accent)).put("onAccent",color(palette.onAccent))
            .put("border",color(palette.border)).put("danger",color(palette.danger)).put("success",color(palette.success))
            .put("radius",palette.radius).put("gap",palette.gap);
        terminal.evaluateJavascript("if(window.applySuiteAppearance)applySuiteAppearance("+theme+")",null);
      }catch(JSONException impossible){throw new IllegalStateException(impossible);}
    }
    for(AlertDialog dialog:new ArrayList<>(visibleDialogs))styleDialog(dialog);
  }
  private void styleDialog(AlertDialog dialog){
    if(dialog.getWindow()==null)return;
    SuiteTheme.Palette palette=SuiteTheme.get(this);
    dialog.getWindow().setBackgroundDrawable(SuiteTheme.shape(this,palette.surface,palette.radius));
    styleNative(dialog.getWindow().getDecorView(),palette);
  }
  private void styleNative(View view,SuiteTheme.Palette palette){
    if(view instanceof TextView){
      TextView text=(TextView)view;
      int ink=text.getTextSize()/getResources().getDisplayMetrics().scaledDensity<=12?palette.muted:palette.ink;
      text.setTextColor(new ColorStateList(new int[][]{new int[]{android.R.attr.state_enabled},new int[]{}},new int[]{ink,palette.muted}));
      text.setHintTextColor(palette.muted);
    }
    if(view instanceof Button&&!(view instanceof CompoundButton)){
      Button button=(Button)view;
      if(button.getTag()==null||!button.getTag().toString().startsWith("suite-dialog-choice-"))com.cloudcoco.mteam.ActionButtons.apply(button,button.getId()==android.R.id.button1);
    }
    if(view instanceof CompoundButton){
      ColorStateList tint=new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{palette.accent,palette.muted});
      ((CompoundButton)view).setButtonTintList(tint);
      if(view instanceof Switch){((Switch)view).setThumbTintList(tint);((Switch)view).setTrackTintList(ColorStateList.valueOf(palette.border));}
    }
    if(view instanceof EditText)view.setBackgroundTintList(ColorStateList.valueOf(palette.accent));
    if(view instanceof Spinner){((Spinner)view).setPopupBackgroundDrawable(new ColorDrawable(palette.surface));view.setBackgroundTintList(ColorStateList.valueOf(palette.accent));}
    if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;if(!(view instanceof Spinner)&&view.getBackground()!=null)view.setBackgroundTintList(ColorStateList.valueOf(palette.surface));for(int i=0;i<group.getChildCount();i++)styleNative(group.getChildAt(i),palette);}
  }
  private ArrayAdapter<String> themedAdapter(String[] values){
    return new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,values){
      private View tint(View view){SuiteTheme.Palette p=SuiteTheme.get(MainActivity.this);styleNative(view,p);view.setBackgroundColor(p.surface);return view;}
      @Override public View getView(int position,View reused,ViewGroup parent){return tint(super.getView(position,reused,parent));}
      @Override public View getDropDownView(int position,View reused,ViewGroup parent){return tint(super.getDropDownView(position,reused,parent));}
    };
  }
  private void startDefault(){
    if(!unlocked||!opened||ssh==null)return;
    if(configLoadFailed){state("原 SSH 配置无法解密，已保留数据，请勿卸载或清除数据");return;}
    attachSession();
    // Unlocking must never replace a live or pending SSH session.
    if(ssh.attempted())return;
    if(preferences().getBoolean("autoConnect",true)&&profiles.length()>0)connect();
    else state("未连接 · 请在设置中配置密码或私钥并连接");
  }
  private void applyPrivacy(){
    if(!unlocked||!preferences().getBoolean("screenshots",true))getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
  }
  private void applyUiSettings(){if(terminal!=null){terminal.evaluateJavascript("setAutoCopy("+preferences().getBoolean("autoCopy",true)+")",null);terminal.evaluateJavascript("setFontSize("+preferences().getInt("fontSize",12)+")",null);}}
  private void toggleSetting(LinearLayout box,String title,String key,boolean fallback){
    Switch sw=new Switch(this);sw.setText(title);sw.setPadding(0,18,0,18);sw.setChecked(preferences().getBoolean(key,fallback));box.addView(sw);
    sw.setOnCheckedChangeListener((v,on)->{preferences().edit().putBoolean(key,on).apply();applyPrivacy();applyUiSettings();});
  }
  private void showSettings(){
    ScrollView scroll=new ScrollView(this);LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(32,12,32,24);scroll.addView(box);
    TextView heading=new TextView(this);heading.setText("安全与使用偏好");heading.setTextSize(18);box.addView(heading);
    Button appearance=new Button(this);appearance.setText("全局外观 · 风格与日夜模式");box.addView(appearance);appearance.setOnClickListener(v->com.cloudcoco.mteam.SuiteNavigation.settings(this));
    Switch lock=new Switch(this);lock.setText("指纹 / 人脸 / 锁屏密码解锁");lock.setPadding(0,22,0,22);lock.setChecked(preferences().getBoolean("appLock",false));box.addView(lock);
    lock.setOnClickListener(v->{boolean desired=lock.isChecked();lock.setChecked(!desired);authenticate(()->{preferences().edit().putBoolean("appLock",desired).apply();lock.setChecked(desired);toast(desired?"应用锁已开启，下次打开需验证":"应用锁已关闭");});});
    TextView note=new TextView(this);note.setText("从原 SSH 应用直接升级会沿用本机已保存的主机、密码或私钥。全新安装需手动配置。系统解锁不替代服务器认证。");note.setTextSize(12);box.addView(note);
    toggleSetting(box,"返回应用时再次验证（保持 SSH 连接）","backgroundVerify",false);
    toggleSetting(box,"解锁后自动连接上次主机","autoConnect",true);
    toggleSetting(box,"自动复制最新执行结果","autoCopy",true);
    toggleSetting(box,"允许截图（解锁后）","screenshots",true);
    TextView size=new TextView(this);size.setText("终端字号");box.addView(size);Spinner font=new com.cloudcoco.mteam.SuiteSpinner(this);font.setAdapter(themedAdapter(new String[]{"小 · 12","标准 · 14","大 · 16","特大 · 18"}));font.setSelection(Math.max(0,Math.min(3,(preferences().getInt("fontSize",12)-12)/2)));box.addView(font);
    font.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int n,long id){preferences().edit().putInt("fontSize",12+n*2).apply();applyUiSettings();}});
    AlertDialog dialog=dialogBuilder().setTitle("设置").setView(scroll).setPositiveButton("完成",null).create();
    String[] labels={"编辑当前 SSH 主机","添加 SSH 主机","切换主机并连接","重新连接","断开连接"};
    for(int n=0;n<labels.length;n++){final int action=n;Button b=new Button(this);b.setText(labels[n]);box.addView(b);b.setOnClickListener(v->{dialog.dismiss();if(action==0)edit(false);if(action==1)edit(true);if(action==3)connect();if(action==4)disconnect();if(action==2){String[] names=new String[profiles.length()];for(int i=0;i<names.length;i++)names[i]=profiles.optJSONObject(i).optString("name")+" · "+profiles.optJSONObject(i).optString("host");dialogBuilder().setTitle("选择 SSH 主机").setItems(names,(d,w)->{selected=w;refresh();connect();}).show();}});}
    dialog.show();
  }
  private void authenticate(Runnable success){
    if(authBusy)return;
    KeyguardManager km=(KeyguardManager)getSystemService(KEYGUARD_SERVICE);
    if(!km.isDeviceSecure()){toast("请先在手机系统设置中启用锁屏密码或指纹");if(!unlocked)lockedScreen();return;}
    authBusy=true;authSuccess=success;
    if(Build.VERSION.SDK_INT<28){deviceCredential();return;}
    android.hardware.biometrics.BiometricPrompt.Builder builder=new android.hardware.biometrics.BiometricPrompt.Builder(this).setTitle("解锁 Nas Download").setSubtitle("验证后访问你的 SSH 主机");
    if(Build.VERSION.SDK_INT>=30)builder.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG|android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL);
    else if(Build.VERSION.SDK_INT>=29)builder.setDeviceCredentialAllowed(true);
    else builder.setNegativeButton("使用锁屏密码",getMainExecutor(),(d,w)->deviceCredential());
    authCancel=new android.os.CancellationSignal();
    builder.build().authenticate(authCancel,getMainExecutor(),new android.hardware.biometrics.BiometricPrompt.AuthenticationCallback(){
      public void onAuthenticationSucceeded(android.hardware.biometrics.BiometricPrompt.AuthenticationResult r){authBusy=false;Runnable next=authSuccess;authSuccess=null;if(next!=null)next.run();}
      public void onAuthenticationError(int code,CharSequence message){
        if(credentialFlow)return;
        if(Build.VERSION.SDK_INT==28&&(code==1||code==11||code==12)){deviceCredential();return;}
        authBusy=false;authSuccess=null;toast(message.toString());if(!unlocked&&foreground)lockedScreen();
      }
    });
  }
  private void deviceCredential(){
    Intent intent=((KeyguardManager)getSystemService(KEYGUARD_SERVICE)).createConfirmDeviceCredentialIntent("解锁 Nas Download","使用手机锁屏密码");
    if(intent==null){authBusy=false;authSuccess=null;toast("手机未设置锁屏密码");return;}
    credentialFlow=true;startActivityForResult(intent,902);
  }
  @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==902){credentialFlow=false;authBusy=false;Runnable next=authSuccess;authSuccess=null;if(result==RESULT_OK&&next!=null)next.run();else if(!unlocked)ui.post(this::lockedScreen);}}
  private void unlockApp(){unlocked=true;root.setVisibility(View.VISIBLE);applyPrivacy();startDefault();}
  private void lockedScreen(){if(isFinishing()||authBusy)return;dialogBuilder().setTitle("SSH 已锁定").setMessage("验证手机机主后继续").setCancelable(false).setPositiveButton("解锁",(d,w)->authenticate(this::unlockApp)).setNegativeButton("退出",(d,w)->finish()).show();}
  @Override protected void onResume(){super.onResume();applyAppearance(false);foreground=true;attachSession();resumePendingConnect();if(unlocked){root.setVisibility(View.VISIBLE);applyPrivacy();}else if(!authBusy)authenticate(this::unlockApp);}
  @Override public void onConfigurationChanged(Configuration configuration){super.onConfigurationChanged(configuration);applyAppearance(false);}
  @Override protected void onPause(){super.onPause();foreground=false;if(!authBusy&&preferences().getBoolean("appLock",false)){getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);root.setVisibility(View.INVISIBLE);}}
  @Override protected void onStop(){super.onStop();foreground=false;detachSession();if(!authBusy&&preferences().getBoolean("appLock",false)&&preferences().getBoolean("backgroundVerify",false)){unlocked=false;for(AlertDialog d:new ArrayList<>(visibleDialogs))d.dismiss();root.setVisibility(View.INVISIBLE);applyPrivacy();}}

  private LinearLayout row(LinearLayout parent) {
    LinearLayout l = new LinearLayout(this);
    parent.addView(l);
    return l;
  }

  private void button(LinearLayout l, String label, Runnable r) {
    Button b = new Button(this);
    b.setText(label);
    b.setTextSize(12);
    b.setMinWidth(0);
    b.setMinimumWidth(0);
    com.cloudcoco.mteam.ActionButtons.apply(b,false);
    l.addView(
        b,
        new LinearLayout.LayoutParams(-2, (int) (48 * getResources().getDisplayMetrics().density)));
    b.setOnClickListener(v -> r.run());
  }

  private void toast(String s) {
    ui.post(() -> Toast.makeText(this, s, Toast.LENGTH_LONG).show());
  }

  private void state(String s) {
    ui.post(() -> { status.setText(s); if(terminal!=null)terminal.evaluateJavascript("setConnection("+JSONObject.quote(s)+")",null); });
  }

  private void output(String s) {
    ui.post(
        () -> {
          if (terminal != null)
            terminal.evaluateJavascript("output(" + JSONObject.quote(s) + ")", null);
        });
  }

  private void refresh() {
    ArrayList<String> labels = new ArrayList<>();
    for (int i = 0; i < profiles.length(); i++) {
      JSONObject p = profiles.optJSONObject(i);
      labels.add(p.optString("name") + " · " + p.optString("host"));
    }
    ArrayAdapter<String> a = themedAdapter(labels.toArray(new String[0]));
    hosts.setAdapter(a);
    selected=Math.max(0,Math.min(selected,profiles.length()-1));
    if(!configLoadFailed)preferences().edit().putInt("selected",selected).apply();
    if (profiles.length() > 0) hosts.setSelection(selected);
  }

  private void load() throws Exception {
    String encrypted = preferences().getString("profiles", null);
    if (encrypted != null) profiles = new JSONArray(decrypt(encrypted));
    selected=Math.max(0,Math.min(preferences().getInt("selected",0),profiles.length()-1));
    if (encrypted == null) {
      // New installs require a deliberate first connection; upgrades retain old defaults/settings.
      if(!preferences().contains("autoConnect"))preferences().edit().putBoolean("autoConnect",false).commit();
      JSONObject defaults = SshDefaults.profile(this);
      if (defaults != null) {
        profiles = new JSONArray();
        profiles.put(defaults);
        save();
        return;
      }
      JSONObject p = new JSONObject();
      p.put("name", "我的 NAS");
      p.put("host", "");
      p.put("user", "");
      p.put("port", 22);
      p.put("tls", false);
      profiles.put(p);
    }
  }

  private SecretKey key(boolean create) throws Exception {
    KeyStore k = KeyStore.getInstance("AndroidKeyStore");
    k.load(null);
    if (!k.containsAlias(KEY_ALIAS)) {
      if(!create)throw new GeneralSecurityException("原 SSH 加密密钥不可用");
      KeyGenerator g = KeyGenerator.getInstance("AES", "AndroidKeyStore");
      g.init(
          new KeyGenParameterSpec.Builder(
                  KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
              .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
              .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
              .build());
      g.generateKey();
    }
    return (SecretKey) k.getKey(KEY_ALIAS, null);
  }

  private String encrypt(String s) throws Exception {
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.ENCRYPT_MODE, key(true));
    return Base64.encodeToString(c.getIV(), 2)
        + ":"
        + Base64.encodeToString(c.doFinal(s.getBytes(StandardCharsets.UTF_8)), 2);
  }

  private String decrypt(String s) throws Exception {
    String[] a = s.split(":");
    Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
    c.init(Cipher.DECRYPT_MODE, key(false), new GCMParameterSpec(128, Base64.decode(a[0], 2)));
    return new String(c.doFinal(Base64.decode(a[1], 2)), StandardCharsets.UTF_8);
  }

  private void save() throws Exception {
    if(configLoadFailed)throw new IOException("原 SSH 配置不可覆盖");
    JSONArray disk = new JSONArray(profiles.toString());
    for (int i = 0; i < disk.length(); i++) {
      JSONObject p = disk.getJSONObject(i);
      if (!p.optBoolean("remember")) {
        p.remove("password");
        p.remove("privateKey");
        p.remove("passphrase");
      }
    }
    if (!preferences().edit().putString("profiles", encrypt(disk.toString())).commit())
      throw new IOException("保存失败");
  }

  private EditText field(LinearLayout box, String label, String value, boolean secret) {
    TextView t = new TextView(this);
    t.setText(label);
    box.addView(t);
    EditText e = new EditText(this);
    e.setText(value);
    e.setTextSize(14);
    if (secret) e.setInputType(129);
    else e.setSingleLine(true);
    box.addView(e);
    return e;
  }

  private void edit(boolean fresh) {
    if(configLoadFailed){toast("原 SSH 配置读取失败，已保留数据，暂不能覆盖主机配置");return;}
    JSONObject p = fresh ? new JSONObject() : profiles.optJSONObject(selected);
    if (p == null) {
      edit(true);
      return;
    }
    final int index = selected;
    if(!unlocked)return;
    ScrollView sc = new ScrollView(this);
    LinearLayout box = new LinearLayout(this);
    box.setOrientation(LinearLayout.VERTICAL);
    box.setPadding(24, 12, 24, 12);
    sc.addView(box);
    EditText name = field(box, "主机名称", p.optString("name", "我的 NAS"), false),
        host = field(box, "SSH 地址 / 域名（不含协议和路径）", p.optString("host"), false),
        port = field(box, "SSH 端口", p.optString("port", "22"), false),
        user = field(box, "SSH 用户名", p.optString("user"), false),
        password = field(box, "登录密码", p.optString("password"), true),
        priv = field(box, "私钥文本（OpenSSH / PEM，可粘贴）", p.optString("privateKey"), true),
        pass = field(box, "私钥口令（如果有）", p.optString("passphrase"), true);
    Spinner mode=new com.cloudcoco.mteam.SuiteSpinner(this);
    mode.setAdapter(themedAdapter(new String[]{"普通 SSH（默认端口 22）","SSH over TLS","SSH over WebSocket TLS（现有 NAS）"}));
    mode.setSelection(!p.optBoolean("tls")?0:p.optString("wsPath").isEmpty()?1:2);box.addView(mode);
    EditText wsPath=field(box,"WebSocket 路径（仅第三种模式）",p.optString("wsPath","/nas-ssh/"),false);
    Spinner auth=new com.cloudcoco.mteam.SuiteSpinner(this);auth.setAdapter(themedAdapter(new String[]{"密码认证","私钥认证"}));
    auth.setSelection(p.optString("auth",p.optString("privateKey").isEmpty()?"password":"key").equals("password")?0:1);box.addView(auth);
    auth.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> a){}public void onItemSelected(android.widget.AdapterView<?> a,View v,int n,long id){password.setEnabled(n==0);priv.setEnabled(n==1);pass.setEnabled(n==1);}});
    priv.setSingleLine(false);
    priv.setMinLines(3);
    priv.setMaxLines(5);
    CheckBox remember = new CheckBox(this);
    remember.setText("在本机加密保存密码 / 私钥");
    remember.setChecked(p.optBoolean("remember"));
    box.addView(remember);
    TextView hint = new TextView(this);
    hint.setText("选择密码或私钥认证。普通 SSH 不需要 Funnel。未勾选保存时，凭据只保留至退出应用。地址、用户名和端口始终保存。");
    box.addView(hint);
    AlertDialog d =
        dialogBuilder()
            .setTitle(fresh ? "添加主机" : "编辑主机")
            .setView(sc)
            .setPositiveButton("保存", null)
            .setNegativeButton("取消", null)
            .setNeutralButton(
                fresh ? "帮助" : "删除",
                (a, b) -> {
                  if (!fresh)
                    dialogBuilder()
                        .setMessage("删除此主机配置？")
                        .setPositiveButton(
                            "删除",
                            (x, y) -> {
                              if(index==selected)disconnect();
                              profiles.remove(index);
                              try {
                                save();
                              } catch (Exception e) {
                                toast("保存失败");
                              }
                              refresh();
                            })
                        .setNegativeButton("取消", null)
                        .show();
                  else toast("外网连接需填写可从手机网络访问的 SSH 域名/IP 和端口");
                })
            .create();
    d.setOnShowListener(
        v -> {
            styleDialog(d);
            d.getButton(-1)
                .setOnClickListener(
                    w -> {
                      try {
                        int n = Integer.parseInt(port.getText().toString().trim());
                        String h = host.getText().toString().trim(),
                            u = user.getText().toString().trim();
                        if (n < 1
                            || n > 65535
                            || h.isEmpty()
                            || h.contains("/")
                            || h.contains(" ")
                            || u.isEmpty()) throw new Exception();
                        JSONObject q = new JSONObject();
                        q.put("name", name.getText().toString());
                        q.put("host", h);
                        q.put("port", n);
                        q.put("user", u);
                        q.put("tls", mode.getSelectedItemPosition()!=0);
                        String path=wsPath.getText().toString().trim();
                        if(mode.getSelectedItemPosition()==2&&(!path.startsWith("/")||path.contains(" ")))throw new Exception();
                        q.put("wsPath",mode.getSelectedItemPosition()==2?path:"");
                        q.put("auth",auth.getSelectedItemPosition()==0?"password":"key");


                        q.put("remember", remember.isChecked());
                        q.put(
                            "password", remember.isChecked() ? password.getText().toString() : "");
                        q.put("privateKey", remember.isChecked() ? priv.getText().toString() : "");
                        q.put("passphrase", remember.isChecked() ? pass.getText().toString() : "");
                        if (fresh) {
                          profiles.put(q);
                          selected = profiles.length() - 1;
                        } else profiles.put(index, q);
                        save();
                        q.put("password", password.getText().toString());
                        q.put("privateKey", priv.getText().toString());
                        q.put("passphrase", pass.getText().toString());
                        refresh();
                        d.dismiss();
                      } catch (Exception e) {
                        toast("请检查地址、用户名、端口，或本机存储是否可用");
                      }
                    });});
    d.show();
  }

  private void custom() {
    EditText e = new EditText(this);
    e.setText(preferences().getString("shortcut", ""));
    dialogBuilder()
        .setTitle("自定义命令（点击执行）")
        .setView(e)
        .setPositiveButton(
            "执行",
            (d, w) -> {
              String s = e.getText().toString();
              preferences().edit().putString("shortcut", s).apply();
              send(s + "\r");
            })
        .setNegativeButton("取消", null)
        .show();
  }

  private void disconnect() { if(ssh!=null)ssh.disconnect(); }
  private void connect() {
    if(!unlocked||!foreground)return;
    if(ssh==null){toast("连接服务正在准备，请稍候");return;}
    JSONObject p=profiles.optJSONObject(selected);
    if(p==null){edit(true);return;}
    boolean password=p.optString("auth",p.optString("privateKey").isEmpty()?"password":"key").equals("password");
    if(p.optString(password?"password":"privateKey").isEmpty()){edit(false);toast("请填写密码或私钥");return;}
    if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED
        &&!preferences().getBoolean("notificationAsked",false)){
      preferences().edit().putBoolean("notificationAsked",true).apply();
      notificationPending=true;reconnectAfterPermission=true;
      requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},43);
      return;
    }
    try{attachSession();ssh.connect(p,cols,rows);terminal.evaluateJavascript("setHost("+JSONObject.quote(p.optString("name"))+","+JSONObject.quote(p.optString("user"))+","+JSONObject.quote(p.optString("host"))+")",null);}
    catch(Exception e){state("无法启动后台连接 · "+e.getMessage());}
  }

  private void resumePendingConnect(){if(foreground&&unlocked&&!notificationPending&&reconnectAfterPermission){reconnectAfterPermission=false;connect();}}
  @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){
    super.onRequestPermissionsResult(request,permissions,grants);
    if(request==43){notificationPending=false;resumePendingConnect();}
  }

  private boolean trust(String message, int token) {
    CountDownLatch latch = new CountDownLatch(1);
    boolean[] answer = {false};
    ui.post(
        () -> {
          if (isFinishing() || !foreground || !unlocked || ssh==null || !ssh.current(token)) {
            latch.countDown();
            return;
          }
          dialogBuilder()
              .setTitle("首次连接：核对 NAS 指纹")
              .setMessage(message + "\n\n请与 NAS 上的 SSH 主机公钥指纹核对，一致后再信任。")
              .setPositiveButton(
                  "信任并连接",
                  (d, w) -> {
                    answer[0] = true;
                    latch.countDown();
                  })
              .setNegativeButton("取消", (d, w) -> latch.countDown())
              .setOnCancelListener(d -> latch.countDown())
              .show();
        });
    try {
      return latch.await(90, TimeUnit.SECONDS) && answer[0] && ssh!=null && ssh.current(token);
    } catch (InterruptedException e) {
      return false;
    }
  }

  private void send(String s) {
    if(!unlocked)return;
    if(ssh==null||!ssh.active()){toast("请先连接 NAS");return;}
    ssh.send(s);
  }

  public class Bridge {
    @JavascriptInterface public void clearHistory(){if(ssh!=null)ssh.clearHistory();}
    @JavascriptInterface public void copy(String text,boolean automatic,int requestId){ui.post(()->{
      boolean success=false;
      try {if(unlocked&&foreground&&text!=null&&!text.isEmpty()){
        ((android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("NAS 执行结果",text));success=true;
      }}catch(RuntimeException e){toast("复制失败，请重试");}
      if(terminal!=null)terminal.evaluateJavascript("copyFinished("+requestId+","+success+")",null);
    });}
    @JavascriptInterface public void paste(){ui.post(()->{
      if(!unlocked)return;
      android.content.ClipboardManager c=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
      if(c.hasPrimaryClip()&&c.getPrimaryClip().getItemCount()>0){String text=c.getPrimaryClip().getItemAt(0).coerceToText(MainActivity.this).toString();terminal.evaluateJavascript("pasteText("+JSONObject.quote(text)+")",null);}
    });}
    @JavascriptInterface public void autoCopy(boolean enabled){preferences().edit().putBoolean("autoCopy",enabled).apply();}
    @JavascriptInterface public void settings(){ui.post(()->{if(unlocked)showSettings();});}

    @JavascriptInterface
    public void send(String s) {
      MainActivity.this.send(s);
    }

    @JavascriptInterface
    public void resize(int c, int r) {
      cols = Math.max(10, Math.min(400, c));
      rows = Math.max(4, Math.min(200, r));
      if(ssh!=null)ssh.resize(cols,rows);
    }
  }

  @Override
  public void onBackPressed() {
    com.cloudcoco.mteam.SuiteNavigation.home(this);
  }

  @Override
  protected void onDestroy() {
    if(authCancel!=null)authCancel.cancel();authSuccess=null;
    destroyed=true;detachSession();
    if(bound){unbindService(serviceConnection);bound=false;}
    ssh=null;
    if (terminal != null) {
      terminal.removeJavascriptInterface("Android");
      terminal.destroy();
      terminal = null;
    }
    super.onDestroy();
  }
}
