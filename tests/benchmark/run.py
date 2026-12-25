# SPDX-License-Identifier: GPL-3.0-only
"""Exercise the real OCR and series handlers against a loopback test server."""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import argparse, hashlib, json, os, re, subprocess, tempfile, threading, uuid, zipfile
from pathlib import Path

here=Path(__file__).resolve().parent
root=here.parents[1]
jdk=Path(os.environ['JAVA_HOME'])/'bin'
meta=json.loads((here/'manifest.json').read_text('utf8'))
plan=','.join(f"{item['id']}:{item['t']}" for item in meta)
hits=[]

class Handler(BaseHTTPRequestHandler):
    def log_message(self,*args): pass
    def do_POST(self):
        size=int(self.headers.get('Content-Length',0))
        if not 0<size<32000000 or self.path!='/v1/chat/completions':
            self.send_error(400)
            return
        request=json.loads(self.rfile.read(size))
        count=sum(1 for msg in request['messages'] if isinstance(msg.get('content'),list)
                  for part in msg['content'] if part.get('type')=='image_url')
        hits.append(count)
        data=json.dumps(dict(choices=[dict(message=dict(content='QA-'+str(count)),finish_reason='stop')],
                             usage=dict(prompt_tokens=1,completion_tokens=1))).encode()
        self.send_response(200)
        self.send_header('Content-Type','application/json')
        self.send_header('Content-Length',str(len(data)))
        self.end_headers()
        self.wfile.write(data)

def cmd(*args):
    result=subprocess.run(args,encoding='utf8',errors='replace',stdout=subprocess.PIPE,cwd=tmp,timeout=420)
    if result.returncode:raise RuntimeError(result.stdout[-1200:] or 'Test command failed')
    return result.stdout.strip()

def windows():
    build=Path(os.environ.get('KADR_DESKTOP') or root/'windows/standalone/build').resolve()
    cp=os.pathsep.join([str(tmp),str(build/'input/*')])
    cmd(jdk/'javac','-encoding','UTF-8','-cp',cp,'-d',tmp,here/'SeriesW.java')
    return cmd(jdk/'java','-Xmx448m','-Dfile.encoding=UTF-8','-Duser.language=ru',
               '-Dkadr.home='+str(tmp/'profile'),'-cp',cp,'app.kadrai.SeriesW',here,port,plan)

def android():
    sdk=Path(os.environ['ANDROID_HOME'])
    adb=[sdk/'platform-tools/adb.exe','-s',os.environ['ANDROID_SERIAL']]
    jar=sdk/'platforms/android-35/android.jar'
    classes=root/'app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes'
    apk=root/'app/build/outputs/apk/debug/app-debug.apk'
    abi=cmd(*adb,'shell','getprop','ro.product.cpu.abi')
    cmd(jdk/'javac','-encoding','UTF-8','-cp',os.pathsep.join(map(str,[jar,classes])),
        '-d',tmp,here/'SeriesA.java')
    cmd(jdk/'java','-cp',sdk/'build-tools/35.0.0/lib/d8.jar','com.android.tools.r8.D8',
        '--min-api','28','--lib',jar,'--classpath',classes,'--output',tmp,*tmp.rglob('*.class'))
    remote='/data/local/tmp/kadr-qa-'+uuid.uuid4().hex
    def shell(*a):return cmd(*adb,'shell',*a)
    def push(f,dest):cmd(*adb,'push',f,remote+'/'+dest)
    if shell('getprop','sys.boot_completed')!='1':raise RuntimeError('Wait for Android to finish booting')
    shell('mkdir',remote)
    rev=None
    try:
        push(tmp/'classes.dex','qa.dex')
        push(apk,'test.apk')
        push(here/'shots','shots')
        shell('mkdir',remote+'/ocr-v1')
        push(root/'app/src/main/assets/tessdata','ocr-v1/tessdata')
        with zipfile.ZipFile(apk) as z:
            for name in ['libtesseract.so','libleptonica.so','libpngx.so','libjpeg.so']:
                (tmp/name).write_bytes(z.read('lib/'+abi+'/'+name))
                push(tmp/name,name)
        shell('chmod','444',remote+'/qa.dex',remote+'/test.apk')
        rev=str(int(cmd(*adb,'reverse','tcp:0','tcp:'+port)))
        return shell('CLASSPATH='+remote+'/qa.dex:'+remote+'/test.apk',
                     'app_process','-Djava.library.path='+remote,'/system/bin','app.kadrai.SeriesA',remote,rev,plan,'.')
    finally:
        try:
            if rev:cmd(*adb,'reverse','--remove','tcp:'+rev)
        finally:
            if re.fullmatch('/data/local/tmp/kadr-qa-[0-9a-f]{32}',remote):shell('rm','-r',remote)

def evaluate(output):
    rows=[json.loads(l) for l in output.splitlines() if l.startswith('{')]
    pages=[json.loads(l[5:])['id'] for l in output.splitlines() if l.startswith('PAGE ')]
    if pages!=list(range(1,101)):raise ValueError('Incomplete OCR run')
    sent=[[int(re.search(r'(\d+)\.png$',p)[1]) for p in row['images']] for row in rows if row['answer']]
    if [len(r) for r in sent]!=hits or any('QA-'+str(len(r['images'])) not in r['answer'] for r in rows if r['answer']):
        raise ValueError('HTTP count or response mismatch')
    failures=[]
    for i in range(1,87):
        ids=[m['id'] for m in meta if m['group']==i]
        if [r for r in sent if set(r)&set(ids)]!=([ids] if i<=74 else []):failures.append(ids)
    print(json.dumps(dict(correct=86-len(failures),total=86,accuracy=round(100*(86-len(failures))/86,2),
                          missed_or_extra=failures,requests=len(hits))))
    return 100*(86-len(failures))>=98*86

if __name__=='__main__':
    args=argparse.ArgumentParser()
    args.add_argument('platform',choices=('windows','android'))
    platform=args.parse_args().platform
    for m in meta:
        if hashlib.sha256((here/'shots'/f"{m['id']}.png").read_bytes()).hexdigest()!=m['sha']:
            raise ValueError('Fixture changed')
    with tempfile.TemporaryDirectory() as folder, ThreadingHTTPServer(('127.0.0.1',0),Handler) as http:
        tmp=Path(folder)
        port=str(http.server_port)
        threading.Thread(target=http.serve_forever,daemon=True).start()
        try:passed=evaluate(windows() if platform=='windows' else android())
        finally:http.shutdown()
    raise SystemExit(0 if passed else 1)
