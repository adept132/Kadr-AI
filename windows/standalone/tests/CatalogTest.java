// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

public class CatalogTest {
    private static void reject(Config c,String signed)throws Exception{
        String before=c.get(ModelPolicy.SLOT,"");
        try{ModelPolicy.install(c,signed);throw new AssertionError("Accepted an invalid update");}
        catch(java.io.IOException|java.security.GeneralSecurityException|IllegalArgumentException expected){}
        assert before.equals(c.get(ModelPolicy.SLOT,""));
    }
    public static void main(String[] args)throws Exception{
        System.setProperty("kadr.home",Files.createTempDirectory("kadr-models-").toString());
        Config c=new Context().config;
        Provider p=Provider.OPENAI;
        String luna=Review.LUNA,old="gpt-4.1-mini",nano="gpt-5.4-nano",secret=UUID.randomUUID().toString();
        assert c.model(p).equals(luna);
        assert !Arrays.asList(c.models(p)).contains(nano);
        assert !Arrays.asList(c.models(p)).contains(old);
        var row=c.policy().lookup(p,old+"-2025-04-14");
        assert row!=null&&!row.retired(LocalDate.parse("2027-01-13"));
        assert row.retired(LocalDate.parse("2027-01-14"));
        assert !c.allowed(p,"gpt-5-mini",false)&&!c.allowed(p,nano,true);
        assert c.automatic(p,nano).equals(luna);
        assert !c.allowed(p,"gpt-4.1-nano",false)&&c.automatic(p,"gpt-4.1-nano").isEmpty();
        c.save(p,p.endpoint,old,"test",secret);
        c.prefs.edit().putString("fallback",new Plan.Target(p,nano,p.endpoint).encode())
            .putString("CUSTOM.model",old).putString("chat.model",old).putString("budget","0.04").apply();
        var profile=Profiles.capture(c,false);
        String sealed=c.get("OPENAI.secret","");
        assert !sealed.isEmpty();
        c=new Context().config;
        assert c.model().equals(luna)&&Plan.role(c,"fallback").model.equals(luna);
        assert c.token().equals(secret)&&c.get("OPENAI.secret","").equals(sealed);
        assert c.model(Provider.CUSTOM).equals(old)&&c.chatModel().equals(old);
        assert c.limit()==.04&&!c.notice().isEmpty();
        Profiles.apply(c,profile,false);
        assert c.model().equals(luna)&&c.token().equals(secret)&&profile.getString("model").equals(old);
        String rate="rate:OPENAI:"+p.endpoint+":"+luna;
        c.prefs.edit().putString(rate,"8/10/1").apply();
        Profiles.apply(c,profile,false);
        assert c.model().equals(old)&&c.tariff(p,luna).equals("8/10/1")&&c.automatic(p,nano).isEmpty();
        c.prefs.edit().remove(rate).apply();
        c.migrateModels();
        assert c.model().equals(luna);
        c.unavailable(new Plan.Target(p,luna,p.endpoint));
        assert !c.allowed(p,luna,true)&&c.allowed(p,luna,false);
        c.prefs.edit().putString(c.blockKey(p,luna),Long.toString(System.currentTimeMillis()-86400001L)).apply();
        assert c.allowed(p,luna,true);
        var list=new ModelCatalog(System.currentTimeMillis());
        list.entries.put(luna,new ModelCatalog.Entry(luna,luna,ModelCatalog.Support.YES));
        c.cache(p,list);
        assert !c.allowed(p,Review.TERRA,true)&&c.automatic(p,Review.TERRA).equals(luna);
        assert !ModelPolicy.due(c);
        c.prefs.edit().putBoolean("modelAuto",true).apply();
        assert !ModelPolicy.due(c);
        c.prefs.edit().putString("updateRepo","sample/project").apply();
        assert ModelPolicy.due(c)&&!ModelPolicy.due(c);
        String signed=Files.readString(Path.of(args[0]));
        ModelPolicy checked=ModelPolicy.verify(signed);
        assert checked.revision==c.policy().revision;
        assert !ModelPolicy.install(c,signed);
        reject(c,(signed.startsWith("A")?"B":"A")+signed.substring(1));
        reject(c,signed.substring(0,signed.indexOf('\n')+1)+"YQ==");
        reject(c,"x".repeat(ModelPolicy.MAX_BYTES+1));
        assert c.token().equals(secret);
        System.out.println("PASS catalog, profiles, credentials, cost guards, deadlines, cache, schedule and signatures");
    }
}
