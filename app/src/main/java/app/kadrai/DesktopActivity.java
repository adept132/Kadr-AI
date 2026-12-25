// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.net.*;
import android.os.*;
import android.view.WindowManager;
import android.widget.*;
import android.util.Base64;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.json.*;

public final class DesktopActivity extends Panel {
    private static final String NAME="kadrai_pc_v1";
    private Link session;
    private TextView status,code;
    private Button start;
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        title(Words.kadrForWindows());
        LinearLayout box=card(Words.usbConnection());
        hint(box,Words.connectYourTabletToATrusted());
        hint(box,Words.pcImagesAndQuestionsUseYour());
        code=text(box,"",26,GREEN);code.setVisibility(android.view.View.GONE);
        status=hint(box,Words.notConnected());
        start=button(Words.showCode(),v->{
            if(session!=null){disconnect();return;}
            if(!c.local()&&!c.configured()){toast(Words.setUpAnAnswerSource());return;}
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            start.setText(Words.disconnect());status.setText(Words.creatingCode());
            session=new Link();io.execute(session);
        });
    }
    void disconnect(){
        Link old=session;session=null;
        if(old!=null)old.close();
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        code.setVisibility(android.view.View.GONE);code.setText("");status.setText(Words.connectionClosed());start.setText(Words.showCode());
    }
    @Override protected void onStop(){disconnect();super.onStop();}

    static JSONObject receive(DataInputStream in,int max)throws Exception{
        int n=in.readInt();if(n<2||n>max)throw new IOException();
        byte[] bytes=new byte[n];in.readFully(bytes);
        return new JSONObject(new String(bytes,StandardCharsets.UTF_8));
    }
    static void send(DataOutputStream out,JSONObject message)throws IOException{
        byte[] bytes=message.toString().getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);out.write(bytes);out.flush();
    }
    static String proof(String pin,String payload)throws Exception{
        Mac mac=Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(pin.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
        return Base64.encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
    }
    final class Link implements Runnable {
        private volatile boolean stopped;
        private volatile LocalServerSocket listener;
        private volatile LocalSocket peer;
        private final Engine engine=new Engine();
        private final List<File> files=new ArrayList<>();
        private JSONObject row;
        void close(){
            if(stopped)return;
            stopped=true;engine.cancel();
            // On Android closing the descriptor alone may leave accept() blocked.
            LocalServerSocket server=listener;
            LocalSocket socket=peer;
            if(server!=null){
                try{android.system.Os.shutdown(server.getFileDescriptor(),android.system.OsConstants.SHUT_RDWR);}
                catch(Exception ignored){}
                try{server.close();}catch(IOException ignored){}
            }
            if(socket!=null){
                try{socket.shutdownInput();}catch(IOException ignored){}
                try{socket.close();}catch(IOException ignored){}
            }
        }
        void update(String value){post(()->{if(session==this)status.setText(value);});}
        void clear(){
            for(File file:files)file.delete();
            files.clear();row=null;
        }
        JSONObject request(JSONObject job)throws Exception{
            if(stopped)throw new InterruptedException();
            if(job.has("images")){
                clear();
                JSONArray images=job.getJSONArray("images");
                if(images.length()<1||images.length()>5)throw new Vision.Problem(Words.select15Images());
                History.Attempt g=null;
                for(int i=0;i<images.length();i++){
                    byte[] jpg=Base64.decode(images.getString(i),Base64.DEFAULT);
                    android.graphics.BitmapFactory.Options opts=new android.graphics.BitmapFactory.Options();
                    opts.inJustDecodeBounds=true;
                    android.graphics.BitmapFactory.decodeByteArray(jpg,0,jpg.length,opts);
                    if(opts.outWidth<=0||opts.outHeight<=0||Math.max(opts.outWidth,opts.outHeight)>3200)
                        throw new Vision.Problem(Words.invalidImageSize());
                    File file=File.createTempFile("pc-", ".jpg",getCacheDir());
                    files.add(file);
                    try(FileOutputStream stream=new FileOutputStream(file)){stream.write(jpg);}
                    Uri uri=Uri.fromFile(file);
                    if(g==null)g=new History.Attempt(uri,-1,SystemClock.elapsedRealtime());else g.images.add(uri);
                }
                g.manual=true;
                g.answer=engine.analyze(DesktopActivity.this,g,c,t->{});
                row=g.result(c);
                JSONArray topics=new JSONArray();
                for(String id:TaskFlow.topics(row).keySet())topics.put(id);
                return new JSONObject().put("answer",AnswerView.plain(g.answer)).put("model",row.optString("model"))
                    .put("cost",row.optDouble("cost",-1)).put("incomplete",TaskFlow.incomplete(row)).put("topics",topics);
            }
            if(row==null)throw new Vision.Problem(Words.sendAnImageFirst());
            String id=job.getString("topic");
            JSONObject turn=engine.follow(DesktopActivity.this,c,row,id,job.getString("question").trim());
            TaskFlow.append(row,id,turn);
            return new JSONObject().put("answer",AnswerView.plain(turn.getString("a")))
                .put("cost",turn.optDouble("cost",-1)).put("model",turn.getString("model"));
        }
        public void run(){
            String end=Words.disconnected();
            try{
                if(stopped)return;
                SecureRandom rng=new SecureRandom();
                String pin=String.format(Locale.US,"%08d",rng.nextInt(100000000));
                listener=new LocalServerSocket(NAME);
                post(()->{if(session==this){code.setVisibility(android.view.View.VISIBLE);code.setText(pin);status.setText(Words.waitingForPcThreeAttempts());}});
                for(int trial=0;trial<3&&!stopped;trial++){
                    try(LocalSocket client=listener.accept()){
                        peer=client;
                        if(stopped)break;
                        int uid=client.getPeerCredentials().getUid();
                        if(uid!=2000&&uid!=0)continue;
                        client.setSoTimeout(12000);
                        DataInputStream in=new DataInputStream(client.getInputStream());
                        DataOutputStream out=new DataOutputStream(client.getOutputStream());
                        String challenge=UUID.randomUUID().toString();
                        send(out,new JSONObject().put("challenge",challenge));
                        JSONObject hello=receive(in,512);
                        String pair=challenge+"|"+hello.getString("nonce");
                        if(!MessageDigest.isEqual(proof(pin,"pc|"+pair).getBytes(StandardCharsets.UTF_8),
                            hello.optString("proof").getBytes(StandardCharsets.UTF_8))){
                            update(Words.incorrectCodeAttemptsLeft()+(2-trial));continue;
                        }
                        send(out,new JSONObject().put("proof",proof(pin,"android|"+pair)));
                        post(()->{if(session==this)code.setText(Words.pcConnected());});
                        client.setSoTimeout(0);
                        while(!stopped){
                            update(Words.waitingForAnImageOrQuestion());
                            JSONObject job=receive(in,12000000);
                            update(Words.processingPcRequest());
                            JSONObject result;
                            try{result=request(job);}
                            catch(Exception e){
                                result=new JSONObject().put("error",e instanceof Vision.Problem?e.getMessage():Words.couldNotProcessTheRequest());
                            }
                            send(out,result);
                        }
                        break;
                    }
                }
            }catch(EOFException ignored){}
            catch(Exception e){end=Words.connectionLostCreateANewCode();}
            finally{
                clear();close();
                try{if(listener!=null)listener.close();}catch(IOException ignored){}
                String reason=end;
                post(()->{if(session==this){disconnect();status.setText(reason);}});
            }
        }
    }
}
