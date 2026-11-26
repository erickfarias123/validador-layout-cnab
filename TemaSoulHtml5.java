import javax.swing.*;
import javax.swing.border.Border;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicTabbedPaneUI;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.JTableHeader;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;

public class TemaSoulHtml5 {

    // Paleta Oficial SOUL MV HTML5
    public static final Color AZUL_HERO_TOP   = new Color(18, 58, 115);   // #123A73 (Azul Primário MV)
    public static final Color AZUL_HERO_BOT   = new Color(25, 85, 160);   // #1955A0 (Gradiente)
    public static final Color AZUL_ACCENT     = new Color(0, 122, 220);   // #007ADC (Realce / Hover)
    public static final Color BG_APP          = new Color(244, 246, 250); // #F4F6FA (Fundo Suave HTML5)
    public static final Color CARD_BG         = Color.WHITE;              // #FFFFFF
    public static final Color CARD_BORDER     = new Color(222, 226, 235); // #DEE2EB (Borda Sutil)
    public static final Color TEXTO_TITULO    = new Color(30, 41, 59);    // #1E293B (Slate 800)
    public static final Color TEXTO_CORPO     = new Color(51, 65, 85);    // #334155 (Slate 700)
    public static final Color TEXTO_MUTED     = new Color(100, 116, 139); // #64748B (Slate 500)
    
    // Status badges
    public static final Color VERDE_SUCESSO   = new Color(16, 149, 93);   // #10955D
    public static final Color VERDE_BG        = new Color(235, 250, 242);
    public static final Color VERMELHO_ERRO   = new Color(225, 29, 72);   // #E11D48
    public static final Color VERMELHO_BG     = new Color(254, 242, 242);
    public static final Color AMBER_ALERTA    = new Color(217, 119, 6);   // #D97706
    public static final Color AMBER_BG        = new Color(254, 248, 235);

    // Tipografia Segoe UI
    public static final Font FONT_TITULO_GRANDE = new Font("Segoe UI", Font.BOLD, 17);
    public static final Font FONT_TITULO_CARD   = new Font("Segoe UI", Font.BOLD, 13);
    public static final Font FONT_CORPO_BOLD    = new Font("Segoe UI", Font.BOLD, 11);
    public static final Font FONT_CORPO         = new Font("Segoe UI", Font.PLAIN, 12);
    public static final Font FONT_SMALL         = new Font("Segoe UI", Font.PLAIN, 11);

    /**
     * Aplica o visual moderno nos componentes da aplicação
     */
    public static void configurarAparenciaGlobal() {
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {}

        UIManager.put("Panel.background", BG_APP);
        UIManager.put("OptionPane.background", CARD_BG);
        UIManager.put("OptionPane.messageForeground", TEXTO_CORPO);
        UIManager.put("TextField.font", FONT_CORPO);
        UIManager.put("PasswordField.font", FONT_CORPO);
        UIManager.put("ComboBox.font", FONT_CORPO);
        UIManager.put("Label.font", FONT_CORPO);
        UIManager.put("Label.foreground", TEXTO_CORPO);
        UIManager.put("Table.font", FONT_CORPO);
        UIManager.put("TableHeader.font", FONT_CORPO_BOLD);
    }

    /**
     * Painel com cantos arredondados e sombra suave estilo Card HTML5
     */
    public static class CardPanel extends JPanel {
        private final int radius;
        private final Color bg;
        private final Color border;

        public CardPanel() {
            this(12, CARD_BG, CARD_BORDER);
        }

        public CardPanel(int radius, Color bg, Color border) {
            super();
            this.radius = radius;
            this.bg = bg;
            this.border = border;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            
            // Fundo
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Float(1, 1, getWidth() - 2, getHeight() - 2, radius, radius));
            
            // Borda suave
            g2.setColor(border);
            g2.setStroke(new BasicStroke(1.2f));
            g2.draw(new RoundRectangle2D.Float(1, 1, getWidth() - 3, getHeight() - 3, radius, radius));
            
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /**
     * Top Header em Gradiente com visual oficial do SOUL MV HTML5
     */
    public static class HeroHeaderPanel extends JPanel {
        public HeroHeaderPanel() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            GradientPaint gp = new GradientPaint(0, 0, AZUL_HERO_TOP, getWidth(), getHeight(), AZUL_HERO_BOT);
            g2.setPaint(gp);
            g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
            
            // Linha inferior de realce sutil
            g2.setColor(new Color(255, 255, 255, 30));
            g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    /**
     * Botão estilizado moderno com hover e cantos arredondados (Flat Design)
     */
    public static class ModernButton extends JButton {
        private final Color baseBg;
        private final Color hoverBg;
        private final Color baseFg;
        private final int radius;
        private boolean isHovered = false;

        public ModernButton(String text, Color baseBg, Color hoverBg, Color baseFg, int radius) {
            super(text);
            this.baseBg = baseBg;
            this.hoverBg = hoverBg;
            this.baseFg = baseFg;
            this.radius = radius;
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setFont(new Font("Segoe UI", Font.BOLD, 12));
            setForeground(baseFg);
            setCursor(new Cursor(Cursor.HAND_CURSOR));

            addMouseListener(new MouseAdapter() {
                public void mouseEntered(MouseEvent e) {
                    if (isEnabled()) {
                        isHovered = true;
                        repaint();
                    }
                }
                public void mouseExited(MouseEvent e) {
                    isHovered = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            
            Color bg = !isEnabled() ? new Color(220, 225, 230) : (isHovered ? hoverBg : baseBg);
            Color fg = !isEnabled() ? new Color(140, 150, 160) : baseFg;
            
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), radius, radius));
            
            // Se for botão secundário/branco, desenhar borda sutil
            if (baseBg.equals(Color.WHITE) || baseBg.getAlpha() < 250) {
                g2.setColor(CARD_BORDER);
                g2.setStroke(new BasicStroke(1.2f));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f, getWidth() - 1, getHeight() - 1, radius, radius));
            }

            g2.dispose();
            setForeground(fg);
            super.paintComponent(g);
        }
    }

    /**
     * Factory de Botões Pré-definidos
     */
    public static JButton criarBotaoPrimario(String text, Icon icon) {
        ModernButton b = new ModernButton(text, AZUL_ACCENT, new Color(0, 102, 185), Color.WHITE, 8);
        if (icon != null) b.setIcon(icon);
        return b;
    }

    public static JButton criarBotaoSucesso(String text, Icon icon) {
        ModernButton b = new ModernButton(text, VERDE_SUCESSO, new Color(12, 125, 78), Color.WHITE, 8);
        if (icon != null) b.setIcon(icon);
        return b;
    }

    public static JButton criarBotaoSecundario(String text, Icon icon) {
        ModernButton b = new ModernButton(text, Color.WHITE, new Color(240, 245, 252), TEXTO_CORPO, 8);
        if (icon != null) b.setIcon(icon);
        return b;
    }

    /**
     * Estilização de Tabelas HTML5 (Cabeçalho escuro/elegante, zebra e seleção suave)
     */
    public static void estilizarTabelaHtml5(JTable table) {
        table.setRowHeight(28);
        table.setShowGrid(false);
        table.setIntercellSpacing(new Dimension(0, 1));
        table.setSelectionBackground(new Color(225, 238, 255));
        table.setSelectionForeground(TEXTO_TITULO);
        table.setFont(FONT_CORPO);

        JTableHeader header = table.getTableHeader();
        header.setFont(new Font("Segoe UI", Font.BOLD, 12));
        header.setBackground(new Color(238, 242, 248));
        header.setForeground(TEXTO_TITULO);
        header.setPreferredSize(new Dimension(0, 32));
        header.setBorder(BorderFactory.createMatteBorder(0, 0, 2, 0, new Color(210, 218, 230)));

        // Renderizador Zebra
        table.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object val, boolean sel, boolean foc, int row, int col) {
                Component c = super.getTableCellRendererComponent(t, val, sel, foc, row, col);
                if (!sel) {
                    c.setBackground(row % 2 == 0 ? Color.WHITE : new Color(250, 252, 255));
                    c.setForeground(TEXTO_CORPO);
                }
                setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
                return c;
            }
        });
    }

    /**
     * Estilização moderna para JTabbedPane
     */
    public static void estilizarTabbedPane(JTabbedPane tabs) {
        tabs.setFont(new Font("Segoe UI", Font.BOLD, 12));
        tabs.setBackground(BG_APP);
        tabs.setForeground(TEXTO_TITULO);
        tabs.setFocusable(false);
    }
}
