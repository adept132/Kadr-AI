// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.util.regex.*;
import java.math.*;

final class Arithmetic {
    private static final Pattern TASK=Pattern.compile("(?imu)^\\s*(?:(?:вычислите|найдите значение|calculate)[: ]+)?([0-9.,()√²³+*/×÷−– \\t-]{3,100})\\s*=\\s*\\??\\s*$");
    private static final Pattern OPTION=Pattern.compile("(?m)(?:^|[ \\t]+)([1-9А-ЯA-Z])[.):][ \\t]*([-−]?\\d+(?:[.,]\\d+)?)(?=[ \\t]*(?:$|[1-9А-ЯA-Z][.):]))");
    private final String s;
    private int i;
    private Arithmetic(String text) {
        s=text.replaceAll("\\s","").replace('−','-').replace('–','-').replace('×','*').replace('÷','/').replace(',','.');
    }
    boolean take(char c){if(i>=s.length()||s.charAt(i)!=c)return false;i++;return true;}
    double sum(){
        double a=product();
        while(true){
            if(take('+')) a+=product();
            else if(take('-')) a-=product();
            else return a;
        }
    }
    double product(){
        double a=factor();
        while(true){
            if(take('*')) a*=factor();
            else if(take('/')) a/=factor();
            else return a;
        }
    }
    double factor(){
        if(take('-')) return -factor();
        if(take('√')) return Math.sqrt(factor());
        double a;
        if(take('(')){
            a=sum(); if(!take(')')) throw new IllegalArgumentException();
        } else {
            int start=i;
            while(i<s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i)=='.'))i++;
            a=Double.parseDouble(s.substring(start,i));
        }
        if(take('²')) return a*a;
        if(take('³')) return a*a*a;
        return a;
    }
    static String check(String text) {
        Matcher m=TASK.matcher(text);
        if(!m.find()) return "";
        String raw=m.group(1).trim();
        if(m.find() || !raw.matches(".*[+/*×÷√²³−–-].*")) return "";
        try {
            Arithmetic parser=new Arithmetic(raw);
            double result=parser.sum();
            if(parser.i!=parser.s.length() || !Double.isFinite(result) || Math.abs(result)>1e12) return "";
            String value=BigDecimal.valueOf(result).round(new MathContext(12)).stripTrailingZeros().toPlainString();
            Matcher options=OPTION.matcher(text);
            String label="";
            while(options.find()){
                double n=Double.parseDouble(options.group(2).replace(',','.').replace('−','-'));
                if(Math.abs(n-result)<1e-8) {
                    if(!label.isEmpty()) return "";
                    label=options.group(1);
                }
            }
            return raw+" ≈ "+value+(label.isEmpty()?"":Words.option()+label);
        } catch(IllegalArgumentException ex) { return ""; }
    }
}
