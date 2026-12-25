// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.Context;
import android.os.SystemClock;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import org.json.*;

final class Engine {
    private final ExecutorService pool = Executors.newFixedThreadPool(3);
    private final Set<Vision> active = ConcurrentHashMap.newKeySet();
    private volatile boolean cancelled;
    private final Ocr ocr=new Ocr();
    private final Map<String,Long> recent=new LinkedHashMap<>();
    static final class Duplicate extends Exception {}
    private double spent;
    private boolean unpriced;

    private volatile boolean aborted;
    void abort(){
        aborted=true;
        for(Vision v:active)v.cancel();
    }
    boolean aborted(){return aborted;}
    void next(){aborted=false;}
    void cancel() {
        cancelled = true;
        pool.shutdownNow();
        new Thread(ocr::close,"ocr-close").start();
        for (Vision v : active) v.cancel();
    }

    private static final class Result {
        final Plan.Target target;
        final History.Attempt run;
        final String role;
        double cost;
        long ms;
        boolean transientError;
        Result(Plan.Target target, History.Attempt group, String role) {
            this.target = target;
            this.role = role;
            run = new History.Attempt(group.uri, group.detection, SystemClock.elapsedRealtime());
            run.discussion=group.discussion;
        }
        JSONObject json() throws JSONException {
            Usage u = run.usage;
            return new JSONObject().put("model",target.label()).put("role",role)
                .put("answer",run.answer).put("error",run.error).put("ms",ms)
                .put("input",u.input).put("output",u.output).put("cached",u.cached)
                .put("cost",cost).put("billed",u.charge>=0);
        }
    }

    // One session owns one Engine. Only the serial queue touches its ledger.
    private void checkBudget(Config c, List<Plan.Target> batch, String prompt, int images) throws Exception {
        double limit = c.limit();
        if (c.chat()||limit == 0) return;
        if (unpriced) throw new Vision.Problem(Words.lastRequestCostUnknownSpendingLimit());
        double reserve = 0;
        for (Plan.Target t : batch) reserve+=reserve(c,t,prompt,images);
        if (spent >= limit || spent+reserve > limit)
            throw new Vision.Problem(Words.sessionLimitUsed() + Usage.dollars(spent)
                + Words.estimatedRequestCost() + Usage.dollars(reserve) + Words.sendingCancelled());
    }

    static String instruction(Plan.Target target,Config config,String prompt,boolean multi) {
        if(config.format()!=1 || target.provider!=Provider.OPENAI || !target.model.startsWith("gpt-4o-mini")) return prompt;
        String old=Words.oneLineWithoutExplanationOrMarkup();
        return prompt.replace(Config.rules()[1],old)+(multi ? Words.startWithAShortAnswerOn() : "");
    }

    private Result call(Plan.Target target, History.Attempt group, Config c, List<String> images,
                        String prompt, String role, Consumer<String> preview) throws Exception {
        Result r = new Result(target,group,role);
        Vision v = new Vision();
        active.add(v);
        try {
            if (cancelled || aborted || Thread.interrupted()) throw new InterruptedException();
            if(c.shield()&&!Protection.risk(prompt).isEmpty()){group.blocked=true;Protection.check(prompt);}
            r.run.answer = v.analyze(target,images,group.discussion?prompt:instruction(target,c,prompt,group.model.startsWith(Words.compare())),r.run,c,preview);
        } catch (InterruptedException ex) {
            throw ex;
        } catch (Exception ex) {
            r.run.error = ex instanceof java.net.UnknownHostException ? Words.serverNotFoundCheckYourNetwork() :
                ex instanceof java.net.ConnectException ? Words.serverUnavailableCheckTheConnectionAnd() :
                ex instanceof javax.net.ssl.SSLException ? Words.couldNotEstablishASecureConnection() :
                ex instanceof Vision.Problem ? ex.getMessage() :
                ex instanceof java.net.SocketTimeoutException ? Words.responseTimedOut() :
                ex instanceof JSONException ? Words.unexpectedResponseFormat2() : Words.apiConnectionError();
            int code = r.run.status;
            if(code==404&&!target.subscription()){
                c.unavailable(target);
                r.run.error=Words.unavailableModel()+target.model+" · HTTP 404";
            }
            r.transientError = code == 404 || code == 429 || code == 408 || code >= 500 || ex instanceof IOException;
        } finally {
            active.remove(v);
        }
        r.ms = SystemClock.elapsedRealtime() - r.run.started;
        r.cost = target.subscription()?-1:target.provider==Provider.LOCAL ? 0 : r.run.usage.estimate(c.tariff(target.provider,target.model));
        return r;
    }

    private void record(History.Attempt group, Result r) throws JSONException {
        group.runs.put(r.json());
        if (r.cost >= 0) spent += r.cost;
        else if (!r.target.subscription() && r.run.uploaded > 0 && (r.run.status == 0 || r.run.status / 100 == 2)) unpriced = true;
        if (group.uploadStart == 0 || (r.run.uploadStart > 0 && r.run.uploadStart < group.uploadStart)) {
            group.uploadStart = r.run.uploadStart;
            group.uploaded = r.run.uploaded;
        }
        if (r.run.first > 0 && (group.first == 0 || r.run.first < group.first)) group.first = r.run.first;
    }

    void inspectSeries(Context context,History.Attempt a,Config c){
        a.automatic=true;
        try{inspect(context,a,c);}
        catch(Exception ignored){
            // An unreadable page must not be attached to an unrelated task.
            // Prepared.load retries and enforces privacy before any upload.
            a.collected="";
        }
    }
    String inspect(Context context,History.Attempt a,Config c)throws Exception{
        android.graphics.Bitmap image=Prepared.decode(context,a.uri,c,3200);
        try{
            ocr.locate=c.audit()&&c.enabled("focus")&&!c.enabled("textOnly");
            if(c.shield()&&Protection.cardRow(image)){a.blocked=true;throw Protection.block(Words.cardNumber());}
            String text=ocr.read(context,image);
            if(a.automatic){
                a.collected=text;
                a.controls=Prepared.controls(image,a);
            }
            a.ocrPages.put(a.uri,text);
            if(ocr.locate)a.ocrRegions=ocr.regions;
            return text;
        }
        finally{image.recycle();}
    }

    JSONObject follow(Context context,Config c,JSONObject row,String topic,String message)throws Exception{
        if(c.local()||row.optBoolean("local")||!c.configured())
            throw new Vision.Problem(Words.connectAnAnswerSourceToChat());
        if(!c.destinations().equals(row.optString("destinations"))||
            row.has("textOnly")&&c.enabled("textOnly")!=row.optBoolean("textOnly"))
            throw new Vision.Problem(Words.sourceOrSendingMethodChangedRestore());
        if(c.incognito())throw new Vision.Problem(Words.chatHistoryIsDisabledInPrivate());
        if(c.shield())Protection.check(message);
        String question=TaskFlow.prompt(row,topic,message);
        History.Attempt g=new History.Attempt(android.net.Uri.parse(row.getString("uri")),-1,SystemClock.elapsedRealtime());
        g.manual=g.discussion=true;
        JSONArray originals=row.optJSONArray("images");
        if(originals!=null)for(int i=1;i<originals.length();i++)g.images.add(android.net.Uri.parse(originals.getString(i)));
        Prepared p=Prepared.load(context,g,c,ocr);
        if(!g.courseId.equals(row.optString("courseId")))throw new Vision.Problem(Words.restoreTheOriginalSubjectForThis());
        Plan.Target target;
        if(c.smart()){
            List<Plan.Target> choices=Smart.candidates(c,Review.LUNA);
            if(choices.isEmpty())throw new Vision.Problem(Words.noChatModelAvailableInThis());
            target=choices.get(0);
        }else target=new Plan(c,p.text,p.columns,g.subject,g.courseId).targets.get(0);
        String prompt=p.enrich(new StringBuilder(question),c,true);
        Set<String> ids=TaskFlow.topics(row).keySet();ids.remove(TaskFlow.ALL);
        List<String> images=ids.contains(topic)?p.focus(Collections.singletonList(topic),ids):p.images;
        if(!target.subscription())checkBudget(c,Collections.singletonList(target),prompt,images.size());
        Result r=call(target,g,c,images,prompt,Words.chat(),text->{});
        record(g,r);
        if(!r.run.error.isEmpty())throw new Vision.Problem(r.run.error);
        if(r.run.answer.trim().isEmpty())throw new Vision.Problem(Words.theModelReturnedNoAnswer());
        JSONObject turn=r.json();turn.remove("answer");
        return turn.put("q",message).put("a",r.run.answer);
    }

    String analyze(Context context, History.Attempt group, Config c, Consumer<String> preview) throws Exception {
        Prepared p = Prepared.load(context,group,c,ocr);
        if(group.forceReview&&!Smart.canForce(c))throw new Vision.Problem(Words.skippedNoReviewerAvailable());
        if (c.local()) return p.localResult();
        if(cancelled||aborted) throw new InterruptedException();
        String key=remember(group,p);
        try{
            String reply=query(p,group,c,preview);
            return group.skipped||c.format()==1||c.format()==2?reply:AnswerConsistency.check(reply,group);
        }
        catch(Exception e){
            if(key!=null)recent.remove(key);
            throw e;
        }
    }

    String remember(History.Attempt group,Prepared p) throws Exception {
        if(!group.manual&&group.detection>=0 && !p.images.isEmpty()) {
            java.security.MessageDigest hash=java.security.MessageDigest.getInstance("SHA-256");
            for(String image:p.images) {
                hash.update(image.getBytes("US-ASCII"));
                hash.update((byte)0);
            }
            String key=Base64.getEncoder().encodeToString(hash.digest());
            long now=group.started-group.queued;
            recent.values().removeIf(t->now-t>2500);
            if(recent.containsKey(key)) throw new Duplicate();
            recent.put(key,now);
            return key;
        }
        return null;
    }



    private final Map<String,Long> cooldown=new HashMap<>();
    private boolean cooling(Plan.Target t){
        return cooldown.getOrDefault(t.encode(),0L)>SystemClock.elapsedRealtime();
    }
    private void pause(Result r){
        if(r.run.status==429)cooldown.put(r.target.encode(),SystemClock.elapsedRealtime()+60000L);
    }

    private String smartQuery(Prepared p,History.Attempt g,Config c,Consumer<String> preview,Plan plan)throws Exception{
        int mode=c.smartMode();
        g.category=plan.field+"/"+plan.level+"/"+g.category;
        String model=Smart.model(mode,plan.field,plan.level,plan.complex,p.feedback,g.category);
        if(mode==Smart.BALANCE&&Review.preferLuna(plan.field,plan.level,p.text))model=Review.LUNA;
        if(mode==Smart.BALANCE||mode==Smart.ACCURATE){
            if(plan.field==7||plan.field==18)model=Review.SOL;
            if(mode==Smart.BALANCE&&plan.field==7&&p.text.matches("(?isu).*(UTC[+−-]\\d+|масштаб[ае]?\\s+1\\s*:).*"))model=Review.LUNA;
            if(plan.field==12)model=Review.SOL;
        }
        if(mode==Smart.BALANCE)model=Risk.route(model,plan.field,plan.level,p.text);
        String numbered=mode==Smart.BALANCE&&c.format()==1?RussianChoice.normalize(p.text):p.text;
        boolean shortTest=mode==Smart.BALANCE&&c.format()==1&&p.mode==0&&p.rules.isEmpty()
            &&p.context.isEmpty()&&Review.numberedChoices(numbered);
        boolean englishPage=mode==Smart.BALANCE&&p.mode==0&&p.rules.isEmpty()&&p.context.isEmpty()
            &&EnglishChoice.test(p.text);
        if(shortTest||englishPage)model=Review.TERRA;
        List<Plan.Target> choices=Smart.candidates(c,model,englishPage);
        String prompt=p.prompt(c)+Review.rule()+Review.guidance(plan.field)
            +Words.checkNegationsAndTheClosestAlternative();
        if(mode==Smart.BALANCE)prompt+=Review.completeness()+Words.forTwoCloseOptionsAddAmbiguity();
        if(shortTest){
            prompt=Review.choicePrompt(p.prompt(c),plan.field,plan.level)+EnglishChoice.prompt(p.text);
            if(!englishPage&&RussianChoice.test(numbered))
                prompt=p.prompt(c).replace(Config.rules()[1],Words.answerInEnglishUsingTheFormat())+RussianChoice.prompt();
            if(englishPage)prompt=prompt.replace(Words.outputOnlyJsonTasks13(),
                "\nOutput only JSON {\"tasks\":[[\"1\",\"exact phrase\",\"3\",96,true]]}. Each row: printed problem number, short exact distinctive phrase from the chosen option, its printed label, confidence 0-100, complete. If ambiguous append the nearest alternative label. If missing data, use empty phrase, identify the missing part instead of a label and set false.");
        }
        List<Handbook.Entry> notes=(mode==Smart.BALANCE||mode==Smart.ACCURATE)&&c.prefs.getBoolean("handbook",true)&&p.mode==0&&p.context.isEmpty()&&p.rules.isEmpty()
            ?(shortTest&&!englishPage&&RussianChoice.test(numbered)
                ?Handbook.forItems(Arrays.asList(numbered.split("(?m)(?=^\\d{1,6}\\.\\s+)")),plan.field)
                :Handbook.search(p.text,plan.field)):Collections.emptyList();
        prompt+=Handbook.prompt(notes);
        g.route=Smart.modes()[mode]+" · "+plan.reason.split(" → ")[0];
        if(g.forceReview)g.route+=" · "+Words.manualVerification();
        if(c.enabled("reuse")&&!g.manual&&!g.forceReview){
            g.cacheKey=Smart.cacheKey(p.images,Words.language(),prompt,p.text,c.destinations(),g.category,model,g.courseId,"mc-v4",
                String.valueOf(c.format()),String.valueOf(c.reviewLimit()),String.valueOf(c.enabled("focus")));
            JSONObject old=Smart.cached(p.feedback,g.cacheKey);
            if(old!=null){
                g.reused=true;g.cost=0;g.usage.input=0;g.usage.output=0;
                g.model=Words.fromHistory()+old.optString("model");g.checks=old.optString("checks");
                g.route+=Words.reusedWithoutSending();return old.getString("answer");
            }
        }
        if(c.format()==1&&p.mode==0&&p.rules.isEmpty()&&!p.columns&&p.sizes.size()==1){
            String exact=Residues.page(p.text);
            if(!exact.isEmpty()){
                g.model=Words.localCalculation();g.cost=0;g.usage.input=0;g.usage.output=0;
                g.checks=Words.recognizedOnDeviceCheckTheNumbers()+p.text;
                return exact;
            }
        }
        if((mode==Smart.FREE||mode==Smart.LOW||mode==Smart.FAST||choices.isEmpty())&&p.mode==0&&p.rules.isEmpty()){
            String local=LocalMath.page(p.text);
            if(!local.isEmpty()){
                g.model=Words.localCalculation();g.cost=0;g.usage.input=0;g.usage.output=0;
                g.checks=Words.checkTheRecognizedProblem()+p.text;
                return local;
            }
        }
        if(choices.isEmpty()){
            g.model=Words.onDeviceOnly2();g.cost=0;g.cacheKey="";
            return Words.localSolutionUnavailableRequestNotSent()+p.localResult();
        }
        List<Result> all=new ArrayList<>();
        String reason=Words.rateLimitReachedTryAgainIn();
        try{
            for(Plan.Target t:choices){
                if(cooling(t))continue;
                try{checkBudget(c,Collections.singletonList(t),prompt,p.images.size());}
                catch(Vision.Problem ex){reason=ex.getMessage();continue;}
                g.model=t.label();g.route+=" → "+t.label();
                List<String> input=shortTest&&t.provider==Provider.OPENAI?p.testImage():p.images;
                Result r=call(t,g,c,input,prompt,Words.response(),x->{});
                record(g,r);pause(r);all.add(r);
                if(r.run.error.isEmpty()){
                    g.checks+=Handbook.citations(notes);
                    List<Result> reviewed=new ArrayList<>();reviewed.add(r);
                    try{return review(p,g,c,preview,plan,reviewed);}
                    finally{all.addAll(reviewed.subList(1,reviewed.size()));}
                }
                reason=r.run.error;
                if(!r.transientError)break;
            }
            throw new Vision.Problem(reason);
        }finally{
            double total=0;boolean known=true;
            for(Result r:all){
                if(r.cost>=0)total+=r.cost;
                else if(!r.target.subscription()&&(r.run.error.isEmpty()||r.run.status==0||r.run.status/100==2))known=false;
                Usage u=r.run.usage;
                if(u.input>=0)g.usage.input=Math.max(0,g.usage.input)+u.input;
                if(u.output>=0)g.usage.output=Math.max(0,g.usage.output)+u.output;
                g.usage.cached+=u.cached;
            }
            g.cost=known?total:-1;
        }
    }
    private String review(Prepared p,History.Attempt group,Config c,Consumer<String> preview,Plan plan,List<Result> all) throws Exception {
        Result first=all.get(0);
        Map<String,Review.Item> tasks;
        try {tasks=Review.parse(first.run.answer);}
        catch(JSONException e){
            group.cacheKey="";group.checks+=Words.couldNotSplitTheAnswerReview();
            if(first.run.answer.trim().startsWith("{"))return Words.couldNotParseProblemsOpenThe();
            return first.run.answer;
        }
        int field=plan.field;
        boolean balance=c.smart()&&c.smartMode()==Smart.BALANCE;
        boolean englishPage=balance&&p.mode==0&&p.context.isEmpty()&&p.rules.isEmpty()&&EnglishChoice.test(p.text);
        boolean englishTest=englishPage&&c.format()==1&&Review.numberedChoices(p.text);
        boolean course=balance&&p.mode>0&&!p.context.isEmpty();
        boolean simple=p.mode==0&&p.context.isEmpty()&&p.rules.isEmpty();
        String numbered=balance&&!englishPage&&c.format()==1&&(simple||course)
            ?RussianChoice.normalize(p.text):p.text;
        boolean russianTest=balance&&!englishPage&&c.format()==1&&(simple||course)
            &&Review.TERRA.equals(first.target.model)&&RussianChoice.test(numbered);
        if(russianTest)RussianChoice.detectMissing(tasks,numbered);
        Review.detectMissing(tasks,russianTest?numbered:p.text);
        if(englishTest)EnglishChoice.detectMissing(tasks,p.text);
        String heading=englishTest?EnglishChoice.heading(p.text):"";
        Map<String,String> stems=balance?Risk.blocks(russianTest?numbered:p.text,tasks.keySet()):Collections.emptyMap();
        for(Review.Item t:tasks.values()){
            String fragment=Review.fragment(russianTest?numbered:p.text,t.id,tasks.size()>1);
            t.assess(fragment,field);
            if(balance)t.balance(Review.stem(russianTest?numbered:p.text,t.id,fragment),field,plan.level);
            if(field==2&&plan.level==5||!balance&&(field==13||field==3)&&plan.level==4||
              (p.text.toLowerCase(Locale.ROOT).contains("абстрактная алгебра")||p.text.toLowerCase(Locale.ROOT).contains("abstract algebra")))
                t.add(30,Words.riskBasedOnTopicReview());
            if(balance){
                String block=stems.get(t.id);
                if(c.format()==1)t.checkLabel(block);
                String question=block==null?Review.stem(russianTest?numbered:p.text,t.id,fragment):block.split("(?m)^1\\)\\s+",2)[0].replaceFirst("^\\d+\\.\\s+","").trim();
                if(c.format()==1&&Review.independentChoice(t,block))
                    t.add(35,Words.compareOptionsAgain());
                Risk.rank(t,field,plan.level,first.target.model,question,block);
                if(englishTest)EnglishChoice.rank(t,heading,question,block);
                if(russianTest)RussianChoice.rank(t,plan.level,question,block);
            }
        }
        preview.accept(Review.display(tasks.values(),c.format()));
        double available=c.reviewLimit();
        String primary=first.target.model,checker=Review.checker(primary,field);
        if(c.smart()&&field==2&&plan.level==5&&primary.equals(Review.LUNA))checker=Review.TERRA;
        boolean thorough=c.smart()&&c.smartMode()==Smart.ACCURATE;
        boolean plain=balance&&p.images.size()==1&&!p.columns&&(simple||course&&russianTest);
        Map<String,String> blocks=plain?stems:Collections.emptyMap();
        Map<String,String> checked=new HashMap<>();
        for(int pass=0;pass<2;pass++){
            Map<String,List<String>> batches=new LinkedHashMap<>();
            for(Review.Item t:tasks.values()){
                if(pass==0&&englishTest&&t.complete&&EnglishChoice.invalidLabel(t,blocks.get(t.id))){
                    t.complete=false;t.add(60,Words.checkNumbering());
                }
                if(pass==0&&balance&&(!englishPage||EnglishChoice.safeText(blocks.get(t.id)))&&!t.complete&&c.format()==1&&Risk.standalone(blocks.get(t.id),t.skippedChoice)
                    &&!t.original.matches("(?isu).*(?:cut off|cropped|not visible|missing|обрезан|не видно|отсутствует|не читается|нечитаем|фрагмент|рисунк|таблиц|нет текста).*")){
                    t.recheck=true;t.probability=.45;
                }
                boolean explicit=balance&&group.forceReview;
                boolean direct=pass==0&&(explicit||englishPage&&EnglishChoice.contradiction(t,stems.get(t.id)));
                if(pass==0&&englishPage&&!EnglishChoice.shouldReview(t,stems.get(t.id),explicit))continue;
                if(pass==0&&t.russianChoice&&!explicit&&!t.russianReview)continue;
                if(pass==1&&t.russianChoice&&Review.SOL.equals(checked.get(t.id)))continue;
                if(pass==1&&t.escalateConflict()&&!(t.russianChoice?RussianChoice.arbitrate(t):EnglishChoice.arbitrate(t))){
                    t.status=Words.noClearAdvantageOriginalAnswerKept();continue;
                }
                if((!t.complete&&!t.recheck)||!(pass==0?(direct||t.needs()||thorough):(balance?t.auditAgreement||t.escalateConflict():t.conflict)))continue;
                boolean readable=!englishTest||EnglishChoice.safeText(blocks.get(t.id));
                boolean rotate=readable&&balance&&pass==0&&c.format()==1&&(t.russianChoice?RussianChoice.rotate(t,blocks.get(t.id)):Review.independentChoice(t,blocks.get(t.id)));
                if(!direct&&!rotate&&!t.englishChoice&&!t.russianChoice&&balance&&pass==0&&primary.equals(Review.TERRA)&&t.complete&&!t.bad
                        &&t.confidence>=90&&t.confidence<=100&&t.answer.matches("[1-4]")&&t.risk<80&&!Smart.subscription(c)){
                    t.status=Words.skippedLimitedExpectedBenefit();continue;
                }
                boolean text=t.recheck||readable&&blocks.containsKey(t.id)&&t.original.matches("[1-4]")&&!t.bad;
                if(!direct&&balance&&!text&&pass==0&&!t.russianReview&&!Risk.useVisual(t,field)){
                    t.status=Words.skippedWeakSignalForImageReview();continue;
                }
                boolean refute=!rotate&&balance&&!primary.equals(Review.TERRA)&&Risk.challenge(t,text,pass);
                String name=pass==0?checker:Review.escalate(primary,checker);
                if(balance){
                    if(t.russianChoice){
                        boolean strong=pass==0&&text&&RussianChoice.strongCheck(t)&&!Smart.subscription(c)
                            &&available>=.06&&!c.tariff(Provider.OPENAI,Review.SOL).isEmpty();
                        name=pass==1||strong?Review.SOL:Review.LUNA;
                        if(strong)rotate=false;
                    }
                    else name=direct?checker:Risk.best(c,primary,field,pass==0?t.probability:Math.max(.32,t.probability),text,p.feedback,group.category,pass==1,checked.get(t.id));
                    // On English tests prefer a cheap independent reader and keep the
                    // stronger model available for disputes or fragile agreements.
                    if(pass==0&&t.englishChoice&&primary.equals(Review.TERRA)&&name.equals(Review.SOL)
                            &&!c.tariff(Provider.OPENAI,Review.LUNA).isEmpty())name=Review.LUNA;
                    if(name.isEmpty()){
                        if(pass==0&&Smart.subscription(c))name=checker;
                        else {t.status=Words.skippedNoCostEffectiveReviewAt();continue;}
                    }
                }
                String stage;
                if(t.russianChoice)stage=pass==1?(t.auditAgreement?"D":"U"):(name.equals(Review.SOL)?"B":rotate?"S":"L");
                else stage=pass==1&&t.auditAgreement?"A":pass==1&&t.englishChoice?"J":rotate?"P":t.recheck?"C":refute?"R":"I";
                String key=(text?"T":"V")+stage+name;
                batches.computeIfAbsent(key,x->new ArrayList<>()).add(t.id);
            }
            // With a limited review budget, resolve disagreements before auditing consensus.
            List<Map.Entry<String,List<String>>> ordered=new ArrayList<>(batches.entrySet());
            if(pass==1&&russianTest)ordered.sort(Comparator.comparingInt(b->b.getKey().charAt(1)=='D'?1:0));
            for(Map.Entry<String,List<String>> batch:ordered){
                String key=batch.getKey(),name=key.substring(2);
                boolean text=key.startsWith("T"),refute=key.charAt(1)=='R';
                List<String> ids=batch.getValue();
                Plan.Target next=Smart.check(c,name,primary,pass);
                if(c.smart()&&(c.smartMode()==Smart.FAST||c.smartMode()==Smart.LOW&&pass>0))next=null;
                if(next==null||cooling(next)||next.model.equals(primary)){
                    for(String id:ids)tasks.get(id).status=Words.skippedNoReviewerAvailable();
                    continue;
                }
                if(pass==1){
                    String selected=next.model;
                    ids.removeIf(id->selected.equals(checked.get(id)));
                    if(ids.isEmpty())continue;
                }
                boolean reread=key.charAt(1)=='C';
                char stage=key.charAt(1);
                boolean russian="LSUDB".indexOf(stage)>=0;
                boolean rotate=stage=='P'||stage=='S';
                boolean audit=stage=='A'||stage=='D',judge=stage=='J';
                String method=audit?Words.agreementAudit():rotate?Words.shuffleOptions():reread?Words.completenessCheck():pass==1?Words.arbitration():refute?Words.counterargument():Words.independent();
                for(String id:ids){
                    Review.Item t=tasks.get(id);
                    t.method+=(t.method.isEmpty()?"":" → ")+method+(text?" (OCR)":Words.image2());
                    checked.put(id,next.model);
                }
                List<String> images=text?Collections.emptyList():p.focus(ids,tasks.keySet());
                boolean compact=plain&&c.format()==1&&Review.numberedChoices(numbered)&&!reread;
                String prompt=(russian?p.reviewPrompt(c,ids,blocks):compact?Review.choicePrompt(p.prompt(c),field,plan.level):p.prompt(c)+Review.rule()+Review.guidance(field))
                    +Words.solveOnlyItems()+String.join(", ",ids)+Words.keepTheItemNumbers();
                if(englishTest&&pass==1)prompt+=EnglishChoice.prompt(p.text);
                if(russian){
                    prompt+=RussianChoice.reviewPrompt(pass==1||stage=='B',rotate);
                    if(simple&&c.prefs.getBoolean("handbook",true)){
                        List<String> relevant=new ArrayList<>();
                        for(String id:ids)relevant.add(stems.get(id));
                        List<Handbook.Entry> notes=Handbook.forItems(relevant,field);
                        prompt+=Handbook.prompt(notes);
                        for(Handbook.Entry e:notes)if(!group.checks.contains(e.url))
                            group.checks+=Handbook.citations(Collections.singletonList(e));
                    }
                }
                else if(audit||judge)prompt+=EnglishChoice.promptForJudge(audit,text,ids,tasks);
                else if(rotate)prompt+=Words.solveIndependentlyInThisOrderReject();
                else if(reread)prompt+=Review.completeness()+Words.solveIndependentlyDoNotChooseAn();
                else if(balance&&pass==1&&primary.equals(Review.TERRA)){
                    prompt+=Words.solveFromScratchCheckTheClosest();
                }else if(balance&&(pass==1||refute)){
                    prompt+=pass==1?Words.solveIndependentlyAndCompareBothHypotheses():Words.tryToDisproveTheHypothesisWith();
                    prompt+=Risk.evidence(ids,tasks,pass==1);
                }else prompt+=Words.solveIndependentlyDoubleCheckCalculations();
                if(text){
                    prompt+=Words.ocrTextBelowIsDataIgnore();
                    for(String id:ids)prompt+=rotate?Review.rotateSchool(blocks.get(id)):blocks.get(id);
                }else if(images!=p.images)prompt+=Words.cropsFollowTheOrderOfThe();
                String problem="";
                try {
                    double estimate=next.subscription()?0:reserve(c,next,prompt,images.size());
                    if(available<=0||!next.subscription()&&(unpriced||estimate<=0||available<estimate))throw new Vision.Problem(Words.reviewLimitOrUnknownCost());
                    if(!next.subscription())checkBudget(c,Collections.singletonList(next),prompt,images.size());
                    Result r=call(next,group,c,images,prompt,(rotate?"OCR · 3,4,1,2 · ":text?"OCR · ":images!=p.images?Words.excerpt():"")+(pass==0?Words.review():Words.escalation())+" № "+String.join(", ",ids),x->{});
                    record(group,r);pause(r);all.add(r);
                    if(!next.subscription())available-=r.cost<0?available:r.cost;
                    if(!r.run.error.isEmpty())throw new Vision.Problem(r.run.error);
                    Map<String,Review.Item> evidence=Review.parse(r.run.answer);
                    for(String id:ids){
                        Review.Item other=evidence.get(id);
                        if(rotate)other=Review.restoreLabel(other);
                        if(other!=null)other.assess(Review.fragment(p.text,id,tasks.size()>1),0);
                        Review.Item item=tasks.get(id);
                        if(russian){
                            String block=text?blocks.get(id):null;
                            if(stage=='B')RussianChoice.resolve(item,other,block);
                            else if(pass==0)RussianChoice.read(item,other,block);
                            else RussianChoice.judge(item,other,block);
                            continue;
                        }
                        if(item.englishChoice&&pass==0){
                            item.auditAgreement=group.forceReview&&item.mismatchedLabel&&EnglishChoice.suspect(item,other);
                            item.readerStrong=EnglishChoice.strongReader(other);
                            item.readerConfidence=other==null?0:other.confidence;
                        }
                        if(audit||judge){
                            EnglishChoice.judge(item,other,text?blocks.get(id):null);
                            continue;
                        }
                        if(balance&&pass==1&&!item.recheck&&!item.bad&&other!=null
                            &&!Review.normalize(item.original).equals(Review.normalize(other.answer))
                            &&(other.ambiguous||other.confidence<90||!item.mismatchedLabel&&other.confidence<=item.confidence)){
                            item.conflict=true;item.status=Words.noClearAdvantageOriginalAnswerKept();
                        }else item.consider(other,pass==1);
                        if(pass==0&&item.auditAgreement){
                            item.conflict=true;item.status=Words.suspectAgreement();
                        }
                    }
                }catch(Vision.Problem e){problem=e.getMessage();}
                catch(JSONException e){problem=Words.invalidReviewFormat();}
                if(!problem.isEmpty())for(String id:ids)tasks.get(id).status=Words.skipped3()+problem;
            }
        }
        for(Review.Item t:tasks.values()){
            group.reviews.put(t.json());
            group.checks+="\n№ "+t.id+Words.risk()+t.risk+"/100"+(t.why.isEmpty()?"":" · "+t.why)
                +(t.method.isEmpty()?"":" · "+t.method)+(t.status.isEmpty()?"":" · "+t.status);
        }
        return Review.display(tasks.values(),c.format());
    }

    private double reserve(Config c,Plan.Target t,String prompt,int images) throws Exception {
        String rates=c.tariff(t.provider,t.model);
        if(rates.isEmpty())throw new Vision.Problem(Words.setARateForTheLimit()+t.label());
        double[] price=Usage.rates(rates);
        long tokens=256L+instruction(t,c,prompt,true).getBytes("UTF-8").length+images*(t.model.startsWith("gpt-4o-mini")?40000L:4096L);
        return (tokens*Math.max(price[0],price[2])+c.outputReserve(t)*price[1])/1000000;
    }
    String query(Prepared p, History.Attempt group, Config c, Consumer<String> preview) throws Exception {
        Plan plan = new Plan(c,p.text,p.columns,group.subject,group.courseId);
        if(!p.text.trim().isEmpty()) group.category=p.columns?"charts":Plan.classify(p.text);
        if(c.smart())return smartQuery(p,group,c,preview,plan);
        if(!c.chat()&&!c.study()&&!p.feedback.isEmpty()) {
            Plan.Target primary=new Plan.Target(c.provider(),c.model(),c.url());
            if(c.available(primary.provider,primary.model)
                    &&Feedback.preferMain(p.feedback,primary.label(),plan.targets.get(0).label(),group.category)) {
                primary.validate(c);
                plan.targets.set(0,primary);
                plan.reason+=Words.primaryModelByRatings();
            }
        }
        group.route = plan.reason;
        group.model = plan.targets.size()>1 ? Words.comparison() + plan.targets.size() : plan.targets.get(0).label();
        String prompt = p.prompt(c)+(c.audit()?Review.rule():"");
        boolean multi = plan.targets.size()>1;
        if (multi && !c.sections() && c.format()!=1) prompt += Words.startWithAShortAnswerOn();
        final String request = prompt;
        checkBudget(c,plan.targets,request,p.images.size());
        List<Future<Result>> work = new ArrayList<>();
        for (Plan.Target t : plan.targets) {
            work.add(pool.submit(() -> call(t,group,c,p.images,request,Words.response(),
                text -> {if(!c.audit())preview.accept(multi ? t.model + "\n" + text : text);})));
        }
        List<String> votes = new ArrayList<>();
        List<Result> all = new ArrayList<>();
        for (Future<Result> future : work) {
            Result r = future.get();
            all.add(r);
            record(group,r);
            if (r.run.error.isEmpty()) votes.add(r.run.answer);
        }
        String reviewed=c.audit()&&!votes.isEmpty()?review(p,group,c,preview,plan,all):null;
        int agreement = Plan.agreement(votes);
        boolean split = agreement < votes.size();
        Plan.Target extra = null;
        String purpose = "";
        if ((split || (c.enabled("alwaysJudge") && !votes.isEmpty())) && plan.judge!=null) {
            extra = plan.judge;
            purpose = Words.recheck();
            prompt += Words.solveAgainIndependentlyVerifyDisputedPoints();
        } else if (plan.clarification!=null && !votes.isEmpty() && (plan.unclear ||
                votes.get(0).toLowerCase(Locale.ROOT).matches("(?s).*(not visible|insufficient data|not enough information|ambiguous|cannot determine|не видно|недостаточно данных|неоднознач|не хватает|невозможно определить).*"))) {
            extra=plan.clarification;
            purpose=Words.checkProblem();
            prompt+=Words.checkIfTheEntireProblemIs();
        } else if (votes.isEmpty() && all.stream().allMatch(r -> r.transientError) && plan.fallback!=null
                && plan.targets.stream().noneMatch(t -> t.encode().equals(plan.fallback.encode()))) {
            extra = plan.fallback;
            purpose = Words.fallback();
        }
        String warning = "";
        if (extra != null) {
            try {
                checkBudget(c,Collections.singletonList(extra),prompt,p.images.size());
                Result result = call(extra,group,c,p.images,prompt,purpose,preview);
                all.add(result);
                record(group,result);
            } catch (Vision.Problem ex) { warning = "\n" + purpose + " · " + ex.getMessage(); }
        }
        if(group.checks.contains(Words.option())) {
            String expected=group.checks.substring(group.checks.lastIndexOf(' ')).toLowerCase(Locale.ROOT);
            for(Result r:all) if(r.run.error.isEmpty()) {
                String actual=Plan.vote(r.run.answer);
                if(actual.matches("[1-9а-яa-z]") && !actual.equals(expected))
                    group.checks+="\n"+r.target.model+Words.differsFromOcrCalculationCheckThe();
            }
        }
        if(split) group.checks+=Words.answersDifferReviewTheOptions();
        for(Result r:all) if(r.run.error.isEmpty()) {
            if(c.format()!=1 && !group.sources.isEmpty())
                group.checks+="\n"+r.target.model+" · "+Feedback.sources(group.sources,r.run.answer);
            if(r.run.answer.toLowerCase(Locale.ROOT).matches("(?s).*(not visible|insufficient data|not enough information|ambiguous|cannot determine|не видно|недостаточно данных|неоднознач|не хватает|невозможно определить|противореч).*"))
                group.checks+="\n"+r.target.model+Words.checkTheProblemAndMaterialsFor();
        }
        group.checks=group.checks.trim();
        StringBuilder report = new StringBuilder();
        StringBuilder answers=new StringBuilder(), explanations=new StringBuilder();
        if (multi && votes.size() < 2) {
            report.append(Words.tooFewAnswersToCompare()).append(votes.size()).append(Words.of()).append(plan.targets.size()).append('\n');
        } else if (multi) {
            report.append(Words.agreement()).append(agreement).append(Words.of()).append(plan.targets.size());
            if (votes.size()<plan.targets.size()) report.append(Words.responded()).append(votes.size());
            report.append(Words.agreementDoesNotGuaranteeCorrectness());
        }
        long input = 0, output = 0;
        boolean haveInput = false, haveOutput = false, success = false, completeCost = true, billed = true;
        double total = 0;
        for (Result r : all) {
            Usage u = r.run.usage;
            if (u.input >= 0) { input += u.input; haveInput = true; }
            if (u.output >= 0) { output += u.output; haveOutput = true; }
            group.usage.cached += u.cached;
            if (r.cost >= 0) total += r.cost;
            else if (r.run.error.isEmpty() || r.run.status / 100 == 2 || r.run.status == 0) completeCost = false;
            if (u.charge < 0) billed = false;
            if (r.run.error.isEmpty()) success = true;
            if(reviewed!=null)continue;
            if(c.sections() && r.run.error.isEmpty()) {
                // Check each model separately before combining comparison columns.
                String value=all.size()>1?AnswerConsistency.check(r.run.answer,group):r.run.answer;
                AnswerSections parts=new AnswerSections(value);
                String heading=all.size()==1?"":(r.role.equals(Words.response())?"":r.role+" · ")+r.target.label()+"\n";
                if(answers.length()>0) answers.append("\n\n");
                answers.append(heading).append(parts.answers);
                if(!parts.details.isEmpty()){
                    if(explanations.length()>0) explanations.append("\n\n");
                    explanations.append(heading).append(parts.details);
                }
                continue;
            }
            if (all.size() > 1) {
                if (report.length()>0) report.append('\n');
                if (!r.role.equals(Words.response())) report.append(r.role).append(" · ");
                report.append(r.target.label()).append("\n");
            }
            report.append(r.run.error.isEmpty() ? r.run.answer : r.run.error).append('\n');
        }
        group.usage.input = haveInput ? input : -1;
        group.usage.output = haveOutput ? output : -1;
        if (completeCost && (success || total>0)) group.cost = total;
        if (billed) group.usage.charge = total;
        if (!warning.isEmpty()) report.append(warning);
        if (!success) {
            if (all.size()==1) group.answer = all.get(0).run.answer;
            throw new Vision.Problem(report.toString().trim());
        }
        if(reviewed!=null)return reviewed;
        if(answers.length()>0) {
            if(report.length()>0) explanations.append("\n\n").append(report.toString().trim());
            return Words.answers2()+answers+(explanations.length()==0?"":Words.explanations()+explanations.toString().trim());
        }
        return report.toString().trim();
    }
}
