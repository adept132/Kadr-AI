// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.math.BigInteger;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.util.*;
import org.json.*;

final class ChatAccount {
    static final String ISSUER="https://auth.openai.com", API="https://api.openai.com/v1";
    static final String TOKEN=ISSUER+"/api/accounts/oauth/token", DYNAMIC="dynamic_agent_client";
    static final String CLIENT="chat.client", HOST="chat.host", SCOPE="chatgpt.tokens.use.direct";
    private static String random(){
        byte[] b=new byte[32];new SecureRandom().nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }
    static String form(String... fields)throws Exception{
        StringJoiner j=new StringJoiner("&");
        for(int i=0;i<fields.length;i+=2)j.add(fields[i]+"="+URLEncoder.encode(fields[i+1],"UTF-8"));
        return j.toString();
    }
    static final String DISCOVERY=ISSUER+"/.well-known/openid-configuration",JWKS=ISSUER+"/.well-known/jwks.json";

    static String stage(String url,String form){
        if(DISCOVERY.equals(url))return Words.checkingTheSignInServer();
        if(JWKS.equals(url))return Words.fetchingSigningKeys();
        if(TOKEN.equals(url))return form!=null&&form.startsWith("grant_type=refresh_token")?Words.refreshingTheSession():Words.exchangingTheSignInCode();
        if(url.equals(API+"/models"))return Words.modelList();
        if(url.equals(API+"/responses"))return Words.modelRequest();
        return Words.revokingAccess();
    }
    static Vision.Problem failure(HttpURLConnection conn,int code,String step){
        String kind="",id=conn.getHeaderField("x-request-id");
        String type=conn.getContentType();
        if(type!=null&&type.toLowerCase(Locale.ROOT).contains("json")){
            try(InputStream in=conn.getErrorStream()){
                ByteArrayOutputStream buf=new ByteArrayOutputStream();
                byte[] block=new byte[1024];int n;
                while(in!=null&&buf.size()<16384&&(n=in.read(block))!=-1)buf.write(block,0,n);
                JSONObject err=new JSONObject(buf.toString("UTF-8")).optJSONObject("error");
                if(err!=null)kind=err.optString("code");
            }catch(Exception ignored){}
        }
        return new Vision.Problem(describe(step,code,kind,type,id));
    }
    static String describe(String step,int code,String kind,String type,String id){
        String detail;
        switch(kind){
            case "unsupported_country_region_territory":
            case "unsupported_country":
                detail=Words.serviceUnavailableInThisRegionCheck();break;
            case "subscription_sharing_user_not_eligible":
                detail=Words.thisAccountOrWorkspaceCannotUse();break;
            case "subscription_sharing_route_not_supported":
                detail=Words.yourChatgptSubscriptionDoesNotCover();break;
            case "chatpass_v2_scope_not_authorized":
            case "chatpass_v2_invalid_authorization_context":
                detail=Words.yourChatgptPermissionsDoNotAllow();break;
            default:
                if(code==403&&type!=null&&type.toLowerCase(Locale.ROOT).contains("text/html"))
                    detail=Words.accessWasDeniedInsteadOfReturning();
                else if(code==403)detail=Words.theServerDeniedAccessCheckThe();
                else if(code==401)detail=Words.sessionExpiredSignInWithChatgpt();
                else if(code==429)detail=Words.limitReachedCheckYourChatgptPlan();
                else if(code==407)detail=Words.yourSystemProxyRequiresAuthentication();
                else if(code>=500)detail=Words.serviceTemporarilyUnavailableTryAgainLater();
                else detail=Words.couldNotCompleteTheOpenaiRequest();
        }
        return "ChatGPT · "+step+" · HTTP "+code+"\n"+detail+(id!=null&&id.matches("req_[A-Za-z0-9_-]{6,100}")?Words.requestId()+id:"");
    }
    static void preflight()throws Exception{
        JSONObject cfg=request(DISCOVERY,null,null);
        if(!ISSUER.equals(cfg.optString("issuer"))||!JWKS.equals(cfg.optString("jwks_uri"))||
            !TOKEN.equals(cfg.optString("token_endpoint"))||!(ISSUER+"/api/accounts/authorize").equals(cfg.optString("authorization_endpoint")))
            throw new Vision.Problem(Words.chatgptUnexpectedSignInUrlsSign());
        JSONArray keys=request(JWKS,null,null).optJSONArray("keys");
        if(keys==null||keys.length()==0)throw new Vision.Problem(Words.chatgptNoSignatureVerificationKeys());
    }
    static JSONObject request(String url,String form,String token)throws Exception{
        HttpURLConnection conn=(HttpURLConnection)new URL(url).openConnection();
        try{
            conn.setInstanceFollowRedirects(false);conn.setUseCaches(false);
            conn.setRequestProperty("Accept","application/json");
            conn.setConnectTimeout(15000);conn.setReadTimeout(20000);
            if(token!=null)conn.setRequestProperty("Authorization","Bearer "+token);
            if(form!=null){
                conn.setRequestMethod("POST");conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type","application/x-www-form-urlencoded");
                try(OutputStream out=conn.getOutputStream()){out.write(form.getBytes("UTF-8"));}
            }
            int code=conn.getResponseCode();
            if(code/100!=2)throw failure(conn,code,stage(url,form));
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;
                while((n=in.read(b))!=-1){if(out.size()+n>4000000)throw new IOException();out.write(b,0,n);}
                return out.size()==0?new JSONObject():new JSONObject(out.toString("UTF-8"));
            }
        }catch(IOException|JSONException ex){
            throw new Vision.Problem("ChatGPT · "+stage(url,form)+" · "+(ex instanceof JSONException?
                Words.expectedAnOpenaiJsonResponseCheck():Words.couldNotReachTheServerCheck()));
        }finally{conn.disconnect();}
    }
    static String verify(String jwt,String client,String nonce,JSONArray keys)throws Exception{
        String[] parts=jwt.split("\\.",-1);
        if(parts.length!=3)throw new GeneralSecurityException();
        Base64.Decoder dec=Base64.getUrlDecoder();
        JSONObject header=new JSONObject(new String(dec.decode(parts[0]),"UTF-8"));
        if(!"RS256".equals(header.getString("alg")))throw new GeneralSecurityException();
        boolean ok=false;
        for(int i=0;i<keys.length();i++){
            JSONObject k=keys.getJSONObject(i);
            if(!header.getString("kid").equals(k.optString("kid"))||!"RSA".equals(k.optString("kty")))continue;
            PublicKey key=KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(
                new BigInteger(1,dec.decode(k.getString("n"))),new BigInteger(1,dec.decode(k.getString("e")))));
            Signature sig=Signature.getInstance("SHA256withRSA");
            sig.initVerify(key);sig.update((parts[0]+"."+parts[1]).getBytes("US-ASCII"));
            ok=sig.verify(dec.decode(parts[2]));break;
        }
        if(!ok)throw new GeneralSecurityException();
        JSONObject claims=new JSONObject(new String(dec.decode(parts[1]),"UTF-8"));
        JSONArray aud=claims.optJSONArray("aud");
        boolean match=client.equals(claims.optString("aud"));
        if(aud!=null)for(int j=0;j<aud.length();j++)match|=client.equals(aud.optString(j));
        if(!match||!client.equals(claims.optString("azp",client))||!ISSUER.equals(claims.getString("iss"))
            ||claims.getLong("exp")<=System.currentTimeMillis()/1000||!nonce.equals(claims.getString("nonce"))
            ||claims.getString("sub").isEmpty())throw new GeneralSecurityException();
        return claims.getString("sub");
    }
    static final class Login implements Closeable {
        final ServerSocket server;
        final String state=random(),nonce=random(),verifier=random(),redirect,client,host;
        Login(Config c)throws Exception{
            client=c.get(CLIENT,DYNAMIC);
            host=c.get(HOST,"urn:uuid:"+UUID.randomUUID());
            c.prefs.edit().putString(HOST,host).apply();
            server=new ServerSocket(0,4,InetAddress.getByName("127.0.0.1"));
            server.setSoTimeout(1000);
            redirect="http://127.0.0.1:"+server.getLocalPort()+"/auth/callback";
        }
        public void close()throws IOException{server.close();}
        String url()throws Exception{
            String challenge=Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
            return ISSUER+"/api/accounts/authorize?"+form("client_id",client,"ext_agent_host_id",host,
                "redirect_uri",redirect,"response_type","code","scope","openid profile email offline_access resource.invoke "+SCOPE,
                "resource",API,"state",state,"nonce",nonce,"code_challenge",challenge,"code_challenge_method","S256")
                +(client.equals(DYNAMIC)?"&"+form("agent_name_hint",Words.kadrAi()):"");
        }
        Map<String,String> callback(String line)throws Exception{
            if(line==null||!line.startsWith("GET /auth/callback?")||!line.contains(" HTTP/"))return null;
            Map<String,String> q=new HashMap<>();
            for(String pair:line.substring(line.indexOf('?')+1,line.indexOf(" HTTP/")).split("&")){
                int eq=pair.indexOf('=');
                if(eq>0&&q.put(pair.substring(0,eq),URLDecoder.decode(pair.substring(eq+1),"UTF-8"))!=null)return null;
            }
            return state.equals(q.get("state"))?q:null;
        }
        void finish(Config c)throws Exception{
            long end=System.nanoTime()+300000000000L;
            while(System.nanoTime()<end&&!Thread.currentThread().isInterrupted()){
                Map<String,String> q;
                try(Socket socket=server.accept()){
                    socket.setSoTimeout(2000);
                    InputStream input=socket.getInputStream();
                    StringBuilder line=new StringBuilder();
                    for(int i=0;i<16384;i++){int b=input.read();if(b<0||b==10)break;line.append((char)b);}
                    q=callback(line.toString());
                    if(q==null)continue;
                    socket.getOutputStream().write((Words.http11200OkContent()).getBytes("UTF-8"));
                }catch(SocketTimeoutException|IllegalArgumentException ex){continue;}
                if(q.containsKey("error"))throw new Vision.Problem(Words.signInCancelledOrDenied());
                String id=client.equals(DYNAMIC)?q.get("client_id"):client;
                if(DYNAMIC.equals(id)||q.containsKey("client_id")&&!Objects.equals(id,q.get("client_id")))
                    throw new Vision.Problem(Words.theAppIdDidNotMatch());
                if(id==null||id.isEmpty()||!q.containsKey("code"))throw new Vision.Problem(Words.signInCancelledOrDenied());
                JSONObject session=request(TOKEN,form("grant_type","authorization_code","client_id",id,
                    "code",q.get("code"),"code_verifier",verifier,"redirect_uri",redirect,"resource",API),null);
                String sub=verify(session.getString("id_token"),id,nonce,request(JWKS,null,null).getJSONArray("keys"));
                if(!sub.equals(c.get("chat.sub",sub)))throw new GeneralSecurityException();
                save(c,session,id,sub);return;
            }
            throw new Vision.Problem(Words.signInTimedOut());
        }
    }
    static void save(Config c,JSONObject s,String id,String sub)throws Exception{
        if(!Arrays.asList(s.getString("scope").split("\\s+")).contains(SCOPE))
            throw new Vision.Problem(Words.accessToChatgptUsageWasNot());
        if(s.getString("access_token").isEmpty()||s.getString("refresh_token").isEmpty())throw new GeneralSecurityException();
        s.remove("id_token");
        s.put("expires",System.currentTimeMillis()/1000+s.getLong("expires_in"));
        c.storeChat(s.toString(),id,sub);
    }
    static synchronized String access(Config c)throws Exception{
        if(!c.prefs.contains("chat.secret"))throw new Vision.Problem(Words.signInWithChatgptFirst());
        JSONObject s=new JSONObject(c.chatSession());
        if(s.getLong("expires")<System.currentTimeMillis()/1000+90){
            String client=c.get(CLIENT,"");
            JSONObject r=request(TOKEN,form("grant_type","refresh_token","client_id",client,
                "refresh_token",s.getString("refresh_token"),"resource",API),null);
            for(String k:new String[]{"scope","refresh_token"})if(!r.has(k))r.put(k,s.getString(k));
            save(c,r,client,c.get("chat.sub",""));s=r;
        }
        return s.getString("access_token");
    }
    static synchronized void logout(Config c)throws Exception{
        try{
            request(ISSUER+"/api/accounts/oauth/revoke",form("token",new JSONObject(c.chatSession()).getString("refresh_token"),
                "token_type_hint","refresh_token","client_id",c.get(CLIENT,"")),null);
        }finally{
            c.prefs.edit().remove("chat.secret").remove("chat.iv").remove("chat.model").commit();
        }
    }
}
