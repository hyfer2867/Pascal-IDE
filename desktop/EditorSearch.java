import java.awt.*;
import java.util.ArrayList;
import java.util.regex.*;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.*;

final class EditorSearch extends JPanel {
    final JTextField query=field("Find", "search");
    final JTextField replacement=field("Replace with", "replace");
    final JPanel replaceRow=new JPanel(new BorderLayout(8,0));
    final JLabel count=new JLabel();
    private final SourceEditor editor;
    private final JToggleButton exact,whole,regex;
    private final ArrayList<Hit> hits=new ArrayList<>();
    private final ArrayList<Object> marks=new ArrayList<>();
    private int current=-1;
    private boolean pending;
    private record Hit(int start,int end){}
    private final Highlighter.HighlightPainter highlight=
        new DefaultHighlighter.DefaultHighlightPainter(StudioTheme.c(0x65532d));

    EditorSearch(SourceEditor editor){
        super(new BorderLayout(8,5));
        this.editor=editor;
        setBackground(StudioTheme.PANEL);
        setBorder(BorderFactory.createEmptyBorder(7,10,7,8));
        JPanel findRow=new JPanel(new BorderLayout(8,0));
        findRow.setOpaque(false);findRow.add(query);add(findRow,BorderLayout.NORTH);
        JToggleButton toggle=new JToggleButton(StudioTheme.icon("replace",StudioTheme.DIM));
        style(toggle,false);
        toggle.getAccessibleContext().setAccessibleName("Show replacement");
        replaceRow.addPropertyChangeListener("ancestor",e->toggle.setSelected(replaceRow.isVisible()));
        replaceRow.addComponentListener(new java.awt.event.ComponentAdapter(){
            public void componentShown(java.awt.event.ComponentEvent e){toggle.setSelected(true);}
            public void componentHidden(java.awt.event.ComponentEvent e){toggle.setSelected(false);}
        });
        toggle.setToolTipText("Show or hide replacement");
        toggle.addActionListener(e->{replaceRow.setVisible(!replaceRow.isVisible());revalidate();});
        findRow.add(toggle,BorderLayout.WEST);
        replaceRow.setBorder(BorderFactory.createEmptyBorder(0,38,0,0));replaceRow.setOpaque(false);replaceRow.add(replacement);
        replacement.getAccessibleContext().setAccessibleName("Replace with");
        JPanel edits=new JPanel(new FlowLayout(FlowLayout.RIGHT,3,0));edits.setOpaque(false);
        button(edits,"Replace","Replace current match",()->replace(false));
        button(edits,"Replace All","Replace all matches in this file",()->replace(true));
        replaceRow.add(edits,BorderLayout.EAST);add(replaceRow,BorderLayout.SOUTH);
        replaceRow.setVisible(false);
        replacement.addActionListener(e->replace(false));
        replacement.registerKeyboardAction(e->close(),KeyStroke.getKeyStroke("ESCAPE"),WHEN_FOCUSED);
        query.getAccessibleContext().setAccessibleName("Find in file");
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,3,0));
        actions.setOpaque(false);findRow.add(actions,BorderLayout.EAST);actions.add(count);count.setFont(StudioTheme.ui(11,false));count.setForeground(StudioTheme.DIM);
        exact=option(actions,"Aa","Match case");
        whole=option(actions,"W","Whole words");
        regex=option(actions,".*","Regular expression");
        button(actions,"↑","Previous match",()->step(-1));
        button(actions,"↓","Next match",()->step(1));
        button(actions,"×","Close search",this::close);
        query.getDocument().addDocumentListener(listener(()->scan(true)));
        editor.doc.addDocumentListener(listener(()->{
            if(isVisible()&&!pending){
                pending=true;
                SwingUtilities.invokeLater(()->{pending=false;if(isVisible())scan(false);});
            }
        }));
        bind("ENTER",()->step(1));bind("shift ENTER",()->step(-1));
        bind("meta G",()->step(1));bind("meta shift G",()->step(-1));bind("ESCAPE",this::close);
        for(String key:new String[]{"meta G","meta shift G","ESCAPE"}){
            var stroke=KeyStroke.getKeyStroke(key);
            var prior=editor.text.getActionForKeyStroke(stroke);
            editor.key(key,()->{
                if(isVisible()){if(key.equals("ESCAPE"))close();else step(key.contains("shift")?-1:1);}
                else if(prior!=null)prior.actionPerformed(new java.awt.event.ActionEvent(editor.text,0,key));
            });
        }
        setVisible(false);
    }
    static JTextField field(String hint,String glyph){
        JTextField f=new JTextField(){
            @Override protected void paintComponent(Graphics g){
                StudioTheme.fillRounded(g,hasFocus()?StudioTheme.MINT:StudioTheme.LINE,0,0,getWidth(),getHeight(),12);
                StudioTheme.fillRounded(g,StudioTheme.BG,1,1,getWidth()-2,getHeight()-2,11);
                super.paintComponent(g);
                StudioTheme.icon(glyph,StudioTheme.DIM).paintIcon(this,g,9,(getHeight()-18)/2);
                if(getText().isEmpty()){
                    g.setColor(StudioTheme.DIM);g.setFont(getFont());
                    g.drawString(hint,34,getBaseline(getWidth(),getHeight()));
                }
            }
        };
        f.setOpaque(false);f.setForeground(StudioTheme.INK);f.setCaretColor(StudioTheme.MINT);
        f.setBorder(BorderFactory.createEmptyBorder(5,34,5,8));f.setFont(StudioTheme.ui(13,false));
        return f;
    }
    static void style(AbstractButton b,boolean primary){
        b.setUI(new javax.swing.plaf.basic.BasicButtonUI(){
            @Override public void paint(Graphics g,JComponent c){
                ButtonModel m=b.getModel();
                Color bg=primary||m.isSelected()?StudioTheme.c(0x36554f):StudioTheme.PANEL;
                if(m.isRollover()||m.isPressed())bg=bg.brighter();
                int w=c.getWidth(),h=c.getHeight();
                StudioTheme.fillRounded(g,b.hasFocus()?StudioTheme.MINT:bg,0,0,w,h,10);
                StudioTheme.fillRounded(g,bg,1,1,w-2,h-2,9);
                super.paint(g,c);
            }
        });
        b.setOpaque(false);b.setContentAreaFilled(false);b.setRolloverEnabled(true);
        b.setBorder(BorderFactory.createEmptyBorder(2,7,2,7));b.setFont(StudioTheme.ui(12,true));
        b.setForeground(primary?StudioTheme.MINT:StudioTheme.INK);
        int width=Math.max(30,b.getPreferredSize().width);
        b.setPreferredSize(new Dimension(width,28));
    }
    private static DocumentListener listener(Runnable update){
        return new DocumentListener(){
            public void changedUpdate(DocumentEvent e){}
            public void insertUpdate(DocumentEvent e){update.run();}
            public void removeUpdate(DocumentEvent e){update.run();}
        };
    }
    private void bind(String key,Runnable action){
        query.registerKeyboardAction(e->action.run(),KeyStroke.getKeyStroke(key),WHEN_FOCUSED);
    }
    private JToggleButton option(JPanel panel,String label,String tip){
        JToggleButton b=new JToggleButton(label);style(b,false);b.setToolTipText(tip);b.getAccessibleContext().setAccessibleName(tip);
        b.addActionListener(e->scan(true));panel.add(b);return b;
    }
    private void button(JPanel panel,String label,String tip,Runnable action){
        JButton b=new JButton(label);
        String glyph=switch(label){case "↑"->"find-up";case "↓"->"find-down";case "×"->"dismiss";default->"";};
        if(!glyph.isEmpty()){b.setText(null);b.setIcon(StudioTheme.icon(glyph,StudioTheme.INK));}
        style(b,label.equals("Replace All"));b.setToolTipText(tip);b.getAccessibleContext().setAccessibleName(tip);
        b.addActionListener(e->action.run());panel.add(b);
    }
    void open(){open(false);}
    void open(boolean withReplacement){
        replaceRow.setVisible(withReplacement);
        String selected=editor.text.getSelectedText();
        setVisible(true);
        if(selected!=null)query.setText(selected);
        scan(true);query.requestFocusInWindow();query.selectAll();
    }
    private void clear(){
        marks.forEach(editor.text.getHighlighter()::removeHighlight);marks.clear();hits.clear();current=-1;
    }
    private void close(){clear();setVisible(false);editor.text.requestFocusInWindow();}
    private void scan(boolean navigate){
        clear();String q=query.getText();
        if(q.isEmpty()){count.setText("");return;}
        try{
            var match=pattern(q).matcher(editor.source());
            while(match.find()){
                if(current<0&&match.start()>=editor.text.getSelectionStart())current=hits.size();
                hits.add(new Hit(match.start(),match.end()));
                marks.add(editor.text.getHighlighter().addHighlight(match.start(),match.end(),highlight));
            }
        }catch(PatternSyntaxException ex){count.setText("Invalid pattern");return;}
        catch(BadLocationException ex){throw new IllegalStateException(ex);}
        if(hits.isEmpty()){count.setText("No matches");return;}
        if(current<0)current=0;
        showHit(navigate);
    }
    private Pattern pattern(String q){
        String pattern=regex.isSelected()?q:Pattern.quote(q);
        if(whole.isSelected())pattern="(?<![\\p{L}\\p{N}_])(?:"+pattern+")(?![\\p{L}\\p{N}_])";
        return Pattern.compile(pattern,Pattern.MULTILINE|(exact.isSelected()?0:Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE));
    }
    void replace(boolean all){
        if(query.getText().isEmpty()||current<0)return;
        record Edit(int start,int end,String value){}
        var edits=new ArrayList<Edit>();
        String source=editor.source();
        String value=replacement.getText();
        int anchor=hits.get(current).start();
        try{
            Matcher m=pattern(query.getText()).matcher(source);
            int previous=0;
            while(m.find()){
                if(!all&&m.start()!=anchor)continue;
                StringBuilder expanded=new StringBuilder();
                m.appendReplacement(expanded,regex.isSelected()?value:Matcher.quoteReplacement(value));
                edits.add(new Edit(m.start(),m.end(),expanded.substring(m.start()-previous)));
                previous=m.end();
                if(!all)break;
            }
        }catch(IllegalArgumentException|IndexOutOfBoundsException error){
            count.setText("Invalid replacement");return;
        }
        if(edits.isEmpty())return;
        editor.searchEdit=new javax.swing.undo.CompoundEdit();
        try{
            for(int i=edits.size()-1;i>=0;i--){
                Edit edit=edits.get(i);
                ((AbstractDocument)editor.doc).replace(edit.start(),edit.end()-edit.start(),edit.value(),null);
            }
        }catch(BadLocationException error){throw new IllegalStateException(error);}
        finally{
            editor.searchEdit.end();editor.undo.addEdit(editor.searchEdit);editor.searchEdit=null;
        }
        if(!all){
            Edit edit=edits.get(0);
            editor.text.setCaretPosition(Math.min(editor.doc.getLength(),edit.start()+edit.value().length()+(edit.end()==edit.start()?1:0)));
        }
        scan(!all);
    }
    private void step(int direction){
        if(hits.isEmpty())return;
        current=Math.floorMod(current+direction,hits.size());showHit(true);
    }
    private void showHit(boolean navigate){
        Hit hit=hits.get(current);count.setText((current+1)+" / "+hits.size());
        if(navigate){
            editor.text.select(hit.start(),hit.end());
            editor.text.getCaret().setSelectionVisible(true);
            editor.centerOnOffset(hit.start());
        }
    }
}
