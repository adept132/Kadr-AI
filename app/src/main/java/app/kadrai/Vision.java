// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.os.SystemClock;
import java.util.function.Consumer;
import java.util.List;
import java.io.*;
import java.net.URL;
import java.net.HttpURLConnection;
import org.json.*;

final class Vision {
    static class Problem extends Exception {
        Problem(String message) { super(message); }
    }

    private volatile HttpURLConnection active;
    private volatile boolean cancelled;

    void cancel() {
        cancelled = true;
        HttpURLConnection connection = active;
        if (connection != null) new Thread(connection::disconnect).start();
    }

    String analyze(Plan.Target target, List<String> images, String prompt, History.Attempt attempt,
                   Config settings, Consumer<String> progress) throws Exception {
        target.validate(settings);
        Provider provider = target.provider;
        if(!target.subscription()){
            ModelPolicy.Entry entry=settings.policy().lookup(provider,target.model);
            if(entry!=null&&!images.isEmpty()&&"no".equals(entry.images))throw new Problem(Words.supportsTextOnly()+target.model);
        }
        if(target.subscription()){
            String access;
            try{access=ChatAccount.access(settings);}
            catch(Problem e){throw e;}
            catch(Exception e){throw new Problem(Words.checkChatgptSignInAndPermissions());}
            byte[] body=ChatStream.payload(target.model,prompt,images).toString().getBytes("UTF-8");
            String result=send(provider,target.address,access,body,attempt,text->{
                attempt.answer=Config.formatAnswer(attempt.discussion?0:settings.format(),text);
                progress.accept(attempt.answer);
            },true);
            return Config.formatAnswer(attempt.discussion?0:settings.format(),result);
        }
        String key;
        try {
            key = provider==Provider.LOCAL ? "" : settings.token(provider);
        } catch (Exception ex) {
            throw new Problem(Words.checkApiKeyFor() + provider.title());
        }
        JSONObject request = new JSONObject(provider.payloadFor(target.model, prompt, images));
        if(provider==Provider.OPENAI && (settings.study() || settings.number("reasoning",0)>0)
                && (target.model.equals("gpt-5.4-mini") || target.model.equals("gpt-5.4-nano"))) {
            request.put("reasoning_effort",!settings.study() && settings.number("reasoning",0)==2?"medium":"low");
        }
        String url = provider.requestUrl(target.address, target.model);
        if (settings.limit() > 0 || settings.audit() || provider==Provider.CLAUDE) {
            if (provider == Provider.GEMINI)
                request.put("generationConfig", new JSONObject().put("maxOutputTokens", settings.outputReserve(target)));
            else request.put(provider == Provider.OPENAI ? "max_completion_tokens" : "max_tokens", settings.outputReserve(target));
        }
        if(!attempt.discussion&&settings.audit()&&provider==Provider.GEMINI)request.getJSONObject("generationConfig").put("responseMimeType","application/json");
        else if(!attempt.discussion&&settings.audit())request.put("response_format",new JSONObject().put("type","json_object"));
        if (settings.streaming()) {
            if (provider == Provider.GEMINI) {
                url = url.replace(":generateContent", ":streamGenerateContent?alt=sse");
            } else {
                request.put("stream", true);
                if (provider == Provider.OPENAI || provider == Provider.ROUTER)
                    request.put("stream_options", new JSONObject().put("include_usage", true));
            }
        }
        final int format = attempt.discussion||settings.audit()?0:settings.format();
        String answer = send(provider, url, key, request.toString().getBytes("UTF-8"), attempt, text -> {
            attempt.answer = Config.formatAnswer(format, text);
            progress.accept(attempt.answer);
        },false);
        return Config.formatAnswer(format, answer);
    }

    private String send(Provider provider, String address, String key, byte[] body,
                        History.Attempt attempt, Consumer<String> progress,boolean chat) throws Exception {
        attempt.uploadStart = SystemClock.elapsedRealtime();
        if (provider==Provider.LOCAL ? !Provider.loopback(address) : !Provider.validUrl(address.split("[?]",2)[0]))
            throw new Problem(Words.checkModelUrl());
        HttpURLConnection connection = provider==Provider.LOCAL
                ? (HttpURLConnection)new URL(address).openConnection(java.net.Proxy.NO_PROXY)
                : (HttpURLConnection)new URL(address).openConnection();
        active = connection;
        try {
            if (cancelled) throw new InterruptedException();
            connection.setRequestMethod("POST");
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(60000);
            provider.authorize(connection, key);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            connection.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = connection.getOutputStream()) {
                if (cancelled) throw new InterruptedException();
                out.write(body);
            }
            attempt.uploaded = SystemClock.elapsedRealtime();
            int code = connection.getResponseCode();
            attempt.status = code;
            if(chat&&code/100!=2)throw ChatAccount.failure(connection,code,ChatAccount.stage(address,null));
            if (code == 401) throw new Problem(Words.apiRejectedTheKeyCheckSettings());
            if (code == 403) throw new Problem(Words.apiAccessDeniedCheckAccountAnd());
            if (code == 429) throw new Problem(Words.requestOrSpendingLimitReachedCheck());
            if (code == 400 || code == 404)
                throw new Problem("HTTP " + code + Words.checkApiUrlModelNameAnd());
            if (code / 100 != 2) throw new Problem(Words.apiErrorHttp() + code);
            try (BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                if(chat)return ChatStream.read(in,attempt.usage,text->{
                    if(attempt.first==0)attempt.first=SystemClock.elapsedRealtime();
                    progress.accept(text);
                });
                return new Reply(provider, attempt.usage).read(in, text -> {
                    if (attempt.first == 0) attempt.first = SystemClock.elapsedRealtime();
                    progress.accept(text);
                });
            }
        } finally {
            active = null;
            connection.disconnect();
        }
    }
}
