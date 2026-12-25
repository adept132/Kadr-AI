// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.*;

final class AnswerConsistency {
    private static final String NUM="[+-]?\\d{1,18}(?:[.,]\\d{1,12})?";
    private static final Pattern VALUE=Pattern.compile("(?iu)^(?:([a-zа-я])\\s*=\\s*)?("+NUM+")\\s*(%|[а-яa-z]{1,10}[²³]?(?:/[а-яa-z]{1,6})?)?$");
    private static final Pattern CHOICE=Pattern.compile("(?iu)^(?:вариант\\s+|option\\s+)?([а-еa-f])(?:[).:]\\s*.*)?$");
    private static final Pattern FINAL=Pattern.compile("(?iu)(?<![\\p{L}-])(?:окончательный ответ|правильный ответ|ответ|итог|результат|final answer|correct answer|answer|result|total)\\s*(?::|=|—|\\bis\\b)\\s*");
    private static final Pattern OP=Pattern.compile("(?<![\\d.,+*/:=\\-])("+NUM+")\\s*([+*/:\\-])\\s*("+NUM+")\\s*=\\s*("+NUM+")(?!\\d|[.,]\\d|[+*/:\\-])");
    private static final Pattern LITERAL=Pattern.compile(NUM);
    private static final Pattern EXPRESSION=Pattern.compile("^[0-9.,+*/:()\\s\\-]+=");
    private static final Pattern TERMS=Pattern.compile("(?iu);\\s*(?:слагаемые\\b|addends\\b|terms\\b|\\d+\\s*,\\s*\\d+\\s*,)");
    private static String unit(String raw){
        if(raw==null)return "";
        if(raw.matches("секунд[аыу]?|seconds?|sec|с"))return "s";
        if(raw.matches("книг[аиу]?"))return "книг";
        if(raw.matches("рубл(?:ей|я|ь)|₽"))return "руб";
        return raw;
    }
    private static String scalar(String text){
        Matcher terms=TERMS.matcher(text);
        if(terms.find())text=text.substring(0,terms.start());
        return EXPRESSION.matcher(text).replaceFirst("").trim();
    }
    private static String plain(String s){
        return s.replace("\\(","").replace("\\)","").replace("\\[","").replace("\\]","")
            .replace("$","").replace("**","").replace("\u0060","")
            .replace("\\cdot","*").replace("\\times","*").replace("\\div","/")
            .replace('×','*').replace('·','*').replace('÷','/').replace('−','-')
            .replace("\\%","%").replace("\\,"," ").replace('\u00a0',' ').replace('\u202f',' ')
            .replaceAll("\\\\(?:text|mathrm|boxed)\\{([^{}]*)\\}","$1")
            .replaceAll("\\^\\{?2\\}?","²").replaceAll("\\^\\{?3\\}?","³")
            .replaceAll("(?<=\\d) (?=\\d{3}(?:\\D|$))","").trim();
    }
    private static BigDecimal number(String n){return new BigDecimal(n.replace(',','.'));}
    // Require an exact arithmetic check in addition to an explicit conclusion.
    private static boolean verified(String detail,BigDecimal result,BigDecimal original){
        Matcher m=OP.matcher(detail);
        boolean supported=false;
        while(m.find()){
            int start=m.start()-1;
            while(start>=0&&Character.isWhitespace(detail.charAt(start)))start--;
            if(start>=0&&"+*/^-".indexOf(detail.charAt(start))>=0)continue;
            BigDecimal a=number(m.group(1)),b=number(m.group(3)),rhs=number(m.group(4));
            boolean ok;
            switch(m.group(2)){
                case "+":ok=a.add(b).compareTo(rhs)==0;break;
                case "-":ok=a.subtract(b).compareTo(rhs)==0;break;
                case "*":ok=a.multiply(b).compareTo(rhs)==0;break;
                default:ok=b.signum()!=0&&rhs.multiply(b).compareTo(a)==0;
            }
            if(ok&&rhs.compareTo(original)==0)return false;
            if(ok&&rhs.compareTo(result)==0)supported=true;
        }
        return supported;
    }
    private static String inspect(String summary,String detail,StringBuilder notes,String prefix){
        if(summary.contains("⚠")||summary.contains(Words.localCorrection())||detail.length()>32000)return summary;
        String top=scalar(plain(summary)),body=plain(detail);
        Matcher marker=FINAL.matcher(body);
        String last=null;
        int count=0;
        while(marker.find()){
            if(++count>12)return summary;
            String context=body.substring(Math.max(0,marker.start()-22),marker.start());
            if(context.matches("(?isu).*(?:провер\\p{L}*|подтвержда\\p{L}*|check(?:ing)?(?: the)?|verify(?: the)?)\\h+$"))continue;
            int end=body.indexOf('\n',marker.end());
            String line=body.substring(marker.end(),end<0?body.length():end).trim();
            // Repeated conclusions are common. Prose such as "check the answer:
            // divide the mass..." is not a second numeric conclusion.
            String value=scalar(line.split("[.!。]\\s+",2)[0].replaceFirst("[.!。]$","")
                    .replaceFirst("\\s+\\([\\p{L} -]{1,32}\\)$","").trim());
            if(!VALUE.matcher(value).matches()&&!CHOICE.matcher(value).matches())continue;
            if(last!=null&&!last.equalsIgnoreCase(value))return summary;
            last=value;
        }
        boolean explicit=last!=null;
        if(!explicit){
            // Never infer the result from an arbitrary last number.
            String line=body.substring(body.lastIndexOf('\n')+1).trim();
            int eq=line.lastIndexOf('=');
            if(eq<0||line.contains("≈")||line.substring(0,eq).matches("(?s).*\\p{L}{2}.*"))return summary;
            last=line.substring(eq+1).trim().replaceFirst("[.!。]$","");
        }
        Matcher a=VALUE.matcher(top),b=VALUE.matcher(last);
        if(a.matches()&&b.matches()){
            if(a.group(1)!=null&&b.group(1)!=null&&!a.group(1).equals(b.group(1)))return summary;
            String leftUnit=unit(a.group(3)),rightUnit=unit(b.group(3));
            if(!leftUnit.equals(rightUnit)&&!leftUnit.isEmpty()&&!rightUnit.isEmpty())return summary;
            if(leftUnit.equals("%")!=rightUnit.equals("%"))return summary;
            BigDecimal old=number(a.group(2)),end=number(b.group(2));
            if(old.compareTo(end)==0)return summary;
            Matcher token=LITERAL.matcher(summary);
            // If the short line is an expression, change only its RHS.
            int rhs=EXPRESSION.matcher(plain(summary)).find()?summary.indexOf('=')+1:0;
            if(explicit&&leftUnit.equals(rightUnit)&&token.find(rhs)&&token.group().equals(a.group(2))
                    && Objects.equals(a.group(1),b.group(1))&&verified(body,end,old)){
                String changed=summary.substring(0,token.start())+b.group(2)+summary.substring(token.end());
                notes.append(prefix).append(top).append(" → ").append(last).append(" · ").append(Words.localCorrection());
                return changed+" ("+Words.localCorrection()+")";
            }
        }else{
            Matcher left=CHOICE.matcher(top),right=CHOICE.matcher(last);
            if(!explicit||!left.matches()||!right.matches()||left.group(1).equalsIgnoreCase(right.group(1)))return summary;
            last=right.group(1);
        }
        String warning="⚠ "+Words.conflictingConclusion()+last;
        notes.append(prefix).append(top).append(" · ").append(warning);
        return summary+" · "+warning;
    }
    static String check(String raw,History.Attempt job) throws org.json.JSONException {
        StringBuilder notes=new StringBuilder();
        String result=apply(raw,notes);
        if(notes.length()>0){
            job.checks+=notes;
            // Keep the review statistics in sync with the displayed correction.
            Map<String,String> changed=TaskFlow.numbered(new AnswerSections(result).answers,Collections.emptySet());
            String mark=" ("+Words.localCorrection()+")";
            for(int i=0;i<job.reviews.length();i++){
                org.json.JSONObject review=job.reviews.optJSONObject(i);
                if(review==null)continue;
                String after=changed.get(review.optString("id"));
                if(after!=null&&after.endsWith(mark)){
                    review.put("after",after.substring(0,after.length()-mark.length()));
                    review.put("status",Words.localCorrection());
                }
            }
        }
        return result;
    }
    static String apply(String raw,StringBuilder notes){
        AnswerSections parts=new AnswerSections(raw);
        if(!parts.structured||parts.details.isEmpty())return raw;
        String top=parts.answers;
        Matcher lines=TaskFlow.LINE.matcher(top);
        if(!lines.lookingAt()){
            if(top.contains("\n")||TaskFlow.LINE.matcher(parts.details).find())return raw;
            String result=inspect(top,parts.details,notes,"\n");
            return result.equals(top)?raw:Words.answers2()+result+Words.explanations()+parts.details;
        }
        // Unknown, duplicate or missing IDs make pairing unsafe.
        Map<String,String> answers=TaskFlow.numbered(top,Collections.emptySet());
        Map<String,String> details=TaskFlow.numbered(parts.details,Collections.emptySet());
        if(answers.size()==1&&!TaskFlow.LINE.matcher(parts.details).find()){
            details=Collections.singletonMap(answers.keySet().iterator().next(),parts.details);
        }else if(answers.isEmpty()||!answers.keySet().equals(details.keySet())||!TaskFlow.LINE.matcher(parts.details).lookingAt())return raw;
        StringBuilder output=new StringBuilder();
        int at=0;
        lines.reset();
        while(lines.find()){
            String id=lines.group(1);
            String brief=answers.get(id);
            if(!lines.group(2).trim().equals(brief))continue;
            String result=inspect(brief,details.get(id),notes,"\n№ "+id+" · ");
            if(result.equals(brief))continue;
            output.append(top,at,lines.start(2)).append(result);
            at=lines.end(2);
        }
        if(at==0)return raw;
        return Words.answers2()+output.append(top.substring(at))+Words.explanations()+parts.details;
    }
}
