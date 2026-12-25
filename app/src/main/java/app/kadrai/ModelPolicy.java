// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.time.*;
import java.util.*;
import org.json.*;

/** Reviewed metadata. An update may change model data, never provider URLs or credentials. */
final class ModelPolicy {
    static final int MAX_BYTES=131072;
    static final String SLOT="catalog.signed.v1";
    static final ModelPolicy BUILTIN=seed();
    final long revision;
    final LocalDate updated;
    final Map<String,Entry> rows=new LinkedHashMap<>();

    static final class Entry {
        final String provider,id,rates,images,replacement;
        final LocalDate until;
        final boolean automatic,listed;
        Entry(JSONObject o)throws Exception{
            provider=o.getString("provider");
            id=o.getString("id");
            rates=o.getString("rates");
            images=o.getString("images");
            replacement=o.getString("replacement");
            listed=o.getBoolean("listed");
            automatic=o.getBoolean("auto");
            String end=o.getString("until");
            until=end.isEmpty()?null:LocalDate.parse(end);
            if(!provider.matches("OPENAI|GEMINI|CLAUDE|ROUTER|GROQ|MISTRAL")
                    ||!id.matches("[A-Za-z0-9][a-zA-Z0-9._:/-]{0,159}")||id.contains("..")
                    ||!images.matches("yes|no|unknown")||rates.length()>80
                    ||automatic&&(!"yes".equals(images)||rates.isEmpty()||!listed)
                    ||replacement.equals(id))throw new IOException();
            if(!rates.isEmpty()){
                if(!rates.matches("[0-9]+(\\.[0-9]+)?(/[0-9]+(\\.[0-9]+)?){2}"))throw new IOException();
                double[] prices=Usage.rates(rates);
                if(automatic&&(prices[0]<=0||prices[1]<=0))throw new IOException();
            }
        }
        boolean retired(LocalDate day){return until!=null&&!day.isBefore(until);}
        String key(){return provider+":"+id;}
    }
    private ModelPolicy(byte[] bytes)throws Exception{
        JSONObject root=new JSONObject(new String(bytes,StandardCharsets.UTF_8));
        revision=root.getLong("revision");
        updated=LocalDate.parse(root.getString("updated"));
        JSONArray list=root.getJSONArray("models");
        if(root.getInt("schema")!=1||revision<=0||list.length()==0||list.length()>400)throw new IOException();
        for(int i=0;i<list.length();i++){
            Entry row=new Entry(list.getJSONObject(i));
            if(rows.put(row.key(),row)!=null)throw new IOException();
        }
        for(Entry row:rows.values())if(!row.replacement.isEmpty()){
            Entry to=rows.get(row.provider+":"+row.replacement);
            if(to==null||!to.listed||!to.replacement.isEmpty()||to.retired(updated))throw new IOException();
        }
        if(!rows.containsKey("OPENAI:gpt-6-luna"))throw new IOException();
    }
    static LocalDate today(){return LocalDate.now(ZoneOffset.UTC);}
    private static ModelPolicy seed(){
        try{return new ModelPolicy(Base64.getDecoder().decode(ModelSeed.DATA));}
        catch(Exception ex){throw new IllegalStateException(ex);}
    }
    static ModelPolicy verify(String signed)throws Exception{
        if(signed.length()>MAX_BYTES)throw new IOException();
        String[] parts=signed.trim().split("\n",-1);
        if(parts.length!=2)throw new IOException();
        byte[] data=Base64.getDecoder().decode(parts[1]);
        PublicKey key=KeyFactory.getInstance("RSA").generatePublic(
            new X509EncodedKeySpec(Base64.getDecoder().decode(ModelSeed.KEY)));
        Signature verifier=Signature.getInstance("SHA256withRSA");
        verifier.initVerify(key);
        verifier.update(data);
        if(!verifier.verify(Base64.getDecoder().decode(parts[0])))throw new SignatureException();
        ModelPolicy value=new ModelPolicy(data);
        if(!value.rows.keySet().containsAll(BUILTIN.rows.keySet()))throw new IOException();
        return value;
    }
    static ModelPolicy load(String signed){
        if(!signed.isEmpty())try{
            ModelPolicy saved=verify(signed);
            if(saved.revision>BUILTIN.revision&&!saved.updated.isBefore(BUILTIN.updated))return saved;
        }catch(Exception ignored){}
        return BUILTIN;
    }
    static synchronized boolean install(Config c,String signed)throws Exception{
        ModelPolicy value=verify(signed),current=c.policy();
        if(value.revision<current.revision||value.updated.isBefore(current.updated)
                ||!value.rows.keySet().containsAll(current.rows.keySet()))throw new IOException();
        if(value.revision==current.revision)return false;
        if(!c.prefs.edit().putString(SLOT,signed).commit())throw new IOException();
        c.migrateModels();
        return true;
    }
    static String fetch(String repo)throws Exception{
        String url="https://github.com/"+Releases.required(repo)+"/releases/download/model-catalog/Kadr-models-v1.signed";
        HttpURLConnection conn=Releases.get(url);
        try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[4096];
            for(int n;(n=in.read(buf))!=-1;){
                if(out.size()+n>MAX_BYTES||Thread.interrupted())throw new IOException();
                out.write(buf,0,n);
            }
            return out.toString("US-ASCII");
        }finally{conn.disconnect();}
    }
    static String refresh(Config c,String repo,boolean background){
        try{
            String signed=fetch(repo);
            if(background&&(!repo.equals(c.get("updateRepo",""))||!c.enabled("modelAuto")))return status(c);
            install(c,signed);
            c.prefs.edit().putBoolean("modelFetchError",false).apply();
            return status(c);
        }catch(Exception e){
            c.prefs.edit().putBoolean("modelFetchError",true).apply();
            return status(c);
        }
    }
    static boolean due(Config c){
        if(!c.enabled("modelAuto")||c.get("updateRepo","").isEmpty())return false;
        long now=System.currentTimeMillis(),last=0;
        try{last=Long.parseLong(c.get("modelTime","0"));}catch(NumberFormatException ignored){}
        if(now>=last&&now-last<86400000L)return false;
        c.prefs.edit().putString("modelTime",String.valueOf(now)).apply();
        return true;
    }
    Entry lookup(Provider p,String id){
        Entry row=rows.get(p.name()+":"+id);
        if(row==null&&p==Provider.OPENAI)
            row=rows.get("OPENAI:"+id.replaceFirst("-[0-9]{4}-[0-9]{2}-[0-9]{2}$",""));
        return row;
    }
    String rates(Provider p,String id){
        Entry row=lookup(p,id);
        return row==null?(p==Provider.LOCAL?"0/0":""):row.rates;
    }
    boolean offered(Provider p,String id){
        Entry row=lookup(p,id);
        return row==null||row.listed&&!row.retired(today());
    }
    String[] ids(Provider p){
        if(p==Provider.CUSTOM)return new String[]{""};
        if(p==Provider.LOCAL)return new String[]{"local-model"};
        List<String> ids=new ArrayList<>();
        LocalDate day=today();
        for(Entry row:rows.values())if(row.provider.equals(p.name())&&row.listed&&!row.retired(day))ids.add(row.id);
        return ids.toArray(new String[0]);
    }
    static boolean costsNoMore(String oldRate,String nextRate){
        if(oldRate.isEmpty()||nextRate.isEmpty())return false;
        try{
            double[] old=Usage.rates(oldRate),next=Usage.rates(nextRate);
            for(int i=0;i<3;i++)if(next[i]>old[i])return false;
            return true;
        }catch(IllegalArgumentException e){return false;}
    }
    String migrate(Config c,Provider p,String id){
        Entry row=lookup(p,id);
        if(row==null||row.replacement.isEmpty()||row.listed&&!row.retired(today()))return id;
        Entry next=lookup(p,row.replacement);
        if(next==null||!next.listed||next.retired(today())||!"yes".equals(next.images))return id;
        return c.available(p,next.id)&&costsNoMore(c.tariff(p,id),c.tariff(p,next.id))?next.id:id;
    }
    static String status(Config c){
        ModelPolicy policy=c.policy();
        StringBuilder s=new StringBuilder(Words.modelRegistry()+" · "+policy.updated+" · "+policy.revision);
        if(c.enabled("modelFetchError"))s.append('\n').append(Words.modelUpdateFailed());
        String change=c.get("modelMigration","");
        if(!change.isEmpty())s.append('\n').append(Words.modelsChanged()).append(change);
        LocalDate day=today();
        for(Entry e:policy.rows.values())if(e.until!=null&&e.until.isAfter(day)&&!e.until.isAfter(day.plusDays(120)))
            s.append('\n').append(e.id).append(" · ").append(Words.modelOff()).append(e.until)
                .append(e.replacement.isEmpty()?"":" → "+e.replacement);
        return s.toString();
    }
}
