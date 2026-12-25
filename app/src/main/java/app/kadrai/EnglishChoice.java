// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import java.util.regex.*;

// Evidence from the question is independent of the answer's reported confidence.
final class EnglishChoice {
    private static final Pattern HEADER=Pattern.compile(
        "(?i)^([a-z][a-z &'-]{1,58}?)\\s+[/I|]\\s+(?:general|school|high school|college|professional|university)$");
    private static final Pattern ENGLISH=words("the|which|what|who|how|where|when|why|does|according|of|is|are|would|may|in|to|an");
    private static final Pattern SOURCE=words("according|survey|research|study|studies|reported|theory|author|found that|believe|argues?|evidence suggests");
    private static final Pattern QUALIFIER=words("not|except|least|incorrect|false|unlikely|cannot|never|excluding|unless");
    private static final Pattern COMPARE=words("greater|less|likely|higher|increase|decrease|largest|best|most|primary|primarily|main|first|smallest|greatest|lowest|common");
    private static final Pattern DEPENDENT=words("above|below|passage|excerpt|previous|preceding|the text|this chapter|the author|diagram|figure|chart|table|graph|shown|these results|underlined|following case|this case|illustration");
    private static final Pattern RELATIVE=words("all that apply|select all|choose (?:two|three)|multiple answers|both|neither|either|first|second|third|fourth|last|options?|choices?|statements?|answers?|above|below|[a-d] (?:and|or) [a-d]");
    private static Pattern words(String alternatives){return Pattern.compile("(?i)\\b(?:"+alternatives+")\\b");}

    enum Topic {
        LAW("law|legal|jurisprudence|plaintiff|defendant|contract|liable|liability|court|statute|tort",
            "Apply the controlling rule, then check each required element and exception."),
        HEALTH("anatomy|nutrition|medicine|clinical|aging|ageing|patients?|symptoms?|diagnosis|muscles?|artery|nerve|vitamin|older adults?",
            "Distinguish typical findings from possible ones. Check population, location and direction."),
        SOCIAL("psychology|sociology|philosophy|ethics|moral|politics|religions?|psychological|social|author|theory",
            "Use the named theory or author's position. Distinguish the claim from its converse."),
        ECONOMICS("economics|macroeconomics|microeconomics|accounting|marketing|management|supply|demand|inflation",
            "Check assumptions, time horizon, and which quantity changes first."),
        SCIENCE("physics|science|biology|chemistry|ecology|astronomy|climate|energy|organisms?|species|gravity",
            "Predict the mechanism first. Check cause, effect and direction."),
        OTHER("(?!)","Check the defining condition that distinguishes the two closest options.");
        final Pattern terms;
        final String instruction;
        Topic(String terms,String hint){this.terms=words(terms);instruction=hint;}
        static Topic of(String text){
            for(Topic topic:values())if(topic.terms.matcher(text).find())return topic;
            return OTHER;
        }
    }

    static String heading(String text){
        int end=text.indexOf('\n');
        String line=text.substring(0,end<0?text.length():end).trim();
        Matcher m=HEADER.matcher(line);
        return m.matches()?m.group(1):"";
    }
    static boolean english(String text){
        if(Pattern.compile("[а-яА-ЯёЁ]").matcher(text).find())return false;
        Matcher m=ENGLISH.matcher(text);
        return m.find()&&m.find();
    }
    static String prompt(String text){
        if(!english(text))return "";
        Topic topic=Topic.of(heading(text));
        return "\nSolve each question separately before matching labels. Test the strongest competing choice against the exact wording. "
            +topic.instruction;
    }
    static boolean safeText(String block){
        if(block==null||DEPENDENT.matcher(block).find())return false;
        String[] parts=block.trim().split("(?m)^[1-4]\\)\\s+",-1);
        if(parts.length!=5||parts[0].length()<19)return false;
        Set<String> unique=new HashSet<>();
        for(int i=1;i<=4;i++){
            String value=parts[i].trim().toLowerCase(Locale.ROOT);
            if(!unique.add(value)||value.isEmpty()||value.matches("(?s).*(?:[,:;]|\\band|\\bor)$"))return false;
        }
        return true;
    }
    static boolean positionDependent(String block){
        return RELATIVE.matcher(block).find()||Pattern.compile("(?i)\\b[1-4]\\s*(?:and|or|,)\\s*[1-4]\\b").matcher(block).find();
    }

    static void rank(Review.Item t,String heading,String stem,String block){
        if(!t.complete||t.verified||t.bad||!t.original.matches("[1-4]"))return;
        t.englishChoice=true;
        Topic topic=Topic.of(heading);
        if(topic==Topic.OTHER)topic=Topic.of(stem);
        boolean citation=SOURCE.matcher(stem).find();
        boolean negated=QUALIFIER.matcher(stem).find();
        boolean compare=COMPARE.matcher(stem).find();
        int evidence=(citation?2:0)+(negated?1:0)+(compare?1:0);
        switch(topic){
            case LAW: evidence+=stem.length()>110||negated?2:1;break;
            case HEALTH: evidence++;break;
            case SOCIAL: if(citation||negated||compare)evidence++;break;
            case ECONOMICS: case SCIENCE:
                if(words("if|change|changes|effect|cause|assuming|increase|decrease").matcher(stem).find())evidence++;
                break;
            default:break;
        }
        if(block!=null){
            String[] options=block.trim().split("(?m)^[1-4]\\)\\s+");
            if(options.length==5){
                Set<String> chosen=RiskV3.terms(options[Integer.parseInt(t.original)]);
                for(int i=1;i<=4;i++)if(!String.valueOf(i).equals(t.original)&&chosen.size()>=2
                    &&RiskV3.overlap(chosen,RiskV3.terms(options[i]))>=.5){evidence+=2;break;}
            }
        }
        t.contentRisk=evidence;
        boolean elevated=evidence>=2||!t.alt.isEmpty()||t.ambiguous||t.confidence<95||t.confidence>100;
        if(elevated){
            t.add(Math.max(10,55-t.risk),evidence>=2?Words.riskBasedOnTopicReview():Words.compareOptionsAgain());
            t.probability=Math.max(t.probability,evidence>=3?.24:.17);
        }
    }
    // A disagreement alone is insufficient. Preserve the primary when the
    // independent reader cannot offer a clear candidate for arbitration.
    static boolean strongReader(Review.Item r){
        return r!=null&&r.complete&&!r.bad&&r.answer.matches("[1-4]")&&!r.ambiguous
            &&r.alt.isEmpty()&&r.confidence>=90&&r.confidence<=100&&r.risk<30;
    }
    static int threshold(Review.Item t){
        if(t.mismatchedLabel)return 95;
        // Strong independent textual evidence allows a high-confidence original
        // to be overturned, but never by a tie or a marginally confident reader.
        if(t.contentRisk>=2&&t.readerConfidence>=95&&t.confidence>=94)return Math.max(98,t.confidence+1);
        return Math.max(95,t.confidence+5);
    }
    static boolean arbitrate(Review.Item t){
        return !t.englishChoice||t.recheck||t.bad||t.readerStrong&&threshold(t)<=100;
    }
    static boolean allowReplacement(Review.Item t,Review.Item judge){
        if(!t.englishChoice||t.bad||t.recheck||judge==null||t.original.equals(judge.answer))return true;
        return t.readerStrong&&strongReader(judge)&&judge.answer.equals(t.second)
            &&judge.confidence>=threshold(t);
    }

    // A matching label may be a shared mistake. Re-open only fragile matches,
    // not a local calculation, an abstention, or a malformed reader response.
    static boolean suspect(Review.Item t,Review.Item r){
        if(!t.englishChoice||!t.complete||t.recheck||t.verified||t.bad||r==null||!r.complete
            ||r.bad||!r.id.equals(t.id)||!t.original.equals(r.answer))return false;
        boolean sameDoubt=!t.alt.isEmpty()&&t.alt.equals(r.alt);
        return sameDoubt||t.mismatchedLabel||t.confidence<85
            ||t.contentRisk>=3&&(t.confidence<93||!strongReader(r))
            ||t.contentRisk>=2&&t.ambiguous&&r.ambiguous;
    }

    static String promptForJudge(boolean audit,boolean text,List<String> ids,Map<String,Review.Item> tasks){
        String hint=audit
            ?" Independently derive the answer without looking for consensus. Try to falsify your first choice using the exact qualifier. Verify the answer against each alternative."
            :" Derive the answer first. Contrast these unordered candidate labels per item, checking scope and exceptions. Both may be wrong.";
        if(!audit)for(String id:ids){
            Review.Item t=tasks.get(id);
            String a=t.original,b=t.second;
            if(a.compareTo(b)>0){String temp=a;a=b;b=temp;}
            hint+=" #"+id+" ["+a+","+b+"]";
        }
        if(text)hint+=" For this check use JSON tasks rows [id,short exact unique phrase copied from chosen option,label,confidence,complete].";
        return hint;
    }

    static void judge(Review.Item t,Review.Item r,String block){
        t.judged=true;
        if(r==null||!r.id.equals(t.id)||!r.complete||r.bad||!r.answer.matches("[1-4]")||r.confidence<0||r.confidence>100){
            t.conflict=true;t.status=Words.noReliableReview();return;
        }
        t.judgeAnswer=r.answer;t.judgeConfidence=r.confidence;
        int quote=Review.quotedOption(block,r.quote);
        t.judgeGrounded=quote>0&&String.valueOf(quote).equals(r.answer);
        if(quote>0&&!t.judgeGrounded){
            t.conflict=true;t.status=Words.optionTextDoesNotMatchLabel();return;
        }
        if(t.auditAgreement){
            // A lone dissent flags the result. Do not replace two matching
            // answers on a third model's confidence alone.
            t.conflict=!r.answer.equals(t.original)||!strongReader(r);
            t.status=t.conflict?Words.suspectAgreement():Words.agreementChecked();
            return;
        }
        if(r.answer.equals(t.original)){
            t.conflict=!strongReader(r);
            t.status=t.conflict?Words.noClearAdvantageOriginalAnswerKept():Words.originalAfterDispute();
            return;
        }
        boolean backed=t.judgeGrounded&&t.readerStrong&&t.readerConfidence>=95
            &&r.answer.equals(t.second)&&strongReader(r)&&r.confidence>=93&&r.confidence>=t.confidence+3;
        if(!backed&&!allowReplacement(t,r)){
            t.conflict=true;t.status=Words.noClearAdvantageOriginalAnswerKept();return;
        }
        t.consider(r,true);
    }

    // Keep paid review separate from the local confidence/risk estimate.
    private static final Pattern LETTERS=Pattern.compile("(?im)^\\s*([a-d])[.)]\\s+\\S");
    static boolean test(String text){
        if(!english(text))return false;
        if(Review.numberedChoices(text))return true;
        Matcher m=LETTERS.matcher(text);int next=0;
        while(m.find()){
            int k=Character.toLowerCase(m.group(1).charAt(0))-'a';
            next=k==next?next+1:k==0?1:0;
            if(next==4)return true;
        }
        return false;
    }

    static void detectMissing(Map<String,Review.Item> tasks,String text)throws org.json.JSONException{
        // Only infer a skipped question from a unique, complete OCR block.
        Set<String> ids=new LinkedHashSet<>();
        Matcher m=Pattern.compile("(?m)^\\s*(\\d{1,6})\\.\\s+\\S").matcher(text);
        while(m.find())if(!ids.add(m.group(1))||ids.size()>100)return;
        if(!ids.containsAll(tasks.keySet())||ids.size()==tasks.size())return;
        Map<String,String> blocks=Risk.blocks(text,ids);
        for(String id:ids){
            if(tasks.containsKey(id)||!safeText(blocks.get(id))||!Risk.standalone(blocks.get(id)))continue;
            Review.Item missing=new Review.Item(new org.json.JSONObject().put("id",id)
                .put("answer",Words.noAnswer2()).put("complete",false).put("confidence",0));
            missing.add(60,Words.problemSkipped());
            tasks.put(id,missing);
        }
    }

    static boolean contradiction(Review.Item item,String block){
        if(item.bad||item.mismatchedLabel||item.recheck)return true;
        return invalidLabel(item,block);
    }
    static boolean invalidLabel(Review.Item item,String block){
        if(!safeText(block)||!Risk.standalone(block))return false;
        return item.original.equals(Words.noAnswer2())||item.original.matches("0|[5-9]|[1-9][0-9]+");
    }

    static boolean shouldReview(Review.Item item,String block,boolean forced){
        if(forced||contradiction(item,block))return true;
        if(item.complete&&item.needs()){
            item.status=Words.localReviewOnly();
            item.conflict=item.ambiguous||!item.alt.isEmpty()||item.confidence<85||item.confidence>100;
        }
        return false;
    }
}
