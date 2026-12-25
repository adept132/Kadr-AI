// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import java.util.regex.*;

/** Optional conditional estimate for a single normal-law exercise with practical bounds. */
final class NormalBounds {
    private static final String VALUE="([+-]?\\d{1,8}(?:[.,]\\d{1,6})?)\\s*(mm|cm|kg|min|ml|m|g|l|s|мм|см|м|кг|г|мл|л|с|мин)?(?![\\p{L}\\d%])";
    private static final Pattern PARAMETERS=Pattern.compile(
        "(?:mean|expected value|ожидани[а-я]*|средн[а-я]* значени[а-я]*)\\s*(?:\\([^()]{1,65}\\)\\s*)?,?\\s*(?:is|of|равн[а-я]*|составля[а-я]*|=)?\\s*"+VALUE+
        "[.,; ]{1,6}(?:in practice|practically|actual|фактически|практически)[^\\d;?]{0,95}?(?:at least|not less than|from|не менее|не меньше|от)\\s*"+VALUE+
        "\\s*(?:(?:and|и) )?(?:at most|no more than|to|не более|не больше|до)\\s*"+VALUE+"[.,; ]+");
    private static final Pattern PART=Pattern.compile(
        "[\\s;,.]*([а-еa-f])[.)]\\s*(greater than|more than|less than|below|above|больше|более|превышает|меньше|менее)\\s*"+VALUE);
    private static double number(Matcher m,int i){return Double.parseDouble(m.group(i).replace(',','.'));}
    private static String decimal(double v){return String.format(Locale.ROOT,"%.6f",v).replaceFirst("\\.?0+$","").replace('.',Words.isEnglish()?'.':',');}
    // Standard normal upper tail, using the symmetric normal density integral.
    static double upper(double z){
        if(z<0)return 1-upper(-z);
        if(z>=9)return 0;
        int n=256;
        double h=z/n,sum=1+Math.exp(-z*z/2);
        for(int i=1;i<n;i++){
            double x=i*h;
            sum+=(i%2==0?2:4)*Math.exp(-x*x/2);
        }
        return Math.max(0,0.5-h*sum/(3*Math.sqrt(2*Math.PI)));
    }
    static boolean abstained(String answer){
        return answer.matches("(?isu).*(?:insufficient (?:data|information)|not enough (?:data|information)|cannot be determined|не хватает данных|недостаточно (?:данных|информации)|данных недостаточно|невозможно определить).*")
            &&!TaskFlow.missingPage(answer)&&!answer.matches("(?isu).*(?:\\d\\s*%|0[.,]\\d{2}|тр[её]х сигм|3\\s*σ).*");
    }
    static String estimate(String raw,String answer){
        if(!abstained(answer))return "";
        String t=TaskFlow.clean(raw).replace('−','-').replaceAll("[\\s\\u00a0]+"," ");
        if(t.length()>1100||!t.matches(".*(?:normal distribution|normally distributed|распределен[а-я]* нормально|нормальн[а-я]* (?:закон|распределен)[а-я]*).*")
            ||t.matches(".*(?:tolerance|sample|variance|deviation|sigma|truncated|quantile|percentile|допуск|выборк|дисперси|отклонени|сигм|усечен|σ|годн[а-я]* детал|процентил|квантил).*"))return "";
        Matcher p=PARAMETERS.matcher(t);
        if(!p.find()||p.start()>240)return "";
        String u=p.group(2);
        if(!Objects.equals(u,p.group(4))||!Objects.equals(u,p.group(6)))return "";
        double mu=number(p,1),lo=number(p,3),hi=number(p,5),sigma=(hi-lo)/6;
        if(sigma<=0||Math.abs(mu-lo-(hi-mu))>1e-7)return "";
        String rest=t.substring(p.end());
        int colon=rest.indexOf(':');
        if(colon<0||!rest.substring(0,colon).matches("[^\\d?:]{0,90}(?:probability|вероятност)[^\\d?:]{0,100}"))return "";
        Matcher id=Pattern.compile("^(?:problem |question |задача |№ ?)?(\\d+(?:[.\\-–]\\d+)*)(?:[.)]| )").matcher(t);
        String prefix=id.find()?id.group(1).replace('–','-'):"";
        String unit=u==null?"":" "+u;
        Matcher part=PART.matcher(rest);
        StringBuilder result=new StringBuilder(),steps=new StringBuilder();
        int at=colon+1,n=0;
        while(part.region(at,rest.length()).lookingAt()){
            if(!Objects.equals(part.group(4),u)||n>=5)return "";
            String letter=part.group(1).replace('a','а');
            if(!letter.equals("абвгд".substring(n,n+1))&&!part.group(1).equals("abcde".substring(n,n+1)))return "";
            if(Words.isEnglish())letter="abcde".substring(n,n+1);
            double x=number(part,3),z=(x-mu)/sigma;
            boolean greater=!part.group(2).matches("мен.*|less than|below");
            double prob=upper(greater?z:-z);
            if(prob<0.00005||prob>0.99995)return "";
            String label="\n"+(prefix.isEmpty()?"1":prefix)+letter+") ";
            result.append(label).append(String.format(Locale.ROOT,"%.2f",100*prob).replace('.',Words.isEnglish()?'.':',')).append(" %");
            steps.append(label).append("P(X ").append(greater?"> ":"< ").append(decimal(x))
                 .append(") ≈ ").append(greater?"1 − ":"").append("Φ(").append(decimal(z)).append(").");
            at=part.end();n++;
        }
        if(n==0||!rest.substring(at).matches("[ .?;]*"))return "";
        return Words.answers()+result+Words.explanationsLocalThreeSigmaEstimateIf()
            +decimal(hi)+" − "+decimal(lo)+") / 6 = "+decimal(sigma)+unit+Words.withoutThisAssumptionTheLimitsAlone()
            +steps;
    }
}
