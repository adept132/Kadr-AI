// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import java.util.regex.Pattern;

/** Number-only Russian single-choice questions in balanced mode. */
final class RussianChoice {
    private static final Pattern CYRILLIC=Pattern.compile("(?iu)[а-яё]{3,}");
    private static final Pattern LABEL=Pattern.compile("(?m)^[ \\t]*([1-4Зз])[ \\t]*\\)[ \\t]+(?=\\S)");
    private static final Pattern NUMBER=Pattern.compile("(?m)^[ \\t]*(\\d{1,6}|[Зз])[ \\t]*\\.[ \\t]+(?=\\S)");
    private static final Pattern HEADER=Pattern.compile("(?iu)^[а-яё /|.-]{2,65}\\s(?:вуз|(?:старшая )?школа|университет|общие знания)$");
    private static final Pattern NEGATIVE=Pattern.compile("(?iu)\\b(?:не|кроме|исключая|наименее|неверн\\p{L}*|ошибочн\\p{L}*)\\b");
    private static final Pattern NUANCE=Pattern.compile("(?iu)наиболее|в первую очередь|главн\\p{L}* причин|характерн|согласно|классификац|отличи|основн\\p{L}* признак|прежде всего|точнее всего|впервые|только|исключительно|наименован");
    private static final Pattern SPECIAL=Pattern.compile("(?iu)юриспруденц|правоотношен|эластичност|макроэконом|менеджмент|педагогик|социолог|философ|психолог|маркетинг|методолог|экономическ\\p{L}* теори");
    private static final Pattern MULTI=Pattern.compile("(?iu)выберите (?:все|два|несколько)|отметьте (?:все|два|несколько)|несколько (?:вариантов|ответов)|множественный выбор");

    // Some OCR engines read a narrow column of labels before all four answers.
    // Rejoin only a whole four-line run ending at the next question or page end.
    private static final Pattern COLUMN=Pattern.compile(
        "(?m)^1\\)\\h*\\R2\\)\\h*\\R[3Зз]\\)\\h*\\R4\\)\\h*\\R"
        +"((?!\\d+[.)])\\S[^\\r\\n]*)\\R((?!\\d+[.)])\\S[^\\r\\n]*)\\R"
        +"((?!\\d+[.)])\\S[^\\r\\n]*)\\R((?!\\d+[.)])\\S[^\\r\\n]*)(?=\\s*\\z|\\R\\d{1,6}\\.\\h+)");
    // A right-to-left OCR traversal may emit the answer before its label.
    // Require a numbered final question with four unambiguous pairs, including
    // at least two inverted pairs. Never fill a lone empty final option.
    static String repairTail(String text){
        if(text.length()>24000||!text.trim().endsWith("4)")||!CYRILLIC.matcher(text).find())return text;
        String[] lines=text.trim().split("\\r?\\n");
        int pos=lines.length,reversed=0;
        String[] options=new String[4];
        for(int n=4;n>=1;n--){
            if(pos<1)return text;
            String line=lines[--pos].trim();
            if(line.equals(n+")")&&pos>0){
                String option=lines[--pos].trim();
                if(!option.matches("[\\p{L}][^()]{0,88}"))return text;
                options[n-1]=option;reversed++;
            }else if(line.startsWith(n+") ")&&line.length()>3)options[n-1]=line.substring(3).trim();
            else return text;
        }
        if(pos<2||reversed<2||!lines[pos-1].trim().matches("\\d{1,6}\\.\\s+.{12,}"))return text;
        StringBuilder out=new StringBuilder();
        for(int i=0;i<pos;i++)out.append(lines[i]).append('\n');
        if(!Review.numberedChoices(out.toString()))return text;
        for(int n=1;n<=4;n++)out.append(n).append(") ").append(options[n-1]).append('\n');
        return out.toString();
    }
    static String normalize(String text){
        if(text.length()>24000||!CYRILLIC.matcher(text).find())return text;
        String columns=COLUMN.matcher(repairTail(text)).replaceAll("1) $1\n2) $2\n3) $3\n4) $4");
        String labels=LABEL.matcher(columns).replaceAll("$1) ").replaceAll("(?m)^[Зз]\\) ","3) ");
        // Only interpret a letter as an OCR digit on a page with an ordered 1..4 run.
        if(!Review.numberedChoices(labels))return text;
        return NUMBER.matcher(labels).replaceAll("$1. ").replaceAll("(?m)^[Зз]\\. ","3. ");
    }
    static boolean header(String line){return HEADER.matcher(line).matches();}
    static boolean test(String normalized){
        return CYRILLIC.matcher(normalized).find()&&Review.numberedChoices(normalized)
            &&!MULTI.matcher(normalized).find()&&!Pattern.compile("(?m)^\\s*[5-9]\\)\\s+").matcher(normalized).find();
    }
    static void detectMissing(Map<String,Review.Item> tasks,String text)throws org.json.JSONException{
        if(tasks.isEmpty()||!test(text))return;
        Set<String> ids=new LinkedHashSet<>();
        java.util.regex.Matcher m=NUMBER.matcher(text);
        while(m.find())if(!ids.add(m.group(1))||ids.size()>100)return;
        if(ids.size()<=tasks.size()||!ids.containsAll(tasks.keySet()))return;
        Map<String,String> blocks=Risk.blocks(text,ids);
        Map<String,Review.Item> ordered=new LinkedHashMap<>();
        for(String id:ids){
            Review.Item t=tasks.get(id);
            if(t==null){
                if(!Risk.standalone(blocks.get(id),true))continue;
                t=new Review.Item(new org.json.JSONObject().put("id",id)
                    .put("answer",Words.noAnswer2()).put("complete",false).put("confidence",0));
                t.skippedChoice=true;
                t.add(60,Words.problemSkipped());
            }
            ordered.put(id,t);
        }
        if(ordered.size()>tasks.size()){tasks.clear();tasks.putAll(ordered);}
    }
    static String prompt(){
        return "\nРеши каждое задание отдельно. Проверь отрицания, эпоху и страну. Сверь смысл с печатной цифрой. Только JSON {\"tasks\":[[\"1\",\"3\",96,true]]}: номер, цифра ответа, уверенность 0–100, полнота. При сомнении добавь пятой ячейкой цифру ближайшего конкурента. Для обрезанного условия укажи пропуск вместо цифры и false. Не угадывай недостающий текст.";
    }
    static boolean strongCheck(Review.Item item){
        return item.russianChoice&&item.complete&&!item.bad&&!item.verified
            &&item.confidence>=0&&item.confidence<85&&item.alt.matches("[1-4]")
            &&item.original.matches("[1-4]");
    }
    static void resolve(Review.Item t,Review.Item reader,String block){
        // One independent reader may confirm the primary's own second choice,
        // but cannot introduce a third answer or overrule a local calculation.
        if(!strongCheck(t)||!valid(reader)||!t.id.equals(reader.id)){
            t.conflict=true;t.status=Words.noReliableReview();return;
        }
        t.readerConfidence=reader.confidence;t.readerStrong=reliable(reader);t.readerAlt=reader.alt;
        int match=quoted(block,reader);
        t.readerGrounded=match>0&&String.valueOf(match).equals(reader.answer);
        if(match>0&&!t.readerGrounded){
            t.conflict=true;t.status=Words.optionTextDoesNotMatchLabel();return;
        }
        if(!t.original.equals(reader.answer))t.second=reader.answer;
        if(t.readerStrong&&t.original.equals(reader.answer)&&!t.mismatchedLabel){
            t.conflict=false;t.status=Words.independentlyConfirmed();return;
        }
        if(t.readerStrong&&t.readerGrounded&&reader.confidence>=95&&reader.answer.equals(t.alt)
                &&!t.verified&&!t.bad){
            t.answer=reader.answer;t.detail=reader.detail;t.conflict=false;
            t.status=Words.changedAfterReview();return;
        }
        t.conflict=true;t.status=Words.noClearAdvantageOriginalAnswerKept();
    }
    private static boolean near(String block){
        if(block==null)return false;
        String[] parts=block.trim().toLowerCase(Locale.ROOT).split("(?m)^[1-4]\\)\\s+",-1);
        if(parts.length!=5)return false;
        for(int i=1;i<=4;i++)for(int j=i+1;j<=4;j++){
            String a=parts[i].trim(),b=parts[j].trim();
            if(Math.min(a.length(),b.length())>=8&&a.regionMatches(0,b,0,8))return true;
        }
        return false;
    }
    static void rank(Review.Item t,int level,String question,String block){
        if(!t.complete||t.verified&&!t.bad)return;
        t.russianChoice=true;
        boolean advanced=level>=4||SPECIAL.matcher(question).find();
        boolean exception=NEGATIVE.matcher(question).find();
        boolean close=near(block)||NUANCE.matcher(question).find();
        boolean uncertain=t.ambiguous||!t.alt.isEmpty()||t.confidence<90||t.confidence>100;
        boolean invalid=!t.answer.matches("[1-4]");
        int score=(advanced?32:0)+(exception?32:0)+(close?18:0)
            +(uncertain?35:t.confidence<96?14:0)+(invalid||t.mismatchedLabel?70:0);
        t.contentRisk=Math.min(100,score);
        if(advanced)t.add(32,Words.advancedCourse());
        if(exception)t.add(32,Words.negationOrException());
        if(close)t.add(18,Words.comparingCloseOptions());
        if(invalid)t.add(70,Words.checkNumbering());
        if((uncertain||score>=30)&&t.risk<30)t.add(35,Words.higherRiskFromContentAndConfidence());
        // High reported confidence cannot veto a concrete content warning.
        t.russianReview=t.bad||invalid||t.mismatchedLabel||uncertain||exception||t.risk>=65
            ||advanced&&(close||t.confidence<96)||t.confidence<95&&close;
        if(t.russianReview)t.probability=Math.max(t.probability,score>=60?.35:.20);
    }
    static boolean rotate(Review.Item item,String block){
        return item.russianReview&&!item.bad&&item.answer.matches("[1-4]")&&Review.rotateSchool(block)!=null;
    }
    // Both readers solve blind. Never put earlier predictions in a review prompt.
    static String reviewPrompt(boolean judge,boolean rotated){
        String task=judge
            ?"Реши с нуля. Сравни все варианты с точным определением или фактом. Проверь ближайшее возражение, отрицания, эпоху и страну."
            :"Выведи ответ до сравнения с вариантами. Исключи близкие варианты по отличительному признаку. Не пропусти отрицание.";
        return "\n"+task+(rotated?" Используй только показанный здесь порядок.":"")
            +" Сверь цифру с текстом. Только JSON {\"tasks\":[[\"1\",\"цитата\",\"3\",95,true]]}."
            +" Для каждого номера: номер, короткая точная отличительная цитата из варианта, его цифра, уверенность 0–100, полнота."
            +" При сомнении добавь шестым полем цифру ближайшего конкурента. При отсутствии части условия поставь false.";
    }
    static boolean valid(Review.Item r){
        return r!=null&&r.complete&&!r.bad&&r.answer.matches("[1-4]")&&r.confidence>=0&&r.confidence<=100;
    }
    static boolean reliable(Review.Item reader){
        return valid(reader)&&!reader.ambiguous&&reader.alt.isEmpty()&&reader.confidence>=85;
    }
    static boolean arbitrate(Review.Item item){
        if(item.bad||item.mismatchedLabel||item.recheck)return true;
        // Do not buy a verdict when neither vote can satisfy the replacement rule.
        return (item.readerStrong||item.readerGrounded&&item.readerConfidence>=75)
            &&(item.confidence<90||item.second.equals(item.alt)||item.contentRisk>=60);
    }
    // A quote only validates a label, never the factual correctness of the answer.
    static int quoted(String block,Review.Item r){
        if(block==null||r.quote.isEmpty())return 0;
        int match=Review.quotedOption(block,r.quote);
        if(match!=0)return match;
        String[] parts=block.trim().split("(?m)^[1-4]\\)\\s+",-1);
        if(parts.length!=5)return 0;
        String q=Review.normalize(r.quote).toLowerCase(Locale.ROOT);
        if(q.length()<2)return 0;
        for(int i=1;i<=4;i++){
            if(!Review.normalize(parts[i].trim()).toLowerCase(Locale.ROOT).equals(q))continue;
            if(match!=0)return 0;
            match=i;
        }
        return match;
    }
    static void read(Review.Item t,Review.Item r,String block){
        if(!valid(r)||!t.id.equals(r.id)){
            t.conflict=true;t.status=Words.noReliableReview();return;
        }
        int label=quoted(block,r);
        t.readerConfidence=r.confidence;
        if(label>0&&!String.valueOf(label).equals(r.answer)){
            t.conflict=true;t.status=Words.optionTextDoesNotMatchLabel();return;
        }
        t.readerGrounded=label>0;
        t.readerStrong=reliable(r);
        t.readerAlt=r.alt;
        t.consider(r,false);
        if(t.conflict)return;
        boolean sharedAlternative=!t.alt.isEmpty()&&t.alt.equals(r.alt);
        t.auditAgreement=t.mismatchedLabel||sharedAlternative&&t.confidence<85&&r.confidence<85;
        if(t.auditAgreement||!t.readerStrong){
            t.conflict=true;t.status=Words.suspectAgreement();
        }
    }
    static void judge(Review.Item t,Review.Item r,String block){
        t.judged=true;
        if(!valid(r)||!t.id.equals(r.id)){
            t.conflict=true;t.status=Words.noReliableReview();return;
        }
        t.judgeAnswer=r.answer;t.judgeConfidence=r.confidence;
        int quote=quoted(block,r);
        t.judgeGrounded=quote>0&&String.valueOf(quote).equals(r.answer);
        if(quote>0&&!t.judgeGrounded){
            t.conflict=true;t.status=Words.optionTextDoesNotMatchLabel();return;
        }
        if(!reliable(r)){
            t.conflict=true;t.status=Words.noClearAdvantageOriginalAnswerKept();return;
        }
        if(r.answer.equals(t.original)){
            if(t.bad||t.mismatchedLabel){
                t.conflict=true;t.status=Words.suspectAgreement();return;
            }
            t.conflict=false;
            t.status=t.auditAgreement?Words.agreementChecked():Words.originalAfterDispute();
            return;
        }
        if(t.auditAgreement){
            // A lone dissent without corroboration only raises a warning.
            boolean supported=r.answer.equals(t.alt)&&r.answer.equals(t.readerAlt)
                &&t.confidence<85&&t.readerConfidence<85&&t.judgeGrounded&&r.confidence>=97;
            if(!supported){t.conflict=true;t.status=Words.suspectAgreement();return;}
            t.answer=r.answer;t.detail=r.detail;t.status=Words.changedAfterReview();t.conflict=false;
            return;
        }
        boolean supported=t.readerStrong||t.readerGrounded&&t.readerConfidence>=75
            &&t.judgeGrounded&&r.confidence>=95&&t.confidence<95;
        boolean anchored=t.judgeGrounded&&t.readerConfidence>=90
            ||t.readerGrounded&&t.readerStrong&&r.confidence>=97;
        if(!t.second.equals(r.answer)||!supported||r.confidence<90
            ||t.confidence>=95&&!t.mismatchedLabel&&!t.bad&&!anchored){
            t.conflict=true;t.status=Words.noClearAdvantageOriginalAnswerKept();return;
        }
        t.consider(r,true);
    }
}
