import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

public class DashboardCnabResumo extends JPanel {

    private JLabel lblBanco;
    private JLabel lblQtdPagamentos;
    private JLabel lblValorTotal;
    private JLabel lblTipos;
    private JLabel lblStatusBadge;

    public DashboardCnabResumo() {
        setLayout(new FlowLayout(FlowLayout.LEFT, 10, 4));
        setOpaque(false);
        setBorder(new EmptyBorder(4, 2, 8, 2));

        lblBanco = criarCard("BANCO DETECTADO", "Nenhum arquivo", new Color(18, 58, 115), Color.WHITE);
        lblQtdPagamentos = criarCard("QTD PAGAMENTOS", "0", new Color(71, 85, 105), Color.WHITE);
        lblValorTotal = criarCard("VALOR TOTAL", "R$ 0,00", new Color(14, 116, 144), Color.WHITE);
        lblTipos = criarCard("COMPOSIÇÃO", "0 PIX | 0 TED | 0 Boletos", new Color(51, 65, 85), Color.WHITE);
        lblStatusBadge = criarCard("STATUS AUDITORIA", "Aguardando", new Color(100, 116, 139), Color.WHITE);

        add(lblBanco);
        add(lblQtdPagamentos);
        add(lblValorTotal);
        add(lblTipos);
        add(lblStatusBadge);
    }

    private JLabel criarCard(String topo, String valor, Color bg, Color fg) {
        JLabel lbl = new JLabel("<html><center><span style='font-size:9px; color:#E2E8F0; font-weight:normal;'>" + topo + "</span><br><b style='font-size:12px; color:#FFFFFF;'>" + valor + "</b></center></html>") {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(bg);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 10, 10);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        lbl.setOpaque(false);
        lbl.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 14));
        return lbl;
    }

    public void atualizar(String bancoNome, int qtdPagtos, double valorTotal, int qtdPix, int qtdTed, int qtdBoleto, int qtdConcessionaria, long erros, long alertas) {
        DecimalFormat df = new DecimalFormat("#,##0.00", new DecimalFormatSymbols(new Locale("pt", "BR")));

        atualizarLabel(lblBanco, "BANCO DETECTADO", trunc(bancoNome, 22), new Color(18, 58, 115));
        atualizarLabel(lblQtdPagamentos, "TOTAL PAGAMENTOS", qtdPagtos + " itens", new Color(71, 85, 105));
        atualizarLabel(lblValorTotal, "VALOR DO LOTE", "R$ " + df.format(valorTotal), new Color(14, 116, 144));

        String comp = String.format("%d PIX | %d TED | %d Boletos", qtdPix, qtdTed, qtdBoleto);
        if (qtdConcessionaria > 0) comp += " | " + qtdConcessionaria + " Contas";
        atualizarLabel(lblTipos, "COMPOSIÇÃO", comp, new Color(51, 65, 85));

        if (erros == 0 && alertas == 0) {
            atualizarLabel(lblStatusBadge, "STATUS AUDITORIA", "✔ 100% Homologado", TemaSoulHtml5.VERDE_SUCESSO);
        } else if (erros == 0) {
            atualizarLabel(lblStatusBadge, "STATUS AUDITORIA", "⚠ " + alertas + " Alertas", TemaSoulHtml5.AMBER_ALERTA);
        } else {
            atualizarLabel(lblStatusBadge, "STATUS AUDITORIA", "✖ " + erros + " Erros Impeditivos", TemaSoulHtml5.VERMELHO_ERRO);
        }
    }

    private void atualizarLabel(JLabel lbl, String topo, String valor, Color bg) {
        lbl.setText("<html><center><span style='font-size:8.5px; color:#E2E8F0; font-weight:normal;'>" + topo + "</span><br><b style='font-size:11.5px; color:#FFFFFF;'>" + valor + "</b></center></html>");
        // repintar fundo
        lbl.putClientProperty("bg", bg);
        lbl.repaint();
    }

    private static String trunc(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
