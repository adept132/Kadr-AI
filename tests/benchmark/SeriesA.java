// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.Context;
import android.content.ContextWrapper;
import android.database.DatabaseErrorHandler;
import android.database.sqlite.SQLiteDatabase;
import java.io.*;
import java.util.*;
import org.json.JSONObject;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import android.content.SharedPreferences;


public final class SeriesA extends ContextWrapper {
    File dir;
    SeriesA(Context c,File dir){super(c);this.dir=dir;}
    @Override public File getNoBackupFilesDir(){return dir;}
    static void check(boolean x){if(!x)throw new AssertionError();}

public static void main(String[] args)throws Exception{
try{
android.os.Looper.prepareMainLooper();Class<?> runtime=Class.forName("android.app.ActivityThread");
Object at=runtime.getMethod("systemMain").invoke(null);
Context system=(Context)runtime.getMethod("getSystemContext").invoke(at);
Words.select(1,Locale.forLanguageTag("ru-RU"));
var ctx=new SeriesA(system,new File(args[0]));
Map<String,Object> settings=new HashMap<>();settings.put("provider","LOCAL");settings.put("LOCAL.model","test");settings.put("LOCAL.url","http://127.0.0.1:1/v1/chat/completions");settings.put("privateSession",true);settings.put("strategy","one");settings.put("shield",true);settings.put("tasksOnly",true);
            ClassLoader loader=SeriesA.class.getClassLoader();
            SharedPreferences.Editor editor=(SharedPreferences.Editor)java.lang.reflect.Proxy.newProxyInstance(
                loader,new Class[]{SharedPreferences.Editor.class},(p,m,a)->{
                    if ("apply".equals(m.getName())) return null;
                    settings.put((String)a[0],a[1]);
                    return p;
                });
            SharedPreferences prefs=(SharedPreferences)java.lang.reflect.Proxy.newProxyInstance(
                loader,new Class[]{SharedPreferences.class},(p,m,a)->{
                    if ("edit".equals(m.getName())) return editor;
                    if ("contains".equals(m.getName())) return settings.containsKey(a[0]);
                    return settings.getOrDefault(a[0],a[1]);
                });
            Config c=new Config(prefs);



settings.put("LOCAL.url","http://127.0.0.1:"+args[1]+"/v1/chat/completions");
settings.put("autoSeries",true);settings.put("language","ru");settings.put("stream",false);
check(c.autoSeries()&&c.shield()&&c.tasksOnly()&&!c.local()&&c.configured()&&c.provider()==Provider.LOCAL);
boolean live=args[2].equals("live");boolean force=args[2].equals("force");
var svc=new WatchService();
var attach=ContextWrapper.class.getDeclaredMethod("attachBaseContext",Context.class);attach.setAccessible(true);attach.invoke(svc,ctx);
var cfg=WatchService.class.getDeclaredField("config");cfg.setAccessible(true);cfg.set(svc,c);
var ser=WatchService.class.getDeclaredField("series");ser.setAccessible(true);
var collect=WatchService.class.getDeclaredMethod("collect",History.Attempt.class,int.class);collect.setAccessible(true);
var flush=WatchService.class.getDeclaredMethod("flush",ser.getType());flush.setAccessible(true);
var mon=WatchService.class.getDeclaredField("monitor");mon.setAccessible(true);
if(!live)mon.set(svc,new ScheduledThreadPoolExecutor(1){
 public ScheduledFuture<?> schedule(Runnable work,long delay,TimeUnit unit){
  return super.schedule(work,1,TimeUnit.HOURS);
 }
});
long start=android.os.SystemClock.elapsedRealtime();
List<History.Attempt> jobs=new ArrayList<>();
String plan=live?"67:0,68:14000":force?"87:0":args[2];
int index=0;
for(String step:plan.split(",")){
 String[] fields=step.split(":");int id=Integer.parseInt(fields[0]);
 long delta=Long.parseLong(fields[1]);
 if(live)Thread.sleep(Math.max(0,start+delta-android.os.SystemClock.elapsedRealtime()));
 long ts=live?android.os.SystemClock.elapsedRealtime():start-3000000+delta;
 var job=new History.Attempt(android.net.Uri.fromFile(new File(args[0],args[3]+"/shots/"+id+".png")),1,ts);
 collect.invoke(svc,job,++index);
 jobs.add(job);
 System.out.println("PAGE "+new JSONObject().put("id",id).put("empty",job.emptyTail).put("filled",job.filledRows).put("controls",job.controls).put("text",job.ocrPages.get(job.uri)).put("cut",job.incomplete()).put("pause",job.pause()));
 System.out.println("step "+index+" "+(android.os.SystemClock.elapsedRealtime()-start));
}
if(force){
 var active=WatchService.class.getDeclaredField("active");active.setAccessible(true);active.set(null,svc);
 int token=WatchService.pendingToken();check(token!=0);
 WatchService.solveFromTile(token+1);WatchService.solveFromTile(token);WatchService.solveFromTile(token);
 var pool=WatchService.class.getDeclaredField("worker");pool.setAccessible(true);
 ((ExecutorService)pool.get(svc)).submit(()->{}).get(20,TimeUnit.SECONDS);check(WatchService.pendingToken()==0);
 }else if(!live){if(ser.get(svc)!=null)flush.invoke(svc,ser.get(svc));}
else{
 while(ser.get(svc)!=null&&android.os.SystemClock.elapsedRealtime()-start<34000)Thread.sleep(20);
 System.out.println("released "+(android.os.SystemClock.elapsedRealtime()-start));
 var worker=WatchService.class.getDeclaredField("worker");worker.setAccessible(true);
 ((ExecutorService)worker.get(svc)).submit(()->{}).get(25,TimeUnit.SECONDS);
}
for(int n=0;n<jobs.size();n++){
 var job=jobs.get(n);
 if(job.skipped||job.blocked||!job.answer.isEmpty()||!job.error.isEmpty())
  System.out.println(job.result(c).put("blocked",job.blocked).put("index",n+1));
}
System.exit(0);}catch(Throwable e){e.printStackTrace();System.exit(1);}}
}
