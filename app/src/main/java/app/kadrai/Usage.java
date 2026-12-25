// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import org.json.*;
import java.util.Locale;

final class Usage {
    long input = -1, output = -1, cached;
    double charge = -1;

    void read(Provider provider, JSONObject frame) {
        JSONObject usage = frame.optJSONObject("usage");
        if (provider == Provider.GEMINI) {
            usage = frame.optJSONObject("usageMetadata");
            if (usage == null) return;
            input = usage.optLong("promptTokenCount", input);
            long total = usage.optLong("totalTokenCount", -1);
            if (total >= input && input >= 0) output = total - input;
            else if (usage.has("candidatesTokenCount"))
                output = usage.optLong("candidatesTokenCount") + usage.optLong("thoughtsTokenCount");
            cached = usage.optLong("cachedContentTokenCount", cached);
            return;
        }
        if (provider == Provider.CLAUDE) {
            JSONObject message = frame.optJSONObject("message");
            if (message != null) usage = message.optJSONObject("usage");
            if (usage == null) return;
            if (usage.has("input_tokens")) {
                cached = usage.optLong("cache_read_input_tokens", cached);
                input = usage.optLong("input_tokens") + cached + usage.optLong("cache_creation_input_tokens");
            }
            output = usage.optLong("output_tokens", output);
            return;
        }
        if (usage == null) return;
        input = usage.optLong("prompt_tokens", input);
        output = usage.optLong("completion_tokens", output);
        JSONObject details = usage.optJSONObject("prompt_tokens_details");
        if (details != null) cached = details.optLong("cached_tokens", cached);
        if (provider == Provider.ROUTER) charge = usage.optDouble("cost", charge);
    }

    static String defaults(Provider p, String id) {
        return ModelPolicy.BUILTIN.rates(p,id);
    }

    static double[] rates(String text) {
        String[] values = text.trim().replace(',', '.').split("/", -1);
        if (values.length < 2 || values.length > 3) throw new IllegalArgumentException();
        double[] result = new double[3];
        for (int i = 0; i < values.length; i++) {
            double rate = Double.parseDouble(values[i].trim());
            if (!Double.isFinite(rate) || rate < 0 || rate > 100000000) throw new IllegalArgumentException();
            result[i] = rate;
        }
        if (values.length == 2) result[2] = result[0];
        return result;
    }

    double estimate(String tariff) {
        if (charge >= 0 && Double.isFinite(charge)) return charge;
        if (input < 0 || output < 0 || tariff.isEmpty()) return -1;
        double[] price = rates(tariff);
        long reused = Math.min(input, Math.max(cached, 0));
        return ((input - reused) * price[0] + output * price[1] + reused * price[2]) / 1000000;
    }

    static String compact(double amount) {
        if(amount<0)return Words.noData();
        if(amount>0&&amount<0.000001)return "<$0.000001";
        return dollars(amount).replaceFirst("0+$","").replaceFirst("\\.$","");
    }
    static String dollars(double amount) {
        return amount < 0 ? Words.noData() : String.format(Locale.US, "$%.6f", amount);
    }
}
