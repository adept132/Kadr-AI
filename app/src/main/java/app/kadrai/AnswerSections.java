// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import java.util.regex.*;

final class AnswerSections {
    static String rule() { return Words.thisFinalOrderOverridesPriorOrdering()
        +Words.startWithThePlainHeadingAnswers()
        +Words.keepTheOriginalNumbersIncludingCompound()
        +Words.afterAllAnswersLeaveABlank()
        +Words.usePlainHeadingsWithoutMarkupMark()+Words.conclusionRule(); }
    private static final Pattern HEAD=Pattern.compile("(?imu)^[ \\t#*]*(answers?|explanations?|solutions?|ответы?|пояснени[яе]|решени[яе]|объяснени[яе])[ \\t*]*(?::[* \\t]*|\\r?$)");
    final String answers,details;
    final boolean structured;
    AnswerSections(String raw) {
        StringBuilder top=new StringBuilder(),bottom=new StringBuilder();
        Matcher m=HEAD.matcher(raw);
        int start=0;
        boolean explanation=false,found=false;
        while(m.find()){
            // A singular final answer inside the explanation is not a new section.
            if(explanation && (m.group(1).equalsIgnoreCase("ответ")||m.group(1).equalsIgnoreCase("answer")))continue;
            append(explanation?bottom:top,raw.substring(start,m.start()));
            String heading=m.group(1).toLowerCase(Locale.ROOT);
            explanation=!(heading.startsWith("ответ") || heading.startsWith("answer"));
            start=m.end();
            found=true;
        }
        append(explanation?bottom:top,raw.substring(start));
        structured=found && top.length()>0;
        answers=structured?top.toString():raw.trim();
        details=structured?bottom.toString():"";
    }
    private static void append(StringBuilder b,String text) {
        String t=text.trim();
        if(t.isEmpty()) return;
        if(b.length()>0)b.append('\n');
        b.append(t);
    }
    String display(){
        return structured?Words.answers2()+answers+(details.isEmpty()?"":Words.explanations()+details):answers;
    }
    static String preview(String text,int cap){
        if(text.length()<=cap)return text;
        String suffix=Words.previewMore();
        int end=Math.max(0,cap-suffix.length());
        int line=text.lastIndexOf('\n',end);
        int sentence=text.lastIndexOf(". ",end-1)+1;
        int boundary=Math.max(line,sentence);
        if(boundary>=end/3)end=boundary;
        else {
            int space=text.lastIndexOf(' ',end);
            if(space>end/2)end=space;
        }
        if(end>0&&Character.isHighSurrogate(text.charAt(end-1)))end--;
        return text.substring(0,end).trim()+suffix;
    }
    String summary(){
        if(!structured)return answers;
        return answers.replaceAll("\\s*\\r?\\n\\s*","  ·  ");
    }
}
