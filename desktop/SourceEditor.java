import java.awt.*;
import java.awt.event.*;
import java.awt.geom.Rectangle2D;
import java.nio.file.Path;
import java.util.*;
import java.util.List;
import java.util.regex.*;
import javax.swing.*;
import javax.swing.event.*;
import javax.swing.text.*;
import javax.swing.undo.*;

final class SourceEditor extends JPanel {
    static final String WORDS="program unit interface implementation uses const type var function procedure begin end if then else for to downto do while repeat until case of record array class result and or not div mod exit try finally integer string boolean writeln readln constructor destructor";
    static final Pattern TOKENS=Pattern.compile("(?is)(//[^\\n]*|\\{.*?(?:}|$)|\\(\\*.*?(?:\\*\\)|$))|('(?:''|[^'\\n])*'?)|\\b("+WORDS.replace(" ","|")+")\\b|\\b(\\d+)\\b");
    static final Pattern DECL=Pattern.compile("(?im)^\\h*(?:function|procedure|program|unit|constructor|destructor)\\h+([\\w.]+)");
    Path path;
    final JTextPane text=new JTextPane(){
        public boolean getScrollableTracksViewportWidth(){
            return getUI().getPreferredSize(this).width <= getParent().getWidth();
        }
    };
    final StyledDocument doc=text.getStyledDocument();
    final List<Position> breaks=new ArrayList<>();
    final Map<String,Integer> symbols=new LinkedHashMap<>();
    final UndoManager undo=new UndoManager();
    final JComponent gutter;
    boolean dirty, styling;
    Object execution;
    static AttributeSet ink(Color color){
        SimpleAttributeSet set=new SimpleAttributeSet(); StyleConstants.setForeground(set,color);return set;
    }
    SourceEditor(Path file,String content,Runnable update){
        super(new BorderLayout());path=file;
        text.setMargin(new Insets(14,9,24,16));text.setFont(StudioTheme.mono(14));
        text.setBackground(StudioTheme.BG);text.setForeground(StudioTheme.INK);text.setCaretColor(StudioTheme.MINT);
        text.setSelectionColor(StudioTheme.c(0x39516a));text.setSelectedTextColor(Color.WHITE);
        text.setText(content);text.setCaretPosition(0);
        JScrollPane scroll=new JScrollPane(text);
        gutter=new JComponent(){
            public Dimension getPreferredSize(){return new Dimension(59,text.getPreferredSize().height);}
            protected void paintComponent(Graphics g){
                Rectangle clip=g.getClipBounds();g.setColor(StudioTheme.BG);g.fillRect(clip.x,clip.y,clip.width,clip.height);
                g.setFont(StudioTheme.mono(11));Element lines=doc.getDefaultRootElement();
                int first=lines.getElementIndex(text.viewToModel2D(new Point(0,clip.y)));
                Set<Integer> stops=breakLines();
                for(int i=first;i<lines.getElementCount();i++){
                    try{
                        Rectangle2D box=text.modelToView2D(lines.getElement(i).getStartOffset());
                        if(box==null || box.getY()>clip.getMaxY())break;
                        int y=(int)box.getCenterY();
                        g.setColor(i==line()-1?StudioTheme.MINT:StudioTheme.DIM);
                        String number=""+(i+1);g.drawString(number,48-g.getFontMetrics().stringWidth(number),y+4);
                        if(stops.contains(i+1)){g.setColor(StudioTheme.PINK);g.fillOval(7,y-4,9,9);}
                    }catch(BadLocationException ex){break;}
                }
            }
        };
        gutter.setToolTipText("Поставить или снять точку останова");
        gutter.addMouseListener(new MouseAdapter(){public void mousePressed(MouseEvent e){
            int offset=text.viewToModel2D(new Point(0,e.getY()));
            int n=doc.getDefaultRootElement().getElementIndex(offset);
            if(!breaks.removeIf(p->doc.getDefaultRootElement().getElementIndex(p.getOffset())==n)){
                try{breaks.add(doc.createPosition(doc.getDefaultRootElement().getElement(n).getStartOffset()));}
                catch(BadLocationException ignored){}
            }
            gutter.repaint();
        }});
        scroll.setRowHeaderView(gutter);add(scroll);
        javax.swing.Timer timer=new javax.swing.Timer(100,e->{highlight();gutter.revalidate();gutter.repaint();update.run();});
        timer.setRepeats(false);
        doc.addUndoableEditListener(e->{if(!styling)undo.addEdit(e.getEdit());});
        doc.addDocumentListener(new DocumentListener(){
            public void insertUpdate(DocumentEvent e){changed();}public void removeUpdate(DocumentEvent e){changed();}
            public void changedUpdate(DocumentEvent e){} void changed(){dirty=true;timer.restart();}
        });
        text.addCaretListener(e->{gutter.repaint();update.run();});
        key("meta Z",()->{if(undo.canUndo())undo.undo();});key("meta shift Z",()->{if(undo.canRedo())undo.redo();});
        key("TAB",()->text.replaceSelection("  "));
        key("ENTER",()->{
            String prefix=source().substring(0,text.getSelectionStart());String line=prefix.substring(prefix.lastIndexOf('\n')+1);
            Matcher m=Pattern.compile("^\\h*").matcher(line);m.find();
            text.replaceSelection("\n"+m.group()+(line.matches("(?i).*\\b(begin|then|do|repeat|of)\\s*$")?"  ":""));
        });
        key("ctrl SPACE",this::complete);highlight();
    }
    void key(String key,Runnable fn){
        text.getInputMap().put(KeyStroke.getKeyStroke(key),key);
        text.getActionMap().put(key,new AbstractAction(){public void actionPerformed(ActionEvent e){fn.run();}});
    }
    String source(){try{return doc.getText(0,doc.getLength());}catch(BadLocationException e){throw new AssertionError(e);}}
    int line(){return doc.getDefaultRootElement().getElementIndex(text.getCaretPosition())+1;}
    String name(){return path==null?"Без имени.pas":path.getFileName().toString();}
    Set<Integer> breakLines(){Set<Integer> set=new TreeSet<>();for(Position p:breaks)set.add(doc.getDefaultRootElement().getElementIndex(p.getOffset())+1);return set;}
    void highlight(){
        styling=true;
        try{
            String s=source();StringBuilder clean=new StringBuilder(s);
            doc.setCharacterAttributes(0,s.length(),ink(StudioTheme.INK),true);
            Matcher m=TOKENS.matcher(s);
            while(m.find()){
                Color c=m.group(1)!=null?StudioTheme.c(0x90a1ac):m.group(2)!=null?StudioTheme.MINT:m.group(3)!=null?StudioTheme.c(0xc5b5f7):StudioTheme.GOLD;
                doc.setCharacterAttributes(m.start(),m.end()-m.start(),ink(c),true);
                if(m.group(1)!=null||m.group(2)!=null)for(int i=m.start();i<m.end();i++)if(clean.charAt(i)!='\n')clean.setCharAt(i,' ');
            }
            symbols.clear();m=DECL.matcher(clean);while(m.find())symbols.put(m.group(1),m.start(1));
        }finally{styling=false;}
    }
    void jump(int line,int column){
        Element root=doc.getDefaultRootElement(),row=root.getElement(Math.max(0,Math.min(root.getElementCount()-1,line-1)));
        text.setCaretPosition(Math.min(row.getStartOffset()+Math.max(0,column-1),Math.min(doc.getLength(),row.getEndOffset()-1)));
        text.requestFocusInWindow();
    }
    void clearExecution(){if(execution!=null)text.getHighlighter().removeHighlight(execution);execution=null;}
    void stopped(int line){
        clearExecution();jump(line,1);Element row=doc.getDefaultRootElement().getElement(line()-1);
        try{execution=text.getHighlighter().addHighlight(row.getStartOffset(),Math.min(doc.getLength(),row.getEndOffset()),
                new DefaultHighlighter.DefaultHighlightPainter(StudioTheme.c(0x30574e)));}catch(BadLocationException ignored){}
    }
    void complete(){
        String s=source();int end=text.getCaretPosition();Matcher prefix=Pattern.compile("\\w+$").matcher(s.substring(0,end));
        if(!prefix.find())return;String word=prefix.group();int start=prefix.start();
        Set<String> options=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Matcher tokens=Pattern.compile("[\\p{L}_][\\w]*").matcher(s+" "+WORDS);while(tokens.find()){
            String w=tokens.group();if(w.length()>word.length()&&w.regionMatches(true,0,word,0,word.length()))options.add(w);
        }
        JPopupMenu menu=new JPopupMenu();options.stream().limit(20).forEach(w->{JMenuItem item=menu.add(w);
            item.addActionListener(e->{text.select(start,end);text.replaceSelection(w);});});
        try{Rectangle r=text.modelToView2D(end).getBounds();if(menu.getComponentCount()>0)menu.show(text,r.x,r.y+r.height);}
        catch(BadLocationException ignored){}
    }
}
