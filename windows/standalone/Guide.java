// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.awt.*;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;
import javax.swing.*;
import static app.kadrai.UI.*;

final class Guide {
    private final Desktop app;
    private final Config c;
    Guide(Desktop desktop){app=desktop;c=app.c;}
    static void startup(Desktop app){
        Config c=app.c;
        if(!c.enabled("welcomeShown")&&!c.configured()&&c.get("folder","").isEmpty()&&app.ctx.history.read(0).isEmpty()){
            c.prefs.edit().putBoolean("welcomeShown",true).apply();new Guide(app).open(0);
        }
        String notice=c.notice();
        if(!notice.isBlank()){
            app.status(notice);
            c.prefs.edit().putBoolean("showModelMigration",false).apply();
        }
        if(ModelPolicy.due(c)){
            String repo=c.get("updateRepo","");
            java.util.concurrent.CompletableFuture.runAsync(()->ModelPolicy.refresh(c,repo,true));
        }
        if(Releases.due(c)){
            String repo=c.get("updateRepo","");
            java.util.concurrent.CompletableFuture.runAsync(()->{
                try{
                    var next=Releases.latest(repo,true);
                    if(next!=null)ui(()->{
                        if(app.isShowing()&&c.enabled("updateAuto")&&!app.session.locked()&&repo.equals(c.get("updateRepo",""))){
                            app.status(Words.versionAvailable()+next.version+Words.guideUpdates());
                            if(yes(app,Words.inText()+repo+Words.versionAvailable2()+next.version+Words.openUpdateSettings()))new Guide(app).open(2);
                            app.guideNav.setToolTipText(Words.guide());app.guideNav.setIcon(glyph("save",20));
                        }
                    });
                }catch(Exception ignored){}
            });
        }
    }
    void open(int step){
        if(app.session.locked()){app.status(Words.stopMonitoringFirst());return;}
        var frame=app.reportPanel;frame.removeAll();frame.putClientProperty("guide",true);
        String[] labels={Words.quickStart(),Words.privacyAndHistory(),Words.updates()};
        var links=panel(new GridLayout(1,3,8,0));
        for(int i=0;i<labels.length;i++){
            int page=i;var b=button(labels[i],()->open(page));style(b,i==step);links.add(b);
        }
        frame.add(group(links,button(Words.backToProblems(),()->app.openHistory(false))),BorderLayout.NORTH);
        var body=new Dialogs.Stream();var content=step==0?start():step==1?privacy():updates();
        body.add(content);frame.add(scroll(body));app.reporting=true;app.route();
    }
    private JPanel block(String title,Component... views){
        var bgPanel=surface(bg,16,16);
        bgPanel.add(label(title,17,ink),BorderLayout.NORTH);
        bgPanel.add(stack(views));return bgPanel;
    }
    private JLabel tip(String value){
        var l=hint(value);l.setToolTipText(value);l.setPreferredSize(new Dimension(180,24));return l;
    }
    private JLabel instruction(String text){
        var label=tip(text);label.putClientProperty("html.disable",false);
        label.setText("<html>"+text.replace("&","&amp;").replace("<","&lt;")+"</html>");
        label.setPreferredSize(new Dimension(180,56));return label;
    }
    private JPanel start(){
        var sample=new JTextField(Words.demoIntegral(),15);sample.getAccessibleContext().setAccessibleName(Words.example());
        var answer=tip(Words.thisExampleRunsOnYourPc());
        var solve=primary(Words.solveExample(),()->{
            String result=Protection.solution(sample.getText()).replace("\n\n","    ·    ");
            answer.setText(result);answer.setToolTipText(result);answer.setForeground(green);
        });
        sample.addActionListener(e->solve.doClick());
        var info=tip(Words.testingSendsAShortTextTo());
        var probe=button(Words.testModel(),()->probe(info));
        return stack(
            block(Words.text1TryWithoutAKey2(),group(sample,solve),answer),
            block(Words.text2ChooseAnAnswerSource(),instruction(Words.sourceHelp()),row(button(Words.basicCalculations(),()->{
                if(app.session.locked())return;
                c.prefs.edit().putBoolean("local",false).putBoolean("useChat",false).putString("strategy","smart").putInt("smartMode",Smart.FREE).apply();
                app.refresh();info.setText(Words.localSolverEnabledBasicCalculationsAre());info.setToolTipText(info.getText());
            }),button("API",()->{app.source.doClick();open(0);}),button("ChatGPT",()->{app.options(4);open(0);}),button(Words.ownServer(),()->{app.connect(true);open(0);})),group(info,probe)),
            block(Words.text3ChooseAnImageSource(),group(instruction(Words.pickSourceAbove()),primary(Words.shotTab(),()->{
                if(app.session.locked())return;
                app.openHistory(false);
                app.status(Words.addAnImageManuallyOrClick());
            })),tip(Words.forOneProblemUseCapturePaste())));
    }
    private void probe(JLabel info){
        try{
            Plan.Target target=Protection.target(c);
            if(!yes(app,target.label()+Words.sendReplyWithOnlyOkWithout()))return;
            if(app.session.locked())return;
            Vision v=new Vision();info.setText(Words.checkingAccess());
            app.session.submit(()->{
                app.session.probe=v;
                try{
                    if(app.session.aborted()){ui(()->info.setText(Words.testCancelled()));return;}
                    String text=Protection.probe(c,target,v);
                    ui(()->{info.setText(text);info.setToolTipText(text);app.status(text);});
                }catch(Exception e){String message=app.session.aborted()?Words.testCancelled():Protection.problem(e);ui(()->{info.setText(message);info.setToolTipText(info.getText());});}
                finally{app.session.probe=null;}
            });
        }catch(Exception e){info.setText(Protection.problem(e));info.setToolTipText(info.getText());}
    }
    private JPanel privacy(){
        var privateMode=new JCheckBox(Words.privateMode(),c.incognito());privateMode.setOpaque(false);
        var shield=new JCheckBox(Words.personalDataProtection(),c.shield());shield.setOpaque(false);
        var period=new UI.Choice<>(Protection.periods());period.setSelectedIndex(Protection.period(c));
        period.getAccessibleContext().setAccessibleName(Words.retention());
        var saved=tip(Words.changesApplyOnlyToAppHistory());
        return stack(block(Words.imagesAndAnswers(),privateMode,tip(Words.newSolutionsAreNotSavedChat()),
            shield,tip(Words.ocrChecksForCardNumbersSign2()),tip(Words.unreadableTextBlocksSendingRejectedImages())),
            block(Words.retention(),period,tip(Words.atStartupAndWhenViewingHistory())),
            group(saved,primary(Words.save(),()->{
                if(app.session.locked()){app.status(Words.stopMonitoringFirst());return;}
                int days=Protection.DAYS[period.getSelectedIndex()];
                if(days>0&&(c.keepDays()==0||days<c.keepDays())&&!yes(app,Words.deleteOlderEntriesAndImageCopies()))return;
                c.prefs.edit().putInt("keepDays",days).putBoolean("privateSession",privateMode.isSelected()).putBoolean("shield",shield.isSelected()).apply();
                app.ctx.history.purge();app.inbox.reload();
                if(app.current!=null&&!app.current.optBoolean("volatile")&&app.ctx.history.read(app.current.optLong("id")).isEmpty())app.clear();
                saved.setText(Words.settingsSaved());app.refresh();
            })));
    }
    private JPanel updates(){
        var name=new JTextField(c.get("updateRepo",""));name.getAccessibleContext().setAccessibleName(Words.githubOwnerAndRepository());
        name.putClientProperty("JTextField.placeholderText",Words.ownerRepository2());
        var auto=new JCheckBox(Words.checkOnStartupOnceADay(),c.enabled("updateAuto"));auto.setOpaque(false);
        var status=tip(Words.enterAPublicRepositoryToCheck());
        var modelAuto=new JCheckBox(Words.modelAuto(),c.enabled("modelAuto"));modelAuto.setOpaque(false);
        var summary=new JTextArea(ModelPolicy.status(c),6,30);
        summary.setEditable(false);summary.setLineWrap(true);summary.setWrapStyleWord(true);
        summary.setFont(name.getFont());summary.setCaretPosition(0);
        summary.getAccessibleContext().setAccessibleName(Words.modelRegistry());
        var fetch=button(Words.modelFetch(),null);
        fetch.addActionListener(event->{
            try{
                String repo=Releases.required(name.getText());
                summary.setText(Words.checkingGithub());fetch.setEnabled(false);
                java.util.concurrent.CompletableFuture.supplyAsync(()->ModelPolicy.refresh(c,repo,false))
                    .whenComplete((value,err)->ui(()->{
                        summary.setText(err==null?value:Words.modelUpdateFailed());
                        summary.setCaretPosition(0);fetch.setEnabled(true);app.refresh();
                    }));
            }catch(Exception ex){summary.setText(Releases.error(ex));}
        });
        var save=button(Words.save(),()->{
            try{
                String repo=Releases.repo(name.getText());
                if(repo.isEmpty()){auto.setSelected(false);modelAuto.setSelected(false);}
                c.prefs.edit().putString("updateRepo",repo).putBoolean("updateAuto",auto.isSelected()).putString("updateTime","0")
                    .putBoolean("modelAuto",modelAuto.isSelected()).putString("modelTime","0").apply();
                status.setText(repo.isEmpty()?Words.checksDisabled():Words.settingsSaved());
            }catch(Exception e){status.setText(Releases.error(e));}
        });
        return stack(block(Words.kadrAi2()+Releases.VERSION,tip(Words.trustedGithubRepository()),group(name,save),auto,modelAuto,
                tip(Words.withNoRepositorySetKadrDoes())),
            block(Words.stableReleases(),tip(Words.afterConfirmationKadrVerifiesSha256()),
                row(primary(Words.checkForUpdates(),()->check(name.getText(),status))),status),
            block(Words.modelRegistry(),instruction(Words.catalogHelp()),row(fetch),scroll(summary)));
    }
    private void check(String input,JLabel status){
        try{
            String repo=Releases.required(input);status.setText(Words.checkingGithub());
            java.util.concurrent.CompletableFuture.runAsync(()->{
                try{
                    Releases next=Releases.latest(repo,true);
                    ui(()->{
                        status.setText(next==null?Releases.none():Words.versionAvailable()+next.version);
                        if(next!=null&&app.isShowing()&&yes(app,Words.downloadAndExtract()+next.name+Words.of()+repo+Words.onlyProceedIfYouTrustThe())){
                            status.setText(Words.downloadingAndVerifying());
                            java.util.concurrent.CompletableFuture.runAsync(()->{
                                try{
                                    Path dir=Files.createTempDirectory(Files.createDirectories(Context.HOME.resolve("updates")),"release-");
                                    Path zip=dir.resolve(next.name);next.download(zip.toFile());
                                    Path folder=unpack(zip,dir,next.version);
                                    ui(()->{status.setText(Words.exitThePreviousVersionAndLaunch());status.setToolTipText(folder.toString());});
                                    java.awt.Desktop.getDesktop().open(folder.toFile());
                                }catch(Exception e){ui(()->status.setText(Releases.error(e)));}
                            });
                        }
                    });
                }catch(Exception e){ui(()->status.setText(Releases.error(e)));}
            });
        }catch(Exception e){status.setText(Releases.error(e));}
    }
    static Path unpack(Path archive,Path dir,String version)throws IOException{
        Path root=dir.resolve("Kadr-Windows-"+version);long total=0;int count=0;
        try(var z=new ZipInputStream(Files.newInputStream(archive))){
            for(ZipEntry entry;(entry=z.getNextEntry())!=null;){
                String name=entry.getName();
                if(++count>5000||name.contains("\\")||name.contains(":")||name.contains("..")||name.startsWith("/"))throw new IOException();
                Path dst=dir.resolve(name).normalize();if(!dst.startsWith(root))throw new IOException();
                if(entry.isDirectory()){Files.createDirectories(dst);continue;}
                Files.createDirectories(dst.getParent());
                try(var out=Files.newOutputStream(dst,StandardOpenOption.CREATE_NEW)){
                    byte[] buf=new byte[32768];
                    for(int n;(n=z.read(buf))!=-1;){if((total+=n)>1000000000L)throw new IOException();out.write(buf,0,n);}
                }
            }
        }
        if(!Files.isRegularFile(root.resolve("Kadr.exe")))throw new IOException();
        return root;
    }
}
