import java.awt.*;
import java.awt.event.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.Element;

final class FileStructure extends JPanel {
    private final Supplier<SourceEditor> editor;
    private final JButton heading=new JButton("File Structure");
    private final JPanel body=new JPanel(new BorderLayout(0,5));
    private final JTextField search=EditorSearch.field("Find symbol","search");
    private final JToggleButton sort=new JToggleButton("A–Z");
    private final JToggleButton fields=new JToggleButton();
    private final JList<Entry> list=new JList<>();
    private final JScrollPane scroll=new JScrollPane(list);
    private final JLabel empty=StudioTheme.label("No declarations",StudioTheme.DIM,12);
    private List<Entry> entries=List.of();
    private SourceEditor active;
    private String indexed;
    private record Entry(String name,String kind,int offset,int line,String detail){}

    FileStructure(Supplier<SourceEditor> editor){
        super(new BorderLayout(0,6));
        this.editor=editor;
        setOpaque(false);
        setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,StudioTheme.LINE),StudioTheme.pad(7,9)));
        JPanel bar=StudioTheme.panel(new BorderLayout(),StudioTheme.PANEL);
        heading.setHorizontalAlignment(SwingConstants.LEFT);
        heading.setIcon(StudioTheme.icon("chevron",StudioTheme.MINT));
        heading.setFont(StudioTheme.ui(12,true));
        heading.setForeground(StudioTheme.INK);
        heading.setBorder(StudioTheme.pad(4,0));
        heading.setContentAreaFilled(false);
        heading.setToolTipText("File Structure · ⇧⌘J");
        heading.addActionListener(e->expand(!body.isVisible()));
        bar.add(heading);
        JPanel actions=StudioTheme.panel(new FlowLayout(FlowLayout.RIGHT,2,0),StudioTheme.PANEL);
        fields.setIcon(StudioTheme.icon("field-list",StudioTheme.DIM));
        fields.setSelectedIcon(StudioTheme.icon("field-list",StudioTheme.MINT));
        option(actions,fields,"Show record fields");
        option(actions,sort,"Sort alphabetically");
        bar.add(actions,BorderLayout.EAST);add(bar,BorderLayout.NORTH);
        body.setOpaque(false);body.add(search,BorderLayout.NORTH);
        search.getAccessibleContext().setAccessibleName("Find symbol in current file");
        search.getDocument().addDocumentListener(new DocumentListener(){
            public void changedUpdate(DocumentEvent e){}
            public void insertUpdate(DocumentEvent e){filter();}
            public void removeUpdate(DocumentEvent e){filter();}
        });
        list.setBackground(StudioTheme.PANEL);list.setFixedCellHeight(27);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.getAccessibleContext().setAccessibleName("Declarations in current file");
        list.setCellRenderer((rows,item,index,selected,focus)->render(item,selected));
        list.addMouseListener(new MouseAdapter(){
            public void mouseClicked(MouseEvent e){
                int index=list.locationToIndex(e.getPoint());
                if(index>=0&&SwingUtilities.isLeftMouseButton(e)&&list.getCellBounds(index,index).contains(e.getPoint()))jump();
            }
        });
        PascalStudio.bind(search,"DOWN",()->move(1));
        PascalStudio.bind(search,"UP",()->move(-1));
        for(JComponent component:List.of(search,list)){
            PascalStudio.bind(component,"ENTER",this::jump);
            PascalStudio.bind(component,"ESCAPE",()->{
                search.setText("");
                if(active!=null)active.text.requestFocusInWindow();
            });
        }
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getViewport().setBackground(StudioTheme.PANEL);
        empty.setHorizontalAlignment(SwingConstants.CENTER);
        body.add(scroll);add(body);filter();
    }

    private void option(JPanel actions,JToggleButton button,String tip){
        button.setToolTipText(tip);button.getAccessibleContext().setAccessibleName(tip);
        EditorSearch.style(button,false);
        button.addActionListener(e->filter());actions.add(button);
    }

    private JPanel render(Entry item,boolean selected){
        JPanel row=StudioTheme.roundedPanel(new BorderLayout(5,0),selected?StudioTheme.c(0x30494d):StudioTheme.PANEL);
        row.setBorder(StudioTheme.pad(1,5));
        String icon=switch(item.kind()){
            case "function" -> "function-mark";
            case "procedure","constructor","destructor" -> "procedure-mark";
            case "type","field" -> "field-list";
            default -> "file";
        };
        Color accent=switch(item.kind()){
            case "function" -> StudioTheme.c(0x80baff);
            case "procedure" -> StudioTheme.c(0xc5aff4);
            case "field" -> StudioTheme.GOLD;
            default -> StudioTheme.MINT;
        };
        JLabel title=StudioTheme.label(item.name(),StudioTheme.INK,12);
        title.setIcon(StudioTheme.icon(icon,accent));title.setIconTextGap(6);
        row.add(title);row.add(StudioTheme.label(String.valueOf(item.line()),selected?StudioTheme.MINT:StudioTheme.DIM,11),BorderLayout.EAST);
        row.setToolTipText(item.detail());return row;
    }

    private void expand(boolean open){
        body.setVisible(open);
        heading.setIcon(StudioTheme.icon(open?"chevron":"expand-right",StudioTheme.MINT));
        revalidate();
    }
    void focusSearch(){
        expand(true);search.requestFocusInWindow();search.selectAll();
    }
    private void move(int delta){
        int size=list.getModel().getSize();
        if(size==0)return;
        list.setSelectedIndex(Math.floorMod(list.getSelectedIndex()+delta,size));
        list.ensureIndexIsVisible(list.getSelectedIndex());
    }
    private void jump(){
        Entry item=list.getSelectedValue();
        if(active==null||item==null||item.offset()>active.doc.getLength())return;
        active.text.setCaretPosition(item.offset());
        active.text.requestFocusInWindow();active.centerOnOffset(item.offset());
    }
    private void filter(){
        String needle=search.getText().strip().toLowerCase(Locale.ROOT);
        var visible=entries.stream().filter(e->fields.isSelected()||!e.kind().equals("field"))
            .filter(e->e.name().toLowerCase(Locale.ROOT).contains(needle));
        if(sort.isSelected())visible=visible.sorted(Comparator.comparing(Entry::name,String.CASE_INSENSITIVE_ORDER));
        Entry[] result=visible.toArray(Entry[]::new);
        list.setListData(result);
        empty.setText(needle.isEmpty()?"No declarations":"No matching symbols");
        scroll.setViewportView(result.length==0?empty:list);
        scroll.setPreferredSize(new Dimension(80,27*Math.max(1,Math.min(result.length,6))));
        if(result.length>0){list.setSelectedIndex(0);list.ensureIndexIsVisible(0);}
        revalidate();
    }
    void refresh(){
        SourceEditor ed=editor.get();
        String clean=ed==null?null:ed.structureSource();
        if(active!=ed||indexed!=clean){
            boolean switched=active!=ed;
            active=ed;indexed=clean;
            entries=ed==null?List.of():collect(ed,clean);
            if(switched)search.setText("");
            filter();
        }
        if(ed==null||!search.getText().isBlank()||list.hasFocus()||search.hasFocus())return;
        int caret=ed.text.getCaretPosition(),best=-1,selected=-1;
        var model=list.getModel();
        for(int i=0;i<model.getSize();i++){
            int at=model.getElementAt(i).offset();
            if(at<=caret&&at>best){best=at;selected=i;}
        }
        if(selected>=0&&selected!=list.getSelectedIndex()){list.setSelectedIndex(selected);list.ensureIndexIsVisible(selected);}
    }
    private List<Entry> collect(SourceEditor ed,String clean){
        var result=new ArrayList<Entry>();
        Element root=ed.doc.getDefaultRootElement();
        var declarations=SourceEditor.DECL.matcher(clean);
        while(declarations.find()){
            int at=declarations.start(1),line=root.getElementIndex(at);
            String kind=clean.substring(declarations.start(),at).strip().toLowerCase(Locale.ROOT);
            int end=clean.indexOf('\n',at);
            result.add(new Entry(declarations.group(1),kind,at,line+1,clean.substring(declarations.start(),end<0?clean.length():end).strip()));
        }
        for(var symbol:ed.insight.symbols){
            boolean field=symbol.kind().equals("Field");
            if(!field&&!symbol.kind().equals("Type"))continue;
            int at=symbol.offset();
            if(!field&&result.stream().anyMatch(e->e.offset()==symbol.offset()))continue;
            if(field)at=clean.indexOf(symbol.name(),at);
            if(at<0)continue;
            String name=field?symbol.owner()+"."+symbol.name():symbol.name();
            result.add(new Entry(name,field?"field":"type",at,root.getElementIndex(at)+1,symbol.signature()));
        }
        result.sort(Comparator.comparingInt(Entry::offset));return result;
    }
}
