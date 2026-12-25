# SPDX-License-Identifier: GPL-3.0-only
from pathlib import Path
import hashlib,os,subprocess,zipfile
root=Path(__file__).resolve().parent
build=Path(os.environ.get('KADR_DESKTOP') or root/'build').expanduser().resolve()
lib=build/'lib'
lib.mkdir(parents=True,exist_ok=True)
maven='https://repo.maven.apache.org/maven2/'
deps=[
 'org/json/json/20250517/json-20250517.jar',
 'com/formdev/flatlaf/3.6.1/flatlaf-3.6.1.jar',
 'org/apache/pdfbox/pdfbox-app/3.0.6/pdfbox-app-3.0.6.jar',
 'org/scilab/forge/jlatexmath/1.0.7/jlatexmath-1.0.7.jar',
 'org/scilab/forge/jlatexmath-font-greek/1.0.7/jlatexmath-font-greek-1.0.7.jar',
 'org/scilab/forge/jlatexmath-font-cyrillic/1.0.7/jlatexmath-font-cyrillic-1.0.7.jar',
 'com/microsoft/onnxruntime/onnxruntime/1.22.0/onnxruntime-1.22.0.jar']
# Native tools only. No JNI classes in the application classpath.
ocr_archives={
    "leptonica": ('org/bytedeco/leptonica/1.85.0-1.5.12/leptonica-1.85.0-1.5.12-windows-x86_64.jar',
        ("libleptonica.dll","libgcc_s_seh-1.dll","libgomp-1.dll","libstdc++-6.dll","libwinpthread-1.dll")),
    "tesseract": ('org/bytedeco/tesseract/5.5.1-1.5.12/tesseract-5.5.1-1.5.12-windows-x86_64.jar',
        ("libtesseract55.dll","tesseract.exe")),
}
deps.extend(path for path,_ in ocr_archives.values())

def fetch(path):
    dest=lib/Path(path).name
    lock=(root/'checksums.txt').read_text(encoding='ascii').splitlines()
    expected,=[line.split()[0] for line in lock if line.endswith('  '+dest.name)]
    candidate=dest if dest.exists() else dest.with_suffix('.jar.part')
    if candidate!=dest:
        subprocess.run(['curl.exe' if os.name=='nt' else 'curl','-fsSL','--proto','=https',
                        '--retry','2',maven+path,'-o',candidate],check=True)
    if hashlib.sha256(candidate.read_bytes()).hexdigest()!=expected:
        raise RuntimeError('SHA-256 mismatch: '+str(candidate))
    with zipfile.ZipFile(candidate) as archive:
        if archive.testzip() is not None: raise RuntimeError('Invalid JAR: '+str(candidate))
    if candidate!=dest: candidate.replace(dest)
    print('Verified',dest.name,flush=True)
    return dest

def get():
    for path in deps: fetch(path)
    extra={f.name for f in lib.glob('*.jar')}-{Path(path).name for path in deps}
    if extra: raise RuntimeError('Unexpected JARs: '+str(extra))

if __name__=='__main__':get()
