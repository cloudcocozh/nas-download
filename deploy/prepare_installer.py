"""Use the exact offline installer distributed in the original public APK."""
from hashlib import sha256
from pathlib import Path
import argparse
import zipfile

BASE_APK = '164b8cf366a1326725c19b615b962ad1bd6922f40bd99df4939493368752e6ac'
BUNDLE = 'd0681abb8fe37fd1ff378bb12b4f0c4e83e8faf587c3fbf75eb0e83f2ae89fb1'


def prepare(apk):
    if sha256(apk.read_bytes()).hexdigest() != BASE_APK:
        raise ValueError('Expected the original public v1.3.0-beta.1 APK')
    with zipfile.ZipFile(apk) as archive:
        data = archive.read('assets/installer.bundle')
    if sha256(data).hexdigest() != BUNDLE:
        raise ValueError('Installer integrity check failed')
    target = Path(__file__).resolve().parents[1] / 'android/app/src/main/assets/installer.tar.gz'
    target.parent.mkdir(exist_ok=True, parents=True)
    if not target.is_file() or sha256(target.read_bytes()).hexdigest() != BUNDLE:
        target.write_bytes(data)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('apk', type=Path)
    prepare(parser.parse_args().apk)
