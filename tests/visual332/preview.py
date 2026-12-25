# SPDX-License-Identifier: GPL-3.0-only
"""Offline UI fixture, separate app ID. Draw only our Activity content."""
import os,sys,subprocess as sp,shutil,re,time
from pathlib import Path
src=Path(__file__).resolve().parents[2]
base=Path(os.environ['KADR_DESKTOP'])
target=base/'preview'
adb=Path(os.environ['ANDROID_HOME'])/'platform-tools/adb.exe'
package='app.kadraipreview332'
def run(*args):
    return sp.check_output([adb,*args])
def replace(f,a,b):
    t=f.read_text('utf8')
    assert a in t,a
    f.write_text(t.replace(a,b),'utf8')
if not os.environ.get("ANDROID_SERIAL","").startswith("emulator-"):
    raise SystemExit("Use a disposable emulator only")
def build():
    shutil.copytree(src/'app/src/main',target/'app/src/main',dirs_exist_ok=True)
    if not (target/'app/libs').exists():shutil.copytree(src/'app/libs',target/'app/libs')
    shutil.copy(src/'app/build.gradle',target/'app')
    shutil.copy(src/'build_apk.py',target)
    for f in [target/'build_apk.py',*target.rglob('*.java'),*target.rglob('*.xml')]:
        if 'app.kadrai' in f.read_text('utf8'): replace(f,'app.kadrai',package)
    manifest=target/'app/src/main/AndroidManifest.xml'
    replace(manifest,'<application ','<application android:debuggable="true" ')
    replace(manifest,'<uses-permission android:name="android.permission.INTERNET"/>','')
    t=manifest.read_text('utf8')
    manifest.write_text(re.sub('(<activity android:name="\\.[^"]+" android:exported=)"false"',r'\1"true"',t),'utf8')
    f=target/'app/src/main/java/app/kadrai/BaseActivity.java'
    replace(f,'super.onCreate(b);',r"""
        super.onCreate(b);
        if(getIntent().getBooleanExtra("demo",false)){
            try{
                History log=History.get(this);
                log.clear();
                android.graphics.Bitmap source=android.graphics.Bitmap.createBitmap(770,200,android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Canvas sheet=new android.graphics.Canvas(source);sheet.drawColor(0xffffffff);
                android.graphics.Paint pen=new android.graphics.Paint(1);pen.setColor(0xff142e37);pen.setTextSize(35);
                sheet.drawText("Задание 1. Сколько будет 17 + 8?",40,77,pen);
                sheet.drawText("Задание 2. Сколько будет 3 × 7?",40,143,pen);
                try(java.io.FileOutputStream out=openFileOutput("example.png",0)){source.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}
                for(String name:new String[]{"Математика","Физика","Алгебра"}){
                    org.json.JSONObject e=new org.json.JSONObject().put("date",System.currentTimeMillis()).put("model",name+" · Пример")
                        .put("answer",name.equals("Физика")?"1) 20 м/с":"Ответы\n1) 25\n2) 21\n\nПояснения\n1) 17 + 8 = 25\n2) 3 × 7 = 21")
                        .put("uri",android.net.Uri.fromFile(getFileStreamPath("example.png")).toString()).put("input",84).put("output",25).put("cost",0).put("detect",160).put("upload",72).put("wait",405).put("total",1270).put("runs",new org.json.JSONArray().put(new org.json.JSONObject().put("model","Учебная модель").put("rating",1).put("ms",920).put("cost",0))).put("reviews",new org.json.JSONArray());
                    TaskFlow.append(e,"1",new org.json.JSONObject().put("q","Почему получается 25?").put("a","К 17 прибавим 3, затем ещё 5. Получим 25.").put("model","Пример"));
                    int count=Math.min(5,getIntent().getIntExtra("parts",1));
                    if(count>1){
                        org.json.JSONArray parts=new org.json.JSONArray();
                        for(int i=0;i<count;i++)parts.put(e.getString("uri"));
                        e.put("images",parts);
                    }
                    long id=log.save(e);
                    if(getIntent().getBooleanExtra("open",false))getIntent().putExtra("id",id);
                }
            }catch(Exception e){throw new RuntimeException(e);}
        }
        int width=getIntent().getIntExtra("width",0);
        if(width>0)getWindow().setLayout(Math.round(width*getResources().getDisplayMetrics().density),Math.round(820*getResources().getDisplayMetrics().density));
        getWindow().getDecorView().postDelayed(()->{
            android.view.View v=findViewById(android.R.id.content);
            android.view.View child=((android.view.ViewGroup)v).getChildAt(0);
            if(getIntent().getBooleanExtra("bottom",false))child.scrollTo(0,99999);
            v.postDelayed(()->{
            try{
                float scale=getIntent().getBooleanExtra("demo",false)&&this instanceof GuideActivity?1f:Math.min(0.74f,1100f/v.getWidth());
                android.graphics.Bitmap bm=android.graphics.Bitmap.createBitmap(Math.round(v.getWidth()*scale),Math.round(v.getHeight()*scale),android.graphics.Bitmap.Config.ARGB_8888);
                android.graphics.Canvas canvas=new android.graphics.Canvas(bm);
                canvas.drawColor(SOFT); canvas.scale(scale,scale);v.draw(canvas);
                try(java.io.FileOutputStream file=openFileOutput("ui.png",0)){bm.compress(android.graphics.Bitmap.CompressFormat.PNG,100,file);}
                openFileOutput("done",0).close();
            } catch(Exception e){throw new RuntimeException(e);}
            },160);
        },1650);
""")
    replace(f,'super.attachBaseContext',r"""if (new java.io.File(base.getFilesDir(),"large").exists()) conf.fontScale=2f;
        super.attachBaseContext""")
    replace(f,'dark=style/1000==2','dark=getIntent().getBooleanExtra("night",false)||style/1000==2')
    replace(f.with_name("GuideActivity.java"),'primaryButton(solve);',
            'primaryButton(solve);if(getIntent().getBooleanExtra("demo",false))solve.performClick();')
    main=f.with_name("MainActivity.java")
    replace(main,"if(!config.enabled(\"welcomeShown\")","if(false&&!config.enabled(\"welcomeShown\")")
    replace(main,"useTab(saved!=null",'useTab(getIntent().getBooleanExtra("prefs",false)||saved!=null')
    host=f.with_name("HistoryActivity.java")
    replace(host,'Bitmap preview = preview(uri);',
            'android.os.SystemClock.sleep(getIntent().getIntExtra("delayMs",0)); Bitmap preview = preview(uri);')
    replace(host,"active=saved!=null?",'if(getIntent().getBooleanExtra("stats",false))report=1;if(getIntent().getBooleanExtra("speed",false))report=2;active=saved!=null?')
    replace(host,"selected=saved!=null?",'selected=saved!=null?')
    replace(host,"if(saved!=null){",'if(getIntent().getBooleanExtra("branch",false))topics.put(selected,"1");if(saved!=null){')
    sp.check_call([sys.executable,target/'build_apk.py'])
    version=re.search(r"versionName '([^']+)'",(target/'app/build.gradle').read_text('utf8'))[1]
    print(run('install','-r',str(target/f'Kadr-AI-{version}.apk')).decode())
def shot(name):
    mode,_,opts=name.partition('-')
    act={'models':'Options','images':'Options','appearance':'Options','privacy':'Guide','updates':'Guide','start':'Guide'}.get(mode,mode)
    assert os.environ['ANDROID_SERIAL'].startswith('emulator-')
    run('shell','wm','size','1920x1200' if 'land' in opts else '656x1483' if 'phone' in opts and 'demo' in opts else '656x1435' if 'phone' in opts else '749x1600' if 'wide' in opts else '1200x1920')
    language='en' if 'english' in opts else 'ru'
    if int(run('shell','getprop','ro.build.version.sdk'))>=33:
        run('shell','cmd','locale','set-app-locales',package,'--locales',language)
        actual=run('shell','cmd','locale','get-app-locales',package).decode()
        if '['+language+']' not in actual: raise RuntimeError(actual)
    width='0'
    time.sleep(.45)
    run('shell','run-as',package,'mkdir','-p','files')
    run('shell','run-as',package,'rm' ,'-f','files/done','files/large')
    if 'large' in opts: run('shell','run-as',package,'touch','files/large')
    print(name,run('shell','am','start','-S','-W','-n',package+'/.'+act+'Activity','--es','screen', mode,'--ei','width',width,'--ez','branch',str('branch' in opts).lower(),'--ez','stats',str('stats' in opts).lower(),'--ez','speed',str('speed' in opts).lower(),'--ez','demo',str('demo' in opts).lower(),'--ez','open',str('open' in opts).lower(),'--ez','prefs',str('prefs' in opts).lower(),'--ez','night',str('dark' in opts).lower(),'--ez','bottom',str(opts.endswith('end')).lower()).decode()[-120:],flush=True)
    for i in range(32):
        time.sleep(.25)
        if sp.call([adb,'shell','run-as',package,'test','-f','files/done'])==0:break
    else:raise RuntimeError('no capture')
    (base/(name+'.png')).write_bytes(run('exec-out','run-as',package,'cat','files/ui.png'))
for a in sys.argv[1:]:
    if a=='build':build()
    else:shot(a)
