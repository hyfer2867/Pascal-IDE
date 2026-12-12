import javax.swing.*;
import javax.swing.tree.*;
import javax.swing.event.*;
import java.awt.*;
import java.awt.event.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class DebugPane extends JPanel {
    record Frame(int id,String name,String path,int line){public String toString(){return name+(line>0?"  ·  "+line:"");}}
    record Value(String name,String type,String value,int reference){public String toString(){return name+"  =  "+value+(type.isEmpty()?"":"    "+type);}}
    final PascalStudio studio;
    final DefaultListModel<Frame> frames=new DefaultListModel<>();
    final JList<Frame> stack=new JList<>(frames);
    final DefaultMutableTreeNode root=new DefaultMutableTreeNode("Variables");
    final DefaultTreeModel treeModel=new DefaultTreeModel(root);
    final JTree tree=new JTree(treeModel);
    final Map<String,DefaultMutableTreeNode> parents=new HashMap<>();
    final Map<String,String> values=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    final Map<String,String> watches=new LinkedHashMap<>();
    final DefaultListModel<String> watchModel=new DefaultListModel<>();
    final JList<String> watchList=new JList<>(watchModel);
    final Map<String,JButton> buttons=new LinkedHashMap<>();
    boolean selecting;
    SourceEditor marked;
    DebugPane(PascalStudio owner){
        super(new BorderLayout());studio=owner;
        JPanel actions=StudioTheme.panel(new FlowLayout(FlowLayout.LEFT,5,3),StudioTheme.PANEL);
        for(String[] pair:new String[][]{{"Resume","continue","run"},{"Pause","pause","pause"},{"Step Over","next","step-over"},{"Step Into","stepIn","step-into"},{"Step Out","stepOut","step-out"}}){
            JButton b=StudioTheme.button("",pair[2],pair[0],false,()->studio.debugAction(pair[1],""));actions.add(b);buttons.put(pair[1],b);}
        add(actions,BorderLayout.NORTH);
        tree.setRootVisible(false);tree.setShowsRootHandles(true);
        tree.addTreeWillExpandListener(new TreeWillExpandListener(){
            public void treeWillCollapse(TreeExpansionEvent e){}
            public void treeWillExpand(TreeExpansionEvent e){DefaultMutableTreeNode n=(DefaultMutableTreeNode)e.getPath().getLastPathComponent();
                if(n.getUserObject() instanceof Value v && n.getChildCount()==1&&"…".equals(((DefaultMutableTreeNode)n.getFirstChild()).getUserObject())){
                    n.removeAllChildren();parents.put(""+v.reference(),n);studio.debugAction("children",""+v.reference());}}
        });
        stack.addListSelectionListener(e->{Frame f=stack.getSelectedValue();if(!e.getValueIsAdjusting()&&!selecting&&f!=null&&studio.paused){
            locate(f);studio.debugAction("frame",""+f.id());}});
        JPanel panes=new JPanel(new GridLayout(1,3,1,0));panes.setBackground(StudioTheme.LINE);
        panes.add(column("Call Stack",stack));panes.add(column("Variables",tree));
        JPanel watchColumn=column("Watches",watchList);
        JTextField entry=new JTextField();entry.setToolTipText("Enter an expression and press Return");
        entry.getAccessibleContext().setAccessibleName("Watch expression");
        entry.addActionListener(e->{String expr=entry.getText().trim();if(!expr.isEmpty()){
            watches.put(expr,"—");entry.setText("");renderWatches();if(studio.paused)studio.debugAction("watch",expr);}});
        JPanel field=StudioTheme.panel(new BorderLayout(6,0),StudioTheme.PANEL);JButton addWatch=StudioTheme.button("","plus","Add Watch",false,entry::postActionEvent);
        field.add(addWatch,BorderLayout.WEST);field.add(entry);watchColumn.add(field,BorderLayout.SOUTH);
        PascalStudio.bind(watchList,"BACK_SPACE",()->{int i=watchList.getSelectedIndex();if(i>=0){watches.remove(new ArrayList<>(watches.keySet()).get(i));renderWatches();}});
        panes.add(watchColumn);add(panes);controls(false,false);
    }
    JPanel column(String title,JComponent body){JPanel p=StudioTheme.panel(new BorderLayout(),StudioTheme.PANEL);
        JLabel header=StudioTheme.label(title,StudioTheme.DIM,12);header.setBorder(StudioTheme.pad(5,9));p.add(header,BorderLayout.NORTH);p.add(new JScrollPane(body));return p;}
    void controls(boolean active,boolean paused){buttons.forEach((name,b)->b.setEnabled(active&&(name.equals("pause")?!paused:paused)));}
    void clearVariables(){root.removeAllChildren();parents.clear();values.clear();treeModel.reload();watches.replaceAll((k,v)->"—");renderWatches();}
    void clear(){if(marked!=null){marked.clearExecution();marked=null;}frames.clear();clearVariables();}
    void renderWatches(){watchModel.clear();watches.forEach((k,v)->watchModel.addElement(k+"  =  "+values.getOrDefault(k,v)));}
    void locate(Frame f){if(marked!=null){marked.clearExecution();marked=null;}
        if(!f.path().isEmpty()&&f.line()>0){Path p=Path.of(f.path());if(Files.isRegularFile(p)&&PascalStudio.pascal(p)){studio.open(p);marked=studio.editor();marked.stopped(f.line());}}}
    void event(String kind,String payload){
        String[] f=payload.split(" ",-1);for(int i=0;i<f.length;i++)f[i]=new String(Base64.getDecoder().decode(f[i]),StandardCharsets.UTF_8);
        switch(kind){
            case "running" -> {studio.paused=false;clear();studio.state.setText("Debugging");}
            case "paused" -> {clear();studio.paused=true;studio.state.setText("Paused · "+f[0]);studio.tools.setSelectedIndex(2);}
            case "frame" -> {Frame frame=new Frame(Integer.parseInt(f[0]),f[1],f[2],Integer.parseInt(f[3]));frames.addElement(frame);
                if(frames.size()==1){selecting=true;stack.setSelectedIndex(0);selecting=false;locate(frame);}}
            case "scope" -> {clearVariables();if(marked!=null)marked.clearRuntimeValues();watches.keySet().forEach(k->studio.debugAction("watch",k));}
            case "watch" -> {if(watches.containsKey(f[0])){watches.put(f[0],f[1]);renderWatches();}}
            case "variable" -> {DefaultMutableTreeNode parent=f[0].equals("root")?root:parents.get(f[0]);if(parent==null)return;
                Value v=new Value(f[1],f[2],f[3],Integer.parseInt(f[4]));DefaultMutableTreeNode node=new DefaultMutableTreeNode(v);
                if(v.reference()>0)node.add(new DefaultMutableTreeNode("…"));treeModel.insertNodeInto(node,parent,parent.getChildCount());
                if(parent==root){tree.expandPath(new TreePath(root));values.put(v.name(),v.value());if(marked!=null)marked.setRuntimeValue(v.name(),v.value());renderWatches();}}
        }
        studio.updateControls();
    }
}
