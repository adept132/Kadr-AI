# SPDX-License-Identifier: GPL-3.0-only
"""Package a clean checkout. Produces files only, with no publishing or signing."""
from pathlib import Path
import hashlib, json, os, re, shutil, subprocess, sys, tarfile, zipfile

root=Path(__file__).resolve().parents[1]
desktop=Path(os.getenv('KADR_DESKTOP') or root/'windows/standalone/build')
version=re.search(r"versionName '([^']+)'",(root/'app/build.gradle').read_text('utf8'))[1]
prefix=f'Kadr-Windows-{version}'
dest=Path(sys.argv[1]).resolve()
tree=sys.argv[2] if len(sys.argv)>2 else 'HEAD'
def require(ok,msg):
    if not ok: raise SystemExit(msg)
def sha(f):return hashlib.sha256(f.read_bytes()).hexdigest()
def check_zip(path):
    with zipfile.ZipFile(path) as z:require(z.testzip() is None,'Bad archive '+path.name)
def write_sum():
    sums=''.join(f'{sha(f)}  {f.name}\n' for f in sorted(dest.iterdir()) if f.is_file() and f.name!='SHA256SUMS')
    (dest/'SHA256SUMS').write_text(sums,encoding='ascii',newline='\n')
def dependency(url,h):
    name=url.split('/')[-1]
    cache=desktop/'sources'
    cache.mkdir(parents=True,exist_ok=True)
    path=cache/name
    if not path.exists():
        tmp=path.with_suffix('.part')
        subprocess.run(['curl','--proto','=https','--proto-redir','=https','-fsSL','--retry','3',url,'-o',tmp],check=True)
        require(sha(tmp)==h,'Source checksum mismatch '+name)
        tmp.replace(path)
    require(sha(path)==h,'Source checksum mismatch '+name)
    return path

def main():
    require(not dest.exists() or not any(dest.iterdir()),'Choose an empty output folder')
    dest.mkdir(exist_ok=True,parents=True)
    if os.getenv('GITHUB_REF_TYPE')=='tag':
        require(os.environ['GITHUB_REF_NAME']=='v'+version,'Wrong tag')
    output=root/'app/build/outputs/apk/release'
    meta=json.loads((output/'output-metadata.json').read_text('utf8'))
    require(meta['applicationId']=='app.kadrai.stable' and meta['elements'][0]['versionName']==version,'Wrong APK')
    apk=output/'app-release-unsigned.apk'
    check_zip(apk)
    with zipfile.ZipFile(apk) as z:
        for p in (root/'app/src/main/assets').rglob('*'):
            if p.is_file() and ('license' in p.as_posix().lower() or p.name=='NOTICE.txt'):
                require(z.read(p.relative_to(root/'app/src/main').as_posix())==p.read_bytes(),str(p))
    shutil.copyfile(apk,dest/f'Kadr-AI-{version}-UNSIGNED.apk')
    source=dest/f'Kadr-AI-{version}-source.zip'
    subprocess.run(['git','archive','--format=zip','--prefix=Kadr-AI/','-o',source,tree],cwd=root,check=True)
    check_zip(source)
    with zipfile.ZipFile(source) as z:
        for n in z.namelist():
            if n.endswith('/'):continue
            local=(root/n[len('Kadr-AI/'):]).read_bytes()
            require(z.read(n)==local or (b'\0' not in local and local.replace(b'\r\n',b'\n')==z.read(n).replace(b'\r\n',b'\n')),n)
    app=desktop/'out/Kadr'
    for f in ['Kadr.exe','app/kadr.jar','app/Native.exe','notices/LICENSE','notices/THIRD_PARTY_NOTICES.md',
              'runtime/bin/server/jvm.dll','runtime/legal/java.base/LICENSE','runtime/legal/java.base/ASSEMBLY_EXCEPTION',
              'notices/OCR-NOTICES.txt','app/ocr/tesseract.exe','app/ocr/libtesseract55.dll',
              'app/ocr/libleptonica.dll','app/ocr/eng.traineddata','app/ocr/rus.traineddata',
              'notices/JSON-java-LICENSE.txt','notices/rubert-MIT.txt','notices/ort-license.txt',
              'notices/onnxruntime-1.22.0-ThirdPartyNotices.txt','notices/pdfbox-app-3.0.6-NOTICE.txt',
              'notices/pdfbox-app-3.0.6-LICENSE.txt','notices/flatlaf-3.6.1-LICENSE.txt']:
        require((app/f).stat().st_size>0,f)
    for lang in ('rus','eng'):
        name=lang+'.traineddata'
        require(sha(app/'app/ocr'/name)==sha(root/'app/src/main/assets/tessdata'/name),name)
    for dll in ('libgcc_s_seh-1.dll','libgomp-1.dll','libstdc++-6.dll','libwinpthread-1.dll'):
        require((app/'app/ocr'/dll).stat().st_size>0,dll)
    release=(Path(os.getenv('KADR_JDK') or os.environ['JAVA_HOME'])/'release').read_text('utf8')
    require('IMPLEMENTOR_VERSION="Temurin-17.0.19+10"' in release and
            'JAVA_VERSION="17.0.19"' in (app/'runtime/release').read_text('utf8'),'Use the pinned Temurin build')
    require(version in (app/'app/Kadr.cfg').read_text('utf8'),'Wrong desktop version')
    win=dest/(prefix+'-x64.zip')
    with zipfile.ZipFile(win,'w',zipfile.ZIP_DEFLATED) as z:
        for f in sorted(app.rglob('*')):
            if f.is_file():z.write(f,prefix+'/'+f.relative_to(app).as_posix())
    check_zip(win)
    deps=dest/(prefix+'-dependency-sources.zip')
    with zipfile.ZipFile(deps,'w',zipfile.ZIP_DEFLATED) as z:
        for line in (root/'scripts/sources.sha256').read_text('utf8').splitlines():
            h,url=line.split()
            f=dependency(url,h)
            if f.name.endswith('.jar'):
                check_zip(f)
                require((app/('notices/'+f.name.replace('-sources.jar','-COPYING.txt'))).is_file(),f.name)
            else:
                with tarfile.open(f) as tar:require(tar.next() is not None,f.name)
            z.write(f,f.name)
        z.write(root/'scripts/sources.sha256','sources.sha256')
        z.write(root/'THIRD_PARTY_NOTICES.md','THIRD_PARTY_NOTICES.md')
    check_zip(deps)
    shutil.copyfile(root/'catalog/Kadr-models-v1.signed',dest/'Kadr-models-v1.signed')
    write_sum()
    print('Verified',version,'package. Sign the APK locally before distribution.')
if __name__=='__main__':main()
