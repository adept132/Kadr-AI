// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.*;
import android.content.*;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import org.json.JSONObject;
import java.util.*;
import java.util.concurrent.*;

public final class WatchService extends Service {
    static final String CANCEL="app.kadrai.CANCEL";
    private final java.util.concurrent.atomic.AtomicInteger backlog=new java.util.concurrent.atomic.AtomicInteger();
    static volatile int queued,activeToken;
    private void enqueue(Runnable work){
        if(backlog.incrementAndGet()>32){
            backlog.decrementAndGet();
            ui.post(()->update(Words.queueFullTryAgainLater()));return;
        }
        queued=backlog.get();ui.post(()->{if(!closed)update(state);});
        worker.execute(()->{
            queued=backlog.decrementAndGet();
            if(!closed)work.run();
        });
    }
    static final String STOP = "app.kadrai.STOP";
    static final String SESSION = "session";
    static final String ANSWERS = "answers";
    static volatile boolean running;
    static volatile String state = "";
    static Runnable refresh;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ScheduledExecutorService monitor = Executors.newSingleThreadScheduledExecutor();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Engine engine = new Engine();
    private final List<Uri> batch = new ArrayList<>();
    private long firstQueued, firstLag;
    private static final class Candidate {
        String id;
        long modified;
        Candidate(String id,long modified) { this.id=id; this.modified=modified; }
    }
    private final Set<String> seen = new HashSet<>();
    private final Map<String, Long> pending = new HashMap<>();
    private final Object scheduleLock = new Object();
    private ScheduledFuture<?> nextScan;
    private NotificationManager notices;
    private FloatingAnswer floating;
    private Uri tree, children;
    private Config config;
    private boolean ready;
    private int number;
    static final String RETRY = "app.kadrai.RETRY";
    static volatile boolean single,collecting;
    static final String CHANGE_SERIES="app.kadrai.CHANGE_SERIES";
    private static final java.util.concurrent.atomic.AtomicInteger IDS =
        new java.util.concurrent.atomic.AtomicInteger((int)(System.currentTimeMillis() % 1000000000) + 100);
    private final Set<Long> retries = new HashSet<>();
    private long deadline;
    private int partialId;
    private long lastPreview;
    private String until = "";
    private static final String SOLVE="app.kadrai.SOLVE",DROP="app.kadrai.DROP";
    private static final class Series {
        final History.Attempt attempt;
        final int index,token=IDS.incrementAndGet();
        final long captured;
        final android.graphics.Bitmap thumbnail;
        Series(History.Attempt a,int i,long now,android.graphics.Bitmap thumbnail){
            this.thumbnail=thumbnail;
            attempt=a;index=i;captured=now;
        }
    }
    private volatile Series series;
    private static volatile WatchService active;
    static int pendingToken(){
        WatchService service=active;
        Series pending=service==null?null:service.series;
        return pending==null||service.closed||service.expired()?0:pending.token;
    }
    static void solveFromTile(int token){
        WatchService service=active;
        if(service==null||token==0||pendingToken()!=token)return;
        try{service.worker.execute(()->service.control(token,true));}
        catch(RejectedExecutionException stopped){ /* Session already ended. */ }
    }
    private static final String BYPASS="app.kadrai.BYPASS";
    // A skipped image must never be persisted just to make a manual retry possible.
    private final Map<Integer,List<Uri>> skippedImages=new LinkedHashMap<>();
    private PendingIntent control(Series item,String action){
        return PendingIntent.getService(this,item.token,new Intent(this,WatchService.class)
            .setAction(action).putExtra("token",item.token),PendingIntent.FLAG_IMMUTABLE);
    }

    private void collect(History.Attempt next,int index){
        long now=next.started-next.queued;
        Series old=series;
        if(old!=null&&old.attempt.images.contains(next.uri)&&now-old.captured<old.attempt.pause())return;
        engine.inspectSeries(this,next,config);
        if(old!=null&&!next.follows(old.attempt,old.captured,now)){
            if(now-old.captured<old.attempt.pause()&&config.tasksOnly()
                    &&!TaskDetector.likely(next.collected)&&!next.incomplete()){
                Series retained=old;
                ui.post(()->{if(series==retained)update(Words.unrelatedSkipped());});
                return;
            }
            flush(old);old=null;
        }
        if(closed||expired())return;
        History.Attempt a=old==null?next:old.attempt;
        if(old!=null){
            if(a.images.contains(next.uri))return;
            a.append(next);
        }
        if(a.images.size()==5){
            series=null;
            process(a,index);
            return;
        }
        android.graphics.Bitmap preview=null;
        if(!config.incognito()&&!config.shield())try{
            preview=Prepared.decode(this,next.uri,config,480);
        }catch(Exception ignored){ /* A preview is optional. */ }
        if(closed||expired())return;
        Series item=new Series(a,index,now,preview);
        series=item;
        long pause=a.pause();
        ui.post(()->{if(series==item)update(a.images.size()+Words.of5()+" · "+(pause==TaskFlow.WINDOW?Words.waitForPart():Words.seriesWait()));});
        monitor.schedule(()->{
            if(!closed&&series==item)enqueue(()->flush(item));
        },Math.max(0,pause-Math.max(0,SystemClock.elapsedRealtime()-now)),TimeUnit.MILLISECONDS);
    }
    private void flush(Series item){
        if(series!=item||closed||expired())return;
        series=null;
        process(item.attempt,item.index);
    }

    private void control(int token,boolean solve){
        Series item=series;
        if(item==null||item.token!=token||closed||expired())return;
        series=null;
        if(solve){
            item.attempt.manual=true;
            process(item.attempt,item.index);
        }
        else ui.post(()->update(Words.batchResetWaitingForANew()));
    }

    private boolean expired() {
        return deadline > 0 && SystemClock.elapsedRealtime() >= deadline;
    }

    static Intent retry(Context context, long id) {
        return new Intent(context, WatchService.class).setAction(RETRY).putExtra("id", id);
    }
    private volatile boolean closed;
    private final ContentObserver changes = new ContentObserver(null) {
        @Override public void onChange(boolean selfChange) { schedule(75); }
    };

    static NotificationManager channels(Context ctx) {
        NotificationManager m = ctx.getSystemService(NotificationManager.class);
        m.createNotificationChannel(new NotificationChannel(SESSION, Words.testMode(), NotificationManager.IMPORTANCE_LOW));
        m.createNotificationChannel(new NotificationChannel(ANSWERS, Words.answers(), NotificationManager.IMPORTANCE_HIGH));
        return m;
    }

    private Notification.Builder base(String channel, String title, String text) {
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, channel).setSmallIcon(R.drawable.mark)
            .setColor(0xff007760).setContentTitle(title).setContentText(text)
            .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open);
    }

    private Notification sessionNotice() {
        PendingIntent stop = PendingIntent.getService(this, 1,
            new Intent(this, WatchService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        String title = single ? Words.retryRequest() : config.local() ? Words.localTest() : Words.testModeOn();
        title += until+(config.incognito()?Words.privateText2():"")+(queued>0?Words.queued()+queued:"");
        Notification.Builder notice=base(SESSION,title,state).setOnlyAlertOnce(true).setOngoing(true);
        Series item=series;
        if(item!=null){
            if(item.thumbnail!=null&&!config.incognito()&&!config.shield())
                notice.setStyle(new Notification.BigPictureStyle().bigPicture(item.thumbnail)
                        .setSummaryText(state));
            else notice.setStyle(new Notification.BigTextStyle().bigText(state));
            notice.addAction(new Notification.Action.Builder(null,Words.solveNow(),control(item,SOLVE)).build());
            notice.addAction(new Notification.Action.Builder(null,Words.reset(),control(item,DROP)).build());
        }
        if(activeToken!=0){
            Intent cancel=new Intent(this,WatchService.class).setAction(CANCEL).putExtra("job",activeToken);
            notice.addAction(new Notification.Action.Builder(null,Words.cancel2(),PendingIntent.getService(this,activeToken,cancel,PendingIntent.FLAG_IMMUTABLE)).build());
        }else if(item==null&&!single){
            PendingIntent change=PendingIntent.getService(this,3,new Intent(this,WatchService.class).setAction(CHANGE_SERIES),PendingIntent.FLAG_IMMUTABLE);
            notice.addAction(new Notification.Action.Builder(null,collecting?Words.noGrouping():Words.autoGroup2(),change).build());
        }
        return notice.addAction(new Notification.Action.Builder(null,Words.stop(),stop).build()).build();
    }

    private void answer(String title, String text) {
        if (closed) return;
        Notification n = base(ANSWERS, title, text).setAutoCancel(true)
            .setStyle(new Notification.BigTextStyle().bigText(text)).build();
        notices.notify((int)(SystemClock.elapsedRealtime() % 1000000000) + 2, n);
    }

    private void update(String text) {
        if (closed) return;
        state = text;
        notices.notify(1, sessionNotice());
        redraw();
    }

    private void redraw() {
        QuickTile.sync(this);
        SolveTile.sync(this);
        if (refresh != null) refresh.run();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || STOP.equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if(BYPASS.equals(intent.getAction())){
            List<Uri> pages=skippedImages.remove(intent.getIntExtra("notice",0));
            if(!running)stopSelf();
            else if(pages==null||single||closed||expired())update(Words.retryUnavailable());
            else enqueue(()->{
                History.Attempt retry=new History.Attempt(pages.get(0),-1,SystemClock.elapsedRealtime());
                retry.images.addAll(pages.subList(1,pages.size()));
                retry.manual=true;
                process(retry,0);
            });
            return START_NOT_STICKY;
        }
        if(CANCEL.equals(intent.getAction())){
            if(!running)stopSelf();
            else if(activeToken!=0&&activeToken==intent.getIntExtra("job",-1)){
                engine.abort();update(Words.cancellingCurrentRequest());
            }
            return START_NOT_STICKY;
        }
        if(CHANGE_SERIES.equals(intent.getAction())){
            if(!running)stopSelf();
            else if(!closed&&!single)monitor.execute(()->{
                if(!batch.isEmpty()){
                    ui.post(()->update(Words.finishTheCurrentBatchBeforeSwitching()));
                    return;
                }
                boolean enabled=!collecting;
                collecting=enabled;
                worker.execute(()->{
                    if(series!=null){
                        collecting=!enabled;
                        ui.post(()->update(Words.finishTheCurrentBatchBeforeSwitching()));
                        return;
                    }
                    config.sessionAuto=enabled;
                    ui.post(()->update(enabled?Words.autoGroupUpTo5Images():
                        config.batch()==1?Words.waitingForANewImage():Words.waitingForABatchOf()+config.batch()+Words.images()));
                });
            });
            return START_NOT_STICKY;
        }
        if(SOLVE.equals(intent.getAction())||DROP.equals(intent.getAction())){
            if(!running)stopSelf();
            else if(!closed)worker.execute(()->control(intent.getIntExtra("token",0),SOLVE.equals(intent.getAction())));
            return START_NOT_STICKY;
        }
        boolean retry = RETRY.equals(intent.getAction());
        if (closed) return START_NOT_STICKY;
        if (running) {
            if (retry && !single && !expired()) queueRetry(intent.getLongExtra("id", -1),intent.getBooleanExtra("forceReview",false));
            return START_NOT_STICKY;
        }
        single = retry;
        config = new Config(this);
        collecting=config.autoSeries();
        notices = channels(this);
        active=this;
        running = true;
        KadrWidget.sync(this);
        state = single ? Words.preparingRetry() : Words.checkingFolder();
        if (!single && config.minutes() > 0) {
            long duration = config.minutes() * 60000L;
            deadline = SystemClock.elapsedRealtime() + duration;
            until = Words.until() + android.text.format.DateFormat.getTimeFormat(this)
                .format(new Date(System.currentTimeMillis() + duration));
            monitor.schedule(() -> ui.post(() -> { if (!closed) stopSelf(); }), duration, TimeUnit.MILLISECONDS);
        }
        startForeground(1, sessionNotice());
        redraw();
        if (single) {
            queueRetry(intent.getLongExtra("id", -1),intent.getBooleanExtra("forceReview",false));
            return START_NOT_STICKY;
        }
        try {
            tree = Uri.parse(config.folder());
            children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                    DocumentsContract.getTreeDocumentId(tree));
            getContentResolver().registerContentObserver(children, true, changes);
            try {
                getContentResolver().registerContentObserver(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,true,changes);
            } catch (SecurityException ignored) { /* SAF observer and polling remain active. */ }
            schedule(0);
        } catch (RuntimeException ex) {
            folderError();
        }
        return START_NOT_STICKY;
    }

    private void queueRetry(long id, boolean verify) {
        if (!retries.add(id)) return;
        enqueue(() -> {
            try {
                List<JSONObject> rows = id > 0 ? History.get(this).read(id) : Collections.emptyList();
                if (rows.isEmpty()) throw new IllegalStateException();
                JSONObject row = rows.get(0);
                Uri uri = Uri.parse(row.getString("uri"));
                if (!row.optString("destinations", row.optString("address")).equals(config.destinations())
                        || (verify ? !Smart.canForce(config) || !row.optString("error").isEmpty()
                            || row.optBoolean("skipped") || row.optString("answer").isEmpty()
                            || row.optBoolean("textOnly")!=config.enabled("textOnly")
                            : row.optString("error").isEmpty())
                        || (!config.local() && !config.configured())
                        || row.getBoolean("local") != config.local()
                        || !row.getString("address").equals(config.url())
                        || !DocumentsContract.getTreeDocumentId(uri).equals(
                            DocumentsContract.getTreeDocumentId(Uri.parse(config.folder())))
                        || !Objects.equals(uri.getAuthority(), Uri.parse(config.folder()).getAuthority()))
                    throw new IllegalStateException();
                History.Attempt attempt = new History.Attempt(uri, -1, SystemClock.elapsedRealtime());
                attempt.manual=true;attempt.forceReview=verify;
                org.json.JSONArray images = row.optJSONArray("images");
                if (images != null) {
                    for (int i=1;i<images.length();i++) {
                        Uri other = Uri.parse(images.getString(i));
                        if (!Objects.equals(uri.getAuthority(),other.getAuthority()) ||
                                !DocumentsContract.getTreeDocumentId(uri).equals(DocumentsContract.getTreeDocumentId(other)))
                            throw new IllegalStateException();
                        attempt.images.add(other);
                    }
                }
                if (!closed && !expired()) process(attempt, 0);
            } catch (Exception ex) {
                ui.post(() -> answer(Words.retryUnavailable(), Words.checkHistoryFolderProviderAndMode()));
            } finally {
                ui.post(() -> {
                    retries.remove(id);
                    if (!closed && single) stopSelf();
                });
            }
        });
    }

    private void folderError() {
        if (closed) return;
        answer(Words.noAccessToImages(), Words.selectYourScreenshotFolderAgain());
        stopSelf();
    }

    private void schedule(long delay) {
        synchronized (scheduleLock) {
            if (closed || monitor.isShutdown()) return;
            if (nextScan != null && !nextScan.isDone()) {
                if (nextScan.getDelay(TimeUnit.MILLISECONDS) <= delay) return;
                nextScan.cancel(false);
            }
            nextScan = monitor.schedule(this::scan, delay, TimeUnit.MILLISECONDS);
        }
    }

    private void scan() {
        synchronized (scheduleLock) { nextScan = null; }
        if (closed) return;
        if (expired()) { stopSelf(); return; }
        String[] columns = {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_LAST_MODIFIED};
        // The first snapshot is a baseline. Only files whose size has settled are queued.
        try (Cursor cursor = getContentResolver().query(children, columns, null, null, null)) {
            if (cursor == null || cursor.getExtras().getBoolean(DocumentsContract.EXTRA_LOADING))
                throw new IllegalStateException();
            List<Candidate> found = new ArrayList<>();
            Set<String> current = new HashSet<>();
            while (!closed && cursor.moveToNext()) {
                String id = cursor.getString(0);
                String mime = cursor.getString(1);
                if (seen.contains(id) || !isScreenshotCandidate(cursor.getString(3), mime)) continue;
                if (!ready) {
                    seen.add(id);
                    continue;
                }
                current.add(id);
                long size = cursor.getLong(2);
                long stamp = size*31 + cursor.getLong(4);
                Long previous = pending.put(id, stamp);
                if (size <= 0 || previous == null || previous != stamp) continue;
                pending.remove(id);
                seen.add(id);
                found.add(new Candidate(id,cursor.getLong(4)));
            }
            found.sort(Comparator.comparingLong((Candidate x) -> x.modified).thenComparing(x -> x.id));
            for (Candidate item : found) {
                if (batch.isEmpty()) {
                    firstLag = item.modified > 0 ? Math.max(0,System.currentTimeMillis()-item.modified) : -1;
                    firstQueued = SystemClock.elapsedRealtime();
                }
                batch.add(DocumentsContract.buildDocumentUriUsingTree(tree,item.id));
                if (!collecting && batch.size() < config.batch()) {
                    String wait = Words.batch2() + batch.size() + Words.of() + config.batch() + Words.waitingForNextImage();
                    ui.post(() -> update(wait));
                    continue;
                }
                List<Uri> images = new ArrayList<>(batch);
                batch.clear();
                int index = ++number;
                long lag = firstLag, queued = firstQueued;
                enqueue(() -> {
                    History.Attempt a = new History.Attempt(images.get(0),lag,queued);
                    a.images.addAll(images.subList(1,images.size()));
                    if(config.autoSeries())collect(a,index);else process(a,index);
                });
            }
            pending.keySet().retainAll(current);
            if (!ready) {
                ready = true;
                ui.post(() -> update(Words.waitingForANewScreenshot()));
            }
            // Some file providers do not emit a change event for images from System UI.
            boolean awake=getSystemService(PowerManager.class).isInteractive();
            schedule(pending.isEmpty() ? (awake ? 1100 : 5000) : 150);
        } catch (RuntimeException ex) {
            ui.post(this::folderError);
        }
    }

    static boolean isScreenshotCandidate(String name, String mime) {
        return name != null && !name.isEmpty() && !name.startsWith(".")
            && mime != null && mime.startsWith("image/");
    }

    static Notification.Builder styleAnswer(Notification.Builder builder,String value,boolean failure) {
        AnswerSections sections=new AnswerSections(value);
        String expanded=failure?value:AnswerView.plain(sections.display());
        String compact=failure?value:AnswerView.plain(sections.summary());
        if(!failure)expanded=AnswerSections.preview(expanded,960);
        android.text.SpannableString big=new android.text.SpannableString(expanded);
        if(!failure && sections.structured) {
            big.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),0,Words.answers2().trim().length(),0);
            int start=expanded.indexOf(Words.explanations());
            if(start>=0) big.setSpan(new android.text.style.StyleSpan(android.graphics.Typeface.BOLD),start+2,start+2+Words.explanations().trim().length(),0);
        }
        return builder.setContentText(AnswerSections.preview(compact.isEmpty()?expanded:compact,180))
                .setStyle(new Notification.BigTextStyle().bigText(big));
    }

    private void showReply(int notice, String title, String text, long id, boolean failure, boolean complete) {
        if (closed) return;
        Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("id", id);
        Intent target=open;
        if(complete&&!failure){
            target=new Intent(this,FullAnswerActivity.class).putExtra("id",id)
                .putExtra("discuss",id>0&&!config.local()&&!title.endsWith(Words.skipped()))
                .setData(android.net.Uri.parse("kadr:answer/"+id+"/"+notice));
            if(id<=0) {
                FullAnswerActivity.remember(notice,text);
                target.putExtra("temporary",notice);
            }
        }
        PendingIntent details = PendingIntent.getActivity(this, notice, target,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = styleAnswer(base(ANSWERS,title,""),text,failure).setContentIntent(details)
            .setOnlyAlertOnce(true).setAutoCancel(true);
        if(failure&&skippedImages.containsKey(notice)){
            Intent intent=new Intent(this,WatchService.class).setAction(BYPASS).putExtra("notice",notice);
            PendingIntent send=PendingIntent.getService(this,notice,intent,PendingIntent.FLAG_ONE_SHOT|PendingIntent.FLAG_IMMUTABLE);
            builder.addAction(new Notification.Action.Builder(null,Words.skipFilter(),send).build());
        }else if (failure && id > 0) {
            PendingIntent retry = PendingIntent.getForegroundService(this, notice, retry(this, id),
                PendingIntent.FLAG_ONE_SHOT | PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            builder.addAction(new Notification.Action.Builder(null, title.endsWith(Words.skipped())?Words.skipFilter():Words.retry(), retry).build());
        }
        if (!failure && id>0) {
            if(text.length()>180||text.split("\\n").length>5)
                builder.addAction(new Notification.Action.Builder(null,Words.openFullAnswer(),details).build());
            PendingIntent discuss=PendingIntent.getActivity(this,notice,new Intent(open).setAction("app.kadrai.DISCUSS"),
                PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            if(!config.local()&&!title.endsWith(Words.skipped()))
                builder.addAction(new Notification.Action.Builder(null,Words.ask(),discuss).build());
            PendingIntent copy=PendingIntent.getBroadcast(this,notice,new Intent(this,CopyAnswer.class)
                .putExtra("id",id),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
            builder.addAction(new Notification.Action.Builder(null,Words.copy(),copy).build());
        }
        if(complete&&!failure&&id<=0)builder.setTimeoutAfter(60000);
        if(config.incognito())builder.setTimeoutAfter(60000).setVisibility(Notification.VISIBILITY_SECRET);
        notices.notify(notice, builder.build());
    }

    private void process(History.Attempt attempt,int index){
        if(closed)return;
        engine.next();activeToken=IDS.incrementAndGet();
        ui.post(()->update(Words.checkingImage()));
        try{runAttempt(attempt,index);}
        finally{
            boolean cancelled=engine.aborted();
            activeToken=0;
            ui.post(()->{
                if(closed)return;
                if(cancelled&&partialId!=0){notices.cancel(partialId);partialId=0;}
                update(cancelled?Words.requestCancelledOtherImagesRemainQueued():state);
            });
        }
    }
    private void runAttempt(History.Attempt attempt, int index) {
        if (closed || expired()) return;
        int notice = IDS.incrementAndGet();
        String label = index == 0 ? Words.retry2() : (attempt.images.size()>1 ? Words.batch3() : Words.image()) + index;
        ui.post(() -> update(label + Words.processing()));
        lastPreview = 0;
        try {
            attempt.answer = engine.analyze(this, attempt, config, text -> {
                synchronized (this) {
                long now = SystemClock.elapsedRealtime();
                if (lastPreview != 0 && now - lastPreview < 500) return;
                lastPreview = now;
                ui.post(() -> {
                    if (closed || expired()||engine.aborted()||config.incognito()) return;
                    partialId = notice;
                    showReply(notice, label + Words.receivingAnswer(), text, 0, false, false);
                });
                }
            });
        } catch (Engine.Duplicate ignored) {
            ui.post(()->{ if (!closed) update(Words.duplicateSkippedWaitingForNextImage()); });
            return;
        } catch (Exception ex) {
            if (attempt.runs.length()==0 && attempt.uploadStart==0) attempt.cost=0;
            attempt.error = Words.checkYourConnectionAndApiSettings();
            if (ex instanceof Vision.Problem) attempt.error = ex.getMessage();
            if (ex instanceof java.io.FileNotFoundException || ex instanceof SecurityException)
                attempt.error = Words.originalImageUnavailable();
            if (ex instanceof java.net.SocketTimeoutException) attempt.error = Words.apiRequestTimedOut();
            if (ex instanceof org.json.JSONException) attempt.error = Words.unexpectedResponseFormat();
        }
        if (closed||engine.aborted()) return;
        if(!config.local()&&attempt.error.isEmpty()&&attempt.images.size()==1&&attempt.courseId.isEmpty()
                &&config.sections()&&(config.chat()||"one".equals(config.route()))&&NormalBounds.abstained(attempt.answer)){
            String recognized=attempt.ocrPages.get(attempt.uri);
            if(recognized==null){
                try{recognized=engine.inspect(this,attempt,config);}catch(Exception unavailable){recognized="";}
            }
            if(closed)return;
            String estimate=NormalBounds.estimate(recognized,attempt.answer);
            if(!estimate.isEmpty()){
                attempt.answer=estimate;
                attempt.model+=Words.localEstimate();
                attempt.checks+=Words.practicalBoundsWereInterpretedAs3();
            }
        }
        long saved = 0;
        try {
            JSONObject result=attempt.result(config);
            if(engine.aborted()||closed)return;
            if(Protection.save(config,attempt))saved = History.get(this).save(result);
        } catch (Exception ex) {
            ui.post(() -> answer(Words.historyUnavailable(), Words.checkAvailableStorageOnThisDevice()));
        }
        long id = saved;
        ui.post(() -> {
            if (closed) return;
            partialId = 0;
            if(attempt.skipped&&!attempt.blocked&&!single){
                if(skippedImages.size()>=8)skippedImages.remove(skippedImages.keySet().iterator().next());
                skippedImages.put(notice,new ArrayList<>(attempt.images));
            }
            boolean failed = !attempt.error.isEmpty();
            String text = failed ? attempt.error : attempt.answer;
            showReply(notice, label + (attempt.skipped ? Words.skipped2() : failed ? Words.error2() : Words.done()), text, id, failed, true);
            if (!failed && !single && config.enabled("overlay")) {
                if (floating==null) floating=new FloatingAnswer(this);
                floating.show(text,config.number("scale",100));
            }
            History.get(this).notifyChanged();
            if (!single&&series==null) update(index == 0 ? Words.waitingForANewScreenshot() : Words.waitingForANewScreenshotProcessed() + index);
        });
    }

    @Override public void onDestroy() {
        closed = true;
        if(active==this)active=null;
        series=null;
        if (partialId != 0) notices.cancel(partialId);
        queued=activeToken=0;
        running = false;
        collecting=false;
        KadrWidget.sync(this);
        if (floating!=null) floating.close();
        single = false;
        state = "";
        getContentResolver().unregisterContentObserver(changes);
        monitor.shutdownNow();
        worker.shutdownNow();
        engine.cancel();
        stopForeground(STOP_FOREGROUND_REMOVE);
        redraw();
        super.onDestroy();
    }
}
