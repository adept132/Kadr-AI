// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.util.*;
import java.util.regex.*;
import java.math.BigInteger;

// Strict, whole-input solvers. An empty result hands the task back to the normal route.
final class Exact {
    static final String N="(-?\\d{1,6})";
    static String n(double v){return LocalMath.number(v);}
    static double v(Matcher m,int i){return Double.parseDouble(m.group(i));}
    static Matcher match(String q,String pattern){return Pattern.compile(pattern).matcher(q);}
    static String solve(String raw){
        String q=raw.trim().toLowerCase(Locale.ROOT).replace('−','-').replaceAll("\\s+"," ")
          .replaceFirst("^(?:find|calculate|compute|determine|найдите|вычислите|определите) ","").replaceFirst("[.?]$","");
        if(q.length()>300)return "";
        // Normalize only supported English templates to the existing exact solvers.
        q=q.replaceFirst("^mean ","среднее ").replaceFirst("^population variance ","генеральная дисперсия ")
           .replaceFirst("^(?:corrected )?sample variance ","выборочная дисперсия с поправкой ")
           .replaceFirst("^pearson correlation ","корреляция пирсона ")
           .replaceFirst("^ols slope ","наклон мнк ").replaceFirst("^ols intercept ","константа мнк ")
           .replaceFirst("^combinations (?:of|from) (\\d+) (?:choose|taken) (\\d+)$","сочетания из $1 по $2")
           .replaceFirst("^permutations (?:of|from) (\\d+) (?:choose|taken) (\\d+)$","размещения из $1 по $2")
           .replaceFirst("^convert ([01]+) from binary to decimal$","переведите $1 из двоичной в десятичную систему")
           .replaceFirst("^convert ([01]+) from binary to hexadecimal$","переведите $1 из двоичной в шестнадцатеричную систему")
           .replaceFirst("^convert ([01]+) from binary to octal$","переведите $1 из двоичной в восьмеричную систему");
        Matcher m=match(q,"(?:determinant|определитель|det) \\[\\["+N+", ?"+N+"\\], ?\\["+N+", ?"+N+"\\]\\]");
        if(m.matches())return n(v(m,1)*v(m,4)-v(m,2)*v(m,3));
        m=match(q,"(?:system |solve the system |система |решите систему )?"+N+"x([+-]\\d{1,6})y="+N+"[;,] ?"+N+"x([+-]\\d{1,6})y="+N);
        if(m.matches()){
            double det=v(m,1)*v(m,5)-v(m,2)*v(m,4);
            if(det==0)return "";
            return "x="+n((v(m,3)*v(m,5)-v(m,2)*v(m,6))/det)+", y="+n((v(m,1)*v(m,6)-v(m,3)*v(m,4))/det);
        }
        m=match(q,"(сочетания|размещения|биномиальная вероятность) из (\\d{1,3}) по (\\d{1,3})(?: p=(0(?:[.,]\\d{1,6})?|1))?");
        if(m.matches()){
            int a=(int)v(m,2),k=(int)v(m,3);
            boolean prob=m.group(1).startsWith("бин");
            if(k>a||a>200||prob!=(m.group(4)!=null))return "";
            BigInteger b=BigInteger.ONE;
            for(int i=1;i<=k;i++){
                b=b.multiply(BigInteger.valueOf(a-i+1));
                if(!m.group(1).startsWith("раз"))b=b.divide(BigInteger.valueOf(i));
            }
            if(!prob)return b.toString();
            double p=Double.parseDouble(m.group(4).replace(',','.'));
            double val=b.doubleValue()*Math.pow(p,k)*Math.pow(1-p,a-k);
            return val==0&&p>0&&p<1?"":n(val);
        }
        m=match(q,"(среднее|генеральная дисперсия|выборочная дисперсия с поправкой|корреляция пирсона|наклон мнк|константа мнк) (?:x=)?\\((-?[0-9, -]+)\\)(?:[;,]? y=\\((-?[0-9, -]+)\\))?");
        if(m.matches()){
            String op=m.group(1);
            boolean pair=op.endsWith("мнк")||op.startsWith("корреляция");
            if(pair!=(m.group(3)!=null))return "";
            String[] x=m.group(2).split(", *",-1),y=pair?m.group(3).split(", *",-1):x;
            if(x.length!=y.length||x.length<2)return "";
            double a=0,b=0,xx=0,xy=0,yy=0;
            for(int i=0;i<x.length;i++){
                if(!x[i].matches(N)||!y[i].matches(N))return "";
                double dx=Double.parseDouble(x[i])-a,dy=Double.parseDouble(y[i])-b;
                a+=dx/(i+1);b+=dy/(i+1);
                xx+=dx*dx*i/(i+1);xy+=dx*dy*i/(i+1);yy+=dy*dy*i/(i+1);
            }
            if(!pair)return op.equals("среднее")?n(a):n(xx/(x.length-(op.startsWith("выбор")?1:0)));
            if(xx==0)return "";
            return op.startsWith("корр")?n(xy/Math.sqrt(xx*yy)):op.startsWith("наклон")?n(xy/xx):n(b-a*xy/xx);
        }
        m=match(q,"95% доверительный интервал среднего при известном σ=(\\d{1,6}), n=(\\d{1,6}), среднее="+N+" \\(нормальное распределение\\)");
        if(m.matches()&&v(m,1)>0&&v(m,2)>0){
            double delta=1.95996398454*v(m,1)/Math.sqrt(v(m,2));
            return "["+n(v(m,3)-delta)+"; "+n(v(m,3)+delta)+"]";
        }
        m=match(q,"на карте масштаба 1:(\\d{1,9}) отрезок равен (\\d{1,4}) см[.] сколько это километров");
        if(m.matches()&&v(m,1)>0)return n(v(m,1)*v(m,2)/100000);
        m=match(q,"в городе [aа] \\(utc([+-]\\d{1,2})\\) сейчас (\\d{1,2}):00[.] который час в городе б \\(utc([+-]\\d{1,2})\\)\\? дай час от 0 до 23");
        if(m.matches()&&Math.abs(v(m,1))<=14&&Math.abs(v(m,3))<=14&&v(m,2)<24)return n((v(m,2)+v(m,3)-v(m,1)+48)%24);
        m=match(q,"тело движется из состояния покоя с ускорением (\\d{1,5}) м/с(?:²|\\^2)[.] какова скорость через (\\d{1,5}) с в м/с");
        if(m.matches())return n(v(m,1)*v(m,2));
        m=match(q,"(вклад|текущая стоимость) (\\d{1,6}) под (\\d{1,3})% годовых на (\\d{1,2}) (?:год|года|лет) с ежегодной капитализацией");
        if(m.matches())return n(v(m,2)*Math.pow(1+v(m,3)/100,m.group(1).equals("вклад")?v(m,4):-v(m,4)));
        m=match(q,"эластичность спроса по цене при изменении спроса на "+N+"% и цены на "+N+"%");
        if(m.matches()&&v(m,2)!=0)return n(v(m,1)/v(m,2));
        m=match(q,"переведите ([01]{1,48}) из двоичной в (восьмеричную|шестнадцатеричную|десятичную) систему");
        if(m.matches())return Long.toString(Long.parseLong(m.group(1),2),m.group(2).startsWith("в")?8:m.group(2).startsWith("ш")?16:10).toUpperCase(Locale.ROOT);
        if(q.startsWith("таблица истинности ")||q.startsWith("эквивалентны ли "))return logic(q);
        return "";
    }
    static class Bool {
        String t;int pos,mask;
        Bool(String t,int mask){this.t=t;this.mask=mask;}
        boolean eat(char c){if(pos<t.length()&&t.charAt(pos)==c){pos++;return true;}return false;}
        boolean atom(){
            if(eat('¬'))return !atom();
            if(eat('(')){boolean a=expr();if(!eat(')'))throw new IllegalArgumentException();return a;}
            for(int i=0;i<3;i++)if(eat("pqr".charAt(i)))return (mask&(4>>i))!=0;
            throw new IllegalArgumentException();
        }
        boolean and(){boolean a=atom();while(eat('∧'))a&=atom();return a;}
        boolean or(){boolean a=and();while(eat('∨'))a|=and();return a;}
        boolean imp(){boolean a=or();if(eat('→'))return !a|imp();return a;}
        boolean expr(){boolean a=imp();if(eat('↔'))return a==imp();return a;}
        boolean result(){boolean a=expr();if(pos!=t.length())throw new IllegalArgumentException();return a;}
    }
    static String logic(String q){
        boolean pair=q.startsWith("эквивалентны");
        String[] parts=q.replaceFirst("^(таблица истинности|эквивалентны ли) ","").split(" и ",-1);
        if(parts.length!=(pair?2:1)||q.length()>100)return "";
        StringBuilder t=new StringBuilder();boolean equal=true;
        try{
            for(int i=0;i<8;i++){
                boolean a=new Bool(parts[0].replace(" ",""),i).result();
                if(pair)equal&=a==new Bool(parts[1].replace(" ",""),i).result();
                t.append(a?'1':'0');
            }
        }catch(IllegalArgumentException e){return "";}
        return pair?(equal?Words.yes():Words.no()):"PQR 000…111: "+t;
    }
}
