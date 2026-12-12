import java.awt.*;
import javax.swing.*;
import javax.swing.plaf.basic.BasicTabbedPaneUI;

final class ToolWindowPanel extends JPanel {
    ToolWindowPanel(JTabbedPane tools) {
        super(new BorderLayout(6,0));
        setBackground(StudioTheme.CHROME);
        setMinimumSize(new Dimension(0, 115));
        tools.setFocusable(false);
        tools.setUI(new BasicTabbedPaneUI() {
            @Override protected int calculateTabAreaHeight(int placement, int rows, int tabHeight) {
                return 0;
            }

            @Override protected void paintTabArea(Graphics graphics, int placement, int selectedIndex) {}

            @Override protected void paintContentBorder(Graphics graphics, int placement, int selectedIndex) {}
        });

        JPanel rail = StudioTheme.roundedPanel(new GridBagLayout(), StudioTheme.PANEL);
        GridBagConstraints position = new GridBagConstraints();
        position.gridx = 0;
        position.insets = new Insets(3, 5, 0, 5);
        var group = new ButtonGroup();
        String[] icons = {"tool-run", "tool-problems", "tool-debug"};
        Color[] accents = {StudioTheme.MINT, StudioTheme.GOLD, StudioTheme.c(0xbab5fa)};
        JToggleButton[] buttons = new JToggleButton[icons.length];
        for (int index = 0; index < buttons.length; index++) {
            int tab = index;
            JToggleButton button = new RailButton(icons[index], accents[index]);
            button.addActionListener(event -> tools.setSelectedIndex(tab));
            group.add(button);
            buttons[index] = button;
            rail.add(button, position);
        }
        position.weighty = 1;
        rail.add(Box.createVerticalGlue(), position);
        add(rail, BorderLayout.WEST);

        JLabel heading = StudioTheme.label("", StudioTheme.INK, 13);
        heading.setFont(StudioTheme.ui(13, true));
        JPanel content = StudioTheme.roundedPanel(new BorderLayout(), StudioTheme.BG);
        JPanel header = StudioTheme.panel(new BorderLayout(), StudioTheme.TOP);
        header.setBorder(StudioTheme.pad(7, 13));
        header.add(heading);
        content.add(header, BorderLayout.NORTH);
        content.add(tools, BorderLayout.CENTER);
        add(content, BorderLayout.CENTER);

        Runnable update = () -> {
            int selected = tools.getSelectedIndex();
            buttons[selected].setSelected(true);
            heading.setText(tools.getTitleAt(selected));
            for (int index = 0; index < buttons.length; index++) {
                String title = tools.getTitleAt(index);
                buttons[index].setToolTipText(title);
                buttons[index].getAccessibleContext().setAccessibleName(title);
            }
        };
        tools.addChangeListener(event -> update.run());
        // Swing fires this property when a tab title is updated in place.
        tools.addPropertyChangeListener("indexForTitle", event -> update.run());
        update.run();
    }

    private static final class RailButton extends JToggleButton {
        private final Color accent;

        RailButton(String icon, Color accent) {
            this.accent = accent;
            setIcon(StudioTheme.icon(icon, StudioTheme.DIM));
            setSelectedIcon(StudioTheme.icon(icon, accent));
            setRolloverEnabled(true);
            setContentAreaFilled(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setPreferredSize(new Dimension(31, 31));
        }

        @Override protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            if (isSelected() || getModel().isRollover()) {
                g.setColor(isSelected() ? StudioTheme.c(0x303d48) : StudioTheme.TOP);
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 13, 13);
            }
            if (isSelected()) {
                g.setColor(accent);
                g.fillRoundRect(1, 8, 2, getHeight()-16, 2, 2);
            }
            if (isFocusOwner()) {
                g.setColor(StudioTheme.DIM);
                g.drawRoundRect(0, 0, getWidth()-1, getHeight()-1, 13, 13);
            }
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
