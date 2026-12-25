// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import java.util.regex.*;
import org.json.*;

final class TaskFlow {
    static final long WINDOW=45000;
    static final long SERIES_PAUSE=10_000;
    static long remaining(long captured,long now){
        return Math.max(0,SERIES_PAUSE-Math.max(0,now-captured));
    }
    static boolean joins(long captured,long now){
        return now>=captured && remaining(captured,now)>0;
    }
    static long delay(String text){
        return needsMore(text)?WINDOW:SERIES_PAUSE;
    }
    static boolean needsMore(String raw){
        String t=raw.trim();
        if(t.isEmpty()||TaskDetector.interfaceScreen(t)||TaskDetector.listScreen(t))return false;
        String[] lines=t.split("\\R+");
        boolean cut=cut(t);
        if(lines.length>=4&&TaskDetector.layout(t)&&!TaskDetector.marker(lines[lines.length-1])
                &&!lines[lines.length-1].matches("(?iu).*(?:если|для|[+×÷])$"))return false;
        if(cut)return true;
        if(lines.length<2)return t.matches("(?iu)^(?:какие|какой|что|which|what)\\s+.{8,}(?:относят(?:ся)?|входят|включа\\p{L}+|из перечисленных|of the following)\\s+[^.?!:]{2,}");
        if(lines.length==2&&lines[0].matches("(?iu).*[?:]$")
                &&lines[0].matches("(?iu).*(?:выбер\\p{L}*|укажи\\p{L}*|отметь\\p{L}*|choose|select|pick)\\b.*")
                &&lines[1].trim().length()<45&&!lines[1].matches(".*[?=:].*"))return true;
        int marks=0;
        for(int i=1;i<lines.length;i++)if(TaskDetector.marker(lines[i]))marks++;
        if(marks==1&&(lines.length==2||lines.length==3&&lines[1].trim().endsWith("?")&&TaskDetector.marker(lines[2]))&&lines[0].length()>=8&&!TaskDetector.marker(lines[0]))return true;
        return marks>1&&lines[lines.length-1].matches("(?iu)^(?:[оoп©]\\h*)?[1-9a-fа-еьсg][.)]?$");
    }
    static boolean optionTail(String text){
        String t=text.trim();
        return !TaskDetector.interfaceScreen(t)&&!TaskDetector.listScreen(t)
                &&t.matches("(?isu)^(?:(?:[□☐○◯©оoпб]|[сcб]\\]|\\[\\d)\\h*)?[2-9b-fб-еьсз][.)]\\h*\\S.*");
    }
    static boolean continuation(String first,String next){return continuation(first,next,0);}
    static boolean continuation(String first,String next,int controls){
        String a=first.trim(),b=next.trim();
        if(a.isEmpty()||b.isEmpty()||a.equals(b)||TaskDetector.interfaceScreen(b)
                ||TaskDetector.listScreen(b)||TaskDetector.interfaceScreen(a)||TaskDetector.listScreen(a))return false;
        String head=b.split("\\R",2)[0].trim();
        if(head.matches("(?iu)^(?:продолжение|continued|continuation|варианты ответа|answer options)\\b.*"))
            return needsMore(a)||TaskDetector.likely(a);
        if(needsMore(a)&&controls>=2&&head.matches("(?iu)^.{0,4}[2-6бвгдb-dьсз][.)]\\s+.*")
                &&b.split("\\R+").length>=2)return true;
        // A column of radio controls can be merged into one OCR token.
        if(controls>=3&&needsMore(a)&&TaskDetector.stem(a)
                &&head.matches("(?iu)[оo0○◯□☐]{3,8}")&&head.length()==controls
                &&b.split("\\R+").length==controls+1)return true;
        if(TaskDetector.optionsPage(b)){
            if(!TaskDetector.likely(a)&&!needsMore(a)&&!TaskDetector.stem(a))return false;
            if(!needsMore(a)&&TaskDetector.choices(a)&&head.matches("(?iu)^(?:[оoп□☐○◯]\\s*)?[аa1][.)].*"))return false;
            return true;
        }
        if(needsMore(a)&&a.matches("(?isu).*\\b(?:если|где|if|where)$")
                &&head.matches("(?iu)^[\\p{L}\\d].*\\d.*")&&!TaskDetector.startsInstruction(b)
                &&!b.contains("?")&&related(a,b))return true;
        if(TaskDetector.stem(b)||TaskDetector.startsInstruction(b)||b.contains("?")&&!needsMore(a))return false;
        // Never attach a titled checklist just because it has several controls.
        // An unlabelled continuation has one control per row, no extra heading,
        // and follows an unfinished prompt or a short, colon-led answer list.
        String[] prior=a.split("\\R+");
        if(controls>=2&&controls==b.split("\\R+").length&&!TaskDetector.marker(head)
                &&!TaskDetector.likely(b)&&(needsMore(a)||prior.length<=3&&prior[0].endsWith(":"))
                &&(TaskDetector.choices(a)||TaskDetector.stem(a)))return true;
        if(!needsMore(a))return false;
        if(related(a,b))return true;
        return TaskDetector.marker(head)||b.split("\\R+").length>=3&&a.endsWith(":")&&TaskDetector.choices(b);
    }
    static final String ALL="*";
    private static final Pattern NUMBER=Pattern.compile("(?imu)^\\s*(?:question|task|problem|exercise|задание|вопрос|задача|упражнение|№)\\s*№?\\s*(\\d+(?:[.-]\\d+)*)\\b");
    private static final Pattern OPTION=Pattern.compile("(?imu)^\\s*([1-9а-еa-f])[.)]\\s+\\S");
    static final Pattern LINE=Pattern.compile("(?imu)^[ \\t*#]*(?:№\\s*)?(\\d{1,6}(?:[.-]\\d{1,5}){0,3}[а-яa-z]?)[.)：:]\\s+(.+)$");
    static String clean(String text){return text.trim().toLowerCase(Locale.ROOT).replace('ё','е');}
    static boolean cut(String raw){return !cutReason(raw).isEmpty();}
    private static final Pattern END_WORD=Pattern.compile(
        "(?<!\\p{L})(?:if|where|given that|according to|such that|because|equal to|is equal to|provided that|based on|если|где|при условии|согласно|потому что|так как|из следующих|на основании|или|для|из|что|котор(?:ый|ая|ое|ые|ом|ых|ую|ого|ой|ым)|равен|равн(?:ая|ы|а|ое|ый|о|ую)|составля(?:ет|ют)|со словами|с помощью|согласно условию|при помощи|исходя из|в зависимости от|в соответствии с|с учетом|при значении|под действием|известно, что,?|продолжение следует)$");
    private static final Pattern LAST_PROMPT=Pattern.compile(
        "(?<!\\p{L})(?:решите|вычислите|найдите|определите|выберите|укажите|рассчитайте|перечислите|запишите|докажите|выразите|сравните|назовите|дано|сколько|почему|какую|какое|какой|какая|чему|find|calculate|solve|determine|explain|simplify|evaluate|compute|prove)$");
    private static final Pattern SELECTION=Pattern.compile(
        "(?:из (?:перечисленн(?:ых|ого)|приведенн(?:ых|ого)|предложенн(?:ых|ого)|следующ(?:их|его)|вариантов)|выберите (?:один|верный|правильный) (?:ответ|вариант)|варианты (?:ответа|ответов)|(?:correct|best) (?:option|answer))");
    private static final Pattern SINGLE_OPTION=Pattern.compile(
        "(?m)^[ \\t]*[□☐○◯]?[ \\t]*[1-9а-еa-f][ \\t]*[.)][ \\t]*\\S");
    private static final Pattern DANGLING=Pattern.compile(
        "(?:\\d|[a-zа-я)]|[²³?\\]])\\s*[+×÷*/−–—-]$");
    private static final Pattern SCALAR=Pattern.compile(
        "(?:длин\\p{L}*|высот\\p{L}*|скорост\\p{L}*|масс\\p{L}*|расстояни\\p{L}*|ширин\\p{L}*|основани\\p{L}*|площад\\p{L}*|радиус\\p{L}*|сопротивлени\\p{L}*|температур\\p{L}*|прошел|проехал\\p{L}*|пролетел\\p{L}*|получил\\p{L}*|потратил\\p{L}*|купил\\p{L}*)$");
    static String cutReason(String raw){
        String t=clean(raw).replace('\u00a0',' ').replaceAll("\\n+","\n");
        if(t.isEmpty()||TaskDetector.interfaceScreen(t))return "";
        if(t.matches("(?s).*(?:продолжение следует|продолжение (?:на|см\\.) следующ\\S*\\s+\\S+|далее на следующей странице|continued on(?: the)? next page|continued on|to be continued)[.!]?$"))
            return Words.continuationIndicated();
        if(t.matches("(?s).*(?:^|\\n)\\s*[□☐○◯]?\\s*[1-9а-еa-fь][.)}]\\s*$")
                &&(SINGLE_OPTION.matcher(t).find()||t.matches("(?s).*(?:выбер|вариант|из перечисл|\\?|:).*"))){
            String repaired=RussianChoice.repairTail(t);
            if(repaired.equals(t))return Words.lastOptionIsEmpty();
            t=repaired.trim();
        }
        boolean choices=TaskDetector.choices(t);
        // A lone ASCII dash after a complete bracketed expression is also a
        // common misreading of '='. Leave ambiguous complete expressions alone.
        if(DANGLING.matcher(t).find()&&!t.matches("(?s).*\\)\\s*-$")&&!t.endsWith("++"))
            return Words.expressionEndsWithAnOperator();
        boolean task=TaskDetector.instruction(t)||SELECTION.matcher(t).find()||NUMBER.matcher(t).find()
                ||t.startsWith("given ")||t.startsWith("given:")||t.startsWith("известно, что ")||t.startsWith("дано:");
        if(END_WORD.matcher(t).find()&&(!choices||t.endsWith(" для")||t.endsWith(" if")||t.endsWith(" если")))
            return Words.lastSentenceCutOff();
        String flat=t.replaceAll("\\s+"," ");
        if(task&&raw.trim().matches("(?s).*\\s(?:в|на|из|под|от|по|над|через|между|перед|после|при|без|среди)$"))
            return Words.sentenceEndsWithAPreposition();
        if(task&&flat.matches(".*(?:если |при |, |известно |даны |даны: ).+ (?:и|либо|так и|а также|но)$"))
            return Words.incompleteListOfConditions();
        if(choices)return "";
        if(flat.matches(".*(?:решите|решить) (?:уравнение|неравенство) [^=<>≤≥?:.]{1,70}"))
            return Words.otherSideOfTheEquationMissing();
        if(task&&flat.matches(".*(?:при каком|при каких|для какого|для каких) (?:знач\\p{L}*|параметр\\p{L}*|услови\\p{L}*) [a-zа-я]$"))
            return Words.cutOffAfterParameterName();
        // Broken final formula, even when OCR lost the operator or read × as х.
        if(task&&flat.matches(".*(?:пример|вычислите|посчитайте|вычисли|сколько будет).*\\d\\s+[хx]$"))
            return Words.missingNumberAfterMultiplicationSign();
        if(task&&flat.matches(".*(?:\\(|\\[)\\s*[\\d.,a-zа-я²³+*/×−–^ -]{1,40}$")
                &&flat.substring(Math.max(flat.lastIndexOf('('),flat.lastIndexOf('['))).matches(".*\\d.*"))
            return Words.unfinishedBracketedExpression();
        if(t.endsWith(":")&&TaskDetector.quizStem(t))return Words.answerOptionsMissing();
        if(t.endsWith(":")&&(task||t.matches("(?s).*(?:следующ|пропуск|ниже|дано|включает|задани|вариант)[^\\n]{0,80}:$")))
            return Words.missingTextAfterColon();
        if(task&&flat.matches(".* при услов[\\p{L}\\d•·]{1,3}$"))
            return Words.restOfTheProblemMissing();
        if(LAST_PROMPT.matcher(t).find())return Words.restOfTheQuestionMissing();
        if(SELECTION.matcher(t).find()&&!t.matches("(?s).*[а-еa-f1-9]\\)\\s*\\S.*"))
            return Words.answerOptionsMissing();
        if(SINGLE_OPTION.matcher(t).find()&&t.matches("(?s).*(?:выбер|укажи|отметь|вариант|из перечисл|какой из|который из|ответ[.:]|which of|choose|select).*"))
            return Words.onlyOneOptionVisible();
        if(t.matches("(?s).*(?:^|\\n)\\s*(?:question|task|problem|exercise|задание|вопрос|задача|упражнение|№)\\s*№?\\s*\\d+(?:[.-]\\d+)*[.:]?"))
            return Words.onlyTheProblemNumberIsVisible();
        if(task&&t.matches("(?s).*(?:относится|относятся|принадлежит|принадлежат|входит|входят|состоит|увеличил\\p{L}*|уменьшил\\p{L}*|изменил\\p{L}*) (?:к|в|на|в состав)$"))
            return Words.sentenceEndsWithAPreposition();
        if((flat.contains("если ")||flat.contains(" при ")||flat.contains(" за "))&&task&&SCALAR.matcher(flat).find())
            return Words.quantityHasNoVisibleValue();
        if(t.endsWith(",")&&!t.contains("?")&&t.matches("(?s)^(?:задача|задание|упражнение|№).*\\d.*"))
            return Words.problemCutOffAfterComma();
        if(flat.matches(".*(?:найдите|вычислите|определите|решите|упростите|раскройте|сократите|разложите) (?:сумму ряда|значение выражения|корни уравнения|значение функции|производную функции|пример|систему(?: уравнений)?|уравнение|неравенство|выражение|скобки|дробь|интеграл|предел)$"))
            return Words.expressionMissing();
        return "";
    }
    // Solvability and missing pixels are independent. A model can legitimately
    // abstain on a complete page. Only evidence of a missing part starts a wait.
    private static final String PAGE_PART="(?:услови|задани|текст|вопрос|вариант|таблиц|рисун|схем|график|диаграмм|продолжени|страниц|фрагмент)\\p{L}*";
    private static final String ABSENT="(?:не видно|не видны|не видна|не виден|отсутству(?:ет|ют)|не приложен[аоы]?|не попал[аои]? в кадр)";
    private static final Pattern MISSING_PAGE=Pattern.compile(
        "(?<!\\p{L})(?:обрезан[аоы]?|оборван[аоы]?|обрывается|не поместил(?:ось|ась|ись)|за пределами кадра)(?!\\p{L})"
        +"|(?:"+ABSENT+"|нет|не хватает) (?:(?:част[ьи]|конец|начала|начало|конца|нижн\\S+|верхн\\S+|прав\\S+|лев\\S+|остальн\\S+|втор\\S+|сам\\S+) ){0,3}"+PAGE_PART
        +"|(?<!\\p{L})(?:условие|задание|вопрос|текст|варианты|таблица|рисунок|схема|график|диаграмма|фрагмент) (?:на (?:снимке|фото|скриншоте) )?(?:"+ABSENT+"|видн\\S* (?:лишь |только )?частично)"
        +"|(?:пришлите|покажите|добавьте|отправьте) (?:следующ\\S* (?:страниц|снимок|скриншот)|продолжение|остальн\\S* вариант|полн\\S* услови|вторую часть|недостающ\\S* (?:часть|фрагмент)|рисунок|варианты|таблицу|фото целиком)"
        +"|(?:продолжение|остальн\\S* вариант\\S*) на следующей странице|(?:image|question|text|statement|options?|choices?|figure|diagram|table|graph) (?:(?:is|are) )?(?:cropped|cut off|truncated|not visible|missing)|(?:missing|cannot see) (?:the )?(?:figure|diagram|table|graph|answer options|answer choices)|(?:please )?(?:send|upload) (?:the )?(?:next page|rest of the (?:question|image))");
    static boolean missingPage(String answer){
        String t=clean(answer).replaceAll("[*_]+","").replaceAll("[\\s\\u00a0]+"," ")
            .replaceAll("(?<!\\p{L})не (?:обрезан[аоы]?|оборван[аоы]?|обрывается)(?!\\p{L})","");
        return MISSING_PAGE.matcher(t.replaceAll("not (?:cropped|cut off|truncated|missing)", "")).find();
    }
    static boolean incomplete(JSONObject row){
        if(missingPage(row.optString("answer")))return true;
        JSONArray reviews=row.optJSONArray("reviews");
        if(reviews!=null)for(int i=0;i<reviews.length();i++){
            JSONObject job=reviews.optJSONObject(i);
            if(job!=null&&!job.optBoolean("complete",true)&&
                (job.optBoolean("missingPage")||missingPage(job.optString("after"))))return true;
        }
        return false;
    }
    static boolean inWindow(long previous,long next){return next>=previous&&next-previous<=WINDOW;}
    static boolean related(String first,String next){
        String a=clean(first),b=clean(next);
        if(b.isEmpty()||b.equals(a)||TaskDetector.interfaceScreen(b)||b.matches("(?s).*(?:notifications|settings|password|verification code|уведомления|настройки|галерея|пароль|контакты|скриншот|сообщения|код подтверждения).*"))return false;
        Matcher x=NUMBER.matcher(a),y=NUMBER.matcher(b);
        if(y.find()){
            String last="";
            while(x.find())last=x.group(1);
            if(!last.isEmpty())return last.equals(y.group(1));
            // OCR can corrupt the heading on only one page. Require both a
            // matching printed number and a substantial shared text fragment.
            String printed=y.group(1);
            int pos=a.indexOf(printed);
            if(pos<0||pos>18)return false;
            String stem=a.substring(pos+printed.length()).replaceAll("[^\\p{L}\\d]","");
            String nextStem=b.substring(y.end()).replaceAll("[^\\p{L}\\d]","");
            return stem.length()>=20&&nextStem.startsWith(stem.substring(0,20));
        }
        if(b.matches("(?s)^(continued|continuation|where |then |answer options|продолжение|далее\\b|где\\b|тогда\\b|при этом\\b|варианты ответа|[+−=×/]).*"))return true;
        String[] lines=a.split("\\n");
        for(int k=Math.max(0,lines.length-3);k<lines.length;k++){
            String line=lines[k].trim();
            if(line.length()>=14&&b.substring(0,Math.min(b.length(),350)).contains(line))return true;
        }
        if(b.matches("(?s)^(?:\\d+[.)]\\s*)?(?:найдите|выберите|вычислите|сколько|како[йея]|определите|решите|что из|чему|задание|вопрос)(?:\\s|[?:]).*")&&TaskDetector.likely(b))
            return a.matches("(?s).*(?:дано|условие|известно|по данным).*")&&!a.contains("?");
        if(b.matches("(?s)^\\d{1,5}[.)]\\s+.*")&&b.contains("?")&&!a.matches("(?s).*(choose|select|option|выберите|вариант).*"))return false;
        if(OPTION.matcher(b).find()&&b.matches("(?s)^[1-9а-еa-f][.)].*"))return true;
        if(b.matches("(?s)^\\d+.*")&&a.matches("(?s).*(?:[,+=×÷*/−]|\\d|если|равно|дано|[:(]|\\.{3}|…)"))return true;
        if(TaskDetector.choices(b)&&b.matches("(?s)^[^\\n]{8,}[?:].*"))return false;
        // An independent question is not evidence of continuation.
        if(TaskDetector.startsInstruction(b))return false;
        if(cut(a)&&b.matches("(?s)^[а-яa-z].*")&&
            a.matches("(?s).*(?:,|(?<!\\p{L})(?:если|где|для|что|так как|и|или|из|на основании|который|которая|которые|в))$")
            &&!b.matches("(?s)^(?:кто|как|что|почему|зачем|чем|где|когда|како\\p{L}*|какие|сколько|чему|what|which|why|who|how)\\s+.*"))
            return true;
        return false;
    }
    static Map<String,String> numbered(String body,Set<String> known){
        Map<String,String> parts=new LinkedHashMap<>();
        Matcher m=LINE.matcher(body);
        String number=null;int pos=0;
        while(m.find()){
            String id=m.group(1);
            if(!known.isEmpty()&&!known.contains(id))continue;
            if(number!=null)parts.put(number,body.substring(pos,m.start()).trim());
            if(parts.containsKey(id))return Collections.emptyMap();
            number=id;pos=m.start(2);
        }
        if(number!=null)parts.put(number,body.substring(pos).trim());
        return parts;
    }
    static Map<String,String> topics(JSONObject row){
        Map<String,String> items=new LinkedHashMap<>();
        JSONArray a=row.optJSONArray("reviews");
        if(a!=null)for(int i=0;i<a.length();i++){
            JSONObject r=a.optJSONObject(i);
            if(r!=null&&!r.optString("id").isEmpty())items.put(r.optString("id"),r.optString("after"));
        }
        String answer=row.optString("answer");
        AnswerSections sections=new AnswerSections(answer);
        items.putAll(numbered(sections.answers,items.keySet()));
        if(!sections.details.isEmpty()&&!items.isEmpty()){
            Map<String,String> details=numbered(sections.details,items.keySet());
            boolean separate=details.keySet().equals(items.keySet())&&LINE.matcher(sections.details).lookingAt();
            for(String id:items.keySet())
                items.put(id,items.get(id)+Words.explanations()+(separate?details.get(id):sections.details));
        }
        JSONObject dialogs=row.optJSONObject("dialogs");
        if(dialogs!=null)for(Iterator<String> it=dialogs.keys();it.hasNext();)items.putIfAbsent(it.next(),"");
        items.put(ALL,answer);
        return items;
    }
    static String label(String id){return ALL.equals(id)?Words.entireImage():Words.problem()+id;}
    static JSONArray turns(JSONObject row,String id){
        JSONObject chats=row.optJSONObject("dialogs");
        JSONArray a=chats==null?null:chats.optJSONArray(id);
        return a==null?new JSONArray():a;
    }
    static String prompt(JSONObject row,String id,String message)throws JSONException{
        String answer=topics(row).get(id);
        if(answer==null&&id.matches("\\d{1,6}(?:[.-]\\d{1,5}){0,3}[а-яА-Яa-zA-Z]?"))answer="";
        if(answer==null||message.trim().isEmpty()||message.length()>3000)throw new JSONException("topic");
        StringBuilder b=new StringBuilder(Words.continueTheStudyConversationInEnglish());
        if(!ALL.equals(id))b.append(Words.discussOnlyProblem()).append(id).append(Words.doNotSolveAdjacentProblems());
        b.append(Words.thePreviousAnswerMayBeWrong());
        b.append(Words.originalAnswer()).append(answer,0,Math.min(4000,answer.length()));
        JSONArray turns=turns(row,id);
        String history="";
        for(int j=turns.length()-1;j>=0&&j>=turns.length()-6;j--){
            JSONObject t=turns.getJSONObject(j);
            String turn=Words.student()+t.getString("q")+Words.answer2()+t.getString("a");
            if(history.length()+turn.length()>14000)break;
            history=turn+history;
        }
        return b+history+Words.newStudentQuestion()+message;
    }
    static void append(JSONObject row,String id,JSONObject turn)throws JSONException{
        JSONObject dialogs=row.optJSONObject("dialogs");
        if(dialogs==null)row.put("dialogs",dialogs=new JSONObject());
        JSONArray a=turns(row,id);
        a.put(turn.put("date",System.currentTimeMillis()));
        dialogs.put(id,a);
        while(dialogs.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length>512000){
            String first=null;long time=Long.MAX_VALUE;
            for(Iterator<String> keys=dialogs.keys();keys.hasNext();){
                String key=keys.next();JSONArray thread=dialogs.getJSONArray(key);
                if(thread.length()==0)continue;
                long date=thread.getJSONObject(0).optLong("date");
                if(date<time){time=date;first=key;}
            }
            if(first==null)break;
            dialogs.getJSONArray(first).remove(0);
        }
        for(String k:new String[]{"input","output","cached"})row.put(k,Math.max(0,row.optLong(k))+Math.max(0,turn.optLong(k)));
        double x=row.optDouble("cost",-1),y=turn.optDouble("cost",-1);
        row.put("cost",x<0||y<0?-1:x+y);
        row.put("billed",row.optBoolean("billed")&&turn.optBoolean("billed"));
    }
}
