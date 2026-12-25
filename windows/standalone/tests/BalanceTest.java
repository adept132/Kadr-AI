// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;

// Only this test process uses the in-memory HTTP responder.
public class BalanceTest {
    static final List<String> models=new ArrayList<>();
    static String phrase, russian;
    static int confidence;
    static boolean lowOverride, auditFixture, skippedFixture;
    static HttpURLConnection fixture(URL url){
        return new HttpURLConnection(url){
            final ByteArrayOutputStream request=new ByteArrayOutputStream();
            public void connect(){}
            public void disconnect(){}
            public boolean usingProxy(){return false;}
            public OutputStream getOutputStream(){return request;}
            public int getResponseCode(){return 200;}
            public InputStream getInputStream(){
                JSONObject body=new JSONObject(request.toString(StandardCharsets.UTF_8));
                models.add(body.getString("model"));
                String label=body.toString().contains("3) Paris")?"3":"1";
                JSONArray row=new JSONArray().put("1").put(models.size()==1?phrase:"Paris").put(label).put(models.size()==1?confidence:99).put(true);
                if(auditFixture){
                    if(models.size()<3)row=new JSONArray().put("1").put("1").put(79).put(true).put("2");
                    else row=new JSONArray().put("1").put("Париж").put("1").put(99).put(true);
                }
                if(skippedFixture)row=new JSONArray().put(models.size()==1?"1":"2").put("1").put(99).put(true);
                String content=new JSONObject().put("tasks",new JSONArray().put(row)).toString();
                JSONObject reply=new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content",content))))
                    .put("usage",new JSONObject().put("prompt_tokens",120).put("completion_tokens",30));
                return new ByteArrayInputStream(reply.toString().getBytes(StandardCharsets.UTF_8));
            }
        };
    }
    static History.Attempt solve(Config c,boolean force,String quote)throws Exception{
        phrase=quote;confidence=(force&&!lowOverride)||quote.equals("London")?99:65;models.clear();
        var a=new History.Attempt(new Uri(Path.of("example.png")),-1,SystemClock.elapsedRealtime());
        a.manual=true;a.forceReview=force;
        Prepared p=new Prepared();
        p.text="1. Which city is the capital of France?\n1) Paris\n2) London\n3) Berlin\n4) Madrid";
        if(russian!=null)p.text=russian;
        if(skippedFixture)p.images.add("AA==");
        Engine engine=new Engine();
        try{a.answer=engine.query(p,a,c,s->{});}
        finally{engine.cancel();}
        assert models.get(0).equals(Review.TERRA):models;
        return a;
    }
    public static void main(String[] args)throws Exception{
        System.setProperty("kadr.home",Files.createTempDirectory("kadr-balance-").toString());
        URL.setURLStreamHandlerFactory(proto->!proto.equals("https")?null:new URLStreamHandler(){
            protected URLConnection openConnection(URL url){return fixture(url);}
        });
        Words.select(2,Locale.ENGLISH);
        var c=new Context().config;
        c.save(Provider.OPENAI,Provider.OPENAI.endpoint,Review.TERRA,c.prompt(),UUID.randomUUID().toString());
        c.prefs.edit().putString("strategy","smart").putBoolean("smartPaid",true).putInt("smartMode",Smart.BALANCE)
            .putInt("format",1).putBoolean("stream",false).putString("reviewLimit","0.07").apply();
        assert Smart.canForce(c);
        var weak=solve(c,false,"Paris");
        assert weak.runs.length()==1&&weak.reviews.length()==1:weak.runs;
        var conflict=solve(c,false,"London");
        assert conflict.reviews.getJSONObject(0).getBoolean("labelConflict");
        assert models.equals(List.of(Review.TERRA,Review.LUNA)):models;
        var forced=solve(c,true,"Paris");
        assert forced.runs.length()==2&&models.equals(List.of(Review.TERRA,Review.LUNA)):models;
        lowOverride=true;
        assert solve(c,true,"Paris").runs.length()==2:models;
        assert solve(c,false,"Paris").runs.length()==1;
        c.prefs.edit().putString("reviewLimit","0").apply();
        assert !Smart.canForce(c);
        assert solve(c,false,"London").runs.length()==1;
        Words.select(1,Locale.forLanguageTag("ru-RU"));
        russian="География / Вуз\n1. Какой город является столицей Франции?\n1) Париж\n2) Лондон\nЗ) Берлин\n4) Мадрид";
        assert solve(c,false,"London").runs.length()==1;
        c.prefs.edit().putString("reviewLimit","0.07").apply();
        assert solve(c,false,"London").runs.length()==1:models;
        solve(c,false,"Paris");
        assert models.equals(List.of(Review.TERRA,Review.LUNA)):models;
        russian=russian.replace("Вуз","Старшая школа");
        assert solve(c,false,"London").runs.length()==1:models;
        String original=russian;
        skippedFixture=true;
        russian+="\n2. Газ, необходимый для дыхания человека:\n1)\n2)\n3)\n4)\nКислород\nАзот\nМетан\nГелий";
        var skipped=solve(c,false,"London");
        assert skipped.reviews.length()==2:skipped.reviews;
        var recovered=skipped.reviews.getJSONObject(1);
        assert models.size()==3&&!models.get(1).equals(models.get(2)):models;
        assert recovered.getBoolean("recheck")&&recovered.getBoolean("complete")&&recovered.getString("after").equals("1"):recovered;
        System.out.println("PASS skipped question recovered by two independent checks");
        skippedFixture=false;
        russian=original.replace("является","не является");
        solve(c,false,"London");
        assert models.equals(List.of(Review.TERRA,Review.LUNA)):models;
        Prepared course=new Prepared();
        course.mode=1;
        String first="Финансовый рынок ценные бумаги эмиссия биржа";
        String second="История литературы и поэзии";
        course.context="[A]\n"+first+"\n[B]\n"+second;
        course.courseHits.add(new Search.Hit("A",first,1));
        course.courseHits.add(new Search.Hit("B",second,1));
        var blocks=Map.of("1",first);
        String review=course.reviewPrompt(c,List.of("1"),blocks);
        assert review.contains(first)&&!review.contains(second);
        course.mode=2;
        assert course.reviewPrompt(c,List.of("1"),blocks).contains(second);
        auditFixture=true;
        var audit=solve(c,false,"London");
        assert models.equals(List.of(Review.TERRA,Review.LUNA,Review.SOL)):models;
        var checked=audit.reviews.getJSONObject(0);
        assert checked.getBoolean("auditAgreement")&&checked.getBoolean("judged");
        assert checked.getString("status").equals(Words.agreementChecked());
        c.prefs.edit().putString("reviewLimit","0.01").apply();
        assert solve(c,false,"London").runs.length()==2:models;
        System.out.println("PASS consensus audit and spending cap");
        System.out.println("PASS Russian school, university, exception and review budget");
        System.out.println("PASS English balance, contradiction, manual override, review budget");
    }
}
