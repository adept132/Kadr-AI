// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.InputStream;
import java.util.*;
import java.util.concurrent.*;
import org.json.JSONObject;

public class HistoryActivity extends BaseActivity {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private LinearLayout page;
    private long selected;
    private String query="";
    private boolean expanded;
    private int generation;
    // A preview or a formula can grow after the first layout. Only follow the
    // current conversation, and give control back as soon as the reader interacts.
    private int followTicket=-1;
    private final class ConversationScroll extends ScrollView {
        ConversationScroll(){super(HistoryActivity.this);}
        @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
            super.onLayout(changed,l,t,r,b);
            if(followTicket==generation && getChildCount()>0)
                scrollTo(0,getChildAt(0).getHeight());
        }
        @Override public boolean dispatchTouchEvent(MotionEvent event){
            if(event.getActionMasked()==MotionEvent.ACTION_DOWN)followTicket=-1;
            return super.dispatchTouchEvent(event);
        }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent event){
            if(event.getActionMasked()==MotionEvent.ACTION_SCROLL)followTicket=-1;
            return super.dispatchGenericMotionEvent(event);
        }
        @Override public boolean dispatchKeyEvent(KeyEvent event){
            if(event.getAction()==KeyEvent.ACTION_DOWN)followTicket=-1;
            return super.dispatchKeyEvent(event);
        }
        @Override protected void onScrollChanged(int x,int y,int oldX,int oldY){
            super.onScrollChanged(x,y,oldX,oldY);
            if(y<oldY&&!isInLayout())followTicket=-1;
        }
    }
    private android.webkit.WebView formulas;
    private final Engine threadEngine=new Engine();
    private final ExecutorService chatWorker=Executors.newSingleThreadExecutor();
    private final Map<Long,String> topics=new HashMap<>();
    private final Map<String,String> drafts=new HashMap<>();
    private final Map<String,String> failures=new HashMap<>();
    private String pending="",pendingText="";
    private FrameLayout stage;
    private View home;
    private LinearLayout history,rail,column,header,dock;
    private ScrollView feed,index;
    private boolean split,active;
    private int report,position;
    private List<JSONObject> records=Collections.emptyList();
    private void clearPage() {
        if(page!=null)page.removeAllViews();
        if(formulas!=null){formulas.destroy();formulas=null;}
    }
    private final Runnable changed=()->{if(active)load();};
    private LinearLayout vertical(){
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);return layout;
    }
    private void hideKeyboard(){
        if(stage!=null)getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(stage.getWindowToken(),0);
    }
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        active=saved!=null?saved.getBoolean("history"):getClass()!=MainActivity.class||getIntent().getLongExtra("id",0)>0;
        selected=saved!=null?saved.getLong("id"):getIntent().getLongExtra("id",0);
        if(saved!=null){
            query=saved.getString("query","");expanded=saved.getBoolean("expanded");report=saved.getInt("report");
            topics.put(selected,saved.getString("branch",TaskFlow.ALL));
            position=saved.getInt("indexPosition");
            Bundle savedText=saved.getBundle("threadDrafts");
            if(savedText!=null)for(String key:savedText.keySet())drafts.put(key,savedText.getString(key,""));
        }
        if(getClass()!=MainActivity.class)mount(null);
    }
    final void mount(View start){
        stage=new FrameLayout(this);home=start;
        if(home!=null)stage.addView(home,-1,-1);
        history=new LinearLayout(this);
        history.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        stage.addView(history,-1,-1);
        index=new ScrollView(this);rail=vertical();index.addView(rail,-1,-2);index.setBackgroundColor(WHITE);
        history.addView(index,new LinearLayout.LayoutParams(dp(320),-1));
        column=vertical();history.addView(column,new LinearLayout.LayoutParams(0,-1,1));
        header=vertical();column.addView(header,-1,-2);
        feed=new ConversationScroll();page=vertical();feed.addView(page,-1,-2);
        column.addView(feed,new LinearLayout.LayoutParams(-1,0,1));
        dock=vertical();column.addView(dock,-1,-2);
        split=getResources().getConfiguration().screenWidthDp>=800&&!enlarged();
        history.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            boolean wide=r-l-v.getPaddingLeft()-v.getPaddingRight()>=dp(800)&&!enlarged();
            if(active&&r>l&&wide!=split){split=wide;load();}
        });
        column.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int side=Math.max(dp(16),(r-l-dp(720))/2);
            header.setPadding(side,dp(10),side,dp(8));page.setPadding(side,dp(8),side,dp(20));
            dock.setPadding(side,dp(8),side,dp(10));
        });
        history.setVisibility(active?View.VISIBLE:View.GONE);
        if(home!=null)home.setVisibility(active?View.GONE:View.VISIBLE);
        history.getViewTreeObserver().addOnGlobalLayoutListener(()->{
            if(!active||dock.getVisibility()!=View.VISIBLE||header.getChildCount()==0)return;
            View title=header.getChildAt(0);
            android.graphics.Rect visible=new android.graphics.Rect();
            history.getWindowVisibleDisplayFrame(visible);
            boolean keyboard=android.os.Build.VERSION.SDK_INT>=30&&history.getRootWindowInsets()!=null
                    ?history.getRootWindowInsets().isVisible(WindowInsets.Type.ime())
                    :history.getRootView().getHeight()-visible.bottom>dp(110);
            if(keyboard==(title.getVisibility()==View.VISIBLE)){
                title.setVisibility(keyboard?View.GONE:View.VISIBLE);
                if(threadDetails!=null&&enlarged()&&!threadDetails.isSelected())
                    threadDetails.setVisibility(keyboard?View.GONE:View.VISIBLE);
                if(keyboard){
                    int ticket=generation;
                    feed.post(()->{if(ticket==generation)feed.scrollTo(0,page.getHeight());});
                }
            }
        });
        setContentView(stage);
    }
    final boolean inHistory(){return active;}
    final void conversations(long id){
        active=true;selected=id;report=0;history.setVisibility(View.VISIBLE);
        if(home!=null)home.setVisibility(View.GONE);
        history.requestApplyInsets();load();
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);setIntent(intent);
        if(intent.getLongExtra("id",0)>0)conversations(intent.getLongExtra("id",0));
    }
    private void leave(){
        hideKeyboard();
        if(home==null){finish();return;}
        active=false;generation++;history.setVisibility(View.GONE);home.setVisibility(View.VISIBLE);
        home.requestApplyInsets();clearPage();dock.removeAllViews();rail.removeAllViews();records=Collections.emptyList();
    }
    @Override public void onBackPressed(){
        if(!active){super.onBackPressed();return;}
        hideKeyboard();
        if(report!=0){report=0;load();}
        else if(selected!=0&&!split){selected=0;load();}
        else leave();
    }
    @Override public void onSaveInstanceState(Bundle out) {
        out.putBoolean("history",active);out.putLong("id",selected);out.putString("query",query);
        out.putBoolean("expanded",expanded);out.putInt("report",report);out.putInt("indexPosition",position);
        out.putString("branch",topics.getOrDefault(selected,TaskFlow.ALL));
        Bundle stash=new Bundle();int n=0;
        for(Map.Entry<String,String> e:drafts.entrySet())if(!e.getValue().isEmpty()&&n++<16)stash.putString(e.getKey(),e.getValue());
        out.putBundle("threadDrafts",stash);super.onSaveInstanceState(out);
    }
    @Override protected void onStart(){
        super.onStart();History.get(this).listeners.add(changed);if(active)load();
    }
    @Override protected void onStop() {
        History.get(this).listeners.remove(changed);
        super.onStop();
    }

    @Override protected void onDestroy() {
        generation++;
        clearPage();
        threadEngine.cancel();chatWorker.shutdownNow();io.shutdownNow();
        super.onDestroy();
    }

    private int dp(int n) { return Math.round(getResources().getDisplayMetrics().density * n); }

    private TextView text(String s, int size) {
        TextView label = new TextView(this);
        label.setText(s);
        label.setTextSize(size);
        label.setTextColor(INK);
        label.setPadding(dp(12), dp(9), dp(12), dp(9));
        label.setLineSpacing(dp(3), 1);
        page.addView(label, -1, -2);
        return label;
    }

    private void action(String s, View.OnClickListener click) {
        Button b = new Button(this);
        styleButton(b);
        b.setAllCaps(false);
        b.setText(s);
        if(s.startsWith(Words.continueText())||s.startsWith(Words.retry())||s.startsWith(Words.send()))primaryButton(b);
        if(s.startsWith(Words.clear())||s.startsWith(Words.delete())){b.setTextColor(ALERT);b.setBackground(touch(WHITE,14,LINE));}
        b.setOnClickListener(click);
        LinearLayout.LayoutParams layout=new LinearLayout.LayoutParams(-1,-2);
        layout.setMargins(0,dp(4),0,dp(4));
        page.addView(b,layout);
    }

    private void load(){
        if(!active||isDestroyed())return;
        int ticket=++generation;
        io.execute(()->{
            try{
                List<JSONObject> rows=History.get(this).read(0);
                runOnUiThread(()->{if(active&&!isDestroyed()&&generation==ticket){records=rows;drawHistory(ticket);}});
            }catch(android.database.sqlite.SQLiteException ex){
                runOnUiThread(()->{
                    if(ticket!=generation||isDestroyed())return;
                    selected=0;report=0;records=Collections.emptyList();drawHistory(ticket);
                    action(Words.reload(),v->load());toast(Words.couldNotReadHistory());
                });
            }
        });
    }
    private void drawHistory(int ticket){
        followTicket=-1;clearPage();threadDetails=null;rail.removeAllViews();header.removeAllViews();dock.removeAllViews();dock.setVisibility(View.GONE);
        index.setVisibility(split?View.VISIBLE:View.GONE);
        rail.setPadding(dp(14),dp(16),dp(14),dp(24));
        if(split){
            LinearLayout restore=page;page=rail;overview(records);page=restore;
            index.post(()->index.scrollTo(0,position));
        }
        if(report!=0){
            heading(header,report==1?Words.modelStatistics():Words.responseTimes(),v->onBackPressed());
            if(report==1)stats(records);else diagnostics(records);
        }else if(selected!=0){
            JSONObject chosen=null;for(JSONObject r:records)if(r.optLong("id")==selected){chosen=r;break;}
            if(split) {
                TextView name=new TextView(this);name.setText(Words.chat());name.setTextSize(22);name.setTypeface(Typeface.DEFAULT_BOLD);name.setTextColor(INK);
                name.setAccessibilityHeading(true);header.addView(name);
            }else heading(header,Words.chat(),v->onBackPressed());
            if(chosen==null)text(Words.thisEntryWasDeleted(),16);else details(chosen,ticket);
        }else if(!split){
            overview(records);
            feed.post(()->feed.scrollTo(0,position));
        }else{
            TextView intro=text(Words.selectAChat(),22);intro.setGravity(Gravity.CENTER);intro.setTypeface(Typeface.DEFAULT_BOLD);
            intro.setCompoundDrawables(null,icon("chat",GREEN,44),null,null);intro.setCompoundDrawablePadding(dp(18));
            intro.setPadding(dp(12),dp(104),dp(12),dp(8));text(Words.openAProblemOnTheLeft(),16).setGravity(Gravity.CENTER);
        }
        feed.scrollTo(0,0);
    }
    private void selectThread(long id){
        hideKeyboard();position=(split?index:feed).getScrollY();selected=id;report=0;drawHistory(++generation);
    }
    private void openReport(int value){
        hideKeyboard();position=(split?index:feed).getScrollY();report=value;drawHistory(++generation);
    }
    private String title(JSONObject row) {
        return android.text.format.DateFormat.format("dd.MM  HH:mm:ss", row.optLong("date"))
                + "   ·   " + row.optString("model");
    }

    private Button threadDetails;
    private String lastQuestion(JSONObject row){
        JSONObject dialogs=row.optJSONObject("dialogs");
        String question="";long newest=-1;
        if(dialogs!=null)for(Iterator<String> it=dialogs.keys();it.hasNext();){
            org.json.JSONArray turns=dialogs.optJSONArray(it.next());
            if(turns==null||turns.length()==0)continue;
            JSONObject last=turns.optJSONObject(turns.length()-1);
            if(last!=null&&last.optLong("date")>=newest){
                newest=last.optLong("date");question=last.optString("q");
            }
        }
        return question.replaceAll("\\s+"," ").trim();
    }

    private void overview(List<JSONObject> rows) {
        heading(page,Words.history(),v->leave());
        page.addView(new Space(this),-1,dp(10));
        if (rows.isEmpty()) {
            TextView empty=text(Words.noSolutionsYet(),20);empty.setTypeface(Typeface.DEFAULT_BOLD);empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16),dp(32),dp(16),dp(16));empty.setCompoundDrawables(null,icon("clock",GREEN,40),null,null);empty.setCompoundDrawablePadding(dp(16));
            TextView note=text(Words.yourLast100RequestsWillAppear(),16);
            note.setTextColor(GREY);note.setGravity(Gravity.CENTER);
            return;
        }
        double sum = 0;
        int unknown = 0;
        long tokens = 0;
        int priced = 0;
        for (JSONObject row : rows) {
            if (row.optBoolean("local")) continue;
            double amount = row.optDouble("cost", -1);
            if (amount < 0) unknown++;
            else { sum += amount; priced++; }
            tokens += Math.max(0, row.optLong("input")) + Math.max(0, row.optLong("output"));
        }
        TextView summary=text(Words.historySummary(rows.size(),tokens,priced==0?-1:sum,unknown),15);
        summary.setBackground(surface(WHITE,16,LINE));summary.setPadding(dp(16),dp(14),dp(16),dp(14));
        summary.setTextColor(INK);glyph(summary,"chart",GREEN);

        page.addView(new Space(this),-1,dp(8));
        Button more=new Button(this);styleButton(more);page.addView(more,-1,-2);
        int first=page.getChildCount();
        action(Words.modelStatistics(),v->openReport(1));
        action(Words.responseTimes(),v->openReport(2));
        action(Words.clearHistory(), v -> new ActionPanel.Builder(this)
                .setMessage(Words.deleteEntriesAndCostRecordsOriginal())
                .setPositiveButton(Words.delete(), (d,w) -> {
                    io.execute(() -> {
                        try {
                            NotificationManager notices = getSystemService(NotificationManager.class);
                            android.service.notification.StatusBarNotification[] active = notices.getActiveNotifications();
                            History.get(this).clear();
                            runOnUiThread(()->{selected=0;position=0;query="";report=0;topics.clear();drafts.clear();failures.clear();});
                            for (android.service.notification.StatusBarNotification n : active) {
                                if (WatchService.ANSWERS.equals(n.getNotification().getChannelId()))
                                    notices.cancel(n.getTag(), n.getId());
                            }
                            runOnUiThread(() -> History.get(this).notifyChanged());
                        } catch (android.database.sqlite.SQLiteException e) {
                            runOnUiThread(() -> Toast.makeText(this, Words.couldNotClearHistory(),
                                    Toast.LENGTH_LONG).show());
                        }
                    });
                }).setNegativeButton(Words.cancel(), null).show());
        int end=page.getChildCount();
        Runnable toggle=()->{
            for(int i=first;i<end;i++)page.getChildAt(i).setVisibility(expanded?View.VISIBLE:View.GONE);
            more.setText(expanded?Words.hideControls():Words.statisticsAndControls());more.setSelected(expanded);
        };
        more.setOnClickListener(v->{expanded=!expanded;toggle.run();});toggle.run();
        TextView caption=text(Words.searchHistory(),15);
        EditText search=new EditText(this);input(search,caption);search.setSingleLine();search.setTextSize(16);search.setHint(Words.answerModelOrQuestion());search.setText(query);
        search.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        page.addView(search,-1,-2);page.addView(new Space(this),-1,dp(12));
        boolean privacy=new Config(this).incognito();
        List<View> cards=new ArrayList<>();List<String> terms=new ArrayList<>();
        for(JSONObject row:rows){
            String error=row.optString("error");
            String body=error.isEmpty()?AnswerView.plain(row.optString("answer")):error;
            terms.add((title(row)+" "+body+" "+row.optString("dialogs")+" "+row.optString("subject")).toLowerCase(Locale.ROOT));
            LinearLayout item=new LinearLayout(this);item.setOrientation(LinearLayout.VERTICAL);item.setFocusable(true);
            item.setBackground(touch(row.optLong("id")==selected?TINT:WHITE,16,row.optLong("id")==selected?GREEN:LINE));item.setPadding(dp(16),dp(14),dp(16),dp(14));
            TextView meta=new TextView(this);meta.setText(title(row));meta.setTextSize(14);meta.setTextColor(error.isEmpty()?GREEN:ALERT);
            meta.setCompoundDrawables(null,null,icon("next",GREY,18),null);meta.setCompoundDrawablePadding(dp(8));
            String question=privacy?"":lastQuestion(row);
            String brief=body.replaceFirst("(?iu)^\\s*(ответы?|answers?)\\s*[:\\n]+","")
                    .replaceFirst("(?isu)\\n+\\s*(пояснения?|объяснения?|explanations?)\\s*[:\\n].*$","").replaceAll("\\s+"," ").trim();
            TextView line=new TextView(this);
            line.setText(privacy?Words.chat():question.isEmpty()?brief:question);
            line.setTextColor(INK);line.setTextSize(16);line.setTypeface(Typeface.DEFAULT_BOLD);line.setMaxLines(2);
            line.setEllipsize(android.text.TextUtils.TruncateAt.END);item.addView(line,-1,-2);
            if(!question.isEmpty()&&!brief.isEmpty()){
                TextView snippet=new TextView(this);snippet.setText(brief);snippet.setTextSize(14);snippet.setTextColor(GREY);
                snippet.setSingleLine();snippet.setEllipsize(android.text.TextUtils.TruncateAt.END);item.addView(snippet,-1,-2);
            }
            meta.setPadding(0,dp(6),0,0);item.addView(meta,-1,-2);
            item.setOnClickListener(v->{getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(v.getWindowToken(),0);selectThread(row.optLong("id"));});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);page.addView(item,lp);cards.add(item);
        }
        TextView none=text(Words.noMatchesTryAnotherSearch(),16);
        Runnable filter=()->{
            query=search.getText().toString();String key=query.toLowerCase(Locale.ROOT).trim();boolean found=false;
            for(int i=0;i<cards.size();i++){boolean match=terms.get(i).contains(key);found|=match;cards.get(i).setVisibility(match?View.VISIBLE:View.GONE);}
            none.setVisibility(found?View.GONE:View.VISIBLE);
        };
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){filter.run();}
            public void afterTextChanged(android.text.Editable e){}
        });filter.run();
    }

    private String time(JSONObject row, String key) {
        long ms = row.optLong(key, -1);
        return ms < 0 ? "—" : ms + Words.ms();
    }

    private void inlineContent(TextView view){
        view.setTextColor(INK);view.setTextSize(16);view.setTextIsSelectable(true);
        view.setPadding(dp(12),dp(8),dp(12),dp(12));
        page.addView(view,-1,-2);view.setVisibility(View.GONE);
    }
    private void details(JSONObject row, int ticket) {
        boolean canChat=!new Config(this).incognito()&&!row.optBoolean("local")&&!row.optBoolean("skipped")&&row.optString("error").isEmpty();
        JSONObject threads=row.optJSONObject("dialogs");
        String initial=TaskFlow.ALL;
        String branch=topics.getOrDefault(selected,initial);topics.put(selected,branch);
        if(canChat&&selected!=0&&pending.isEmpty())failures.keySet().removeIf(k->k.startsWith(selected+"#")&&!drafts.containsKey(k));
        text(title(row),14).setTextColor(GREY);
        org.json.JSONArray images=row.optJSONArray("images");
        if (images==null || images.length()==0) addPreview(Uri.parse(row.optString("uri")),ticket,1);
        else for(int i=0;i<images.length();i++) addPreview(Uri.parse(images.optString(i)),ticket,i+1);

        String error = row.optString("error");
        if (!error.isEmpty()) {
            text(error, 16).setTextColor(row.optBoolean("skipped") ? GREY : dark?0xffffa399:0xff9a3029);
            action(row.optBoolean("skipped")?Words.sendWithoutFilter():Words.retryWithCurrentSettings(), v -> {
                if (WatchService.single) return;
                try {
                    startForegroundService(WatchService.retry(this, row.optLong("id")));
                    selected = 0;
                    load();
                } catch (RuntimeException ex) {
                    Toast.makeText(this, Words.couldNotStartRetry(), Toast.LENGTH_LONG).show();
                }
            });
        }
        if (!row.optString("answer").isEmpty()) {
            String raw=TaskFlow.topics(row).getOrDefault(branch,"");
            if(raw.isEmpty())raw=row.optString("answer");
            TextView answer = text(AnswerView.plain(raw), 17);
            android.text.SpannableString rich=new android.text.SpannableString(answer.getText());
            java.util.regex.Matcher sections=java.util.regex.Pattern.compile("(?m)^(Answers|Explanations|Solution|Ответы|Пояснения|Решение)$").matcher(rich);
            while(sections.find()){
                rich.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),sections.start(),sections.end(),33);
                rich.setSpan(new android.text.style.ForegroundColorSpan(GREEN),sections.start(),sections.end(),33);
            }
            answer.setText(rich);answer.setTextIsSelectable(true);
            answer.setBackground(surface(WHITE,16,LINE));
            if(!row.optBoolean("local") && (raw.contains("\\") || raw.contains("*") || raw.contains("$")
                    || raw.contains("#") || raw.startsWith("- ") || raw.contains("\n- ") || raw.contains("\u0060"))) {
                try {
                    formulas=AnswerView.make(this,raw,answer);
                    page.addView(formulas,-1,-2);
                } catch(RuntimeException | LinkageError ignored) { answer.setVisibility(View.VISIBLE); }
            }
        }
        Config currentConfig=new Config(this);
        if(canChat&&Smart.canForce(currentConfig)&&!row.optString("answer").isEmpty()
                &&currentConfig.destinations().equals(row.optString("destinations"))
                &&currentConfig.enabled("textOnly")==row.optBoolean("textOnly")){
            action(Words.solveAndVerify(),v->new ActionPanel.Builder(this)
                .setMessage(Words.confirmVerification())
                .setPositiveButton(Words.solveAndVerify(),(d,w)->{
                    if(WatchService.single){toast(Words.retryUnavailable());return;}
                    try{
                        startForegroundService(WatchService.retry(this,row.optLong("id")).putExtra("forceReview",true));
                        selected=0;load();
                    }catch(RuntimeException ex){toast(Words.couldNotStartRetry());}
                }).setNegativeButton(Words.cancel(),null).show());
        }
        if(canChat)conversation(row,branch);
        Button metrics=threadDetails=new Button(this);styleButton(metrics);metrics.setText(Words.detailsAndActions());
        page.addView(new Space(this),-1,dp(8));page.addView(metrics,-1,-2);
        LinearLayout original=page;
        LinearLayout extra=vertical();original.addView(extra,-1,-2);extra.setVisibility(View.GONE);
        metrics.setOnClickListener(v->{
            boolean show=extra.getVisibility()!=View.VISIBLE;extra.setVisibility(show?View.VISIBLE:View.GONE);
            metrics.setText(show?Words.hideDetails():Words.detailsAndActions());metrics.setSelected(show);
            if(show)feed.post(()->feed.scrollTo(0,metrics.getTop()));
        });
        page=extra;
        if (!row.optBoolean("local")) {
            String input = row.optLong("input") < 0 ? "—" : row.optString("input");
            String output = row.optLong("output") < 0 ? "—" : row.optString("output");
            text(row.optString("format") + Words.input() + input + Words.output() + output
                + "\n" + (row.optBoolean("billed") ? Words.apiUsage() : Words.estimate())
                + Usage.dollars(row.optDouble("cost", -1)), 15);
        }
        text(Words.detection() + time(row,"detect") + Words.queue() + time(row,"queue")
            + Words.preparation() + time(row,"prepare") + Words.connectAndSend() + time(row,"upload")
            + Words.timeToFirstText() + time(row,"wait") + Words.firstTextToCompletion() + time(row,"stream")
            + Words.fullResponseAfterSending() + time(row,"response")
            + Words.totalAfterDetection() + time(row,"total"), 15);
        if (!row.optString("subject").isEmpty()) text(Words.subject2()+row.optString("subject"),16);
        if(!row.optString("checks").isEmpty()) text(row.optString("checks"),16).setTextIsSelectable(true);
        org.json.JSONArray reviews=row.optJSONArray("reviews");
        if(reviews!=null)for(int j=0;j<reviews.length();j++){
            final int index=j;
            JSONObject item=reviews.optJSONObject(j);
            String before=item.optString("before"),after=item.optString("after");
            if(before.equals(after)){
                if(!item.optString("alternative").isEmpty())text(Words.numberSign()+item.optString("id")+Words.alternativeAnswer()+item.optString("alternative"),15);
                continue;
            }
            text(Words.numberSign()+item.optString("id")+" · "+before+" → "+after,16);
            int vote=item.optInt("rating");
            action(vote==0?Words.rateChange():vote==1?Words.corrected():vote==-1?Words.madeWorse():Words.noImprovement(),v->
                new ChoiceSheet(this,Words.whatChanged()).items(new String[]{Words.corrected(),Words.aCorrectAnswerBecameIncorrect(),Words.bothCorrectOrBothIncorrect(),Words.clearRating()},(d,n)->io.execute(()->{
                    try{
                        History.get(this).rateChange(row.optLong("id"),index,new int[]{1,-1,2,0}[n]);
                        runOnUiThread(()->{if(!isDestroyed()&&generation==ticket)load();});
                    }catch(Exception e){runOnUiThread(()->toast(Words.couldNotSaveRating()));}
                })).show());
        }
        if(!row.optString("courseId").isEmpty() && !row.optString("sources").isEmpty()) {
            for(String source:row.optString("sources").split("\n")) {
                TextView excerpt=new TextView(this);
                action(Words.source()+source,v->{
                    if(excerpt.getVisibility()==View.VISIBLE){excerpt.setVisibility(View.GONE);return;}
                    excerpt.setVisibility(View.VISIBLE);
                    if(excerpt.length()>0)return;
                    v.setEnabled(false);
                    io.execute(()->{
                        try {
                            String content=new Library(this,row.optString("courseId")).page(source);
                            runOnUiThread(()->{v.setEnabled(true);excerpt.setText(content);});
                        } catch(Exception e) { runOnUiThread(()->{v.setEnabled(true);excerpt.setVisibility(View.GONE);toast(Words.materialUnavailable());}); }
                    });
                });
                inlineContent(excerpt);
            }
        } else if (!row.optString("sources").isEmpty()) text(Words.selectedExcerpts()+row.optString("sources"),15);
        if (!row.optString("route").isEmpty()) text(row.optString("route"),15);
        org.json.JSONArray runs=row.optJSONArray("runs");
        if (runs!=null) for (int i=0;i<runs.length();i++) {
            JSONObject run=runs.optJSONObject(i);
            if (run==null) continue;
            int index=i;
            text(run.optString("role")+" · "+run.optString("model")+"\n"+time(run,"ms")+" · "+
                Usage.dollars(run.optDouble("cost",-1))+Words.input2()+tokens(run,"input")+Words.output2()+tokens(run,"output"),15);
            if (run.optString("error").isEmpty()) {
                if(reviews!=null&&!run.optString("answer").isEmpty()&&run.optString("answer").trim().startsWith("{")){
                    TextView solution=new TextView(this);
                    action(Words.modelSolution(),v->{
                        if(solution.getVisibility()==View.VISIBLE){solution.setVisibility(View.GONE);return;}
                        String raw=run.optString("answer");
                        try{raw=Review.display(Review.parse(raw).values(),3);}catch(Exception ignored){}
                        solution.setText(raw);solution.setVisibility(View.VISIBLE);
                    });
                    inlineContent(solution);
                }
                int rating=run.optInt("rating");
                action(rating==0?Words.rateAnswer():rating==1?Words.markedCorrect():Words.markedIncorrect(),v->
                    new ChoiceSheet(this,run.optString("model")).items(new String[]{Words.correct(),Words.error(),Words.clearRating()},(d,n)->io.execute(()->{
                            try {
                                History.get(this).rate(row.optLong("id"),index,n==0?1:n==1?-1:0);
                                runOnUiThread(()->{if (!isDestroyed() && ticket==generation) load();});
                            } catch (Exception ex) {runOnUiThread(()->toast(Words.couldNotSaveRating()));}
                        })).show());
            }
        }
        if (!row.optString("answer").isEmpty()) {
            action(Words.copy(),v->CopyAnswer.copy(this,row.optString("answer")));
            action(Words.share(),v->startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND)
                .setType("text/plain").putExtra(Intent.EXTRA_TEXT,row.optString("answer")),Words.shareAnswer())));
            action(Words.saveAnswer(),v->startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .setType("text/plain").addCategory(Intent.CATEGORY_OPENABLE)
                .putExtra(Intent.EXTRA_TITLE,"Kadr-"+row.optLong("date")+".txt"),33));
        }
        page=original;
    }

    private String branchKey(long id,String branch){return id+"#"+branch;}
    private void conversation(JSONObject row,String branch){
        long id=row.optLong("id");String key=branchKey(id,branch);
        Map<String,String> items=TaskFlow.topics(row);items.putIfAbsent(branch,"");
        for(String name:drafts.keySet())if(name.startsWith(id+"#"))items.putIfAbsent(name.substring(name.indexOf('#')+1),"");
        HorizontalScrollView choices=new HorizontalScrollView(this);choices.setHorizontalScrollBarEnabled(false);
        LinearLayout strip=new LinearLayout(this);choices.addView(strip);
        List<String> ids=new ArrayList<>(items.keySet());ids.remove(TaskFlow.ALL);ids.add(0,TaskFlow.ALL);
        if(!enlarged())for(String name:ids){
            Button pill=new Button(this);styleButton(pill);pill.setText(TaskFlow.ALL.equals(name)?Words.all():Words.numberSign()+name);
            pill.setMinimumWidth(dp(52));pill.setPadding(dp(12),dp(8),dp(12),dp(8));
            boolean checked=name.equals(branch);pill.setSelected(checked);
            if(checked)primaryButton(pill);else pill.setBackground(touch(WHITE,14,LINE));
            LinearLayout.LayoutParams size=new LinearLayout.LayoutParams(-2,-2);size.rightMargin=dp(8);strip.addView(pill,size);
            pill.setContentDescription(TaskFlow.label(name));
            pill.setOnClickListener(v->{if(!checked){hideKeyboard();topics.put(id,name);load();}});
            if(checked)choices.post(()->{if(pill.getRight()>choices.getWidth())choices.scrollTo(Math.max(0,pill.getLeft()-dp(16)),0);});
        }
        Button add=new Button(this);styleButton(add);add.setText(Words.isEnglish()?"+ #":"+ №");add.setPadding(dp(8),dp(8),dp(8),dp(8));add.setContentDescription(Words.enterNumberManually());add.setMinimumWidth(dp(52));
        LinearLayout switcher=new LinearLayout(this);
        View selector=choices;
        if(enlarged()){
            Button pick=new Button(this);styleButton(pick);pick.setText(TaskFlow.ALL.equals(branch)?Words.all():Words.numberSign()+branch);
            pick.setContentDescription(TaskFlow.label(branch)+". "+Words.topic());
            pick.setCompoundDrawables(null,null,icon("down",GREEN,18),null);
            String[] labels=new String[ids.size()];
            for(int i=0;i<ids.size();i++)labels[i]=TaskFlow.label(ids.get(i));
            pick.setOnClickListener(v->new ChoiceSheet(this,Words.topic()).select(labels,ids.indexOf(branch),(dialog,i)->{
                if(!branch.equals(ids.get(i))){hideKeyboard();topics.put(id,ids.get(i));load();}
            }).show());
            selector=pick;
        }
        LinearLayout.LayoutParams pickerSize=new LinearLayout.LayoutParams(0,-2,1);
        if(enlarged())pickerSize.rightMargin=dp(8);
        switcher.addView(selector,pickerSize);switcher.addView(add);
        LinearLayout.LayoutParams stripLayout=new LinearLayout.LayoutParams(-1,-2);stripLayout.topMargin=dp(8);header.addView(switcher,stripLayout);
        LinearLayout manual=new LinearLayout(this);manual.setVisibility(View.GONE);header.addView(manual,-1,-2);
        EditText number=new EditText(this);number.setHint(Words.forExample164());number.setSingleLine();number.setTextSize(16);
        number.setTextColor(INK);number.setMinimumHeight(dp(48));manual.addView(number,new LinearLayout.LayoutParams(0,-2,1));
        Button apply=new Button(this);styleButton(apply);apply.setText(Words.select());manual.addView(apply);
        add.setOnClickListener(v->{boolean show=manual.getVisibility()==View.GONE;manual.setVisibility(show?View.VISIBLE:View.GONE);if(show)number.requestFocus();});
        apply.setOnClickListener(v->{
            String value=number.getText().toString().trim();
            if(!value.matches("\\d{1,6}(?:[.-]\\d{1,5}){0,3}[а-яА-Яa-zA-Z]?")){number.setError(Words.checkTheNumber());return;}
            hideKeyboard();topics.put(id,value);load();
        });
        org.json.JSONArray turns=TaskFlow.turns(row,branch);
        for(int i=0;i<turns.length();i++){
            JSONObject item=turns.optJSONObject(i);if(item==null)continue;
            bubble(item.optString("q"),true);
            double cost=item.optDouble("cost",-1);
            text(item.optString("model")+(cost<0?"":"   ·   "+Usage.dollars(cost)),14).setTextColor(GREY);
            bubble(AnswerView.plain(item.optString("a")),false);
        }
        if(pending.equals(key)){bubble(pendingText,true);text(Words.preparingAnswer(),15).setTextColor(GREEN);action(Words.cancelRequest(),v->threadEngine.abort());}
        dock.setVisibility(View.VISIBLE);dock.setBackgroundColor(WHITE);
        Config c=new Config(this);
        TextView note=new TextView(this);note.setTextSize(13);note.setTextColor(failures.containsKey(key)?ALERT:GREY);
        note.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        String payload=c.enabled("textOnly")?Words.ocrText():Words.imageOrCrop();
        String details=payload+Words.andUpTo6ExchangesFees();
        String shortPayload=c.enabled("textOnly")?Words.ocrText():Words.compactImage();
        note.setText(failures.getOrDefault(key,shortPayload+Words.contextFee()));
        if(!failures.containsKey(key)){
            note.setContentDescription(details);note.setCompoundDrawables(null,null,icon("info",GREY,18),null);
            note.setOnClickListener(v->toast(details));
        }
        dock.addView(note,-1,-2);
        LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);dock.addView(line,lp);
        EditText input=new EditText(this);input.setHint(enlarged()?Words.shortQuestion():Words.askAQuestion());input.setTextSize(16);input.setTextColor(INK);input.setHintTextColor(GREY);
        input.setBackground(surface(SOFT,16,LINE));input.setPadding(dp(14),dp(10),dp(14),dp(10));input.setMinimumHeight(dp(50));input.setMaxLines(enlarged()?2:4);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(3000)});
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);input.setText(pending.equals(key)?"":drafts.getOrDefault(key,""));input.setSelection(input.length());
        line.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        ImageButton send=new ImageButton(this);send.setScaleType(ImageView.ScaleType.FIT_CENTER);send.setPadding(dp(12),dp(12),dp(12),dp(12));
        send.setBackground(touch(dark?GREEN:0xff006e5e,16,0));send.setImageDrawable(icon(pending.isEmpty()?"send":"clock",dark?SOFT:0xffffffff,24));
        send.setContentDescription(Words.sendQuestion());lp=new LinearLayout.LayoutParams(dp(50),dp(50));lp.leftMargin=dp(8);line.addView(send,lp);
        input.setEnabled(!pending.equals(key));send.setEnabled(pending.isEmpty());
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence value,int a,int b,int c){drafts.put(key,value.toString());}
            public void afterTextChanged(android.text.Editable e){}
        });
        send.setOnClickListener(v->{
            String q=input.getText().toString().trim();if(q.isEmpty()){input.requestFocus();return;}
            if(!pending.isEmpty())return;
            threadEngine.next();pending=key;pendingText=q;failures.remove(key);hideKeyboard();load();
            chatWorker.execute(()->{
                try{
                    JSONObject turn=threadEngine.follow(this,c,row,branch,q);
                    if(threadEngine.aborted()||c.incognito())throw new InterruptedException();
                    History.get(this).append(id,branch,turn);
                    runOnUiThread(()->{
                        pending="";drafts.remove(key);pendingText="";
                        History.get(this).notifyChanged();
                    });
                }catch(Exception e){
                    runOnUiThread(()->{
                        pending="";pendingText="";failures.put(key,threadEngine.aborted()?Words.requestCancelled():e instanceof Vision.Problem?e.getMessage():Words.checkImageAccessAndYourConnection());
                        if(active&&!isDestroyed())load();
                    });
                }
            });
        });
        if(turns.length()>0||pending.equals(key)||failures.containsKey(key))
            followTicket=generation;
    }
    private void bubble(String body,boolean mine){
        TextView view=text(body,16);view.setTextIsSelectable(true);view.setPadding(dp(16),dp(12),dp(16),dp(12));
        view.setBackground(surface(mine?TINT:WHITE,18,mine?0:LINE));
        LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)view.getLayoutParams();
        lp.topMargin=dp(8);if(mine)lp.leftMargin=dp(48);else lp.rightMargin=dp(24);
    }
    private void reportLine(String caption,String value){
        LinearLayout box=vertical();box.setPadding(dp(16),dp(12),dp(16),dp(12));box.setBackground(surface(WHITE,16,LINE));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);page.addView(box,lp);
        TextView title=new TextView(this);title.setText(caption);title.setTypeface(Typeface.DEFAULT_BOLD);title.setTextColor(GREEN);title.setTextSize(17);
        box.addView(title);TextView label=new TextView(this);label.setText(value);label.setTextSize(15);label.setTextColor(INK);
        label.setPadding(0,dp(6),0,0);label.setLineSpacing(dp(3),1);box.addView(label);
    }

    private String tokens(JSONObject run,String key) {return run.optLong(key,-1)<0?"—":run.optString(key);}
    private void toast(String msg) {Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request!=33 || result!=RESULT_OK || data==null || data.getData()==null || selected<=0) return;
        long id=selected;
        io.execute(()->{
            try {
                JSONObject entry=History.get(this).read(id).get(0);
                try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")) {
                    out.write(entry.getString("answer").getBytes("UTF-8"));
                }
                runOnUiThread(()->toast(Words.answerSaved()));
            } catch (Exception ex) { runOnUiThread(()->toast(Words.couldNotSaveAnswer())); }
        });
    }

    private void diagnostics(List<JSONObject> rows) {
        text(Words.medianAnd95thPercentileForSuccessful(),15).setTextColor(GREY);
        boolean any=false;
        String[] keys={"detect","queue","prepare","upload","wait","total"};
        String[] labels={Words.detection2(),Words.queue2(),Words.preparation2(),Words.sending(),Words.timeToFirstTextAfterSending(),Words.totalIncludingQueue()};
        int errors=0;
        for(JSONObject row:rows) if(!row.optBoolean("skipped") && !row.optString("error").isEmpty()) errors++;
        for(int i:new int[]{4,5,0,1,2,3}) {
            List<Long> sample=new ArrayList<>();
            for(JSONObject row:rows) {
                long n=row.optLong(keys[i],-1);
                if(n>=0 && row.optString("error").isEmpty() && !row.optBoolean("local")) sample.add(n);
            }
            if(sample.isEmpty()) continue;
            Collections.sort(sample);
            int size=sample.size();
            any=true;
            long median=(sample.get((size-1)/2)+sample.get(size/2))/2;
            reportLine(labels[i],median+Words.msP95()+sample.get((int)Math.ceil(size*.95)-1)+Words.msSamples()+size);
        }
        if(!any)text(Words.noSuccessfulApiRequestsMeasured(),16);
        reportLine(Words.errorsAcrossHistory(),errors+Words.of()+rows.size());
        text(Words.detectionDependsOnFileTimestampsAnd(),14).setTextColor(GREY);
    }

    private void stats(List<JSONObject> rows) {
        int fixed=0,harmed=0,neutral=0,unknown=0;
        Map<String,long[]> totals=new TreeMap<>();
        for (JSONObject entry:rows) {
            org.json.JSONArray reviews=entry.optJSONArray("reviews");
            if(reviews!=null)for(int j=0;j<reviews.length();j++){
                JSONObject change=reviews.optJSONObject(j);
                if(change.optString("before").equals(change.optString("after")))continue;
                switch(change.optInt("rating")){
                    case 1:fixed++;break;
                    case -1:harmed++;break;
                    case 2:neutral++;break;
                    default:unknown++;
                }
            }
            org.json.JSONArray runs=entry.optJSONArray("runs");
            if (runs==null) continue;
            for (int i=0;i<runs.length();i++) {
                JSONObject r=runs.optJSONObject(i);
                if (r==null) continue;
                long[] t=totals.computeIfAbsent(r.optString("model"),k->new long[7]);
                t[0]++;
                t[1]+=r.optLong("ms");
                if (!r.optString("error").isEmpty()) t[2]++;
                if (r.optInt("rating")!=0) t[3]++;
                if (r.optInt("rating")==1) t[4]++;
                if (r.optDouble("cost",-1)>=0) { t[5]+=Math.round(1000000000*r.optDouble("cost")); t[6]++; }
            }
        }
        long wait=0,samples=0,unknownPrices=0;double amount=0;
        for(JSONObject row:rows){
            if(row.optLong("wait",-1)>=0&&row.optString("error").isEmpty()&&!row.optBoolean("local")){
                wait+=row.optLong("wait");samples++;
            }
            if(row.optDouble("cost",-1)<0)unknownPrices++;else amount+=row.optDouble("cost");
        }
        reportLine(Words.overview(),Words.statsSummary(rows.size(),amount,unknownPrices,samples==0?-1:wait/samples));
        text(Words.last100EntriesAccuracyBasedOn(),15).setTextColor(GREY);
        for(String model:totals.keySet()){
            long[] t=totals.get(model);
            reportLine(model,Words.correct2()+(t[3]==0?Words.noRatings():t[4]+Words.of()+t[3]+" ("+Math.round(100.0*t[4]/t[3])+"%)")
                +Words.requests3()+t[0]+Words.errors()+t[2]+Words.averageTime()+t[1]/t[0]+Words.msCost()+Usage.compact(t[6]==0?-1:t[5]/1e9)+(t[6]<t[0]?Words.unpriced2()+(t[0]-t[6]):""));
        }
        if(totals.isEmpty())text(Words.noModelRequestsYet(),16);
        reportLine(Words.answerChanges(),Words.corrected2()+fixed+Words.madeWorse2()+harmed+Words.accuracyUnchanged()+neutral+Words.unrated()+unknown);
    }

    private void addPreview(Uri uri,int ticket,int index) {
        TextView caption = text(Words.originalImage()+index, 16);
        ImageView image = new ImageView(this);
        LinearLayout.LayoutParams imageSize=new LinearLayout.LayoutParams(-1,-2);imageSize.bottomMargin=dp(10);
        image.setMinimumHeight(dp(48));image.setAdjustViewBounds(true);image.setMaxHeight(dp(128));image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setOnClickListener(v->{image.setMaxHeight(image.getMaxHeight()==dp(128)?Integer.MAX_VALUE:dp(128));image.requestLayout();});
        image.setContentDescription(Words.requestScreenshot());
        page.addView(image,imageSize);
        io.execute(() -> {
            Bitmap preview = preview(uri);
            runOnUiThread(() -> {
                if (generation != ticket||isDestroyed()) return;
                if (preview == null) caption.setText(Words.imageDeletedOrFolderAccessRevoked());
                else image.setImageBitmap(preview);
            });
        });
    }

    private Bitmap preview(Uri uri) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream stream = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(stream, null, options);
            }
            options.inJustDecodeBounds = false;
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 2048)
                options.inSampleSize *= 2;
            try (InputStream stream = getContentResolver().openInputStream(uri)) {
                return BitmapFactory.decodeStream(stream, null, options);
            }
        } catch (Exception ex) { return null; }
    }
}
