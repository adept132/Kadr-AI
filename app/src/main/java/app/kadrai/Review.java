// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import java.util.regex.*;
import org.json.*;

final class Review {
    static final String LUNA="gpt-6-luna", TERRA="gpt-6.1-terra", SOL="gpt-6.2-sol";
    static String rule() { return Words.returnOnlyJsonInTheForm()
        +Words.separateEachProblemKeepPrintedNumbers()
        +Words.answerIsTheShortResultIn()
        +Words.neverLeaveAnswerEmptyForCut()
        +Words.calcIsANumericExpressionWithout(); }
    static String shortRule() { return Words.outputOnlyJsonTasks13()
        +Words.identifyTheConceptBeingTestedWatch(); }
    static String choicePrompt(String prompt,int field,int level){
        String rule=prompt.replace(Config.rules()[1],Words.answerInEnglishUsingTheFormat());
        String hint=level==1?Words.comparePredictionsUnderNormalConditionsChoose()
            :level>=4?Words.useCourseTerminologyAndAssumptionsVerify():"";
        return rule+shortRule()+testGuidance(field)+hint;
    }
    static boolean independentChoice(Item item,String block){
        return item.complete&&!item.bad&&!item.verified&&item.answer.matches("[1-4]")
            &&item.confidence>=0&&item.confidence<90&&rotateSchool(block)!=null;
    }
    static String testGuidance(int field){
        String rule=Words.returnExactlyOneBestLabelOnly();
        String subject=guidance(field);
        return rule+(subject.startsWith(single())?subject.substring(single().length()):subject);
    }
    // A permutation is safe only when options do not cite their neighbours or positions.
    static String rotateSchool(String block){
        if(!Risk.standalone(block)||block.length()>650||EnglishChoice.positionDependent(block))return null;
        if(Pattern.compile("(?iu)выберите все|отметьте все|несколько|нескольк|все верн|все правильн|перечислен|указанн|предложенн|перв[ыа]|втор[оа]|трет[ьи]|четверт|последн|суждени|утверждени|вариант|выше|ниже|об[ае] |верн[ыо] |(?:^|\\s)(?:[IVXА-ГA-D][.),]|(?-i:[IVXА-ГA-D]) |[а-гa-d]\\s+(?:и|или)\\s+[а-гa-d]\\b)|\\b[1-4]\\s*(?:и|или|,)\\s*[1-4]\\b").matcher(block).find())return null;
        String[] parts=block.trim().split("(?m)^[1-4]\\)\\s+",-1);
        if(parts.length!=5)return null;
        StringBuilder out=new StringBuilder(parts[0].trim()).append('\n');
        for(int i=1;i<=4;i++){
            String option=parts[1+(i+1)%4].trim();
            if(option.contains("\n")||!option.matches(".*\\p{L}.*"))return null;
            out.append(i).append(") ").append(option).append('\n');
        }
        return out.toString();
    }
    static String rotateLabel(String label){
        return label.matches("[1-4]")?String.valueOf(1+(Integer.parseInt(label)+1)%4):"";
    }
    static Item restoreLabel(Item result){
        if(result==null||!result.complete)return null;
        String restored=rotateLabel(result.answer);
        if(restored.isEmpty())return null;
        result.answer=restored;
        result.alt=rotateLabel(result.alt);
        return result;
    }
    static boolean numberedChoices(String text){
        java.util.regex.Matcher m=Pattern.compile("(?m)^[ \\t]*([1-4])\\)\\s+\\S").matcher(text);
        int next=1;
        while(m.find()){
            int label=Integer.parseInt(m.group(1));
            next=label==next?next+1:label==1?2:1;
            if(next==5)return true;
        }
        return false;
    }
    static JSONObject unpack(JSONArray row)throws JSONException{
        // Read both the legacy short response and the version with an option quote.
        int shift=row.length()>=5&&row.get(4) instanceof Boolean?1:0;
        int end=4+shift;
        if(row.length()<end||row.length()>end+1||!(row.get(end-1) instanceof Boolean)
            ||!(row.get(end-2) instanceof Number)||row.isNull(0)||row.isNull(1+shift))throw new JSONException("tuple");
        JSONObject j=new JSONObject().put("id",row.get(0)).put("answer",row.get(1+shift))
            .put("confidence",row.get(end-2)).put("complete",row.get(end-1));
        if(shift==1&&!row.isNull(1))j.put("quote",row.get(1));
        if(row.length()>end&&!row.isNull(end))j.put("alternative",row.get(end));
        return j;
    }
    private static String words(String s){
        return normalize(s).toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("^[«“\"]|[»”\".,;:]$","").trim();
    }
    static int quotedOption(String block,String quote){
        if(block==null||quote.length()>140)return 0;
        String q=words(quote);
        if(q.length()<5||!q.matches(".*\\p{L}.*"))return 0;
        String[] parts=block.trim().split("(?m)^[1-4]\\)\\s+",-1);
        if(parts.length!=5)return 0;
        Pattern match=Pattern.compile("(?<![\\p{L}\\d])"+Pattern.quote(q)+"(?![\\p{L}\\d])");
        int found=0;
        for(int i=1;i<parts.length;i++){
            if(!match.matcher(words(parts[i])).find())continue;
            if(found!=0)return 0;
            found=i;
        }
        return found;
    }
    static String completeness() { return Words.checkCompletenessPerItemSetComplete(); }
    private static String single() { return Words.forASingleAnswerQuestionReturn(); }
    static String guidance(int field){
        String single=single();
        if(field==3)return single+Words.forPairedStatementsDetermineEachTruth();
        if(field==6)return single+Words.checkComparisonDirectionDimensionsChargesAnd();
        if(field==8)return single+Words.checkPeriodAndGeographyDistinguishEarly();
        if(field==16)return single+Words.identifyJurisdictionFromTerminologyConsiderThe();
        if(field==17)return single+Words.forPairedStatementsDetermineEachValue();
        if(field==15)return single+Words.distinguishACurveShiftFromMovement();
        if(field==4)return single+Words.checkTheReferenceFrameUnitsSign();
        if(field==19)return single+Words.checkOrdersOfMagnitudeUnitsObserved();
        if(field==24)return single+Words.distinguishCommunicationToolsReachAndChanges();
        if(field==25)return single+Words.reconstructTheNamedAuthorSArgument();
        if(field==26)return single+Words.checkIndependenceSamplingBiasDirectionTest();
        if(field==23)return single+Words.identifyWhetherTheQuestionConcernsA();
        if(field==20)return single+Words.considerTheSpecificTraditionOrEthical();
        if(field==21)return single+Words.distinguishSegmentationTargetingAndPositioningCheck();
        if(field==22)return single+Words.compareSimilarTermsAndProcessStages();
        if(field==13)return single+Words.distinguishNecessaryAndSufficientConditionsCausation();
        if(field==11||field==14||field==17)return single+Words.verifyAttributionNegationScopeAndExceptions();
        if(field==7)return single+Words.checkGeographyDateNegationAndExceptions();
        if(field==12)return single+Words.checkNegationAndQuantifierScopeImplication();
        if(field==18)return single+Words.checkHypothesesNullDistributionSignsAnd();
        if(field==2)return Words.checkOrderRepetitionsAndBoundsIndependently();
        return "";
    }
    static String primary(int field,int level) {
        if(field==18)return SOL;
        if(field==1 && level==3)return LUNA;
        if((field==1||field==3)&&level==5)return StudyRoute.MINI;
        if((field==2||field==3)&&level==3||field==11||field==12||field==14&&level!=5)return TERRA;
        return LUNA;
    }
    static boolean preferLuna(int field,int level,String text){
        return field==12||field==1&&level==3&&Pattern.compile("(?iu)бит|строк|двоич|перестанов|комбинатор|сочетани").matcher(text).find();
    }
    static String checker(String first,int field) {
        if(SOL.equals(first))return LUNA;
        if(TERRA.equals(first))return LUNA;
        if(StudyRoute.NANO.equals(first))return LUNA;
        return LUNA.equals(first)?StudyRoute.MINI:TERRA;
    }
    static String escalate(String first,String second) {
        if(SOL.equals(first))return TERRA;
        if(TERRA.equals(first)||TERRA.equals(second))return SOL;
        return TERRA;
    }
    static String normalize(String s) {
        return s.trim().replace("*","").replace("−","-").replaceAll("\\s+"," ").replaceAll("(?<=\\d),(?=\\d)",".");
    }
    static boolean incomplete(String s) {
        return Pattern.compile("(?iu)insufficient (?:data|information)|not enough (?:data|information)|missing (?:data|figure|information)|cut off|unreadable|не хватает (данных|условия|части)|недостаточно (данных|информации)|не видно|обрезан|нечитаем|не читается|условие неполн|нет условия|отсутствует (рисунок|таблица)|как в (задаче|вопросе) №?\\s*\\d+").matcher(s).find();
    }
    static String fragment(String text,String id,boolean many) {
        if(!many)return text;
        Matcher m=Pattern.compile("(?m)^\\s*"+Pattern.quote(id)+"[.)]\\s+(.+)$").matcher(text);
        if(!m.find())return "";
        String line=m.group(1);
        return m.find()?"":line;
    }
    static String stem(String text,String id,String fallback){
        // Numbered choices often use 1) while questions use 1.
        if(Pattern.compile("(?m)^\\s*\\d+\\)\\s+").matcher(text).find()){
            Matcher q=Pattern.compile("(?m)^\\s*"+Pattern.quote(id)+"\\.\\s+(.+)$").matcher(text);
            if(q.find()){
                String stem=q.group(1);
                if(!q.find())return stem;
            }
        }
        return fallback;
    }
    static final class Item {
        final String id,original;
        String answer,detail,second="",status="",why="";
        int risk,confidence;
        double probability,legacy=-1,v3=-1;
        String quote="";
        boolean mismatchedLabel,englishChoice,readerStrong,russianChoice,russianReview;
        boolean readerGrounded;
        String readerAlt="";
        int contentRisk,readerConfidence,judgeConfidence;
        boolean auditAgreement,judged,judgeGrounded;
        String judgeAnswer="";
        String alt="",method="",secondDetail="";
        boolean ambiguous,recheck,skippedChoice;
        boolean complete,verified,bad,conflict;
        Item(JSONObject j) throws JSONException {
            id=j.optString("id").trim().replaceFirst("^№\\s*","").replaceFirst("[.)]$","");
            if(!id.matches("[0-9]{1,6}([.-][0-9]{1,5}){0,3}[а-яА-Яa-zA-Z]?"))throw new JSONException("id");
            answer=j.isNull("answer")?"":j.optString("answer").trim();
            detail=j.optString("detail").trim();
            if(answer.isEmpty()){answer=Words.answerNotRecognized();add(65,Words.emptyAnswer());}
            if(answer.matches("−\\d+(?:[.,]\\d+)?"))answer="-"+answer.substring(1);
            original=answer;
            if(!j.isNull("quote"))quote=j.optString("quote","").trim();
            String option=j.optString("alternative").trim();
            if(option.matches("(?iu)[1-9a-hа-з]")&&!option.equalsIgnoreCase(answer))alt=option;
            ambiguous=j.optBoolean("ambiguity",false);
            complete=j.optBoolean("complete",false)&&!incomplete(answer)&&!j.isNull("answer")&&!j.optString("answer").trim().isEmpty();
            confidence=j.optInt("confidence",-1);
            if(!complete){add(80,Words.incompleteProblem());status=Words.clarifyTheProblem();}
            if(confidence<85||confidence>100)add(35,Words.lowOrUnknownConfidence());
            if(answer.matches("(?isu).*(possibly|probably|uncertain|ambiguous|возможно|вероятно|не уверен|неоднознач|\\?\\s*$).*"))add(30,Words.uncertainty());
            String calc=j.optString("calc").trim();
            if(!calc.isEmpty() && calc.matches("[0-9.,()√²³+*/×÷−– \\t-]{3,100}")){
                String check=Arithmetic.check(calc+" = ?");
                if(!check.isEmpty() && numeric(answer) && !matches(check,answer)){
                    add(55,Words.calculationError()); bad=true;
                }
            }
        }
        void checkLabel(String block){
            if(!complete||!answer.matches("[1-4]")||quote.isEmpty())return;
            int found=quotedOption(block,quote);
            if(found>0&&!answer.equals(String.valueOf(found))){
                mismatchedLabel=true;
                add(85,Words.optionTextDoesNotMatchLabel());
            }
        }
        void add(int amount,String cause){
            risk=Math.min(100,risk+amount);
            why+=(why.isEmpty()?"":", ")+cause;
        }
        static boolean numeric(String s){return normalize(s).matches("-?[0-9]+(\\.[0-9]+)?");}
        static boolean matches(String check,String s) {
            if(check.contains(Words.option()))return check.endsWith(Words.option()+Plan.vote(s).toUpperCase(Locale.ROOT));
            if(!numeric(s))return false;
            double n=Double.parseDouble(check.substring(check.indexOf(" ≈ ")+3));
            return Math.abs(n-Double.parseDouble(normalize(s)))<=1e-10*Math.max(1,Math.abs(n));
        }
        void assess(String text,int field) {
            if(incomplete(text)||text.trim().endsWith("…")||text.trim().endsWith("..."))add(45,Words.checkImageBoundaries());
            if(field==18&&risk>0)add(15,Words.checkModelSpecification());
            String check=Arithmetic.check(text.replaceFirst("^\\s*\\d+[.)]\\s+",""));
            if(check.isEmpty()&&numeric(answer)){
                String local=LocalMath.solve(text.replaceFirst("^\\s*\\d+[.)]\\s+",""));
                if(numeric(local))check="OCR ≈ "+local;
            }
            if(!check.isEmpty() && (numeric(answer)||check.contains(Words.option()))){
                verified=matches(check,answer);
                if(!verified){bad=true;add(65,Words.ocrCalculationDisagrees());}
                else status=Words.matchesOcrCalculation();
            }
        }
        void balance(String text,int field,int level) {
            if(!complete||verified&&!bad)return;
            boolean specialized=(field==13||field==3)&&level==4;
            boolean exception=Pattern.compile("(?iu)\\b(?:except|least|incorrect|false|not|кроме|исключая|наименее|неверн\\p{L}*|ошибочн\\p{L}*|не\\s+(?:является|относится|входит|соответствует|верно|характерн\\p{L}*))\\b").matcher(text).find();
            if(specialized)add(12,Words.advancedCourse());
            if(exception)add(20,Words.negationOrException());
            if(confidence>=85&&confidence<93)add(18,Words.closeOptions());
            if(confidence>=93&&confidence<97&&specialized)add(8,Words.possibleTerminologyConfusion());
            if((field==13||field==11||field==14||field==17)&&Pattern.compile("(?iu)most likely|best describes|most accurate|наиболее вероятн|лучше всего|в первую очередь|наилучш\\p{L}*|наиболее точн").matcher(text).find())
                add(12,Words.comparingCloseOptions());
        }
        boolean escalateConflict(){
            return conflict&&!second.isEmpty()&&(recheck||!normalize(original).equals(normalize(second)));
        }
        boolean needs(){return risk>=30&&(!verified||!complete||bad);}
        boolean unresolved(){return conflict||!complete||needs()&&(status.startsWith(Words.skipped4())||status.isEmpty());}
        void reconsider(Item other,boolean last){
            // An initial abstention needs two complete, independent readings of the same block.
            if(!recheck||complete)return;
            if(other==null||!id.equals(other.id)||!other.complete||other.bad||!other.answer.matches("[1-4]")||other.confidence<85||other.confidence>100||other.ambiguous||other.risk>=30){
                status=Words.clarifyTheProblem();conflict=false;return;
            }
            if(!last){
                second=other.answer;conflict=true;status=Words.checkingCompleteness();return;
            }
            conflict=false;
            if(second.equals(other.answer)){
                complete=true;answer=other.answer;detail=other.detail;status=Words.completenessConfirmedTwice();
            }else status=Words.clarifyTheProblem();
        }
        void consider(Item other,boolean last) {
            if(recheck&&!complete){reconsider(other,last);return;}
            if(!complete){status=Words.clarifyTheProblem();return;}
            if(other==null||!id.equals(other.id)||!other.complete||other.bad){
                status=Words.noReliableReview(); conflict=true;return;
            }
            if(normalize(original).equals(normalize(other.answer))){
                if(bad){conflict=true;status=Words.modelsAgreeButCalculationDiffers();return;}
                status=Words.independentlyConfirmed();conflict=false;return;
            }
            if(other.verified && bad || last && !second.isEmpty() && normalize(second).equals(normalize(other.answer))&&other.risk<30){
                answer=other.answer;detail=other.detail;status=Words.changedAfterReview();conflict=false;
            }else{
                conflict=true;status=Words.disagreementOriginalAnswerKept();
                if(!last){second=other.answer;secondDetail=other.detail;}
            }
        }
        JSONObject json() throws JSONException {
            return new JSONObject().put("id",id).put("before",original).put("after",answer).put("risk",risk)
                .put("auditAgreement",auditAgreement).put("judged",judged).put("judgeAnswer",judgeAnswer)
                .put("judgeConfidence",judgeConfidence).put("judgeGrounded",judgeGrounded)
                .put("readerGrounded",readerGrounded).put("readerAlt",readerAlt)
                .put("contentRisk",contentRisk).put("readerStrong",readerStrong).put("readerConfidence",readerConfidence)
                .put("labelConflict",mismatchedLabel).put("recheck",recheck).put("complete",complete).put("missingPage",!complete&&TaskFlow.missingPage(answer+" "+detail)).put("confidence",confidence).put("candidate",alt).put("method",method).put("estimate",probability).put("v2",legacy).put("v3",v3).put("why",why).put("status",status).put("alternative",second);
        }
    }
    static Map<String,Item> parse(String text) throws JSONException {
        String clean=text.trim().replaceFirst("^"+(char)96+"{3}(?:json)?\\s*","").replaceFirst("\\s*"+(char)96+"{3}$","");
        JSONArray a=new JSONObject(clean).getJSONArray("tasks");
        Map<String,Item> tasks=new LinkedHashMap<>();
        if(a.length()==0||a.length()>100)throw new JSONException("count");
        for(int i=0;i<a.length();i++){
            try{
                JSONArray row=a.optJSONArray(i);
                Item t=new Item(row==null?a.getJSONObject(i):unpack(row));
                if(tasks.containsKey(t.id)){tasks.get(t.id).add(60,Words.duplicateNumber());continue;}
                tasks.put(t.id,t);
            }catch(JSONException bad){/* Keep independently readable items. */}

        }
        if(tasks.isEmpty())throw new JSONException("empty tasks");
        if(tasks.size()!=a.length())for(Item t:tasks.values())t.add(35,Words.checkNumbering());
        return tasks;
    }
    static void detectMissing(Map<String,Item> tasks,String text)throws JSONException{
        Matcher m=Pattern.compile("(?imu)^\\s*(\\d{1,6}(?:[.-]\\d{1,5}){0,3})[.)]\\s+(?:calculate|solve|find|choose|determine|prove|explain|compare|вычислит|решит|найдит|укажит|определит|сколько|чему рав|докажит|объяснит|сравнит)").matcher(text);
        Set<String> ids=new LinkedHashSet<>();
        while(m.find())ids.add(m.group(1));
        if(ids.size()<2||ids.size()>100||Collections.disjoint(ids,tasks.keySet()))return;
        for(String id:ids)if(!tasks.containsKey(id)){
            Item missing=new Item(new JSONObject().put("id",id).put("answer",Words.noAnswer2()).put("complete",true).put("confidence",0));
            missing.add(60,Words.problemSkipped());tasks.put(id,missing);
        }
    }
    static String display(Collection<Item> items,int format) {
        StringBuilder top=new StringBuilder(),bottom=new StringBuilder();
        for(Item t:items){
            String prefix=items.size()==1&&format==1?"":t.id+") ";
            if(top.length()>0)top.append('\n');
            top.append(prefix).append(t.answer);
            if(t.unresolved())top.append(" ⚠");
            if(format!=1&&format!=2&&!t.detail.isEmpty())bottom.append('\n').append(prefix).append(t.detail);
        }
        if(format==1||format==2)return top.toString();
        return Words.answers2()+top+(bottom.length()==0?"":Words.explanations2()+bottom);
    }
}
