import java.awt.*;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.swing.*;

final class DocumentationTip extends JToolTip {
    private int previousDelay;

    @Override public void addNotify(){
        super.addNotify();
        ToolTipManager manager=ToolTipManager.sharedInstance();
        previousDelay=manager.getDismissDelay();
        manager.setDismissDelay(Integer.MAX_VALUE);
    }

    @Override public void removeNotify(){
        ToolTipManager.sharedInstance().setDismissDelay(previousDelay);
        super.removeNotify();
    }

    DocumentationTip(JComponent editor){
        setComponent(editor);
        setFont(StudioTheme.ui(13,false));
        setOpaque(false);
        setForeground(StudioTheme.INK);
        setBorder(BorderFactory.createEmptyBorder(11,14,10,14));
    }

    @Override protected void paintComponent(Graphics g){
        StudioTheme.fillRounded(g,StudioTheme.LINE,0,0,getWidth(),getHeight(),14);
        StudioTheme.fillRounded(g,StudioTheme.PANEL,1,1,getWidth()-2,getHeight()-2,13);
        super.paintComponent(g);
    }

    private static String escaped(String value){return PascalInsight.escape(value);}
    private static String signature(PascalInsight.Symbol symbol){
        Matcher words=Pattern.compile("[\\w.]+").matcher(symbol.signature());
        StringBuilder result=new StringBuilder();int last=0;
        while(words.find()){
            result.append(escaped(symbol.signature().substring(last,words.start())));
            String word=words.group();
            String color=word.equalsIgnoreCase(symbol.name())?"#83dbc7":
                word.equalsIgnoreCase(symbol.kind())?"#c5b5f7":"#e4e9ef";
            result.append("<font color='").append(color).append("'>").append(escaped(word)).append("</font>");
            last=words.end();
        }
        return result+escaped(symbol.signature().substring(last));
    }
    static String content(PascalInsight.Symbol symbol,String name,String value,String diagnostic,String location,java.util.List<String> fields){
        StringBuilder html=new StringBuilder("<html><body style='width:300px'>");
        if(diagnostic!=null)html.append("<p style='color:#f3b4aa;margin-bottom:6px'>").append(escaped(diagnostic)).append("</p>");
        if(symbol!=null||value!=null){
            String kind=symbol==null?"Variable":symbol.kind();
            html.append("<small style='color:#83dbc7'>").append(escaped(kind.toUpperCase(Locale.ROOT))).append("</small>")
                .append("<p style='margin-top:5px'><code>").append(symbol==null?escaped(name):signature(symbol)).append("</code></p>");
        }
        if(symbol!=null){
            if(!symbol.description().isBlank())html.append("<p style='margin-top:7px'>").append(escaped(symbol.description())).append("</p>");
            Matcher routine=PascalInsight.ROUTINE.matcher(symbol.signature());
            if(routine.matches()){
                if(routine.group(3)!=null&&!routine.group(3).isBlank())
                    for(String parameter:routine.group(3).split(";"))row(html,"Parameter",parameter.strip());
                if(routine.group(4)!=null)row(html,"Returns",routine.group(4));
            }
        }
        if(!fields.isEmpty()){
            html.append("<p style='margin-top:7px;color:#83dbc7'><small>FIELDS</small></p>");
            for(String field:fields)html.append("<div><code>").append(escaped(field)).append("</code></div>");
        }
        if(value!=null)row(html,"Paused value",value);
        if(!location.isEmpty())html.append("<p style='margin-top:8px;color:#a6b1c0'><small>").append(escaped(location)).append("</small></p>");
        return html.append("</body></html>").toString();
    }
    private static void row(StringBuilder html,String label,String value){
        html.append("<p style='margin-top:4px'><font color='#a6b1c0'>").append(label)
            .append("</font> &nbsp;<code>").append(escaped(value)).append("</code></p>");
    }
}
