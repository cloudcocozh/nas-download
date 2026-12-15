"""Import an Android client release into the public standalone app. No local settings."""
import argparse
import re
from pathlib import Path
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / 'android/app'
DEST = APP / 'src/suite'
ANDROID = 'http://schemas.android.com/apk/res/android'
ET.register_namespace('android', ANDROID)


def change(text, before, after):
    if before not in text:
        raise ValueError(f'Source layout changed near {before[:40]}')
    return text.replace(before, after, 1)


def adapt(file, text):
    name = file.name
    text = re.sub(r'com\.cloudcoco\.mteam\.R(?=[.;])', 'com.nasdownload.app.R', text)
    if 'package com.cloudcoco.mteam;' in text and re.search(r'(?<!\.)\bR\.', text):
        text = text.replace('package com.cloudcoco.mteam;', 'package com.cloudcoco.mteam;\nimport com.nasdownload.app.R;')
    if file.parent.name == 'mteam' and name in ('ApiClient.java', 'SuiteNavigation.java'):
        fallback = 'https://unconfigured.invalid' if name == 'ApiClient.java' else ''
        text, count = re.subn(r'DEFAULT_ORIGIN = "[^"]*";', f'DEFAULT_ORIGIN = "{fallback}";', text)
        if count != 1:
            raise ValueError('Check server defaults')
    if name == 'SuiteActivity.java':
        text = change(text, 'onBackPressed() { moveTaskToBack(true); }', 'onBackPressed() { finish(); }')
        text = re.sub(r'\.setMessage\("本版本直接覆盖旧 SSH App.*?"\)',
                      '.setMessage("此模式需要兼容的 HTTPS 移动服务。点下载连接自己的服务端，搜索和 SSH 需分别配置。独立版请返回上一页。")', text)
    if name == 'MainActivity.java' and file.parent.name == 'nasssh':
        text, count = re.subn(r'p\.put\("user", "[^"]*"\);\s*p\.put\("port", \d+\);\s*p\.put\("tls", \w+\);',
                              'p.put("user", "");\n      p.put("port", 22);\n      p.put("tls", false);', text)
        if count != 1:
            raise ValueError('Review SSH fallback')
    if name == 'SshService.java':
        text = text.replace('"CloudCoco:SSH"', '"NasDownload:SSH"')
    if name == 'ApiClient.java':
        text = text.replace('CloudCoco-NAS/2.0', 'NasDownload')
    if name == 'MainActivity.java' and file.parent.name == 'mteam':
        text = change(text, '\n    loadBootstrap();', '\n    if ("unconfigured.invalid".equals(api.origin.host())) login(); else loadBootstrap();')
        text = change(text, 'host.setText(api.origin.toString());', 'host.setHint("https://nas.example.org");\n    if (!"unconfigured.invalid".equals(api.origin.host())) host.setText(api.origin.toString());')
    if name == 'SettingsActivity.java':
        text = change(text, 'NasRoute.eligible(api.origin)?"DX4600":api.origin.host()', 'api.origin.host()')
    if name == 'HomeOverview.java':
        text = change(text, 'NasRoute.eligible(api.origin)?"DX4600":"NAS"', '"NAS"')
        text = change(text, 'HomeOverview(Activity a){', '''private final StandaloneHome standalone;
  HomeOverview(Activity a){this(a,null);}
  HomeOverview(Activity a, StandaloneHome bridge){''')
        text = change(text, 'super(a);owner=a;', 'super(a);standalone=bridge;owner=a;')
        text = change(text, 'transfers=new HomeTransferPager(a,current,downloaders);',
                      'transfers=new HomeTransferPager(a,current,standalone==null?downloaders:standalone.ratesPage(cardHeight));')
        text = change(text, 'footer.addView(section(a,"站点动态"', '''if(standalone!=null){
      footer.addView(section(a,"站点动态","管理",standalone.actions::sites),new FrameLayout.LayoutParams(-1,-2));
      footer.addView(transfers.controls(),new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
      addView(footer);addView(standalone.sites);return;
    }
    footer.addView(section(a,"站点动态"''')
        text = change(text, 'private void openMain(String hash){', '''private void openMain(String hash){
    if(standalone!=null){standalone.actions.tasks("all");return;}''')
        text = change(text, 'private void device(){', '''private void device(){
    if(standalone!=null){standalone.summary();return;}''')
        text = change(text, 'void pullRefresh(java.util.function.Consumer<ReadResult> done){', '''void pullRefresh(java.util.function.Consumer<ReadResult> done){
    if(standalone!=null){standalone.actions.refresh(ok->done.accept(ok?ReadResult.OK:ReadResult.FAILED));return;}''')
        text = change(text, 'private void renderJobs(JSONArray rows){', '''void standaloneSnapshot(JSONArray rows,int total,double rx,double tx,String label){
    renderJobs(rows);count.setText(total<0?"—":String.valueOf(total));
    speedLabel(down,rx,21,11);speedLabel(up,tx,21,11);connection.setText(label);
    if(total<0)empty("无法读取任务 · 点击重试",()->standalone.actions.refresh(ok->{}));
  }
  private void renderJobs(JSONArray rows){''')
        text = change(text, 'empty("暂无下载中的任务 · 查看全部   ›",()->SuiteNavigation.downloads(owner,"1"));', 'empty("暂无下载中的任务 · 查看全部   ›",()->openMain(null));')
        text = change(text, 'content.setOnClickListener(v->openMain(item.optString("hash")));', 'content.setOnClickListener(v->{if(standalone==null)openMain(item.optString("hash"));else standalone.actions.detail(item);});')
        text = change(text, 'private void pause(JSONObject task){','private void pause(JSONObject task){\n    if(standalone!=null){standalone.actions.pause(task);return;}')
    return text


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('android', type=Path)
    args = parser.parse_args()
    base = args.android / 'app/src/main'
    gradle = (args.android / 'app/build.gradle').read_text('utf-8')
    version = re.search(r"versionName '(\d+\.\d+\.\d+)'", gradle)[1]
    code = re.search(r'versionCode (\d+)', gradle)[1]
    files = {}
    for folder, suffixes in [('java',{'.java'}),('res',{'.xml','.jpg','.webp','.png'}),('assets',{'.js','.css','.txt','.html'})]:
        for f in (base/folder).rglob('*'):
            if not f.is_file() or f.suffix not in suffixes:
                continue
            if f.is_symlink() or base.resolve() not in f.resolve().parents:
                raise ValueError('Unexpected linked source')
            if f.name == 'NasRoute.java':
                continue
            data = f.read_bytes()
            if folder == 'java':
                data = adapt(f,data.decode('utf-8-sig').replace('\r\n','\n')).encode('utf-8')
            files[f.relative_to(base)] = data
    files[Path('assets/ssh-defaults.json')] = b'{}\n'
    manifest = ET.parse(base/'AndroidManifest.xml')
    app = manifest.find('application')
    app.set('{%s}usesCleartextTraffic'%ANDROID,'true')  # standalone UrlPolicy limits HTTP to private endpoints
    for node in app:
        name = node.get('{%s}name'%ANDROID,'')
        if name.startswith('.'):
            node.set('{%s}name'%ANDROID,'com.cloudcoco.mteam'+name)
        if name == '.SuiteActivity':
            node.set('{%s}exported'%ANDROID,'false')
            node.remove(node.find('intent-filter'))
    entry = ET.SubElement(app,'activity',{'{%s}name'%ANDROID:'com.nasdownload.app.MainActivity','{%s}exported'%ANDROID:'true'})
    intent = ET.SubElement(entry,'intent-filter')
    for kind,key in [('action','android.intent.action.MAIN'),('category','android.intent.category.LAUNCHER')]:
        ET.SubElement(intent,kind,{'{%s}name'%ANDROID:key})
    ET.indent(manifest)
    files[Path('AndroidManifest.xml')] = ET.tostring(manifest.getroot(),encoding='utf-8')+b'\n'
    for f in DEST.rglob('*'):
        if f.is_file() and f.relative_to(DEST) not in files:
            raise ValueError(f'Review obsolete generated source {f}')
    for path, data in files.items():
        out = DEST/path
        out.parent.mkdir(parents=True,exist_ok=True)
        if not out.exists() or out.read_bytes()!=data:
            out.write_bytes(data)
    build = APP/'build.gradle'
    current = build.read_text(encoding='utf-8')
    old = re.search(r"versionCode (\d+); versionName '([^']+)'",current)
    if int(code)<int(old[1]):
        raise ValueError('Refusing to downgrade the public version')
    build.write_text(current.replace(old[0],f"versionCode {code}; versionName '{version}'"),encoding='utf-8',newline='\n')
    print(f'Prepared public Android {version} ({code}), {len(files)} source and asset files')


if __name__ == '__main__':
    main()
