"""Fail closed on installation identity, bundled server and personal defaults."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess
import zipfile
import os

from prepare_installer import BUNDLE

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / 'android/app'
CERT = "8e5ffacf50c467a6156b31e81e33f8573ad53d22ecf9f9ea2328a0f460bfc036"
BLOCK = re.compile(rb"(?i)(?:[\w.-]{1,90}\.ts\.net\b|\b(?:192\.168|100\.(?:6[4-9]|[7-9]\d|1[01]\d|12[0-7])|169\.254)\.\d{1,3}\.\d{1,3}\b|-----BEGIN (?:OPENSSH |RSA |EC |DSA |ENCRYPTED )?PRIVATE KEY-----|github_pat_[a-z0-9_]{20,}|gh[pours]_[a-z0-9]{20,}|(?:api_key|passkey|password|token|apikey)=[a-z0-9_+-]{16,}|(?:https?|ssh)://[^ /'\"<>]{1,60}:[^ /'\"<>]{3,80}@|[a-z]:[\\/]users[\\/]|[a-z]:[\\/]codex[\\/])")
DENY = re.compile(r'(?i)(?:^|/)(?:signing\.properties|local\.properties|\.env[^/]*|\.git|(?:release|debug)\.keystore|[^/]*\.(?:pem|p12|pfx|jks|keystore|key|sqlite\d?|db|log|apk|idsig|hprof))$')


def version():
    return re.search(r"versionCode (\d+); versionName '(\d+\.\d+\.\d+)'",
                     (APP / 'build.gradle').read_text('utf-8')).groups()


def check(name, data):
    # Example text in the independent server form, never a connection default.
    data = data.replace(b'http://192.168.1.10:7120', b'')
    if name.endswith('.dex'):
        # JSch ships algorithm labels as individual NUL-terminated DEX strings.
        data = re.sub(rb'-----BEGIN (?:DSA|RSA|EC) PRIVATE KEY-----\x00', b'', data)
    if DENY.search(name) or BLOCK.search(data):
        raise SystemExit('Refusing personal or sensitive material in ' + name)


def audit_source():
    suite = APP / 'src/suite'
    for f in suite.rglob('*'):
        if f.is_symlink():
            raise SystemExit('Symlink in exported client')
        if f.is_file():
            check(f.relative_to(ROOT).as_posix(), f.read_bytes())
    if json.loads((suite / 'assets/ssh-defaults.json').read_text()) != {}:
        raise SystemExit('SSH settings must be empty')
    terminal = (suite / 'java/com/cloudcoco/nasssh/MainActivity.java').read_text('utf-8')
    if any(f'p.put("{key}", "");' not in terminal for key in ('user','host')):
        raise SystemExit('Unexpected SSH fallback')
    if (suite / 'java/com/cloudcoco/mteam/NasRoute.java').exists():
        raise SystemExit('Do not export a private resolver')
    for f in (APP / 'src/main/java').rglob('*.java'):
        check(f.name, f.read_bytes())
    print('Public source checks passed')


def verify(apk, tools):
    code, name = version()
    def run(program,*args):
        return subprocess.check_output([str(tools / program),*args],encoding='utf-8',errors='replace')
    windows = os.name == 'nt'
    signed = run('apksigner.bat' if windows else 'apksigner','verify','--print-certs',str(apk))
    if re.findall('certificate SHA-256 digest: ([a-f0-9]+)',signed) != [CERT]:
        raise SystemExit('Unexpected Android signing identity')
    manifest = run('aapt.exe' if windows else 'aapt','dump','badging',str(apk))
    if not manifest.startswith(f"package: name='com.nasdownload.app' versionCode='{code}' versionName='{name}'"):
        raise SystemExit('Wrong application identity or version')
    with zipfile.ZipFile(apk) as archive:
        if archive.read('assets/ssh-defaults.json').strip() != b'{}':
            raise SystemExit('Personal defaults present')
        for entry in archive.infolist():
            if entry.filename == 'assets/installer.bundle':
                if hashlib.sha256(archive.read(entry)).hexdigest() != BUNDLE:
                    raise SystemExit('Standalone installer mismatch')
                continue
            check(entry.filename, archive.read(entry))
        if archive.namelist().count('assets/installer.bundle')!=1:
            raise SystemExit('Missing or duplicated installer')
    print('Verified public app',name,'versionCode',code,hashlib.sha256(apk.read_bytes()).hexdigest())


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--apk',type=Path)
    parser.add_argument('--tools',type=Path)
    args = parser.parse_args()
    audit_source()
    if args.apk:
        if not args.tools:
            parser.error('--tools is required for verification')
        verify(args.apk, args.tools)
