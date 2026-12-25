// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.Context;
import android.content.ContextWrapper;
import android.database.DatabaseErrorHandler;
import android.database.sqlite.SQLiteDatabase;
import java.io.*;
import java.util.*;
import org.json.JSONObject;
import java.net.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import android.content.SharedPreferences;

// Runs as the ADB shell with an isolated, in-memory database.
public final class DeviceCheck extends ContextWrapper {
    DeviceCheck() { super(null); }
    static int keepDays;
    @Override public SharedPreferences getSharedPreferences(String name,int mode) {
        return (SharedPreferences)java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class[]{SharedPreferences.class},(p,m,a)->{
                    if(m.getName().equals("contains"))return "provider".equals(a[0]);
                    if("keepDays".equals(a[0]))return keepDays;
                    return a[1];
                });
    }
    @Override public Context getApplicationContext() { return this; }
    @Override public File getDatabasePath(String name) { return new File(":memory:"); }
    @Override public SQLiteDatabase openOrCreateDatabase(String name, int mode,
            SQLiteDatabase.CursorFactory factory, DatabaseErrorHandler handler) {
        return SQLiteDatabase.create(factory);
    }

    static void check(boolean pass) {
        if (!pass) throw new AssertionError();
    }

    static void workflow() throws Exception {
        AtomicInteger calls=new AtomicInteger();
        ExecutorService clients=Executors.newCachedThreadPool();
        try (ServerSocket server=new ServerSocket(0,8,InetAddress.getByName("127.0.0.1"))) {
            String addr="http://127.0.0.1:"+server.getLocalPort()+"/v1/chat/completions";
            CountDownLatch parallel=new CountDownLatch(3);
            clients.execute(()->{
                while (!server.isClosed()) try {
                    Socket socket=server.accept();
                    clients.submit(()->{
                        try (Socket conn=socket) {
                            conn.setSoTimeout(5000);
                            BufferedReader in=new BufferedReader(new InputStreamReader(conn.getInputStream(),"US-ASCII"));
                            String line;
                            int len=0;
                            while ((line=in.readLine())!=null && !line.isEmpty()) {
                                String l=line.toLowerCase(Locale.ROOT);
                                check(!l.startsWith("authorization:"));
                                if (l.startsWith("content-length:")) len=Integer.parseInt(l.substring(15).trim());
                            }
                            char[] body=new char[len];
                            for(int i=0;i<len;) {int n=in.read(body,i,len-i); if (n<0) throw new EOFException(); i+=n;}
                            String model=new JSONObject(new String(body)).getString("model");
                            calls.incrementAndGet();
                            if (model.startsWith("voter")) {
                                parallel.countDown();check(parallel.await(5,TimeUnit.SECONDS));
                            }
                            String status="down".equals(model)?"503 Unavailable":"200 OK";
                            String reply="{\"choices\":[{\"message\":{\"content\":\""+
                                (model.equals("voter3")?"B":"A")+"\"}}],\"usage\":{\"prompt_tokens\":100,\"completion_tokens\":5}}";
                            conn.getOutputStream().write(("HTTP/1.1 "+status+"\r\nConnection: close\r\nContent-Type: application/json\r\nContent-Length: "+
                                reply.length()+"\r\n\r\n"+reply).getBytes("US-ASCII"));
                        } catch(Exception e) {throw new RuntimeException(e);}
                    });
                } catch(IOException ex) {break;}
            });
            Map<String,Object> settings=new HashMap<>();
            settings.put("provider","LOCAL");
            settings.put("LOCAL.url",addr);
            settings.put("LOCAL.model","voter1");
            settings.put("stream",false);
            settings.put("strategy","compare");
            settings.put("prompt","Question");
            settings.put("second",new Plan.Target(Provider.LOCAL,"voter2",addr).encode());
            settings.put("third",new Plan.Target(Provider.LOCAL,"voter3",addr).encode());
            settings.put("judge",new Plan.Target(Provider.LOCAL,"judge",addr).encode());
            ClassLoader loader=DeviceCheck.class.getClassLoader();
            SharedPreferences.Editor editor=(SharedPreferences.Editor)java.lang.reflect.Proxy.newProxyInstance(
                loader,new Class[]{SharedPreferences.Editor.class},(p,m,a)->{
                    if ("apply".equals(m.getName())) return null;
                    settings.put((String)a[0],a[1]);
                    return p;
                });
            SharedPreferences prefs=(SharedPreferences)java.lang.reflect.Proxy.newProxyInstance(
                loader,new Class[]{SharedPreferences.class},(p,m,a)->{
                    if ("edit".equals(m.getName())) return editor;
                    if ("contains".equals(m.getName())) return settings.containsKey(a[0]);
                    return settings.getOrDefault(a[0],a[1]);
                });
            settings.put("OPENAI.model","gpt-4.1-mini");
            settings.put("OPENAI.secret","synthetic");
            settings.put("chat.model","gpt-4.1-mini");
            Config c=new Config(prefs);
            check(c.model(Provider.OPENAI).equals(Review.LUNA)&&c.chatModel().equals("gpt-4.1-mini"));
            check("synthetic".equals(settings.get("OPENAI.secret")));
            check(ModelPolicy.verify(SignedFixture.DATA).revision==c.policy().revision);
            check(!ModelPolicy.install(c,SignedFixture.DATA));
            String broken=(SignedFixture.DATA.startsWith("A")?"B":"A")+SignedFixture.DATA.substring(1);
            try{ModelPolicy.install(c,broken);throw new AssertionError();}
            catch(java.security.SignatureException expected){}
            check(c.automatic(Provider.OPENAI,StudyRoute.NANO).equals(Review.LUNA));
            System.out.println("PASS Android catalog signature, tamper rejection, migration and ChatGPT isolation");
            Engine engine=new Engine();
            try {
                Prepared p=new Prepared();
                p.images.add("TEST");
                History.Attempt attempt=new History.Attempt(null,0,0);
                String answer=engine.query(p,attempt,c,x->{});
                check(answer.contains("2 из 3") && attempt.runs.length()==4 && calls.get()==4);
                check(attempt.usage.input==400 && attempt.usage.output==20);
                System.out.println("PASS simultaneous 3-way requests, disagreement, judge, usage");
                settings.put("strategy","one");
                settings.put("LOCAL.model","down");
                settings.put("fallback",new Plan.Target(Provider.LOCAL,"backup",addr).encode());
                answer=engine.query(p,new History.Attempt(null,0,0),c,x->{});
                check(answer.contains("backup") && calls.get()==6);
                System.out.println("PASS HTTP 503 fallback");
                settings.put("strategy","auto");
                settings.put("math",new Plan.Target(Provider.LOCAL,"math",addr).encode());
                p.text="15 + 18";
                attempt=new History.Attempt(null,0,0);
                engine.query(p,attempt,c,x->{});
                check(attempt.model.endsWith("math") && calls.get()==7);
                settings.put("charts",new Plan.Target(Provider.LOCAL,"diagram",addr).encode());
                check(new Plan(c,"15 + 18",true).targets.get(0).model.equals("diagram"));
                check(new Plan(c,"15 + 18",false).targets.get(0).model.equals("math"));
                settings.remove("charts");
                settings.put("LOCAL.model","simple");
                settings.put("unclear",new Plan.Target(Provider.LOCAL,"clarify",addr).encode());
                p.text="???";
                answer=engine.query(p,new History.Attempt(null,0,0),c,x->{});
                check(answer.contains("clarify") && calls.get()==9);
                p.text="15 + 18";
                settings.put("budget","0.001");
                settings.put("rate:LOCAL:"+addr+":math","1/1");
                try { engine.query(p,new History.Attempt(null,0,0),c,x->{}); throw new AssertionError(); }
                catch (Vision.Problem e) { check(e.getMessage().contains("Лимит")); }
                check(calls.get()==9);
                System.out.println("PASS automatic math routing, budget stops before transmission");
                settings.put("budget","0");
                settings.put("strategy","compare");
                settings.remove("third");
                settings.put("alwaysJudge",true);
                attempt=new History.Attempt(null,0,0);
                answer=engine.query(p,attempt,c,x->{});
                check(answer.contains("2 из 2") && answer.contains("judge") && calls.get()==12);
                settings.put("alwaysJudge",false);
                attempt=new History.Attempt(null,0,0);
                engine.query(p,attempt,c,x->{});
                check(attempt.runs.length()==2 && calls.get()==14);
                settings.put("format",1);
                String prompt=p.prompt(c);
                for(String id:new String[]{"gpt-4.1-mini","gpt-4o-mini"}){
                    String rule=Engine.instruction(new Plan.Target(Provider.OPENAI,id,Provider.OPENAI.endpoint),c,prompt,true);
                    check(rule.contains("Начни с короткого")==id.equals("gpt-4o-mini"));
                    check(rule.contains("МЕТКУ")==id.equals("gpt-4.1-mini"));
                }
                check(Arithmetic.check("Вычислите 37 + 58 = ?\n1) 98 2) 93\n3) 105 4) 95").endsWith("вариант 4"));
                engine.remember(new History.Attempt(null,1,0),p);
                try { engine.remember(new History.Attempt(null,1,0),p); throw new AssertionError(); }
                catch(Engine.Duplicate expected){}
                engine.remember(new History.Attempt(null,-1,0),p);
                settings.put("privateSession",true);
                check(!Protection.save(c,new History.Attempt(null,0,0)));
                settings.put("privateSession",false);
                settings.put("strategy","one");
                settings.put("LOCAL.model","voter1");
                check(Protection.probe(c,Protection.target(c),new Vision()).contains("ответ"));
                engine.abort();check(engine.aborted());engine.next();check(!engine.aborted());
                System.out.println("PASS private mode, local connection diagnostic and abort lifecycle");
                System.out.println("PASS optional judge on agreement, model-specific prompts, arithmetic labels, duplicate and retry");
                settings.put("provider","OPENAI");
                settings.put("OPENAI.secret","dummy-test");
                settings.put("strategy","study");
                Plan easy=new Plan(c,"Математика / Школа\n12 + 45",false,"","");
                check(easy.targets.size()==1 && easy.targets.get(0).model.equals(Review.LUNA));
                check(easy.fallback==null && easy.judge==null);
                check(c.outputReserve(easy.targets.get(0))==1200);
                check(c.outputReserve(new Plan.Target(Provider.OPENAI,"gpt-4.1-mini",Provider.OPENAI.endpoint))==1200);
                settings.put("format",4);
                check(c.outputReserve(easy.targets.get(0))==8192);
                settings.put("format",1);
                Plan hard=new Plan(c,"Олимпиада вуза. Докажите теорему.",false,"","");
                check(hard.targets.size()==1 && hard.targets.get(0).model.equals(StudyRoute.MINI));
                settings.put("course.xyz.field",8);
                settings.put("course.xyz.level",2);
                check(new Plan(c,"12 + 45",false,"Курс","xyz").reason.contains("История"));
                System.out.println("PASS automatic switching, pinned discipline and difficulty, no paid fallback");
                JSONObject profile=Profiles.capture(c,true);
                Profiles.validate(profile);
                check(!profile.toString().contains("dummy-test") && !profile.has("url") && !profile.has("second"));
                settings.put("folder","unchanged");
                settings.put("prompt","Changed");
                Profiles.apply(c,profile,true);
                check(c.prompt().equals("Question") && c.folder().equals("unchanged")
                    && c.get("OPENAI.secret","").equals("dummy-test") && c.route().equals("one"));
                try {Profiles.validate(profile.put("batch",7));throw new AssertionError();}
                catch(org.json.JSONException expected){}
                System.out.println("PASS profile roundtrip, key and folder preserved, invalid batch rejected");
            } finally {engine.cancel();}
        } finally {clients.shutdownNow();}
    }

    public static void main(String[] args) throws Exception {
        check(!Protection.risk("Код подтверждения: 123456").isEmpty());
        check(!Protection.risk("4111 1111 1111 1111").isEmpty());
        check(Protection.risk("Найдите 17 + 8").isEmpty());
        check(Protection.solution("17 + 8").contains("25"));
        check(Releases.newer("9.10.0")&&!Releases.newer(Releases.VERSION));
        System.out.println("PASS offline demo, privacy filter and update version");
        android.net.Uri first=android.net.Uri.parse("file:///test/first.png");
        History.Attempt attempt=new History.Attempt(first,0,0);
        check(attempt.images.size()==1 && first.equals(attempt.images.get(0)));
        attempt.images.add(android.net.Uri.parse("file:///test/second.png"));
        check(attempt.images.size()==2 && first.equals(attempt.images.get(0)));
        System.out.println("PASS first screenshot retained in single and multi-image attempts");
        String s = "3\n\n13 × 7 = 91, потому что 10 × 7 = 70 и 3 × 7 = 21, а 70 + 21 = 91.";
        String json = new JSONObject().put("choices", new org.json.JSONArray().put(
            new JSONObject().put("message", new JSONObject().put("content",s)))).toString();
        String plain = new Reply(Provider.OPENAI,new Usage()).read(
                new BufferedReader(new StringReader(json)), part -> { throw new AssertionError(); });
        check(Config.formatAnswer(1,plain).equals("3"));
        check(Config.formatAnswer(0,plain).equals(s));
        String stream = "data: " + json.replace("\"message\":","\"delta\":") + "\n\ndata: [DONE]\n";
        String answer = new Reply(Provider.OPENAI,new Usage()).read(
                new BufferedReader(new StringReader(stream)), part -> check(Config.formatAnswer(1,part).equals("3")));
        check(Config.formatAnswer(1,answer).equals("3"));
        System.out.println("PASS number-only and original format, JSON and SSE");
        check(WatchService.isScreenshotCandidate("k140.png","image/png"));
        check(!WatchService.isScreenshotCandidate(".pending-k140.jpg","image/jpeg"));
        check(!WatchService.isScreenshotCandidate(null,"image/png"));
        check(!WatchService.isScreenshotCandidate("movie.mp4","video/mp4"));
        check(!TaskDetector.likely("Настройки\nПриложения\nУведомления"));
        check(!TaskDetector.likely("Чат\nКак дела?"));
        check(TaskDetector.likely("Вычислите интеграл"));
        check(TaskDetector.likely("Какая из величин является скалярной?"));
        check(Config.formatAnswer(1,"3) 950").equals("3"));
        check(Config.formatAnswer(1,"1) А 2) Б").equals("1) А 2) Б"));
        check(AnswerView.plain("**Тест** \\(\\pi\\)").equals("Тест π"));
        int[] pixels=new int[320*240];
        for(int i=1;i<=3;i++) {
            for(int y=50+i*12;y<175;y++) Arrays.fill(pixels,y*320+i*70,y*320+i*70+31,0xff204080);
            check(Columns.repeated(pixels,320,240)==(i==3));
        }
        check(AnswerView.plain("\\dfrac{1}{2\\sqrt{2\\pi}}").equals("(1)/(2√(2π))"));
        System.out.println("PASS screenshot filter, chart routing, plain formula, label formatting");
        History db = History.get(new DeviceCheck());
        check(db.read(0).isEmpty());
        for (int i=1;i<=105;i++) db.save(new JSONObject().put("test",i));
        List<JSONObject> rows = db.read(0);
        check(rows.size()==100 && rows.get(0).getInt("test")==105 && rows.get(99).getInt("test")==6);
        check(db.read(5).isEmpty() && db.read(6).size()==1);
        db.clear();
        check(db.read(0).isEmpty());
        keepDays=1;
        db.save(new JSONObject().put("date",System.currentTimeMillis()-3*86400000L));
        db.save(new JSONObject().put("date",System.currentTimeMillis()));
        check(db.read(0).size()==1);
        System.out.println("PASS Android retention and isolation");
        db.close();
        System.out.println("PASS history count, eviction, ordering, lookup, clear");
        // The simulated provider and expected verdicts below are in Russian.
        Words.select(Words.RUSSIAN, java.util.Locale.ROOT);
        workflow();
        for(boolean slides:new boolean[]{false,true}){
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            try(java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(data)) {
                if(slides) {
                    for(int i:new int[]{11,2}){
                        z.putNextEntry(new java.util.zip.ZipEntry("ppt/slides/slide"+i+".xml"));
                        z.write(("<p><t>Тест"+i+"</t></p>").getBytes("UTF-8"));
                    }
                } else {
                    z.putNextEntry(new java.util.zip.ZipEntry("xl/worksheets/sheet1.xml"));
                    z.write("<row><c r='A1' t='s'><v>0</v></c><c r='B1'><f>6*7</f><v>42</v></c></row>".getBytes("UTF-8"));
                    z.putNextEntry(new java.util.zip.ZipEntry("xl/sharedStrings.xml"));
                    z.write("<sst><si><t>Цена</t></si></sst>".getBytes("UTF-8"));
                }
            }
            StringBuilder collected=new StringBuilder();
            Office.parse(new ByteArrayInputStream(data.toByteArray()),slides,(text,n)->{collected.append(n).append(text.trim());return 1;});
            check(slides ? collected.toString().equals("2Тест211Тест11") : collected.toString().contains("A1: Цена | B1: =6*7 → 42"));
        }
        System.out.println("PASS PPTX slide order, XLSX shared string, formula and cached value");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try (java.util.zip.ZipOutputStream zip=new java.util.zip.ZipOutputStream(bytes)) {
            zip.putNextEntry(new java.util.zip.ZipEntry("word/document.xml"));
            zip.write(("<w:document xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'>"+
                "<w:p><w:r><w:t>Лекция 17</w:t></w:r></w:p></w:document>").getBytes("UTF-8"));
        }
        check(Library.docx(new ByteArrayInputStream(bytes.toByteArray())).trim().equals("Лекция 17"));
        System.out.println("PASS DOCX extraction with Russian text");
    }
}
