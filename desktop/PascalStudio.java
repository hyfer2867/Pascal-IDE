import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.regex.*;
import java.util.stream.Stream;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import javax.swing.tree.*;

public final class PascalStudio extends StudioTheme {
    Path folder;
    final JTabbedPane files=tabs(), tools=tabs();
    final RunProfiles profiles=new RunProfiles();
    final DebugPane inspector=new DebugPane(this);
    final JPanel side=roundedPanel(new BorderLayout(),PANEL);
    final JLabel position=label("",DIM,11), state=label("Ready",MINT,11);
    final JTree tree=new JTree();
    final FileStructure outline=new FileStructure(this::editor);
    final ProgramConsole terminal=new ProgramConsole(this::sendInput);
    final JButton saveButton=button("","save","Save",false,()->save(editor()));
    String lastProfile=RunProfiles.CURRENT;
    final LiveProblems liveProblems=new LiveProblems(this);
    final DefaultListModel<Problem> problems=new DefaultListModel<>();
    final JList<Problem> problemList=new JList<>(problems);
    final JButton run=button("","run","Run · ⌃R",true,()->launch(false));
    final JButton debug=button("","debug","Debug · ⌃D",false,()->launch(true));
    final JButton stop=button("","stop","Stop",false,()->{interrupted=true;send("stop");});
    final JSplitPane horizontal,vertical;
    SourceEditor target;
    Process session;
    PrintWriter control;
    boolean paused,debugging;
    String partial="";
    Integer exitCode;
    boolean interrupted;
    static final Pattern DIAGNOSTIC=Pattern.compile("^(.+?)\\((\\d+),(\\d+)\\)\\s+(Error|Fatal|Warning|Note):\\s*(.*)",Pattern.CASE_INSENSITIVE);
    record Problem(Path file,int line,int column,String message){
        public String toString(){return file.getFileName()+"  ·  "+line+":"+column+"     "+message;}
    }
    static boolean pascal(Path p){return p!=null&&p.getFileName().toString().matches("(?i).*\\.(pas|pp|lpr|inc)");}
    static JTabbedPane tabs(){
        JTabbedPane t=new JTabbedPane();t.setFont(ui(12,false));t.setForeground(INK);t.setBackground(PANEL);
        t.setUI(new BasicTabbedPaneUI(){
            protected void installDefaults(){super.installDefaults();tabInsets=new Insets(8,12,8,12);
                contentBorderInsets=new Insets(1,0,0,0);tabAreaInsets=new Insets(4,5,4,5);selectedTabPadInsets=new Insets(0,0,0,0);}
            protected void paintTabBackground(Graphics g,int p,int i,int x,int y,int w,int h,boolean selected){
                if(selected)fillRounded(g,StudioTheme.TOP,x+2,y+2,w-4,h-4,12);}
            protected void paintTabBorder(Graphics g,int p,int i,int x,int y,int w,int h,boolean selected){
                if(selected)fillRounded(g,MINT,x+12,y+h-5,w-24,2,2);}
            protected void paintContentBorder(Graphics g,int p,int i){}
        });return t;
    }
    PascalStudio(Path initial){
        super("Pascal Studio");
        getRootPane().putClientProperty("apple.awt.fullWindowContent",true);
        getRootPane().putClientProperty("apple.awt.transparentTitleBar",true);
        getRootPane().putClientProperty("apple.awt.windowTitleVisible",false);
        folder=initial.getParent();
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);setMinimumSize(new Dimension(690,460));setSize(1180,780);
        JPanel shell=panel(new BorderLayout(0,5),CHROME);shell.setBorder(new javax.swing.border.EmptyBorder(0,8,2,8));setContentPane(shell);
        JPanel header=panel(new BorderLayout(10,0),CHROME);header.setBorder(new javax.swing.border.EmptyBorder(8,72,5,4));shell.add(header,BorderLayout.NORTH);
        JPanel identity=new JPanel(new FlowLayout(FlowLayout.LEFT,0,0));
        identity.setOpaque(false);
        JLabel emblem=label("",MINT,16);
        emblem.setIcon(icon("brand",MINT));
        emblem.setBorder(pad(4,5));
        JPanel tile=roundedPanel(new BorderLayout(),c(0x263e40));tile.add(emblem);
        identity.add(tile);
        JLabel wordmark=label("Pascal",INK,18);
        wordmark.setFont(ui(18,true));wordmark.setBorder(pad(0,7));identity.add(wordmark);
        JLabel studio=label("Studio",DIM,18);studio.setFont(ui(18,false));identity.add(studio);
        header.add(identity,BorderLayout.CENTER);
        stylePicker(profiles.picker);
        JPanel actions=row(CHROME);actions.add(button("","search","Go to File · ⇧⌘O",false,this::quickOpen));
        actions.add(button("","help","Keyboard shortcuts and help",false,this::showHelp));saveButton.setIcon(icon("save",MINT));saveButton.setDisabledIcon(icon("save",DIM.darker()));actions.add(saveButton);actions.add(profiles.picker);actions.add(run);actions.add(debug);actions.add(stop);
        header.add(actions,BorderLayout.EAST);
        JPanel sideHead=row(PANEL);sideHead.setOpaque(false);sideHead.setBorder(pad(8,10));sideHead.add(label("Project",INK,14));
        sideHead.add(button("","folder","Open Folder",false,this::chooseFolder));
        JButton create=button("","plus","Create file or directory",false,this::newFile);sideHead.add(create);
        side.add(sideHead,BorderLayout.NORTH);tree.setRowHeight(29);tree.setRootVisible(true);tree.setShowsRootHandles(true);
        tree.setCellRenderer(new DefaultTreeCellRenderer(){
            public Component getTreeCellRendererComponent(JTree t,Object node,boolean sel,boolean exp,boolean leaf,int row,boolean focus){
                super.getTreeCellRendererComponent(t,node,sel,exp,leaf,row,focus);
                Object obj=((DefaultMutableTreeNode)node).getUserObject();if(obj instanceof Path p){
                    setText(p.getFileName()==null?p.toString():p.getFileName().toString());boolean dir=Files.isDirectory(p);
                    setIcon(icon(dir?"folder":"file",dir?GOLD:MINT));}
                setFont(ui(12,false));return this;
            }});
        tree.addTreeWillExpandListener(new TreeWillExpandListener(){
            public void treeWillCollapse(TreeExpansionEvent e){}public void treeWillExpand(TreeExpansionEvent e){populate((DefaultMutableTreeNode)e.getPath().getLastPathComponent());}});
        tree.addMouseListener(new MouseAdapter(){
            public void mousePressed(MouseEvent e){projectMenu(e);}
            public void mouseReleased(MouseEvent e){projectMenu(e);}
            public void mouseClicked(MouseEvent e){if(SwingUtilities.isLeftMouseButton(e)&&e.getClickCount()==2)treeOpen();}
        });
        bind(tree,"ENTER",this::treeOpen);
        JScrollPane projectScroll=new JScrollPane(tree);projectScroll.setBackground(PANEL);projectScroll.setBorder(pad(0,6));side.add(projectScroll);
        side.add(outline,BorderLayout.SOUTH);
        JPanel console=panel(new BorderLayout(0,1),LINE);
        terminal.setEditable(false);terminal.setFont(mono(12));terminal.setBackground(BG);
        terminal.setForeground(INK);terminal.setMargin(new Insets(9,12,9,12));terminal.reset("Run or debug a program to see its output here.\n");
        JScrollPane transcript=new JScrollPane(terminal);console.add(transcript);
        JPanel debugConsole=panel(new BorderLayout(),BG);
        JSplitPane debugLayout=split(JSplitPane.HORIZONTAL_SPLIT,inspector,debugConsole,.55);
        tools.addTab("Run",console);problemList.setFont(ui(13,false));problemList.setFixedCellHeight(30);
        problemList.addMouseListener(new MouseAdapter(){public void mouseClicked(MouseEvent e){if(e.getClickCount()==2)openProblem();}});
        bind(problemList,"ENTER",this::openProblem);JPanel diagnostics=panel(new BorderLayout(),PANEL);
        diagnostics.add(label("Live compiler diagnostics for the active file. Double-click to open the source line.",DIM,12),BorderLayout.NORTH);
        diagnostics.add(new JScrollPane(problemList));tools.addTab("Problems",diagnostics);tools.addTab("Debugger",debugLayout);
        tools.addChangeListener(e->{JPanel host=tools.getSelectedIndex()==2?debugConsole:console;
            if(transcript.getParent()!=host){host.add(transcript);host.revalidate();host.repaint();
                if(host==debugConsole)SwingUtilities.invokeLater(()->debugLayout.setDividerLocation(.55));}});
        profiles.picker.addActionListener(e->{updateControls();String choice=(String)profiles.picker.getSelectedItem();
            if(RunProfiles.MANAGE.equals(choice)){profiles.picker.setSelectedItem(lastProfile);
                SwingUtilities.invokeLater(this::editProfiles);}
            else if(choice!=null)lastProfile=choice;});
        files.addChangeListener(e->{refresh();liveProblems.schedule();});JPanel editorCard=roundedPanel(new BorderLayout(),PANEL);editorCard.add(files);
        horizontal=split(JSplitPane.HORIZONTAL_SPLIT,side,editorCard,0);
        horizontal.setDividerLocation(230);vertical=split(JSplitPane.VERTICAL_SPLIT,horizontal,new ToolWindowPanel(tools),.75);shell.add(vertical);
        JPanel footer=panel(new BorderLayout(),CHROME);footer.setBorder(pad(4,8));footer.add(state,BorderLayout.WEST);
        JPanel editorStatus=row(CHROME);
        JComboBox<Integer> indentPicker=new JComboBox<>(new Integer[]{1,2,3,4,5,6,7,8});
        indentPicker.setSelectedItem(SourceEditor.indentWidth);
        indentPicker.setToolTipText("Indent width in spaces");
        indentPicker.getAccessibleContext().setAccessibleName("Indent width in spaces");
        indentPicker.addActionListener(event->{
            SourceEditor.indentWidth=(Integer)indentPicker.getSelectedItem();
            java.util.prefs.Preferences.userNodeForPackage(SourceEditor.class).putInt("indentWidth",SourceEditor.indentWidth);
            liveProblems.schedule();
        });
        editorStatus.add(position);editorStatus.add(new JLabel("Spaces"));editorStatus.add(indentPicker);
        footer.add(editorStatus,BorderLayout.EAST);shell.add(footer,BorderLayout.SOUTH);
        menus();reload();open(initial);updateControls();
        addWindowListener(new WindowAdapter(){public void windowClosing(WindowEvent e){
            for(int i=0;i<files.getTabCount();i++){SourceEditor ed=(SourceEditor)files.getComponentAt(i);if(ed.dirty&&!save(ed))return;}
            if(session!=null)send("stop");dispose();}});
        setLocationRelativeTo(null);SwingUtilities.invokeLater(()->vertical.setDividerLocation(.70));
    }
    static JPanel row(Color c){return panel(new FlowLayout(FlowLayout.LEFT,5,0),c);}
    static JSplitPane split(int direction,Component a,Component b,double weight){
        JSplitPane s=new JSplitPane(direction,a,b);s.setDividerSize(8);s.setResizeWeight(weight);s.setContinuousLayout(true);s.setBackground(CHROME);
        s.setUI(new javax.swing.plaf.basic.BasicSplitPaneUI(){
            public javax.swing.plaf.basic.BasicSplitPaneDivider createDefaultDivider(){
                return new javax.swing.plaf.basic.BasicSplitPaneDivider(this){
                    public void paint(Graphics g){g.setColor(CHROME);g.fillRect(0,0,getWidth(),getHeight());}
                };
            }
        });return s;}
    void menus(){
        JMenuBar bar=new JMenuBar();setJMenuBar(bar);JMenu file=new JMenu("File"),nav=new JMenu("Navigate"),exec=new JMenu("Run");
        bar.add(file);bar.add(nav);bar.add(exec);
        menu(file,"Open Project…","meta O",this::chooseFolder);menu(file,"New File","meta N",this::newFile);
        menu(file,"Save","meta S",()->save(editor()));menu(file,"Close Tab","meta W",()->{SourceEditor ed=editor();if(ed!=null&&confirm(ed))files.remove(ed);});
        menu(nav,"Go to File…","meta shift O",this::quickOpen);menu(nav,"Find…","meta F",this::find);
        menu(nav,"File Structure","meta shift J",()->{if(!side.isVisible()){side.setVisible(true);horizontal.setDividerLocation(230);}outline.focusSearch();});
        menu(nav,"Replace…","meta R",()->{if(editor()!=null)editor().search.open(true);});
        menu(nav,"Go to Line…","meta L",()->{SourceEditor ed=editor();if(ed!=null){String n=JOptionPane.showInputDialog(this,"Line number");try{ed.jump(Integer.parseInt(n),1);}catch(NumberFormatException ignored){}}});
        menu(nav,"Toggle Project","meta 1",()->{side.setVisible(!side.isVisible());horizontal.setDividerLocation(side.isVisible()?220:0);});
        menu(exec,"Run","ctrl R",()->launch(false));menu(exec,"Debug","ctrl D",()->launch(true));
        JMenu help=new JMenu("Code");bar.add(help);
        menu(help,"Quick Documentation","ctrl J",()->{if(editor()!=null)editor().documentation();});
        menu(help,"Complete Code","meta PERIOD",()->{if(editor()!=null)editor().complete();});
        menu(exec,"Edit Run Configurations…",null,this::editProfiles);
        menu(exec,"Toggle Line Breakpoint","meta B",()->{if(editor()!=null)editor().toggleAtCaret();});
        menu(exec,"Stop","ctrl shift X",()->{if(session!=null){interrupted=true;send("stop");}});
        menu(exec,"Evaluate Expression…","ctrl E",()->{if(paused){
            String expr=JOptionPane.showInputDialog(this,"Expression in the selected frame");
            if(expr!=null&&!expr.isBlank()){tools.setSelectedIndex(2);inspector.watches.put(expr,"…");inspector.renderWatches();debugAction("watch",expr);}}});
        for(String[] step:new String[][]{{"Resume","ctrl shift R","continue"},{"Step Over","ctrl shift O","next"},{"Step Into","ctrl shift I","stepIn"},{"Step Out","ctrl shift U","stepOut"}})
            menu(exec,step[0],step[1],()->{if(paused)debugAction(step[2],"");});
    }
    void menu(JMenu menu,String title,String key,Runnable action){JMenuItem item=menu.add(title);if(key!=null)item.setAccelerator(KeyStroke.getKeyStroke(key));item.addActionListener(e->action.run());}
    static void bind(JComponent c,String key,Runnable fn){c.getInputMap().put(KeyStroke.getKeyStroke(key),key);
        c.getActionMap().put(key,new AbstractAction(){public void actionPerformed(ActionEvent e){fn.run();}});}
    SourceEditor editor(){return (SourceEditor)files.getSelectedComponent();}
    void refresh(){
        SourceEditor ed=editor();if(ed==null){position.setText("");outline.refresh();updateControls();return;}
        int index=files.indexOfComponent(ed);files.setTitleAt(index,ed.name()+(ed.dirty?"  •":""));
        position.setText("Line "+ed.line()+"     /     UTF-8     /     Free Pascal");
        outline.refresh();
        updateControls();
    }
    void updateControls(){
        run.setEnabled(session==null&&editor()!=null&&(profiles.selected()!=null||pascal(editor().path)));debug.setEnabled(run.isEnabled());stop.setEnabled(session!=null);
        saveButton.setEnabled(editor()!=null&&editor().dirty);
        terminal.setEditable(session!=null&&!paused);inspector.controls(debugging&&session!=null,paused);
    }
    void addEditor(Path p,String s){SourceEditor ed=new SourceEditor(p,s,this::refresh);liveProblems.watch(ed);files.addTab(ed.name(),icon("file",MINT),ed);
        files.setSelectedComponent(ed);ed.text.requestFocusInWindow();refresh();}
    void open(Path p){p=p.toAbsolutePath().normalize();for(int i=0;i<files.getTabCount();i++){
        if(p.equals(((SourceEditor)files.getComponentAt(i)).path)){files.setSelectedIndex(i);return;}}
        try{String s=Files.readString(p);addEditor(p,s.startsWith("\uFEFF")?s.substring(1):s);}
        catch(IOException e){error(e);}}
    boolean save(SourceEditor ed){if(ed==null||ed.path==null)return false;
        try{if(ed.dirty)Files.writeString(ed.path,ed.source());ed.dirty=false;
            files.setTitleAt(files.indexOfComponent(ed),ed.name());refresh();return true;}catch(IOException e){error(e);return false;}}
    void editProfiles(){try{profiles.edit(this,editor()==null?null:editor().path);}catch(IOException e){error(e);}}
    void projectMenu(MouseEvent event){
        if(!event.isPopupTrigger())return;
        TreePath clicked=tree.getPathForLocation(event.getX(),event.getY());
        tree.setSelectionPath(clicked);
        Path path=folder;
        if(clicked!=null&&((DefaultMutableTreeNode)clicked.getLastPathComponent()).getUserObject() instanceof Path item)
            path=item;
        Path selected=path;
        Path directory=Files.isDirectory(path)?path:path.getParent();
        JPopupMenu popup=new JPopupMenu();
        JMenu create=new JMenu("New");
        for(String kind:List.of("Pascal Program","Pascal Unit","Pascal Include","Text File","File","Directory")){
            menu(create,kind,null,()->{
                String name=JOptionPane.showInputDialog(this,"Name",kind,JOptionPane.PLAIN_MESSAGE);
                if(name!=null)try{createFile(directory,kind,name.trim());}catch(IOException|InvalidPathException e){error(e);}
            });
        }
        popup.add(create);
        if(Files.isRegularFile(selected))popup.add("Open").addActionListener(e->open(selected));
        popup.add("Reveal in Finder").addActionListener(e->{
            try{Desktop.getDesktop().browseFileDirectory(selected.toFile());}
            catch(UnsupportedOperationException ex){error(ex);}
        });
        popup.add("Copy Path").addActionListener(e->Toolkit.getDefaultToolkit().getSystemClipboard()
            .setContents(new java.awt.datatransfer.StringSelection(selected.toString()),null));
        if(!selected.equals(folder)){
            popup.addSeparator();
            popup.add("Rename…").addActionListener(e->renameProjectItem(selected));
            popup.add("Move to Trash…").addActionListener(e->trashProjectItem(selected));
        }
        popup.show(tree,event.getX(),event.getY());
    }
    List<SourceEditor> editorsUnder(Path path){
        List<SourceEditor> matches=new ArrayList<>();
        for(Component component:files.getComponents())
            if(component instanceof SourceEditor ed&&ed.path!=null&&ed.path.startsWith(path))matches.add(ed);
        return matches;
    }
    void renameProjectItem(Path path){
        String name=JOptionPane.showInputDialog(this,"New name",path.getFileName().toString());
        if(name==null||name.equals(path.getFileName().toString()))return;
        try{
            validateProjectName(name);
            Path destination=path.resolveSibling(name);
            List<SourceEditor> affected=editorsUnder(path);
            Files.move(path,destination);
            for(SourceEditor ed:affected){
                ed.path=destination.resolve(path.relativize(ed.path));
                files.setTitleAt(files.indexOfComponent(ed),ed.name()+(ed.dirty?"  •":""));
            }
            revealProjectItem(destination);
            refresh();
        }catch(IOException|InvalidPathException e){error(e);}
    }
    void trashProjectItem(Path path){
        if(JOptionPane.showConfirmDialog(this,"Move "+path.getFileName()+" to Trash?","Move to Trash",
                JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        List<SourceEditor> affected=editorsUnder(path);
        for(SourceEditor ed:affected)if(ed.dirty&&!save(ed))return;
        try{
            if(!Desktop.getDesktop().moveToTrash(path.toFile()))throw new IOException("Could not move item to Trash.");
            affected.forEach(files::remove);
            reload();
        }catch(IOException|UnsupportedOperationException e){error(e);}
    }
    static void validateProjectName(String name)throws IOException{
        if(name.isBlank()||name.contains("/")||name.startsWith("."))throw new IOException("Enter a visible file or directory name.");
    }
    void newFile(){
        JComboBox<String> kind=new JComboBox<>(new String[]{"Pascal Program","Pascal Unit","Pascal Include","Text File","File","Directory"});
        JTextField name=new JTextField(22);JPanel form=new JPanel(new GridLayout(0,1,0,4));form.add(new JLabel("Type"));form.add(kind);form.add(new JLabel("Name"));form.add(name);
        if(JOptionPane.showConfirmDialog(this,form,"New in project",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        Path dir=folder;Object selected=tree.getLastSelectedPathComponent();
        if(selected instanceof DefaultMutableTreeNode node&&node.getUserObject() instanceof Path path)dir=Files.isDirectory(path)?path:path.getParent();
        try{createFile(dir,(String)kind.getSelectedItem(),name.getText().trim());}catch(IOException|InvalidPathException e){error(e);}
    }
    void createFile(Path dir,String kind,String name)throws IOException{
        validateProjectName(name);
        String suffix=switch(kind){case "Pascal Program","Pascal Unit"->".pas";case "Pascal Include"->".inc";case "Text File"->".txt";default->"";};
        if(!name.contains("."))name+=suffix;
        Path p=dir.resolve(name);String id=name.replaceFirst("\\..*$","").replaceAll("[^A-Za-z0-9_]","_");
        if(id.isEmpty()||Character.isDigit(id.charAt(0)))id="P_"+id;
        if(kind.equals("Directory"))Files.createDirectory(p);
        else{String template=switch(kind){case "Pascal Program"->"program "+id+";\nbegin\nend.\n";case "Pascal Unit"->"unit "+id+";\ninterface\nimplementation\nend.\n";default->"";};
            Files.writeString(p,template,StandardOpenOption.CREATE_NEW);}
        revealProjectItem(p);
        if(Files.isRegularFile(p))open(p);
    }
    void revealProjectItem(Path p){
        reload();DefaultMutableTreeNode node=(DefaultMutableTreeNode)tree.getModel().getRoot();
        for(Path part:folder.relativize(p)){populate(node);DefaultMutableTreeNode found=null;
            for(int i=0;i<node.getChildCount();i++){DefaultMutableTreeNode child=(DefaultMutableTreeNode)node.getChildAt(i);
                if(child.getUserObject() instanceof Path fp&&fp.getFileName().equals(part)){found=child;break;}}
            if(found==null)break;node=found;}
        TreePath selection=new TreePath(node.getPath());tree.setSelectionPath(selection);tree.scrollPathToVisible(selection);
    }
    void showHelp(){
        StringBuilder text=new StringBuilder("KEYBOARD SHORTCUTS\n\n");
        JMenuBar bar=getJMenuBar();for(int i=0;i<bar.getMenuCount();i++){JMenu m=bar.getMenu(i);
            for(Component c:m.getMenuComponents())if(c instanceof JMenuItem item&&item.getAccelerator()!=null){
                KeyStroke k=item.getAccelerator();text.append(item.getText()).append("   ").append(InputEvent.getModifiersExText(k.getModifiers())).append(" ").append(KeyEvent.getKeyText(k.getKeyCode())).append("\n");}}
        text.append("\nUndo: ⌘Z or ⌘Y    Redo: ⇧⌘Z\nCopy / Cut / Paste / Select all: ⌘C / ⌘X / ⌘V / ⌘A\nCompletion: arrows to select, Return or Tab to insert, Esc to dismiss.\nWatches: Return to add, Backspace to remove.\n\nConsole: type after the output and press Return to send a line.\nProblems: compiler messages; double-click or press Return to open a location.\nCreate named files with +. Edits are saved on run and window close.\nThe default compiler mode is ObjFPC.");
        JTextArea view=new JTextArea(text.toString(),22,54);view.setEditable(false);view.setCaretPosition(0);
        JOptionPane.showMessageDialog(this,new JScrollPane(view),"Pascal Studio Help",JOptionPane.PLAIN_MESSAGE);
    }
    boolean confirm(SourceEditor ed){if(!ed.dirty)return true;int n=JOptionPane.showConfirmDialog(this,"Save changes to "+ed.name()+"?","Editor",JOptionPane.YES_NO_CANCEL_OPTION);
        return n==JOptionPane.NO_OPTION||(n==JOptionPane.YES_OPTION&&save(ed));}
    void error(Exception e){JOptionPane.showMessageDialog(this,e.getMessage(),"Error",JOptionPane.ERROR_MESSAGE);}
    void chooseFolder(){JFileChooser chooser=new JFileChooser(folder.toFile());chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if(chooser.showOpenDialog(this)==JFileChooser.APPROVE_OPTION){folder=chooser.getSelectedFile().toPath();reload();}}
    void reload(){if(!folder.equals(profiles.folder))try{profiles.load(folder);}catch(IOException e){error(e);}DefaultMutableTreeNode root=new DefaultMutableTreeNode(folder);
        populate(root);tree.setModel(new DefaultTreeModel(root));tree.expandRow(0);}
    void populate(DefaultMutableTreeNode node){if(!(node.getUserObject() instanceof Path dir)||!Files.isDirectory(dir))return;
        if(node.getChildCount()>0 && ((DefaultMutableTreeNode)node.getChildAt(0)).getUserObject() instanceof Path)return;
        node.removeAllChildren();try(Stream<Path> entries=Files.list(dir)){
            entries.filter(p->!p.getFileName().toString().startsWith(".")&&!Files.isSymbolicLink(p))
            .sorted(Comparator.comparing((Path p)->!Files.isDirectory(p)).thenComparing(Path::toString)).forEach(p->{
                DefaultMutableTreeNode child=new DefaultMutableTreeNode(p);if(Files.isDirectory(p))child.add(new DefaultMutableTreeNode("…"));node.add(child);});
        }catch(IOException e){state.setText("Folder unavailable: "+dir.getFileName());}}
    void treeOpen(){Object item=tree.getLastSelectedPathComponent();if(item instanceof DefaultMutableTreeNode n&&n.getUserObject() instanceof Path p&&Files.isRegularFile(p))open(p);}
    void showProblems(List<Problem> diagnostics){
        problems.clear();
        diagnostics.forEach(problems::addElement);
        if(editor()!=null)editor().showDiagnostics(diagnostics);
        tools.setTitleAt(1,diagnostics.isEmpty()?"Problems":"Problems · "+diagnostics.size());
    }
    void openProblem(){Problem p=problemList.getSelectedValue();if(p!=null){open(p.file());if(editor()!=null&&p.file().equals(editor().path))editor().jump(p.line(),p.column());}}
    void find(){if(editor()!=null)editor().search.open();}
    void quickOpen(){
        JDialog d=new JDialog(this,"Go to File",true);JTextField query=new JTextField();query.setBorder(pad(12,12));
        query.getAccessibleContext().setAccessibleName("File name");DefaultListModel<Path> model=new DefaultListModel<>();JList<Path> list=new JList<>(model);
        list.setFixedCellHeight(27);List<Path> candidates=new ArrayList<>();Path base=folder;
        Runnable filter=()->{model.clear();String q=query.getText().toLowerCase(Locale.ROOT);candidates.stream().filter(p->p.toString().toLowerCase(Locale.ROOT).contains(q)).limit(100).forEach(model::addElement);list.setSelectedIndex(0);};
        new SwingWorker<List<Path>,Void>(){
            protected List<Path> doInBackground() throws IOException{List<Path> found=new ArrayList<>();
                Files.walkFileTree(base,new SimpleFileVisitor<>(){
                    public FileVisitResult preVisitDirectory(Path p,java.nio.file.attribute.BasicFileAttributes a){return !p.equals(base)&&p.getFileName().toString().startsWith(".")?FileVisitResult.SKIP_SUBTREE:FileVisitResult.CONTINUE;}
                    public FileVisitResult visitFile(Path p,java.nio.file.attribute.BasicFileAttributes a){if(a.isRegularFile())found.add(base.relativize(p));return FileVisitResult.CONTINUE;}
                });found.sort(Path::compareTo);return found;}
            protected void done(){try{candidates.addAll(get());filter.run();}catch(Exception e){error(e);}}
        }.execute();
        query.getDocument().addDocumentListener(new DocumentListener(){public void insertUpdate(DocumentEvent e){filter.run();}public void removeUpdate(DocumentEvent e){filter.run();}public void changedUpdate(DocumentEvent e){}});
        Runnable select=()->{Path p=list.getSelectedValue();if(p!=null){d.dispose();open(base.resolve(p));}};
        bind(query,"DOWN",()->list.setSelectedIndex(Math.min(model.size()-1,list.getSelectedIndex()+1)));
        bind(query,"UP",()->list.setSelectedIndex(Math.max(0,list.getSelectedIndex()-1)));bind(query,"ENTER",select);bind(list,"ENTER",select);
        list.addMouseListener(new MouseAdapter(){public void mouseClicked(MouseEvent e){if(e.getClickCount()==2)select.run();}});
        d.getRootPane().registerKeyboardAction(e->d.dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        d.add(query,BorderLayout.NORTH);d.add(new JScrollPane(list));d.setSize(520,360);d.setLocationRelativeTo(this);d.setVisible(true);
    }
    void send(String s){if(control!=null){control.println(s);control.flush();}}
    void sendInput(String s){send("input "+Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8)));}
    void debugAction(String cmd,String arg){send("debug "+cmd+" "+Base64.getEncoder().encodeToString(arg.getBytes(StandardCharsets.UTF_8)));}
    void launch(boolean dbg){if(session!=null||editor()==null)return;
        for(int i=0;i<files.getTabCount();i++){SourceEditor e=(SourceEditor)files.getComponentAt(i);if(e.path!=null&&e.dirty&&!save(e))return;}
        RunProfiles.Profile profile=profiles.selected();
        SourceEditor active=editor();
        if(profile!=null){Path path=folder.resolve(profile.file()).normalize();open(path);if(editor()==null||!path.equals(editor().path))return;}
        if(!save(editor()))return;
        target=editor();List<String> cmd=new ArrayList<>(List.of("python3","-u",System.getProperty("studio.home")+"/desktop/bridge.py",target.path.toString(),dbg?"debug":"run"));
        files.setSelectedComponent(active);
        for(int i=0;i<files.getTabCount();i++){SourceEditor ed=(SourceEditor)files.getComponentAt(i);
            if(ed.path!=null)ed.breakLines().forEach(n->cmd.add(ed.path+":"+n));}
        try{ProcessBuilder builder=new ProcessBuilder(cmd).redirectErrorStream(true);
            if(profile!=null){builder.environment().put("PASCAL_ARGS",profile.arguments());builder.environment().put("PASCAL_WORKDIR",folder.resolve(profile.directory()).normalize().toString());}
            session=builder.start();}catch(IOException e){error(e);return;}
        Process worker=session;control=new PrintWriter(worker.getOutputStream(),true,StandardCharsets.UTF_8);
        debugging=dbg;paused=false;partial="";exitCode=null;interrupted=false;terminal.reset("");problems.clear();tools.setTitleAt(1,"Problems");inspector.clear();tools.setSelectedIndex(dbg?2:0);
        state.setForeground(GOLD);state.setText("Building · "+target.name());updateControls();
        new Thread(()->{
            try(BufferedReader r=worker.inputReader(StandardCharsets.UTF_8)){String chunk;while((chunk=r.readLine())!=null){
                String record=chunk;SwingUtilities.invokeLater(()->event(record));}}
            catch(IOException ex){SwingUtilities.invokeLater(()->terminal.output(ex.getMessage()+"\n"));}
            SwingUtilities.invokeLater(()->{session=null;control=null;debugging=false;paused=false;inspector.clear();updateControls();
                boolean success=Integer.valueOf(0).equals(exitCode);
                state.setForeground(interrupted?GOLD:success?MINT:PINK);
                state.setText(interrupted?"Stopped":success?"Finished · exit code 0":exitCode==null?"Launch failed":"Failed · exit code "+exitCode);
                if(!success&&!interrupted&&!problems.isEmpty())tools.setSelectedIndex(1);
                liveProblems.schedule();});
        },"pascal-session").start();
    }
    void event(String record){
        int space=record.indexOf(' ');if(space<0){terminal.output(record+"\n");return;}
        String value;try{value=new String(Base64.getDecoder().decode(record.substring(space+1)),StandardCharsets.UTF_8);}
        catch(IllegalArgumentException ex){terminal.output(record+"\n");return;}
        switch(record.substring(0,space)){
            case "scope","watch","variable","frame","paused","running" -> inspector.event(record.substring(0,space),value);
            case "state" -> state.setText(value+" · "+target.name());
            case "output" -> {terminal.output(value);
                String[] rows=(partial+value).split("\n",-1);partial=rows[rows.length-1];
                for(int i=0;i<rows.length-1;i++){String row=rows[i];
                    if(row.matches("Process exited with code -?\\d+"))exitCode=Integer.valueOf(row.substring(row.lastIndexOf(' ')+1));
                    Matcher m=DIAGNOSTIC.matcher(row);
                    if(m.find()){Path file=target.path.getParent().resolve(m.group(1)).normalize();
                        problems.addElement(new Problem(file,Integer.parseInt(m.group(2)),Integer.parseInt(m.group(3)),m.group(4)+": "+m.group(5)));tools.setTitleAt(1,"Problems · "+problems.size());}

                }}
        }
    }
    public static void main(String[] args)throws Exception{
        System.setProperty("apple.awt.application.appearance","NSAppearanceNameDarkAqua");System.setProperty("apple.laf.useScreenMenuBar","true");System.setProperty("apple.awt.application.name","Pascal Studio");
        Locale.setDefault(Locale.Category.DISPLAY,Locale.ENGLISH);install();Path source=Path.of(args.length>0?args[0]:System.getProperty("studio.home")+"/examples/hello.pas").toAbsolutePath().normalize();
        SwingUtilities.invokeLater(()->new PascalStudio(source).setVisible(true));
    }
}
