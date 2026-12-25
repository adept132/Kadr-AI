// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import android.provider.DocumentsContract;
import android.provider.Settings;
import android.text.InputType;
import android.view.*;
import android.widget.*;


public final class MainActivity extends HistoryActivity {
    private static final int MINT=0xff79efc4;
    private Button advanced, courses, appearance, profiles, images;
    private static final int PICK = 16, NOTIFY = 17, PICK_AND_START = 18;
    private Config config;
    private Button cancelJob;
    private boolean guidedApi;
    private LinearLayout page;
    private TextView status, detail, mode, folder, model, apiHint, description;
    private Button toggle;
    private Switch local;
    private View folderRow, apiRow, sessionRow;
    private TextView sessionHint;
    private TextView folderHint;
    private ScreenshotFolders detected = new ScreenshotFolders();
    private boolean folderGranted;
    private static final String DOCUMENTS = "com.android.externalstorage.documents";

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private <T extends View> T add(LinearLayout parent, T view, int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(margin);
        parent.addView(view, lp);
        return view;
    }

    private LinearLayout box(LinearLayout parent, int margin, int color, int padding) {
        LinearLayout v = add(parent, new LinearLayout(this), margin);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setBackground(shape(color, 22));
        v.setPadding(dp(padding), dp(padding), dp(padding), dp(padding));
        return v;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.setLineSpacing(dp(2), 1);
        return v;
    }

    private LinearLayout row(LinearLayout parent, int top) {
        LinearLayout v = add(parent, new LinearLayout(this), top);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    private void weighted(LinearLayout row, View v) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        if (v instanceof Button) {
            styleButton((Button)v);
            if (row.getChildCount()>0) lp.setMarginStart(dp(8));
        }
        row.addView(v,lp);
    }

    private LinearLayout dashboard,preferences;
    private ScrollView scroll;
    private Button mainTab,settingsTab;
    private boolean inSettings;
    private void separator(LinearLayout parent){
        View v=add(parent,new View(this),0);v.getLayoutParams().height=dp(1);v.setBackgroundColor(LINE);
    }
    private LinearLayout option(LinearLayout parent,String title,String id){
        LinearLayout r=row(parent,0);r.setBackground(touch(WHITE,16,0));r.setPadding(dp(14),dp(14),dp(12),dp(14));
        TextView symbol=label("",14,GREEN,false);symbol.setCompoundDrawables(icon(id,GREEN,21),null,null,null);r.addView(symbol);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(12),0,dp(4),0);weighted(r,content);
        add(content,label(title,14,GREY,false),0);
        TextView arrow=label("",14,GREY,false);arrow.setCompoundDrawables(icon("next",GREY,18),null,null,null);r.addView(arrow);
        r.setMinimumHeight(dp(56));r.setFocusable(true);return content;
    }
    private TextView section(LinearLayout parent,String name){
        TextView h=add(parent,label(name,18,INK,true),18);h.setAccessibilityHeading(true);return h;
    }
    private Button link(LinearLayout box,String title,String id,View.OnClickListener click){
        Button b=add(box,new Button(this),0);styleButton(b);b.setText(title);b.setTextColor(INK);
        b.setBackground(touch(WHITE,14,0));b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        b.setMinimumHeight(dp(56));b.setPadding(dp(16),dp(12),dp(12),dp(12));
        b.setCompoundDrawables(icon(id,GREEN,21),null,icon("next",GREY,18),null);b.setCompoundDrawablePadding(dp(12));
        b.setOnClickListener(click);return b;
    }
    private LinearLayout groupBox(LinearLayout parent){
        LinearLayout v=box(parent,10,WHITE,1);v.setBackground(surface(WHITE,18,LINE));return v;
    }
    private void useTab(boolean prefs){
        inSettings=prefs;
        preferences.setVisibility(prefs?View.VISIBLE:View.GONE);dashboard.setVisibility(prefs?View.GONE:View.VISIBLE);
        for(Button b:new Button[]{mainTab,settingsTab}){
            boolean active=b==settingsTab?prefs:!prefs;b.setSelected(active);b.setTextColor(active?GREEN:GREY);
            b.setBackground(touch(active?TINT:WHITE,12,0));
        }
        scroll.scrollTo(0,0);
    }
    @Override public void onBackPressed(){
        if(inHistory())super.onBackPressed();else if(inSettings)useTab(false);else super.onBackPressed();
    }
    @Override public void onSaveInstanceState(Bundle out){
        out.putBoolean("prefs",inSettings);out.putInt("scroll",scroll.getScrollY());super.onSaveInstanceState(out);
    }
    private Button tab(LinearLayout tabs,String name,View.OnClickListener listener){
        Button b=new Button(this);styleButton(b);b.setText(name);b.setTextColor(GREY);b.setTextSize(14);b.setBackground(touch(WHITE,12,0));
        b.setPadding(dp(2),dp(8),dp(2),dp(8));b.setOnClickListener(listener);
        tabs.addView(b,enlarged()?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1));return b;
    }
    private class Columns extends LinearLayout {
        Columns(){super(MainActivity.this);setOrientation(VERTICAL);}
        LinearLayout part(){
            LinearLayout l=new LinearLayout(getContext());l.setOrientation(VERTICAL);addView(l,new LinearLayout.LayoutParams(-1,-2));return l;
        }
        @Override protected void onMeasure(int w,int h){
            boolean split=MeasureSpec.getSize(w)>=dp(enlarged()?1020:716);
            if(split!=(getOrientation()==HORIZONTAL)){
                setOrientation(split?HORIZONTAL:VERTICAL);
                for(int i=0;i<getChildCount();i++){
                    LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)getChildAt(i).getLayoutParams();
                    lp.width=split?0:-1;lp.weight=split?1:0;lp.leftMargin=split&&i>0?dp(20):0;
                }
            }
            super.onMeasure(w,h);
        }
    }

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        config = new Config(this);
        WatchService.channels(this);
        if(config.keepDays()>0)new Thread(()->{
            try{History.get(getApplicationContext()).purge();}catch(android.database.sqlite.SQLiteException ignored){}
        },"history-retention").start();

        scroll=new ScrollView(this);scroll.setFillViewport(true);
        scroll.setOnApplyWindowInsetsListener((v,i)->{
            v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());
            return i;
        });
        page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);scroll.addView(page,-1,-2);
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            int width=r-l-v.getPaddingLeft()-v.getPaddingRight();
            int pad=Math.max(width>=dp(600)?dp(24):dp(16),(width-dp(width>=dp(764)&&!enlarged()?1040:624))/2);
            page.setPadding(pad,dp(16),pad,dp(32));
        });
        mount(scroll);
        LinearLayout header=row(page,0);
        ImageView logo=new ImageView(this);logo.setImageResource(R.drawable.mark);
        logo.setPadding(dp(7),dp(7),dp(7),dp(7));logo.setBackground(shape(0xff006e5e,12));header.addView(logo,dp(36),dp(36));
        TextView brand=label(Words.kadrAi(),23,INK,true);brand.setPadding(dp(10),0,0,0);weighted(header,brand);
        header.addView(label(Releases.VERSION,14,GREY,false));
        LinearLayout tabs=box(page,16,WHITE,4);if(!enlarged())tabs.setOrientation(LinearLayout.HORIZONTAL);
        mainTab=tab(tabs,Words.home2(),v->useTab(false));
        tab(tabs,Words.history(),v->conversations(0));
        settingsTab=tab(tabs,Words.settings(),v->useTab(true));

        Columns body=add(page,new Columns(),0);dashboard=body;
        LinearLayout session=body.part(),setup=body.part();
        LinearLayout hero=box(session,16,0xff10363a,20);
        mode=add(hero,label("",14,MINT,true),0);glyph(mode,"capture",MINT);
        status=add(hero,label("",25,0xffffffff,true),12);status.setAccessibilityHeading(true);
        detail=add(hero,label("",15,0xffd1e5e4,false),6);detail.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        toggle=add(hero,new Button(this),18);styleButton(toggle);toggle.setTextSize(17);toggle.setTextColor(0xff102e32);toggle.setMinimumHeight(dp(52));
        toggle.setOnClickListener(v->{if(WatchService.running)stopService(new Intent(this,WatchService.class));else if(!config.local()&&!config.configured()){chooseSource();}else start();});
        description=add(session,label("",14,GREY,false),10);description.setPadding(dp(6),0,dp(6),0);

        cancelJob=add(hero,new Button(this),8);styleButton(cancelJob);
        cancelJob.setOnClickListener(v->startService(new Intent(this,WatchService.class).setAction(WatchService.CANCEL).putExtra("job",WatchService.activeToken)));
        section(setup,Words.monitoring());
        LinearLayout card=groupBox(setup);
        LinearLayout directory=option(card,Words.screenshotFolder(),"folder");
        folder=add(directory,label("",16,INK,true),2);folderHint=add(directory,label("",14,GREEN,false),2);
        folderRow=(View)directory.getParent();folderRow.setOnClickListener(v->folderOptions());
        separator(card);
        LinearLayout connection=option(card,Words.modelAndInstructions(),"stack");
        model=add(connection,label("",16,INK,true),2);apiHint=add(connection,label("",14,GREEN,false),2);
        apiRow=(View)connection.getParent();apiRow.setOnClickListener(v->editApi());
        separator(card);
        LinearLayout prefs=option(card,Words.answersTimerAndPricing(),"clock");
        sessionHint=add(prefs,label("",15,INK,true),3);sessionRow=(View)prefs.getParent();sessionRow.setOnClickListener(v->sessionOptions());
        LinearLayout quick=groupBox(setup);
        advanced=link(quick,Words.answerStrategy(),"settings",v->options("models"));separator(quick);
        images=link(quick,Words.imageProcessing(),"capture",v->{
            if(WatchService.running)startService(new Intent(this,WatchService.class).setAction(WatchService.CHANGE_SERIES));
            else options("images");
        });
        section(session,Words.study());
        LinearLayout study=groupBox(session);
        courses=link(study,Words.studyMaterials(),"book",v->startActivity(new Intent(this,CoursesActivity.class)));
        separator(study);profiles=link(study,Words.profilesAndTransfer(),"person",v->startActivity(new Intent(this,ProfilesActivity.class)));

        Columns prefBody=add(page,new Columns(),0);preferences=prefBody;
        LinearLayout accounts=prefBody.part(),device=prefBody.part();
        section(accounts,Words.kadrAi());
        LinearLayout hub=box(accounts,12,WHITE,18);
        link(hub,Words.quickStartAndDemo(),"capture",v->guide("start"));separator(hub);
        link(hub,Words.privacyAndHistory(),"check",v->guide("privacy"));separator(hub);
        link(hub,Words.githubUpdates(),"save",v->guide("updates"));
        section(accounts,Words.connection());
        LinearLayout service=groupBox(accounts);
        link(service,Words.chatgptSubscription(),"chat",v->{if(idle())startActivityForResult(new Intent(this,ChatActivity.class),91);});
        separator(service);link(service,Words.providerAndApiKey(),"stack",v->{if(idle())editApi();});
        section(accounts,Words.testNotifications());
        LinearLayout test=groupBox(accounts);
        LinearLayout switchRow=row(test,0);switchRow.setPadding(dp(16),dp(4),dp(16),0);
        weighted(switchRow,label(Words.localTest(),16,INK,true));
        local=new Switch(this);local.setContentDescription(Words.localTest());local.setMinimumHeight(dp(48));local.setMinimumWidth(dp(48));
        local.setChecked(config.local());switchRow.addView(local);
        switchRow.setBackground(touch(WHITE,14,0));
        local.setOnCheckedChangeListener((v,value)->{config.prefs.edit().putBoolean("local",value).apply();render();});
        switchRow.setOnClickListener(v->{if(local.isEnabled())local.toggle();});
        TextView note=add(test,label(Words.getANotificationWithTheImage(),14,GREY,false),0);
        note.setPadding(dp(16),0,dp(16),dp(16));
        section(device,Words.device());
        LinearLayout links=groupBox(device);
        appearance=link(links,Words.appearance(),"theme",v->options("appearance"));separator(links);
        link(links,Words.addAndroidTile(),"tile",v->QuickTile.add(this));separator(links);
        link(links,Words.addSolveTile(),"tile",v->QuickTile.add(this,true));separator(links);
        link(links,Words.windowsViaUsb(),"pc",v->startActivity(new Intent(this,DesktopActivity.class)));
        useTab(saved!=null&&saved.getBoolean("prefs"));
        if(saved!=null)scroll.post(()->scroll.scrollTo(0,saved.getInt("scroll")));
        render();
        if(saved==null&&!inHistory()&&!WatchService.running){
            String notice=config.notice();
            if(!notice.isEmpty()){
                toast(notice);
                config.prefs.edit().putBoolean("showModelMigration",false).apply();
            }
            if(ModelPolicy.due(config)){
                String source=config.get("updateRepo","");
                new Thread(()->ModelPolicy.refresh(config,source,true),"model-update").start();
            }
            if(!config.enabled("welcomeShown")&&!config.configured()&&!config.local()&&config.folder().isEmpty()){
                config.prefs.edit().putBoolean("welcomeShown",true).apply();
                guide("start");
            }else if(Releases.due(config)){
                String repo=config.get("updateRepo","");
                new Thread(()->{
                    try{
                        Releases release=Releases.latest(repo,false,"app.kadrai".equals(getPackageName()));
                        if(release!=null)runOnUiThread(()->{
                            if(!isFinishing()&&!isDestroyed()&&hasWindowFocus()&&repo.equals(config.get("updateRepo","")))
                                new ActionPanel.Builder(this).setTitle(Words.kadrAi3()+release.version)
                                .setMessage(Words.aNewVersionIsAvailableOn()).setPositiveButton(Words.details(),(d,i)->guide("updates")).setNegativeButton(Words.later(),null).show();
                        });
                    }catch(Exception ignored){}
                },"release-check").start();
            }
        }
    }
    private void guide(String screen){
        if(idle())startActivityForResult(new Intent(this,GuideActivity.class).putExtra("screen",screen),91);
    }

    private void options(String screen) {
        startActivity(new Intent(this,OptionsActivity.class).putExtra("screen",screen));
    }

    @Override protected void onResume() {
        super.onResume();
        WatchService.refresh = this::render;
        refreshFolders();
        render();
    }

    @Override protected void onPause() {
        WatchService.refresh = null;
        super.onPause();
    }

    private void render() {
        boolean on = WatchService.running;
        cancelJob.setVisibility(on&&WatchService.activeToken!=0?View.VISIBLE:View.GONE);
        cancelJob.setText(Words.cancelRequestQueued()+WatchService.queued);
        boolean test = config.local();
        int route=Math.max(0,java.util.Arrays.asList(Plan.STRATEGIES).indexOf(config.route()));
        String headline=test ? Words.localTest() : config.chat()?Words.chatgptPlan():Plan.names()[route];
        if (!config.subject().isEmpty()) headline+=" · "+Library.name(config);
        if(on?WatchService.collecting:config.autoSeries())headline+=Words.autoGroup();
        else if (config.batch()>1) headline+=Words.batch()+config.batch();
        if (config.enabled("textOnly")) headline+=" · OCR";
        mode.setText(headline);
        status.setText(on ? Words.monitoringOn() : Words.monitoringOff());
        toggle.setText(on?Words.stop():!test&&!config.configured()?Words.connectModel():test?Words.startTest():Words.startMonitoring());
        detail.setText((config.incognito()?Words.privateText():"")+(on?WatchService.state:test?Words.afterStartingTakeAScreenshotTo():!config.configured()?Words.chooseAnAnswerSourceOrSign():Words.afterStartingTakeAScreenshotYour()));
        toggle.setBackground(new android.graphics.drawable.RippleDrawable(
            android.content.res.ColorStateList.valueOf(0x30000000), shape(on ? 0xffffcdbf : MINT, 16), null));
        String saved = config.folder();
        String suggested = detected.best();
        if (!saved.isEmpty()) {
            String id = DocumentsContract.getTreeDocumentId(Uri.parse(saved));
            folder.setText(ScreenshotFolders.display(id));
            folderHint.setText(!folderGranted ? Words.grantAccessAgain() :
                id.equals(suggested) ? Words.detectedAutomatically() : Words.selectedManually());
        } else if (suggested != null) {
            folder.setText(ScreenshotFolders.display(suggested));
            folderHint.setText(Words.foundConfirmAccess());
        } else {
            folder.setText(Words.chooseFolder());
            folderHint.setText(Words.takeAScreenshotForAutomaticDetection());
        }
        model.setText(config.chat()?"ChatGPT · "+config.chatModel():config.study()?Plan.modelPool(config.route(),config.smartMode()):getString(R.string.model_title,config.provider().title(),config.model()));
        apiHint.setText(config.smart()?Smart.sources(config):config.chat()?Words.usingYourChatgptPlan():config.provider()==Provider.LOCAL ? Words.onDeviceServer() :
                config.hasKey() ? Words.keySaved() : Words.addApiKey());
        String timer = config.minutes() == 0 ? Words.noTimer() : config.minutes() + Words.min();
        sessionHint.setText(getString(R.string.session_summary,Config.formats()[config.format()],timer,
                config.streaming() ? Words.streaming() : ""));
        for (View v : new View[]{folderRow, apiRow, sessionRow, local,advanced,courses,images,profiles,appearance}) {
            v.setEnabled(!on);
            v.setAlpha(on ? 0.58f : 1f);
        }
        images.setText(!on?Words.imageProcessing():WatchService.collecting?Words.disableAutoGrouping():Words.enableAutoGrouping());
        images.setEnabled(!WatchService.single);
        images.setAlpha(WatchService.single?.58f:1f);
        java.util.Set<String> hosts=new java.util.LinkedHashSet<>();
        hosts.add(config.chat()?"api.openai.com":Uri.parse(config.url()).getHost());
        if(!config.chat())for (String key:Plan.fields(config.route())) {
            Plan.Target target=Plan.role(config,key);
            if (target!=null) hosts.add(Uri.parse(target.address).getHost());
        }
        String payload=config.enabled("textOnly")?Words.recognizedText():Words.newImages();
        if (!config.subject().isEmpty() && config.number(Library.key(config,"mode"),0)>0)
            payload+=Words.andMatchingMaterials();
        if(!test&&!on&&!config.configured()){
            description.setText(Words.imagesStayOnThisDeviceUntil());return;
        }
        if(config.smart()&&!test){
            description.setText(Smart.sources(config).equals(Words.onDeviceOnly())?Words.imagesStayOnThisDevice():payload+Words.mayBeSentTo()+Smart.sources(config)+(config.limit()>0?Words.apiLimit()+Usage.dollars(config.limit()):""));
            return;
        }
        description.setText(test ? Words.allImagesStayOnThisDevice()
                : payload+Words.mayBeSentTo2()+String.join(", ",hosts)+Words.existingImagesAreSkipped()
                  +(!config.chat()&&config.limit()>0 ? Words.sessionLimit()+Usage.dollars(config.limit()):""));
    }

    private void refreshFolders() {
        detected = new ScreenshotFolders();
        detected.scan(Environment.getExternalStorageDirectory(), "primary");
        if (Build.VERSION.SDK_INT >= 30) {
            for (StorageVolume volume : getSystemService(StorageManager.class).getStorageVolumes()) {
                if (!volume.isPrimary() && Environment.MEDIA_MOUNTED.equals(volume.getState())) {
                    detected.scan(volume.getDirectory(), volume.getUuid());
                }
            }
        }
        folderGranted = false;
        for (UriPermission grant : getContentResolver().getPersistedUriPermissions()) {
            if (grant.isReadPermission() && grant.getUri().toString().equals(config.folder())) {
                folderGranted = true;
                break;
            }
        }
    }

    private Uri suggestedUri(String id) {
        return DocumentsContract.buildDocumentUri(DOCUMENTS, id);
    }

    private Uri currentDirectory() {
        if (config.folder().isEmpty()) return null;
        Uri tree = Uri.parse(config.folder());
        return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree));
    }

    private void folderOptions() {
        refreshFolders();
        render();
        java.util.List<String> choices = new java.util.ArrayList<>();
        for (String id : detected.paths) {
            String prefix = choices.isEmpty() ? Words.auto() : "";
            choices.add(prefix + ScreenshotFolders.display(id));
        }
        choices.add(Words.chooseManually());
        if (detected.paths.isEmpty()) {
            new ActionPanel.Builder(this).setTitle(Words.folderNotFound())
                .setMessage(Words.takeANormalScreenshotAndSearch())
                .setPositiveButton(Words.searchAgain(), (d, w) -> folderOptions())
                .setNeutralButton(Words.chooseManually2(), (d, w) -> chooseFolder(currentDirectory(), PICK))
                .setNegativeButton(Words.cancel(), null).show();
            return;
        }
        new ChoiceSheet(this,Words.screenshotFolder()).items(choices.toArray(new String[0]), (d, index) -> {
                if (index == choices.size() - 1) {
                    chooseFolder(currentDirectory(), PICK);
                    return;
                }
                String id = detected.paths.get(index);
                Uri target = DocumentsContract.buildTreeDocumentUri(DOCUMENTS, id);
                if (folderGranted && target.toString().equals(config.folder())) {
                    toast(Words.folderAlreadyConnected());
                    return;
                }
                chooseFolder(suggestedUri(id), PICK);
            }).show();
    }

    private void chooseFolder(Uri initial, int request) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        if (initial != null) i.putExtra(DocumentsContract.EXTRA_INITIAL_URI, initial);
        startActivityForResult(i, request);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if(request==91){
            local.setChecked(config.local());
            if(result==RESULT_OK)useTab(false);render();
            if(result==RESULT_OK&&data!=null&&idle()){
                if(data.getBooleanExtra("api",false))setup(false);
                if(data.getBooleanExtra("server",false))setup(true);
                if(data.getBooleanExtra("source",false))chooseSource();
                if(data.getBooleanExtra("folder",false))folderOptions();
            }
            return;
        }
        if ((request != PICK && request != PICK_AND_START) || result != RESULT_OK || data == null || data.getData() == null) return;
        if (!idle()) return;
        Uri uri = data.getData();
        try {
            String old = config.folder();
            getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            config.prefs.edit().putString("folder", uri.toString()).apply();
            refreshFolders();
            render();
            if (!old.isEmpty() && !old.equals(uri.toString())) {
                try {
                    getContentResolver().releasePersistableUriPermission(Uri.parse(old),
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (SecurityException ignored) { }
            }
        } catch (SecurityException ex) {
            toast(Words.chooseAFolderInInternalStorage());
            return;
        }
        if (request == PICK_AND_START && folderGranted) start();
    }

    private void start() {
        refreshFolders();
        if (!folderGranted) {
            Uri initial = currentDirectory();
            if (initial == null && detected.best() != null) initial = suggestedUri(detected.best());
            chooseFolder(initial, PICK_AND_START);
            return;
        }
        if (!config.local() && !config.configured()) { chooseSource(); return; }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFY);
            return;
        }
        NotificationManager m = WatchService.channels(this);
        if (!m.areNotificationsEnabled() || m.getNotificationChannel(WatchService.ANSWERS).getImportance() == 0
            || m.getNotificationChannel(WatchService.SESSION).getImportance() == 0) {
            notificationSettings();
            return;
        }
        startForegroundService(new Intent(this, WatchService.class));
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code != NOTIFY) return;
        if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) start();
        else notificationSettings();
    }

    private void notificationSettings() {
        new ActionPanel.Builder(this).setTitle(Words.notificationsRequired())
            .setMessage(Words.allowNotificationsInAndroidSettingsFor())
            .setPositiveButton(Words.settings(), (d,w) -> startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())))
            .setNegativeButton(Words.cancel(), null).show();
    }

    private EditText field(LinearLayout parent, String title, String value, boolean multiline) {
        TextView caption=add(parent, label(title, 14, GREY, true), 14);
        EditText input = add(parent, new EditText(this), 6);input(input,caption);
        TextView error=add(parent,label("",14,ALERT,true),4);
        error.setVisibility(View.GONE);error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        input.setTag(error);
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence text,int start,int count,int after){}
            public void onTextChanged(CharSequence text,int start,int before,int count){problem(input,null);}
            public void afterTextChanged(android.text.Editable value){}
        });
        input.setTextSize(16);
        input.setSingleLine(!multiline);
        input.setText(value);
        input.setTextColor(INK);
        input.setSaveEnabled(false);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        return input;
    }

    private void problem(EditText field,String message){
        TextView error=(TextView)field.getTag();
        if(message==null&&error.getVisibility()==View.GONE)return;
        error.setText(message);error.setVisibility(message==null?View.GONE:View.VISIBLE);
        if(message!=null){
            field.requestFocus();error.post(()->error.requestRectangleOnScreen(new android.graphics.Rect(0,0,error.getWidth(),error.getHeight())));
        }
    }
    private void sessionOptions() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(22), dp(8), dp(22), dp(10));
        add(form, label(Words.answerFormat(), 14, GREEN, true), 4);
        Spinner formats = add(form, new ChoiceSheet.Field(this), 4);
        ArrayAdapter<String> choices = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, Config.formats());
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        formats.setPrompt(Words.answerFormat());formats.setAdapter(choices);
        formats.setSelection(config.format());
        formats.setMinimumHeight(dp(48));
        Switch sections = add(form, new Switch(this), 12);
        sections.setText(Words.allAnswersFirstThenExplanations());
        sections.setChecked(config.prefs.getBoolean("sections",true));
        sections.setMinimumHeight(dp(48));
        add(form,label(Words.explanationsAreDisabledForLabelOnly(),14,GREY,false),4);
        Switch stream = add(form, new Switch(this), 12);
        stream.setText(Words.showAnswerAsItIsGenerated());
        stream.setChecked(config.streaming());
        stream.setMinimumHeight(dp(48));
        EditText timer = field(form, Words.autoStopMinutes0ForNo(),
                Integer.toString(config.minutes()), false);
        timer.setInputType(InputType.TYPE_CLASS_NUMBER);
        EditText rates = field(form, Words.pricing() + config.model(), config.tariff(), false);
        rates.setHint(Words.forExample040160());
        add(form, label(Words.usdPerMillionTokensSeparateInput(), 14, GREY, false), 5);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        ActionPanel d = new ActionPanel.Builder(this).setTitle(Words.monitoringSettings())
            .setView(scroll).setPositiveButton(Words.save(), null).setNegativeButton(Words.cancel(), null).show();
        d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int minutes;
            try {
                minutes = Integer.parseInt(timer.getText().toString());
                if (minutes < 0 || minutes > 1440) throw new NumberFormatException();
            } catch (NumberFormatException e) {
                problem(timer,Words.enter01440());
                return;
            }
            String price = rates.getText().toString().trim();
            try {
                if (!price.isEmpty()) Usage.rates(price);
            } catch (IllegalArgumentException e) {
                problem(rates,Words.sampleRates040160());
                return;
            }
            if (WatchService.running) { toast(Words.stopMonitoringFirst()); return; }
            SharedPreferences.Editor rateEdit=config.prefs.edit().putInt("minutes", minutes).putBoolean("stream", stream.isChecked())
                .putBoolean("sections",sections.isChecked()).putInt("format", formats.getSelectedItemPosition());
            config.storeRate(rateEdit,config.rateKey(),price);
            rateEdit.apply();
            d.dismiss();
            render();
        });
    }

    private void chooseSource(){
        if(!idle())return;
        new ChoiceSheet(this,Words.chooseSource()).items(new String[]{
            Words.basicCalculations(),"ChatGPT",Words.setUpApi(),Words.ownServer()
        },(d,n)->{
            if(!idle())return;
            if(n==0){
                config.prefs.edit().putBoolean("local",false).putBoolean("useChat",false)
                    .putString("strategy","smart").putInt("smartMode",Smart.FREE).apply();
                local.setChecked(false);render();toast(Words.localSolverEnabledBasicCalculationsAre());
            }else if(n==1)startActivityForResult(new Intent(this,ChatActivity.class),91);
            else setup(n==3);
        }).show();
    }
    private void setup(boolean server){
        guidedApi=true;
        new ApiDialog(server?Provider.LOCAL:config.provider()==Provider.LOCAL?Provider.OPENAI:config.provider()).open();
    }
    private void editApi() {
        new ApiDialog(config.provider()).open();
    }

    private final class ApiDialog {
        private Provider selected;
        private final LinearLayout form = new LinearLayout(MainActivity.this);
        private final EditText key, modelName, url, instructions;
        private final Button providerButton, clear;
        private final LinearLayout custom;
        private final LinearLayout credentials;
        private final TextView addressHint;
        private ActionPanel dialog;

        ApiDialog(Provider initial) {
            selected=initial;
            form.setOrientation(LinearLayout.VERTICAL);
            form.setPadding(dp(22), 0, dp(22), dp(12));
            add(form, label(Words.provider(), 14, GREEN, true), 12);
            providerButton = picker(form);
            providerButton.setOnClickListener(v -> chooseProvider());
            addressHint = add(form, label("", 13, GREY, false), 4);
            custom = add(form, new LinearLayout(MainActivity.this), 0);
            custom.setOrientation(LinearLayout.VERTICAL);
            url = field(custom, Words.fullChatCompletionsUrl(), "", false);
            url.setHint("https://…/v1/chat/completions");
            url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);

            credentials=add(form,new LinearLayout(MainActivity.this),0);
            credentials.setOrientation(LinearLayout.VERTICAL);
            key = field(credentials, Words.apiKey(), "", false);
            key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            clear = add(form, new Button(MainActivity.this), 8);styleButton(clear);clear.setTextColor(ALERT);clear.setBackground(touch(WHITE,14,LINE));
            clear.setAllCaps(false);
            clear.setText(Words.deleteKey());
            clear.setOnClickListener(v -> new ActionPanel.Builder(MainActivity.this)
                    .setTitle(Words.deleteKeyFor() + selected.title() + "?")
                    .setPositiveButton(Words.delete(), (d,w) -> {
                        if (WatchService.running) { toast(Words.stopMonitoringFirst()); return; }
                        config.clearKey(selected);
                        resetKey();
                        render();
                    }).setNegativeButton(Words.cancel(), null).show());

            boolean automatic=!guidedApi&&config.study();
            modelName = field(form, automatic?Words.manualModel():Words.visionModel(), "", false);
            if(automatic)add(form,label(Plan.modelPool(config.route(),config.smartMode()),14,GREEN,false),6);
            modelName.setHint(Words.enterModelId());
            modelName.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            Button list = picker(form);
            list.setText(Words.modelCatalog());
            list.setOnClickListener(v -> chooseModel());
            instructions = field(form, Words.instructionsForAllModels(), config.prompt(), true);
            instructions.setMinLines(3);
            android.text.TextWatcher invalidate = new android.text.TextWatcher() {
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                public void onTextChanged(CharSequence s, int start, int before, int count) {}
                public void afterTextChanged(android.text.Editable s) { draftCatalog = null; }
            };
            key.addTextChangedListener(invalidate);
            url.addTextChangedListener(invalidate);
            showProvider(selected);
        }

        private Button picker(LinearLayout parent) {
            Button b = add(parent, new Button(MainActivity.this), 4);
            b.setAllCaps(false);
            b.setTextColor(GREEN);
            styleButton(b);
            b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            b.setPadding(dp(12), dp(8), dp(12), dp(8));
            b.setStateListAnimator(null);
            return b;
        }

        private void resetKey() {
            key.setText("");
            problem(key,null);
            boolean saved = config.hasKey(selected);
            key.setHint(saved ? Words.savedTypeToReplace() : Words.enterProviderKey());
            clear.setVisibility(saved ? View.VISIBLE : View.GONE);
        }

        private void showProvider(Provider p) {
            selected = p;
            providerButton.setText(getString(R.string.provider_button,p.title()));
            boolean own = p == Provider.CUSTOM || p==Provider.LOCAL;
            credentials.setVisibility(p==Provider.LOCAL?View.GONE:View.VISIBLE);
            custom.setVisibility(own ? View.VISIBLE : View.GONE);
            addressHint.setVisibility(own ? View.GONE : View.VISIBLE);
            addressHint.setText(Uri.parse(p.endpoint).getHost());
            if (p==Provider.LOCAL) {
                addressHint.setVisibility(View.VISIBLE);
                addressHint.setText(R.string.local_hint);
            }
            url.setText(config.address(p));
            problem(url,null);
            modelName.setText(config.model(p));
            problem(modelName,null);
            resetKey();
            form.clearFocus();
        }

        private void chooseProvider() {
            Provider[] providers = Provider.values();
            String[] names = new String[providers.length];
            for (Provider p : providers) {
                names[p.ordinal()] = p.title() + (config.hasKey(p) ? Words.keySaved2() : "");
            }
            new ChoiceSheet(MainActivity.this,Words.provider()).select(names, selected.ordinal(), (d, index) -> {
                    d.dismiss();
                    if (selected != providers[index]) showProvider(providers[index]);
                }).show();
        }

        private ModelCatalog draftCatalog;

        private void chooseModel() {
            String address = url.getText().toString().trim();
            boolean existing = key.length() == 0 && config.hasKey(selected)
                && address.equals(config.address(selected));
            ModelCatalog initial = existing ? config.catalog(selected) : draftCatalog;
            new ModelPicker(selected, address, existing, initial).open();
        }

        private final class ModelPicker {
            private final Provider provider;
            private final String address;
            private final boolean existing;
            private final LinearLayout layout = new LinearLayout(MainActivity.this);
            private final EditText search = new EditText(MainActivity.this);
            private final CheckBox images = new CheckBox(MainActivity.this);
            private final TextView status = label("", 13, GREY, false);
            private final ListView list = new ListView(MainActivity.this);
            private final java.util.List<ModelCatalog.Entry> visible = new java.util.ArrayList<>();
            private ModelCatalog catalog;
            private ActionPanel window;
            private Button refresh;
            private Thread request;
            private String source;

            ModelPicker(Provider provider, String address, boolean existing, ModelCatalog catalog) {
                this.provider = provider;
                this.address = address;
                this.existing = existing;
                this.catalog = catalog;
            }

            void open() {
                layout.setOrientation(LinearLayout.VERTICAL);
                layout.setPadding(dp(20), 0, dp(20), 0);
                search.setSingleLine();
                search.setHint(Words.searchByNameOrId());
                search.setTextSize(16);
                search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
                add(layout, search, 6);
                images.setText(Words.forScreenshots());
                images.setTextColor(INK);
                images.setChecked(true);
                add(layout, images, 0);
                add(layout, status, 2);
                list.setAdapter(new BaseAdapter() {
                    @Override public int getCount() { return visible.size(); }
                    @Override public ModelCatalog.Entry getItem(int i) { return visible.get(i); }
                    @Override public long getItemId(int i) { return i; }
                    @Override public View getView(int position, View recycled, ViewGroup parent) {
                        LinearLayout item = (LinearLayout) recycled;
                        if (item == null) {
                            item = new LinearLayout(MainActivity.this);
                            item.setOrientation(LinearLayout.VERTICAL);
                            item.setPadding(dp(4), dp(10), dp(4), dp(10));
                            add(item, label("", 16, INK, true), 0);
                            add(item, label("", 13, GREY, false), 2);
                        }
                        ModelCatalog.Entry e = getItem(position);
                        boolean current = e.id.equals(modelName.getText().toString());
                        ((TextView) item.getChildAt(0)).setText(getString(R.string.model_id,current ? "✓  " : "",e.id));
                        String name = e.name.isEmpty() || e.name.equals(e.id) ? "" : e.name + " · ";
                        ((TextView) item.getChildAt(1)).setText(getString(R.string.model_id,name,e.support.label()));
                        item.setBackgroundColor(current ? SOFT : WHITE);
                        return item;
                    }
                });
                list.setOnItemClickListener((parent, view, index, id) -> {
                    modelName.setText(visible.get(index).id);
                    problem(modelName,null);
                    window.dismiss();
                });
                layout.addView(list, new LinearLayout.LayoutParams(-1, dp(440), 1));
                window = new ActionPanel.Builder(MainActivity.this).setTitle(provider.title())
                    .setView(layout).setNeutralButton(Words.refresh(), null)
                    .setNegativeButton(Words.close(), null).create();
                window.setOnDismissListener(d -> { if (request != null) request.interrupt(); });
                Window w = window.getWindow();
                w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
                window.show();
                w.setLayout(Math.min(dp(580), getResources().getDisplayMetrics().widthPixels),
                    Math.min(dp(710), (int)(getResources().getDisplayMetrics().heightPixels * 0.90)));
                refresh = window.getButton(AlertDialog.BUTTON_NEUTRAL);
                refresh.setOnClickListener(v -> update());
                images.setOnCheckedChangeListener((v, checked) -> filter());
                search.addTextChangedListener(new android.text.TextWatcher() {
                    public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    public void onTextChanged(CharSequence s, int start, int before, int count) {}
                    public void afterTextChanged(android.text.Editable s) { filter(); }
                });
                if (catalog == null) {
                    catalog = new ModelCatalog(0);
                    for (String id : config.models(provider)) {
                        if (!id.isEmpty()) catalog.entries.put(id,
                            new ModelCatalog.Entry(id, "", ModelCatalog.family(id)));
                    }
                }
                if (catalog.timestamp > 0 && catalog.entries.values().stream().noneMatch(e -> e.support.suitable()))
                    images.setChecked(false);
                source = sourceLabel();
                long age = System.currentTimeMillis() - catalog.timestamp;
                if (age < 0 || age > 12 * 60 * 60 * 1000L) update();
                else filter();
            }

            private String sourceLabel() {
                if (catalog.timestamp == 0) return Words.builtInExamples();
                return Words.saved() + android.text.format.DateFormat.format("dd.MM HH:mm", catalog.timestamp);
            }

            private void filter() {
                String query = search.getText().toString().trim();
                visible.clear();
                for (ModelCatalog.Entry e : catalog.entries.values())
                    if(config.policy().offered(provider,e.id))
                    if (e.matches(query, images.isChecked())) visible.add(e);
                String current = modelName.getText().toString();
                visible.sort((left, right) -> {
                    if (left.id.equals(current)) return right.id.equals(current) ? 0 : -1;
                    if (right.id.equals(current)) return 1;
                    return left.id.compareToIgnoreCase(right.id);
                });
                String count = visible.size() + Words.of() + catalog.entries.size();
                String hint = visible.isEmpty() && images.isChecked() && !catalog.entries.isEmpty()
                    ? Words.clearTheFilterToSeeAll() : "";
                status.setText(getString(R.string.catalog_status,source,count,hint));
                ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
                list.setSelection(0);
            }

            private void update() {
                if (provider==Provider.LOCAL) {
                    source=Words.enterTheRunningLocalModelS();
                    refresh.setEnabled(false);
                    filter();
                    return;
                }
                String typed = key.getText().toString().trim();
                if (ModelCatalog.endpoint(provider, address).isEmpty()) {
                    source = Words.catalogRequiresAUrlEndingIn();
                    refresh.setEnabled(false);
                    filter();
                    return;
                }
                if (!existing && typed.isEmpty()) {
                    source = Words.enterAKeyToLoadThe() + sourceLabel();
                    refresh.setEnabled(false);
                    filter();
                    return;
                }
                refresh.setEnabled(false);
                source = Words.loadingCatalog();
                filter();
                request = new Thread(() -> {
                    try {
                        String token = existing ? config.token(provider) : typed;
                        ModelCatalog loaded = ModelCatalog.fetch(provider, address, token);
                        runOnUiThread(() -> finishLoading(loaded, null));
                    } catch (Exception ex) {
                        String error = ex instanceof Vision.Problem ? ex.getMessage()
                            : Words.catalogUnavailableCheckYourConnectionAnd();
                        runOnUiThread(() -> finishLoading(null, error));
                    }
                }, "model-catalog");
                request.start();
            }

            private void finishLoading(ModelCatalog loaded, String error) {
                if (isDestroyed() || !window.isShowing() || !dialog.isShowing()) return;
                refresh.setEnabled(true);
                if (loaded != null) {
                    catalog = loaded;
                    if (existing) config.cache(provider, loaded);
                    else draftCatalog = loaded;
                    source = Words.fromApi();
                    if (loaded.entries.values().stream().noneMatch(e -> e.support.suitable()))
                        images.setChecked(false);
                } else {
                    source = error + " " + sourceLabel();
                }
                filter();
            }
        }

        void open() {
            ScrollView scroller = new ScrollView(MainActivity.this);
            scroller.addView(form);
            dialog = new ActionPanel.Builder(MainActivity.this).setTitle(Words.apiSettings())
                .setView(scroller).setPositiveButton(Words.save(), null)
                .setNegativeButton(Words.cancel(), null).create();
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            dialog.setOnDismissListener(d->guidedApi=false);
            dialog.show();
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> save());
        }

        private void save() {
            String address = url.getText().toString().trim();
            String token = key.getText().toString().trim();
            String id = modelName.getText().toString().trim();
            String prompt = instructions.getText().toString().trim();
            if (selected==Provider.LOCAL ? !Provider.loopback(address) : !Provider.validUrl(address)) {
                problem(url,selected==Provider.LOCAL ? Words.exampleHttp127001() : Words.enterAFullHttpsUrlWithout());
                url.requestFocus();
                return;
            }
            if (selected!=Provider.LOCAL && token.isEmpty() && (!config.hasKey(selected) || !address.equals(config.address(selected)))) {
                problem(key,Words.enterTheKeyForThisProvider());
                key.requestFocus();
                return;
            }
            if (id.isEmpty() || id.length()>200 || id.matches("(?s).*\\p{Cntrl}.*")
                    || (selected == Provider.GEMINI && !id.matches("[A-Za-z0-9._-]+"))) {
                problem(modelName,Words.specifyAModelId());
                modelName.requestFocus();
                return;
            }
            if (prompt.isEmpty()) {
                problem(instructions,Words.enterInstructions());
                instructions.requestFocus();
                return;
            }
            try {
                if (WatchService.running) { toast(Words.stopMonitoringFirst()); return; }
                config.save(selected, address, id, prompt, token);
                if(guidedApi){
                    config.prefs.edit().putBoolean("local",false).putBoolean("useChat",false).putString("strategy","one").apply();
                    local.setChecked(false);
                }
                if (draftCatalog != null) config.cache(selected, draftCatalog);
                dialog.dismiss();
                render();
            } catch (Exception ex) {
                toast(Words.couldNotSaveApiSettings());
            }
        }
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }
}
