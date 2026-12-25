# SPDX-License-Identifier: GPL-3.0-only
"""Build the Windows application from shared Android logic and Windows adapters."""
from deps import *
import sys,re,shutil
src=root.parents[1]/'app/src/main'
android=src/'java/app/kadrai'
home=os.getenv('KADR_JDK') or os.getenv('JAVA_HOME')
if not home: raise SystemExit('Set JAVA_HOME to a full Windows x64 JDK 17')
jdk=Path(home).resolve()
version=re.search(r"versionName '([^']+)'",(src.parents[1]/'build.gradle').read_text(encoding='utf8'))[1]
bin=jdk/'bin'
gen=build/'generated'
dest=build/'input'
classes=build/'classes'
out=build/'out'
for p in [gen,classes,dest,out]: p.mkdir(parents=True,exist_ok=True)
os.environ['JAVA_TOOL_OPTIONS']='-Xms8m -Xmx224m -XX:+UseSerialGC -XX:ActiveProcessorCount=2'
def run(*cmd):subprocess.run(list(map(str,cmd)),check=True,cwd=build)
def native(test=False):
 sdk=Path(os.environ['ProgramFiles(x86)'])/'Windows Kits/10/UnionMetadata'
 md=sorted(sdk.glob('10.*/Windows.winmd'))[-1]
 net=Path(os.environ['WINDIR'])/'Microsoft.NET/Framework64/v4.0.30319'
 interop=next((Path(os.environ['WINDIR'])/'Microsoft.NET/assembly/GAC_MSIL/System.Runtime.WindowsRuntime').glob('*/System.Runtime.WindowsRuntime.dll'))
 refs=Path(os.environ['ProgramFiles(x86)'])/'Reference Assemblies/Microsoft/Framework/.NETFramework'
 refs=next(refs/ver for ver in ['v4.7.2','v4.8','v4.8.1'] if (refs/ver/'Facades/System.Runtime.InteropServices.WindowsRuntime.dll').exists())
 run(net/'csc.exe','/nologo','/codepage:65001','/platform:x64','/r:System.Security.dll','/r:System.Drawing.dll','/r:System.Windows.Forms.dll','/r:'+str(md),'/r:'+str(interop),'/r:'+str(refs/'Facades/System.Runtime.dll'),'/r:'+str(refs/'Facades/System.Runtime.InteropServices.WindowsRuntime.dll'),'/out:'+str(build/'TestClipboard.exe' if test else dest/'Native.exe'),root/'Native.cs',*(['/define:CLIP_TEST',root/'tests/IsolatedClipboard.cs'] if test else []))
def generate():
 for name in ('Words Protection Releases AnswerSections AnswerConsistency Arithmetic ChatAccount ChatStream Config Engine Exact Feedback Handbook History Library Office LocalMath ModelSeed ModelPolicy ModelCatalog NormalBounds Plan Prepared Profiles Provider Regions Reply Residues Review EnglishChoice RussianChoice Risk RiskV3 Search Semantic Smart StudyRoute TaskDetector TaskFlow Usage Vision Columns Glyphs AnswerView').split():
    t=(android/(name+'.java')).read_text(encoding='utf8')
    t=re.sub(r'(?m)^import (android|org.xmlpull)\..*\n','',t)
    t=t.replace('android.graphics.Bitmap','Bitmap').replace('android.net.Uri','Uri').replace('android.util.Base64','B64')
    if name in ('Config','Prepared'):t=t.replace('Base64','B64')
    if name=='Config':
        t=t[:t.index('    Config(Context')] + t[t.index('    Config(SharedPreferences'):]
        t=t[:t.index('    private SecretKey master')] + '    private SecretKey master() throws Exception {return prefs.master();}\n'+t[t.index('    void save('):]
    if name=='AnswerView':t=t[:t.index('    @android.annotation')]+'}\n'
    if name=='Prepared':
        t=t[:t.index('        BitmapFactory.Options')]+'        Bitmap image=Bitmap.open(uri,max);\n'+t[t.index('        int w=image.getWidth()', t.index('        BitmapFactory.Options')):]
        t=t.replace('boolean recognize=settings.study()', 'boolean recognize=settings.local() || settings.study()')
    if name=='History':
        t=t[:t.index('final class History')]+'final class History extends Journal {\n    static History get(Context c){ return c.history; }\n'+t[t.index('    static final class Attempt'):]
    if name=='Office':
        t=t.replace('private static String xml','static String xml')
        t=t[:t.index('        XmlPullParser x')] + """        var factory=javax.xml.stream.XMLInputFactory.newFactory();
        factory.setProperty("javax.xml.stream.isSupportingExternalEntities",false);
        factory.setProperty("javax.xml.stream.supportDTD",false);
        var x=factory.createXMLStreamReader(new ByteArrayInputStream(bytes));
""" + t[t.index('        StringBuilder b='):]
        t=t.replace('x.nextToken()','x.next()').replace('XmlPullParser.','javax.xml.stream.XMLStreamConstants.').replace('DOCDECL','DTD').replace('START_TAG','START_ELEMENT').replace('END_TAG','END_ELEMENT').replace('String tag=x.getName();','String tag=x.hasName()?x.getLocalName():"";').replace('x.nextText()','x.getElementText()').replace('x.getNamespace()', 'String.valueOf(x.getNamespaceURI())')
    if name=='Library':
        t=t[:t.index('    private String title')]+t[t.index('    static byte[] read'):t.index('    static String docx')]+t[t.index('    private int blocks'):t.index('    private int pdf')]+(root/'Import.inc').read_text(encoding='utf8')+'\n}\n'
    if 'android.' in t:raise ValueError(name)
    (gen/(name+'.java')).write_text(t,encoding='utf8')
def compile():
 generate()
 for f in classes.rglob('*.class'):f.unlink()
 run(bin/'javac.exe','-J-Xmx384m','-encoding','UTF-8','-cp',str(lib/'*'),'-d',classes,*gen.glob('*.java'),*root.glob('*.java'))
 run(bin/'jar.exe','cf',dest/'kadr.jar','-C',classes,'.')
def prepare():
 get()
 ocr=dest/'ocr'
 ocr.mkdir(exist_ok=True)
 for group,(path,names) in ocr_archives.items():
    with zipfile.ZipFile(lib/Path(path).name) as archive:
        for name in names:
            (ocr/name).write_bytes(archive.read(f'org/bytedeco/{group}/windows-x86_64/{name}'))
 for lang in ('rus','eng'):
    shutil.copy2(src/'assets/tessdata'/(lang+'.traineddata'),ocr)
 for f in lib.glob('*.jar'):
    if any(f.name==Path(path).name for path,_ in ocr_archives.values()):continue
    if f.name.startswith('onnxruntime'):
        with zipfile.ZipFile(f) as z,zipfile.ZipFile(dest/f.name,'w',zipfile.ZIP_DEFLATED) as target:
            for n in z.namelist():
                if n.endswith('.pdb') or '/native/' in n and '/win-x64/' not in n:continue
                target.writestr(n,z.read(n))
    else:shutil.copyfile(f,dest/f.name)
 for name in ['model.onnx','vocab.txt','ort-license.txt']:shutil.copy2(src/'assets'/name,dest/name)
 native()
def package():
 target=out/'Kadr'
 if target.exists():
    if target.resolve().parent!=out.resolve() or not (target/'Kadr.exe').exists():raise ValueError(target)
    import time
    target.rename(out/('previous-'+str(time.time_ns())))
 run(bin/'jpackage.exe','--type','app-image','--name','Kadr','--app-version',version,'--input',dest,'--dest',out,'--main-jar','kadr.jar','--main-class','app.kadrai.Desktop','--java-options','-Djava.net.useSystemProxies=true','--java-options','-Dfile.encoding=UTF-8','--java-options','-Xms16m','--java-options','-Xmx448m','--java-options','-XX:+UseSerialGC','--java-options','-XX:ActiveProcessorCount=2','--add-modules','java.desktop,java.logging,java.net.http,java.naming,java.management,java.sql,jdk.crypto.ec,jdk.charsets,jdk.localedata,jdk.unsupported,jdk.accessibility','--icon',root/'kadr.ico')
 notices=target/'notices'
 notices.mkdir()
 for name in ['LICENSE','THIRD_PARTY_NOTICES.md']:
    shutil.copy2(root.parents[1]/name,notices/name)
 for name in ['ort-license.txt','licenses/rubert-MIT.txt','licenses/Apache-2.0.txt']:
    shutil.copy2(src/'assets'/name,notices/Path(name).name)
 shutil.copy2(root/'JSON-java-LICENSE.txt',notices/'JSON-java-LICENSE.txt')
 shutil.copy2(root/'OCR-NOTICES.txt',notices/'OCR-NOTICES.txt')
 for jar in dest.glob('*.jar'):
    with zipfile.ZipFile(jar) as z:
        for name in z.namelist():
            if name in ('META-INF/LICENSE','META-INF/NOTICE','META-INF/COPYING','ThirdPartyNotices.txt') or '/licences/' in name and name.endswith('.txt'):
                (notices/(jar.stem+'-'+Path(name).stem+'.txt')).write_bytes(z.read(name))
if __name__=='__main__':
 steps=sys.argv[1:] or ['prepare','compile','package']
 for step in steps:{'prepare':prepare,'native':native,'compile':compile,'package':package,'generate':generate}[step]()
