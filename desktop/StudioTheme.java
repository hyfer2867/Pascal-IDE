import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;
import javax.swing.border.*;

class StudioTheme extends JFrame {
    StudioTheme(String title){super(title);}
    static final Color BG=c(0x171b22), PANEL=c(0x20252d), TOP=c(0x272d36), LINE=c(0x353c47),
        INK=c(0xe4e9ef), DIM=c(0xa6b1c0), MINT=c(0x83dbc7), GOLD=c(0xe5b781), PINK=c(0xdf888d);
    static Color c(int rgb){ return new Color(rgb); }
    static Font ui(int size, boolean bold){return new Font("SansSerif",bold?Font.BOLD:Font.PLAIN,size);}
    static Font mono(int size){return new Font("Menlo",Font.PLAIN,size);}
    static JPanel panel(LayoutManager layout, Color color){
        JPanel p=new JPanel(layout); p.setBackground(color); return p;
    }
    static JLabel label(String s, Color color, int size){
        JLabel l=new JLabel(s); l.setForeground(color); l.setFont(ui(size,false)); return l;
    }
    static Border pad(int v,int h){return new EmptyBorder(v,h,v,h);}
    public static class ScrollUI extends javax.swing.plaf.basic.BasicScrollBarUI {
        public static javax.swing.plaf.ComponentUI createUI(JComponent c){return new ScrollUI();}
        protected JButton createDecreaseButton(int direction){return blank();}
        protected JButton createIncreaseButton(int direction){return blank();}
        private JButton blank(){JButton b=new JButton();b.setPreferredSize(new Dimension(0,0));return b;}
        protected void paintTrack(Graphics g,JComponent c,Rectangle r){g.setColor(BG);g.fillRect(r.x,r.y,r.width,r.height);}
        protected void paintThumb(Graphics g,JComponent c,Rectangle r){g.setColor(LINE);
            g.fillRoundRect(r.x+1,r.y+1,Math.max(3,r.width-2),Math.max(3,r.height-2),6,6);}
    }
    static void install() throws Exception {
        UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        for(String k:new String[]{"Panel.background","OptionPane.background","Viewport.background","Tree.background",
                "Menu.background","MenuItem.background","PopupMenu.background","List.background","ScrollBar.background"})
            UIManager.put(k,PANEL);
        for(String k:new String[]{"Label.foreground","OptionPane.messageForeground","Tree.textForeground","List.foreground",
                "Menu.foreground","MenuItem.foreground","TextField.foreground"}) UIManager.put(k,INK);
        for(String k:new String[]{"TextField.background","TextPane.background","TextArea.background"}) UIManager.put(k,BG);
        UIManager.put("TextField.caretForeground",MINT);
        UIManager.put("Tree.textBackground",PANEL);
        UIManager.put("Tree.selectionBackground",c(0x344c50));
        UIManager.put("Tree.selectionForeground",INK);
        UIManager.put("Tree.selectionBorderColor",c(0x344c50));
        UIManager.put("Tree.hash",LINE);
        UIManager.put("SplitPane.border",pad(0,0));
        UIManager.put("SplitPaneDivider.border",pad(0,0));
        UIManager.put("ScrollPane.border",pad(0,0));
        UIManager.put("ScrollBarUI",ScrollUI.class.getName());
        UIManager.put("SplitPane.background",LINE);
        UIManager.put("SplitPaneDivider.draggingColor",MINT);
        UIManager.put("ComboBox.background",TOP);
        UIManager.put("ComboBox.foreground",INK);
        UIManager.put("ScrollBar.width",8);
        if(System.getProperty("os.name","").startsWith("Mac")){
            UIManager.put("MenuBarUI","com.apple.laf.AquaMenuBarUI");
            UIManager.put("MenuBar.background",PANEL);
        }
        UIManager.put("ScrollBar.thumb",LINE);
        UIManager.put("ToolTip.background",TOP);
        UIManager.put("ToolTip.foreground",INK);
    }
    static Icon icon(String key,Color color){return new Icon(){
        public int getIconWidth(){return 18;} public int getIconHeight(){return 18;}
        public void paintIcon(Component comp,Graphics graphics,int x,int y){
            Graphics2D g=(Graphics2D)graphics.create();
            g.translate(x,y);g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(color);g.setStroke(new BasicStroke(1.55f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            switch(key){
            case "run" -> g.fillPolygon(new int[]{5,15,5},new int[]{3,9,15},3);
            case "stop" -> g.fillRoundRect(4,4,10,10,3,3);
            case "folder" -> {g.drawRoundRect(2,5,14,10,3,3);g.drawLine(3,3,8,3);}
            case "file" -> {g.drawRoundRect(4,2,10,14,2,2);g.drawLine(7,7,11,7);g.drawLine(7,10,10,10);}
            case "search" -> {g.drawOval(2,2,9,9);g.drawLine(10,10,16,16);}
            case "debug" -> {g.drawRoundRect(5,5,8,10,5,5);g.drawArc(6,2,6,6,0,180);
                for(int i=6;i<15;i+=4){g.drawLine(2,i,5,i);g.drawLine(13,i,16,i);}}
            case "plus" -> {g.drawLine(9,3,9,15);g.drawLine(3,9,15,9);}
            case "save" -> {g.drawRoundRect(2,2,14,14,2,2);g.drawRect(5,2,7,5);g.drawLine(6,12,12,12);}
            case "console" -> {g.drawLine(3,5,7,9);g.drawLine(7,9,3,13);g.drawLine(9,13,15,13);}
            case "brand" -> {g.fillPolygon(new int[]{1,8,14,7},new int[]{9,1,1,9},4);
                g.fillPolygon(new int[]{4,11,17,10},new int[]{17,9,9,17},4);}
            }g.dispose();
        }
    };}
    static JButton button(String name,String symbol,String tip,boolean primary,Runnable action){
        JButton b=new JButton(name){
            protected void paintComponent(Graphics graphics){
                Graphics2D g=(Graphics2D)graphics.create();
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                Color base=primary?MINT:StudioTheme.TOP;
                g.setColor(!isEnabled()?PANEL:getModel().isRollover()?base.brighter():base);
                g.fillRoundRect(0,0,getWidth(),getHeight(),10,10);
                if(isFocusOwner()){g.setColor(GOLD);g.drawRoundRect(1,1,getWidth()-3,getHeight()-3,9,9);}
                g.dispose();super.paintComponent(graphics);
            }
        };
        b.setContentAreaFilled(false);b.setFocusPainted(false);b.setRolloverEnabled(true);
        b.setBorder(pad(7,name.isEmpty()?7:11));b.setFont(ui(12,true));
        b.setForeground(primary?BG:INK);if(symbol!=null)b.setIcon(icon(symbol,primary?BG:DIM));
        b.setToolTipText(tip);b.getAccessibleContext().setAccessibleName(tip);
        b.addActionListener(e->action.run());return b;
    }
}
