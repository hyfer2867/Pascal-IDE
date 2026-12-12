import java.awt.*;
import java.awt.geom.*;
import javax.swing.*;
import javax.swing.border.*;

class StudioTheme extends JFrame {
    StudioTheme(String title){super(title);}
    static final Color CHROME=c(0x151b21), BG=c(0x192129), PANEL=c(0x202b34), TOP=c(0x293640), LINE=c(0x394751),
        INK=c(0xe4e9ef), DIM=c(0xa6b1c0), MINT=c(0x83dbc7), GOLD=c(0xe5b781), PINK=c(0xdf888d);
    static Color c(int rgb){ return new Color(rgb); }
    static Font ui(int size, boolean bold){return new Font("SansSerif",bold?Font.BOLD:Font.PLAIN,size);}
    static Font mono(int size){return new Font("Menlo",Font.PLAIN,size);}
    static JPanel panel(LayoutManager layout, Color color){
        JPanel p=new JPanel(layout); p.setBackground(color); return p;
    }
    static JPanel roundedPanel(LayoutManager layout, Color color) {
        JPanel panel = new JPanel(layout) {
            @Override protected void paintComponent(Graphics graphics) {
                fillRounded(graphics, color, 0, 0, getWidth(), getHeight(), 16);
            }

            @Override protected void paintChildren(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                g.clip(new RoundRectangle2D.Double(0, 0, getWidth(), getHeight(), 16, 16));
                super.paintChildren(g);
                g.dispose();
            }
        };
        panel.setOpaque(false);
        return panel;
    }

    static void fillRounded(Graphics graphics, Color color, int x, int y, int width, int height, int arc) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(color);
        g.fillRoundRect(x, y, width, height, arc, arc);
        g.dispose();
    }

    static void stylePicker(JComboBox<?> picker) {
        picker.setOpaque(false);
        picker.setFont(ui(12, false));
        picker.setForeground(INK);
        picker.setUI(new javax.swing.plaf.basic.BasicComboBoxUI() {
            @Override public Dimension getPreferredSize(JComponent component) {
                Dimension size = super.getPreferredSize(component);
                return new Dimension(size.width + 10, Math.max(32, size.height));
            }

            @Override protected JButton createArrowButton() {
                JButton arrow = new JButton(icon("chevron", DIM));
                arrow.setBorder(pad(0, 7));
                arrow.setOpaque(false);
                arrow.setContentAreaFilled(false);
                return arrow;
            }

            @Override public void paint(Graphics graphics, JComponent component) {
                fillRounded(graphics, comboBox.hasFocus() ? LINE : TOP,
                    0, 0, component.getWidth(), component.getHeight(), 13);
                super.paint(graphics, component);
            }

            @Override public void paintCurrentValueBackground(Graphics graphics, Rectangle bounds, boolean focused) {}

            @Override public void paintCurrentValue(Graphics graphics, Rectangle bounds, boolean focused) {
                bounds.x += 9;
                bounds.width = Math.max(0, bounds.width - 9);
                super.paintCurrentValue(graphics, bounds, false);
            }
        });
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
            case "run" -> {
                Path2D play = new Path2D.Double();
                play.moveTo(5, 3);play.lineTo(15, 9);play.lineTo(5, 15);play.closePath();
                g.draw(play);
            }
            case "find-up","find-down" -> {
                int tip=key.equals("find-up")?5:13;
                g.drawLine(9,4,9,14);g.drawLine(5,9,9,tip);g.drawLine(9,tip,13,9);
            }
            case "dismiss" -> {g.drawLine(5,5,13,13);g.drawLine(13,5,5,13);}
            case "replace" -> {
                g.drawLine(4,3,4,8);g.drawArc(4,5,8,7,180,90);
                g.drawLine(8,12,15,12);g.drawLine(12,9,15,12);g.drawLine(15,12,12,15);
            }
            case "field-list" -> {for(int row=4;row<=14;row+=5){g.fillOval(2,row-1,3,3);g.drawLine(8,row,15,row);}}
            case "expand-right" -> {g.drawLine(7,5,11,9);g.drawLine(11,9,7,13);}
            case "function-mark" -> {g.drawArc(8,3,6,6,60,120);g.drawLine(8,6,6,14);g.drawLine(4,14,6,14);g.drawLine(5,8,11,8);}
            case "procedure-mark" -> {g.drawLine(6,5,2,9);g.drawLine(2,9,6,13);g.drawLine(12,5,16,9);g.drawLine(16,9,12,13);}
            case "chevron" -> {g.drawLine(5,7,9,11);g.drawLine(9,11,13,7);}
            case "tool-run" -> {
                Path2D play=new Path2D.Double();
                play.moveTo(6,3);play.lineTo(15,9);play.lineTo(6,15);play.closePath();
                g.draw(play);g.drawLine(2,6,2,12);
            }
            case "tool-problems" -> {
                g.drawRoundRect(3,2,12,14,4,4);
                g.drawLine(9,5,9,9);g.fill(new Ellipse2D.Double(8,11,2,2));
            }
            case "tool-debug" -> {
                g.drawRoundRect(5,5,8,11,5,5);
                g.drawLine(6,2,8,5);g.drawLine(12,2,10,5);
                g.drawLine(9,8,9,13);
                for(int leg=7;leg<=13;leg+=3){g.drawLine(2,leg,5,leg);g.drawLine(13,leg,16,leg);}
            }
            case "pause" -> {
                g.fillRoundRect(4,3,3,12,2,2);
                g.fillRoundRect(11,3,3,12,2,2);
            }
            case "step-over" -> {
                g.drawArc(3,5,12,10,0,180);
                g.drawLine(15,10,12,8);g.drawLine(15,10,16,6);
                g.fillOval(8,13,2,2);
            }
            case "step-into", "step-out" -> {
                boolean into=key.equals("step-into");
                int tip=into?12:4;
                int wing=8;
                g.drawLine(9,4,9,12);
                g.drawLine(9,tip,5,wing);g.drawLine(9,tip,13,wing);
                g.fillOval(8,15,2,2);
            }
            case "help" -> {
                g.drawOval(2,2,14,14);
                g.drawArc(6,5,6,5,-70,240);
                g.drawLine(9,10,9,11);g.fillOval(8,13,2,2);
            }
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
                Color fill = !isEnabled() ? PANEL : getModel().isPressed() ? base.darker()
                    : getModel().isRollover() ? (primary ? c(0xa6eadb) : LINE) : base;
                g.setColor(fill);
                g.fillRoundRect(0,0,getWidth(),getHeight(),13,13);
                if(isFocusOwner()){g.setColor(GOLD);g.drawRoundRect(1,1,getWidth()-3,getHeight()-3,12,12);}
                g.dispose();super.paintComponent(graphics);
            }
        };
        b.setContentAreaFilled(false);b.setFocusPainted(false);b.setRolloverEnabled(true);
        b.setBorder(pad(7,name.isEmpty()?8:13));b.setFont(ui(12,true));
        b.setForeground(primary?BG:INK);if(symbol!=null)b.setIcon(icon(symbol,primary?BG:DIM));
        b.setToolTipText(tip);b.getAccessibleContext().setAccessibleName(tip);
        b.addActionListener(e->action.run());return b;
    }
}
