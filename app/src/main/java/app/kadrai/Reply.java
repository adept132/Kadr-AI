// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.util.function.Consumer;
import org.json.*;

final class Reply {
    private final Provider provider;
    private final Usage usage;
    private final StringBuilder text = new StringBuilder();
    private boolean complete;
    private Vision.Problem truncated;

    Reply(Provider provider, Usage usage) {
        this.provider = provider;
        this.usage = usage;
    }

    String read(BufferedReader in, Consumer<String> progress) throws Exception {
        StringBuilder event = new StringBuilder();
        StringBuilder plain = new StringBuilder();
        String line;
        boolean streaming = false;
        int count = 0;
        while ((line = in.readLine()) != null) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            count += line.length();
            if (count > 6000000) throw new Vision.Problem(Words.answerTooLong());
            if (line.startsWith("data:")) {
                streaming = true;
                if (event.length() > 0) event.append('\n');
                event.append(line.substring(5).trim());
            } else if (line.isEmpty() && event.length() > 0) {
                if (accept(event.toString(), progress)) break;
                event.setLength(0);
            } else if (!streaming && !line.startsWith(":") && !line.startsWith("event:")) {
                plain.append(line);
            }
        }
        if (!streaming) {
            JSONObject json = new JSONObject(plain.toString());
            usage.read(provider, json);
            return provider.parse(plain.toString());
        }
        if (line == null && event.length() > 0) accept(event.toString(), progress);
        if(truncated!=null) throw truncated;
        if (!complete) throw new Vision.Problem(Words.responseStreamInterrupted());
        String answer = text.toString().trim();
        if (answer.isEmpty()) throw new Vision.Problem(Words.theModelReturnedAnEmptyResponse());
        return answer;
    }

    private boolean accept(String data, Consumer<String> progress) throws Exception {
        if ("[DONE]".equals(data)) {
            complete = true;
            return true;
        }
        JSONObject frame = new JSONObject(data);
        if (frame.has("error")) throw new Vision.Problem(Words.providerStoppedGenerating());
        usage.read(provider, frame);
        int previous = text.length();
        if (provider == Provider.CLAUDE) {
            String type = frame.optString("type");
            if ("message_stop".equals(type)) complete = true;
            if ("content_block_delta".equals(type)) {
                JSONObject delta = frame.getJSONObject("delta");
                if ("text_delta".equals(delta.optString("type"))) text.append(delta.optString("text"));
            }
            JSONObject delta = frame.optJSONObject("delta");
            if (delta != null) provider.checkFinish(delta);
        } else if (provider == Provider.GEMINI) {
            JSONArray candidates = frame.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0) return false;
            JSONObject candidate = candidates.getJSONObject(0);
            JSONObject content = candidate.optJSONObject("content");
            JSONArray parts = content == null ? null : content.optJSONArray("parts");
            if (parts != null) {
                for (int i = 0; i < parts.length(); i++) {
                    JSONObject part = parts.getJSONObject(i);
                    if (!part.optBoolean("thought") && !part.isNull("text")) text.append(part.getString("text"));
                }
            }
            if (provider.checkFinish(candidate)) complete = true;
        } else {
            JSONArray choices = frame.optJSONArray("choices");
            if (choices == null || choices.length() == 0) return false;
            JSONObject choice = choices.getJSONObject(0);
            JSONObject delta = choice.optJSONObject("delta");
            if (delta != null && !delta.isNull("content")) text.append(delta.getString("content"));
            // Usage often arrives in a separate event after a length-limited response.
            try {
                if (provider.checkFinish(choice)) complete = true;
            } catch(Vision.Problem problem) {
                if(!"length".equals(choice.optString("finish_reason"))) throw problem;
                truncated=problem;
            }
        }
        if (text.length() > previous) progress.accept(text.toString());
        return false;
    }
}
