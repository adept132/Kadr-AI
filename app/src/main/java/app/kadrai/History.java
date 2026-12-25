// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.net.Uri;
import android.os.SystemClock;
import java.util.*;
import org.json.*;

final class History extends SQLiteOpenHelper {
    // All subscriptions and dispatches happen on the main thread.
    final Set<Runnable> listeners = new HashSet<>();

    void notifyChanged() {
        for (Runnable listener : new ArrayList<>(listeners)) listener.run();
    }
    private static History instance;
    static synchronized History get(Context context) {
        if (instance == null) instance = new History(context.getApplicationContext());
        return instance;
    }

    private final Config prefs;
    private History(Context context) { super(context, "answers.db", null, 1);prefs=new Config(context); }
    synchronized void purge(){
        if(prefs.keepDays()==0)return;
        long cutoff=System.currentTimeMillis()-prefs.keepDays()*86400000L;
        SQLiteDatabase db=getWritableDatabase();
        List<String> old=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT id,entry FROM history",null)){
            while(c.moveToNext())try{
                long date=new JSONObject(c.getString(1)).optLong("date");
                if(date>0&&date<cutoff)old.add(c.getString(0));
            }catch(JSONException ignored){}
        }
        for(String key:old)db.delete("history","id=?",new String[]{key});
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, entry TEXT NOT NULL)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int from, int to) {}

    synchronized long save(JSONObject entry) {
        purge();
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("entry", entry.toString());
            long id = db.insertOrThrow("history", null, values);
            db.execSQL("DELETE FROM history WHERE id <= ?", new Object[]{id - 100});
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    synchronized List<JSONObject> read(long id) {
        purge();
        List<JSONObject> rows = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().query("history", null, id > 0 ? "id=?" : null,
                id > 0 ? new String[]{Long.toString(id)} : null, null, null, "id DESC")) {
            while (cursor.moveToNext()) {
                try {
                    rows.add(new JSONObject(cursor.getString(1)).put("id", cursor.getLong(0)));
                } catch (JSONException ignored) { }
            }
        }
        return rows;
    }

    void clear() { getWritableDatabase().delete("history", null, null); }

    synchronized JSONObject append(long id,String topic,JSONObject turn)throws Exception{
        List<JSONObject> rows=read(id);
        if(id<=0||rows.isEmpty())throw new Vision.Problem(Words.entryRemovedFromHistory());
        JSONObject row=rows.get(0);
        TaskFlow.append(row,topic,turn);
        ContentValues values=new ContentValues();
        values.put("entry",row.toString());
        if(getWritableDatabase().update("history",values,"id=?",new String[]{Long.toString(id)})!=1)
            throw new Vision.Problem(Words.entryRemovedFromHistory());
        return row;
    }

    synchronized void rateChange(long id,int index,int score) throws JSONException {
        JSONObject entry=read(id).get(0);
        entry.getJSONArray("reviews").getJSONObject(index).put("rating",score);
        ContentValues values=new ContentValues();
        values.put("entry",entry.toString());
        getWritableDatabase().update("history",values,"id=?",new String[]{Long.toString(id)});
    }
    synchronized void rate(long id, int index, int score) throws JSONException {
        List<JSONObject> rows = read(id);
        if (rows.isEmpty()) return;
        JSONObject entry=rows.get(0);
        entry.getJSONArray("runs").getJSONObject(index).put("rating",score);
        ContentValues values=new ContentValues();
        values.put("entry",entry.toString());
        getWritableDatabase().update("history",values,"id=?",new String[]{Long.toString(id)});
    }

    static final class Attempt {
        final Usage usage = new Usage();
        final long started = SystemClock.elapsedRealtime();
        final long date = System.currentTimeMillis();
        final Uri uri;
        final long detection, queued;
        final List<Uri> images = new ArrayList<>();
        // Transient OCR from the collector. Never persisted in the history entry.
        int controls;
        boolean automatic,emptyTail,filledRows;
        String collected="";
        boolean incomplete(){
            if(emptyTail&&TaskDetector.stem(collected))return true;
            if(filledRows&&TaskDetector.stem(collected)
                    &&collected.trim().matches("(?isu).*\\n\\s*[а-еa-f1-9][.)]$"))return false;
            return TaskFlow.needsMore(collected)&&!(TaskDetector.visualQuiz(collected,controls)
                    &&!collected.trim().matches("(?isu).*(?:если|для|\\n\\s*[а-еa-f1-9][.)])$"));
        }
        long pause(){return incomplete()?TaskFlow.WINDOW:TaskFlow.SERIES_PAUSE;}
        void append(Attempt next){
            images.add(next.uri);
            collected+="\n"+next.collected;
            ocrPages.putAll(next.ocrPages);
            controls+=next.controls;
            emptyTail=next.emptyTail;
            filledRows=next.filledRows;
        }
        boolean follows(Attempt previous,long captured,long now){
            return now>=captured&&now-captured<previous.pause()
                &&(TaskFlow.continuation(previous.collected,collected,controls)
                    ||previous.emptyTail&&TaskFlow.optionTail(collected));
        }
        final Map<Uri,String> ocrPages=new HashMap<>();
        Map<String,int[]> ocrRegions=Collections.emptyMap();
        final JSONArray runs = new JSONArray(),reviews=new JSONArray();
        String category="",courseId="", checks="", sources = "", model = "", route = "", subject = "";
        double cost = -1;
        boolean blocked,skipped,manual,reused,discussion,forceReview;
        String cacheKey="";
        int status;
        long uploadStart, uploaded, first;
        String answer = "";
        String error = "";

        Attempt(Uri image, long lag, long enqueued) {
            uri = image;
            images.add(image);
            detection = lag;
            queued = Math.max(0, started - enqueued);
        }

        JSONObject result(Config config) throws JSONException {
            long end = SystemClock.elapsedRealtime();
            JSONArray uris = new JSONArray();
            for (Uri image : images) uris.put(image.toString());
            return new JSONObject().put("uri", images.get(0).toString()).put("date", date)
                .put("forcedReview",forceReview).put("cacheKey",cacheKey).put("reused",reused).put("images",uris).put("runs",runs).put("reviews",reviews).put("sources",sources).put("route",route)
                .put("courseId",courseId).put("checks",checks).put("category",category).put("subject",subject).put("destinations",config.destinations())
                .put("model", skipped ? Words.onDeviceFilter() : config.local() ? Words.localTest() : model.isEmpty() ? config.provider().title() + " · " + config.model() : model)
                .put("textOnly",config.enabled("textOnly")).put("local", config.local()).put("address", config.url())
                .put("format", Config.formats()[config.format()])
                .put("skipped",skipped).put("answer", answer).put("error", error)
                .put("input", usage.input).put("output", usage.output).put("cached", usage.cached)
                .put("cost", config.local() ? 0 : cost)
                .put("billed", usage.charge >= 0)
                .put("detect", detection).put("queue", queued)
                .put("prepare", (uploadStart > 0 ? uploadStart : end) - started)
                .put("upload", uploaded > 0 ? uploaded - uploadStart : -1)
                .put("wait", first > 0 && uploaded > 0 ? first - uploaded : -1)
                .put("stream", first > 0 ? end - first : -1)
                .put("response", uploaded > 0 ? end - uploaded : -1)
                .put("total", end - started + queued);
        }
    }
}
