// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.net.*;
import java.security.*;
import java.util.*;
import org.json.*;

/** Unauthenticated public releases only. Never forward provider credentials. */
final class Releases {
    static final String VERSION="3.4.4";
    static String none() { return Words.noNewStableReleases(); }
    final String name,url,hash,version;
    final long size;
    private Releases(String n,String u,String h,String v,long bytes){name=n;url=u;hash=h;version=v;size=bytes;}
    static String repo(String value){
        String r=value.trim().replaceFirst("(?i)^https://github\\.com/","").replaceFirst("/(?:releases/?)?$","");
        if(!r.isEmpty()&&(!r.matches("[A-Za-z0-9][A-Za-z0-9-]{0,38}/[A-Za-z0-9_][A-Za-z0-9_.-]{0,99}")||r.contains("..")))
            throw new IllegalArgumentException(Words.useHttpsGithubComOwnerRepository());
        return r;
    }
    static String required(String value){
        String s=repo(value);if(s.isEmpty())throw new IllegalArgumentException(Words.enterAGithubRepositoryFirst());return s;
    }
    static boolean due(Config c){
        if(!c.enabled("updateAuto")||c.get("updateRepo","").isEmpty())return false;
        long now=System.currentTimeMillis();
        try{long last=Long.parseLong(c.get("updateTime","0"));if(now>=last&&now-last<86400000L)return false;}
        catch(NumberFormatException ignored){}
        c.prefs.edit().putString("updateTime",Long.toString(now)).apply();return true;
    }
    static boolean newer(String version){
        if(!version.matches("\\d{1,6}\\.\\d{1,6}\\.\\d{1,6}"))return false;
        String[] a=version.split("\\."), b=VERSION.split("\\.");
        for(int i=0;i<3;i++){int n=Integer.parseInt(a[i])-Integer.parseInt(b[i]);if(n!=0)return n>0;}
        return false;
    }
    static Releases parse(String repo,JSONObject data,boolean windows)throws Exception{
        return parse(repo,data,windows,false);
    }
    static Releases parse(String repo,JSONObject data,boolean windows,boolean test)throws Exception{
        String tag=data.getString("tag_name"),v=tag.replaceFirst("^v","");
        if(data.optBoolean("draft")||data.optBoolean("prerelease")||!newer(v))return null;
        JSONArray list=data.getJSONArray("assets");
        for(int i=0;i<list.length();i++){
            JSONObject item=list.getJSONObject(i);String n=item.getString("name");
            if(windows?!n.equals("Kadr-Windows-"+v+"-x64.zip"):
                    !n.equals((test?"Kadr-AI-Test-":"Kadr-AI-")+v+".apk"))continue;
            String url="https://github.com/"+required(repo)+"/releases/download/"+tag+"/"+n;
            String sha=item.optString("digest","");long size=item.optLong("size");
            if(!url.equalsIgnoreCase(item.getString("browser_download_url"))||!sha.matches("sha256:[a-fA-F0-9]{64}")||size<1||size>300000000)
                throw new IOException(Words.couldNotVerifyFileInformation());
            return new Releases(n,url,sha.substring(7),v,size);
        }
        throw new IOException(Words.noBuildAvailableForThisDevice());
    }
    static HttpURLConnection get(String url)throws IOException{
        for(int i=0;i<5;i++){
            URL target=new URL(url);
            if(!target.getProtocol().equals("https")||target.getUserInfo()!=null||target.getPort()!=-1||
                !Arrays.asList("api.github.com","github.com","release-assets.githubusercontent.com","objects.githubusercontent.com").contains(target.getHost()))
                throw new IOException(Words.invalidDownloadUrl());
            HttpURLConnection c=(HttpURLConnection)target.openConnection();
            c.setInstanceFollowRedirects(false);c.setConnectTimeout(10000);c.setReadTimeout(20000);
            c.setRequestProperty("User-Agent","Kadr-AI/"+VERSION);
            int code=c.getResponseCode();
            if(code==200)return c;
            String next=c.getHeaderField("Location");c.disconnect();
            if(code<300||code>=400||next==null)throw new IOException("GitHub · HTTP "+code);
            url=next;
        }
        throw new IOException(Words.tooManyRedirects());
    }
    static Releases latest(String name,boolean windows)throws Exception{
        return latest(name,windows,false);
    }
    static Releases latest(String name,boolean windows,boolean test)throws Exception{
        HttpURLConnection c=get("https://api.github.com/repos/"+required(name)+"/releases/latest");
        try(InputStream in=c.getInputStream()){
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];
            for(int n;(n=in.read(buf))!=-1;){if(out.size()+n>2000000)throw new IOException();out.write(buf,0,n);}
            return parse(name,new JSONObject(out.toString("UTF-8")),windows,test);
        }finally{c.disconnect();}
    }
    void download(File output)throws Exception{
        HttpURLConnection connection=get(url);
        try(InputStream input=connection.getInputStream()){verify(input,output);}finally{connection.disconnect();}
    }
    void verify(InputStream input,File output)throws Exception{
        if(!output.createNewFile())throw new IOException(Words.fileAlreadyExists());
        boolean ok=false;
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            long total=0;byte[] buf=new byte[32768];
            try(OutputStream stream=new FileOutputStream(output)){
                for(int n;(n=input.read(buf))!=-1;){
                    if(Thread.currentThread().isInterrupted()||(total+=n)>size)throw new IOException();
                    stream.write(buf,0,n);digest.update(buf,0,n);
                }
            }
            StringBuilder hex=new StringBuilder();for(byte b:digest.digest())hex.append(String.format(Locale.ROOT,"%02x",b&255));
            if(total!=size||!hash.equalsIgnoreCase(hex.toString()))throw new IOException(Words.fileFailedSha256Verification());
            ok=true;
        }finally{if(!ok)output.delete();}
    }
    static String error(Exception e){
        if(e instanceof IllegalArgumentException)return e.getMessage();
        return Words.couldNotVerifyReleaseOrFile();
    }
}
