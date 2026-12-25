// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.util.regex.*;
import java.util.Locale;

// Count subsets by size and residue. Descending size forbids reuse of an element.
final class Residues {
    private static final Pattern Q=Pattern.compile(
        "(?:сколько|найдите число) (неупорядоченных|упорядоченных) (пар|троек|четв[её]рок) (?:разных|различных)(?: целых)? чисел от (\\d{1,3}) до (\\d{1,3}) (?:имеют сумму, дающую остаток|дают в сумме остаток) (\\d{1,3}) при делении на (\\d{1,3})\\??");
    private static final Pattern SET=Pattern.compile(
        "из (?:целых|чисел|целых чисел) от (\\d{1,3}) до (\\d{1,3}) выбирают ([234]) (?:разных|различных) (?:числа|чисел) (без уч[её]та порядка|с уч[её]том порядка)[.] сколько (?:наборов|вариантов) (?:дают|имеют) сумму с остатком (\\d{1,3}) по модулю (\\d{1,3})\\??");
    static String solve(String line){
        Matcher binary=Pattern.compile("(?iu)(?:переведите|перевести) двоичное число ([01]{1,63}) в десятичную (?:запись|систему(?: счисления)?)[.]?").matcher(line.replaceAll("\\s+"," ").trim());
        if(binary.matches())return Long.toString(Long.parseLong(binary.group(1),2));
        Matcher m=Q.matcher(line.toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").trim());
        if(!m.matches()){
            Matcher set=SET.matcher(line.toLowerCase(Locale.ROOT).replaceAll("\\s+"," ").trim());
            if(!set.matches())return "";
            return count(Integer.parseInt(set.group(1)),Integer.parseInt(set.group(2)),Integer.parseInt(set.group(3)),
                Integer.parseInt(set.group(5)),Integer.parseInt(set.group(6)),set.group(4).startsWith("с "));
        }
        int k=m.group(2).startsWith("пар")?2:m.group(2).startsWith("тро")?3:4;
        int lo=Integer.parseInt(m.group(3)),hi=Integer.parseInt(m.group(4));
        int r=Integer.parseInt(m.group(5)),mod=Integer.parseInt(m.group(6));
        return count(lo,hi,k,r,mod,m.group(1).equals("упорядоченных"));
    }
    private static String count(int lo,int hi,int k,int r,int mod,boolean ordered){
        if(hi<lo||hi-lo>250||mod<1||mod>128||r>=mod)return "";
        long[][] dp=new long[k+1][mod];dp[0][0]=1;
        for(int n=lo;n<=hi;n++)for(int j=k;j>0;j--)for(int x=0;x<mod;x++)
            dp[j][(x+n)%mod]+=dp[j-1][x];
        long answer=dp[k][r];
        if(ordered)for(int i=2;i<=k;i++)answer*=i;
        return Long.toString(answer);
    }
    static String page(String text){
        StringBuilder out=new StringBuilder();
        text=text.replaceAll("(?m)\\r?\\n(?![ \\t]*\\d+[.)]\\s+)", " ");
        // OCR sometimes places a repeated line ending in a separate block.
        // Restore only identical displaced text with a one-to-one match, never numbers.
        String tail=". Сколько наборов дают";
        String original=text.trim();
        String body=original;
        int removed=0;
        while(body.endsWith(tail)){
            body=body.substring(0,body.length()-tail.length()).trim();
            removed++;
        }
        if(removed>0){
            Matcher gaps=Pattern.compile("порядка\\s+сумму с остатком").matcher(body);
            int count=0;
            while(gaps.find())count++;
            if(count!=removed)return "";
            text=gaps.replaceAll("порядка"+tail+" сумму с остатком");
        }
        for(String s:text.split("\\r?\\n")){
            String line=s.trim();
            if(line.isEmpty()||line.matches("(?iu)(?:теория вероятностей|информатика|математика|физика|география|экономика|статистика|логика|эконометрика)\\s*[/|]\\s*(школа|старшая школа|спецкурс|олимпиада вуза|вуз|школьная олимпиада)"))continue;
            Matcher n=Pattern.compile("^(\\d+)[.)]\\s+(.+)$").matcher(line);
            String prefix="";
            if(n.matches()){prefix=n.group(1)+") ";line=n.group(2);}
            String v=solve(line);
            if(v.isEmpty())v=Exact.solve(line);
            if(v.isEmpty())return "";
            if(out.length()>0)out.append('\n');
            out.append(prefix).append(v);
        }
        return out.toString();
    }
}
