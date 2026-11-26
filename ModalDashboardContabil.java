import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;
import java.util.List;

public class ModalDashboardContabil extends JDialog {

    public ModalDashboardContabil(Frame parent, int totalLinhas, int linhasValidas, int totalErros, int totalAlertas,
                                  long somaDebitoCent, long somaCreditoCent,
                                  List<PainelImportacaoContabil.Inconsistencia> inconsistencias,
                                  List<String> linhasArquivo) {
        super(parent, "📊 Dashboard da Importação Contábil & Folha — Visão Amigável", true);
        setSize(960, 640);
        setLocationRelativeTo(parent);
        setResizable(true);

        JPanel p = new JPanel(new BorderLayout(14, 14));
        p.setBackground(TemaSoulHtml5.BG_APP);
        p.setBorder(new EmptyBorder(16, 18, 16, 18));
        setContentPane(p);

        // Header Superior com visual HTML5
        TemaSoulHtml5.HeroHeaderPanel pHeader = new TemaSoulHtml5.HeroHeaderPanel();
        pHeader.setLayout(new BorderLayout(8, 4));
        pHeader.setBorder(new EmptyBorder(14, 18, 14, 18));

        JLabel lblTit = new JLabel("Dashboard de Diagnóstico da Importação Contábil");
        lblTit.setFont(new Font("Segoe UI", Font.BOLD, 16));
        lblTit.setForeground(Color.WHITE);

        double pctValidas = totalLinhas > 0 ? (linhasValidas * 100.0 / totalLinhas) : 0;
        String statusStr = (totalErros == 0) ? "✔ Lote Apto para Importação no ERP" : "✖ Lote Bloqueado: Necessário Ajustar Erros Impeditivos";
        JLabel lblSub = new JLabel(String.format("Índice de Conformidade: %.1f%% válidas  •  %s", pctValidas, statusStr));
        lblSub.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        lblSub.setForeground(new Color(220, 235, 255));

        pHeader.add(lblTit, BorderLayout.NORTH);
        pHeader.add(lblSub, BorderLayout.SOUTH);
        p.add(pHeader, BorderLayout.NORTH);

        // Centro com Cards de Sucesso vs. Erros
        JPanel pCenter = new JPanel(new BorderLayout(0, 12));
        pCenter.setOpaque(false);

        // Linha de Cards Indicadores
        JPanel pCards = new JPanel(new GridLayout(1, 4, 12, 0));
        pCards.setOpaque(false);

        pCards.add(criarCardMetrica("LINHAS COM SUCESSO", String.format("%d (%.1f%%)", linhasValidas, pctValidas), "Registros prontos p/ ERP", TemaSoulHtml5.VERDE_SUCESSO));
        pCards.add(criarCardMetrica("LINHAS COM ERRO", String.valueOf(totalErros), "Erros estruturais/impeditivos", totalErros > 0 ? TemaSoulHtml5.VERMELHO_ERRO : Color.GRAY));
        pCards.add(criarCardMetrica("ALERTAS DE ATENÇÃO", String.valueOf(totalAlertas), "Divergências secundárias", totalAlertas > 0 ? TemaSoulHtml5.AMBER_ALERTA : Color.GRAY));

        DecimalFormat df = new DecimalFormat("#,##0.00", new DecimalFormatSymbols(new Locale("pt", "BR")));
        double deb = somaDebitoCent / 100.0;
        double cred = somaCreditoCent / 100.0;
        boolean balanceado = Math.abs(deb - cred) < 0.001 && deb > 0;
        String balStr = balanceado ? "Partidas 100% Batidas" : String.format("Diferença: R$ %.2f", Math.abs(deb - cred));
        pCards.add(criarCardMetrica("BATIMENTO DÉBITO / CRÉDITO", "D: R$ " + df.format(deb), "C: R$ " + df.format(cred) + " • " + balStr, balanceado ? new Color(14, 116, 144) : TemaSoulHtml5.VERMELHO_ERRO));

        pCenter.add(pCards, BorderLayout.NORTH);

        // Painel com Resumo das Principais Causas de Inconsistências
        TemaSoulHtml5.CardPanel pAnalise = new TemaSoulHtml5.CardPanel(12, Color.WHITE, TemaSoulHtml5.CARD_BORDER);
        pAnalise.setLayout(new BorderLayout(8, 8));
        pAnalise.setBorder(new EmptyBorder(12, 14, 12, 14));

        JLabel lblAnaliseTit = new JLabel("Diagnóstico Agrupado das Inconsistências Encontradas:");
        lblAnaliseTit.setFont(TemaSoulHtml5.FONT_CORPO_BOLD);
        lblAnaliseTit.setForeground(TemaSoulHtml5.TEXTO_TITULO);
        pAnalise.add(lblAnaliseTit, BorderLayout.NORTH);

        // Agrupar inconsistências por tipo de campo/erro
        Map<String, Integer> agrupado = new LinkedHashMap<>();
        Map<String, String> orientacao = new LinkedHashMap<>();

        for (PainelImportacaoContabil.Inconsistencia inc : inconsistencias) {
            String chave = inc.campo + " (" + inc.tipo + ")";
            agrupado.put(chave, agrupado.getOrDefault(chave, 0) + 1);
            if (!orientacao.containsKey(chave)) {
                orientacao.put(chave, inc.detalhe);
            }
        }

        String[] colAnalise = {"Campo / Regra Afetada", "Ocorrências", "Impacto no SOUL MV", "Orientação Técnica para Correção"};
        DefaultTableModel modelAnalise = new DefaultTableModel(colAnalise, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };

        if (agrupado.isEmpty()) {
            modelAnalise.addRow(new Object[]{"Nenhuma Inconsistência", "0", "Aprovado", "O arquivo está pronto e balanceado para importação direta no ERP SOUL MV."});
        } else {
            for (Map.Entry<String, Integer> e : agrupado.entrySet()) {
                String ch = e.getKey();
                String imp = ch.contains("ERRO") ? "Impeditivo (ERP Rejeita)" : "Alerta de Atenção";
                modelAnalise.addRow(new Object[]{ch, e.getValue() + " linha(s)", imp, orientacao.getOrDefault(ch, "Ajustar conforme layout oficial.")});
            }
        }

        JTable tableA = new JTable(modelAnalise);
        TemaSoulHtml5.estilizarTabelaHtml5(tableA);
        tableA.getColumnModel().getColumn(0).setPreferredWidth(210);
        tableA.getColumnModel().getColumn(1).setPreferredWidth(100);
        tableA.getColumnModel().getColumn(2).setPreferredWidth(160);
        tableA.getColumnModel().getColumn(3).setPreferredWidth(380);

        pAnalise.add(new JScrollPane(tableA), BorderLayout.CENTER);
        pCenter.add(pAnalise, BorderLayout.CENTER);
        p.add(pCenter, BorderLayout.CENTER);

        // Rodapé com Botão Fechar
        JPanel pBot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        pBot.setOpaque(false);
        JButton btnFechar = TemaSoulHtml5.criarBotaoPrimario("Fechar Dashboard", null);
        btnFechar.setPreferredSize(new Dimension(160, 32));
        btnFechar.addActionListener(e -> dispose());
        pBot.add(btnFechar);
        p.add(pBot, BorderLayout.SOUTH);
    }

    private JPanel criarCardMetrica(String titulo, String valorPrincipal, String subtitulo, Color corDestaque) {
        TemaSoulHtml5.CardPanel cp = new TemaSoulHtml5.CardPanel(10, Color.WHITE, TemaSoulHtml5.CARD_BORDER);
        cp.setLayout(new BorderLayout(4, 4));
        cp.setBorder(new EmptyBorder(10, 12, 10, 12));

        JLabel lblT = new JLabel(titulo);
        lblT.setFont(new Font("Segoe UI", Font.BOLD, 10));
        lblT.setForeground(TemaSoulHtml5.TEXTO_MUTED);

        JLabel lblV = new JLabel(valorPrincipal);
        lblV.setFont(new Font("Segoe UI", Font.BOLD, 16));
        lblV.setForeground(corDestaque);

        JLabel lblS = new JLabel(subtitulo);
        lblS.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        lblS.setForeground(TemaSoulHtml5.TEXTO_CORPO);

        cp.add(lblT, BorderLayout.NORTH);
        cp.add(lblV, BorderLayout.CENTER);
        cp.add(lblS, BorderLayout.SOUTH);
        return cp;
    }
}
