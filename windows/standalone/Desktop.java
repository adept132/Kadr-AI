// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.imageio.ImageIO;
import javax.swing.*;
import org.json.*;
import static app.kadrai.UI.*;

public final class Desktop extends JFrame implements Session.View {
    final Context ctx;final Config c;final Session session;final CollectionsUI tools;
    final List<Uri> pages=new ArrayList<>();
    final Path scratch=Context.HOME.resolve("scratch");
    int page;
    JSONObject current;
    long notifiedId;
    boolean answerNotice;
    String last="",requested="";volatile String draft="";
    boolean building,changing,closing;
    final AtomicBoolean painting=new AtomicBoolean();
    BufferedImage loaded;
    boolean showingHeld;
    Session.HeldImage notice;
    Preview preview; JLabel status,mode,info,count,hotkeys,heading;
    JComboBox<MonitorSource> monitor;
    JButton cancelJob,guideNav,offline,watch,solve,remove,prev,next,ask,collect,sendNow,drop,rate,details,retry,configure,library,profiles,history,reset,source;
    JComboBox<String> topic;JTextPane response;JTextArea question;
    TrayIcon tray;Process nativeProcess;JDialog floating,widget;
    String keys=Words.ctrlAltKCaptureCtrlAlt();
    int availableKeys;
    static String all() { return Words.entireImage(); }
    static FileChannel lock;
    static java.nio.channels.FileLock instance;
    public static void main(String[] args){
        if(args.length==1&&args[0].equals("--check-chatgpt")){
            try{
                ChatAccount.preflight();
                System.exit(0);
            }catch(Exception e){System.exit(2);}
            return;
        }
        if(args.length==1&&args[0].equals("--self-test")){SelfTest.run();return;}
        try{
            Files.createDirectories(Context.HOME);
            lock=FileChannel.open(Context.HOME.resolve("session.lock"),StandardOpenOption.CREATE,StandardOpenOption.WRITE);
            instance=lock.tryLock();
            if(instance==null){JOptionPane.showMessageDialog(null,Words.kadrAiIsAlreadyRunningOpen());return;}
            ImageIO.setUseCache(false);
            var ctx=new Context();
            Words.select(ctx.config.number("uiLanguage",0),Locale.getDefault(Locale.Category.DISPLAY));
            ui(()->{
                try{theme(ctx.config);var frame=new Desktop(ctx,true);frame.setVisible(true);if(args.length==1&&args[0].equals("--chatgpt"))frame.options(4);else Guide.startup(frame);}
                catch(Throwable ex){JOptionPane.showMessageDialog(null,Words.couldNotOpenWindow()+ex.getClass().getSimpleName());System.exit(1);}
            });
        }catch(Exception ex){JOptionPane.showMessageDialog(null,Words.checkAccessToKadrAiData()+ex.getClass().getSimpleName());System.exit(1);}
    }
    Desktop(Context context,boolean integrate)throws Exception{
        super(Words.kadrAiWindows332());
        ctx=context;c=ctx.config;session=new Session(ctx,this);tools=new CollectionsUI(this);
        Files.createDirectories(scratch);cleanup();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);addWindowListener(new WindowAdapter(){public void windowClosing(WindowEvent e){exit();}});
        setIconImage(logo(96));
        var bounds=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setMinimumSize(new Dimension(Math.min(800,bounds.width),Math.min(480,bounds.height)));
        setSize(Math.min(1270,bounds.width-50),Math.min(820,bounds.height-36));setLocationRelativeTo(null);
        build();
        if(integrate){tray();keys();}
    }
    void cleanup(){
        try(var files=Files.list(scratch)){for(var p:files.toList())if(p.getFileName().toString().matches(session.watching?"capture-[0-9]+\\.png":"(?:capture|clip)-[0-9]+\\.png"))Files.deleteIfExists(p);}
        catch(IOException ignored){}
    }
    static BufferedImage logo(int n){
        var img=new BufferedImage(n,n,BufferedImage.TYPE_INT_ARGB);var g=img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.scale(n/100d,n/100d);
        g.setColor(new Color(0x006e5e));g.fillRoundRect(0,0,100,100,30,30);
        g.setColor(Color.WHITE);g.setStroke(new BasicStroke(6,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
        for(int i=0;i<4;i++){g.drawPolyline(new int[]{23,23,39},new int[]{39,23,23},3);g.rotate(Math.PI/2,50,50);}
        g.setColor(new Color(0x91f1c4));g.fillOval(38,38,24,24);g.dispose();return img;
    }
    JPanel pager,composer,foot,empty,answerTools,methods;
    JButton clearAll,copyText,saveText;
    JScrollPane outputPane;
    JLabel intro,guide,subguide,signal;
    private void buildNav(JPanel root){
        var rail=panel(new BorderLayout(0,34));rail.setOpaque(true);rail.setBackground(paper);
        rail.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,0,1,line),new javax.swing.border.EmptyBorder(24,14,16,14)));
        rail.setPreferredSize(new Dimension(186,1));
        var wordmark=label(Words.kadrAi4(),22,ink);
        var brand=row(new JLabel(new ImageIcon(logo(36))),wordmark);
        rail.add(brand,BorderLayout.NORTH);
        history=nav(button(Words.history(),tools::history),"clock");
        configure=nav(button(Words.settings(),()->options(0)),"settings");
        library=nav(button(Words.materials(),()->{tools.courses();refresh();}),"book");
        profiles=nav(button(Words.profiles(),()->{tools.profiles();rebuild();}),"person");
        var home=homeNav=nav(button(Words.problems(),()->openHistory(false)),"capture");
        home.setBackground(pale);home.setForeground(green);home.setFont(font(15,true));
        var costs=expenseNav=nav(button(Words.costs(),()->tools.stats(this)),"chart");
        guideNav=nav(button(Words.guide(),()->new Guide(this).open(0)),"info");
        var menu=stack(home,history,library,costs,profiles,guideNav);
        rail.add(menu);
        var ver=hint("    Windows   /   "+Releases.VERSION);
        var small=nav(button(Words.miniWindow(),this::mini),"mini");
        var toTray=nav(button(Words.toTray(),this::hideToTray),"tray");
        var lower=stack(small,configure,toTray,ver);rail.add(lower,BorderLayout.SOUTH);
        JButton[] links={home,history,library,costs,profiles,guideNav,small,configure,toTray};
        for(var link:links){link.setToolTipText(link.getText());link.getAccessibleContext().setAccessibleName(link.getText());}
        root.addComponentListener(new ComponentAdapter(){
            public void componentResized(ComponentEvent e){
                if(getContentPane()!=root)return;
                boolean tight=root.getHeight()<580,compact=root.getWidth()<1050||tight;
                brand.setVisible(!tight);
                ((BorderLayout)rail.getLayout()).setVgap(tight?0:34);
                for(var link:links){
                    int h=tight?32:44;
                    link.setPreferredSize(new Dimension(150,h));link.setMaximumSize(new Dimension(Integer.MAX_VALUE,h));
                }
                arrange(false);
                ver.setVisible(!compact&&root.getHeight()>=600);
                if(wordmark.isVisible()==compact){
                    wordmark.setVisible(!compact);rail.setPreferredSize(new Dimension(compact?78:186,1));
                    for(var link:links){
                        link.setText(compact?"":link.getToolTipText());link.setHorizontalAlignment(compact?SwingConstants.CENTER:SwingConstants.LEFT);
                        link.setMargin(new Insets(8,compact?5:12,8,compact?5:8));
                    }
                    root.revalidate();root.repaint();
                }
            }
        });
        root.add(rail,BorderLayout.WEST);
    }
    boolean browsing,reporting,expenseReport;
    JPanel body,left,right,sheets,reportPanel,states,confirm,branchTabs;
    JLabel workspace;
    JButton homeNav,expenseNav;
    Dialogs inbox;
    Dialogs.Stream stream;
    JScrollPane conversation;
    final Map<Long,String> lastTopics=new HashMap<>();
    final Map<String,String> drafts=new HashMap<>();
    String editing="";
    void remember(){
        if(question==null||editing.isBlank())return;
        if(question.getText().isEmpty())drafts.remove(editing);else drafts.put(editing,question.getText());
    }
    void route(){
        ((CardLayout)sheets.getLayout()).show(sheets,reporting?"report":"body");
        workspace.setText(reporting?Words.overview():browsing?Words.history():Words.workspace());
        boolean guide=reporting&&Boolean.TRUE.equals(reportPanel.getClientProperty("guide"));
        if(guide)workspace.setText(Words.guide());
        JButton selected=guide?guideNav:reporting&&expenseReport?expenseNav:browsing?history:homeNav;
        for(var b:new JButton[]{history,homeNav,expenseNav,guideNav}){
            b.setForeground(b==selected?green:ink);b.setBackground(b==selected?pale:paper);b.setFont(font(b==selected?15:14,b==selected));
        }
        methods.setVisible(!reporting&&!browsing&&(source.isVisible()||offline.isVisible()||sendNow.isVisible()||drop.isVisible()||collect.isVisible()));
        revalidate();repaint();
    }
    JPanel center,top,connections;
    JTabbedPane panes;
    void arrange(boolean force){
        int width=getContentPane().getWidth(),height=getContentPane().getHeight();
        if(width==0||height==0){width=getWidth();height=getHeight();}
        boolean narrow=width<920||height<548;
        boolean tight=height<580;
        ((BorderLayout)center.getLayout()).setVgap(tight?5:16);
        center.setBorder(tight?pad(6):new javax.swing.border.EmptyBorder(22,22,10,22));
        ((BorderLayout)top.getLayout()).setVgap(tight?4:14);
        for(var panel:new JPanel[]{left,right}){
            panel.setBorder(pad(tight?9:18));((BorderLayout)panel.getLayout()).setVgap(tight?5:14);
        }
        question.setRows(tight?1:2);
        workspace.setVisible(!tight);
        if(!tight&&current!=null&&branchTabs.getComponentCount()>0)
            branchTabs.setVisible(branchTabs.getPreferredSize().width<Math.max(366,right.getWidth()-50));
        if(tight)branchTabs.setVisible(false);
        if(!force&&narrow==(panes!=null))return;
        boolean answer=current!=null||streaming||showingHeld;
        body.removeAll();
        JPanel first=browsing?inbox.box:left;
        if(narrow){
            body.setLayout(new BorderLayout());panes=new JTabbedPane();
            panes.addTab(browsing?Words.history():Words.shotTab(),first);
            panes.addTab(Words.answer().trim(),right);
            if(answer&&(!force||!browsing))panes.setSelectedIndex(1);
            body.add(panes);
        }else{
            panes=null;
            if(browsing){
                body.setLayout(new BorderLayout(16,0));
                first.setPreferredSize(new Dimension(Math.min(340,Math.max(282,getWidth()/4)),1));
                body.add(first,BorderLayout.WEST);
            }else{
                body.setLayout(new GridLayout(1,2,16,0));body.add(first);
            }
            body.add(right);
        }
        body.revalidate();body.repaint();
    }
    void openHistory(boolean show){
        reporting=false;browsing=show;
        arrange(true);
        if(show){
            inbox.reload();
            if(current==null&&!showingHeld){
                intro.setText(inbox.entries.isEmpty()?Words.historyIsEmpty():Words.selectAChat());
                guide.setText(inbox.entries.isEmpty()?Words.yourSolutionsWillAppearHere():Words.openAProblemFromTheList());
                subguide.setText(Words.returnToYourImagesInProblems());
            }
            inbox.search.requestFocusInWindow();
        }else{

            if(current==null&&!showingHeld&&session.busy.get()==0)welcome();preview.requestFocusInWindow();
        }
        if(current!=null)chat();else branchTabs.setVisible(false);
        route();
    }
    void report(String title,String text){
        reportPanel.putClientProperty("guide",null);expenseReport=title.equals(Words.statisticsAndCosts());reportPanel.removeAll();
        var back=symbol(button(Words.back(),()->{reporting=false;route();}),"back");
        reportPanel.add(group(label(title,20,ink),back),BorderLayout.NORTH);
        var lines=new Dialogs.Stream();
        for(String block:text.split("\\n(?=\\*\\*)")){
            if(block.isBlank())continue;
            String[] pair=block.strip().split("\\n",2);
            lines.message(pair[0].replace("**",""),pair.length==2?pair[1]:"",false);
        }
        reportPanel.add(scroll(lines));reporting=true;route();back.requestFocusInWindow();
    }
    void build(){
        building=true;changing=true;boolean reopen=browsing;browsing=reporting=false;editing="";
        JPanel root=panel(new BorderLayout());root.setOpaque(true);root.setBackground(bg);setContentPane(root);
        buildNav(root);
        center=panel(new BorderLayout(0,16));center.setBorder(new javax.swing.border.EmptyBorder(22,22,10,22));root.add(center);
        mode=label("",14,muted);watch=primary(Words.startMonitoring(),this::toggle);
        collect=button(Words.autoGroup2(),session::toggleAuto);drop=button(Words.reset(),()->session.force(false));sendNow=button(Words.solveNow(),()->session.force(true));
        source=button("API",()->connect(false));
        var chatPlan=button("ChatGPT",()->options(4));
        var own=button(Words.ownServer(),()->connect(true));
        source.addPropertyChangeListener("enabled",e->{own.setEnabled(source.isEnabled());chatPlan.setEnabled(source.isEnabled());});
        offline=button(Words.basicCalculations(),()->{
            c.prefs.edit().putBoolean("local",false).putBoolean("useChat",false).putString("strategy","smart").putInt("smartMode",Smart.FREE).apply();
            detach();refresh();status(Words.localSolverSupportsSelectedCalculations());
        });
        monitor=new UI.Choice<>(MonitorSource.values());
        monitor.setSelectedItem(MonitorSource.get(c));
        monitor.setToolTipText(Words.imageSourceForMonitoring());
        monitor.getAccessibleContext().setAccessibleName(Words.imageSource());
        monitor.addActionListener(e->{
            if(!session.locked())c.prefs.edit().putString("monitorSource",((MonitorSource)monitor.getSelectedItem()).name()).apply();
        });
        top=panel(new BorderLayout(0,14));
        var title=panel(new BorderLayout(0,5));title.add(workspace=label(Words.workspace(),26,ink),BorderLayout.NORTH);title.add(mode);
        var monitorBox=panel(new GridBagLayout());monitorBox.add(row(monitor,watch));
        top.add(group(title,monitorBox));
        connections=row(source,chatPlan,own);
        methods=row(offline,connections,sendNow,drop,collect);
        for(var choice:new JButton[]{offline,source,chatPlan,own})choice.setToolTipText(Words.sourceHelp());
        top.add(methods,BorderLayout.SOUTH);center.add(top,BorderLayout.NORTH);
        left=card();right=card();
        body=panel(new GridLayout(1,2,16,0));body.add(left);body.add(right);
        sheets=panel(new CardLayout());reportPanel=card();sheets.add(body,"body");sheets.add(reportPanel,"report");center.add(sheets);
        inbox=new Dialogs(this);
        var grab=symbol(primary(Words.capture(),this::capture),"capture");grab.setToolTipText(Words.captureScreenAreaCtrlShiftK());
        var insert=symbol(button(Words.paste(),this::paste),"paste");insert.setToolTipText(Words.pasteImageCtrlShiftV());
        var file=symbol(button(Words.file(),this::files),"folder");file.setToolTipText(Words.openFileCtrlO());
        var input=panel(new GridLayout(1,3,6,0));input.add(grab);input.add(insert);input.add(file);
        count=hint("");clearAll=button(Words.clear(),this::clear);
        var toolsTop=panel(new BorderLayout(0,12));toolsTop.add(group(label(Words.images2(),20,ink),row(count,clearAll)),BorderLayout.NORTH);toolsTop.add(input);
        left.add(toolsTop,BorderLayout.NORTH);
        preview=new Preview();left.add(preview);
        prev=iconButton(button(Words.previousImage(),()->{if(page>0){page--;load();}}),"back");
        next=iconButton(button(Words.nextImage(),()->{if(page+1<pages.size()){page++;load();}}),"next");
        remove=button(Words.remove2(),()->{if(!pages.isEmpty()){pages.remove(page);page=Math.max(0,page-1);detach();load();}});
        solve=primary(Words.solve(),()->{if(showingHeld)session.force(true);else send();});
        sendNow.setToolTipText(Words.processThePendingBatchWithoutThe());
        pager=row(prev,next,remove);
        solve.setPreferredSize(new Dimension(133,40));var actions=group(pager,solve);left.add(actions,BorderLayout.SOUTH);
        heading=label(Words.answerAndChat(),20,ink);
        copyText=iconButton(button(Words.copyAnswer(),()->copy(last)),"copy");
        saveText=iconButton(button(Words.saveAnswer(),this::exportText),"save");
        answerTools=row(copyText,saveText);var threadTitle=panel(new BorderLayout(0,6));threadTitle.add(group(heading,answerTools),BorderLayout.NORTH);
        branchTabs=row();branchTabs.setVisible(false);threadTitle.add(branchTabs,BorderLayout.SOUTH);right.add(threadTitle,BorderLayout.NORTH);
        response=output();outputPane=scroll(response);
        empty=panel(new GridBagLayout());
        var line1=label("",18,ink);line1.setHorizontalAlignment(SwingConstants.CENTER);intro=line1;
        guide=label("",14,muted);subguide=label("",14,muted);
        var art=label("",16,green);art.setIcon(glyph("chat",38));
        int i=0;for(JComponent l:new JComponent[]{art,intro,guide,subguide}){
            var g=new GridBagConstraints();g.gridy=i;g.insets=new Insets(i==1?18:i==2?10:4,0,0,0);empty.add(l,g);i++;
        }
        states=panel(new CardLayout());stream=new Dialogs.Stream();conversation=scroll(stream);states.add(conversation,"thread");states.add(outputPane,"answer");states.add(empty,"intro");right.add(states);
        info=hint(" ");rate=button(Words.rate(),()->tools.rate(current));details=button(Words.details2(),this::diagnostics);
        retry=button(Words.retry(),this::send);
        topic=new UI.Choice<String>(){
            @Override Object display(Object value){return value==null||all().equals(value)?value:Words.numberSign()+value;}
        };topic.setToolTipText(Words.chooseAProblemNumberOrType());topic.setEditable(true);topic.setPreferredSize(new Dimension(128,36));topic.setPrototypeDisplayValue(Words.entireImage());
        topic.addActionListener(e->{if(!changing&&current!=null){chat();}});
        topic.getAccessibleContext().setAccessibleName(Words.problemNumber());
        iconButton(details,"info");iconButton(rate,"star");
        var topics=group(row(topic),row(details,rate,retry));
        info.getAccessibleContext().setAccessibleName(Words.modelTimeCost());
        question=new JTextArea(2,15){
            @Override protected void paintComponent(Graphics original){
                super.paintComponent(original);
                if(getDocument().getLength()==0&&!isFocusOwner()){
                    Graphics2D g=(Graphics2D)original.create();
                    g.setColor(muted);g.setFont(font(14,false));g.drawString(Words.askAboutThisSolution(),10,22);
                    if(getHeight()>=48){g.setFont(font(12,false));g.drawString("Ctrl + Enter",10,43);}g.dispose();
                }
            }
        };question.setLineWrap(true);question.setWrapStyleWord(true);question.setMargin(new Insets(8,10,8,10));question.setToolTipText(Words.sendQuestionCtrlEnter());
        question.getAccessibleContext().setAccessibleName(Words.askAboutThisSolution());
        ask=symbol(primary(Words.ask2(),this::ask),"send");
        composer=group(new JScrollPane(question),ask);
        foot=panel(new BorderLayout(0,8));foot.add(info,BorderLayout.NORTH);foot.add(topics);confirm=panel(new BorderLayout(0,5));
        confirm.add(hint(Words.resendingAnImageMayIncurCharges()),BorderLayout.NORTH);
        confirm.add(row(primary(Words.send(),()->{confirm.setVisible(false);ask(true);}),button(Words.cancel(),()->confirm.setVisible(false))));
        confirm.setVisible(false);
        var lower=panel(new BorderLayout(0,4));lower.add(composer);lower.add(confirm,BorderLayout.SOUTH);foot.add(lower,BorderLayout.SOUTH);
        right.add(foot,BorderLayout.SOUTH);
        status=hint(Words.ready());signal=label("",14,green);signal.setIcon(glyph("check",16));
        reset=button(Words.newSession(),()->{session.reset();status(Words.sessionCounterResetHistoryPreserved());});
        hotkeys=hint(keys);
        var state=panel(new BorderLayout(8,0));state.add(signal,BorderLayout.WEST);state.add(status);
        cancelJob=button(Words.cancel2(),session::cancelCurrent);
        center.add(group(state,row(hotkeys,cancelJob,reset)),BorderLayout.SOUTH);
        bind(root,"control 1",()->openHistory(false));
        bind(root,"ESCAPE",()->{if(confirm.isVisible())confirm.setVisible(false);else if(reporting){reporting=false;route();}else if(browsing)openHistory(false);});
        bind(root,"control 2",history::doClick);
        bind(root,"control COMMA",configure::doClick);
        bind(root,"control ENTER",this::ask);
        bind(root,"control O",this::files);
        bind(root,"control shift V",this::paste);
        bind(root,"control shift K",this::capture);
        root.setTransferHandler(new TransferHandler(){
            public boolean canImport(TransferSupport t){return t.isDataFlavorSupported(DataFlavor.javaFileListFlavor);}
            public boolean importData(TransferSupport t){
                try{for(Object obj:(List<?>)t.getTransferable().getTransferData(DataFlavor.javaFileListFlavor))addPath(((File)obj).toPath());return true;}
                catch(Exception e){error(Desktop.this,e);return false;}
            }
        });
        arrange(true);
        building=false;changing=false;
        if(current!=null){var displayed=current;current=null;display(displayed,false,displayed.optBoolean("volatile")?List.copyOf(pages):null);}else{load();welcome();}
        refresh();if(reopen)openHistory(true);revalidate();repaint();
    }
    void connect(boolean server){
        if(session.locked())return;
        var dialog=new Settings(this,c,0);
        if(server || c.smart()&&c.smartMode()==Smart.FREE)dialog.mode.setSelectedIndex(0);
        if(server)dialog.provider.setSelectedItem(Provider.LOCAL);
        else if(dialog.provider.getSelectedItem()==Provider.LOCAL)dialog.provider.setSelectedItem(Provider.OPENAI);
        dialog.local.setSelected(false);
        dialog.setVisible(true);rebuild();
    }
    void options(int tab){
        if(session.locked())return;
        new Settings(this,c,tab).setVisible(true);rebuild();
    }
    void rebuild(){
        if(floating!=null)floating.dispose();if(widget!=null)widget.dispose();
        remember();String unsent=question.getText(),previous=topicId();
        boolean oldLanguage=Words.isEnglish();
        Words.select(c.number("uiLanguage",0),Locale.getDefault(Locale.Category.DISPLAY));
        if(oldLanguage!=Words.isEnglish()){
            setTitle(Words.kadrAiWindows332());
            if(tray!=null){SystemTray.getSystemTray().remove(tray);tray=null;tray();}
        }
        theme(c);SwingUtilities.updateComponentTreeUI(this);build();
        if(current!=null){
            topic.setSelectedItem(TaskFlow.ALL.equals(previous)?all():previous);
            question.setText(unsent);
        }
    }
    void bind(JComponent root,String key,Runnable r){
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key),key);
        root.getActionMap().put(key,new AbstractAction(){public void actionPerformed(ActionEvent e){r.run();}});
    }
    void answerView(boolean show){
        var cards=(JPanel)empty.getParent();((CardLayout)cards.getLayout()).show(cards,show?(current!=null&&!streaming?"thread":"answer"):"intro");
    }
    void welcome(){
        last="";info.setText(" ");response.setText("");answerView(false);
        boolean free=c.smart()&&c.smartMode()==Smart.FREE;
        intro.setText(c.local()?Words.textRecognition():free?Words.solveOnThisPc():Words.yourSolutionWillAppearHere());
        guide.setText(c.local()?Words.imagesCurrentlyStayOnThisDevice():free?Words.tryArithmeticOrSimpleEquations():Words.addAnImageAndClickSolve());
        subguide.setText(c.local()?Words.chooseHowToSolveProblems():free?Words.connectAModelForOtherProblems():Words.thenAskAboutASpecificProblem());
    }
    public void status(String value){ui(()->{
        if(closing)return;
        status.setText(value.replace('\n',' '));status.setToolTipText(value);hotkeys.setVisible(session.busy.get()==0&&status.getPreferredSize().width<210);
        if(session.held()&&tray!=null&&c.prefs.getBoolean("notify",true)){answerNotice=false;tray.displayMessage(Words.kadrAiContinuation(),value,TrayIcon.MessageType.INFO);}
    });}
    public void refresh(){ui(()->{
        if(building||closing)return;
        boolean busy=session.busy.get()>0,on=session.watching,ready=current!=null,chat=ready&&!c.incognito()&&!current.optBoolean("volatile")&&current.optString("error").isEmpty()&&!current.optBoolean("local")&&!c.local()&&!(c.smart()&&c.smartMode()==Smart.FREE);
        cancelJob.setVisible(busy);reset.setVisible(!busy);cancelJob.setText(Words.cancelQueued()+Math.max(0,session.busy.get()-1));
        int strategy=Math.max(0,Arrays.asList(Plan.STRATEGIES).indexOf(c.route()));
        String origin=c.local()?Words.localTest():c.chat()?"ChatGPT · "+c.chatModel():c.study()?Plan.modelPool(c.route(),c.smartMode()):c.provider().title()+" · "+(strategy==0?c.model():Plan.names()[strategy]);
        String subject=Library.name(c);
        String stopAt=session.until==0?"":Words.until()+java.time.Instant.ofEpochMilli(session.until).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        String caption=(c.incognito()?Words.privateText():"")+origin+(subject.isEmpty()?"":"  /  "+subject)+(on?"  ·  "+(c.autoSeries()?Words.autoGroup2():Words.batch4()+c.batch())+stopAt:"");
        var selected=MonitorSource.get(c);
        monitor.setEnabled(!busy&&!on);
        mode.setText(caption);mode.setToolTipText(caption+(on&&selected.folder?"    "+c.folder():""));
        watch.setIcon(glyph(on?"stop":"play",16));
        watch.setText(on?Words.stop():Words.startMonitoring());watch.setEnabled(on||!busy);
        if(tray!=null)tray.setToolTip(Words.kadrAi5()+(on?selected.toString():Words.monitoringOff2()));
        collect.setVisible(on&&!session.held());collect.setText(c.autoSeries()?Words.noGrouping():Words.autoGroup2());
        drop.setVisible(session.held()||session.waiting>0);
        boolean free=c.smart()&&c.smartMode()==Smart.FREE;
        source.setVisible(!on&&(c.local()||!c.configured()||free));connections.setVisible(source.isVisible());
        offline.setVisible(!on&&!free&&(c.local()||!c.configured()));offline.setEnabled(!busy);
        for(var control:new JButton[]{guideNav,configure,source,library,profiles,reset})control.setEnabled(!busy&&!on);
        var held=session.heldImage();
        showingHeld=held!=null&&(pages.isEmpty()||current!=null);
        sendNow.setVisible(held!=null&&!showingHeld);
        if((showingHeld?held:null)!=notice){
            if(showingHeld&&panes!=null&&!browsing)panes.setSelectedIndex(0);
            if(showingHeld&&current==null){
                heading.setText(Words.imageReceived());
                render(response,"**"+held.reason()+Words.autoGroupingWaitsUpTo45());
                response.setCaretPosition(0);
            }else if(notice!=null&&current==null){
                heading.setText(Words.answerAndChat());welcome();response.setCaretPosition(0);
            }else if(showingHeld){
                heading.setText(Words.previousAnswer());
            }else if(notice!=null){
                heading.setText(current.optBoolean("local")?Words.recognizedText():current.optString("error").isEmpty()?Words.answerAndChat():Words.result());
            }
            notice=showingHeld?held:null;
        }
        var image=showingHeld?held.image():loaded;
        if(preview.image!=image){preview.image=image;preview.repaint();}
        preview.setToolTipText(showingHeld?held.reason()+Words.lastImageInPendingBatch():null);
        history.setEnabled(!busy);solve.setEnabled((showingHeld||!pages.isEmpty())&&!busy);
        solve.setText(showingHeld?Words.solveNow():c.local()?Words.readText():Words.solve());
        sendNow.setToolTipText(Words.processThePendingBatchWithoutThe()+((availableKeys&4)!=0?"  Ctrl+Alt+Enter":""));
        solve.setToolTipText(showingHeld?sendNow.getToolTipText():null);
        retry.setEnabled(ready&&!pages.isEmpty()&&!busy&&!showingHeld);retry.setText(ready&&current.optBoolean("skipped")?Words.skipFilter():Words.retry());
        for(Component btn:branchTabs.getComponents())btn.setEnabled(!busy);
        ask.setEnabled(chat&&!busy);question.setEnabled(chat&&!busy);topic.setEnabled(chat&&!busy);
        rate.setEnabled(ready&&!current.optBoolean("volatile")&&!busy&&!current.optBoolean("local"));details.setEnabled(ready);
        count.setText(showingHeld?Words.batchSize()+held.count()+Words.of5():pages.isEmpty()?Words.text0Of5():(page+1)+" / "+pages.size());
        prev.setEnabled(!showingHeld&&page>0);next.setEnabled(!showingHeld&&page+1<pages.size());remove.setEnabled(!showingHeld&&!pages.isEmpty()&&!busy);
        methods.setVisible(!browsing&&!reporting&&(source.isVisible()||offline.isVisible()||sendNow.isVisible()||drop.isVisible()||collect.isVisible()));
        if(browsing)inbox.sync();
        if(!busy)streaming=false;
        if((browsing||reporting)&&showingHeld&&notice!=null&&!busy)openHistory(false);
        foot.setVisible(ready);composer.setVisible(chat);topic.setVisible(chat);rate.setVisible(ready&&!current.optBoolean("local"));
        answerTools.setVisible(ready);copyText.setEnabled(!last.isBlank());saveText.setEnabled(!last.isBlank());
        clearAll.setVisible(!pages.isEmpty()&&!showingHeld);clearAll.setEnabled(!busy);
        pager.getParent().setVisible(!pages.isEmpty()||showingHeld);pager.setVisible(!showingHeld&&pages.size()>1);solve.setVisible(!pages.isEmpty()||showingHeld);
        if(ready||showingHeld)answerView(true);else if(!busy)answerView(false);
        if(!ready&&!showingHeld&&busy&&empty.isVisible()){
            intro.setText(Words.processingImage());guide.setText(Words.theResultWillAppearHere());subguide.setText("");
        }else if(!busy&&!ready&&!showingHeld&&intro.getText().equals(Words.processingImage()))welcome();
        signal.setIcon(glyph(busy?"clock":on?"capture":"info",17));
        hotkeys.setText(held!=null&&(availableKeys&4)!=0?"Ctrl+Alt+Enter  ·  "+Words.solveNow():keys);hotkeys.setVisible(session.busy.get()==0&&status.getPreferredSize().width<210);revalidate();
    });}
    void toggle(){
        if(session.watching){session.stop(Words.monitoringStopped());return;}
        if(session.locked())return;
        try{
            var selected=MonitorSource.get(c);
            Path dir=null;
            String message="";
            if(selected.folder){
                dir=c.folder().isBlank()?choose(this,true,false,""):Path.of(c.folder());
                if(dir==null)return;
                if(dir.toRealPath().startsWith(Context.HOME.toRealPath()))throw new Vision.Problem(Words.chooseAFolderOutsideKadrS());
                message+=Words.newScreenshotsFromFolder()+dir+"\n\n";
            }
            if(selected.clipboard)message+=Words.allNewClipboardImagesIncludingImages();
            boolean local=c.local()||c.smart()&&c.smartMode()==Smart.FREE;
            String dest=c.local()||c.smart()&&c.smartMode()==Smart.FREE?Words.processingOnThisPc():c.chat()?"ChatGPT":c.smart()?Smart.sources(c):c.provider().title()+" · "+c.url()+Words.configuredStrategyModelsMayAlsoBe();
            if(!yes(this,message+dest+(c.incognito()?Words.historyIsOff():Words.solutionsAreSavedInHistory())+(local?"":Words.dataMayBeSentToThe())+Words.startMonitoring2()))return;
            if(dir!=null)c.prefs.edit().putString("folder",dir.toString()).apply();
            session.start(dir);
        }catch(Exception ex){error(this,ex);}
    }
    void send(){send(false);}
    void send(boolean verify){
        if(pages.isEmpty()||session.busy.get()!=0)return;
        if(!c.local()&&!c.configured()){options(0);return;}
        if(current!=null&&current.optBoolean("volatile")&&!c.incognito()&&!current.optBoolean("skipped")
            &&!yes(this,Words.retryingSavesTheSolutionAndImage()))return;
        if(current!=null&&!c.local()&&(!c.destinations().equals(current.optString("destinations"))||current.optBoolean("local")||current.optBoolean("skipped")||current.optBoolean("textOnly")!=c.enabled("textOnly")))
            if(!yes(this,Words.sendImagesWithCurrentSettingsAnd()))return;
        if(verify){
            if(!Smart.canForce(c)||!yes(this,Words.confirmVerification()))return;
            reporting=false;route();
        }
        session.manual(List.copyOf(pages),verify);
    }
    void ask(){ask(false);}
    void ask(boolean accepted){
        if(!ask.isEnabled()||session.busy.get()>0)return;
        String q=question.getText().trim(),id=topicId();
        if(q.isEmpty()||q.length()>3000){status(Words.enterAQuestionUpTo3());return;}
        if(!TaskFlow.ALL.equals(id)&&!id.matches("\\d{1,6}(?:[.-]\\d{1,5}){0,3}[а-яА-Яa-zA-Z]?")){status(Words.checkTheProblemNumber());return;}
        if(!editing.equals(current.optLong("id")+"#"+id)){
            String typed=question.getText();question.setText("");topic.setSelectedItem(TaskFlow.ALL.equals(id)?all():id);
            question.setText(typed);
        }
        if(!c.smart()||c.smartMode()!=Smart.FREE){
            if(!accepted&&!c.enabled("textOnly")&&TaskFlow.turns(current,id).length()==0){confirm.setVisible(true);revalidate();return;}
            confirm.setVisible(false);
            requested=id;session.ask(current.getLong("id"),id,q);
        }
    }
    void detach(){
        remember();editing="";branchTabs.setVisible(false);confirm.setVisible(false);streaming=false;
        current=null;changing=true;topic.removeAllItems();topic.setSelectedItem(null);changing=false;
        question.setText("");heading.setText(Words.answerAndChat());welcome();
    }
    void clear(){if(session.busy.get()>0)return;if(showingHeld)session.force(false);pages.clear();page=0;detach();cleanup();load();if(panes!=null)panes.setSelectedIndex(0);status(Words.imagesRemovedFromTheWindowHistory());}
    boolean streaming;
    public void partial(String answer){
        draft=answer;
        if(painting.compareAndSet(false,true))SwingUtilities.invokeLater(()->{
            if(!streaming&&panes!=null)panes.setSelectedIndex(1);
            painting.set(false);streaming=true;answerView(true);heading.setText(Words.receivingAnswer2());response.setText(draft);response.setCaretPosition(response.getDocument().getLength());
        });
    }
    public void cancelled(){ui(()->{streaming=false;requested="";if(current!=null){chat();heading.setText(Words.answerAndChat());}else welcome();refresh();});}
    public void show(JSONObject row,boolean notify){display(row,notify,null);}
    public void ephemeral(JSONObject row,List<Uri> images){display(row,true,images);}
    void display(JSONObject row,boolean notify,List<Uri> images){ui(()->{
        if(closing)return;
        boolean follow=current!=null&&row.optLong("id")==current.optLong("id")&&!notify;
        remember();editing="";confirm.setVisible(false);streaming=false;
        long rid=row.optLong("id");boolean replied=follow&&!requested.isBlank()&&TaskFlow.turns(row,requested).length()>TaskFlow.turns(current,requested).length();
        String select=replied?requested:follow?topicId():lastTopics.getOrDefault(rid,"");
        if(replied)drafts.remove(rid+"#"+requested);
        requested="";
        if(select.isBlank()&&row.optJSONObject("dialogs")!=null&&!row.getJSONObject("dialogs").isEmpty())select=row.getJSONObject("dialogs").keys().next();
        current=row;pages.clear();if(images!=null)pages.addAll(images);else for(Object uri:row.getJSONArray("images"))pages.add(Uri.parse(uri.toString()));
        page=0;load();changing=true;topic.removeAllItems();question.setText("");
        for(String id:TaskFlow.topics(current).keySet())topic.addItem(TaskFlow.ALL.equals(id)?all():id);
        if(!select.isBlank())topic.setSelectedItem(TaskFlow.ALL.equals(select)?all():select);
        changing=false;chat();refresh();if(panes!=null)panes.setSelectedIndex(1);
        if(browsing&&notify)inbox.reload();
        if(browsing&&replied)inbox.reload();
        heading.setText(row.optBoolean("local")?Words.recognizedText():row.optString("error").isEmpty()?Words.answerAndChat():Words.result());
        String meta=row.optString("model")+"   ·   "+row.optLong("total")+Words.ms()+(row.optDouble("cost",-1)<0?"":"   ·   "+Usage.dollars(row.optDouble("cost")));
        info.setText(meta);info.setToolTipText(meta);
        if(notify&&!c.incognito()){
            String answer=fullReply(row);
            if(tray!=null&&c.prefs.getBoolean("notify",true)){
                notifiedId=rid;answerNotice=true;
                tray.displayMessage(Words.kadrAi6()+row.optString("model"),AnswerSections.preview(AnswerView.plain(answer),230),TrayIcon.MessageType.INFO);
            }
            if(c.enabled("overlay"))overlay(row);
        }
    });}
    String topicId(){Object x=topic.getEditor().getItem();return x==null||all().equals(x)?TaskFlow.ALL:x.toString().trim();}
    void chat(){
        String branch=topicId();long id=current.optLong("id");String key=id+"#"+branch;
        if(!editing.equals(key)){
            remember();editing=key;lastTopics.put(id,branch);question.setText(drafts.getOrDefault(key,""));confirm.setVisible(false);
        }
        branchTabs.removeAll();
        var branches=TaskFlow.topics(current);
        branches.putIfAbsent(branch,"");
        if(browsing&&branches.size()>1&&branches.size()<=5){
            var keys=new ArrayList<>(branches.keySet());keys.remove(TaskFlow.ALL);keys.add(0,TaskFlow.ALL);
            for(String name:keys){
                var b=button(TaskFlow.ALL.equals(name)?Words.all():Words.numberSign()+name,()->topic.setSelectedItem(TaskFlow.ALL.equals(name)?all():name));
                if(name.equals(branch))style(b,true);
                b.setToolTipText(TaskFlow.label(name));b.setEnabled(session.busy.get()==0);
                branchTabs.add(b);
            }
        }
        branchTabs.setVisible(getContentPane().getHeight()>=580&&branchTabs.getComponentCount()>0&&branchTabs.getPreferredSize().width<Math.max(366,right.getWidth()-50));
        stream.removeAll();
        StringBuilder s=new StringBuilder(current.optString("error").isBlank()?current.optString("answer"):current.optString("error"));
        if(browsing&&loaded!=null){
            var imageLabel=new JLabel(){
                protected void paintComponent(Graphics graphics){
                    super.paintComponent(graphics);if(loaded==null)return;
                    int w=getWidth(),h=getHeight();double factor=Math.min(w/(double)loaded.getWidth(),h/(double)loaded.getHeight());
                    int width=(int)(loaded.getWidth()*factor),height=(int)(loaded.getHeight()*factor);
                    var g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                    g.drawImage(loaded,(w-width)/2,0,width,height,null);g.dispose();
                }
            };
            int pictureHeight=Math.min(128,Math.max(68,loaded.getHeight()*340/Math.max(1,loaded.getWidth())));
            imageLabel.setPreferredSize(new Dimension(200,pictureHeight));imageLabel.setMaximumSize(new Dimension(Integer.MAX_VALUE,pictureHeight));
            imageLabel.setAlignmentX(.5f);
            imageLabel.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));imageLabel.setToolTipText(Words.openFullImage());
            imageLabel.addMouseListener(new MouseAdapter(){public void mouseClicked(MouseEvent e){openHistory(false);}});
            stream.add(imageLabel);stream.add(Box.createVerticalStrut(8));
        }
        if(browsing&&!TaskFlow.ALL.equals(branch)&&!branches.get(branch).isBlank())s=new StringBuilder(branches.get(branch));
        stream.message(current.optString("model",Words.kadrAi()),s.toString(),false);
        var turns=TaskFlow.turns(current,branch);
        for(Object entry:turns){
            var t=(JSONObject)entry;
            stream.message(Words.you()+TaskFlow.label(branch),t.optString("q"),true);
            stream.message(t.optString("model",Words.kadrAi())+(t.optDouble("cost",-1)<0?"":"   ·   "+Usage.dollars(t.optDouble("cost"))),t.optString("a"),false);
            s.append(Words.you2()).append(t.optString("q")).append(Words.kadr()).append(t.optString("model")).append(t.optDouble("cost",-1)<0?"":"   ·   "+Usage.dollars(t.optDouble("cost"))).append("\n").append(t.optString("a"));
        }
        last=s.toString();stream.revalidate();stream.repaint();answerView(true);
        SwingUtilities.invokeLater(()->{var bar=conversation.getVerticalScrollBar();bar.setValue(turns.length()>0?bar.getMaximum():0);});
    }
    void diagnostics(){
        String sources=current.optString("sources"),id=current.optString("courseId");
        report(Words.diagnosticsAndModelAnswers(),CollectionsUI.detail(current));
        var inspected=current;
        var verify=button(Words.solveAndVerify(),()->{
            if(inspected==current&&session.busy.get()==0)send(true);
        });
        boolean canVerify=Smart.canForce(c)&&!pages.isEmpty()&&current.optString("error").isEmpty()
            &&!current.optString("answer").isEmpty()&&!current.optBoolean("local")&&!current.optBoolean("skipped");
        if(sources.isBlank()||id.isBlank()){
            if(canVerify)reportPanel.add(verify,BorderLayout.SOUTH);
            return;
        }
        var menu=new UI.Choice<>(sources.split("\n"));
        menu.getAccessibleContext().setAccessibleName(Words.problemMaterials());
        var open=button(Words.openSource(),()->{
            String source=String.valueOf(menu.getSelectedItem());
            try{
                report(Words.problemMaterials(),new Library(ctx,id).page(source));
                reportPanel.add(button(Words.backToDiagnostics(),this::diagnostics),BorderLayout.SOUTH);
            }catch(Exception ex){error(this,ex);}
        });
        reportPanel.add(canVerify?group(menu,row(open,verify)):group(menu,open),BorderLayout.SOUTH);

    }
    void exportText(){
        if(last.isBlank())return;
        var path=choose(this,false,true,Words.kadrAnswerTxt());if(path!=null)try{Files.writeString(path,last);}catch(IOException ex){error(this,ex);}
    }
    void files(){
        if(session.busy.get()>0)return;
        var fc=new JFileChooser();fc.setMultiSelectionEnabled(true);fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(Words.images2(),"png","jpg","jpeg","bmp"));
        if(fc.showOpenDialog(this)==0)for(File f:fc.getSelectedFiles())addPath(f.toPath());
    }
    void addPath(Path p){
        if(session.busy.get()>0)return;
        if(!Session.picture(p)||!Files.isRegularFile(p)){status(Words.selectAPngJpegOrBmp());return;}
        if(browsing||reporting)openHistory(false);
        if(pages.size()>=5){status(Words.upToFiveImagesPerRequest());return;}
        if(current!=null)detach();
        if(panes!=null)panes.setSelectedIndex(0);
        pages.add(new Uri(p));page=pages.size()-1;load();status(Words.imageAddedCheckTheOrderBefore());
    }
    void load(){
        loaded=null;
        if(!pages.isEmpty())try{loaded=Bitmap.open(pages.get(page),1450).image;}
        catch(Exception ex){status(Session.problem(ex));}
        preview.repaint();refresh();
    }
    void paste(){
        if(session.busy.get()>0)return;
        try{
            var clip=Toolkit.getDefaultToolkit().getSystemClipboard();
            if(!clip.isDataFlavorAvailable(DataFlavor.imageFlavor)){status(Words.noImageOnClipboard());return;}
            var image=(Image)clip.getData(DataFlavor.imageFlavor);
            var bmp=new BufferedImage(image.getWidth(null),image.getHeight(null),BufferedImage.TYPE_INT_RGB);
            var g=bmp.createGraphics();g.drawImage(image,0,0,Color.WHITE,null);g.dispose();captured(bmp);
        }catch(Exception e){error(this,e);}
    }
    void captured(BufferedImage bmp)throws Exception{
        if(c.incognito()||c.shield()){
            if(pages.size()>=5||session.busy.get()>0){status(Words.imageLimitReachedOrProcessorBusy());return;}
            var memory=new java.io.ByteArrayOutputStream();
            ImageIO.write(bmp,"png",memory);
            if(browsing||reporting)openHistory(false);
            if(current!=null)detach();
            pages.add(Uri.memory(memory.toByteArray()));page=pages.size()-1;load();status(Words.imageInMemory());return;
        }
        var out=Files.createTempFile(scratch,"capture-",".png");
        ImageIO.write(bmp,"png",out.toFile());addPath(out);
    }
    boolean picking;
    void capture(){
        if(picking||session.busy.get()>0)return;picking=true;
        if(widget!=null)widget.setVisible(false);if(floating!=null)floating.setVisible(false);setVisible(false);
        var delay=new javax.swing.Timer(240,e->{
            try{new Picker(this).setVisible(true);}
            catch(Exception ex){picking=false;restore();error(this,ex);}
        });delay.setRepeats(false);delay.start();
    }
    static String fullReply(JSONObject row){
        String error=row.optString("error");
        return error.isBlank()?new AnswerSections(row.optString("answer")).display():error;
    }
    JSONObject reply(long id){
        if(c.incognito())return null;
        if(id<=0)return current!=null&&current.optBoolean("volatile")?current:null;
        var rows=ctx.history.read(id);
        return rows.isEmpty()?null:rows.get(0);
    }
    void openNotice(){
        JSONObject record=reply(notifiedId);
        if(record==null){restore();status(Words.entryUnavailable());return;}
        overlay(record);
    }
    JDialog answerDialog(JSONObject record){
        String answer=fullReply(record);
        var dialog=new JDialog((Frame)null,Words.kadrAiAnswer(),false);
        dialog.setDefaultCloseOperation(DISPOSE_ON_CLOSE);
        var p=card();dialog.setContentPane(p);escape(dialog);
        var text=output();render(text,answer);text.setCaretPosition(0);p.add(scroll(text));
        var actions=row(button(Words.copy(),()->copy(answer)));
        long id=record.optLong("id");
        if(id>0&&!record.optBoolean("local")&&record.optString("error").isBlank())
            actions.add(primary(Words.ask(),()->{
                dialog.dispose();restore();
                JSONObject saved=reply(id);
                if(saved==null){status(Words.entryUnavailable());return;}
                show(saved,false);question.requestFocusInWindow();
            }));
        p.add(actions,BorderLayout.SOUTH);
        var b=GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        dialog.setSize(Math.min(510,b.width-40),Math.min(480,b.height-40));
        dialog.setLocation(b.x+b.width-dialog.getWidth()-20,b.y+b.height-dialog.getHeight()-20);
        return dialog;
    }
    void overlay(JSONObject record){
        if(floating!=null)floating.dispose();
        floating=answerDialog(record);
        floating.setAlwaysOnTop(true);floating.setAutoRequestFocus(false);floating.setVisible(true);
    }
    void mini(){
        if(widget!=null)widget.dispose();widget=new JDialog((Frame)null,Words.kadrAi(),false);
        widget.setAlwaysOnTop(true);var p=row(symbol(primary(Words.capture(),this::capture),"capture"),symbol(button(Words.monitoring2(),this::toggle),"play"),symbol(button(Words.open(),this::restore),"pc"));p.setOpaque(true);p.setBackground(paper);p.setBorder(pad(10));
        escape(widget);widget.setDefaultCloseOperation(DISPOSE_ON_CLOSE);widget.setContentPane(p);widget.pack();widget.setLocationRelativeTo(this);widget.setVisible(true);
    }
    void hideToTray(){
        if(tray!=null){setVisible(false);if(widget!=null&&widget.isDisplayable())widget.setVisible(true);}
        else setState(ICONIFIED);
    }
    void restore(){setVisible(true);setExtendedState(NORMAL);toFront();requestFocus();}
    void tray(){
        if(!SystemTray.isSupported())return;
        try{
            var menu=new PopupMenu();var items=new LinkedHashMap<String,Runnable>();
            items.put(Words.openKadrAi(),this::restore);items.put(Words.captureArea(),this::capture);items.put(Words.startStopMonitoring(),this::toggle);
            items.put(Words.openFullAnswer(),()->{if(answerNotice)openNotice();else if(current!=null&&!c.incognito())overlay(current);else restore();});
            items.put(Words.copyAnswer2(),()->copy(last));items.put(Words.solveNow(),()->session.force(true));items.put(Words.resetBatch(),()->session.force(false));items.put(Words.exit(),this::exit);
            items.forEach((label,run)->{MenuItem m=new MenuItem(label);m.addActionListener(e->run.run());menu.add(m);});
            tray=new TrayIcon(logo(48),Words.kadrAi(),menu);tray.setImageAutoSize(true);tray.addActionListener(e->{if(answerNotice)openNotice();else restore();});
            tray.addMouseListener(new MouseAdapter(){public void mouseClicked(MouseEvent e){if(e.getButton()==MouseEvent.BUTTON1)restore();}});
            SystemTray.getSystemTray().add(tray);
        }catch(Exception e){tray=null;}
    }
    void keys(){
        try{
            nativeProcess=Context.helper("hotkeys");
            Thread reader=new Thread(()->{
                try(var stream=nativeProcess.inputReader()){
                    availableKeys=Integer.parseInt(stream.readLine());
                    keys=((availableKeys&1)>0?Words.ctrlAltKCapture():Words.ctrlShiftKInAppCapture())+((availableKeys&2)>0?Words.ctrlAltMMonitor():"");
                    refresh();for(String line;(line=stream.readLine())!=null;){
                        String action=line;
                        ui(()->{if(closing||Arrays.stream(Window.getWindows()).anyMatch(w->w instanceof JDialog dlg&&dlg.isModal()&&dlg.isShowing()))return;
                            if(action.equals("capture"))capture();
                            else if(action.equals("monitor"))toggle();
                            else if(action.equals("solve")&&session.canForce())session.force(true);});
                    }
                }catch(Exception ignored){keys=Words.ctrlShiftKInAppCapture();refresh();}
            },"Kadr shortcuts");reader.setDaemon(true);reader.start();
        }catch(IOException ex){status(Words.globalShortcutsUnavailable());}
    }
    void exit(){
        if(session.locked()&&!yes(this,Words.stopProcessingAndExit()))return;
        closeApp();System.exit(0);
    }
    void closeApp(){
        closing=true;if(floating!=null)floating.dispose();session.close();if(tray!=null)SystemTray.getSystemTray().remove(tray);
        if(widget!=null)widget.dispose();if(nativeProcess!=null)nativeProcess.destroy();cleanup();dispose();
    }
    final class Preview extends JPanel {
        BufferedImage image;
        Preview(){setBackground(bg);setOpaque(false);setFocusable(true);getAccessibleContext().setAccessibleName(Words.openImage());
            getInputMap().put(KeyStroke.getKeyStroke("ENTER"),"open");getActionMap().put("open",new AbstractAction(){public void actionPerformed(ActionEvent e){open();}});
            addFocusListener(new FocusAdapter(){public void focusGained(FocusEvent e){repaint();}public void focusLost(FocusEvent e){repaint();}});
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));addMouseListener(new MouseAdapter(){public void mouseClicked(MouseEvent e){
            open();}});}
        void open(){
            if(image==null){files();return;}
            var pane=scroll(new JLabel(new ImageIcon(image)));pane.setPreferredSize(new Dimension(780,510));
            UI.prompt(Desktop.this,Words.originalImage2(),pane,Words.close());
        }
        void centered(Graphics2D g,String s,int y,Font f,Color color){
            g.setFont(f);g.setColor(color);g.drawString(s,(getWidth()-g.getFontMetrics().stringWidth(s))/2,y);
        }
        protected void paintComponent(Graphics orig){
            super.paintComponent(orig);var g=(Graphics2D)orig.create();int w=getWidth(),h=getHeight();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(bg);g.fillRoundRect(0,0,w,h,18,18);
            if(hasFocus()){g.setColor(green);g.setStroke(new BasicStroke(2));g.drawRoundRect(1,1,w-3,h-3,18,18);}
            if(image!=null){
                double scale=Math.min((w-12d)/image.getWidth(),(h-12d)/image.getHeight());
                int x=(int)(scale*image.getWidth()),y=(int)(scale*image.getHeight());
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,RenderingHints.VALUE_INTERPOLATION_BICUBIC);g.drawImage(image,(w-x)/2,(h-y)/2,x,y,null);
            }else{
                g.setColor(dark?new Color(0x4c7174):new Color(0x99b9b6));g.setStroke(new BasicStroke(1.4f,0,0,2,new float[]{6,5},0));g.drawRoundRect(6,6,w-13,h-13,14,14);
                int y=h/2;
                if(h>180){
                    var art=(Graphics2D)g.create();art.translate(w/2,y-45);art.setStroke(new BasicStroke(2,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
                    art.rotate(-.22);art.setColor(green);art.fillRoundRect(-40,-29,69,53,10,10);
                    art.rotate(.33);art.setColor(paper);art.fillRoundRect(-27,-24,70,53,10,10);art.setColor(green);art.drawRoundRect(-27,-24,70,53,10,10);
                    art.setClip(-26,-23,68,51);art.setColor(pale);art.fillPolygon(new int[]{-27,-7,5,19,45,45,-27},new int[]{20,1,12,-4,20,30,30},7);
                    art.setColor(green);art.drawPolyline(new int[]{-27,-7,5,19,45},new int[]{20,1,12,-4,20},5);
                    art.setColor(new Color(0xf59d50));art.fillOval(-10,-15,10,10);art.dispose();
                }else y-=42;
                centered(g,Words.dropImagesHere(),y+24,font(18,true),ink);
                centered(g,Words.orClickToChooseAFile(),y+49,font(14,false),muted);
                if(h>205)centered(g,Words.pngJpegBmpUpToFive(),y+83,font(13,false),muted);
            }g.dispose();
        }
    }
    static final class Picker extends JDialog {
        final BufferedImage screen;Point start;Rectangle rect;final Desktop app;
        Picker(Desktop owner)throws Exception{
            setUndecorated(true);app=owner;Rectangle bounds=new Rectangle();
            for(var d:GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices())bounds=bounds.union(d.getDefaultConfiguration().getBounds());
            screen=new Robot().createScreenCapture(bounds);setBounds(bounds);
            setAlwaysOnTop(true);setCursor(Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR));
            var mouse=new MouseAdapter(){
                public void mousePressed(MouseEvent e){if(SwingUtilities.isRightMouseButton(e)){finish(false);return;}start=e.getPoint();}
                public void mouseDragged(MouseEvent e){if(start==null)return;rect=new Rectangle(start);rect.add(e.getPoint());rect=rect.intersection(new Rectangle(0,0,getWidth(),getHeight()));repaint();}
                public void mouseReleased(MouseEvent e){finish(true);}
            };addMouseListener(mouse);addMouseMotionListener(mouse);
            owner.bind(getRootPane(),"ESCAPE",()->finish(false));
            setContentPane(new JPanel(){protected void paintComponent(Graphics g){
                g.drawImage(screen,0,0,null);g.setColor(new Color(4,26,31,120));g.fillRect(0,0,getWidth(),getHeight());
                if(rect!=null){g.setClip(rect);g.drawImage(screen,0,0,null);g.setClip(null);g.setColor(Color.CYAN);g.drawRect(rect.x,rect.y,rect.width,rect.height);}
            }});
        }
        void finish(boolean ok){
            if(!app.picking)return;
            dispose();app.picking=false;app.restore();
            try{if(ok&&rect!=null&&rect.width>6&&rect.height>6)app.captured(screen.getSubimage(rect.x,rect.y,rect.width,rect.height));}
            catch(Exception e){error(app,e);}
        }
    }
}
