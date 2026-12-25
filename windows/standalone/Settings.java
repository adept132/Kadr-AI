// SPDX-License-Identifier: GPL-3.0-only
package app.kadrai;

import java.awt.*;
import java.net.URI;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import org.json.*;
import static app.kadrai.UI.*;

final class Settings extends JDialog {
    final Config c;
    final JTabbedPane tabs=new JTabbedPane();
    final java.util.List<Runnable> writers=new ArrayList<>();
    JComboBox<Provider> provider;
    JComboBox<String> model,mode,smart;
    final JTextField address=new JTextField(),price=new JTextField(),limit=new JTextField(),review=new JTextField(),folder=new JTextField();
    final JPasswordField token=new JPasswordField();
    final JLabel keyStatus=hint("");
    final JLabel poolLabel=label("",15,green),routeHint=hint("");
    final JLabel manualHint=hint(Words.manualModelNote(""));
    final JCheckBox local=new JCheckBox(Words.localOcrTestOffline());
    JComboBox<String> uiLanguage;
    final JTextArea prompt=area("",4);
    final Map<String,String> roles=new LinkedHashMap<>();
    final Map<String,String> tariffs=new HashMap<>();
    final Map<String,JSpinner> edges=new LinkedHashMap<>();
    SharedPreferences.Editor next;
    boolean loading;
    String lastModel;
    Settings(JFrame parent,Config config,int tab){
        super(parent,Words.settingsKadrAi(),true);c=config;
        getContentPane().setBackground(paper);
        var root=panel(new BorderLayout(16,16));root.setBorder(pad(20));root.setOpaque(true);root.setBackground(bg);setContentPane(root);
        root.add(heading(Words.settings(),"settings"),BorderLayout.NORTH);escape(this);
        tabs.setTabPlacement(JTabbedPane.LEFT);
        tabs.putClientProperty("JTabbedPane.tabAlignment","leading");
        tabs.putClientProperty("JTabbedPane.tabType","card");
        tabs.setTabLayoutPolicy(JTabbedPane.SCROLL_TAB_LAYOUT);
        source();strategy();response();pictures();account();
        String[] icons={"stack","settings","chat","capture","person"};
        for(int i=0;i<icons.length;i++)tabs.setIconAt(i,glyph(icons[i],18));
        root.add(tabs);root.add(group(hint(Words.keysAreStoredInYourWindows()),row(button(Words.cancel(),this::dispose),primary(Words.save(),this::save))),BorderLayout.SOUTH);
        tabs.setSelectedIndex(tab);
        setSize(Math.min(1000,GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().width-20),Math.min(780,GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds().height-26));setLocationRelativeTo(parent);
    }
    static final class Form extends JPanel implements Scrollable {
        Form(){super(new GridBagLayout());setBorder(pad(16));setOpaque(true);setBackground(paper);}
        int y;
        GridBagConstraints cell(int column){
            var g=new GridBagConstraints();g.gridx=column;g.gridy=y;g.insets=new Insets(5,4,5,4);
            g.anchor=GridBagConstraints.WEST;g.fill=GridBagConstraints.HORIZONTAL;g.weightx=column==1?1:0;return g;
        }
        void line(String name,Component input){
            var caption=label(name,14,muted);if(!name.isBlank()){caption.setLabelFor(input);caption.setToolTipText(name);}if(caption.getPreferredSize().width>194){
                caption.putClientProperty("html.disable",false);
                caption.setText("<html><div width='140'>"+name.replace("&","&amp;").replace("<","&lt;")+"</div></html>");
            }
            caption.setPreferredSize(new Dimension(198,Math.max(24,caption.getPreferredSize().height)));
            add(caption,cell(0));add(wrapped(input,246),cell(1));y++;
        }
        Component wrapped(Component input,int margin){
            if(input instanceof JLabel label && label.getText()!=null && (label.getText().length()>36||Boolean.TRUE.equals(label.getClientProperty("wrap"))) && !label.getText().startsWith("<html>")){
                var note=new JTextArea(label.getText()){
                    public Dimension getPreferredSize(){
                        int width=Math.max(190,Form.this.getWidth()-margin);
                        var view=getUI().getRootView(this);
                        view.setSize(width,Short.MAX_VALUE);
                        return new Dimension(width,(int)Math.ceil(view.getPreferredSpan(javax.swing.text.View.Y_AXIS))+2);
                    }
                };
                note.setLineWrap(true);note.setWrapStyleWord(true);note.setOpaque(false);
                note.setEditable(false);note.setFocusable(false);note.setBorder(null);
                note.setFont(label.getFont());note.setForeground(label.getForeground());
                note.setVisible(!label.getText().isEmpty());
                label.addPropertyChangeListener("text",e->{
                    note.setText(label.getText());
                    note.setVisible(!label.getText().isEmpty());
                });
                input=note;
            }
            return input;
        }
        void wide(Component input){
            var g=cell(0);g.gridwidth=2;g.weightx=1;add(wrapped(input,40),g);y++;
        }
        void title(String name){var head=label(name,18,ink);head.setBorder(new javax.swing.border.EmptyBorder(y==0?0:14,0,4,0));wide(head);}
        void end(){var g=cell(0);g.weighty=1;add(Box.createVerticalGlue(),g);}
        public boolean getScrollableTracksViewportWidth(){return true;}
        public boolean getScrollableTracksViewportHeight(){return false;}
        public Dimension getPreferredScrollableViewportSize(){return getPreferredSize();}
        public int getScrollableUnitIncrement(Rectangle r,int o,int d){return 25;}
        public int getScrollableBlockIncrement(Rectangle r,int o,int d){return 170;}
    }
    Form page(String name){var p=new Form();var pane=scroll(p);pane.setOpaque(true);pane.setBackground(paper);tabs.addTab(name,pane);return p;}
    void flag(Form f,String key,String label,boolean initial){
        var check=new JCheckBox(label,c.prefs.getBoolean(key,initial));f.wide(check);writers.add(()->next.putBoolean(key,check.isSelected()));
    }
    JComboBox<String> options(Form f,String key,String label,String[] names,int value){
        var menu=new UI.Choice<>(names);menu.setSelectedIndex(Math.max(0,Math.min(value,names.length-1)));f.line(label,menu);
        writers.add(()->next.putInt(key,menu.getSelectedIndex()));return menu;
    }
    JSpinner number(Form f,String key,String label,int initial,int from,int to){
        var item=new JSpinner(new SpinnerNumberModel(c.number(key,initial),from,to,1));
        f.line(label,item);writers.add(()->{try{item.commitEdit();}catch(Exception e){throw new IllegalArgumentException();}next.putInt(key,(Integer)item.getValue());});return item;
    }
    Provider selected(){return (Provider)provider.getSelectedItem();}
    String model(){return String.valueOf(model.getEditor().getItem()).trim();}
    void fillProvider(){
        loading=true;Provider p=selected();address.setText(c.address(p));address.setEditable(p==Provider.CUSTOM||p==Provider.LOCAL);
        token.setText("");token.setEnabled(p!=Provider.LOCAL);
        keyStatus.setText(p==Provider.LOCAL?Words.accessVia127001():c.hasKey(p)?Words.keySavedLeaveBlankToKeep():Words.noKeyYet());
        var ids=new LinkedHashSet<>(Arrays.asList(c.models(p)));
        var catalog=c.catalog(p);if(catalog!=null)for(String id:catalog.entries.keySet())if(c.policy().offered(p,id))ids.add(id);
        model.setModel(new DefaultComboBoxModel<>(ids.toArray(String[]::new)));
        model.setSelectedItem(c.model(p));price.setText(c.tariff(p,c.model(p)));lastModel=model();loading=false;
    }
    void source(){
        Form f=page(Words.connection());f.title(Words.answerSource());local.setSelected(c.local());f.wide(local);
        f.wide(hint(Words.uncheckToUseAModelCheck()));
        provider=new UI.Choice<>(Provider.values());provider.setSelectedItem(c.provider());f.line(Words.provider(),provider);
        f.line(Words.requestUrl(),address);f.line(Words.newApiKey(),token);f.line("",keyStatus);
        model=new UI.Choice<>();model.setEditable(true);f.line(Words.modelNameOrId(),model);
        f.wide(manualHint);
        f.line(Words.pricePerMillionTokens(),price);f.line("",hint(Words.inputOutputCachedInUsdLeave()));
        f.wide(row(button(Words.loadModels(),this::fetch),button(Words.deleteKey(),()->{
            if(yes(this,Words.deleteTheSelectedProviderSKey())){c.clearKey(selected());fillProvider();}
        }),button(Words.setRates(),this::rates)));
        f.title(Words.spendingLimits());
        limit.setText(c.get("budget","0"));review.setText(c.get("reviewLimit","0.07"));
        f.line(Words.sessionLimit3(),limit);f.line(Words.reviewBudget(),review);
        f.wide(hint(Words.zeroSessionLimitAllowsUnlimitedSpending()));
        f.wide(hint(Words.limitsUseEstimatedCostsResetThe()));
        f.end();fillProvider();
        provider.addActionListener(e->fillProvider());model.addActionListener(e->{if(!loading&&!model().equals(lastModel)){lastModel=model();price.setText(c.tariff(selected(),lastModel));}});
    }
    void rates(){
        var f=new Form();
        var values=new LinkedHashMap<String,JTextField>();
        for(Provider p:new Provider[]{Provider.OPENAI,Provider.GEMINI}){
            f.title(p.title());for(String id:c.models(p)){
                String key="rate:"+p.name()+":"+p.endpoint+":"+id;
                var text=new JTextField(tariffs.getOrDefault(key,c.tariff(p,id)),19);
                f.line(id,text);values.put(key,text);
            }
        }
        var pane=scroll(f);pane.setPreferredSize(new Dimension(600,420));
        if(UI.prompt(this,Words.inputOutputCachedPerMillionTokens(),pane,Words.apply(),Words.cancel())==0){
            for(var v:values.values())if(!v.getText().isBlank())Usage.rates(v.getText());
            values.forEach((k,v)->tariffs.put(k,v.getText().trim()));
            String active="rate:"+selected().name()+":"+address.getText().trim()+":"+model();
            if(tariffs.containsKey(active))price.setText(tariffs.get(active));
        }
    }
    void fetch(){
        Provider p=selected();
        if(ModelCatalog.endpoint(p,address.getText().trim()).isEmpty()){message(this,Words.enterTheModelIdManuallyFor());return;}
        String key=new String(token.getPassword()).trim(),url=address.getText().trim();
        if(!url.equals(c.address(p))){message(this,Words.saveTheServerUrlFirst());return;}
        var entries=new ArrayList<ModelCatalog.Entry>();
        task(this,()->{
            ModelCatalog catalog=ModelCatalog.fetch(p,url,key.isBlank()?c.token(p):key);
            if(key.isBlank())c.cache(p,catalog);
            for(ModelCatalog.Entry entry:catalog.entries.values())if(c.policy().offered(p,entry.id))entries.add(entry);
            return null;
        },()->{
            JTextField search=new JTextField();
            var only=new JCheckBox(Words.visionModelsOnly(),true);
            var items=new JList<String>();var visible=new ArrayList<String>();
            Runnable show=()->{
                visible.clear();DefaultListModel<String> data=new DefaultListModel<>();
                for(var item:entries)if((!only.isSelected()||item.support.suitable())&&(item.id+" "+item.name).toLowerCase(Locale.ROOT).contains(search.getText().toLowerCase(Locale.ROOT))){
                    data.addElement(item.id+"   ·   "+item.support.label());visible.add(item.id);
                }items.setModel(data);
            };
            search.getDocument().addDocumentListener(new javax.swing.event.DocumentListener(){
                public void insertUpdate(javax.swing.event.DocumentEvent e){show.run();}
                public void removeUpdate(javax.swing.event.DocumentEvent e){show.run();}
                public void changedUpdate(javax.swing.event.DocumentEvent e){show.run();}
            });only.addActionListener(e->show.run());show.run();
            var box=panel(new BorderLayout());box.add(group(search,only),BorderLayout.NORTH);box.add(scroll(items));box.setPreferredSize(new Dimension(660,420));
            if(UI.prompt(this,Words.models(),box,Words.select(),Words.cancel())==0&&items.getSelectedIndex()>=0)model.setSelectedItem(visible.get(items.getSelectedIndex()));
        });
    }
    void strategy(){
        var f=page(Words.strategy2());f.title(Words.modelSelection());
        mode=new UI.Choice<>(Plan.names());mode.setSelectedIndex(Math.max(0,Arrays.asList(Plan.STRATEGIES).indexOf(c.route())));f.line(Words.strategy2(),mode);
        poolLabel.putClientProperty("wrap",true);routeHint.putClientProperty("wrap",true);
        f.wide(poolLabel);f.wide(routeHint);
        int automaticStart=f.getComponentCount();
        smart=options(f,"smartMode",Words.automaticMode(),Smart.modes(),c.smartMode());
        local.addActionListener(e->{if(!local.isSelected()&&mode.getSelectedIndex()==5&&smart.getSelectedIndex()==Smart.FREE)mode.setSelectedIndex(0);});
        f.wide(hint(Words.selectAllowedSourcesForAutomaticMode()));
        flag(f,"smartPaid",Words.openaiApiAllowPaidRequestsIn(),false);
        flag(f,"smartGemini",Words.geminiAllowRequestsInAutomaticMode(),false);
        flag(f,"smartChat",Words.chatgptUseConnectedPlanForReview(),false);
        flag(f,"reuse",Words.reuseAnswersForMatchingProblems(),false);
        flag(f,"handbook",Words.useLocalReference(),true);
        int automaticEnd=f.getComponentCount();
        f.title(Words.reviewAndPreferences());
        flag(f,"focus",Words.sendOnlyTheDetectedCropFor(),false);
        flag(f,"economy",Words.preferLowerCost(),false);
        flag(f,"learn",Words.useRatingsFromHistory(),false);
        flag(f,"alwaysJudge",Words.requestIndependentReviewEvenWhenAnswers(),false);
        options(f,"reasoning",Words.reasoningEffort2(),new String[]{Words.defaultText2(),Words.low2(),Words.medium2()},c.number("reasoning",0));
        int extras=f.getComponentCount();
        f.title(Words.additionalModels());
        f.wide(hint(Words.forComparisonAutomaticSelectionReviewAnd()));
        var panel=new Form();f.wide(panel);
        for(String role:Plan.ROLES)roles.put(role,c.get(role,""));
        Runnable redraw=()->{
            String route=Plan.STRATEGIES[mode.getSelectedIndex()];
            String pool=Plan.modelPool(route,smart.getSelectedIndex());
            poolLabel.setText(pool);
            routeHint.setText("study".equals(route)?Words.studyHelp():Words.modelRule(route));
            manualHint.setText(pool.isEmpty()?"":Words.manualModelNote(pool));
            for(int i=automaticStart;i<automaticEnd;i++)f.getComponent(i).setVisible(route.equals("smart"));
            for(int i=extras;i<extras+3;i++)f.getComponent(i).setVisible(!Plan.fields(route).isEmpty());
            panel.removeAll();panel.y=0;
            for(String key:Plan.fields(Plan.STRATEGIES[mode.getSelectedIndex()])){
                String title=Plan.labels()[Arrays.asList(Plan.ROLES).indexOf(key)];
                JButton select=button("",()->{});
                Runnable show=()->select.setText(roles.get(key).isEmpty()?Words.notSet():Plan.Target.parse(roles.get(key)).label());
                show.run();
                select.addActionListener(e->{
                    var p=new UI.Choice<>(Provider.values());var id=new UI.Choice<String>();id.setEditable(true);
                    p.addActionListener(a->{var x=(Provider)p.getSelectedItem();id.setModel(new DefaultComboBoxModel<>(c.models(x)));id.setSelectedItem(c.model(x));});
                    p.setSelectedItem(selected());
                    if(!roles.get(key).isEmpty()){var old=Plan.Target.parse(roles.get(key));p.setSelectedItem(old.provider);id.setSelectedItem(old.model);}
                    int result=UI.prompt(this,title,stack(label(Words.provider(),14,muted),p,label(Words.model2(),14,muted),id),Words.select(),Words.remove2(),Words.cancel());
                    if(result==0){var x=(Provider)p.getSelectedItem();String name=String.valueOf(id.getEditor().getItem()).trim();
                        if(name.isBlank()||name.matches("(?s).*\\p{Cntrl}.*"))return;
                        roles.put(key,new Plan.Target(x,name,c.address(x)).encode());
                    }else if(result==1)roles.put(key,"");show.run();
                });
                panel.line(title,select);
            }
            panel.revalidate();panel.repaint();f.revalidate();f.repaint();
        };
        mode.addActionListener(e->redraw.run());
        smart.addActionListener(e->redraw.run());
        redraw.run();f.end();
    }
    void response(){
        var f=page(Words.answers());f.title(Words.answerFormat());
        options(f,"format",Words.format(),Config.formats(),c.format());
        prompt.setText(c.prompt());f.line(Words.instructions(),new JScrollPane(prompt));
        f.line("",button(Words.restoreDefault(),()->prompt.setText(Config.defaultPrompt())));
        flag(f,"sections",Words.allAnswersFirstThenExplanations(),true);
        flag(f,"stream",Words.streamAnswers(),true);
        flag(f,"notify",Words.windowsNotificationsForCompletedAnswers(),true);
        flag(f,"overlay",Words.floatingWindowAboveOtherApps(),false);
        f.title(Words.appearance2());
        uiLanguage=options(f,"uiLanguage",Words.languageLabel(),Words.languageChoices(),Words.choice(c.number("uiLanguage",0)));
        options(f,"theme",Words.theme(),new String[]{Words.windowsDefault(),Words.light(),Words.dark()},c.number("theme",0));
        int[] sizes={85,100,115,130,150};
        JComboBox<Integer> scale=new UI.Choice<>(new Integer[]{85,100,115,130,150});
        scale.setSelectedItem(c.number("scale",100));f.line(Words.answerSize(),scale);writers.add(()->next.putInt("scale",sizes[scale.getSelectedIndex()]));
        f.end();
    }
    void pictures(){
        var f=page(Words.images2());f.title(Words.backgroundProcessing());
        var monitor=new UI.Choice<>(MonitorSource.values());
        monitor.setSelectedItem(MonitorSource.get(c));f.line(Words.imageSource(),monitor);
        writers.add(()->next.putString("monitorSource",((MonitorSource)monitor.getSelectedItem()).name()));
        var browse=button(Words.select(),()->{Path p=choose(this,true,false,"");if(p!=null)folder.setText(p.toString());});
        folder.setText(c.folder());f.line(Words.folder(),group(folder,browse));
        Runnable sync=()->{
            boolean enabled=((MonitorSource)monitor.getSelectedItem()).folder;
            folder.setEnabled(enabled);browse.setEnabled(enabled);
        };
        sync.run();monitor.addActionListener(e->sync.run());
        f.wide(hint(Words.folderSupportsPngJpegAndBmp()));
        number(f,"minutes",Words.timerMin0ForOff(),0,0,1440);
        var size=new UI.Choice<>(new String[]{Words.one(),Words.two(),Words.three(),Words.four(),Words.five(),Words.autoUpToFive()});
        size.setSelectedIndex(c.autoSeries()?5:c.batch()-1);f.line(Words.imagesInRequest(),size);
        writers.add(()->next.putBoolean("autoSeries",size.getSelectedIndex()==5).putInt("batch",size.getSelectedIndex()==5?1:size.getSelectedIndex()+1));
        var timing=hint(Words.batchHint(size.getSelectedIndex()));
        size.addActionListener(e->timing.setText(Words.batchHint(size.getSelectedIndex())));
        f.wide(timing);
        f.title(Words.windowsOcr());
        var lang=new UI.Choice<>(new String[]{Words.russian(),Words.english()});lang.setSelectedIndex(c.get("language",Words.defaultOcr()).equals("ru")?0:1);
        f.line(Words.ocrLanguage(),lang);writers.add(()->next.putString("language",lang.getSelectedIndex()==0?"ru":"en-US"));
        flag(f,"tasksOnly",Words.filterOutImagesWithoutProblemsWhile(),true);
        flag(f,"arithmetic",Words.checkCalculationsLocally(),false);
        flag(f,"textOnly",Words.sendOcrTextOnly2(),false);
        f.title(Words.cropEdgesBeforeRecognitionAndSending());
        int i=0;for(String key:new String[]{"left","top","right","bottom"})edges.put(key,number(f,key,new String[]{Words.left2(),Words.top2(),Words.right2(),Words.bottom2()}[i++],0,0,90));
        f.wide(hint(Words.historyStoresTheFullImageFor()));f.end();
    }
    void account(){
        var f=page("ChatGPT");f.title(Words.personalChatgptPlan());
        f.wide(hint(Words.signInThroughYourBrowserAccess()));
        f.wide(hint(Words.subscriptionModeUsesYourPlanLimits()));
        var state=label("",15,green);f.wide(state);
        var list=new UI.Choice<String>();f.line(Words.subscriptionModel(),list);
        var use=new JCheckBox(Words.useChatgptPlanInsteadOfApi(),c.chat());f.wide(use);
        use.addActionListener(e->{if(use.isSelected())local.setSelected(false);});
        JButton fetch=button(Words.loadModels(),()->{
            List<String> models=new ArrayList<>();
            task(this,()->{
                var entries=ChatAccount.request(ChatAccount.API+"/models",null,ChatAccount.access(c)).getJSONArray("models");
                for(Object entry:entries){JSONObject o=(JSONObject)entry;if("list".equals(o.optString("visibility")))models.add(o.getString("slug"));}
                if(models.isEmpty())throw new Vision.Problem(Words.noModelsAvailable());return null;
            },()->{
                String previous=(String)list.getSelectedItem();
                list.setModel(new DefaultComboBoxModel<>(models.toArray(String[]::new)));
                if(previous!=null&&models.contains(previous))list.setSelectedItem(previous);
            });
        });
        JButton unbind=button(Words.disconnectAfterSignOut(),()->{
            if(!c.prefs.contains("chat.secret")&&yes(this,Words.disconnectThisDevice())){
                c.prefs.edit().remove(ChatAccount.CLIENT).remove("chat.sub").apply();
                state.setText(Words.deviceDisconnected());
            }
        });
        var loggedIn=panel(new BorderLayout());
        Runnable sync=()->{
            boolean ok=c.prefs.contains("chat.secret");state.setText(ok?Words.accountConnected():Words.signedOut());
            list.removeAllItems();if(ok&&!c.chatModel().isBlank())list.addItem(c.chatModel());
            list.setEnabled(ok);fetch.setEnabled(ok);use.setEnabled(ok);if(!ok)use.setSelected(false);
            loggedIn.setVisible(ok);unbind.setVisible(!ok&&(c.prefs.contains(ChatAccount.CLIENT)||c.prefs.contains("chat.sub")));
            f.revalidate();f.repaint();
        };
        var login=primary(Words.signInWithChatgpt(),()->task(this,()->{
            ChatAccount.preflight();
            try(var l=new ChatAccount.Login(c)){java.awt.Desktop.getDesktop().browse(URI.create(l.url()));l.finish(c);}
            return Words.signedInLoadTheListChoose();
        },sync));
        f.wide(row(login,fetch,button(Words.limits(),()->{try{java.awt.Desktop.getDesktop().browse(URI.create("https://chatgpt.com/settings/usage"));}catch(Exception ex){error(this,ex);}})));
        f.title(Words.connectionDiagnostics());
        f.wide(row(button(Words.testConnection(),()->task(this,()->{
            ChatAccount.preflight();return Words.openaiSignInServerAndSigning();
        },()->{})),hint(Words.usingWindowsNetworkSettings())));
        loggedIn.add(row(button(Words.signOutOfChatgpt(),()->{if(yes(this,Words.endChatgptSession()))task(this,()->{
            try{ChatAccount.logout(c);}finally{c.prefs.edit().putBoolean("useChat",false).apply();ui(sync);}return null;
        },sync);})));
        f.wide(loggedIn);f.wide(row(unbind));sync.run();
        writers.add(()->{
            if(use.isSelected()&&(!c.prefs.contains("chat.secret")||list.getSelectedItem()==null))throw new IllegalArgumentException(Words.selectAChatgptModel());
            next.putBoolean("useChat",use.isSelected());if(list.getSelectedItem()!=null)next.putString("chat.model",list.getSelectedItem().toString());
        });f.end();
    }
    int edge(String key){return (int)edges.get(key).getValue();}
    static double money(String value){
        double d=Double.parseDouble(value.trim().replace(',','.'));if(!Double.isFinite(d)||d<0)throw new IllegalArgumentException();return d;
    }
    void invalid(int tab,JComponent field,String why){
        tabs.setSelectedIndex(tab);field.requestFocusInWindow();field.scrollRectToVisible(new Rectangle(field.getSize()));
        field.putClientProperty("JComponent.outline","error");
        javax.swing.Timer clear=new javax.swing.Timer(5000,e->field.putClientProperty("JComponent.outline",null));clear.setRepeats(false);clear.start();
        message(this,why);
    }
    void save(){
        try{
            for(JTextField field:new JTextField[]{limit,review})try{money(field.getText());}
            catch(IllegalArgumentException e){invalid(0,field,Words.enterANonnegativeAmountInUsd());return;}
            next=c.prefs.edit();
            for(var writer:writers)writer.run();
            Provider p=selected();String id=model(),url=address.getText().trim(),rates=price.getText().trim();
            String route=Plan.STRATEGIES[mode.getSelectedIndex()];
            if(!local.isSelected()&&route.equals("smart")&&smart.getSelectedIndex()==Smart.FREE&&!new String(token.getPassword()).isBlank()){
                if(!yes(this,Words.offlineModeSelectedSwitchStrategyTo()))return;
                route="one";
            }
            if((route.equals("study")||route.equals("audit"))&&p!=Provider.OPENAI)throw new Vision.Problem(Words.selectOpenaiForTheStudyStrategy());
            if(edge("left")+edge("right")>90||edge("top")+edge("bottom")>90)throw new Vision.Problem(Words.combinedCropMustNotExceed90());
            if(id.isBlank()||id.length()>200||id.matches("(?s).*\\p{Cntrl}.*")||prompt.getText().isBlank()||prompt.getText().length()>16000)
                throw new Vision.Problem(Words.checkModelNameAndInstructions());
            if(p==Provider.CUSTOM&&!Provider.validUrl(url)||p==Provider.LOCAL&&!Provider.loopback(url)){invalid(0,address,Words.checkTheApiUrl());return;}
            if(!id.equals(lastModel)&&rates.equals(c.tariff(p,lastModel)))rates=c.tariff(p,id);
            if(!rates.isEmpty())try{Usage.rates(rates);}catch(Exception ex){invalid(0,price,Words.enterRatesAsInputOutputOr());return;}
            next.putString("budget",Double.toString(money(limit.getText()))).putString("reviewLimit",Double.toString(money(review.getText())))
                .putString("folder",folder.getText().trim()).putBoolean("local",local.isSelected()).putString("strategy",route);
            tariffs.forEach((k,v)->c.storeRate(next,k,v));roles.forEach(next::putString);
            c.save(p,url,id,prompt.getText(),new String(token.getPassword()).trim());
            c.storeRate(next,c.rateKey(),rates);next.apply();token.setText("");dispose();
        }catch(Exception e){error(this,e);}
    }
}
