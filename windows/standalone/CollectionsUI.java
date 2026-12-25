// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import org.json.*;
import static app.kadrai.UI.*;

final class CollectionsUI {
    final Context ctx;final Config c;final Desktop app;
    CollectionsUI(Desktop app){this.app=app;ctx=app.ctx;c=ctx.config;}
    interface Action {void run()throws Exception;}
    JButton act(String name,Action task){
        return button(name,()->{try{task.run();}catch(Exception e){error(app,e);}});
    }
    static String date(JSONObject r){return Instant.ofEpochMilli(r.optLong("date")).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM.yyyy   HH:mm"));}
    static String detail(JSONObject r){
        StringBuilder s=new StringBuilder(date(r)+"  ·  "+r.optString("model")+"\n"+r.optString("route")+"\n");
        s.append(Words.input3()).append(r.optLong("input")).append(Words.output3()).append(r.optLong("output")).append(Words.cache()).append(r.optLong("cached")).append("    ").append(Usage.dollars(r.optDouble("cost",-1))).append('\n');
        String[] labels={Words.detection3(),Words.queue2(),Words.preparation2(),Words.sending(),Words.firstToken(),Words.generation(),Words.response(),Words.total()};
        int i=0;for(String key:new String[]{"detect","queue","prepare","upload","wait","stream","response","total"}){
            long v=r.optLong(key,-1);s.append("\n").append(labels[i++]).append("   ").append(v<0?"—":v+Words.ms());
        }
        for(String key:new String[]{"checks","sources"})if(!r.optString(key).isEmpty())s.append("\n\n").append(r.optString(key));
        for(Object item:r.getJSONArray("runs")){
            JSONObject run=(JSONObject)item;
            s.append("\n\n").append(run.optString("role")).append("   ·   ").append(run.optString("model")).append("   ·   ").append(run.optLong("ms")).append(Words.ms2()).append(Usage.dollars(run.optDouble("cost",-1))).append("\n").append(run.optString("error")).append(run.optString("answer"));
        }
        for(Object item:r.getJSONArray("reviews")){
            JSONObject rev=(JSONObject)item;
            s.append("\n\n№ ").append(rev.optString("id")).append("   ").append(rev.optString("before")).append(" → ").append(rev.optString("after")).append("   ·   ").append(rev.optString("status")).append("\n").append(rev.optString("why"));
        }
        return s.toString();
    }
    void stats(Component parent){
        Map<String,double[]> totals=new TreeMap<>();int fixes=0,broken=0,neutral=0,changed=0,unknown=0;double cost=0;
        long[] delay=new long[7];int[] samples=new int[7];
        var rows=ctx.history.read(0);
        for(var row:rows){
            var d=row.optDouble("cost",-1);if(d>=0)cost+=d;else unknown++;
            JSONArray all=new JSONArray(row.getJSONArray("runs").toString());
            var chats=row.optJSONObject("dialogs");
            if(chats!=null)for(String key:chats.keySet())for(Object msg:chats.getJSONArray(key))all.put(msg);
            for(Object obj:all){
                var run=(JSONObject)obj;double[] t=totals.computeIfAbsent(run.optString("model"),a->new double[7]);
                t[0]++;t[1]+=run.optLong("ms");if(run.optDouble("cost",-1)>=0)t[2]+=run.optDouble("cost");else t[6]++;
                if(run.optInt("rating")!=0)t[3]++;if(run.optInt("rating")==1)t[4]++;if(!run.optString("error").isBlank())t[5]++;
            }
            for(Object entry:row.getJSONArray("reviews")){
                var rev=(JSONObject)entry;if(!rev.optString("before").equals(rev.optString("after")))changed++;
                switch(rev.optInt("rating")){case 1->fixes++;case -1->broken++;case 2->neutral++;}
            }
            int i=0;for(String key:new String[]{"detect","queue","prepare","upload","wait","stream","total"}){
                long n=row.optLong(key,-1);if(n>=0&&row.optString("error").isEmpty()&&!row.optBoolean("local")){delay[i]+=n;samples[i]++;}i++;
            }
        }
        StringBuilder s=new StringBuilder("**"+Words.overview()+"**\n"+Words.statsSummary(rows.size(),cost,unknown,samples[4]==0?-1:delay[4]/samples[4])+
            "\n\n**"+Words.answerChanges()+"**\n"+Words.answersChanged().trim()+" "+changed+Words.ratedAsCorrected()+fixes+Words.madeWorse3()+broken+Words.noImprovement2()+neutral+"\n");
        totals.forEach((name,t)->s.append("\n**").append(name).append("**\n").append((int)t[0]).append(Words.requests4()).append((int)(t[1]/t[0])).append(Words.ms3()).append(Usage.dollars(t[6]==t[0]?-1:t[2])).append(Words.unpriced3()).append((int)t[6])
            .append(Words.ratedCorrect()).append((int)t[4]).append(Words.of()).append((int)t[3]).append(Words.apiErrors()).append((int)t[5]).append("\n"));
        if(Arrays.stream(samples).sum()>0)s.append(Words.averageTimeByStage());
        int i=0;for(String stage:new String[]{Words.detection3(),Words.queue2(),Words.preparation2(),Words.upload(),Words.firstToken2(),Words.generation(),Words.total()}){
            if(samples[i]>0)s.append('\n').append(stage).append("    ").append(delay[i]/samples[i]).append(Words.ms());i++;
        }
        app.report(Words.statisticsAndCosts(),s.toString());
    }
    void rate(JSONObject row){
        var choices=new LinkedHashMap<String,int[]>();int i=0;
        for(Object x:row.getJSONArray("runs")){
            JSONObject item=(JSONObject)x;
            if(item.optString("error").isEmpty())choices.put((i+1)+". "+item.optString("model")+" · "+item.optString("role"),new int[]{0,i});i++;
        }
        i=0;for(Object x:row.getJSONArray("reviews")){
            var r=(JSONObject)x;
            if(!r.optString("before").equals(r.optString("after")))choices.put(Words.change()+r.optString("id")+" · "+r.optString("before")+" → "+r.optString("after"),new int[]{1,i});i++;
        }
        if(choices.isEmpty()){app.status(Words.noModelAnswersToRate());return;}
        app.report(Words.rateSolution(),row.optString("answer"));
        var pick=new UI.Choice<>(choices.keySet().toArray(String[]::new));
        var score=new UI.Choice<String>();
        pick.getAccessibleContext().setAccessibleName(Words.answerOrChange());
        score.getAccessibleContext().setAccessibleName(Words.rating());
        Runnable update=()->{
            boolean rev=choices.get(pick.getSelectedItem())[0]==1;
            score.setModel(new DefaultComboBoxModel<>(rev?new String[]{Words.errorCorrected(),Words.madeWorse(),Words.noImprovement(),Words.clearRating()}:new String[]{Words.correct(),Words.error(),Words.clearRating()}));
            score.setSelectedIndex(-1);
        };
        update.run();pick.addActionListener(e->update.run());
        var save=primary(Words.saveRating(),()->{
            int n=score.getSelectedIndex();
            if(n<0){score.requestFocusInWindow();score.showPopup();return;}
            int[] value=choices.get(pick.getSelectedItem());boolean rev=value[0]==1;
            try{
                ctx.history.rate(row.getLong("id"),rev,value[1],(rev?new int[]{1,-1,2,0}:new int[]{1,-1,0})[n]);
                app.reporting=false;app.route();app.inbox.reload();app.status(Words.ratingSaved());
            }catch(Exception ex){error(app,ex);}
        });
        score.setPreferredSize(new Dimension(220,38));
        app.reportPanel.add(stack(label(Words.answerOrChange(),14,muted),pick,group(row(label(Words.rating(),14,muted),score),save)),BorderLayout.SOUTH);

    }
    void history(){app.openHistory(true);}
    void profiles(){
        var dlg=new JDialog(app,Words.profilesAndTransfer(),true);var p=card();escape(dlg);dlg.setContentPane(p);
        var items=new JList<String>();items.setFixedCellHeight(36);
        Runnable sync=()->{
            items.setListData(c.prefs.getAll().keySet().stream().filter(s->s.startsWith("profile.")).map(s->s.substring(8)).sorted().toArray(String[]::new));
            if(items.getModel().getSize()>0)items.setSelectedIndex(0);
        };sync.run();
        var empty=label(Words.saveCurrentSettingsAsYourFirst(),15,muted);empty.setHorizontalAlignment(SwingConstants.CENTER);
        var body=panel(new BorderLayout());body.add(scroll(items));body.add(empty,BorderLayout.NORTH);p.add(body);
        empty.setVisible(items.getModel().getSize()==0);items.addPropertyChangeListener("model",e->empty.setVisible(items.getModel().getSize()==0));
        p.add(stack(heading(Words.profilesAndTransfer(),"person"),hint(Words.exportUsesAndroidFormatAndExcludes())),BorderLayout.NORTH);
        var profileActions=row(act(Words.save(),()->{
            var name=askText(dlg,Words.profileName(),Words.save());if(name==null||name.isBlank())return;
            String key="profile."+name.trim();if(c.prefs.contains(key)&&!yes(dlg,Words.replaceProfile()))return;
            var obj=Profiles.capture(c,false).put("monitorSource",MonitorSource.get(c).name()).put("notify",c.prefs.getBoolean("notify",true)).put("overlay",c.enabled("overlay")).put("local",c.local()).put("language",c.get("language",Words.defaultOcr())).put("handbook",c.prefs.getBoolean("handbook",true));
            c.prefs.edit().putString(key,obj.toString()).apply();sync.run();
        }),act(Words.apply(),()->{
            if(items.isSelectionEmpty())return;var obj=new JSONObject(c.get("profile."+items.getSelectedValue(),""));
            Profiles.apply(c,obj,false);c.prefs.edit().putString("monitorSource",obj.optString("monitorSource","FOLDER")).putBoolean("local",obj.optBoolean("local",true)).putBoolean("overlay",obj.optBoolean("overlay")).putBoolean("notify",obj.optBoolean("notify",true)).putBoolean("handbook",obj.optBoolean("handbook",true)).putString("language",obj.optString("language",Words.defaultOcr())).putBoolean("useChat",false).apply();dlg.dispose();
        }),button(Words.delete(),()->{if(!items.isSelectionEmpty()&&yes(dlg,Words.deleteProfile())){c.prefs.edit().remove("profile."+items.getSelectedValue()).apply();sync.run();}}),
        act(Words.export(),()->{var f=choose(dlg,false,true,"Kadr-settings.json");if(f!=null)Context.json(f,Profiles.capture(c,true));}),
        act(Words.importText(),()->{
            var f=choose(dlg,false,false,"");if(f==null||Files.size(f)>65536)return;
            var data=Context.load(f);Profiles.validate(data);
            if(yes(dlg,Words.importSettings()+data.getString("provider")+Words.andEnableLocalTesting())){
                Profiles.apply(c,data,true);c.prefs.edit().putString("monitorSource","FOLDER").putBoolean("local",true).putBoolean("useChat",false).apply();dlg.dispose();
            }
        }));
        p.add(profileActions,BorderLayout.SOUTH);
        style((JButton)profileActions.getComponent(0),true);
        Runnable selection=()->{for(int i=1;i<=2;i++)profileActions.getComponent(i).setEnabled(!items.isSelectionEmpty());};
        items.addListSelectionListener(e->selection.run());selection.run();
        dlg.setSize(745,425);dlg.setLocationRelativeTo(app);dlg.setVisible(true);
    }
    void courses(){
        JDialog dlg=new JDialog(app,Words.subjectsAndStudyMaterials(),true);
        var f=new Settings.Form();var p=card();escape(dlg);dlg.setContentPane(p);p.add(heading(Words.studyMaterials(),"book"),BorderLayout.NORTH);p.add(scroll(f));
        var names=new LinkedHashMap<String,String>();names.put("",Words.noSubject());
        for(String key:new TreeSet<>(c.prefs.getAll().keySet()))if(key.startsWith("subject."))names.put(key.substring(8),c.get(key,""));
        JComboBox<String> select=new UI.Choice<>(names.values().toArray(String[]::new));List<String> ids=new ArrayList<>(names.keySet());
        java.util.function.Supplier<String> id=()->ids.get(select.getSelectedIndex());
        var subject=new UI.Choice<>(StudyRoute.subjects());var level=new UI.Choice<>(StudyRoute.levels());var mode=new UI.Choice<>(Library.modes());
        var auto=new JCheckBox(Words.allowAutomaticSelectionOfThisSubject());
        JTextArea rules=area("",3);var docs=new JList<String>();List<File> files=new ArrayList<>();
        Runnable sync=()->{
            String key="course."+id.get()+".";boolean active=!id.get().isBlank();
            for(JComponent field:new JComponent[]{subject,level,mode,auto,rules})field.setEnabled(active);
            subject.setSelectedIndex(c.number(key+"field",0));level.setSelectedIndex(c.number(key+"level",0));
            mode.setSelectedIndex(c.number(key+"mode",0));auto.setSelected(c.enabled(key+"auto"));rules.setText(c.get(key+"rules",""));
            files.clear();var labels=new DefaultListModel<String>();if(active)for(File file:new Library(ctx,id.get()).files()){
                try{labels.addElement(Library.info(file).optString("name"));files.add(file);}catch(Exception ignored){}
            }
            docs.setModel(labels);
        };
        select.addActionListener(e->{if(select.getSelectedIndex()>=0)sync.run();});
        select.setSelectedIndex(Math.max(0,ids.indexOf(c.subject())));sync.run();
        f.line(Words.currentSubject(),group(select,button(Words.create(),()->{
            var name=askText(dlg,Words.subjectName2(),Words.create());if(name==null||name.isBlank())return;
            if(names.containsValue(name.trim())){message(dlg,Words.thisNameIsAlreadyTaken());return;}
            String k=UUID.randomUUID().toString();c.prefs.edit().putString("subject."+k,name.trim()).apply();ids.add(k);names.put(k,name.trim());select.addItem(name.trim());select.setSelectedIndex(ids.size()-1);
        })));
        f.line(Words.discipline(),subject);f.line(Words.level(),level);f.line(Words.answerMode(),mode);f.wide(auto);f.line(Words.instructorRequirements(),new JScrollPane(rules));
        f.title(Words.documents());f.wide(hint(Words.txtMdPdfDocxPptxXlsx()));
        var sc=new JScrollPane(docs);sc.setPreferredSize(new Dimension(530,114));f.wide(sc);
        f.wide(row(button(Words.add(),()->{
            if(id.get().isEmpty()){message(dlg,Words.createASubjectFirst());return;}
            var path=choose(dlg,false,false,"");if(path==null)return;Library lib=new Library(ctx,id.get());
            task(dlg,()->Words.excerptsAdded()+lib.add(path.toFile(),s->ui(()->dlg.setTitle(s))),()->{dlg.setTitle(Words.studyMaterials());syncDocs(docs,files,lib);});
        }),act(Words.search(),()->{
            if(id.get().isEmpty())return;String q=askText(dlg,Words.searchForWhatInYourMaterials(),Words.search2());
            if(q==null||q.isBlank())return;var lib=new Library(ctx,id.get());
            var hits=lib.search(q);StringBuilder b=new StringBuilder();for(var hit:hits)b.append("**").append(hit.source).append("**\n").append(hit.text).append("\n\n");
            inspect(dlg,Words.matches(),hits.isEmpty()?Words.noMatches():b.toString());
        }),act(Words.removeFile(),()->{
            if(docs.getSelectedIndex()>=0&&yes(dlg,Words.deleteTheMaterialIndex())){Files.delete(files.get(docs.getSelectedIndex()).toPath());syncDocs(docs,files,new Library(ctx,id.get()));}
        }),act(Words.deleteSubject(),()->{
            if(id.get().isEmpty()||!yes(dlg,Words.deleteThisSubjectAndItsMaterials()))return;
            String remove=id.get();for(var file:new Library(ctx,remove).files())Files.delete(file.toPath());
            var edit=c.prefs.edit().remove("subject."+remove);
            for(String k:c.prefs.getAll().keySet())if(k.startsWith("course."+remove+"."))edit.remove(k);
            if(remove.equals(c.subject()))edit.remove("subject");edit.apply();dlg.dispose();
        })));
        f.end();
        p.add(group(hint(Words.filesAreAddedToTheLibrary()),primary(Words.apply(),()->{
            String k="course."+id.get()+".";var edit=c.prefs.edit().putString("subject",id.get());
            if(!id.get().isEmpty())edit.putInt(k+"field",subject.getSelectedIndex()).putInt(k+"level",level.getSelectedIndex())
                .putInt(k+"mode",mode.getSelectedIndex()).putBoolean(k+"auto",auto.isSelected()).putString(k+"rules",rules.getText().trim());
            edit.apply();dlg.dispose();
        })),BorderLayout.SOUTH);dlg.setSize(805,Math.min(700,GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().height-20));dlg.setLocationRelativeTo(app);dlg.setVisible(true);
    }
    void syncDocs(JList<String> docs,List<File> files,Library lib){
        files.clear();var m=new DefaultListModel<String>();
        for(File file:lib.files())try{m.addElement(Library.info(file).getString("name"));files.add(file);}catch(Exception ignored){}
        docs.setModel(m);
    }
}
