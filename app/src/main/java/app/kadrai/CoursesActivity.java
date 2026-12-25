// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import java.util.*;
import java.io.*;

public final class CoursesActivity extends Panel {
    private static final int PICK=18;
    private String pending;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        pending=b==null ? null : b.getString("pending");
        render();
    }
    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("pending",pending);
    }
    private void select(String id) {
        if (!idle()) return;
        c.prefs.edit().putString("subject",id).apply();
        render();
    }
    private void render() {
        title(Words.subjectsAndMaterials());
        LinearLayout courses=card(c.subject().isEmpty() ? Words.noSubject() : Library.name(c));
        button(courses,Words.switchSubject(),v->{
            ArrayList<String> ids=new ArrayList<>(),labels=new ArrayList<>();
            ids.add(""); labels.add(Words.noSubject());
            for (String key : new TreeSet<>(c.prefs.getAll().keySet())) if (key.startsWith("subject.")) {
                ids.add(key.substring(8)); labels.add(c.get(key,""));
            }
            new ChoiceSheet(this,Words.subject()).select(labels.toArray(new String[0]),ids.indexOf(c.subject()),
                (d,i)->{d.dismiss();select(ids.get(i));}).show();
        });
        button(courses,Words.createSubject(),v->edit(true));
        if (c.subject().isEmpty()) {
            hint(courses,Words.addASubjectSetSolutionRequirements());
            return;
        }
        Library library=new Library(this,c.subject());
        hint(courses,Library.modes()[c.number(Library.key(c,"mode"),0)]);
        String rules=c.get(Library.key(c,"rules"),"");
        if (!rules.isEmpty()) hint(courses,rules);
        button(courses,Words.editSubject(),v->edit(false));
        LinearLayout files=card(Words.library());
        hint(files,Words.pdfUpTo40MbAnd());
        button(files,Words.addFile(),v->{
            if (!idle()) return;
            pending=c.subject();
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(i,PICK);
        });
        button(files,Words.searchMaterials(),v->{
            LinearLayout box=column();
            EditText input=field(box,Words.topicOrQuestion(),"",true);
            ActionPanel dialog=form(Words.searchOnDevice(),box,()->{
                String q=input.getText().toString().trim();
                if (q.isEmpty()) return false;
                io.execute(()->{
                    try {
                        List<Search.Hit> hits=library.search(q);
                        StringBuilder text=new StringBuilder();
                        for (Search.Hit hit:hits) text.append(hit.source).append("\n").append(hit.text).append("\n\n");
                        post(()->new ActionPanel.Builder(this).setTitle(Words.results())
                            .setMessage(hits.isEmpty()?Words.noMatches():text.toString()).setPositiveButton(Words.close(),null).show());
                    } catch(Exception e) { post(()->toast(Words.couldNotReadMaterials())); }
                });
                return true;
            });
            dialog.getButton(-1).setText(Words.search2());
        });
        io.execute(()->{
            for (File file : library.files()) try {
                String name=Library.info(file).getString("name");
                post(()->button(files,name+Words.remove(),v->confirm(Words.removeFromLibrary()+name+"»?",()->{
                    if (!file.delete()) toast(Words.couldNotRemoveFile());
                    render();
                })));
            } catch (Exception e) { post(()->hint(files,Words.couldNotOpenOneOfThe())); }
        });
        button(Words.deleteSubject(),v->confirm(Words.deleteSubjectSettingsAndItsLocal(),()->{
            for (File file:library.files()) if (!file.delete()) { toast(Words.someFilesCouldNotBeDeleted()); return; }
            c.prefs.edit().remove("subject."+c.subject()).remove(Library.key(c,"field")).remove(Library.key(c,"level")).remove(Library.key(c,"auto")).remove(Library.key(c,"mode")).remove(Library.key(c,"rules"))
                    .remove("subject").apply();
            render();
        }));
    }
    private void edit(boolean create) {
        String id=create? UUID.randomUUID().toString() : c.subject();
        String key="course."+id+".";
        LinearLayout box=column();
        EditText name=field(box,Words.subjectName(),c.get("subject."+id,""),false);
        Spinner mode=choice(box,Library.modes(),c.number(key+"mode",create?1:0));
        hint(box,Words.forTheSubjectAndLevelStrategy());
        Spinner field=choice(box,StudyRoute.subjects(),c.number(key+"field",0));
        Spinner level=choice(box,StudyRoute.levels(),c.number(key+"level",0));
        hint(box,Words.setAFixedSubjectAndLevel());
        Switch auto=toggle(box,Words.includeInAutomaticSubjectSelection(),c.enabled(key+"auto"));
        hint(box,Words.whenEnabledForThisSubjectSearch());
        EditText rules=field(box,Words.instructorRequirementsOptional(),c.get(key+"rules",""),true);
        hint(box,Words.selectedModelsReceiveTheseRequirementsStrict());
        form(create?Words.newSubject():Words.subjectSettings(),box,()->{
            String title=name.getText().toString().trim();
            if (title.isEmpty() || title.length()>80) { name.setError(Words.text180Characters()); return false; }
            if (rules.length()>4000) {rules.setError(Words.upTo4000Characters());return false;}
            c.prefs.edit().putString("subject."+id,title).putString(key+"rules",rules.getText().toString().trim())
                .putInt(key+"field",field.getSelectedItemPosition()).putInt(key+"level",level.getSelectedItemPosition()).putBoolean(key+"auto",auto.isChecked()).putInt(key+"mode",mode.getSelectedItemPosition()).putString("subject",id).apply();
            render();
            return true;
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if (request!=PICK || result!=RESULT_OK || data==null || data.getData()==null || !idle()
                || pending==null || !pending.equals(c.subject())) return;
        Library library=new Library(this,pending);
        Uri uri=data.getData();
        page.removeAllViews();
        TextView status=text(page,Words.readingDocument(),20,INK);
        hint(page,Words.waitForProcessingToFinishLeaving());
        io.execute(()->{
            String message;
            try {
                int count=library.add(uri,s->post(()->status.setText(s)));
                message=Words.excerptsAdded()+count;
            } catch (Exception e) {
                message=e instanceof Vision.Problem ? e.getMessage() : Words.checkFileAccessAndFormatProtected();
            }
            String done=message;
            post(()->{toast(done);render();});
        });
    }
}
