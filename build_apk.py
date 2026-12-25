# SPDX-License-Identifier: GPL-3.0-only
"""Compile offline with Android SDK tools, JDK 17+ and Python 3.9+."""
import os
import re
import shutil
import subprocess
import tempfile
import zipfile
from pathlib import Path

root = Path(__file__).resolve().parent
src = root / 'app/src/main'
sdk = Path(os.environ['ANDROID_HOME'])
tools = sdk / 'build-tools' / '36.0.0'
platform = sdk / 'platforms/android-35/android.jar'
jdk = Path(os.environ['JAVA_HOME']) / 'bin'
key = Path.home() / '.android/debug.keystore'
gradle = (root / 'app/build.gradle').read_text(encoding='utf-8')
version = re.search(r"(?m)^\s*versionName\s+'([^']+)'", gradle)[1]
code = re.search(r"(?m)^\s*versionCode\s+(\d+)", gradle)[1]
output = root / f'Kadr-AI-{version}.apk'
if not key.is_file():
    raise SystemExit('Existing signing keystore required: ' + str(key))


def run(*args):
    env = os.environ.copy()
    env['JAVA_TOOL_OPTIONS'] = '-Xms8m -Xmx384m -XX:+UseSerialGC -XX:ActiveProcessorCount=2'
    subprocess.run(list(map(str, args)), check=True, env=env)


with tempfile.TemporaryDirectory(dir=os.environ.get("KADR_BUILD_TEMP") or root) as tmp:
    work = Path(tmp)
    classes = work / 'classes'
    classes.mkdir()
    ocr = root/'app/libs/tesseract4android-4.9.0.aar'
    ort=root/'app/libs/ort.aar'
    runtime=work/'ort.jar'
    with zipfile.ZipFile(ort) as aar:
        runtime.write_bytes(aar.read('classes.jar'))
    with zipfile.ZipFile(ocr) as aar:
        aar.extract('classes.jar', work)
    library = work/'classes.jar'
    manifest = (src / 'AndroidManifest.xml').read_text(encoding='utf-8')
    manifest = manifest.replace('${applicationId}', 'app.kadrai')
    manifest = manifest.replace('<manifest ', '<manifest package="app.kadrai" ', 1)
    (work / 'AndroidManifest.xml').write_text(manifest, encoding='utf-8')
    run(tools/'aapt2.exe', 'compile', '--dir', src/'res', '-o', work/'res.zip')
    run(tools/'aapt2.exe', 'link', '-I', platform, '--manifest', work/'AndroidManifest.xml',
        '--min-sdk-version', 28, '--target-sdk-version', 35, '--version-code', code,
        '--version-name', version, '-A', src/'assets', '--java', work, '-o', work/'app.apk', work/'res.zip')
    run(jdk/'javac', '-encoding', 'UTF-8', '-source', 8, '-target', 8, '-bootclasspath',
        str(tools/'core-lambda-stubs.jar') + os.pathsep + str(platform), '-classpath', str(library)+os.pathsep+str(runtime),
        '-d', classes, *src.rglob('*.java'), *work.rglob('R.java'))
    run(jdk/'jar', 'cf', work/'app.jar', '-C', classes, '.')
    run(jdk/'java', '-cp', tools/'lib/d8.jar', 'com.android.tools.r8.D8',
        '--lib', platform, '--min-api', 28, '--output', work, work/'app.jar', library, runtime)
    with zipfile.ZipFile(work/'packed.apk', 'w', compression=zipfile.ZIP_DEFLATED) as apk:
        with zipfile.ZipFile(work/'app.apk') as resources:
            for entry in resources.infolist():
                apk.writestr(entry.filename, resources.read(entry), compress_type=entry.compress_type)
        apk.write(work/'classes.dex', 'classes.dex')
        for dep in (ocr,ort):
            with zipfile.ZipFile(dep) as aar:
                for name in aar.namelist():
                    if name.startswith('jni/') and name.endswith('.so'):
                        apk.writestr('lib/'+name[4:], aar.read(name))
    run(tools/'zipalign.exe', '-f', 4, work/'packed.apk', work/'aligned.apk')
    signer = [jdk/'java', '-jar', tools/'lib/apksigner.jar']
    run(*signer, 'sign', '--ks', key, '--ks-key-alias', 'androiddebugkey',
        '--ks-pass', 'pass:android', '--v4-signing-enabled', 'false',
        '--out', work/'signed.apk', work/'aligned.apk')
    run(*signer, 'verify', '--verbose', work/'signed.apk')
    shutil.copyfile(work/'signed.apk', output)
    if os.environ.get('KADR_DEVICE_CLASSES'):
        shutil.copyfile(work/'app.jar', os.environ['KADR_DEVICE_CLASSES'])
print(output)
