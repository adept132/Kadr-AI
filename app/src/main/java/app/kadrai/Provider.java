// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.net.URL;
import java.net.HttpURLConnection;
import org.json.*;

enum Provider {
    OPENAI("OpenAI", "https://api.openai.com/v1/chat/completions"),
    ROUTER("OpenRouter", "https://openrouter.ai/api/v1/chat/completions"),
    GEMINI("Google Gemini", "https://generativelanguage.googleapis.com/v1beta/models/"),
    CLAUDE("Anthropic Claude", "https://api.anthropic.com/v1/messages"),
    GROQ("Groq","https://api.groq.com/openai/v1/chat/completions"),
    MISTRAL("Mistral","https://api.mistral.ai/v1/chat/completions"),
    CUSTOM("", ""),
    LOCAL("", "http://127.0.0.1:8080/v1/chat/completions");

    final String title;
    String title() {
        if (this==LOCAL) return Words.localModel127001();
        if (this==CUSTOM) return Words.customApiChatCompletions();
        return title;
    }
    final String endpoint;

    Provider(String title, String endpoint) {
        this.title = title;
        this.endpoint = endpoint;
    }

    @Override public String toString() { return title(); }

    static Provider legacy(String address) {
        if (OPENAI.endpoint.equals(address)) return OPENAI;
        if (ROUTER.endpoint.equals(address)) return ROUTER;
        return CUSTOM;
    }

    String requestUrl(String address, String model) {
        if (this == GEMINI) {
            if (!model.matches("[A-Za-z0-9._-]+")) throw new IllegalArgumentException();
            return endpoint + model + ":generateContent";
        }
        if (this==LOCAL && !loopback(address)) throw new IllegalArgumentException();
        return this == CUSTOM || this == LOCAL ? address : endpoint;
    }

    static boolean loopback(String address) {
        if (!address.matches("http://127[.]0[.]0[.]1:[0-9]{1,5}/v1/chat/completions")) return false;
        try {
            int port=new URL(address).getPort();
            return port>0 && port<=65535;
        } catch (Exception e) { return false; }
    }

    static boolean validUrl(String address) {
        try {
            URL url = new URL(address);
            return "https".equals(url.getProtocol()) && !url.getHost().isEmpty()
                    && url.getUserInfo() == null && url.getQuery() == null && url.getRef() == null
                    && url.toURI().getHost() != null;
        } catch (Exception ex) {
            return false;
        }
    }

    void authorize(HttpURLConnection connection, String key) {
        if (this==LOCAL) return;
        if (this == GEMINI) {
            connection.setRequestProperty("x-goog-api-key", key);
        } else if (this == CLAUDE) {
            connection.setRequestProperty("x-api-key", key);
            connection.setRequestProperty("anthropic-version", "2023-06-01");
        } else {
            connection.setRequestProperty("Authorization", "Bearer " + key);
        }
    }

    String payload(String model, String prompt, String encoded) throws JSONException {
        return payloadFor(model, prompt, java.util.Collections.singletonList(encoded));
    }

    String payloadFor(String model, String prompt, java.util.List<String> images) throws JSONException {
        JSONObject text = new JSONObject().put("text", prompt);
        if (this == GEMINI) {
            JSONArray parts = new JSONArray();
            for (String encoded : images) {
                JSONObject bytes = new JSONObject().put("mime_type", "image/jpeg").put("data", encoded);
                parts.put(new JSONObject().put("inline_data", bytes));
            }
            parts.put(text);
            JSONObject entry = new JSONObject().put("parts", parts);
            return new JSONObject().put("contents", new JSONArray().put(entry)).toString();
        }
        JSONObject body = new JSONObject().put("model", model);
        JSONArray content = new JSONArray();
        text.put("type", "text");
        if (this == CLAUDE) {
            for (String encoded : images) {
                JSONObject source = new JSONObject().put("type", "base64")
                        .put("media_type", "image/jpeg").put("data", encoded);
                content.put(new JSONObject().put("type", "image").put("source", source));
            }
            content.put(text);
            body.put("max_tokens", 1200);
        } else {
            content.put(text);
            for (String encoded : images) {
                JSONObject image = new JSONObject().put("url", "data:image/jpeg;base64," + encoded);
                content.put(new JSONObject().put("type", "image_url").put("image_url", image));
            }
        }
        JSONObject msg = new JSONObject().put("role", "user").put("content", content);
        return body.put("messages", new JSONArray().put(msg)).toString();
    }

    String parse(String response) throws JSONException, Vision.Problem {
        JSONObject root = new JSONObject(response);
        if (root.has("error")) throw new Vision.Problem(Words.theProviderReportedAGenerationError());
        String answer;
        if (this == GEMINI) {
            JSONArray candidates = root.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0)
                throw new Vision.Problem(Words.geminiReturnedNoAnswerCheckThe());
            JSONObject candidate = candidates.getJSONObject(0);
            checkFinish(candidate);
            answer = textParts(candidate.getJSONObject("content").getJSONArray("parts"));
        } else if (this == CLAUDE) {
            checkFinish(root);
            answer = textParts(root.getJSONArray("content"));
        } else {
            JSONObject choice = root.getJSONArray("choices").getJSONObject(0);
            checkFinish(choice);
            JSONObject msg = choice.getJSONObject("message");
            answer = msg.isNull("content") ? "" : msg.getString("content").trim();
        }
        if (answer.isEmpty()) throw new Vision.Problem(Words.theModelReturnedAnEmptyResponse());
        return answer;
    }

    boolean checkFinish(JSONObject part) throws Vision.Problem {
        String field = this == GEMINI ? "finishReason" : this == CLAUDE ? "stop_reason" : "finish_reason";
        if (part.isNull(field)) return false;
        String reason = part.optString(field);
        if ("max_tokens".equals(reason) || "MAX_TOKENS".equals(reason) || "length".equals(reason))
            throw new Vision.Problem(Words.tokenLimitReached());
        if (this == CLAUDE ? ("end_turn".equals(reason) || "stop_sequence".equals(reason))
                : this == GEMINI ? "STOP".equals(reason) : "stop".equals(reason)) return true;
        throw new Vision.Problem(Words.theProviderReturnedAnIncompleteResponse());
    }

    private String textParts(JSONArray parts) throws JSONException {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) {
            JSONObject part = parts.getJSONObject(i);
            if (part.optBoolean("thought") || part.isNull("text")) continue;
            if (result.length() > 0) result.append('\n');
            result.append(part.getString("text"));
        }
        return result.toString().trim();
    }
}
