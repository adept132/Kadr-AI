// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.net.*;
import java.io.*;
import javax.net.ssl.*;
import org.json.*;
import java.lang.reflect.*;

class ApiTest {
    static class Mock extends HttpsURLConnection {
        int code;
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        String response = "{\"choices\":[{\"message\":{\"content\":\"Ответ 42\"}}]}";
        Mock(URL url) { super(url); }
        public void connect() {}
        public boolean usingProxy() {return false;}
        public void disconnect() {}
        public String getCipherSuite() {return null;}
        public java.security.cert.Certificate[] getLocalCertificates() {return null;}
        public java.security.cert.Certificate[] getServerCertificates() {return null;}
        public OutputStream getOutputStream() {return data;}
        public int getResponseCode() {return code;}
        public InputStream getInputStream() throws ExceptionInInitializerError {
            return new ByteArrayInputStream(response.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }
    public static void main(String[] args) throws Exception {
        String url = "https://example.invalid/chat/completions";
        Mock mock = new Mock(new URL(url));
        URL.setURLStreamHandlerFactory(protocol -> protocol.equals("https") ? new URLStreamHandler() {
            protected URLConnection openConnection(URL u) {return mock;}
        } : null);
        String prompt = "Тест\n\"Кадр\"";
        String req = Provider.OPENAI.payload("test", prompt, "AAAA");
        JSONObject json = new JSONObject(req);
        JSONArray content = json.getJSONArray("messages").getJSONObject(0).getJSONArray("content");
        assert json.getString("model").equals("test");
        assert content.getJSONObject(0).getString("text").equals(prompt);
        assert content.getJSONObject(1).getJSONObject("image_url").getString("url").equals("data:image/jpeg;base64,AAAA");
        assert Provider.legacy(Provider.OPENAI.endpoint)==Provider.OPENAI;
        assert Provider.legacy("https://other.example/") == Provider.CUSTOM;
        assert !Provider.validUrl("http://bad.example");
        assert !Provider.validUrl("https://api.example/?key=bad");
        for(Provider p : Provider.values()){
            String dest=p.requestUrl(p==Provider.LOCAL?p.endpoint:url, "vision-1");
            assert p==Provider.LOCAL ? Provider.loopback(dest) : Provider.validUrl(dest);
            Mock conn=new Mock(new URL(dest));
            p.authorize(conn,"fake");
            JSONObject body=new JSONObject(p.payload("vision-1", prompt, "AAAA"));
            if(p==Provider.LOCAL){
                assert conn.getRequestProperty("Authorization")==null;
                assert !Provider.loopback("http://127.0.0.1:8080@example.com/v1/chat/completions");
                assert !Provider.loopback("http://127.0.0.1:70000/v1/chat/completions");
                assert !Provider.loopback("http://example.com/v1/chat/completions");
            } else if(p==Provider.GEMINI){
                assert dest.endsWith("models/vision-1:generateContent");
                assert "fake".equals(conn.getRequestProperty("x-goog-api-key"));
                assert conn.getRequestProperty("Authorization")==null;
                JSONArray parts=body.getJSONArray("contents").getJSONObject(0).getJSONArray("parts");
                assert parts.getJSONObject(1).getString("text").equals(prompt);
                assert parts.getJSONObject(0).getJSONObject("inline_data").getString("data").equals("AAAA");
                assert p.parse("{candidates:[{content:{parts:[{thought:true,text:'skip'},{text:'14'}]}}]}").equals("14");
            } else if(p==Provider.CLAUDE){
                assert "fake".equals(conn.getRequestProperty("x-api-key"));
                assert conn.getRequestProperty("Authorization")==null;
                assert "2023-06-01".equals(conn.getRequestProperty("anthropic-version"));
                assert body.getJSONArray("messages").getJSONObject(0).getJSONArray("content").getJSONObject(0)
                    .getJSONObject("source").getString("data").equals("AAAA");
                assert p.parse("{content:[{type:'text',text:'14'}]}").equals("14");
            } else {
                assert "Bearer fake".equals(conn.getRequestProperty("Authorization"));
                assert body.getString("model").equals("vision-1");
                assert p.parse(mock.response).equals("Ответ 42");
            }
            System.out.println("PASS " + p.name());
        }
        ModelCatalog catalog = new ModelCatalog(12);
        assert ModelCatalog.endpoint(Provider.CUSTOM, "https://example.org/v1/chat/completions").equals("https://example.org/v1/models");
        assert ModelCatalog.endpoint(Provider.CUSTOM, "https://chat/completions").isEmpty();
        assert ModelCatalog.endpoint(Provider.CUSTOM, "http://example.org/chat/completions").isEmpty();
        assert ModelCatalog.endpoint(Provider.CUSTOM, "https://example.org/chat/completions?x=1").isEmpty();
        catalog.append(Provider.OPENAI, new JSONObject("{data:[{id:'gpt-6.3-astra'},{id:'whisper-1'},{id:'future-model'}]}"));
        assert catalog.entries.get("gpt-6.3-astra").matches("GPT 6.3",true);
        assert !catalog.entries.get("whisper-1").matches("",true);
        assert catalog.entries.get("future-model").matches("future",false);
        assert !catalog.entries.get("future-model").matches("future",true);
        catalog.append(Provider.ROUTER, new JSONObject("{data:[{id:'example/test',name:'Visual Test',architecture:{input_modalities:['image'],output_modalities:['text']}},{id:'gpt-5',architecture:{input_modalities:['text']}}]}"));
        assert catalog.entries.get("example/test").matches("visual test",true);
        assert !catalog.entries.get("gpt-5").matches("",true);
        String next = catalog.append(Provider.GEMINI,new JSONObject("{models:[{name:'models/gemini-3.5-flash',supportedGenerationMethods:['generateContent']},{name:'models/gemini-3.5-nonchat',supportedGenerationMethods:['embedContent']}],nextPageToken:'page2'}"));
        assert next.equals("page2");
        assert catalog.entries.get("gemini-3.5-flash").matches("",true);
        assert !catalog.entries.get("gemini-3.5-nonchat").matches("",true);
        next = catalog.append(Provider.CLAUDE,new JSONObject("{data:[{id:'claude-new',capabilities:{image_input:{supported:true}}},{id:'claude-sonnet',capabilities:{image_input:{supported:false}}}],has_more:true,last_id:'claude-sonnet'}"));
        assert next.equals("claude-sonnet");
        assert !catalog.entries.get("claude-sonnet").matches("",true);
        assert catalog.entries.get("claude-new").support==ModelCatalog.Support.YES;
        ModelCatalog copy = ModelCatalog.restore(catalog.serialize());
        assert copy.entries.size()==catalog.entries.size() && copy.timestamp==12;
        assert copy.entries.get("example/test").matches("visual",true);
        assert ModelCatalog.restore("truncated")==null;
        System.out.println("PASS 5 catalog formats, filtering, pagination, search and offline cache");
        Vision v = new Vision();
        Method send = Vision.class.getDeclaredMethod("send",Provider.class,String.class,String.class,byte[].class,
                History.Attempt.class, java.util.function.Consumer.class,boolean.class);
        send.setAccessible(true);
        for(int code : new int[]{200,400,401,403,404,429,500,302}) {
            mock.data.reset();
            mock.code = code;
            try {
                Object result = send.invoke(v, Provider.OPENAI, url, "fake", req.getBytes("UTF-8"),
                        new History.Attempt(null, 0, 0), (java.util.function.Consumer<String>) text -> {},false);
                assert code==200 && result.equals("Ответ 42");
                assert mock.getRequestMethod().equals("POST");
                assert mock.getRequestProperty("Authorization").equals("Bearer fake");
                assert !mock.getInstanceFollowRedirects();
                assert mock.data.toString("UTF-8").equals(req);
            } catch (InvocationTargetException e) {
                if(code==200 || !(e.getCause() instanceof Vision.Problem)) throw e;
            }
            System.out.println("PASS HTTP " + code);
        }
        for(String bad : new String[]{"{}","[]","{\"choices\":[{\"message\":{\"content\":null}}]}"}){
            try { Provider.OPENAI.parse(bad); throw new AssertionError(); }
            catch(Vision.Problem | JSONException expected) {}
        }
        System.out.println("PASS malformed and empty responses");
    }
}
