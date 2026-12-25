// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;
import java.awt.*;
import java.awt.datatransfer.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.text.*;
import com.formdev.flatlaf.*;
import org.scilab.forge.jlatexmath.*;

final class UI {
    static Color bg,paper,ink,muted,green,pale,line,accent;
    static boolean dark;
    static int scale=100;
    static void theme(Config c){
        JComponent.setDefaultLocale(java.util.Locale.forLanguageTag(Words.language()));
        UIManager.getDefaults().setDefaultLocale(JComponent.getDefaultLocale());
        dark=c.number("theme",0)==2||c.number("theme",0)==0&&isDark();
        if(dark)FlatDarkLaf.setup();else FlatLightLaf.setup();
        bg=new Color(dark?0x10191e:0xf1f5f7);paper=new Color(dark?0x1b272e:0xffffff);
        ink=new Color(dark?0xe7f4f3:0x142e37);muted=new Color(dark?0xaabfc9:0x506473);
        green=new Color(dark?0x72e7c5:0x006a5c);pale=new Color(dark?0x203e3c:0xdef5ed);line=new Color(dark?0x364950:0xd9e3e7);
        accent=new Color(0x006e5e);scale=c.number("scale",100);
        UIManager.put("defaultFont",font(14,false));UIManager.put("Button.arc",15);UIManager.put("Component.arc",12);
        UIManager.put("TextComponent.arc",12);UIManager.put("Component.focusWidth",2);
        UIManager.put("Component.focusColor",dark?green:new Color(0x098476));
        UIManager.put("Panel.background",bg);UIManager.put("Label.foreground",ink);
        UIManager.put("TabbedPane.selectedBackground",pale);
        UIManager.put("TabbedPane.hoverColor",pale);
        UIManager.put("ComboBox.padding",new Insets(5,10,5,8));
        UIManager.put("ComboBox.popupInsets",new Insets(5,5,5,5));
        UIManager.put("ComboBox.selectionInsets",new Insets(2,3,2,3));
        UIManager.put("ComboBox.selectionArc",14);
        UIManager.put("ComboBox.selectionBackground",pale);UIManager.put("ComboBox.selectionForeground",ink);
        UIManager.put("Component.minimumHeight",34);
        UIManager.put("TextComponent.margin",new Insets(5,9,5,9));
        UIManager.put("Button.margin",new Insets(5,9,5,9));
        UIManager.put("Button.background",dark?new Color(0x22323a):paper);
        UIManager.put("Button.borderColor",line);UIManager.put("Button.disabledBackground",bg);
        UIManager.put("Button.foreground",ink);UIManager.put("Button.hoverBackground",pale);
        UIManager.put("Button.disabledText",muted);UIManager.put("TextArea.background",paper);
        UIManager.put("ComboBox.background",paper);UIManager.put("TextField.background",paper);UIManager.put("Component.arrowType","chevron");
        UIManager.put("Component.accentColor",accent);UIManager.put("TabbedPane.underlineColor",green);
        UIManager.put("Button.default.background",accent);UIManager.put("Button.default.foreground",Color.WHITE);
        UIManager.put("ScrollBar.width",10);
        UIManager.put("List.background",paper);UIManager.put("List.foreground",ink);
        UIManager.put("List.selectionBackground",pale);UIManager.put("List.selectionForeground",green);
        UIManager.put("TabbedPane.background",bg);UIManager.put("TabbedPane.contentAreaColor",line);
        UIManager.put("TabbedPane.focusColor",pale);UIManager.put("TabbedPane.tabHeight",48);
        UIManager.put("CheckBox.background",paper);UIManager.put("CheckBox.foreground",ink);
        UIManager.put("PasswordField.background",bg);UIManager.put("TextArea.inactiveBackground",bg);
        UIManager.put("ComboBox.buttonBackground",paper);UIManager.put("ComboBox.buttonEditableBackground",bg);
        UIManager.put("Component.borderColor",dark?new Color(0x6a848e):new Color(0x849ba2));
    }
    static boolean isDark(){
        try{
            Process p=new ProcessBuilder("reg.exe","query","HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize","/v","AppsUseLightTheme").start();
            return new String(p.getInputStream().readAllBytes()).trim().endsWith("0x0");
        }catch(Exception ignored){return false;}
    }
    static Font font(int n,boolean bold){return new Font("Segoe UI",bold?Font.BOLD:Font.PLAIN,n);}
    static Border pad(int n){return new EmptyBorder(n,n,n,n);}
    static void ui(Runnable task){if(SwingUtilities.isEventDispatchThread())task.run();else SwingUtilities.invokeLater(task);}
    static JPanel panel(LayoutManager layout){JPanel p=new JPanel(layout);p.setOpaque(false);return p;}
    static JPanel card(){
        return surface(paper,18,20);
    }
    static JPanel surface(Color fill,int inset,int radius){
        JPanel box=new JPanel(new BorderLayout(0,14)){
            protected void paintComponent(Graphics graphics){
                var g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setColor(fill);g.fillRoundRect(0,0,getWidth(),getHeight(),radius,radius);
                g.setColor(line);g.drawRoundRect(0,0,getWidth()-1,getHeight()-1,radius,radius);g.dispose();
            }
        };
        box.setOpaque(false);box.setBorder(pad(inset));return box;
    }
    static Icon glyph(String id,int n){
        var lines=Glyphs.get(id);
        return new Icon(){
            public int getIconWidth(){return n;}
            public int getIconHeight(){return n;}
            public void paintIcon(Component c,Graphics graphics,int x,int y){
                var g=(Graphics2D)graphics.create();g.translate(x,y);g.scale(n/24d,n/24d);
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                g.setStroke(new BasicStroke(1.85f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));g.setColor(c.getForeground());
                for(int[] pts:lines){
                    if(pts.length==3){int r=pts[2];g.drawOval(pts[0]-r,pts[1]-r,2*r,2*r);continue;}
                    var path=new java.awt.geom.Path2D.Float();path.moveTo(pts[0],pts[1]);
                    for(int i=2;i<pts.length;i+=2)path.lineTo(pts[i],pts[i+1]);
                    g.draw(path);
                }g.dispose();
            }
        };
    }
    static JButton symbol(JButton b,String id){
        b.setIcon(glyph(id,17));b.setIconTextGap(7);return b;
    }
    static JButton iconButton(JButton b,String id){
        String name=b.getText();b.setToolTipText(name);b.getAccessibleContext().setAccessibleName(name);
        b.setText("");b.setIcon(glyph(id,18));b.putClientProperty("JButton.buttonType","toolBarButton");
        b.setPreferredSize(new Dimension(36,36));return b;
    }
    static JButton nav(JButton b,String id){
        b.setIcon(glyph(id,20));b.setIconTextGap(12);b.setHorizontalAlignment(SwingConstants.LEFT);
        b.putClientProperty("JButton.buttonType","toolBarButton");b.setMargin(new Insets(8,12,8,8));
        b.setPreferredSize(new Dimension(150,44));return b;
    }
    static JPanel row(Component... items){
        JPanel p=panel(new FlowLayout(FlowLayout.LEFT,5,0));
        for(var item:items)p.add(item);return p;
    }
    static JPanel group(Component left,Component right){
        var p=panel(new BorderLayout(10,0));p.add(left);p.add(right,BorderLayout.EAST);return p;
    }
    static JPanel stack(Component... list){
        var p=panel(null);p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));
        for(var item:list){if(item instanceof JComponent jc)jc.setAlignmentX(Component.LEFT_ALIGNMENT);item.setMaximumSize(new Dimension(Integer.MAX_VALUE,item.getPreferredSize().height));p.add(item);p.add(javax.swing.Box.createVerticalStrut(9));}
        return p;
    }
    static JLabel label(String text,int size,Color color){
        JLabel l=new JLabel(text);l.putClientProperty("html.disable",true);l.setFont(font(size,size>=16));l.setForeground(color);return l;
    }
    static JLabel hint(String s){return label(s,13,muted);}
    static JButton button(String text,Runnable task){
        var b=new JButton(text);b.setFocusPainted(true);b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        if(task!=null)b.addActionListener(e->{try{task.run();}catch(Exception ex){error(b,ex);}});return b;
    }
    static JButton primary(String text,Runnable task){var b=button(text,task);style(b,true);return b;}
    static void style(JButton b,boolean selected){b.setBackground(selected?accent:pale);b.setForeground(selected?Color.WHITE:green);}
    static class Choice<T> extends JComboBox<T>{
        Object display(Object value){return value;}
        Choice(){super();setup();}
        Choice(T[] values){super(values);setup();}
        private void setup(){
            setMaximumRowCount(9);setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setRenderer(new DefaultListCellRenderer(){
                @Override public Component getListCellRendererComponent(JList<?> list,Object value,int i,boolean hover,boolean focus){
                    super.getListCellRendererComponent(list,Choice.this.display(value),i,hover,focus);
                    putClientProperty("html.disable",true);
                    if(i>=0){
                        boolean checked=i==Choice.this.getSelectedIndex();
                        setForeground(checked?green:ink);setBackground(hover?pale:paper);
                        setIcon(checked?glyph("check",17):null);
                        setIconTextGap(8);setBorder(new EmptyBorder(9,checked?10:35,9,12));
                        setFont(font(14,checked));
                    }
                    return this;
                }
            });
        }
    }
    static JTextArea area(String value,int n){
        var t=new JTextArea(value,n,28);t.setLineWrap(true);t.setWrapStyleWord(true);t.setMargin(new Insets(8,10,8,10));return t;
    }
    static JScrollPane scroll(Component c){
        var pane=new JScrollPane(c);pane.setBorder(null);pane.setOpaque(false);pane.getViewport().setOpaque(false);
        pane.getVerticalScrollBar().setUnitIncrement(24);return pane;
    }
    static void copy(String s){Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(s),null);}
    /** Explicit actions and keyboard dismissal for forms that require a decision. */
    static int prompt(Component parent,String title,Component content,String... choices){
        Window owner=parent instanceof Window w?w:parent==null?null:SwingUtilities.getWindowAncestor(parent);
        var dialog=new JDialog(owner,Words.kadrAi(),Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);escape(dialog);
        var body=card();body.add(label(title,19,ink),BorderLayout.NORTH);body.add(content);
        int[] result={-1};
        var actions=panel(new FlowLayout(FlowLayout.TRAILING,6,0));
        for(int i=choices.length-1;i>=0;i--){
            int index=i;
            Runnable choose=()->{result[0]=index;dialog.dispose();};
            var action=i==0?primary(choices[i],choose):button(choices[i],choose);
            if(i==0&&choices[i].equals(Words.delete())){action.setBackground(new Color(0xa52e1d));action.setForeground(Color.WHITE);}
            actions.add(action);
            if(i==0&&content instanceof JTextField)dialog.getRootPane().setDefaultButton(action);
        }
        body.add(actions,BorderLayout.SOUTH);
        dialog.getContentPane().setBackground(bg);dialog.add(body);dialog.pack();
        Rectangle bounds=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        dialog.setSize(Math.min(Math.max(410,dialog.getWidth()),bounds.width),Math.min(bounds.height,dialog.getHeight()));
        dialog.setLocationRelativeTo(parent);dialog.setVisible(true);
        return result[0];
    }
    static String askText(Component parent,String title,String accept){
        var field=new JTextField(30);field.getAccessibleContext().setAccessibleName(title);
        return prompt(parent,title,field,accept,Words.cancel())==0?field.getText():null;
    }
    private static JScrollPane note(String text){
        var t=area(text,Math.min(14,Math.max(2,text.length()/46+2)));t.setEditable(false);t.setColumns(36);
        t.setBackground(paper);t.setForeground(ink);t.setCaretPosition(0);t.setFont(font(15,false));t.getCaret().setBlinkRate(0);return scroll(t);
    }
    static void message(Component parent,String text){prompt(parent,Words.kadrAi(),note(text),Words.close());}
    static void error(Component parent,Exception ex){message(parent,Session.problem(ex));}
    static boolean yes(Component parent,String text){
        String verb=text.startsWith(Words.delete())?Words.delete():text.startsWith(Words.replace())?Words.replace():Words.confirm();
        return prompt(parent,Words.confirm2(),note(text),verb,Words.cancel())==0;
    }
    static void escape(JDialog window){
        window.getRootPane().registerKeyboardAction(e->window.dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
    }
    static JLabel heading(String name,String icon){
        var l=label(name,22,ink);l.setIcon(glyph(icon,23));l.setIconTextGap(12);return l;
    }
    static Path choose(Component parent,boolean directory,boolean save,String name){
        var fc=new JFileChooser();if(directory)fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if(save)fc.setSelectedFile(new File(name));
        if((save?fc.showSaveDialog(parent):fc.showOpenDialog(parent))!=0)return null;
        var file=fc.getSelectedFile().toPath();return save&&Files.exists(file)&&!yes(parent,Words.replaceExistingFile())?null:file;
    }
    static void inspect(Component owner,String title,String body){
        JTextPane t=output();render(t,body);
        var sc=scroll(t);sc.setPreferredSize(new Dimension(660,430));
        prompt(owner,title,sc,Words.close());
    }
    static JTextPane output(){
        JTextPane t=new JTextPane();t.setEditable(false);t.setForeground(ink);t.setBackground(paper);t.setMargin(new Insets(8,4,8,8));
        t.setFont(font(16*scale/100,false));return t;
    }
    static final Pattern TOKEN=Pattern.compile("(?s)\\\\\\((.{1,1400}?)\\\\\\)|\\\\\\[(.{1,1400}?)\\\\\\]|\\$\\$(.{1,1400}?)\\$\\$|(?<!\\\\)\\$([^$\\n]{1,500})\\$|\\*\\*([^*\\n]+)\\*\\*|(?m:^(?:#{1,4} [^\\n]+|Answers|Explanations|You  ·  [^\\n]+|Kadr  ·  [^\\n]+|Ответы|Пояснения|Вы  ·  [^\\n]+|Кадр  ·  [^\\n]+)$)");
    // Keep long equations on their own line. The viewport shrinks with the message bubble.
    static JScrollPane equation(Icon icon,String expr){
        var image=new JLabel(icon);
        var pane=new JScrollPane(image,JScrollPane.VERTICAL_SCROLLBAR_NEVER,JScrollPane.HORIZONTAL_SCROLLBAR_AS_NEEDED);
        pane.setBorder(null);pane.setOpaque(false);pane.getViewport().setOpaque(false);
        pane.setFocusable(true);pane.setToolTipText(Words.mathScroll());
        pane.getAccessibleContext().setAccessibleName(expr);
        pane.getAccessibleContext().setAccessibleDescription(Words.mathScroll());
        var bar=pane.getHorizontalScrollBar();bar.setUnitIncrement(24);
        int height=icon.getIconHeight()+bar.getPreferredSize().height+3;
        pane.setMinimumSize(new Dimension(60,height));
        pane.setPreferredSize(new Dimension(icon.getIconWidth()+2,height));
        pane.setMaximumSize(pane.getPreferredSize());
        var copy=new AbstractAction(Words.copy()){
            public void actionPerformed(ActionEvent e){UI.copy(expr);}
        };
        var popup=new JPopupMenu();popup.add(copy);
        popup.add(new AbstractAction(Words.open()){
            public void actionPerformed(ActionEvent e){
                var dialog=new JDialog(SwingUtilities.getWindowAncestor(pane),Words.answer().trim());
                var contents=panel(new BorderLayout(0,8));contents.setBorder(pad(14));
                contents.add(new JScrollPane(new JLabel(icon)));
                contents.add(row(new JButton(copy),button(Words.close(),dialog::dispose)),BorderLayout.SOUTH);
                dialog.setContentPane(contents);dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
                escape(dialog);dialog.pack();
                var bounds=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
                dialog.setSize(Math.min(bounds.width-20,dialog.getWidth()+32),Math.min(bounds.height-20,dialog.getHeight()+20));
                dialog.setLocationRelativeTo(pane);dialog.setVisible(true);
            }
        });pane.setComponentPopupMenu(popup);
        image.setInheritsPopupMenu(true);pane.getViewport().setInheritsPopupMenu(true);
        image.setToolTipText(Words.mathScroll());
        image.addMouseListener(new MouseAdapter(){
            public void mousePressed(MouseEvent e){pane.requestFocusInWindow();}
        });
        pane.getInputMap().put(KeyStroke.getKeyStroke("control C"),"formulaCopy");
        pane.getActionMap().put("formulaCopy",copy);
        for(String key:new String[]{"HOME","END","LEFT","RIGHT"}){
            pane.getInputMap().put(KeyStroke.getKeyStroke(key),key);
            pane.getActionMap().put(key,new AbstractAction(){
                public void actionPerformed(ActionEvent e){
                    bar.setValue(switch(key){
                        case "HOME"->0;
                        case "END"->bar.getMaximum();
                        default->bar.getValue()+(key.equals("LEFT")?-24:24);
                    });
                }
            });
        }
        return pane;
    }
    static void render(JTextPane t,String value){
        t.setText("");StyledDocument doc=t.getStyledDocument();int pos=0;
        try{
            SimpleAttributeSet base=new SimpleAttributeSet(),head=new SimpleAttributeSet();
            StyleConstants.setBold(head,true);StyleConstants.setForeground(head,green);
            StyleConstants.setFontSize(head,17*scale/100);
            Matcher m=TOKEN.matcher(value);int formulas=0;
            while(m.find()){
                doc.insertString(doc.getLength(),value.substring(pos,m.start()),base);pos=m.end();
                String expr=null;
                for(int i=1;i<=4;i++)if(m.group(i)!=null)expr=m.group(i);
                if(expr==null){doc.insertString(doc.getLength(),m.group(5)!=null?m.group(5):m.group().replaceFirst("^#+ ",""),head);continue;}
                if(++formulas<=80&&!expr.matches("(?is).*\\\\(?:include|input|url|href|define|new|renew|def|external|image|rotate|resize|scalebox|rule|kern|hspace|vspace|raise|lower|genfrac|fontsize|char|cr|colorbox).*")&&!expr.contains("://")){
                    try{
                        var icon=new TeXFormula(expr).createTeXIcon(TeXConstants.STYLE_TEXT,16f*scale/100);
                        if(icon.getIconWidth()<1600&&icon.getIconHeight()<350){
                            icon.setForeground(ink);var a=new SimpleAttributeSet();
                            if(icon.getIconWidth()>210){
                                if(doc.getLength()>0&&!doc.getText(doc.getLength()-1,1).equals("\n"))doc.insertString(doc.getLength(),"\n",base);
                                StyleConstants.setComponent(a,equation(icon,expr));
                                doc.insertString(doc.getLength()," ",a);
                                if(pos<value.length()&&value.charAt(pos)!='\n')doc.insertString(doc.getLength(),"\n",base);
                                continue;
                            }
                            StyleConstants.setIcon(a,icon);
                            doc.insertString(doc.getLength()," ",a);continue;
                        }
                    }catch(Exception|StackOverflowError ignored){}
                }
                doc.insertString(doc.getLength(),AnswerView.plain(expr),base);
            }
            doc.insertString(doc.getLength(),value.substring(pos),base);t.setCaretPosition(0);
        }catch(BadLocationException e){t.setText(value);}
    }
    static void task(Component parent,java.util.concurrent.Callable<String> work,Runnable after){
        var dlg=new JDialog(SwingUtilities.getWindowAncestor(parent),Words.kadrAi(),Dialog.ModalityType.APPLICATION_MODAL);
        var label=label(Words.working(),16,ink);label.setBorder(pad(24));dlg.add(label);dlg.pack();dlg.setLocationRelativeTo(parent);
        var worker=new SwingWorker<String,Void>(){
            protected String doInBackground()throws Exception{return work.call();}
            protected void done(){
                dlg.dispose();if(isCancelled())return;
                try{String text=get();after.run();if(text!=null&&!text.isEmpty())message(parent,text);}
                catch(Exception e){error(parent,e.getCause() instanceof Exception cause?cause:e);}
            }
        };
        dlg.addWindowListener(new WindowAdapter(){public void windowClosing(WindowEvent e){worker.cancel(true);}});
        worker.execute();dlg.setVisible(true);
    }
}
