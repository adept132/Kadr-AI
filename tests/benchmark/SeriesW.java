// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import org.json.*;
import java.util.*;
class SeriesW implements Session.View{
 public void partial(String s){}
 public void status(String s){}
 public void refresh(){}
 public void show(JSONObject o,boolean notify){System.out.println(o);}
 public static void main(String[] args)throws Exception{try{
 var ctx=new Context();var c=ctx.config;
 c.prefs.edit().putBoolean("local",false).putString("provider","LOCAL").putString("LOCAL.url","http://127.0.0.1:"+args[1]+"/v1/chat/completions")
 .putString("LOCAL.model","test").putBoolean("tasksOnly",true).putBoolean("shield",true).putBoolean("privateSession",true).putString("strategy","one")
 .putBoolean("autoSeries",true).putBoolean("stream",false).putString("language","ru").apply();
 if(!c.autoSeries()||!c.shield()||!c.tasksOnly()||c.local()||!c.configured()||c.provider()!=Provider.LOCAL)throw new AssertionError();
 var session=new Session(ctx,new SeriesW());session.watching=true;
 boolean live=args[2].equals("live");boolean force=args[2].equals("force");
 var ser=Session.class.getDeclaredField("pending");ser.setAccessible(true);
 var flush=Session.class.getDeclaredMethod("flush",ser.getType());flush.setAccessible(true);
 long start=SystemClock.elapsedRealtime();
 String plan=live?"67:0,68:14000":force?"87:0":args[2];
 int n=0;
 for(String step:plan.split(",")){
  String[] fields=step.split(":");int id=Integer.parseInt(fields[0]);
  long delta=Long.parseLong(fields[1]);
  if(live)Thread.sleep(Math.max(0,start+delta-SystemClock.elapsedRealtime()));
  long ts=live?SystemClock.elapsedRealtime():start+delta;
  session.accept(Uri.parse(args[0]+"/shots/"+id+".png"),1,ts);
  Object batch=ser.get(session);
  if(batch!=null){
    var get=batch.getClass().getDeclaredMethod("job");get.setAccessible(true);
    var job=(History.Attempt)get.invoke(batch);
    System.out.println("PAGE "+new JSONObject().put("id",id).put("empty",job.emptyTail).put("filled",job.filledRows).put("controls",job.controls).put("text",job.ocrPages.get(Uri.parse(args[0]+"/shots/"+id+".png"))).put("cut",job.incomplete()).put("pause",job.pause()));
  }
  System.out.println("step "+(++n)+" "+(SystemClock.elapsedRealtime()-start));
 }
 if(force){
 session.force(true);session.force(true);session.queue.submit(()->{}).get(20,java.util.concurrent.TimeUnit.SECONDS);
 if(session.canForce())throw new AssertionError();
 }else if(!live){if(ser.get(session)!=null)flush.invoke(session,ser.get(session));}
 else{
  while(ser.get(session)!=null&&SystemClock.elapsedRealtime()-start<34000)Thread.sleep(20);
  System.out.println("released "+(SystemClock.elapsedRealtime()-start));
  session.queue.submit(()->{}).get(25,java.util.concurrent.TimeUnit.SECONDS);
 }
 System.exit(0);}catch(Throwable t){t.printStackTrace();System.exit(1);}
 }
}
