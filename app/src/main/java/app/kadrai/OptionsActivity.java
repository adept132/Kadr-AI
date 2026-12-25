// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class OptionsActivity extends Panel {
    private final Map<String,String> roles=new HashMap<>();
    private final Map<String,String> prices=new HashMap<>();
    private Spinner strategy,smartMode;
    private LinearLayout smartBox;
    private Switch openai,gemini,subscription,reuse,focus,handbook;
    private Switch learn,alwaysJudge;
    private Spinner priority;
    private Spinner reasoning;
    private LinearLayout models;
    private EditText budget,reviewLimit;
    private final EditText[] margins=new EditText[4];
    static final String[] SIDES={"left","top","right","bottom"};
    static final String[] SCALES={"85%","100%","115%","130%","150%"};
    static final int[] SIZE={85,100,115,130,150};

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String screen=getIntent().getStringExtra("screen");
        if ("models".equals(screen)) routing();
        else if ("images".equals(screen)) images();
        else appearance();
    }
    private void showHandbook(){
        String[] names=new String[Handbook.all().length];
        for(int i=0;i<names.length;i++)names[i]=Handbook.all()[i].title;
        new ChoiceSheet(this,Words.reference()).items(names,(dialog,i)->{
            Handbook.Entry note=Handbook.all()[i];
            new ActionPanel.Builder(this).setTitle(note.title).setMessage(note.note)
              .setNeutralButton(Words.backToList(),(a,j)->showHandbook()).setPositiveButton(Words.source2(),(a,j)->{
                  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(note.url)));}
                  catch(ActivityNotFoundException ex){Toast.makeText(this,Words.browserUnavailable(),Toast.LENGTH_SHORT).show();}
              }).show();
        }).show();
    }
    private void routing() {
        title(Words.answerStrategy());
        if(c.chat()){
            hint(card(Words.usingYourChatgptPlan()),Words.switchBackToApiInSubscription());
            button(Words.chatgptSubscription(),v->startActivity(new Intent(this,ChatActivity.class)));
            return;
        }
        LinearLayout main=card(Words.modelSelection());
        strategy=choice(main,Plan.names(),Arrays.asList(Plan.STRATEGIES).indexOf(c.route()));strategy.setPrompt(Words.answerStrategy());
        TextView active=text(main,"",16,GREEN);
        active.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        TextView rule=hint(main,"");
        TextView manual=hint(main,Words.manualModel()+" · "+c.provider().title()+" · "+c.model());
        hint(main,Words.toChangeThePrimaryModelOr());
        for (String key : Plan.ROLES) roles.put(key,c.get(key,""));
        hint(main,Words.gpt54MiniAndNano());
        reasoning=choice(main,new String[]{Words.defaultText(),Words.low(),Words.medium()},c.number("reasoning",0));reasoning.setPrompt(Words.reasoningEffort());
        hint(main,Words.openaiOnlyReasoningMayImproveAccuracy());
        LinearLayout reviewSettings=card(Words.answerReview());
        learn=toggle(reviewSettings,Words.useMyRatingsForModelSelection(),c.enabled("learn"));
        hint(reviewSettings,Words.usesOcrForClassificationAfterFive());
        alwaysJudge=toggle(reviewSettings,Words.reviewEvenWhenModelsAgree(),c.enabled("alwaysJudge"));
        hint(reviewSettings,Words.ifAReviewerIsAssignedComparison());
        hint(main,Words.preferenceForSubjectAndLevel());
        priority=choice(main,new String[]{Words.accuracy(),Words.economy()},c.enabled("economy")?1:0);priority.setPrompt(Words.priority());
        smartBox=card(Words.priorityAndSources());
        smartMode=choice(smartBox,Smart.modes(),c.smartMode());smartMode.setPrompt(Words.automaticMode());
        hint(smartBox,Words.balancedUsesSubjectAndRatingsSpeed());
        openai=toggle(smartBox,Words.allowPaidOpenaiApi(),c.enabled("smartPaid"));
        gemini=toggle(smartBox,Words.allowGemini31FlashLite(),c.enabled("smartGemini"));
        hint(smartBox,Words.forTheFreeQuotaUseA());
        subscription=toggle(smartBox,Words.reviewWithChatgptSubscription(),c.enabled("smartChat"));
        hint(smartBox,Words.signInWithChatgptChooseA());
        handbook=toggle(smartBox,Words.builtInReference(),c.prefs.getBoolean("handbook",true));
        hint(smartBox,Words.balancedAndAccuracyAddUpTo());
        button(smartBox,Words.openReference(),v->showHandbook());
        reuse=toggle(smartBox,Words.reuseExactMatchesFromHistory(),c.enabled("reuse"));
        hint(smartBox,Words.matchesIncludeContentModeAndInstructions());
        Runnable updateModel=()->{
            String route=mode();
            String pool=Plan.modelPool(route,smartMode.getSelectedItemPosition());
            active.setText(pool.isEmpty()?Words.primaryModel()+" · "+c.provider().title()+" · "+c.model():pool);
            manual.setVisibility(pool.isEmpty()?View.GONE:View.VISIBLE);
            rule.setText(Words.modelRule(route));
        };
        updateModel.run();
        smartMode.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> v){}
            public void onItemSelected(AdapterView<?> v,View row,int pos,long id){
                updateModel.run();
                openai.setEnabled(pos!=Smart.FREE);gemini.setEnabled(pos!=Smart.FREE);
                subscription.setEnabled(pos!=Smart.FREE&&pos!=Smart.FAST);
            }
        });
        models=card(Words.modelsAndReview());
        strategy.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> v) {}
            public void onItemSelected(AdapterView<?> v,View row,int pos,long id) { updateModel.run();showRoles(); }
        });
        LinearLayout areas=card(Words.problemsPerPage());
        focus=toggle(areas,Words.cropIndividualProblemsForReview(),c.enabled("focus"));
        hint(areas,Words.adaptiveAndAutomaticReviewResendCrops());
        LinearLayout limits=card(Words.sessionLimit2());
        budget=field(limits,Words.usd0DisablesTheLimit(),c.get("budget","0"),false);
        hint(limits,Words.theEstimateCoversAllModelsAnd());
        reviewLimit=field(limits,Words.reviewBudgetPerImageUsd(),c.get("reviewLimit","0.07"),false);
        hint(limits,Words.forAdaptiveReview0KeepsLocal());
        button(Words.saveStrategy(),v->savePlan());
    }
    private String mode() { return Plan.STRATEGIES[strategy.getSelectedItemPosition()]; }
    private void showRoles() {
        models.removeAllViews();
        text(models,Words.modelsAndReview(),18,INK).setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        String mode=mode();
        smartBox.setVisibility("smart".equals(mode)?View.VISIBLE:View.GONE);
        boolean study="study".equals(mode);
        priority.setEnabled(study);
        reasoning.setEnabled(!study);
        alwaysJudge.setEnabled("compare".equals(mode));
        learn.setEnabled("auto".equals(mode));
        if("smart".equals(mode)){
            hint(models,Words.withoutAnApiOnlyLocalCalculations());
            return;
        }
        if("audit".equals(mode)){
            text(models,Words.reviewEachProblem(),17,GREEN);
            hint(models,Words.openaiLunaNanoMiniTerraOr());
            hint(models,Words.riskUsesOcrArithmeticCompletenessAnd());
            return;
        }
        if(study) {
            text(models,Plan.modelPool(mode,0),17,GREEN);
            hint(models,Words.onDeviceOcrEstimatesSubjectLevel());
            hint(models,Words.studyHelp());
            hint(models,Words.setSubjectAndLevelInMaterials());
            return;
        }
        hint(models,"compare".equals(mode) ?
            Words.oneParallelRequestPerModelFirst() :
            "auto".equals(mode) ? Words.localOcrHelpsChooseAModel() :
            Words.kadrUsesThePrimaryModel());
        for (String key:Plan.fields(mode)) {
            String label=Plan.labels()[Arrays.asList(Plan.ROLES).indexOf(key)];
            String value=roles.get(key);
            String empty=("math".equals(key)||"charts".equals(key)||"unclear".equals(key)) ? Words.primary() : Words.none();
            button(models,label+"\n"+(value.isEmpty()?empty:Plan.Target.parse(value).label()),v->choose(key,label));
        }
        hint(models,Words.fallbackActivatesOnNetworkFailureOverload());
    }
    private void choose(String key,String label) {
        List<Provider> available=new ArrayList<>();
        List<String> names=new ArrayList<>();
        names.add(Words.clearSelection());
        for (Provider p:Provider.values()) if (c.configured(p)) {
            available.add(p);
            names.add(p.title());
        }
        if (available.isEmpty()) { toast(Words.saveTheKeyInApiSettings()); return; }
        new ChoiceSheet(this,label).items(names.toArray(new String[0]),(d,n)->{
            if (n==0) { roles.put(key,""); showRoles(); }
            else edit(key,available.get(n-1));
        }).show();
    }
    private void edit(String key,Provider p) {
        LinearLayout form=column();
        String old=roles.get(key);
        String initial=old.isEmpty() || Plan.Target.parse(old).provider!=p ? c.model(p) : Plan.Target.parse(old).model;
        EditText model=field(form,Words.modelId(),initial,false);
        LinkedHashSet<String> ids=new LinkedHashSet<>();
        ids.add(c.model(p));
        ids.addAll(Arrays.asList(c.models(p)));
        ids.remove("");
        ModelCatalog catalog=c.catalog(p);
        if (catalog!=null) for (ModelCatalog.Entry item:catalog.entries.values())
            if (c.policy().offered(p,item.id)&&item.support.suitable()) ids.add(item.id);
        EditText rate=field(form,Words.inputOutputCachedUsdPerMillion(),"",false);
        Runnable refresh=()->{
            String id=model.getText().toString().trim();
            String slot="rate:"+p.name()+":"+c.address(p)+":"+id;
            rate.setText(prices.getOrDefault(slot,c.tariff(p,id)));
        };
        model.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int d){}
            public void onTextChanged(CharSequence s,int a,int b,int d){}
            public void afterTextChanged(android.text.Editable s){ refresh.run(); }
        });
        refresh.run();
        button(form,Words.fromSavedCatalog(),v->{
            String[] list=ids.toArray(new String[0]);
            new ChoiceSheet(this,Words.model2()).items(list,(d,i)->model.setText(list[i])).show();
        });
        hint(form,c.address(p));
        form(p.title(),form,()->{
            String id=model.getText().toString().trim(), price=rate.getText().toString().trim();
            if (id.isEmpty() || id.length()>200 || id.contains("\n") ||
                    (p==Provider.GEMINI && !id.matches("[A-Za-z0-9._-]+"))) {
                model.setError(Words.checkTheId()); return false;
            }
            try { if (!price.isEmpty()) Usage.rates(price); }
            catch (Exception e) { rate.setError(Words.example0401600()); return false; }
            prices.put("rate:"+p.name()+":"+c.address(p)+":"+id,price);
            roles.put(key,new Plan.Target(p,id,c.address(p)).encode());
            showRoles();
            return true;
        });
    }
    private void savePlan() {
        if (!idle()) return;
        double limit;
        try {
            limit=Double.parseDouble(budget.getText().toString().trim().replace(',','.'));
            if (!Double.isFinite(limit) || limit<0) throw new IllegalArgumentException();
        } catch (Exception e) { budget.setError(Words.enterANonnegativeAmount()); return; }
        double review;
        try{
            review=Double.parseDouble(reviewLimit.getText().toString().trim().replace(',','.'));
            if(!Double.isFinite(review)||review<0)throw new IllegalArgumentException();
        }catch(Exception e){reviewLimit.setError(Words.enterANonnegativeAmount());return;}
        if(("audit".equals(mode())||"study".equals(mode())) && (c.provider()!=Provider.OPENAI || !c.configured())) {
            toast(Words.selectOpenaiAndSaveTheKey());return;
        }
        int policy=smartMode.getSelectedItemPosition();
        if("smart".equals(mode())&&policy!=Smart.FREE){
            if(openai.isChecked()&&!c.hasKey(Provider.OPENAI)){toast(Words.saveYourOpenaiKey());return;}
            if(gemini.isChecked()&&!c.hasKey(Provider.GEMINI)){toast(Words.saveYourGeminiKey());return;}
            if(policy!=Smart.FAST&&subscription.isChecked()&&(!c.prefs.contains("chat.secret")||c.chatModel().isEmpty()||!openai.isChecked()&&!gemini.isChecked())){
                toast(Words.connectChatgptAndSelectAnApi());return;
            }
        }
        Set<String> seen=new HashSet<>();
        seen.add(new Plan.Target(c.provider(),c.model(),c.url()).encode());
        for (String role : Plan.fields(mode())) {
            String spec=roles.get(role);
            if (spec.isEmpty()) continue;
            try { Plan.Target.parse(spec).validate(c); }
            catch (Exception ex) { toast(Words.checkTheModelAndKeyFor()); return; }
            if (("second".equals(role) || "third".equals(role)) && !seen.add(spec)) {
                toast(Words.chooseDifferentModelsForComparison()); return;
            }
            if("judge".equals(role) && seen.contains(spec)) {toast(Words.chooseASeparateReviewer());return;}
            if ("fallback".equals(role) && seen.contains(spec)) { toast(Words.chooseASeparateFallbackModel()); return; }
        }
        if ("compare".equals(mode()) && seen.size()<2) { toast(Words.addASecondModel()); return; }
        SharedPreferences.Editor e=c.prefs.edit().putString("reviewLimit",Double.toString(review)).putBoolean("economy",priority.getSelectedItemPosition()==1).putInt("reasoning",reasoning.getSelectedItemPosition()).putBoolean("learn",learn.isChecked()).putBoolean("alwaysJudge",alwaysJudge.isChecked()).putString("strategy",mode()).putString("budget",Double.toString(limit));
        e.putBoolean("focus",focus.isChecked());
        if("smart".equals(mode()))e.putInt("smartMode",policy).putBoolean("reuse",reuse.isChecked()).putBoolean("handbook",handbook.isChecked())
            .putBoolean("smartPaid",policy!=Smart.FREE&&openai.isChecked()).putBoolean("smartGemini",policy!=Smart.FREE&&gemini.isChecked())
            .putBoolean("smartChat",policy!=Smart.FREE&&policy!=Smart.FAST&&subscription.isChecked());
        for (String key : Plan.ROLES) e.putString(key,roles.get(key));
        prices.forEach((key,price)->c.storeRate(e,key,price));
        e.apply();
        finish();
    }
    private void images() {
        title(Words.imageProcessing());
        LinearLayout batch=card(Words.imagesPerRequest());
        Spinner size=choice(batch,new String[]{Words.one(),Words.two(),Words.three(),Words.four(),Words.five(),Words.autoUpToFive()},c.autoSeries()?5:c.batch()-1);size.setPrompt(Words.imagesInRequest());
        TextView timing=hint(batch,Words.batchHint(size.getSelectedItemPosition()));
        size.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,View v,int i,long id){timing.setText(Words.batchHint(i));}
            public void onNothingSelected(AdapterView<?> parent){}
        });
        LinearLayout ocr=card(Words.localRecognition());
        Switch filter=toggle(ocr,Words.sendProblemsOnly(),c.tasksOnly());
        hint(ocr,Words.onDeviceOcrChecksForQuestions());
        Switch calc=toggle(ocr,Words.checkArithmeticOnDevice(),c.enabled("arithmetic"));
        hint(ocr,Words.forExpressionsLike1264());
        Switch only=toggle(ocr,Words.sendOcrTextOnly(),c.enabled("textOnly"));
        hint(ocr,Words.russianAndEnglishKeepImagesFor());
        LinearLayout box=card(Words.cropEdges());
        hint(box,Words.percentageOnEachSideCroppingApplies());
        String[] labels={Words.left(),Words.top(),Words.right(),Words.bottom()};
        for (int i=0;i<4;i++) {
            margins[i]=field(box,labels[i],""+c.number(SIDES[i],0),false);
            margins[i].setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        }
        button(Words.saveImageSettings(),v->{
            if (!idle()) return;
            int[] m=new int[4];
            for (int i=0;i<4;i++) try {
                m[i]=Integer.parseInt(margins[i].getText().toString());
                if (m[i]<0 || m[i]>90) throw new NumberFormatException();
            } catch (NumberFormatException ex) { margins[i].setError(Words.text0To90()); return; }
            if (m[0]+m[2]>90 || m[1]+m[3]>90) { toast(Words.keepAtLeast10OnEach()); return; }
            SharedPreferences.Editor e=c.prefs.edit().putBoolean("autoSeries",size.getSelectedItemPosition()==5).putInt("batch",size.getSelectedItemPosition()==5?1:size.getSelectedItemPosition()+1)
                .putBoolean("tasksOnly",filter.isChecked()).putBoolean("arithmetic",calc.isChecked()).putBoolean("textOnly",only.isChecked());
            for (int i=0;i<4;i++) e.putInt(SIDES[i],m[i]);
            e.apply();
            finish();
        });
    }
    private void appearance() {
        title(Words.appearance());
        LinearLayout box=card(Words.themeAndText());
        hint(box,Words.languageLabel());
        Spinner language=choice(box,Words.languageChoices(),KadrApp.choice(this));
        language.setPrompt(Words.languageLabel());
        hint(box,Words.theme());
        Spinner theme=choice(box,new String[]{Words.systemDefault(),Words.light(),Words.dark()},c.number("theme",0));theme.setPrompt(Words.theme());
        hint(box,Words.relativeToSystemSize());
        Spinner scale=choice(box,SCALES,Arrays.binarySearch(SIZE,c.number("scale",100)));scale.setPrompt(Words.textSize());
        LinearLayout floating=card(Words.floatingWindow());
        Switch overlay=toggle(floating,Words.displayOverApps(),c.enabled("overlay"));
        hint(floating,Words.theFinalAnswerAppearsFor45());
        button(floating,Words.androidPermission(),v->{
            try { startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()))); }
            catch (ActivityNotFoundException ex) { toast(Words.openPermissionsInAndroidSettings()); }
        });
        button(Words.apply(),v->{
            if (!idle()) return;
            if (overlay.isChecked() && !Settings.canDrawOverlays(this)) {toast(Words.allowDisplayOverOtherApps());return;}
            c.prefs.edit().putInt("theme",theme.getSelectedItemPosition()).putInt("scale",SIZE[scale.getSelectedItemPosition()])
                .putBoolean("overlay",overlay.isChecked()).apply();
            if (language.getSelectedItemPosition()!=KadrApp.choice(this))
                KadrApp.applyLanguage(this,language.getSelectedItemPosition());
            finish();
        });
    }
}
