// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.file.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.zip.*;
import org.json.*;

public class P1Check extends Check {
    public static void main(String[] args)throws Exception{
        System.setProperty("kadr.home",Files.createTempDirectory("kadr-acceptance-").toString());
        new P1Check().runP1();
    }
    private static void rejected(Runnable r){
        try{r.run();throw new AssertionError();}catch(IllegalArgumentException ok){}
    }
    private static void release(Config c)throws Exception{
        assert !Releases.due(c);
        assert Releases.repo("https://github.com/user/project/releases").equals("user/project");
        rejected(()->Releases.required(""));rejected(()->Releases.repo("x/../path"));
        rejected(()->Releases.repo("https://github.com.evil.example/a/b"));
        int dot=Releases.VERSION.lastIndexOf('.');
        String next=Releases.VERSION.substring(0,dot+1)+(Integer.parseInt(Releases.VERSION.substring(dot+1))+1);
        assert !Releases.newer(Releases.VERSION)&&Releases.newer(next)&&!Releases.newer(next+"-beta");
        c.prefs.edit().putString("updateRepo","user/project").putBoolean("updateAuto",true).apply();
        assert Releases.due(c)&&!Releases.due(c);
        for(boolean win:new boolean[]{false,true}){
            String name=win?"Kadr-Windows-"+next+"-x64.zip":"Kadr-AI-"+next+".apk";
            JSONObject item=new JSONObject().put("name",name).put("size",3)
                .put("digest","sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad")
                .put("browser_download_url","https://github.com/user/project/releases/download/v"+next+"/"+name);
            var fixture=new JSONObject().put("tag_name","v"+next).put("assets",new JSONArray().put(item));
            var release=Releases.parse("user/project",fixture,win);
            assert release!=null&&release.name.equals(name);
            if(!win){
                try {Releases.parse("user/project",fixture,false,true);throw new AssertionError();}catch(IOException expected){}
                String test="Kadr-AI-Test-"+next+".apk";
                var trial=new JSONObject(item.toString()).put("name",test)
                        .put("browser_download_url",item.getString("browser_download_url").replace(name,test));
                fixture.put("assets",new JSONArray().put(trial));
                assert Releases.parse("user/project",fixture,false,true).name.equals(test);
                try {Releases.parse("user/project",fixture,false);throw new AssertionError();}catch(IOException expected){}
                fixture.put("assets",new JSONArray().put(item));
            }
            File dest=Context.HOME.resolve(name).toFile();
            try{release.verify(new ByteArrayInputStream("xyz".getBytes()),dest);throw new AssertionError();}catch(IOException ok){assert !dest.exists();}
            release.verify(new ByteArrayInputStream("abc".getBytes()),dest);assert dest.length()==3;
            assert Releases.parse("user/project",fixture.put("prerelease",true),win)==null;
            item.put("browser_download_url","https://example.org/"+name);
            try{Releases.parse("user/project",fixture.put("prerelease",false),win);throw new AssertionError();}catch(IOException expected){}
        }
        Path dir=Files.createDirectory(Context.HOME.resolve("unpack"));
        for(String name:List.of("../outside","Kadr-Windows-3.4.4/Kadr.exe")){
            Path zip=dir.resolve("example.zip");
            try(var z=new ZipOutputStream(Files.newOutputStream(zip))){z.putNextEntry(new ZipEntry(name));z.write(1);}
            if(name.startsWith(".")){
                try{Guide.unpack(zip,dir,"3.4.4");throw new AssertionError();}catch(IOException ok){assert !Files.exists(Context.HOME.resolve("outside"));}
            }else assert Files.exists(Guide.unpack(zip,dir,"3.4.4").resolve("Kadr.exe"));
        }
        System.out.println("PASS release fixtures, versions, daily interval, digests, origin and portable archive");
    }
    void runP1()throws Exception{
        var ctx=new Context();Config c=ctx.config;
        release(c);
        assert Protection.solution("17 + 8").contains("25"):Protection.solution("17 + 8");
        assert Protection.solution("2x + 4 = 10").contains("3");
        assert Protection.risk("Сколько будет 17 + 8?").isEmpty();
        for(String s:List.of("4111 1111 1111 1111","Код подтверждения: 123456","Password: example","CVV 000","API-ключ: example"))
            assert !Protection.risk(s).isEmpty():s;
        System.out.println("PASS local demo and synthetic sensitive text");
        Path p=Context.HOME.resolve("math.png"),sensitive=Context.HOME.resolve("sensitive.png");
        image(p,"Задание 1. Сколько будет 17 + 8?");
        image(sensitive,"4111 1111 1111 1111","Сколько будет 2 + 2?");
        AtomicInteger calls=new AtomicInteger();AtomicReference<String> body=new AtomicReference<>();
        CountDownLatch started=new CountDownLatch(1),release=new CountDownLatch(1);
        var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.createContext("/v1/chat/completions",ex->{
            try{
                int i=calls.incrementAndGet();body.set(new String(ex.getRequestBody().readAllBytes()));
                if(i==3){started.countDown();try{release.await(10,TimeUnit.SECONDS);}catch(InterruptedException ignored){}}
                byte[] bytes=("{\"choices\":[{\"message\":{\"content\":\""+i+"\"}}]}").getBytes();
                ex.sendResponseHeaders(200,bytes.length);ex.getResponseBody().write(bytes);
            }finally{ex.close();}
        });server.start();
        try(var session=new Session(ctx,this)){
            c.save(Provider.LOCAL,"http://127.0.0.1:"+server.getAddress().getPort()+"/v1/chat/completions","test",c.prompt(),"");
            c.prefs.edit().putBoolean("local",false).putBoolean("stream",false).apply();
            assert Protection.probe(c,Protection.target(c),new Vision()).contains("ответ");
            assert !body.get().contains("image_url")&&body.get().contains("Reply with only OK.");
            System.out.println("PASS text probe against loopback, zero images");
            session.manual(List.of(new Uri(sensitive)));waitFor(()->session.busy.get()==0);
            assert calls.get()==1&&row.optString("error").contains("Защита")&&ctx.history.read(0).isEmpty():status;
            System.out.println("PASS sensitive screenshot blocked before HTTP and history");
            c.prefs.edit().putBoolean("privateSession",true).apply();
            session.manual(List.of(Uri.memory(Files.readAllBytes(p))));waitFor(()->session.busy.get()==0);
            assert calls.get()==2&&row.optBoolean("volatile")&&ctx.history.read(0).isEmpty();
            try(var entries=Files.list(ctx.history.dir)){assert entries.count()==0;}
            System.out.println("PASS private memory-only submission");
            c.prefs.edit().putBoolean("privateSession",false).apply();
            session.manual(List.of(new Uri(p)));assert started.await(20,TimeUnit.SECONDS):status;
            session.manual(List.of(new Uri(p)));assert session.busy.get()==2;
            session.cancelCurrent();release.countDown();waitFor(()->session.busy.get()==0);
            assert calls.get()==4&&ctx.history.read(0).size()==1&&row.optString("answer").contains("4"):status;
            System.out.println("PASS cancel active HTTP, preserve next request");
            long id=row.getLong("id");ctx.history.update(id,r->r.put("date",System.currentTimeMillis()-86400000L*3));
            c.prefs.edit().putInt("keepDays",1).apply();
            assert ctx.history.read(0).isEmpty()&&!Files.exists(ctx.history.dir.resolve(""+id))&&Files.exists(p);
            System.out.println("PASS retention removes copies only");
        }finally{server.stop(0);}
    }
}
