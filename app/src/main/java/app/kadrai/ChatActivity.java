// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import java.util.*;
import org.json.*;

public final class ChatActivity extends Panel {
    private volatile ChatAccount.Login login;
    private boolean busy;
    @Override protected void onCreate(Bundle state){super.onCreate(state);render("");}
    @Override protected void onDestroy(){
        if(login!=null)try{login.close();}catch(Exception ignored){}
        super.onDestroy();
    }
    private void render(String info){render(info,false);}
    private void render(String info,boolean failed){
        title(Words.chatgptSubscription());
        LinearLayout box=card(c.chat()&&c.configured()?Words.usingYourChatgptPlan():Words.connectChatgpt());
        hint(box,Words.forEligiblePlusAndProAccounts());
        if(failed){
            glyph(text(box,Words.connectionError(info),16,ALERT),"info",ALERT);
            android.widget.TextView detail=hint(box,info);
            detail.setVisibility(android.view.View.GONE);
            button(box,Words.details(),v->detail.setVisibility(detail.isShown()?android.view.View.GONE:android.view.View.VISIBLE));
            button(box,Words.otherSource(),v->{if(idle()){
                setResult(RESULT_OK,new Intent().putExtra("source",true));finish();
            }});
        }else if(!info.isEmpty())text(box,info,16,busy?GREY:GREEN);
        if(c.chat()&&c.configured())hint(box,Words.model()+c.chatModel()+Words.oneModelWithNoPaidFallback());
        button(box,Words.manageLimits(),v->open("https://chatgpt.com/settings/usage"));
        if(busy)return;
        button(box,failed?Words.retryCheck():Words.testConnection(),v->run(Words.checkingAccess(),()->{
            ChatAccount.preflight();
            show(Words.openaiSignInServerAndSigning());
        }));
        if(c.prefs.contains("chat.secret")){
            button(box,Words.selectASubscriptionModel(),v->catalog());
            button(box,Words.signOutOfChatgpt(),v->run(Words.signingOut(),()->{
                ChatAccount.logout(c);show(Words.signedOutSelectTheApiTo());
            }));
        }else{
            button(box,Words.signInWithChatgpt(),v->run(Words.completeSignInInYourBrowser(),()->{
                try(ChatAccount.Login l=new ChatAccount.Login(c)){
                    login=l;
                    String url=l.url();
                    runOnUiThread(()->{if(!isDestroyed())open(url);});
                    l.finish(c);
                }finally{login=null;}
                show(Words.signedInSelectAModelIncluded());
            }));
            if(c.prefs.contains(ChatAccount.CLIENT))button(box,Words.disconnectToSwitchAccounts(),v->{
                if(idle()){c.prefs.edit().remove(ChatAccount.CLIENT).remove("chat.sub").apply();render("");}
            });
        }
        if(c.chat())button(box,Words.backToApiSettings(),v->{
            if(idle()){c.prefs.edit().putBoolean("useChat",false).apply();render(Words.previousApiStrategyRestored());}
        });
    }
    private void open(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE));}
        catch(Exception ex){toast(Words.installABrowserToSignIn());}
    }
    interface Job{void start()throws Exception;}
    private void run(String status,Job j){
        if(!idle()||busy)return;
        busy=true;render(status);
        io.execute(()->{
            try{j.start();}
            catch(Exception e){
                String reason=e instanceof Vision.Problem&&e.getMessage()!=null?e.getMessage():Words.couldNotCompleteTheOperationCheck();
                runOnUiThread(()->{if(!isDestroyed()){busy=false;render(reason,true);}});
            }
        });
    }
    private void show(String status){
        runOnUiThread(()->{if(!isDestroyed()){busy=false;render(status);}});
    }
    private void catalog(){
        run(Words.loadingAvailableModels(),()->{
            JSONArray a=ChatAccount.request(ChatAccount.API+"/models",null,ChatAccount.access(c)).getJSONArray("models");
            List<String> ids=new ArrayList<>(),labels=new ArrayList<>();
            for(int i=0;i<a.length();i++){
                JSONObject m=a.getJSONObject(i);
                if(!"list".equals(m.optString("visibility")))continue;
                ids.add(m.getString("slug"));labels.add(m.optString("display_name",m.getString("slug")));
            }
            if(ids.isEmpty())throw new Vision.Problem(Words.noModelsAvailableForThisAccount());
            runOnUiThread(()->{
                if(isDestroyed())return;
                busy=false;render(Words.selectAModelThatSupportsImages());
                new ChoiceSheet(this,Words.useChatgptPlan()).items(labels.toArray(new String[0]),(d,n)->{
                        if(!idle())return;
                        c.prefs.edit().putString("chat.model",ids.get(n)).putBoolean("useChat",true).apply();
                        render(Words.connectedStartMonitoringFromTheHome());
                    }).show();
            });
        });
    }
}
