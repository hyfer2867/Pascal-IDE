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
    final PascalInsight insight=new PascalInsight();
    private static final Pattern IDENTIFIER=Pattern.compile("[A-Za-z_][A-Za-z_0-9]*");
    private Position executionPosition;
    private String codeWithoutComments="";
    String structureSource(){return codeWithoutComments;}
    private Map<String,Integer> recentVariableUses=Map.of();
    private final Map<String,String> runtime=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
    final JPopupMenu suggestions=new JPopupMenu();
    final JList<String> choices=new JList<>();
    int replacementStart;
    String completionOwner="";
    Path path;
    final JTextPane text=new JTextPane(){
        @Override protected void paintComponent(Graphics graphics){
            super.paintComponent(graphics);
            int guideX=getInsets().left-3;
            graphics.setColor(StudioTheme.LINE);
            graphics.drawLine(guideX,0,guideX,getHeight()-1);
            if(PascalStudio.pascal(path))paintIndentGuides(graphics);
            paintRuntimeValues(graphics);
        }
        @Override public JToolTip createToolTip(){return new DocumentationTip(this);}
        public String getToolTipText(MouseEvent e){return helpAt(viewToModel2D(e.getPoint()));}
        public boolean getScrollableTracksViewportWidth(){
            return getUI().getPreferredSize(this).width <= getParent().getWidth();
        }
    };
    final EditorSearch search;
    final StyledDocument doc=text.getStyledDocument();
    final List<Position> breaks=new ArrayList<>();
    final Map<String,Integer> symbols=new LinkedHashMap<>();
    final UndoManager undo=new UndoManager();
    final JComponent gutter;
    CompoundEdit searchEdit;
    boolean dirty, styling;
    Object execution;
    private final List<Object> diagnosticMarks=new ArrayList<>();

    private static final class Underline extends DefaultHighlighter.DefaultHighlightPainter {
        final String message;
        Underline(Color color,String message){super(color);this.message=message;}

        @Override public Shape paintLayer(Graphics graphics,int start,int end,Shape bounds,
                JTextComponent component,View view){
            try{
                Shape shape=view.modelToView(start,Position.Bias.Forward,end,Position.Bias.Backward,bounds);
                Rectangle area=shape.getBounds();
                graphics.setColor(getColor());
                int baseline=area.y+area.height-2;
                for(int x=area.x;x<area.x+Math.max(4,area.width);x+=4){
                    graphics.drawLine(x,baseline,x+2,baseline-2);
                    graphics.drawLine(x+2,baseline-2,x+4,baseline);
                }
                return area;
            }catch(BadLocationException exception){
                return null;
            }
        }
    }

    void clearDiagnostics(){
        diagnosticMarks.forEach(text.getHighlighter()::removeHighlight);
        diagnosticMarks.clear();
    }

    void showDiagnostics(List<PascalStudio.Problem> problems){
        clearDiagnostics();
        Element lines=doc.getDefaultRootElement();
        String source=source();
        for(PascalStudio.Problem problem:problems){
            if(!problem.file().equals(path)||problem.line()<1||problem.line()>lines.getElementCount())continue;
            Element line=lines.getElement(problem.line()-1);
            int limit=Math.min(source.length(),line.getEndOffset()-1);
            int start=Math.min(limit, line.getStartOffset()+Math.max(0,problem.column()-1));
            if(start==limit&&start>line.getStartOffset())start--;
            int end=start;
            while(end<limit&&Character.isJavaIdentifierPart(source.charAt(end)))end++;
            if(end==start)end=Math.min(source.length(),start+1);
            if(end<=start)continue;
            String message=problem.message().toLowerCase(Locale.ROOT);
            Color color=message.startsWith("warning:")?StudioTheme.GOLD:
                message.startsWith("note:")?StudioTheme.DIM:StudioTheme.PINK;
            try{
                diagnosticMarks.add(text.getHighlighter().addHighlight(start,end,new Underline(color,problem.message())));
            }catch(BadLocationException ignored){}
        }
    }
    static AttributeSet ink(Color color){
        SimpleAttributeSet set=new SimpleAttributeSet(); StyleConstants.setForeground(set,color);return set;
    }
    SourceEditor(Path file,String content,Runnable update){
        super(new BorderLayout());path=file;
        text.setMargin(new Insets(14,9,24,16));text.setFont(StudioTheme.mono(14));
        text.setBackground(StudioTheme.BG);text.setForeground(StudioTheme.INK);text.setCaretColor(StudioTheme.MINT);
        text.setSelectionColor(StudioTheme.c(0x39516a));text.setSelectedTextColor(Color.WHITE);
        text.setText(content);text.setCaretPosition(0);
        search=new EditorSearch(this);add(search,BorderLayout.NORTH);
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
        gutter.setToolTipText("Toggle line breakpoint");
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
        doc.addUndoableEditListener(e->{if(!styling){if(searchEdit!=null)searchEdit.addEdit(e.getEdit());else undo.addEdit(e.getEdit());}});
        doc.addDocumentListener(new DocumentListener(){
            public void insertUpdate(DocumentEvent e){changed();}public void removeUpdate(DocumentEvent e){changed();}
            public void changedUpdate(DocumentEvent e){}
            void changed(){
                dirty=true;
                clearDiagnostics();
                if(doc.getLength()==0){
                    symbols.clear();
                    insight.symbols.clear();
                    suggestions.setVisible(false);
                    clearExecution();
                }
                timer.restart();
            }
        });
        text.addCaretListener(e->{gutter.repaint();update.run();});
        key("meta C",text::copy);key("meta X",text::cut);key("meta V",text::paste);key("meta A",text::selectAll);
        key("meta Y",()->{if(undo.canUndo())undo.undo();});key("meta Z",()->{if(undo.canUndo())undo.undo();});key("meta shift Z",()->{if(undo.canRedo())undo.redo();});
        key("TAB",()->text.replaceSelection(" ".repeat(indentWidth)));
        key("ENTER",this::insertNewline);
        key("BACK_SPACE",this::backspace);
        key("meta D",this::duplicateLineOrSelection);
        ToolTipManager.sharedInstance().registerComponent(text);
        suggestions.setFocusable(false);
        suggestions.setBackground(StudioTheme.PANEL);
        suggestions.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(StudioTheme.LINE),StudioTheme.pad(4,4)));
        choices.setFocusable(false);
        choices.setFixedCellHeight(29);
        choices.setCellRenderer((list,name,index,selected,focus)->{
            Color background=selected?StudioTheme.c(0x304c55):StudioTheme.PANEL;
            JPanel row=StudioTheme.panel(new BorderLayout(12,0),background);
            row.setBorder(StudioTheme.pad(3,8));
            PascalInsight.Symbol symbol=insight.lookup(name,text.getCaretPosition(),completionOwner);
            String kind=symbol==null?"Keyword":symbol.offset()<0?"RTL":
                symbol.owner().isEmpty()?"Declaration":"Field";
            JLabel title=StudioTheme.label(name,selected?StudioTheme.MINT:StudioTheme.INK,13);
            title.setFont(StudioTheme.mono(13));
            title.setIcon(StudioTheme.icon("file",symbol==null?StudioTheme.DIM:StudioTheme.MINT));
            row.add(title,BorderLayout.WEST);
            row.add(StudioTheme.label(kind,StudioTheme.DIM,11),BorderLayout.EAST);
            return row;
        });
        suggestions.add(choices);
        choices.addMouseListener(new MouseAdapter(){public void mouseClicked(MouseEvent e){accept();}});
        javax.swing.Timer offer=new javax.swing.Timer(190,e->showChoices(false));offer.setRepeats(false);
        text.addKeyListener(new KeyAdapter(){
            public void keyTyped(KeyEvent e){if(Character.isLetterOrDigit(e.getKeyChar())||e.getKeyChar()=='.')offer.restart();}
            public void keyPressed(KeyEvent e){if(!suggestions.isVisible())return;
                switch(e.getKeyCode()){
                    case KeyEvent.VK_DOWN,KeyEvent.VK_UP -> {int step=e.getKeyCode()==KeyEvent.VK_DOWN?1:-1;choices.setSelectedIndex(Math.max(0,Math.min(choices.getModel().getSize()-1,choices.getSelectedIndex()+step)));choices.ensureIndexIsVisible(choices.getSelectedIndex());e.consume();}
                    case KeyEvent.VK_TAB,KeyEvent.VK_ENTER -> {accept();e.consume();}
                    case KeyEvent.VK_ESCAPE -> {suggestions.setVisible(false);e.consume();}
                    default -> suggestions.setVisible(false);
                }}
        });
        text.addFocusListener(new FocusAdapter(){public void focusLost(FocusEvent e){suggestions.setVisible(false);}});
        key("meta PERIOD",this::complete);key("ctrl J",this::documentation);highlight();
    }
    private static final Pattern BLOCK_TOKENS=Pattern.compile(
        "(?is)//[^\\r\\n]*|\\{[^}]*+}?|\\(\\*.*?(?:\\*\\)|\\z)|'(?:''|[^'\\r\\n])*+'?|\\b(begin|case|record|try|asm|end)\\b");
    private static final Pattern INDENT=Pattern.compile("^[ \\t]*");

    static int indentWidth=Math.max(1,Math.min(8,java.util.prefs.Preferences.userNodeForPackage(SourceEditor.class).getInt("indentWidth",2)));

    private void backspace(){
        int caret=text.getCaretPosition();
        Element lines=doc.getDefaultRootElement();
        Element line=lines.getElement(lines.getElementIndex(caret));
        int start=line.getStartOffset();
        if(text.getSelectionStart()==text.getSelectionEnd()&&caret>start){
            try{
                int end=Math.min(doc.getLength(),line.getEndOffset());
                String content=doc.getText(start,end-start);
                if(content.isBlank()){
                    int column=0,target=start;
                    for(int i=0;i<caret-start;i++){
                        if(column%indentWidth==0)target=start+i;
                        column+=content.charAt(i)=='\t'?indentWidth-column%indentWidth:1;
                    }
                    doc.remove(target,caret-target);
                    return;
                }
            }catch(BadLocationException ex){throw new IllegalStateException(ex);}
        }
        Action delete=text.getActionMap().get(DefaultEditorKit.deletePrevCharAction);
        delete.actionPerformed(new ActionEvent(text,ActionEvent.ACTION_PERFORMED,"backspace"));
    }

    private void insertNewline(){
        String source=source();
        int caret=text.getSelectionStart();
        int lineStart=source.lastIndexOf('\n',caret-1)+1;
        String before=source.substring(lineStart,caret);
        String indent=indentOf(before);
        String newline="\n"+indent;
        if(before.matches("(?i).*\\b(begin|then|do|repeat|of)\\h*$"))newline+=" ".repeat(indentWidth);
        if(PascalStudio.pascal(path)&&text.getSelectionEnd()==caret&&
                before.matches("(?i).*\\bbegin\\h*$")&&
                source.substring(caret,nextLineEnd(source,caret)).isBlank()){
            int opener=before.toLowerCase(Locale.ROOT).lastIndexOf("begin")+lineStart;
            Matcher tokens=BLOCK_TOKENS.matcher(source);
            int depth=0, outer=0;
            boolean found=false, closed=false;
            while(tokens.find()){
                String word=tokens.group(1);
                if(word==null)continue;
                if(tokens.start()==opener){found=true;outer=depth;depth=1;continue;}
                if(!word.equalsIgnoreCase("end")){depth++;continue;}
                if(depth>0)depth--;
                if(found&&depth==0){
                    int closerStart=source.lastIndexOf('\n',tokens.start()-1)+1;
                    closed=indentOf(source.substring(closerStart,tokens.start())).length()>=indent.length();
                    break;
                }
            }
            if(found&&!closed){
                String suffix=outer==0&&source.substring(caret).isBlank()?".":";";
                text.replaceSelection(newline+"\n"+indent+"end"+suffix);
                text.setCaretPosition(caret+newline.length());
                return;
            }
        }
        text.replaceSelection(newline);
    }

    private static String indentOf(String line){
        Matcher indent=INDENT.matcher(line);
        return indent.find()?indent.group():"";
    }

    private static int nextLineEnd(String source,int offset){
        int end=source.indexOf('\n',offset);
        return end<0?source.length():end;
    }

    private void duplicateLineOrSelection(){
        int start=text.getSelectionStart(),end=text.getSelectionEnd();
        String source=source();
        if(start!=end){
            text.setCaretPosition(end);
            text.replaceSelection(source.substring(start,end));
            return;
        }
        int lineStart=source.lastIndexOf('\n',start-1)+1;
        int lineEnd=nextLineEnd(source,start);
        text.setCaretPosition(lineEnd);
        text.replaceSelection("\n"+source.substring(lineStart,lineEnd));
        text.setCaretPosition(lineEnd+1+start-lineStart);
    }

    record IndentGuide(int headerLine,int column,int lastLine){}
    private List<IndentGuide> indentGuides=List.of();

    static List<IndentGuide> findIndentGuides(String clean){
        record Level(int headerLine,int column,int bodyIndent){}
        String[] lines=clean.split("\n",-1);
        var guides=new ArrayList<IndentGuide>();
        var levels=new ArrayDeque<Level>();
        int previousLine=-1,previousIndent=0;
        int delimiterDepth=0,continuationBase=0,continuationIndent=-1;
        for(int i=0;i<lines.length;i++){
            String line=lines[i];
            if(line.isBlank())continue;
            int leading=indentOf(line).length();
            int indent=leading;
            if(delimiterDepth>0&&indent>continuationBase){
                if(continuationIndent<0)continuationIndent=indent;
                indent=continuationIndent;
            }
            while(!levels.isEmpty()&&indent<levels.peek().bodyIndent()){
                Level level=levels.pop();
                guides.add(new IndentGuide(level.headerLine(),level.column(),previousLine));
            }
            if(previousLine>=0&&indent>previousIndent){
                levels.push(new Level(previousLine,previousIndent,indent));
            }
            for(int j=leading;j<line.length();j++){
                char character=line.charAt(j);
                if(character=='('||character=='['){
                    if(delimiterDepth==0){
                        continuationBase=indent;
                        continuationIndent=-1;
                    }
                    delimiterDepth++;
                }else if((character==')'||character==']')&&delimiterDepth>0){
                    delimiterDepth--;
                }
            }
            previousLine=i;
            previousIndent=indent;
        }
        for(Level level:levels){
            guides.add(new IndentGuide(level.headerLine(),level.column(),previousLine));
        }
        // An explicit Pascal block survives comments, blank lines and changes in body alignment.
        var open=new ArrayDeque<Integer>();
        var endings=new HashMap<Integer,Integer>();
        for(int i=0;i<lines.length;i++){
            Matcher tokens=BLOCK_TOKENS.matcher(lines[i]);
            while(tokens.find()){
                String word=tokens.group(1);
                if(word==null)continue;
                if(word.equalsIgnoreCase("end")){
                    if(!open.isEmpty()){
                        int header=open.pop();
                        if(i>header+1)endings.merge(header,i-1,Math::max);
                    }
                }else open.push(i);
            }
        }
        guides.removeIf(guide->endings.containsKey(guide.headerLine()));
        endings.forEach((header,last)->guides.add(new IndentGuide(header,indentOf(lines[header]).length(),last)));
        return guides;
    }

    private void paintIndentGuides(Graphics graphics){
        Rectangle clip=graphics.getClipBounds();
        if(clip==null)return;
        Element lines=doc.getDefaultRootElement();
        int first=lines.getElementIndex(text.viewToModel2D(new Point(0,clip.y)));
        int last=lines.getElementIndex(text.viewToModel2D(new Point(0,clip.y+clip.height)));
        graphics.setColor(StudioTheme.LINE);
        for(IndentGuide guide:indentGuides){
            if(guide.lastLine()<first||guide.headerLine()+1>last||guide.lastLine()>=lines.getElementCount())continue;
            Element header=lines.getElement(guide.headerLine());
            int anchor=Math.min(header.getEndOffset()-1,header.getStartOffset()+guide.column());
            try{
                Rectangle2D start=text.modelToView2D(lines.getElement(guide.headerLine()+1).getStartOffset());
                Rectangle2D end=text.modelToView2D(lines.getElement(guide.lastLine()).getStartOffset());
                Rectangle2D column=text.modelToView2D(anchor);
                if(start!=null&&end!=null&&column!=null){
                    int x=(int)column.getX()-3;
                    graphics.drawLine(x,(int)start.getY(),x,(int)Math.ceil(end.getMaxY())-1);
                }
            }catch(BadLocationException ignored){}
        }
    }

    void key(String key,Runnable fn){
        text.getInputMap().put(KeyStroke.getKeyStroke(key),key);
        text.getActionMap().put(key,new AbstractAction(){public void actionPerformed(ActionEvent e){fn.run();}});
    }
    String source(){try{return doc.getText(0,doc.getLength());}catch(BadLocationException e){throw new AssertionError(e);}}
    int line(){return doc.getDefaultRootElement().getElementIndex(text.getCaretPosition())+1;}
    String name(){return path==null?"Untitled.pas":path.getFileName().toString();}
    Set<Integer> breakLines(){Set<Integer> set=new TreeSet<>();for(Position p:breaks)set.add(doc.getDefaultRootElement().getElementIndex(p.getOffset())+1);return set;}
    void highlight(){
        if(!PascalStudio.pascal(path))return;
        styling=true;
        try{
            String s=source();StringBuilder clean=new StringBuilder(s);
            doc.setCharacterAttributes(0,s.length(),ink(StudioTheme.INK),true);
            Matcher m=TOKENS.matcher(s);
            while(m.find()){
                Color c=m.group(1)!=null?StudioTheme.c(0x90a1ac):m.group(2)!=null?StudioTheme.c(0x9bc28b):m.group(3)!=null?StudioTheme.INK:StudioTheme.GOLD;
                doc.setCharacterAttributes(m.start(),m.end()-m.start(),ink(c),true);
                if(m.group(1)!=null||m.group(2)!=null)for(int i=m.start();i<m.end();i++)if(clean.charAt(i)!='\n')clean.setCharAt(i,' ');
            }
            codeWithoutComments=clean.toString();
            indexRuntimeUses();
            indentGuides=findIndentGuides(codeWithoutComments);
            text.repaint();
            insight.index(codeWithoutComments,s);
            Matcher names=IDENTIFIER.matcher(clean);
            while(names.find()){
                String word=names.group();
                PascalInsight.Symbol symbol=insight.lookup(word,names.end(),"");
                String role=symbol==null?"":symbol.kind().toLowerCase(Locale.ROOT);
                String spelling=word.toLowerCase(Locale.ROOT);
                if((symbol==null||symbol.offset()<0)&&PascalInsight.BUILTIN_TYPES.contains(spelling))role="type";
                Color color=switch(role){
                    case "keyword" -> StudioTheme.c(0xcf8e6d);
                    case "function","procedure","constructor","destructor","free pascal" -> StudioTheme.c(0x56a8f5);
                    case "" -> null;
                    case "type" -> StudioTheme.MINT;
                    default -> StudioTheme.INK;
                };
                if(color!=null)doc.setCharacterAttributes(names.start(),names.end()-names.start(),ink(color),true);
            }
            symbols.clear();m=DECL.matcher(clean);while(m.find())symbols.put(m.group(1),m.start(1));
        }finally{styling=false;}
    }
    void centerOnOffset(int offset){
        // Apply after Swing has scrolled the caret and laid out the search bar.
        SwingUtilities.invokeLater(()->{
            if(offset>doc.getLength()||!(text.getParent() instanceof JViewport viewport))return;
            try{
                Rectangle2D location=text.modelToView2D(offset);
                if(location==null)return;
                Rectangle target=location.getBounds();
                int height=viewport.getExtentSize().height;
                if(height<=0)return;
                int top=(int)Math.round(location.getCenterY()-height/2.0);
                target.y=Math.max(0,Math.min(top,text.getHeight()-height));
                target.height=height;
                text.scrollRectToVisible(target);
            }catch(BadLocationException ignored){}
        });
    }

    void jump(int line,int column){
        Element root=doc.getDefaultRootElement(),row=root.getElement(Math.max(0,Math.min(root.getElementCount()-1,line-1)));
        text.setCaretPosition(Math.min(row.getStartOffset()+Math.max(0,column-1),Math.min(doc.getLength(),row.getEndOffset()-1)));
        text.requestFocusInWindow();
    }
    void toggleAtCaret(){
        int line=line()-1;Element root=doc.getDefaultRootElement();
        if(!breaks.removeIf(p->root.getElementIndex(p.getOffset())==line)){
            try{breaks.add(doc.createPosition(root.getElement(line).getStartOffset()));}catch(BadLocationException ignored){}}
        gutter.repaint();
    }
    void clearRuntimeValues(){
        runtime.clear();
        text.repaint();
    }

    void setRuntimeValue(String name,String value){
        runtime.put(name,value);
        text.repaint();
    }

    private void indexRuntimeUses(){
        if(executionPosition==null||doc.getLength()!=codeWithoutComments.length()){
            recentVariableUses=Map.of();
            return;
        }
        Element lines=doc.getDefaultRootElement();
        int stoppedLine=lines.getElementIndex(executionPosition.getOffset());
        int end=Math.min(codeWithoutComments.length(),lines.getElement(stoppedLine).getEndOffset());
        Map<String,Integer> uses=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Matcher identifiers=IDENTIFIER.matcher(codeWithoutComments).region(0,end);
        while(identifiers.find()){
            int before=identifiers.start()-1;
            while(before>=0&&Character.isWhitespace(codeWithoutComments.charAt(before)))before--;
            if(before>=0&&codeWithoutComments.charAt(before)=='.')continue;
            uses.put(identifiers.group(),lines.getElementIndex(identifiers.start()));
        }
        recentVariableUses=uses;
    }

    private void paintRuntimeValues(Graphics graphics){
        if(runtime.isEmpty()||executionPosition==null)return;
        Map<Integer,List<Map.Entry<String,String>>> onLine=new TreeMap<>();
        for(var variable:runtime.entrySet()){
            Integer row=recentVariableUses.get(variable.getKey());
            if(row!=null)onLine.computeIfAbsent(row,key->new ArrayList<>()).add(variable);
        }
        Graphics2D g=(Graphics2D)graphics.create();
        g.setFont(text.getFont().deriveFont(Font.ITALIC));
        FontMetrics metrics=g.getFontMetrics();
        Rectangle viewport=text.getVisibleRect();
        Element lines=doc.getDefaultRootElement();
        for(var entry:onLine.entrySet()){
            Element line=lines.getElement(entry.getKey());
            if(line==null)continue;
            try{
                Rectangle2D end=text.modelToView2D(Math.min(doc.getLength(),line.getEndOffset()-1));
                if(end==null||end.getMaxY()<viewport.y||end.getY()>viewport.getMaxY())continue;
                int x=(int)end.getMaxX()+14;
                int baseline=(int)end.getY()+metrics.getAscent();
                for(var variable:entry.getValue()){
                    String label=variable.getKey()+": ";
                    String value=variable.getValue().replaceAll("\\R"," ");
                    if(value.length()>90)value=value.substring(0,89)+"…";
                    int width=metrics.stringWidth(label+value);
                    if(x+width>viewport.getMaxX()-4)break;
                    g.setColor(StudioTheme.DIM);
                    g.drawString(label,x,baseline);
                    g.setColor(StudioTheme.GOLD);
                    g.drawString(value,x+metrics.stringWidth(label),baseline);
                    x+=width+14;
                }
            }catch(BadLocationException ignored){}
        }
        g.dispose();
    }

    void clearExecution(){
        if(execution!=null)text.getHighlighter().removeHighlight(execution);
        execution=null;
        executionPosition=null;
        recentVariableUses=Map.of();
        clearRuntimeValues();
    }
    void stopped(int line){
        clearExecution();
        Element lines=doc.getDefaultRootElement();
        if(doc.getLength()==0 || line<1 || line>lines.getElementCount())return;
        jump(line,1);
        Element row=lines.getElement(line-1);
        try{
            executionPosition=doc.createPosition(row.getStartOffset());
            indexRuntimeUses();
            execution=text.getHighlighter().addHighlight(row.getStartOffset(),Math.min(doc.getLength(),row.getEndOffset()),
                new DefaultHighlighter.DefaultHighlightPainter(StudioTheme.c(0x30574e)));}catch(BadLocationException ignored){}
    }
    String receiver(String s,int start){
        Matcher m=Pattern.compile("(\\w+)\\.\\h*$").matcher(s.substring(0,start));
        if(!m.find())return "";PascalInsight.Symbol var=insight.lookup(m.group(1),start,"");
        return var==null||var.type()==null?"?":var.type();
    }
    String helpAt(int at){
        if(!PascalStudio.pascal(path))return null;
        String s=source();if(at<0||at>=s.length())return null;
        String diagnostic=null;
        for(Object mark:diagnosticMarks){
            Highlighter.Highlight hit=(Highlighter.Highlight)mark;
            if(at>=hit.getStartOffset()&&at<hit.getEndOffset()){
                diagnostic=((Underline)hit.getPainter()).message;
                break;
            }
        }
        int a=at,b=at;
        while(a>0&&Character.isJavaIdentifierPart(s.charAt(a-1)))a--;
        while(b<s.length()&&Character.isJavaIdentifierPart(s.charAt(b)))b++;
        boolean identifier=at<codeWithoutComments.length()&&Character.isJavaIdentifierPart(codeWithoutComments.charAt(at));
        String name=s.substring(a,b),owner=identifier?receiver(s,a):"";
        PascalInsight.Symbol item=identifier?insight.lookup(name,b,owner):null;
        String value=identifier&&owner.isEmpty()?runtime.get(name):null;
        if(item==null&&value==null&&diagnostic==null)return null;
        if(identifier&&name.equalsIgnoreCase("record"))item=insight.recordKeywords.getOrDefault(a,item);
        String location=item==null?"":item.offset()<0?(item.kind().equals("Keyword")?"Free Pascal · Language Reference":"Free Pascal · System"):
            name()+" · line "+(doc.getDefaultRootElement().getElementIndex(item.offset())+1);
        return DocumentationTip.content(item,name,value,diagnostic,location, item==null||item.type()==null?List.of():insight.recordFields.getOrDefault(item.type(),List.of()));
    }
    void documentation(){
        int at=text.getCaretPosition();
        String help=helpAt(at);
        if(help==null&&at>0)help=helpAt(at-1);
        if(help==null)return;
        JPopupMenu popup=new JPopupMenu();
        popup.setBorder(BorderFactory.createEmptyBorder());
        JToolTip tip=text.createToolTip();tip.setTipText(help);popup.add(tip);
        try{
            Rectangle r=text.modelToView2D(at).getBounds();
            popup.show(text,r.x,r.y+r.height);
        }catch(BadLocationException ignored){}
    }
    void complete(){showChoices(true);}
    void showChoices(boolean manual){
        if(!PascalStudio.pascal(path))return;
        if(!text.isShowing()||!text.isFocusOwner())return;String s=source();int end=text.getCaretPosition(),start=end;
        while(start>0&&Character.isJavaIdentifierPart(s.charAt(start-1)))start--;
        String prefix=s.substring(start,end),owner=receiver(s,start);
        if(!manual&&owner.isEmpty()&&prefix.length()<2)return;
        Set<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        if(owner.isEmpty()){names.addAll(PascalInsight.library.keySet());names.addAll(Arrays.asList(WORDS.split(" ")));}
        for(PascalInsight.Symbol sym:insight.symbols)if(sym.owner().equalsIgnoreCase(owner))names.add(sym.name());
        String[] matches=names.stream().filter(n->n.length()>prefix.length()&&n.regionMatches(true,0,prefix,0,prefix.length())).limit(10).toArray(String[]::new);
        suggestions.setVisible(false);if(matches.length==0)return;
        completionOwner=owner;choices.setListData(matches);choices.setSelectedIndex(0);replacementStart=start;
        try{Rectangle r=text.modelToView2D(end).getBounds();suggestions.show(text,r.x,r.y+r.height);}
        catch(BadLocationException ignored){}
    }
    void accept(){String choice=choices.getSelectedValue();suggestions.setVisible(false);
        if(choice!=null){text.select(replacementStart,text.getCaretPosition());text.replaceSelection(choice);}}
}
