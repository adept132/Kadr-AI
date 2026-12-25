// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.*;
import java.util.regex.*;
import java.math.*;

final class LocalMath {
    static String number(double n){
        if(!Double.isFinite(n)||Math.abs(n)>1e12)return "";
        return BigDecimal.valueOf(n).round(new MathContext(12)).stripTrailingZeros().toPlainString();
    }
    // Parse only a bounded polynomial in one variable. Reject unconsumed characters.
    static double[] polynomial(String raw){
        String s=raw.toLowerCase(Locale.ROOT).replace('х','x').replace('−','-').replace("²","^2")
            .replace("³","^3").replaceAll("\\s+","").replace(',','.');
        if(s.isEmpty()||s.length()>128)return null;
        Matcher m=Pattern.compile("([+-]?)(?:(\\d+(?:\\.\\d+)?)?x(?:\\^([0-9]))?|(\\d+(?:\\.\\d+)?))").matcher(s);
        double[] a=new double[10];int pos=0;
        while(m.find()){
            if(m.start()!=pos||pos>0&&m.group(1).isEmpty())return null;
            int k=m.group(4)!=null?0:m.group(3)==null?1:Integer.parseInt(m.group(3));
            String v=m.group(4)!=null?m.group(4):m.group(2);
            double c=v==null?1:Double.parseDouble(v);
            if(c>1e6)return null;
            a[k]+=("-".equals(m.group(1))?-1:1)*c;
            pos=m.end();
        }
        return pos==s.length()?a:null;
    }
    static String print(double[] a){
        StringBuilder b=new StringBuilder();
        for(int i=a.length-1;i>=0;i--){
            if(a[i]==0)continue;
            if(a[i]<0)b.append("-");else if(b.length()>0)b.append("+");
            if(Math.abs(a[i])!=1||i==0)b.append(number(Math.abs(a[i])));
            if(i>0)b.append("x");
            if(i>1)b.append("^").append(i);
        }
        return b.length()==0?"0":b.toString();
    }
    static double value(double[] a,double x){
        double y=0;
        for(int i=a.length-1;i>=0;i--)y=y*x+a[i];
        return y;
    }
    static String solve(String raw){
        if(raw.length()>220)return "";
        String solved=Exact.solve(raw);if(!solved.isEmpty())return solved;
        String count=Residues.solve(raw);if(!count.isEmpty())return count;
        String s=raw.toLowerCase(Locale.ROOT).replace('х','x').replace('−','-').trim()
            .replaceFirst("^(?:solve(?: the equation)?|evaluate|compute|calculate|what is|how much is|find(?: the value of)?|сколько будет|решите(?: уравнение)?|найдите|вычислите|найти)[: ]+","")
            .replaceFirst("[?.]$","").trim();
        if(s.matches("[0-9.,()√²³+*/×÷= –-]{3,110}")){
            String r=Arithmetic.check(s+(s.endsWith("=")?"":" = ?"));
            return r.contains(" ≈ ")?r.split(" ≈ ")[1]:"";
        }
        Matcher d=Pattern.compile("(?:(?:the )?derivative(?: of)?|differentiate|производную|производная|d/dx)\\s*(?:f\\(x\\)\\s*=\\s*)?(.+?)(?:\\s+(?:at|в точке)\\s+(?:x\\s*=\\s*)?(-?\\d+(?:[.,]\\d+)?))?").matcher(s);
        if(d.matches()){
            double[] a=polynomial(d.group(1));if(a==null)return "";
            double[] der=new double[9];for(int i=1;i<10;i++)der[i-1]=i*a[i];
            return d.group(2)==null?print(der):number(value(der,Double.parseDouble(d.group(2).replace(',','.'))));
        }
        s=s.replaceFirst("^определённый интеграл от (-?\\d+) до (-?\\d+) функции (.+)$","интеграл от $1 до $2 $3 dx");
        Matcher integral=Pattern.compile("(?:integral|integrate|интеграл|∫)\\s*(?:(?:from|от)\\s+(-?\\d+)\\s+(?:to|до)\\s+(-?\\d+)\\s+)?(.+?)\\s*d[x]").matcher(s);
        if(integral.matches()){
            double[] a=polynomial(integral.group(3));if(a==null)return "";
            double[] anti=new double[11];for(int i=0;i<10;i++)anti[i+1]=a[i]/(i+1);
            if(integral.group(1)==null){
                for(double n:anti)if(n!=Math.rint(n))return "";
                return print(anti)+" + C";
            }
            return number(value(anti,Double.parseDouble(integral.group(2)))-value(anti,Double.parseDouble(integral.group(1))));
        }
        String[] parts=s.split("=",-1);
        if(parts.length!=2||!s.contains("x"))return "";
        double[] a=polynomial(parts[0]),b=polynomial(parts[1]);
        if(a==null||b==null)return "";
        for(int i=0;i<a.length;i++){a[i]-=b[i];if(i>2&&a[i]!=0)return "";}
        if(a[2]==0)return a[1]==0?"":number(-a[0]/a[1]);
        double disc=a[1]*a[1]-4*a[0]*a[2];
        if(disc<0)return Words.noRealRoots();
        if(disc==0)return number(-a[1]/(2*a[2]));
        double q=-.5*(a[1]+Math.copySign(Math.sqrt(disc),a[1]));
        double left=q/a[2],right=a[0]/q;
        String u=number(Math.min(left,right)),v=number(Math.max(left,right));
        return u.isEmpty()||v.isEmpty()?"":u+", "+v;
    }
    static String dimensions(String text){
        String s=text.toLowerCase(Locale.ROOT).replace(" ","").replace("²","^2").replace("·","*").replace("×","*");
        if (s.matches("[a-z*/0-9^=]+"))
            s=s.replace("kg","кг").replace("pa","па").replace("j","дж").replace("n","н")
               .replace("w","вт").replace("m","м").replace("s","с");
        Map<String,String> units=new HashMap<>();
        units.put("н","кг*м/с^2");units.put("дж","н*м");units.put("вт","дж/с");units.put("па","н/м^2");
        String[] eq=s.split("=",-1);
        if(eq.length!=2||!units.containsKey(eq[0]))return "";
        int[] left=unit(units.get(eq[0])),right=unit(eq[1]);
        if(right==null)return "";
        return Arrays.equals(left,right)?Words.dimensionsMatch():Words.dimensionsDoNotMatch();
    }
    static int[] unit(String text){
        int[] dim=new int[3];
        Matcher m=Pattern.compile("([*/]?)(кг|м|с|н|дж|вт|па)(?:\\^([123]))?").matcher(text);
        int pos=0;
        while(m.find()){
            if(m.start()!=pos||((pos==0)!=m.group(1).isEmpty()))return null;
            int k=(m.group(1).equals("/")?-1:1)*(m.group(3)==null?1:Integer.parseInt(m.group(3)));
            int[][] units={{1,0,0},{0,1,0},{0,0,1},{1,1,-2},{1,2,-2},{1,2,-3},{1,-1,-2}};
            int[] d=units[Arrays.asList("кг","м","с","н","дж","вт","па").indexOf(m.group(2))];
            for(int j=0;j<3;j++)dim[j]+=k*d[j];
            pos=m.end();
        }
        return pos>0&&pos==text.length()?dim:null;
    }
    static String page(String raw){
        List<String> answers=new ArrayList<>();
        for(String line:raw.split("\\r?\\n")){
            String s=line.trim().replaceFirst("(?iu)^(?:problem|question|task|exercise|задание|вопрос|задача)\\s*[№#]?\\s*(\\d+)[.:)]\\s*", "$1) ");
            if(s.isEmpty())continue;
            Matcher n=Pattern.compile("^(\\d+(?:-\\d+)?)[.)]\\s+(.+)$").matcher(s);
            String prefix="";
            if(n.matches()){prefix=n.group(1)+") ";s=n.group(2);}
            String r=solve(s);
            if(r.isEmpty())r=dimensions(s);
            if(r.isEmpty())return "";
            answers.add(prefix+r);
        }
        return String.join("\n",answers);
    }
}
