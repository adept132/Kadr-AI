// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.json.*;

public final class ProfilesActivity extends Panel {
    @Override protected void onCreate(Bundle b) { super.onCreate(b); render(); }

    private void render() {
        title(Words.settingsProfiles());
        LinearLayout saved=card(Words.onThisDevice());
        hint(saved,Words.profilesSaveTheMainModelInstructions());
        button(saved,Words.saveCurrentSettings(),v->{
            LinearLayout box=column();
            EditText input=field(box,Words.name(),"",false);
            form(Words.newProfile(),box,()->{
                String name=input.getText().toString().trim();
                if (name.isEmpty() || name.length()>60 || c.prefs.contains("profile."+name)) {
                    input.setError(Words.enterAUniqueNameUpTo()); return false;
                }
                try {
                    c.prefs.edit().putString("profile."+name,Profiles.capture(c,false).toString()).apply();
                    render();return true;
                } catch (Exception ex) { toast(Words.couldNotSave());return false; }
            });
        });
        for (String key:new TreeSet<>(c.prefs.getAll().keySet())) if (key.startsWith("profile."))
            button(saved,key.substring(8),v->new ChoiceSheet(this,key.substring(8)).items(new String[]{Words.apply(),Words.delete()},(d,i)->{
                    if (i==0) preview(c.get(key,""),false);
                    else confirm(Words.deleteProfile(),()->{c.prefs.edit().remove(key).apply();render();});
                }).show());
        LinearLayout transfer=card(Words.transferSettings());
        hint(transfer,Words.jsonIncludesThePrimaryModelInstructions());
        button(transfer,Words.exportToFile(),v->{
            if (c.provider()==Provider.CUSTOM || c.provider()==Provider.LOCAL) {toast(Words.selectABuiltInProviderTo());return;}
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/json")
                .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"Kadr-profile.json"),1);
        });
        button(transfer,Words.importFromFile(),v->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),2));
        LinearLayout sharing=card(Words.shareAnswers());
        hint(sharing,Words.openAnswersFromAnotherDeviceUsing());
        button(sharing,Words.openTextAnswer(),v->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .setType("text/plain").addCategory(Intent.CATEGORY_OPENABLE),3));
    }

    private void preview(String json,boolean portable) {
        try {
            JSONObject data=new JSONObject(json);
            Profiles.validate(data);
            String prompt=data.getString("prompt");
            confirm(Words.apply2()+data.getString("provider")+" · "+data.getString("model")+"?\n\n"+
                    (portable?Words.singleModelNoSubject():Words.strategy()+data.getString("strategy"))+
                    Words.usdLimit()+data.getString("budget")+"\n\n"+prompt,()->{
                try { Profiles.apply(c,data,portable);finish(); }
                catch(Exception e) { toast(e instanceof Vision.Problem ? e.getMessage() : Words.checkTheProfile()); }
            });
        } catch(Exception e) {toast(Words.invalidProfileFormat());}
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (result!=RESULT_OK || data==null || data.getData()==null || !idle()) return;
        Uri uri=data.getData();
        io.execute(()->{
            try {
                if (request==1) {
                    byte[] bytes=Profiles.capture(c,true).toString(2).getBytes("UTF-8");
                    try (OutputStream out=getContentResolver().openOutputStream(uri,"wt")) {out.write(bytes);}
                    post(()->toast(Words.profileSaved()));
                } else {
                    try (InputStream in=getContentResolver().openInputStream(uri)) {
                        String json=new String(Library.read(in,262144),"UTF-8");
                        if (request==2) post(()->preview(json,true));
                        else post(()->new ActionPanel.Builder(this).setTitle(Words.answerFromAnotherDevice())
                            .setMessage(json).setPositiveButton(Words.close(),null).show());
                    }
                }
            } catch(Exception e) {post(()->toast(Words.couldNotReadOrWriteFile()));}
        });
    }
}
