// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public final class GuideActivity extends Panel {
    private Vision probe;
    private Runnable currentSource;
    private String section;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        section=getIntent().getStringExtra("screen");
        if("updates".equals(section))updates();
        else if("privacy".equals(section))privacy();
        else start();
    }
    private void start(){
        title(Words.quickStart());
        LinearLayout demo=card(Words.text1TryWithoutAKey());
        hint(demo,Words.solveAnExampleOnThisDevice());
        EditText task=field(demo,Words.example(),Words.demoIntegral(),false);
        TextView answer=text(demo,"",17,GREEN);answer.setVisibility(android.view.View.GONE);
        Button solve=button(demo,Words.solveExample(),v->{answer.setText(Protection.solution(task.getText().toString()));answer.setVisibility(0);});
        primaryButton(solve);
        LinearLayout source=card(Words.text2ChooseASource());
        TextView active=hint(source,"");
        Runnable update=()->active.setText(c.local()?Words.textRecognitionOnly():c.smart()&&c.smartMode()==Smart.FREE?Words.onDeviceSolver():c.configured()?Words.connected()+(c.chat()?"ChatGPT":c.provider().title()):Words.sourceHelp());
        currentSource=update;update.run();
        button(source,Words.basicCalculations(),v->{if(idle()){
            c.prefs.edit().putBoolean("local",false).putBoolean("useChat",false).putString("strategy","smart").putInt("smartMode",Smart.FREE).apply();update.run();
        }});
        button(source,Words.setUpApi(),v->go("api"));
        button(source,Words.ownServer(),v->go("server"));
        button(source,Words.connectChatgpt2(),v->startActivityForResult(new Intent(this,ChatActivity.class),91));
        TextView status=hint(source,Words.thisTestSendsAShortText());
        button(source,Words.testModel(),v->test((Button)v,status));
        LinearLayout shots=card(Words.text3SelectAFolder());
        hint(shots,Words.startMonitoringOnTheHomeScreen());
        button(shots,Words.chooseFolder(),v->go("folder"));
        button(shots,Words.privacyAndHistory(),v->startActivity(new Intent(this,GuideActivity.class).putExtra("screen","privacy")));
        button(Words.home(),v->finish());
    }
    @Override protected void onResume(){super.onResume();if(currentSource!=null)currentSource.run();}
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==91 && result==RESULT_OK && data!=null && data.getBooleanExtra("source",false))go("source");
    }
    private void go(String option){setResult(RESULT_OK,new Intent().putExtra(option,true));finish();}
    private void test(Button b,TextView status){
        try{
            Plan.Target target=Protection.target(c);
            new ActionPanel.Builder(this).setTitle(Words.testModel2()).setMessage(target.label()+Words.sendsReplyWithOnlyOkWithout())
            .setNegativeButton(Words.cancel(),null).setPositiveButton(Words.test(),(d,i)->{
                b.setEnabled(false);status.setText(Words.checkingAccess());probe=new Vision();
                io.execute(()->{
                    try{String result=Protection.probe(c,target,probe);post(()->status.setText(result));}
                    catch(Exception e){post(()->status.setText(Protection.problem(e)));}
                    finally{post(()->b.setEnabled(true));}
                });
            }).show();
        }catch(Exception e){status.setText(Protection.problem(e));}
    }
    private void privacy(){
        title(Words.privacyAndHistory());
        LinearLayout box=card(Words.imagesAndAnswers());
        Switch secret=toggle(box,Words.privateMode(),c.incognito());
        hint(box,Protection.policy()+Words.theAnswerStaysInNotificationsFor());
        Switch guard=toggle(box,Words.personalDataProtection(),c.shield());
        hint(box,Protection.rule());
        LinearLayout history=card(Words.retention());
        hint(history,Words.deleteOlderEntriesOnStartupAnd());
        Spinner days=choice(history,Protection.periods(),Protection.period(c));
        button(Words.save(),v->{
            if(!idle())return;
            int n=Protection.DAYS[days.getSelectedItemPosition()];
            Runnable apply=()->{
                c.prefs.edit().putBoolean("privateSession",secret.isChecked()).putBoolean("shield",guard.isChecked()).putInt("keepDays",n).apply();
                History historyDb=History.get(this);
                io.execute(()->{
                    try{historyDb.purge();post(()->{historyDb.notifyChanged();toast(Words.settingsSaved());finish();});}
                    catch(Exception e){post(()->toast(Words.checkAccessToHistory()));}
                });
            };
            if(n>0&&(c.keepDays()==0||n<c.keepDays()))
                new ActionPanel.Builder(this).setTitle(Words.shortenRetention()).setMessage(Words.olderEntriesWillBeDeletedImmediately())
                .setNegativeButton(Words.cancel(),null).setPositiveButton(Words.apply(),(d,i)->apply.run()).show();
            else apply.run();
        });
    }
    private void updates(){
        title(Words.updates());
        LinearLayout box=card(Words.kadrAi2()+Releases.VERSION);
        hint(box,Words.updateChannel("app.kadrai".equals(getPackageName())));
        hint(box,Words.publicGithubReleasesOnlyEnterA());
        EditText name=field(box,Words.ownerRepository(),c.get("updateRepo",""),false);
        Switch automatic=toggle(box,Words.checkOnStartupOnceADay(),c.enabled("updateAuto"));
        Switch modelAuto=toggle(box,Words.modelAuto(),c.enabled("modelAuto"));
        Runnable save=()->{
            String repo=Releases.repo(name.getText().toString());
            c.prefs.edit().putString("updateRepo",repo).putBoolean("updateAuto",!repo.isEmpty()&&automatic.isChecked()).putString("updateTime","0")
                .putBoolean("modelAuto",!repo.isEmpty()&&modelAuto.isChecked()).putString("modelTime","0").apply();
            if(repo.isEmpty()){automatic.setChecked(false);modelAuto.setChecked(false);}
        };
        button(box,Words.save(),v->{try{save.run();toast(Words.settingsSaved());}catch(Exception e){toast(Releases.error(e));}});
        TextView status=hint(box,Words.sha256AndAppSignatureAre());
        button(box,Words.checkForUpdates(),v->{
            try{
                String repo=Releases.required(name.getText().toString());status.setText(Words.checkingGithub());v.setEnabled(false);
                io.execute(()->{
                    try{
                        Releases next=Releases.latest(repo,false,"app.kadrai".equals(getPackageName()));
                        post(()->{
                            status.setText(next==null?Releases.none():Words.versionAvailable()+next.version);
                            if(next!=null)new ActionPanel.Builder(this).setTitle(Words.updateTo()+next.version+"?").setMessage(repo+"\n"+next.name)
                                .setNegativeButton(Words.later(),null).setPositiveButton(Words.download(),(d,i)->fetch(next,status)).show();
                        });
                    }catch(Exception e){post(()->status.setText(Releases.error(e)));}
                    finally{post(()->v.setEnabled(true));}
                });
            }catch(Exception e){status.setText(Releases.error(e));}
        });
        LinearLayout data=card(Words.modelRegistry());
        hint(data,Words.catalogHelp());
        TextView models=hint(data,ModelPolicy.status(c));
        button(data,Words.modelFetch(),v->{
            try{
                String repo=Releases.required(name.getText().toString());
                models.setText(Words.checkingGithub());v.setEnabled(false);
                io.execute(()->{
                    String result=ModelPolicy.refresh(c,repo,false);
                    post(()->{models.setText(result);v.setEnabled(true);});
                });
            }catch(Exception ex){models.setText(Releases.error(ex));}
        });
    }
    private void fetch(Releases r,TextView status){
        status.setText(Words.downloadingAndVerifyingApk());
        io.execute(()->{
            File tmp=new File(getCacheDir(),UUID.randomUUID()+".apk");
            try{
                r.download(tmp);
                PackageManager pm=getPackageManager();
                PackageInfo old=pm.getPackageInfo(getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
                PackageInfo next=pm.getPackageArchiveInfo(tmp.getPath(),PackageManager.GET_SIGNING_CERTIFICATES);
                if(next==null||!old.packageName.equals(next.packageName)||!r.version.equals(next.versionName)||
                        next.getLongVersionCode()<=old.getLongVersionCode()||next.signingInfo==null||
                        !Arrays.equals(old.signingInfo.getApkContentsSigners(),next.signingInfo.getApkContentsSigners()))
                    throw new SecurityException();
                if(!tmp.renameTo(InstallerFile.apk(this)))throw new IOException();
                post(()->install(status));
            }catch(Exception e){post(()->status.setText(Words.couldNotVerifyApkSignatureOr()));}
            finally{tmp.delete();}
        });
    }
    private void install(TextView status){
        try{
            if(!getPackageManager().canRequestPackageInstalls()){
                status.setText(Words.allowKadrToInstallAppsThen());
                button(Words.install(),v->install(status));
                startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+getPackageName())));return;
            }
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(InstallerFile.uri(this),"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            status.setText(Words.confirmInstallationInAndroid());
        }catch(Exception e){status.setText(Words.androidInstallerUnavailable());}
    }
    @Override protected void onDestroy(){if(probe!=null)probe.cancel();super.onDestroy();}
}
