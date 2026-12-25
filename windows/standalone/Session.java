// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.security.MessageDigest;
import org.json.*;

final class Session implements AutoCloseable {
    interface View{
        void status(String text);
        void partial(String answer);
        void show(JSONObject row,boolean notify);
        void refresh();
        default void ephemeral(JSONObject row,List<Uri> pages){show(row,true);}
        default void cancelled(){}
    }
    final Context ctx;final Config c;final View view;
    final ScheduledExecutorService timer=Executors.newSingleThreadScheduledExecutor();
    final ExecutorService queue=Executors.newSingleThreadExecutor();
    final AtomicInteger busy=new AtomicInteger();
    volatile boolean watching,closed;
    volatile long generation,until;
    private volatile Engine engine=new Engine();
    private volatile Batch pending;
    private ScheduledFuture<?> watch,deadline;
    private final List<Uri> batch=new ArrayList<>();
    volatile int waiting;
    record HeldImage(java.awt.image.BufferedImage image,int count,String reason){}
    private record Batch(History.Attempt job,long captured,HeldImage preview,Set<String> keys){}
    HeldImage heldImage(){Batch b=pending;return b==null?null:b.preview;}
    private final Set<String> batchKeys=new HashSet<>();
    private void discard(Batch old){
        if(old!=null)for(String key:old.keys)recent.remove(key);
        for(String key:batchKeys)recent.remove(key);
        batchKeys.clear();batch.clear();waiting=0;pending=null;
    }
    private final Supplier<ClipboardFeed> feedFactory;
    private ClipboardFeed feed;
    // Only the serial worker touches these collections.
    private final Set<Path> staged=new HashSet<>();
    private final Map<String,Long> recent=new LinkedHashMap<>();
    Session(Context ctx,View view){this(ctx,view,WindowsFeed::new);}
    Session(Context ctx,View view,Supplier<ClipboardFeed> feedFactory){
        this.ctx=ctx;c=ctx.config;this.view=view;this.feedFactory=feedFactory;
    }
    private void prune(){
        var retained=new HashSet<>(batch);
        Batch held=pending;
        if(held!=null)retained.addAll(held.job.images);
        staged.removeIf(p->{
            if(retained.contains(new Uri(p)))return false;
            try{Files.deleteIfExists(p);return true;}catch(IOException e){return false;}
        });
    }
    boolean held(){return pending!=null;}
    boolean canForce(){return pending!=null;}
    boolean locked(){return watching||busy.get()!=0;}
    volatile Vision probe;
    boolean aborted(){return engine.aborted();}
    private volatile boolean executing;
    synchronized void cancelCurrent(){
        if(executing){engine.abort();Vision v=probe;if(v!=null)v.cancel();view.status(Words.cancellingCurrentRequest());}
    }
    synchronized void submit(Job action){
        if(closed)return;
        if(busy.get()>=32){view.status(Words.queueFullTryAgainLater());return;}
        busy.incrementAndGet();view.refresh();long epoch=generation;
        queue.execute(()->{
            Engine current;
            synchronized(this){current=engine;current.next();executing=epoch==generation&&!closed;}
            try{if(executing)action.run();}
            catch(Exception e){if(epoch==generation)view.status(problem(e));}
            finally{
                synchronized(this){executing=false;}
                if(epoch==generation&&current.aborted()){recent.clear();view.cancelled();view.status(Words.requestCancelled());}
                prune();busy.decrementAndGet();view.refresh();
            }
        });
    }
    interface Job{void run()throws Exception;}
    static String problem(Exception e){
        if(e instanceof Vision.Problem)return e.getMessage();
        if(e instanceof InterruptedException)return Words.cancelled();
        if(e instanceof FileNotFoundException||e instanceof NoSuchFileException)return Words.fileUnavailableCheckFolderAndPermissions();
        if(e instanceof JSONException)return Words.unsupportedDataFormat();
        if(e instanceof IllegalArgumentException)return Words.checkTheValuesEntered();
        return Words.operationFailed()+e.getClass().getSimpleName();
    }
    void reset(){
        generation++;pending=null;waiting=0;
        if(feed!=null){feed.close();feed=null;}
        queue.execute(()->{pending=null;waiting=0;batch.clear();batchKeys.clear();recent.clear();prune();});
        Vision v=probe;if(v!=null)v.cancel();
        Engine old=engine;engine=new Engine();old.cancel();
    }
    void requireSource()throws Vision.Problem{
        if(!c.local()&&!c.configured())throw new Vision.Problem(Words.connectASourceOrEnableLocal());
    }
    static boolean picture(Path file){return file.getFileName().toString().toLowerCase(Locale.ROOT).matches("[^.].*\\.(?:png|jpg|jpeg|bmp)");}
    synchronized void start(Path folder)throws Exception{
        if(closed||locked())throw new Vision.Problem(Words.waitForTheCurrentRequestTo());
        requireSource();
        var source=MonitorSource.get(c);
        var seen=new HashSet<Path>();
        if(source.folder){
            if(folder==null||!Files.isDirectory(folder))throw new Vision.Problem(Words.selectAScreenshotFolder());
            try(var files=Files.list(folder)){files.filter(Session::picture).forEach(seen::add);}
        }
        var candidates=new HashMap<Path,Long>();
        reset();watching=true;long epoch=generation;
        if(source.clipboard){
            try{
                var capacity=new Semaphore(64*1024*1024);
                feed=feedFactory.get();
                feed.listen(bytes->copied(epoch,capacity,bytes),
                    warning->{if(epoch==generation)view.status(warning);},
                    ()->stopIfCurrent(epoch,Words.clipboardConnectionLostMonitoringStopped()));
            }catch(Exception ex){stop(Words.monitoringNotStarted());throw ex;}
        }
        until=c.minutes()==0?0:System.currentTimeMillis()+60000L*c.minutes();
        if(until>0)deadline=timer.schedule(()->stopIfCurrent(epoch,Words.timerStoppedMonitoring()),c.minutes(),TimeUnit.MINUTES);
        if(source.folder)watch=timer.scheduleWithFixedDelay(()->{
            if(epoch!=generation)return;
            try(var files=Files.list(folder)){
                Set<Path> current=new HashSet<>();
                Map<Path,Long> ready=new HashMap<>();
                for(Path file:files.filter(Session::picture).toList()){
                    current.add(file);
                    if(seen.contains(file)||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))continue;
                    try{
                        long size=Files.size(file),mtime=Files.getLastModifiedTime(file).toMillis(),mark=size*31+mtime;
                        if(size>0&&Objects.equals(candidates.put(file,mark),mark)){
                            seen.add(file);ready.put(file,mtime);
                        }
                    }catch(IOException ignored){}
                }
                seen.retainAll(current);candidates.keySet().retainAll(current);
                for(var entry:ready.entrySet().stream().sorted(Map.Entry.<Path,Long>comparingByValue().thenComparing(Map.Entry.comparingByKey())).toList()){
                    long now=SystemClock.elapsedRealtime(),delay=Math.max(0,System.currentTimeMillis()-entry.getValue());
                    if(epoch==generation)submit(()->{if(epoch==generation)accept(new Uri(entry.getKey()),delay,now);});
                }
            }catch(Exception e){stopIfCurrent(epoch,Words.folderInaccessibleMonitoringStopped());}
        },100,400,TimeUnit.MILLISECONDS);
        view.status(source.toString()+Words.waitingForANewImage2());view.refresh();
    }
    private synchronized void copied(long epoch,Semaphore capacity,byte[] bytes){
        if(epoch!=generation||!watching||closed)return;
        if(busy.get()>=32||!capacity.tryAcquire(bytes.length)){
            view.status(Words.clipboardQueueFullTryTheLast());return;
        }
        long now=SystemClock.elapsedRealtime();
        submit(()->{
            try{
                if(c.incognito()||c.shield()){accept(Uri.memory(bytes),0,now);return;}
                Path dir=Files.createDirectories(Context.HOME.resolve("scratch"));
                Path file=Files.createTempFile(dir,"clip-",".png");
                staged.add(file);Files.write(file,bytes);
                accept(new Uri(file),0,now);
            }finally{capacity.release(bytes.length);}
        });
    }
    private synchronized void stopIfCurrent(long epoch,String reason){
        if(epoch==generation)stop(reason);
    }
    synchronized void stop(String reason){
        if(closed)return;
        if(watch!=null)watch.cancel(false);if(deadline!=null)deadline.cancel(false);
        watching=false;until=0;reset();c.sessionAuto=null;view.status(reason);view.refresh();
    }
    void toggleAuto(){
        submit(()->{
            if(!watching)return;
            if(pending!=null||!batch.isEmpty()){view.status(Words.finishOrResetTheBatch());return;}
            discard(pending);c.sessionAuto=!c.autoSeries();view.status(c.autoSeries()?Words.autoGroupingOn():Words.autoGroupingOff());
        });
    }
    void force(boolean solve){
        var expected=pending;
        submit(()->{
            if(expected!=pending)return;
            if(solve){
                if(expected==null)return;
                pending=null;view.refresh();
                // Explicit user submission is equivalent to the manual Solve button.
                expected.job.manual=true;
                send(expected.job,expected.keys);
            }else{discard(expected);view.status(Words.batchResetReadyToRetry());}
        });
    }
    private void send(History.Attempt job,Set<String> keys)throws Exception{
        try{solve(job);}
        finally{
            if(job.skipped||job.blocked||!job.error.isEmpty()||job.answer.isEmpty())
                for(String key:keys)recent.remove(key);
        }
    }
    private void flush(Batch next)throws Exception{
        if(pending!=next||!watching||closed)return;
        pending=null;view.refresh();
        send(next.job,next.keys);
    }
    private void hold(History.Attempt job,long now,Set<String> keys)throws Exception{
        long pause=job.pause();
        String reason=pause==TaskFlow.WINDOW?Words.waitForPart():Words.seriesWait();
        HeldImage preview=new HeldImage(Bitmap.open(job.images.get(job.images.size()-1),1200).image,job.images.size(),reason);
        synchronized(this){
            if(!watching||closed||engine.aborted())return;
            Batch next=new Batch(job,now,preview,Set.copyOf(keys));pending=next;
            view.status(job.images.size()+Words.of5()+" · "+reason);view.refresh();
            timer.schedule(()->{if(pending==next)submit(()->flush(next));},
                Math.max(0,pause-Math.max(0,SystemClock.elapsedRealtime()-now)),TimeUnit.MILLISECONDS);
        }
    }
    // Compare decoded pixels rather than container bytes or OCR text. Use arrival
    // times so a slow model cannot turn a simultaneous copy into a new request.
    private String fingerprint(Uri image)throws Exception{
        var pixels=Bitmap.open(image,4096).image;
        int w=pixels.getWidth(),h=pixels.getHeight();
        var hash=MessageDigest.getInstance("SHA-256");
        hash.update(java.nio.ByteBuffer.allocate(8).putInt(w).putInt(h).array());
        int[] row=new int[w];byte[] rgb=new byte[w*3];
        for(int y=0;y<h;y++){
            pixels.getRGB(0,y,w,1,row,0,w);
            int i=0;
            for(int p:row){rgb[i++]=(byte)(p>>16);rgb[i++]=(byte)(p>>8);rgb[i++]=(byte)p;}
            hash.update(rgb);
        }
        return HexFormat.of().formatHex(hash.digest());
    }
    void accept(Uri image,long delay,long now)throws Exception{
        if(!watching)return;
        String key=fingerprint(image);
        if(!watching)return;
        recent.values().removeIf(at->now-at>2500);
        Batch prior=pending;
        if(prior!=null&&prior.keys.contains(key)&&now-prior.captured<prior.job.pause()){
            view.status(Words.imageAlreadyInBatchClickSolve());return;
        }
        var next=attempt(List.of(image),false,delay,now);
        if(c.autoSeries())engine.inspectSeries(ctx,next,c);
        if(prior!=null&&!next.follows(prior.job,prior.captured,now)){
            if(now-prior.captured<prior.job.pause()&&c.tasksOnly()
                    &&!TaskDetector.likely(next.collected)&&!next.incomplete()){
                view.status(Words.unrelatedSkipped());return;
            }
            flush(prior);prior=null;
            if(!watching||engine.aborted())return;
        }
        if(prior!=null&&prior.keys.contains(key)){
            view.status(Words.imageAlreadyInBatchClickSolve());
            return;
        }
        if(recent.containsKey(key)){view.status(Words.duplicateSkipped());return;}
        if(recent.size()>=128)recent.remove(recent.keySet().iterator().next());
        recent.put(key,now);
        if(!c.autoSeries()){
            batch.add(image);batchKeys.add(key);waiting=batch.size();
            if(batch.size()<c.batch()){view.status(Words.batch2()+waiting+Words.of()+c.batch());return;}
            var job=attempt(List.copyOf(batch),false,delay,now);
            var keys=Set.copyOf(batchKeys);
            batch.clear();batchKeys.clear();waiting=0;send(job,keys);return;
        }
        var keys=new HashSet<String>();keys.add(key);
        var job=prior==null?next:prior.job;
        boolean emptyTail=job.emptyTail,filledRows=job.filledRows;
        if(prior!=null){
            keys.addAll(prior.keys);
            job.append(next);
        }
        if(job.images.size()<5){
            try{hold(job,now,keys);}
            catch(Exception e){
                if(prior!=null){
                    job.images.remove(job.images.size()-1);
                    job.controls-=next.controls;
                    job.emptyTail=emptyTail;job.filledRows=filledRows;
                    job.collected=job.collected.substring(0,job.collected.length()-next.collected.length()-1);
                    job.ocrPages.remove(image);
                }
                recent.remove(key);throw e;
            }
        }else{
            pending=null;view.refresh();send(job,keys);
        }
    }
    private History.Attempt attempt(List<Uri> images,boolean manual,long lag,long now){
        var a=new History.Attempt(images.get(0),lag,now);a.manual=manual;
        a.images.addAll(images.subList(1,images.size()));return a;
    }
    void manual(List<Uri> pages){manual(pages,false);}
    void manual(List<Uri> pages,boolean verify){
        submit(()->{
            var job=attempt(pages,true,-1,SystemClock.elapsedRealtime());
            job.forceReview=verify;
            solve(job);
        });
    }
    private void solve(History.Attempt job)throws Exception{
        var current=engine;
        if(closed||!job.manual&&!watching)return;
        requireSource();
        view.status(Words.processing2()+job.images.size()+Words.imageS());
        try{job.answer=current.analyze(ctx,job,c,preview->{if(engine==current&&!current.aborted())view.partial(preview);});}
        catch(Engine.Duplicate e){view.status(Words.duplicateSkipped());return;}
        catch(Exception ex){
            if(job.runs.length()==0&&job.uploadStart==0)job.cost=0;
            job.error=job.skipped?Words.noProblemDetectedImageNotSent():problem(ex);
        }
        if(engine!=current||closed||current.aborted())return;
        if(!c.local()&&job.error.isEmpty()&&job.images.size()==1&&job.courseId.isEmpty()
                &&c.sections()&&(c.chat()||"one".equals(c.route()))&&NormalBounds.abstained(job.answer)){
            String recognized=job.ocrPages.get(job.uri);
            if(recognized==null){
                try{recognized=current.inspect(ctx,job,c);}catch(Exception unavailable){recognized="";}
            }
            if(engine!=current||closed||current.aborted())return;
            String estimate=NormalBounds.estimate(recognized,job.answer);
            if(!estimate.isEmpty()){
                job.answer=estimate;
                job.model+=Words.localEstimate();
                job.checks+=Words.practicalBoundsWereInterpretedAs3();
            }
        }
        var row=job.result(c);
        if(current.aborted()||current!=engine)return;
        if(Protection.save(c,job)){ctx.history.save(row,job.images);view.show(row,true);}
        else view.ephemeral(row.put("volatile",true),job.blocked?List.of():List.copyOf(job.images));
        view.status(job.error.isEmpty()?Words.ready2()+row.optLong("total")+Words.ms():job.error);

    }
    void ask(long id,String topic,String question){
        submit(()->{
            var current=engine;
            JSONObject row=ctx.history.read(id).get(0);
            view.status(Words.waitingForAnswer());
            JSONObject pair=current.follow(ctx,c,row,topic,question);
            if(engine==current&&!current.aborted()){view.show(ctx.history.append(id,topic,pair),false);view.status(Words.answerSaved2()+pair.optString("model"));}
        });
    }
    public synchronized void close(){if(closed)return;closed=true;watching=false;reset();timer.shutdownNow();queue.shutdown();}
}
