// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import org.json.*;
import static app.kadrai.UI.*;

/** List and conversation live in the same frame. The search never changes the open thread. */
final class Dialogs {
    final Desktop app;
    final JPanel box=card();
    final JTextField search=new JTextField();
    final JList<JSONObject> list=new JList<>();
    final DefaultListModel<JSONObject> model=new DefaultListModel<>();
    final JLabel empty=hint(Words.yourSolutionsWillAppearHere2());
    final JButton remove,clear;
    List<JSONObject> entries=List.of();
    boolean filtering;
    Dialogs(Desktop owner){
        app=owner;
        search.putClientProperty("JTextField.placeholderText",Words.searchChats());
        search.getAccessibleContext().setAccessibleName(Words.searchHistory());
        search.putClientProperty("JTextField.showClearButton",true);
        list.setModel(model);list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);list.setFixedCellHeight(96);list.setFixedCellWidth(10);
        list.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        list.getAccessibleContext().setAccessibleName(Words.chatHistory());
        list.setCellRenderer((l,r,index,selected,focus)->{
            var cell=surface(selected?pale:paper,11,16);cell.setLayout(new BorderLayout(0,4));
            var when=hint(CollectionsUI.date(r));when.setForeground(selected?green:muted);
            String value=r.optString("error");
            if(value.isBlank())value=AnswerView.plain(r.optString("answer")).replaceAll("\\s+"," ").trim();
            var title=label(value.isBlank()?Words.noAnswer():value,15,ink);title.setFont(font(15,true));
            var desc=hint(r.optString("model"));var turns=r.optJSONObject("dialogs");
            if(turns!=null&&!turns.isEmpty()){
                desc.setIcon(glyph("chat",15));
                for(String branch:turns.keySet()){
                    var messages=turns.optJSONArray(branch);
                    if(messages!=null&&messages.length()>0&&messages.optJSONObject(messages.length()-1)!=null){
                        String question=messages.optJSONObject(messages.length()-1).optString("q");
                        if(!question.isBlank())title.setText(question);break;
                    }
                }
            }
            cell.add(when,BorderLayout.NORTH);cell.add(title);cell.add(desc,BorderLayout.SOUTH);
            if(focus)cell.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(green,2,true),pad(9)));
            return cell;
        });
        var body=panel(new BorderLayout());body.add(scroll(list));empty.setHorizontalAlignment(SwingConstants.CENTER);body.add(empty,BorderLayout.NORTH);
        box.add(stack(group(heading(Words.chats(),"chat"),iconButton(button(Words.statisticsAndCosts(),()->app.tools.stats(app)),"chart")),search),BorderLayout.NORTH);
        box.add(body);
        remove=button(Words.delete(),()->{
            var entry=list.getSelectedValue();if(entry==null||app.session.busy.get()>0)return;
            if(yes(app,Words.deleteThisChatAndItsImage())){
                try{
                    long id=entry.getLong("id");app.ctx.history.remove(id);
                    if(app.current!=null&&app.current.optLong("id")==id)app.clear();
                    app.drafts.keySet().removeIf(k->k.startsWith(id+"#"));app.lastTopics.remove(id);
                    reload();
                }catch(Exception ex){error(app,ex);}
            }
        });
        clear=button(Words.clearAll(),()->{
            if(app.session.busy.get()==0&&yes(app,Words.deleteAllHistoryAndImageCopies())){
                try{app.ctx.history.clear();app.clear();app.drafts.clear();app.lastTopics.clear();reload();}catch(Exception ex){error(app,ex);}
            }
        });
        box.add(group(remove,clear),BorderLayout.SOUTH);
        search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
            public void changedUpdate(javax.swing.event.DocumentEvent e){filter();}
            public void insertUpdate(javax.swing.event.DocumentEvent e){filter();}
            public void removeUpdate(javax.swing.event.DocumentEvent e){filter();}
        });
        search.addActionListener(e->{if(!model.isEmpty())list.setSelectedIndex(0);});
        list.addListSelectionListener(e->{
            if(e.getValueIsAdjusting()||filtering||!app.browsing)return;
            var entry=list.getSelectedValue();if(entry==null)return;
            if(app.session.busy.get()>0){sync();return;}
            app.show(entry,false);sync();
        });
    }
    void reload(){entries=app.ctx.history.read(0);filter();}
    void filter(){
        filtering=true;
        String key=search.getText().trim().toLowerCase(Locale.ROOT);model.clear();
        for(var r:entries){
            if(key.isBlank()||(r.optString("answer")+" "+r.optString("error")+" "+r.optString("model")+" "+r.optString("subject")+" "+r.optString("dialogs")).toLowerCase(Locale.ROOT).contains(key))model.addElement(r);
        }
        empty.setText(entries.isEmpty()?Words.yourSolutionsWillAppearHere2():Words.noMatches());empty.setVisible(model.isEmpty());
        sync();
    }
    void sync(){
        filtering=true;
        int selected=-1;
        if(app.current!=null)for(int i=0;i<model.size();i++)if(model.get(i).optLong("id")==app.current.optLong("id"))selected=i;
        if(selected<0)list.clearSelection();else if(list.getSelectedIndex()!=selected){list.setSelectedIndex(selected);list.ensureIndexIsVisible(selected);}
        boolean free=app.session.busy.get()==0;
        clear.setEnabled(!entries.isEmpty()&&free);remove.setEnabled(selected>=0&&free);list.setEnabled(free);filtering=false;
    }
    /** Reflow rich content without a horizontal scrollbar. */
    static final class Stream extends JPanel implements Scrollable {
        Stream(){setOpaque(false);setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));}
        public Dimension getPreferredScrollableViewportSize(){return getPreferredSize();}
        public boolean getScrollableTracksViewportWidth(){return true;}
        public boolean getScrollableTracksViewportHeight(){return false;}
        public int getScrollableUnitIncrement(Rectangle r,int axis,int sign){return 24;}
        public int getScrollableBlockIncrement(Rectangle r,int axis,int sign){return Math.max(24,r.height-32);}
        void message(String who,String body,boolean mine){
            var bubble=surface(mine?pale:bg,12,18);bubble.setLayout(new BorderLayout(0,6));
            var name=label(who,13,green);name.setFont(font(13,true));bubble.add(name,BorderLayout.NORTH);
            var content=output();content.setOpaque(false);content.setMargin(new Insets(0,0,0,0));render(content,body);
            content.getAccessibleContext().setAccessibleName(who);bubble.add(content);
            var wrap=new JPanel(new BorderLayout()){
                public Dimension getPreferredSize(){
                    int w=Math.max(100,Stream.this.getWidth()-getInsets().left-getInsets().right
                        -bubble.getInsets().left-bubble.getInsets().right-2);
                    content.setSize(w,Short.MAX_VALUE);
                    return new Dimension(100,content.getPreferredSize().height+name.getPreferredSize().height+getInsets().bottom+6+bubble.getInsets().top+bubble.getInsets().bottom+8);
                }
                public Dimension getMaximumSize(){return new Dimension(Integer.MAX_VALUE,getPreferredSize().height);}
            };
            wrap.setOpaque(false);wrap.setBorder(BorderFactory.createEmptyBorder(0,mine?42:0,10,mine?0:20));wrap.add(bubble);add(wrap);
        }
    }
}
