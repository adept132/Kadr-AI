// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.SharedPreferences;
import org.json.*;
import java.util.*;

final class Profiles {
    private static final String[] NUMBERS={"format","minutes","batch","left","top","right","bottom","theme","scale"};
    private static final int[] DEFAULTS={0,0,1,0,0,0,0,0,100};
    private static final int[] MAX={4,1440,5,90,90,90,90,2,150};
    static JSONObject capture(Config c,boolean portable) throws JSONException {
        JSONObject data=new JSONObject().put("schema",1).put("stream",c.streaming()).put("autoSeries",c.autoSeries())
            .put("textOnly",c.enabled("textOnly")).put("prompt",c.prompt()).put("budget",c.get("budget","0"))
            .put("provider",c.provider().name()).put("model",c.model()).put("price",c.tariff());
        for (int i=0;i<NUMBERS.length;i++) data.put(NUMBERS[i],c.number(NUMBERS[i],DEFAULTS[i]));
        if (!portable) {
            data.put("reviewLimit",c.reviewLimit()).put("smartMode",c.smartMode());
            for(String flag:new String[]{"arithmetic","learn","alwaysJudge","economy","focus","reuse","smartChat","smartGemini","smartPaid"}) data.put(flag,c.enabled(flag));
            data.put("sections",c.prefs.getBoolean("sections",true)).put("reasoning",c.number("reasoning",0)).put("tasksOnly",c.tasksOnly()).put("subject",c.subject()).put("strategy",c.route()).put("url",c.url());
            for (String key:Plan.ROLES) data.put(key,c.get(key,""));
        }
        return data;
    }

    static void validate(JSONObject data) throws Exception {
        if (data.getInt("schema")!=1) throw new JSONException("schema");
        for (int i=0;i<NUMBERS.length;i++) {
            int v=data.getInt(NUMBERS[i]);
            if (v<0 || v>MAX[i]) throw new JSONException(NUMBERS[i]);
        }
        if (data.getInt("batch")==0 || data.getInt("left")+data.getInt("right")>90 ||
            data.getInt("top")+data.getInt("bottom")>90 ||
            !Arrays.asList(85,100,115,130,150).contains(data.getInt("scale"))) throw new JSONException("size");
        Provider provider=Provider.valueOf(data.getString("provider"));
        String model=data.getString("model");
        if (model.trim().isEmpty() || model.length()>200 || model.matches("(?s).*\\p{Cntrl}.*")
                || (provider==Provider.GEMINI && !model.matches("[A-Za-z0-9._-]+"))) throw new JSONException("model");
        double budget=Double.parseDouble(data.getString("budget"));
        if (!Double.isFinite(budget) || budget<0 || data.getString("prompt").trim().isEmpty() ||
                data.getString("prompt").length()>16000) throw new JSONException("limits");
        if (!data.getString("price").isEmpty()) Usage.rates(data.getString("price"));
        data.getBoolean("stream");
        data.getBoolean("textOnly");
    }

    static void apply(Config c,JSONObject data,boolean portable) throws Exception {
        validate(data);
        Provider p=Provider.valueOf(data.getString("provider"));
        String id=data.getString("model");
        if ((p==Provider.CUSTOM || p==Provider.LOCAL) && (portable || !c.address(p).equals(data.getString("url"))))
            throw new Vision.Problem(Words.customApiSettingsCanOnlyBe());
        String subject=portable ? "" : data.getString("subject");
        if (!subject.isEmpty() && !c.prefs.contains("subject."+subject))
            throw new Vision.Problem(Words.thisProfileSSubjectWasDeleted());
        SharedPreferences.Editor e=c.prefs.edit().putString("provider",p.name()).putString(p.name()+".model",id)
            .putString("prompt",data.getString("prompt")).putString("budget",data.getString("budget"))
            .putString("rate:"+p.name()+":"+c.address(p)+":"+id,data.getString("price"))
            .putBoolean("stream",data.getBoolean("stream")).putBoolean("autoSeries",data.optBoolean("autoSeries")).putBoolean("textOnly",data.getBoolean("textOnly"))
            .putString("subject",subject).putString("strategy",portable?"one":data.getString("strategy"));
        e.putInt("reasoning",portable?0:Math.min(2,Math.max(0,data.optInt("reasoning",0))));
        if(!portable)e.putInt("smartMode",data.optInt("smartMode",Smart.FREE)).putString("reviewLimit",Double.toString(data.optDouble("reviewLimit",0)));
        if(!portable) e.putBoolean("sections",data.optBoolean("sections",true)).putBoolean("tasksOnly",data.optBoolean("tasksOnly",true));
        for(String flag:new String[]{"arithmetic","learn","alwaysJudge","economy","focus","reuse","smartChat","smartGemini","smartPaid"}) e.putBoolean(flag,!portable && data.optBoolean(flag,false));
        for (String key:Plan.ROLES) e.putString(key,portable?"":data.getString(key));
        for (String key:NUMBERS) e.putInt(key,data.getInt(key));
        e.apply();
        c.migrateModels();
    }
}
