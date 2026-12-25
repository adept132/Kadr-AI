// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.util.*;
import org.json.*;

final class Smart {
    static final int BALANCE=0, FAST=1, ACCURATE=2, LOW=3, FREE=4;
    static boolean canForce(Config c){
        return c.smart()&&c.smartMode()==BALANCE&&c.reviewLimit()>0
            &&(paid(c)||subscription(c)&&gemini(c));
    }
    static String[] modes() { return new String[]{Words.balanced(),Words.speed(),Words.accuracy(),Words.economy(),Words.freeOnDeviceOnly()}; }
    static final String FLASH="gemini-3.1-flash-lite";
    static boolean paid(Config c){return c.smartMode()!=FREE&&c.enabled("smartPaid")&&c.hasKey(Provider.OPENAI);}
    static boolean gemini(Config c){return c.smartMode()!=FREE&&c.enabled("smartGemini")&&c.hasKey(Provider.GEMINI);}
    static boolean subscription(Config c){
        return c.smartMode()!=FREE&&c.enabled("smartChat")&&c.prefs.contains("chat.secret")&&!c.chatModel().isEmpty();
    }
    static String sources(Config c){
        List<String> list=new ArrayList<>();
        if(gemini(c))list.add("Gemini · "+FLASH);
        if(paid(c))list.add("OpenAI API");
        if(subscription(c))list.add("ChatGPT · "+c.chatModel());
        return list.isEmpty()?Words.onDeviceOnly():String.join(", ",list);
    }
    static String model(int mode,int field,int level,boolean complex,List<JSONObject> history,String category){
        String base=Review.primary(field,level);
        if(mode==LOW)return Review.LUNA;
        if(mode==ACCURATE&&complex&&base.equals(Review.LUNA))return Review.TERRA;
        if(mode!=FAST&&mode!=BALANCE)return base;
        String best=mode==FAST?StudyRoute.MINI:base;
        double max=-Double.MAX_VALUE;
        for(String name:new String[]{Review.LUNA,StudyRoute.MINI,Review.TERRA,Review.SOL}){
            int votes=0,yes=0,n=0;double time=0;
            for(JSONObject row:history){
                if(!row.optString("category").equals(category))continue;
                JSONArray runs=row.optJSONArray("runs");if(runs==null)continue;
                for(int i=0;i<runs.length();i++){
                    JSONObject r=runs.optJSONObject(i);
                    if(r==null||!r.optString("model").equals("OpenAI · "+name)||!r.optString("error").isEmpty()||!Words.response().equals(r.optString("role")))continue;
                    if(r.optInt("rating")!=0){votes++;if(r.optInt("rating")==1)yes++;}
                    n++;time+=r.optLong("ms");
                }
            }
            if(n<5||mode==BALANCE&&(votes<10||yes<.90*votes))continue;
            double score=mode==FAST?-time/n:(yes+1.0)/(votes+2)-Math.min(.04,time/n/250000);
            if(score>max){best=name;max=score;}
        }
        return best;
    }
    static List<Plan.Target> candidates(Config c,String model){
        return candidates(c,model,false);
    }
    static List<Plan.Target> candidates(Config c,String model,boolean terraFirst){
        List<Plan.Target> v=new ArrayList<>();
        if(c.smartMode()==FREE)return v;
        if(gemini(c)){
            String flash=c.automatic(Provider.GEMINI,FLASH);
            if(!flash.isEmpty())v.add(new Plan.Target(Provider.GEMINI,flash,Provider.GEMINI.endpoint));
        }
        if(paid(c)){
            model=c.automatic(Provider.OPENAI,model);
            if(model.isEmpty())return v;
            Plan.Target main=new Plan.Target(Provider.OPENAI,model,Provider.OPENAI.endpoint);
            if(terraFirst||c.smartMode()==FAST||c.smartMode()==ACCURATE)v.add(0,main);else v.add(main);
            if(!Review.LUNA.equals(model)&&c.allowed(Provider.OPENAI,Review.LUNA,true)
                    &&ModelPolicy.costsNoMore(c.tariff(Provider.OPENAI,model),c.tariff(Provider.OPENAI,Review.LUNA)))v.add(new Plan.Target(Provider.OPENAI,Review.LUNA,Provider.OPENAI.endpoint));
        }
        return v;
    }
    static Plan.Target check(Config c,String name,String first,int pass){
        if(c.smart()){
            if(pass==0&&subscription(c)&&!first.equals(c.chatModel()))
                return new Plan.Target(Provider.OPENAI,c.chatModel(),ChatAccount.API+"/responses");
            if(!paid(c))return null;
        }
        String available=c.automatic(Provider.OPENAI,name);
        return available.isEmpty()?null:new Plan.Target(Provider.OPENAI,available,Provider.OPENAI.endpoint);
    }
    static String cacheKey(List<String> images,String... parts)throws Exception{
        java.security.MessageDigest h=java.security.MessageDigest.getInstance("SHA-256");
        for(String s:parts){
            byte[] b=s.getBytes("UTF-8");
            h.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array());h.update(b);
        }
        for(String s:images){h.update((byte)0);h.update(s.getBytes("US-ASCII"));}
        return Base64.getEncoder().encodeToString(h.digest());
    }
    static JSONObject cached(List<JSONObject> rows,String key){
        for(JSONObject row:rows){
            if(!key.equals(row.optString("cacheKey"))||row.optBoolean("reused"))continue;
            if(!row.optString("error").isEmpty()||row.optString("answer").isEmpty()||row.optString("answer").contains("⚠"))return null;
            for(String group:new String[]{"reviews","runs"}){
                JSONArray items=row.optJSONArray(group);
                if(items==null)continue;
                for(int j=0;j<items.length();j++){
                    JSONObject i=items.optJSONObject(j);
                    if(i==null||i.optInt("rating")==-1||!i.optString("error").isEmpty())return null;
                }
            }
            return row;
        }
        return null;
    }
}
