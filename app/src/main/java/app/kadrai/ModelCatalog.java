// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.net.URL;
import java.net.URLEncoder;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class ModelCatalog {
    enum Support {
        YES, LIKELY,
        UNKNOWN, NO;

        String label() { return this==YES?Words.imagesReportedByApi():this==LIKELY?Words.imagesByModelFamily():this==NO?Words.noImageSupport():Words.supportUnspecified(); }
        boolean suitable() { return this == YES || this == LIKELY; }
    }

    static final class Entry {
        final String id, name;
        final Support support;
        Entry(String id, String name, Support support) {
            this.id = id;
            this.name = name;
            this.support = support;
        }

        boolean matches(String query, boolean images) {
            return (!images || support.suitable()) &&
                normalize(id + " " + name).contains(normalize(query));
        }

        private String normalize(String s) {
            return s.toLowerCase(Locale.ROOT).replace(" ", "").replace("-", "").replace("_", "");
        }
    }

    final Map<String, Entry> entries = new LinkedHashMap<>();
    final long timestamp;

    ModelCatalog(long timestamp) { this.timestamp = timestamp; }

    String serialize() throws JSONException {
        JSONArray list = new JSONArray();
        for (Entry e : entries.values()) {
            list.put(new JSONArray().put(e.id).put(e.name).put(e.support.name()));
        }
        return new JSONObject().put("time", timestamp).put("list", list).toString();
    }

    static ModelCatalog restore(String data) {
        if (data.isEmpty()) return null;
        try {
            JSONObject root = new JSONObject(data);
            ModelCatalog result = new ModelCatalog(root.getLong("time"));
            JSONArray list = root.getJSONArray("list");
            for (int i = 0; i < list.length(); i++) {
                JSONArray row = list.getJSONArray(i);
                String id = row.getString(0);
                result.entries.put(id, new Entry(id, row.getString(1), Support.valueOf(row.getString(2))));
            }
            return result;
        } catch (JSONException | IllegalArgumentException ex) {
            return null;
        }
    }

    static String endpoint(Provider p, String address) {
        switch (p) {
            case OPENAI: return "https://api.openai.com/v1/models";
            case ROUTER: return "https://openrouter.ai/api/v1/models/user";
            case CLAUDE: return "https://api.anthropic.com/v1/models?limit=100";
            case GEMINI: return "https://generativelanguage.googleapis.com/v1beta/models?pageSize=100";
            default:
                if (!Provider.validUrl(address) || !address.matches("https://[^/]+(?:/.*)?/chat/completions/?")) return "";
                return address.replaceFirst("/chat/completions/?$", "/models");
        }
    }

    static ModelCatalog fetch(Provider p, String address, String key) throws Exception {
        String base = endpoint(p, address);
        if (base.isEmpty()) throw new IOException();
        ModelCatalog result = new ModelCatalog(System.currentTimeMillis());
        Set<String> cursors = new HashSet<>();
        String next = "";
        do {
            if (!cursors.add(next) || cursors.size() > 100 || Thread.interrupted()) throw new IOException();
            String url = base;
            if (!next.isEmpty()) {
                url += p == Provider.GEMINI ? "&pageToken=" : "&after_id=";
                url += URLEncoder.encode(next, "UTF-8");
            }
            next = result.append(p, request(p, url, key));
        } while (!next.isEmpty());
        return result;
    }

    private static JSONObject request(Provider p, String url, String key) throws Exception {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(url).openConnection();
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("Accept", "application/json");
            p.authorize(connection, key);
            int code = connection.getResponseCode();
            if (code == 401 || code == 403)
                throw new Vision.Problem(Words.noCatalogAccessCheckYourKey());
            if (code == 429) throw new Vision.Problem(Words.rateLimitReachedTryAgainLater());
            if (code != 200) throw new Vision.Problem(Words.serviceReturnedHttp() + code + ".");
            try (Reader stream = new InputStreamReader(connection.getInputStream(), "UTF-8")) {
                StringBuilder json = new StringBuilder();
                char[] part = new char[8192];
                int n;
                while ((n = stream.read(part)) != -1) {
                    if (json.length() + n > 16000000 || Thread.interrupted()) throw new IOException();
                    json.append(part, 0, n);
                }
                return new JSONObject(json.toString());
            }
        } finally {
            connection.disconnect();
        }
    }

    String append(Provider p, JSONObject root) throws JSONException {
        boolean gemini = p == Provider.GEMINI;
        JSONArray models = root.getJSONArray(gemini ? "models" : "data");
        for (int i = 0; i < models.length(); i++) {
            JSONObject model = models.getJSONObject(i);
            String id = model.getString(gemini ? "name" : "id").trim();
            if (gemini && id.startsWith("models/")) id = id.substring(7);
            if (id.isEmpty()) continue;
            String name = model.optString(gemini ? "displayName" : p == Provider.CLAUDE ? "display_name" : "name", "");
            entries.put(id, new Entry(id, name, support(model, id)));
        }
        if (gemini && !root.isNull("nextPageToken")) return root.getString("nextPageToken");
        if (p == Provider.CLAUDE && root.optBoolean("has_more")) {
            if (root.isNull("last_id") || root.getString("last_id").isEmpty())
                throw new JSONException("Missing page cursor");
            return root.getString("last_id");
        }
        return "";
    }

    private static boolean includes(JSONArray values, String wanted) {
        for (int i = 0; i < values.length(); i++)
            if (wanted.equalsIgnoreCase(values.optString(i))) return true;
        return false;
    }

    private static Support support(JSONObject model, String id) {
        JSONArray methods = model.optJSONArray("supportedGenerationMethods");
        if (methods != null && !includes(methods, "generateContent")) return Support.NO;
        JSONObject meta = model.optJSONObject("architecture");
        if (meta == null) meta = model;
        JSONArray inputs = meta.optJSONArray("input_modalities");
        JSONArray outputs = meta.optJSONArray("output_modalities");
        if (inputs == null) inputs = meta.optJSONArray("inputModalities");
        if (outputs == null) outputs = meta.optJSONArray("outputModalities");
        if (outputs != null && !includes(outputs, "text")) return Support.NO;
        if (inputs != null) return includes(inputs, "image") ? Support.YES : Support.NO;
        JSONObject capabilities = model.optJSONObject("capabilities");
        if (capabilities != null) {
            JSONObject images = capabilities.optJSONObject("image_input");
            if (images != null && images.has("supported"))
                return images.optBoolean("supported") ? Support.YES : Support.NO;
            if (capabilities.has("vision")) return capabilities.optBoolean("vision") ? Support.YES : Support.NO;
        }
        return family(id);
    }

    // A model ID is a hint, never proof of supported input types.
    static Support family(String id) {
        String name = id.substring(id.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
        if (name.matches(".*(embedding|transcrib|audio|realtime|tts|whisper|moderation|imagen|image-gen|gpt-image|dall-e|veo-|text-to-speech).*"))
            return Support.NO;
        if (name.matches(".*(codex|deep-research|computer-use|robotics|native-image|image-preview|chatgpt-image|customtools).*"))
            return Support.UNKNOWN;
        if (name.matches("(gpt-(4o|4\\.1|4\\.5|4-turbo|[5-9]|[1-9][0-9]+)|o1|o3|o4|gemini-[2-9]|claude-(3|haiku|sonnet|opus|fable))([.:-].*)?")
                || name.contains("vision") || name.contains("-vl-")) return Support.LIKELY;
        return Support.UNKNOWN;
    }
}
