// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.*;
import javax.imageio.ImageIO;
import com.sun.net.httpserver.HttpServer;
import org.json.JSONObject;

public class MonitorTest extends Check {
    static class Feed implements ClipboardFeed {
        Consumer<byte[]> image;
        Runnable disconnected;
        boolean closed;
        public void listen(Consumer<byte[]> sink,Consumer<String> warning,Runnable lost){
            image=sink;disconnected=lost;
        }
        public void close(){closed=true;}
    }
    int results;
    public void show(JSONObject o,boolean notify){results++;super.show(o,notify);}
    static void protocol(byte[] png)throws Exception{
        var packet=new ByteArrayOutputStream();
        var out=new DataOutputStream(packet);
        for(int n:new int[]{-1,-2,png.length})out.writeInt(Integer.reverseBytes(n));
        out.write(png);out.writeInt(Integer.reverseBytes(WindowsFeed.MAX+1));
        var in=new DataInputStream(new ByteArrayInputStream(packet.toByteArray()));
        var images=new ArrayList<byte[]>();var warnings=new ArrayList<String>();
        for(int n=0;n<3;n++)WindowsFeed.receive(in,images::add,warnings::add);
        assert warnings.size()==2&&images.size()==1&&Arrays.equals(png,images.get(0));
        try{WindowsFeed.receive(in,images::add,warnings::add);throw new AssertionError();}
        catch(IOException expected){}
    }
    static long staged()throws Exception{
        try(var files=Files.list(Context.HOME.resolve("scratch"))){return files.count();}
    }
    public static void main(String[] args)throws Exception{
        System.setProperty("kadr.home",Files.createTempDirectory("kadr-monitor-").toString());
        new MonitorTest().monitor();
    }
    void monitor()throws Exception{
        var ctx=new Context();var c=ctx.config;Files.createDirectories(Context.HOME.resolve("scratch"));
        assert MonitorSource.get(c)==MonitorSource.FOLDER;
        c.prefs.edit().putString("monitorSource","unknown").apply();
        assert MonitorSource.get(c)==MonitorSource.FOLDER;
        var folder=Files.createDirectory(Context.HOME.resolve("shots"));
        Path a=folder.resolve("old.png"),b=Context.HOME.resolve("b.png");
        image(a,"Задание 1. Сколько будет 17 + 8?");
        image(b,"Задание 2. Сколько будет 17 + 9?");
        byte[] first=Files.readAllBytes(a),second=Files.readAllBytes(b);
        protocol(first);
        var feeds=new ArrayList<Feed>();
        AtomicInteger calls=new AtomicInteger();
        var reply=new java.util.concurrent.atomic.AtomicReference<>("25");
        var request=new java.util.concurrent.atomic.AtomicReference<>("");
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/v1/chat/completions",ex->{
            calls.incrementAndGet();request.set(new String(ex.getRequestBody().readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
            byte[] body=("{\"choices\":[{\"message\":{\"content\":"+JSONObject.quote(reply.get())+"}}]}").getBytes(java.nio.charset.StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200,body.length);ex.getResponseBody().write(body);ex.close();
        });server.start();
        try(var session=new Session(ctx,this,()->{var f=new Feed();feeds.add(f);return f;})){
            session.start(folder);assert feeds.isEmpty();session.stop("ok");
            c.prefs.edit().putString("monitorSource","CLIPBOARD").putBoolean("autoSeries",false).putInt("batch",1).apply();
            session.start(null);var feed=feeds.get(0);
            Files.copy(b,folder.resolve("ignored.png"));
            feed.image.accept(first);feed.image.accept(first);
            waitFor(()->session.busy.get()==0);Thread.sleep(1100);
            assert results==1&&row.optString("answer").contains("17 + 8"):status;
            assert staged()==0&&Files.exists(Path.of(row.getString("uri")));
            session.stop("ok");assert feed.closed;
            System.out.println("PASS clipboard frames, warnings, folder isolation, dedup, cleanup and persisted image");
            c.prefs.edit().putString("monitorSource","BOTH").putInt("batch",2).apply();
            session.start(folder);Feed both=feeds.get(1);
            feed.image.accept(second);feed.disconnected.run();assert session.watching;
            both.image.accept(first);
            var bmp=folder.resolve("duplicate.bmp");
            assert ImageIO.write(ImageIO.read(a.toFile()),"bmp",bmp.toFile());
            Thread.sleep(1600);waitFor(()->session.busy.get()==0);
            assert session.waiting==1&&staged()==0&&results==1:status;
            Files.copy(b,folder.resolve("added.png"));waitFor(()->session.busy.get()==0&&results==2);
            assert row.getJSONArray("images").length()==2&&staged()==0:status;
            both.image.accept(second);waitFor(()->session.busy.get()==0);
            assert session.waiting==0&&staged()==0;
            session.stop("ok");
            System.out.println("PASS mixed fixed series, identical BMP/PNG in either order, stale callbacks");
            Path start=Context.HOME.resolve("cut.png");
            image(start,"Задание 4. Математика","Найдите значение выражения,","если");
            c.prefs.edit().putBoolean("autoSeries",true).apply();
            session.start(folder);Feed auto=feeds.get(2);
            auto.image.accept(Files.readAllBytes(start));waitFor(()->session.held()&&session.busy.get()==0);
            assert staged()==0;
            image(folder.resolve("end.png"),"Продолжение задания","выражение имеет вид","32 + 17 = ?");
            waitFor(()->results==3&&session.busy.get()==0);
            assert row.getJSONArray("images").length()==2&&staged()==0:status;
            auto.disconnected.run();assert auto.closed&&!session.watching;
            session.start(folder);Feed reset=feeds.get(3);
            reset.image.accept(Files.readAllBytes(start));waitFor(()->session.held()&&session.busy.get()==0);
            session.stop("ok");session.queue.submit(()->{}).get();assert staged()==0;
            System.out.println("PASS joined continuation across sources, unexpected disconnect and cancellation");
            c.save(Provider.LOCAL,"http://127.0.0.1:"+server.getAddress().getPort()+"/v1/chat/completions","test",c.prompt(),"");
            c.prefs.edit().putBoolean("local",false).putBoolean("stream",false).putBoolean("autoSeries",false).putInt("batch",1).apply();
            session.start(folder);Feed remote=feeds.get(4);
            var noTask=Context.HOME.resolve("empty.png");image(noTask,"Доброе утро");
            remote.image.accept(Files.readAllBytes(noTask));waitFor(()->session.busy.get()==0);
            assert row.optBoolean("skipped")&&calls.get()==0:status;
            assert row.optString("model").equals("Фильтр на устройстве")&&row.optString("error").contains("Без фильтра");
            Files.copy(a,folder.resolve("copy.png"));remote.image.accept(first);
            waitFor(()->calls.get()==1&&session.busy.get()==0);Thread.sleep(1400);
            assert calls.get()==1&&results==5&&staged()==0:status;
            System.out.println("PASS non-task skipped, one local HTTP request for two sources");
            session.stop("new");
            c.prefs.edit().putBoolean("autoSeries",true).putString("monitorSource","CLIPBOARD").apply();
            session.start(null);Feed autoFeed=feeds.get(5);
            String refusal="Ответы\n16-11а) Не хватает данных\n16-11б) Не хватает данных\n\nПояснения\nДля вычисления вероятности нужно знать среднеквадратическое отклонение.";
            reply.set(refusal);
            String[] lines={
                "16-11. Автомат штампует детали. Контролируемая длина",
                "детали X, которая распределена нормально с математическим",
                "ожиданием (проектная длина), равным 50 мм. Фактически длина",
                "изготовленных деталей не менее 32 мм и не более 68 мм. Найти",
                "вероятность того, что длина наудачу взятой детали: а) больше 55",
                "мм; б) меньше 40 мм."};
            String text=String.join("\n",lines);
            assert !TaskFlow.cut(text);
            String r=NormalBounds.estimate(text,refusal);
            assert r.contains("20,23 %")&&r.contains("4,78 %")&&r.contains("6 мм"):r;
            assert NormalBounds.estimate(text.replace("32 мм","30 мм"),refusal).isEmpty();
            assert NormalBounds.estimate(text.replace("32 мм","32 см"),refusal).isEmpty();
            assert NormalBounds.estimate(text.replace("Фактически","По выборке"),refusal).isEmpty();
            assert NormalBounds.estimate(text.replace("больше 55","больше 50"),refusal).contains("50,00 %");
            assert NormalBounds.estimate(text,"Вероятность равна 0,2023").isEmpty();
            assert NormalBounds.estimate(text,refusal+" Условие обрезано").isEmpty();
            assert NormalBounds.estimate(text+" 16-12. Найдите ответ.",refusal).isEmpty();
            assert Math.abs(NormalBounds.upper(5.0/6)-0.20232838096364303)<1e-9;
            assert Math.abs(NormalBounds.upper(10.0/6)-0.0477903522728147)<1e-9;
            var img=new java.awt.image.BufferedImage(1570,420,java.awt.image.BufferedImage.TYPE_INT_RGB);
            var graphics=img.createGraphics();
            graphics.setColor(java.awt.Color.WHITE);graphics.fillRect(0,0,img.getWidth(),img.getHeight());
            graphics.setColor(java.awt.Color.BLACK);graphics.setFont(new java.awt.Font("Times New Roman",0,44));
            int y=60;for(String line:lines){graphics.drawString(line,20,y);y+=62;}graphics.dispose();
            var buf=new ByteArrayOutputStream();ImageIO.write(img,"png",buf);
            String ocr=new Ocr().read(ctx,new Bitmap(img));
            autoFeed.image.accept(buf.toByteArray());waitFor(()->session.canForce()&&session.busy.get()==0);
            session.force(true);waitFor(()->session.busy.get()==0);
            assert !session.held()&&calls.get()==2&&results==6:status+" "+ocr;
            assert request.get().contains("трёх сигм")&&request.get().contains("обрыве"):ocr;
            assert row.getString("answer").contains("20,23 %")&&row.getString("answer").contains("4,78 %"):ocr+" "+row.getString("answer");
            assert row.getString("answer").contains("допущения")&&staged()==0;
            assert row.getJSONArray("runs").getJSONObject(0).getString("answer").contains("Не хватает данных");
            assert TaskFlow.topics(row).get("16-11а").contains("20,23");
            assert TaskFlow.topics(row).get("16-11б").contains("4,78");
            System.out.println("PASS 16-11 synthetic image, OCR, ambiguous parameter, conditional tails and no extra request");
            reply.set("Недостаточно данных. Обрезаны варианты ответа.");
            autoFeed.image.accept(first);waitFor(()->session.canForce()&&session.busy.get()==0);
            session.force(true);waitFor(()->session.busy.get()==0);
            assert !session.held()&&calls.get()==3&&staged()==0:status;
            System.out.println("PASS provider abstention cannot silently resend an old batch");
            reply.set("Не хватает данных. Не задано ускорение.");
            autoFeed.image.accept(second);waitFor(()->session.canForce()&&session.busy.get()==0);
            session.force(true);waitFor(()->session.busy.get()==0);
            assert !session.held()&&calls.get()==4&&row.getString("answer").contains("ускорение")&&staged()==0:status;
            session.stop("end");
            reply.set(refusal);
            var manual=Context.HOME.resolve("manual-normal.png");Files.write(manual,buf.toByteArray());
            session.manual(List.of(new Uri(manual)));waitFor(()->session.busy.get()==0);
            assert calls.get()==5&&row.getString("answer").contains("20,23 %")&&!session.held():status;
            System.out.println("PASS full but underdetermined problem, manual retry, original response in details");
            session.start(null);Feed tests=feeds.get(6);
            reply.set("Ответ принят");
            var cutPage=Context.HOME.resolve("short.png");image(cutPage,"Часть фразы, если");
            byte[] cut=Files.readAllBytes(cutPage);
            tests.image.accept(cut);waitFor(()->session.busy.get()==0);
            assert session.canForce()&&session.heldImage()!=null&&session.heldImage().count()==1:status;
            var before=session.heldImage();
            tests.image.accept(cut);waitFor(()->session.busy.get()==0);
            assert session.heldImage()==before&&calls.get()==5&&staged()==0:status;
            session.force(false);waitFor(()->session.busy.get()==0);
            assert staged()==0&&!session.held();
            tests.image.accept(cut);waitFor(()->session.busy.get()==0);
            assert session.canForce()&&session.heldImage()!=before:status;
            session.force(true);waitFor(()->session.busy.get()==0);
            assert calls.get()==6&&!session.held()&&staged()==0:status;
            System.out.println("PASS held preview, duplicate, reset and immediate retake, explicit solve bypass");
            tests.image.accept(first);waitFor(()->session.held()&&session.busy.get()==0);
            Thread.sleep(5000);
            tests.image.accept(second);waitFor(()->calls.get()==7&&session.held()&&session.busy.get()==0);
            assert row.getJSONArray("images").length()==1:status;
            Thread.sleep(5400);
            assert calls.get()==7&&session.held():status;
            waitFor(()->calls.get()==8&&!session.held()&&session.busy.get()==0);
            assert row.getJSONArray("images").length()==1&&staged()==0:status;
            assert request.get().contains("image_url")&&!row.optBoolean("skipped");
            System.out.println("PASS two independent tasks 5s apart sent separately");
            for(int i=0;i<5;i++){
                var extra=Context.HOME.resolve("test"+i+".png");
                image(extra,i==0?"Вычислите сумму всех значений:":"Продолжение задания","Значение "+i+" равно "+(i+15));
                tests.image.accept(Files.readAllBytes(extra));
            }
            waitFor(()->session.busy.get()==0);
            assert calls.get()==9&&!session.held()&&row.getJSONArray("images").length()==5:status;
            System.out.println("PASS fifth image flushes exactly once");
        }finally{server.stop(0);}
        assert feeds.get(6).closed;
    }
}
