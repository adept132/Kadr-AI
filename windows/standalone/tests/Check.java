// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.net.*;
import java.awt.image.BufferedImage;
import java.awt.*;
import java.util.List;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import com.sun.net.httpserver.*;
import org.json.*;

public class Check implements Session.View {
    volatile JSONObject row;
    String status="";int frames;
    public void status(String s){status=s;}
    public void refresh(){}
    public void partial(String s){frames++;}
    public void show(JSONObject o,boolean notify){row=o;}
    void waitFor(java.util.function.BooleanSupplier ready)throws Exception{
        for(int i=0;i<240&&!ready.getAsBoolean();i++)Thread.sleep(100);
        if(!ready.getAsBoolean())throw new AssertionError(status);
    }
    static void image(Path file,String... lines)throws Exception{
        var img=new BufferedImage(970,310,BufferedImage.TYPE_INT_RGB);
        Graphics2D g=img.createGraphics();g.setColor(Color.WHITE);g.fillRect(0,0,970,310);
        g.setColor(Color.BLACK);g.setFont(new Font("Arial",Font.PLAIN,42));int y=68;
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        for(String s:lines){g.drawString(s,44,y);y+=74;}g.dispose();ImageIO.write(img,"png",file.toFile());
    }
    static final String answer="Ответы\n1) 25\n2) 21\n\nПояснения\n1) 17 + 8\n2) 3 × 7";
    public static void main(String[] args)throws Exception{
        if(!Check.class.desiredAssertionStatus())throw new AssertionError("enable -ea");
        System.setProperty("kadr.home",Files.createTempDirectory("kadr-isolated-").toString());
        new Check().run();
    }
    void run()throws Exception{
        var ctx=new Context();Config c=ctx.config;
        String key=UUID.randomUUID().toString();
        c.save(Provider.OPENAI,Provider.OPENAI.endpoint,"gpt-4.1-mini",c.prompt(),key);
        assert !Files.readString(ctx.preferences.file).contains(key);
        assert new Context().config.token().equals(key);
        var profile=Profiles.capture(c,true);Profiles.validate(profile);assert !profile.toString().contains(key);
        System.out.println("PASS DPAPI, profile");
        String blocked=ChatAccount.describe(ChatAccount.stage(ChatAccount.JWKS,null),403,"","text/html; charset=UTF-8","ignore\nthis");
        assert blocked.contains("ключей подписи")&&blocked.contains("прокси")&&!blocked.contains("ignore");
        String permission=ChatAccount.describe(ChatAccount.stage(ChatAccount.API+"/models",null),403,"subscription_sharing_user_not_eligible","application/json","req_abc1234");
        assert permission.contains("рабочего пространства")&&permission.contains("req_abc1234")&&!permission.contains("заново");
        assert !ChatAccount.stage(ChatAccount.TOKEN,"grant_type=authorization_code").equals(ChatAccount.stage(ChatAccount.TOKEN,"grant_type=refresh_token"));
        assert !ChatAccount.describe("Вход",403,"untrusted_value","application/json",null).contains("untrusted_value");
        try(var login=new ChatAccount.Login(c)){
            assert login.callback("GET /auth/callback?code=fake&state=incorrect HTTP/1.1")==null;
            assert login.callback("GET /auth/callback?code=fake&state="+login.state+" HTTP/1.1").get("code").equals("fake");
        }
        System.out.println("PASS ChatGPT stages, 403 diagnostics, callback state, redaction");
        Path input=Files.createDirectory(Context.HOME.resolve("test"));
        Path image=input.resolve("old.png");image(image,"Задание 1. Сколько будет 17 + 8?","Задание 2. Сколько будет 3 × 7?");
        HttpServer api=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var requests=new java.util.concurrent.CopyOnWriteArrayList<String>();
        api.createContext("/v1/chat/completions",ex->{
            String payload=new String(ex.getRequestBody().readAllBytes(),"UTF-8");requests.add(payload);
            String response=payload.contains("Новый вопрос")?"7 + 7 + 7 = 21":answer;
            boolean stream=payload.contains("\"stream\":true");
            String body="";
            if(stream){
                for(String part:List.of(response.substring(0,3),response.substring(3))){
                    body+="data: {\"choices\":[{\"delta\":{\"content\":"+JSONObject.quote(part)+"}}]}\n\n";
                }
                body+="data: {\"choices\":[],\"usage\":{\"prompt_tokens\":100,\"completion_tokens\":15}}\n\ndata: [DONE]\n\n";
            }else body="{\"choices\":[{\"message\":{\"content\":"+JSONObject.quote(response)+"}}],\"usage\":{\"prompt_tokens\":100,\"completion_tokens\":15}}";
            byte[] bytes=body.getBytes("UTF-8");ex.getResponseHeaders().add("Content-Type",stream?"text/event-stream":"application/json");
            ex.sendResponseHeaders(200,bytes.length);ex.getResponseBody().write(bytes);ex.close();
        });
        api.start();
        try(var session=new Session(ctx,this)){
            assert c.local();
            String recognized=new Ocr().read(ctx,Bitmap.open(new Uri(image),3200));
            assert LocalMath.page(recognized).equals("1) 25\n2) 21"):recognized;
            System.out.println("PASS two synthetic calculations from OCR");
            session.start(input);Thread.sleep(1300);assert row==null;
            image(input.resolve("first.png"),"Задание 4. Математика","Найдите значение выражения,","если");
            waitFor(session::held);assert row==null;
            image(input.resolve("second.png"),"Продолжение задания","выражение имеет вид","32 + 17 = ?");
            waitFor(()->row!=null);assert row.getJSONArray("images").length()==2:row;
            assert row.optString("answer").contains("если");assert requests.isEmpty();session.stop("ok");
            System.out.println("PASS Windows OCR, folder baseline, auto join, local privacy");
            Path eq=input.resolve("equation.png");
            image(eq,"17 + 8 = 9");String check=new Ocr().read(ctx,Bitmap.open(new Uri(eq),3200));
            assert !check.contains("?"):check;
            image(eq,"17 + 8 = ?");check=new Ocr().read(ctx,Bitmap.open(new Uri(eq),3200));
            assert LocalMath.page(check).contains("25"):check;
            System.out.println("PASS OCR punctuation and real digit");
            c.save(Provider.LOCAL,"http://127.0.0.1:"+api.getAddress().getPort()+"/v1/chat/completions","test",c.prompt(),"");
            c.prefs.edit().putBoolean("local",false).putBoolean("stream",true).apply();
            row=null;session.manual(List.of(new Uri(image)));waitFor(()->row!=null);
            assert row.getString("answer").contains("21"):row;assert frames>0;
            assert row.getInt("input")==100;
            assert requests.get(0).contains("image_url");
            var previous=row;long id=row.getLong("id");
            Files.delete(image);
            c.prefs.edit().putBoolean("stream",false).apply();
            session.ask(id,"2","Объясни сложением");waitFor(()->previous!=row);
            assert TaskFlow.turns(row,"2").length()==1;
            assert TaskFlow.turns(new Context().history.read(id).get(0),"1").length()==0;
            assert !requests.get(1).contains("1) 25");assert requests.get(1).contains("image_url");
            assert row.getInt("input")==200;
            ctx.history.rate(id,false,0,1);
            System.out.println("PASS local HTTP fixture, SSE, chat, persisted screenshots, usage, ratings");
            int n=requests.size();row=null;
            c.prefs.edit().putBoolean("textOnly",true).apply();
            session.manual(List.of(new Uri(input.resolve("second.png"))));waitFor(()->row!=null);
            assert !requests.get(n).contains("image_url");assert requests.get(n).contains("выражение");
            System.out.println("PASS text only");
            var target=new Plan.Target(Provider.LOCAL,"second",c.url());row=null;
            c.prefs.edit().putString("second",target.encode()).putString("strategy","compare").apply();
            session.manual(List.of(new Uri(eq)));waitFor(()->row!=null);
            assert row.getJSONArray("runs").length()==2:row;
            System.out.println("PASS compare");
            c.prefs.edit().putString("strategy","one").apply();n=requests.size()-1;
            row=null;c.prefs.edit().putString("budget","0.000001").putString(c.rateKey(),"1/4").apply();
            session.manual(List.of(new Uri(input.resolve("first.png"))));waitFor(()->row!=null);
            assert !row.getString("error").isEmpty()&&requests.size()==n+1;
            System.out.println("PASS budget stop");
            String uuid=UUID.randomUUID().toString();var library=new Library(ctx,uuid);
            var note=Context.HOME.resolve("lecture.txt");
            Files.writeString(note,"Физика. Период колебаний маятника определяется длиной нити. Амплитуда колебаний мала.");
            assert library.add(note.toFile(),s->{})>0;
            assert Semantic.vector(ctx,"маятник")!=null;
            assert !library.search("период колебаний маятника").isEmpty();
            System.out.println("PASS ONNX, library search");
            for(String ext:List.of("docx","pptx","xlsx")){
                var path=Context.HOME.resolve("sample."+ext);
                String element=switch(ext){case "docx"->"word/document.xml";case "pptx"->"ppt/slides/slide1.xml";default->"xl/worksheets/sheet1.xml";};
                try(var zip=new java.util.zip.ZipOutputStream(Files.newOutputStream(path))){
                    zip.putNextEntry(new java.util.zip.ZipEntry(element));zip.write("<p><t>Учебный тест</t></p>".getBytes("UTF-8"));zip.closeEntry();
                }
                assert library.add(path.toFile(),s->{})>0;
            }
            String page=library.page("sample.pptx · слайд 1");assert page.contains("Учебный тест"):page;
            System.out.println("PASS synthetic DOCX, PPTX, XLSX blocks");
            c.prefs.edit().putString("strategy","smart").putInt("smartMode",Smart.FREE).apply();
            JSONObject settings=Profiles.capture(c,false);c.prefs.edit().putString("strategy","one").apply();
            Profiles.apply(c,settings,false);assert c.smart()&&c.smartMode()==Smart.FREE;
            Profiles.apply(c,profile,true);assert c.route().equals("one")&&c.token().equals(key);
            System.out.println("PASS roundtrip settings and protected key");
            ctx.history.clear();assert new Context().history.read(0).isEmpty();
        }finally{api.stop(0);}
    }
}
