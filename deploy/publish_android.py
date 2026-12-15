"""Publish a verified standalone Android release. Safe to resume a draft, never replaces assets."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import time

from check_android import APP, ROOT, audit_source, verify, version

REPO = "cloudcocozh/nas-download"
URL = f"https://github.com/{REPO}.git"
PAGES = ("README.md", "README.en.md")
CHANGES = ("android/app/src/suite/", "android/app/build.gradle", *PAGES)


def run(*cmd):
    print(">",*cmd[:3],flush=True)
    return subprocess.check_output(cmd,cwd=ROOT,encoding='utf-8',errors='strict').strip()


def require(condition,reason):
    if not condition:
        raise SystemExit(reason)


def digest(p):
    return 'sha256:'+hashlib.sha256(p.read_bytes()).hexdigest()


def update_readme(name):
    for filename in PAGES:
        file = ROOT / filename
        text = file.read_text('utf-8')
        text = re.sub(r'(Android \[)\d+\.\d+\.\d+(\])',rf'\g<1>{name}\2',text)
        text = re.sub(r'(/releases/(?:tag|download)/v)\d+\.\d+\.\d+(?![0-9-])',rf'\g<1>{name}',text)
        text = re.sub(r'Nas-Download-Standalone-\d+\.\d+\.\d+\.apk',f'Nas-Download-Standalone-{name}.apk',text)
        if file.read_text('utf-8')!=text:
            file.write_text(text,encoding='utf-8',newline='\n')


def public_changes():
    require(not run('git','diff','--cached','--name-only'),"Unrelated staged changes; review them first")
    changed = run('git','status','--porcelain','--untracked-files=all').splitlines()
    for line in changed:
        path = line[3:] if line[:2] in (' M','??',' D') else line[2:].strip()
        require(path.startswith(CHANGES[0]) or path in CHANGES[1:],f"Review independent change: {path}")
    if changed:
        run('git','add','--',*CHANGES)


def publish(tools,output,prepared):
    os.environ.update(GIT_TERMINAL_PROMPT='0',GH_PROMPT_DISABLED='1')
    code,name = version()
    tag = 'v'+name
    audit_source()
    apk = APP/'build/outputs/apk/release/app-release.apk'
    verify(apk,tools)
    require(run('git','remote','get-url','--push','origin')==URL,"Unexpected push URL")
    require(run('git','branch','--show-current')=='main',"Expected main")
    require(run('gh','api','repos/'+REPO,'--jq','.id')=='1408265510',"Unexpected GitHub repository")
    output.mkdir(parents=True,exist_ok=True)
    package = output/f'Nas-Download-Standalone-{name}.apk'
    checksum = package.with_suffix('.sha256')
    shutil.copyfile(apk,package)
    checksum.write_text(f"{digest(package)[7:]}  {package.name}\n",encoding='ascii',newline='\n')
    update_readme(name)
    if not prepared:
        public_changes()
        if run('git','diff','--cached','--name-only'):
            run('git','commit','-m',f'Release public Android {name} ({code})')
    require(not run('git','status','--porcelain'),"Public checkout has uncommitted changes")
    commit = run('git','rev-parse','HEAD')
    if run('git','tag','--list',tag):
        require(run('git','rev-list','-n','1',tag)==commit,"Tag already attached to another commit")
    else:
        run('git','tag',tag,commit)
    run('git','push','--atomic','origin','HEAD:refs/heads/main','refs/tags/'+tag)
    refs = run('git','ls-remote','origin','refs/heads/main','refs/tags/'+tag).splitlines()
    require(len(refs)==2 and all(r.split()[0]==commit for r in refs),"Remote verification failed")
    title = f'Nas Download {name} · Android 公开版'
    notes = ROOT/'docs'/('RELEASE_'+name.replace('.','_')+'.md')
    release = ['gh','release']
    tags = json.loads(run(*release,'list','--repo',REPO,'--limit','100','--json','tagName'))
    if not any(r['tagName']==tag for r in tags):
        args = ['--notes-file',str(notes)] if notes.exists() else ['--generate-notes']
        run(*release,'create',tag,'--repo',REPO,'--draft','--verify-tag','--target',commit,'--title',title,*args)

    def metadata():
        return json.loads(run(*release,'view',tag,'--repo',REPO,'--json','isDraft,assets,url'))

    def matches(file,meta):
        asset=next((x for x in meta['assets'] if x['name']==file.name),None)
        if asset is None:
            return False
        require(asset.get('digest')==digest(file) and asset['size']==file.stat().st_size,
                f'Existing file differs or upload incomplete: {file.name}')
        return True

    current = metadata()
    for file in (package,checksum):
        if not matches(file,current):
            require(current['isDraft'],"Refusing to edit a published release")
            run(*release,'upload',tag,str(file),'--repo',REPO)
    current = metadata()
    require(all(matches(f,current) for f in (package,checksum)),"Verify draft assets")
    if current['isDraft']:
        # A failed check is recoverable by rerunning this command after fixing CI.
        for _ in range(24):
            checks=json.loads(run('gh','run','list','--repo',REPO,'--commit',commit,'--json','databaseId,status,conclusion,workflowName'))
            checks=[x for x in checks if x['workflowName']=='Source checks']
            if checks and all(x['status']=='completed' for x in checks):
                require(all(x['conclusion']=='success' for x in checks),"GitHub source checks failed")
                break
            time.sleep(10)
        else:
            raise SystemExit("Waiting for GitHub checks; draft retained")
        run(*release,'edit',tag,'--repo',REPO,'--target',commit,'--draft=false','--latest')
    final=metadata()
    require(not final['isDraft'] and all(matches(f,final) for f in (package,checksum)),"Release not verified")
    print(final['url'],commit,flush=True)


if __name__ == '__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--tools',type=Path,required=True)
    parser.add_argument('--output',type=Path,required=True)
    parser.add_argument('--prepared',action='store_true',help='Use a clean already-committed import')
    args=parser.parse_args()
    publish(args.tools.resolve(),args.output.resolve(),args.prepared)
