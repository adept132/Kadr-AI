// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.util.*;
import java.util.regex.*;

// Logistic model. See train.py for the exact feature order and held-out checks.
final class RiskV3 {
    static final double[] W={-3.2937846,1.8618213,0.585228,-0.0233247,-0.385441,-0.0134075,0.0,-0.0191671,-0.2164065,-0.4639185,0.0,0.1699159,0.1107949,0.0,0.0,-0.187047,0.5635733,0.0248119,-0.3796738,0.1613948,0.0,0.1237843,0.3928358,-0.530229,0.072334,-0.0869507,-0.0277586,-0.1673521,0.5804956,0.1196389,0.048954,-0.3045423,0.0416685,-0.2443568,0.4518388,0.0917752,0.0295096,0.0402179,0.131898,-0.0797101,0.0758098,-0.0454613,0.2421413,-0.0218429,-0.1063784,-0.0928607,0.1650701,-0.3133074,0.3520474,-0.1857477,0.1694229,0.1614666,1.2893653,0.7076976,-0.695883,0.3597686};
    static Set<String> terms(String t){
        Set<String> out=new HashSet<>();
        Matcher m=Pattern.compile("[а-яa-z0-9]{3,}").matcher(t.toLowerCase(Locale.ROOT).replace('ё','е'));
        while(m.find())out.add(m.group().substring(0,Math.min(5,m.group().length())));
        return out;
    }
    static double overlap(Set<String> a,Set<String> b){
        int hit=0;for(String t:a)if(b.contains(t))hit++;
        return (double)hit/Math.max(1,a.size()+b.size()-hit);
    }
    static double estimate(int field,int level,String model,Review.Item item,String stem,String block){
        if(block==null||!item.original.matches("[1-4]"))return -1;
        String[] parts=block.trim().split("(?m)^[1-4]\\)\\s+",-1);
        if(parts.length!=5)return -1;
        int k=Integer.parseInt(item.original),c=item.confidence;
        String q=stem.toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("\\s+"," ").trim();
        Set<String> query=terms(q);List<Set<String>> prior=new ArrayList<>();
        int low=Integer.MAX_VALUE,high=0,len=0;
        double min=1,max=0,selected=0,pair=0;
        boolean numeric=true,collective=false;
        for(int i=1;i<=4;i++){
            String v=parts[i].trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
            if(v.isEmpty())return -1;
            Set<String> t=terms(v);
            for(Set<String> u:prior)pair=Math.max(pair,overlap(t,u));
            prior.add(t);
            double score=overlap(t,query);
            min=Math.min(min,score);max=Math.max(max,score);
            low=Math.min(low,v.length());high=Math.max(high,v.length());
            if(i==k){len=v.length();selected=score;}
            numeric&=v.matches(".*\\d.*");
            collective|=v.matches(".*(все перечисл|ничего из|ни один|оба варианта|все выш).*");
        }
        double z=W[0]+(c<85||c>100?W[1]:0)+(level>=4?W[2]:0)
            +(model.contains("mini")||model.contains("nano")?W[3]:0)
            +(model.contains("terra")||model.contains("sol")?W[4]:0);
        if(field>0&&field<=26)z+=W[4+field];
        for(int i=0;i<Risk.SIGNALS.length;i++)if(Risk.SIGNALS[i].matcher(q).find())z+=W[31+i];
        double[] last={pair,max-min,selected,high>low*3?1:0,numeric?1:0,collective?1:0,q.length()<60?1:0,len==high?1:0,len==low?1:0,c>=85&&c<90?1:0,c>=90&&c<95?1:0,c>=98&&c<=100?1:0,item.alt.isEmpty()?0:1};
        for(int i=0;i<last.length;i++)z+=last[i]*W[43+i];
        return Risk.logistic(z);
    }
}
