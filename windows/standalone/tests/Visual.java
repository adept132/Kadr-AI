// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.awt.*;
import java.awt.image.*;
import java.io.*;
import java.nio.file.*;
import javax.swing.*;
import javax.imageio.*;
import org.json.*;
public class Visual {
    static Desktop app;
    static void shot(Window window,String name)throws Exception{
        window.validate();
        var image=new BufferedImage(window.getWidth(),window.getHeight(),BufferedImage.TYPE_INT_RGB);
        var g=image.createGraphics();window.printAll(g);g.dispose();ImageIO.write(image,"png",new File(name+".png"));
    }
    static void checkFormula(){
        var text=UI.output();
        String equation="(a+b)^6=a^6+6a^5b+15a^4b^2+20a^3b^3+15a^2b^4+6ab^5+b^6";
        UI.render(text,"1) \\("+equation+"\\)");
        var doc=text.getStyledDocument();
        var attrs=doc.getCharacterElement(doc.getLength()-1).getAttributes();
        var pane=(JScrollPane)javax.swing.text.StyleConstants.getComponent(attrs);
        assert pane!=null&&pane.getAccessibleContext().getAccessibleName().equals(equation);
        pane.setSize(270,pane.getPreferredSize().height);pane.doLayout();pane.getViewport().doLayout();
        var bar=pane.getHorizontalScrollBar();
        assert bar.isVisible()&&pane.getComponentPopupMenu().getComponentCount()==2;
        pane.getActionMap().get("END").actionPerformed(null);
        assert bar.getValue()>0&&bar.getValue()+bar.getVisibleAmount()==bar.getMaximum();
        pane.getActionMap().get("HOME").actionPerformed(null);
        assert bar.getValue()==0;
        UI.render(text,"\\(x^2\\)");
        assert javax.swing.text.StyleConstants.getIcon(doc.getCharacterElement(0).getAttributes())!=null;
    }
    static void modal(String name,Runnable task){
        var timer=new javax.swing.Timer(350,e->{
            for(Window w:app.getOwnedWindows())if(w.isVisible()&&w instanceof JDialog){
                try{shot(w,name);}catch(Exception ex){throw new RuntimeException(ex);}finally{w.dispose();}
            }
        });
        timer.setRepeats(false);timer.start();task.run();
    }
    public static void main(String[] args)throws Exception{
        try{
            System.setProperty("kadr.home",Files.createTempDirectory("kadr-ui-").toString());
            var ctx=new Context();ctx.config.prefs.edit().putString("language","ru").apply();Check.image(Context.HOME.resolve("test.png"),"Задание 1. Сколько будет 17 + 8?","Задание 2. Сколько будет 3 × 7?");
            ImageIO.write(Desktop.logo(128),"png",new File("icon.png"));
            SwingUtilities.invokeAndWait(()->{
                try{
                    UI.theme(ctx.config);checkFormula();app=new Desktop(ctx,false);app.setUndecorated(true);app.setLocation(-12000,-12000);
                    app.setSize(1200,755);app.setVisible(true);app.validate();app.arrange(false);assert app.panes==null;
                    shot(app,"start");Guide.startup(app);assert app.reporting;
                    shot(app,"first-run");
                    app.monitor.setSelectedItem(MonitorSource.CLIPBOARD);
                    app.openHistory(false);assert MonitorSource.get(ctx.config)==MonitorSource.CLIPBOARD;
                    app.monitor.setSelectedItem(MonitorSource.FOLDER);app.addPath(Context.HOME.resolve("test.png"));app.solve.doClick();
                }catch(Exception e){throw new RuntimeException(e);}
            });
            for(int i=0;i<180&&app.session.busy.get()>0;i++)Thread.sleep(100);
            SwingUtilities.invokeAndWait(()->{
                try{
                    assert app.current!=null&&app.current.optString("answer").contains("17 + 8"):app.status.getText();
                    assert app.monitor.getSelectedItem()==MonitorSource.FOLDER;
                    app.monitor.setSelectedItem(MonitorSource.CLIPBOARD);
                    assert MonitorSource.get(new Context().config)==MonitorSource.CLIPBOARD;
                    shot(app,"local");
                    var saved=new org.json.JSONObject(app.current.toString());
                    saved.put("answer","Ответы\n1) 25\n2) 42\n\nПояснения\n"+"17 + 8 = 25. ".repeat(230)+"END");
                    assert Desktop.fullReply(saved).endsWith("END");
                    var popup=app.answerDialog(saved);
                    popup.setLocation(-12000,-12000);popup.setVisible(true);
                    try{shot(popup,"full-answer");}finally{popup.dispose();}
                    var check=new Settings(app,ctx.config,0);check.provider.setSelectedItem(Provider.LOCAL);
                    check.local.setSelected(false);check.save();assert ctx.config.configured()&&!ctx.config.local();
                    assert LocalMath.page("Задание 1. Сколько будет 17 + 8?\nЗадание 2. Сколько будет 3 × 7?").equals("1) 25\n2) 21");
                    app.setSize(1250,880);
                    var dialog=new Settings(app,ctx.config,0);dialog.setLocation(-12000,-12000);dialog.setModal(false);dialog.setVisible(true);
                    shot(dialog,"settings");dialog.setSize(740,510);shot(dialog,"prefs-short");
                    dialog.setSize(1000,780);dialog.tabs.setSelectedIndex(1);shot(dialog,"strategy");
                    dialog.provider.setSelectedItem(Provider.OPENAI);
                    String manual=dialog.model();
                    dialog.mode.setSelectedIndex(3);
                    assert dialog.poolLabel.getText().equals("OpenAI · GPT-6 Luna / GPT-5.4 mini");
                    assert dialog.manualHint.getText().contains(dialog.poolLabel.getText());
                    shot(dialog,"study");dialog.tabs.setSelectedIndex(0);shot(dialog,"study-connection");dialog.tabs.setSelectedIndex(1);
                    dialog.mode.setSelectedIndex(4);assert dialog.poolLabel.getText().contains("Sol");
                    dialog.mode.setSelectedIndex(5);dialog.smart.setSelectedIndex(Smart.FREE);
                    assert dialog.manualHint.getText().contains(Smart.modes()[Smart.FREE]);
                    dialog.smart.setSelectedIndex(Smart.BALANCE);shot(dialog,"smart");
                    dialog.mode.setSelectedIndex(0);assert dialog.model().equals(manual)&&dialog.poolLabel.getText().isEmpty()&&dialog.manualHint.getText().isEmpty();dialog.tabs.setSelectedIndex(3);assert !dialog.folder.isEnabled();shot(dialog,"sources");dialog.tabs.setSelectedIndex(2);shot(dialog,"response");
                    dialog.tabs.setSelectedIndex(4);shot(dialog,"account");dialog.dispose();
                    var guide=new Guide(app);
                    for(int i=0;i<3;i++){guide.open(i);shot(app,"guide"+i);}
                    app.openHistory(false);app.tools.history();assert app.browsing;shot(app,"history");app.tools.stats(app);shot(app,"stats");app.openHistory(false);modal("courses",app.tools::courses);modal("profiles",app.tools::profiles);modal("confirm",()->UI.yes(app,"Удалить этот диалог и его копии снимков?"));
                    ctx.config.prefs.edit().putBoolean("local",false).putInt("theme",1).apply();app.rebuild();
                    JSONObject sample=app.current.put("answer",Check.answer).put("local",false).put("model","Демонстрация");
                    TaskFlow.append(sample,"2",new JSONObject().put("q","Почему здесь получается 21?").put("a","Сложим три семёрки. \\(7 + 7 + 7 = 21\\).").put("model","Пример"));
                    JSONObject other=new JSONObject(sample.toString());
                    other.remove("dialogs");other.put("answer","Скорость равна 20 м/с").put("model","Физика · Пример");
                    ctx.history.save(other);ctx.history.save(sample);
                    app.show(sample,false);app.topic.setSelectedItem("2");shot(app,"example");
                    app.question.setText("Черновик 2");app.topic.setSelectedItem("1");assert app.question.getText().isEmpty();
                    app.topic.setSelectedItem("2");assert app.question.getText().equals("Черновик 2");
                    app.tools.history();shot(app,"thread");
                    app.inbox.list.setSelectedIndex(1);assert app.current.optString("model").contains("Физика");
                    app.inbox.list.setSelectedIndex(0);assert app.topicId().equals("2")&&app.question.getText().equals("Черновик 2");
                    app.inbox.search.setText("несуществующее");assert app.inbox.model.isEmpty();
                    app.inbox.search.setText("");app.diagnostics();shot(app,"diagnostics");app.openHistory(false);
                    sample.put("runs",new org.json.JSONArray().put(new JSONObject().put("model","Пример").put("role","Решение")));
                    app.tools.rate(sample);assert app.reporting;shot(app,"rating");app.openHistory(false);
                    var light=new Settings(app,ctx.config,2);light.setLocation(-12000,-12000);light.setModal(false);light.setVisible(true);shot(light,"light");light.dispose();
                    app.setSize(1440,900);shot(app,"wide");
                    assert app.last.contains("семёрки");
                    app.topic.setSelectedItem("1");assert !app.last.contains("семёрки");
                    app.question.setText("Черновик");app.setSize(1040,655);ctx.config.prefs.edit().putInt("theme",2).apply();app.rebuild();app.monitor.setSelectedItem(MonitorSource.BOTH);assert app.topicId().equals("1")&&app.question.getText().equals("Черновик");app.question.setText("");shot(app,"compact");
                    app.setSize(910,512);app.validate();app.arrange(false);
                    assert app.getWidth()==910&&app.getHeight()==512;
                    assert app.panes!=null&&app.panes.getSelectedIndex()==1;
                    shot(app,"small-answer");app.panes.setSelectedIndex(0);shot(app,"small-images");
                    app.setSize(960,620);app.validate();app.arrange(false);assert app.panes==null;
                    for(var listener:app.getContentPane().getComponentListeners())listener.componentResized(new java.awt.event.ComponentEvent(app.getContentPane(),java.awt.event.ComponentEvent.COMPONENT_RESIZED));
                    shot(app,"small");
                    guide.open(0);shot(app,"guide-small");app.openHistory(false);
                    assert app.configure.getText().isBlank()&&app.configure.getAccessibleContext().getAccessibleName().equals(Words.settings());
                    assert app.composer.isVisible()&&app.question.isEnabled();
                    app.setSize(1040,655);
                    app.clear();ctx.config.prefs.edit().putString("monitorSource","FOLDER").putBoolean("local",true).apply();
                    app.rebuild();
                    Path dir=Files.createDirectory(Context.HOME.resolve("watch"));
                    app.session.start(dir);
                    Check.image(dir.resolve("pending.png"),"Найдите значение, если");
                }catch(Exception e){throw new RuntimeException(e);}
            });
            for(int i=0;i<120&&(!app.session.canForce()||app.session.busy.get()>0);i++)Thread.sleep(100);
            SwingUtilities.invokeAndWait(()->{
                try{
                    assert app.showingHeld&&app.preview.image!=null&&app.pages.isEmpty()&&app.count.getText().contains("1"+Words.of5());
                    assert app.heading.getText().equals(Words.imageReceived())&&app.solve.isEnabled()&&!app.sendNow.isVisible();
                    shot(app,"pending");app.session.stop("ok");
                    assert app.preview.image==null&&!app.showingHeld;
                    boolean original=Words.isEnglish();
                    var switcher=new Settings(app,ctx.config,2);
                    switcher.uiLanguage.setSelectedIndex(original?Words.RUSSIAN:Words.ENGLISH);
                    switcher.save();
                    app.rebuild();
                    assert Words.isEnglish()!=original;
                    assert app.getTitle().startsWith(original?"Кадр AI":"Kadr AI");
                    assert app.configure.getAccessibleContext().getAccessibleName().equals(Words.settings());
                    Config reopened=new Context().config;
                    assert reopened.number("uiLanguage",0)==(original?Words.RUSSIAN:Words.ENGLISH);
                    assert reopened.get("language","").equals("ru");
                    assert reopened.prompt().equals(Config.defaultPrompt());
                    var restore=new Settings(app,ctx.config,2);
                    restore.uiLanguage.setSelectedIndex(Words.SYSTEM);
                    restore.prompt.setText("Example 42 / Пример 42");
                    restore.save();
                    app.rebuild();
                    assert Words.isEnglish()==original;
                    assert ctx.config.prompt().equals("Example 42 / Пример 42");
                    System.out.println("PASS saved language, system default, independent OCR and custom instructions");
                    app.closeApp();System.out.println("PASS window, buttons, OCR, topics, themes, held preview");
                }catch(Exception e){throw new RuntimeException(e);}
            });
        }catch(Throwable e){e.printStackTrace();System.exit(1);}
        System.exit(0);
    }
}
