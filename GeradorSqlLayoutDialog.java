import java.util.List;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;

public class GeradorSqlLayoutDialog extends JDialog {

    public static class LayoutBancoItem {
        public final String codigoBanco;
        public final String nomeExibicao;
        public final String arquivoSqlBase;
        public final String dsNomePadrao;
        public final String nomeArquivoRemessa;
        public final boolean suportaPix;

        public LayoutBancoItem(String codigoBanco, String nomeExibicao, String arquivoSqlBase,
                               String dsNomePadrao, String nomeArquivoRemessa, boolean suportaPix) {
            this.codigoBanco = codigoBanco;
            this.nomeExibicao = nomeExibicao;
            this.arquivoSqlBase = arquivoSqlBase;
            this.dsNomePadrao = dsNomePadrao;
            this.nomeArquivoRemessa = nomeArquivoRemessa;
            this.suportaPix = suportaPix;
        }

        @Override
        public String toString() {
            return nomeExibicao;
        }
    }

    private static final List<LayoutBancoItem> BANCOS_LAYOUT = new ArrayList<>();

    static {
        BANCOS_LAYOUT.add(new LayoutBancoItem("033", "Santander (033) - Santander Pagamentos CNAB 240",
                "SANTANDER PAGAMENTOS - COM J52.sql", "SANTANDER PAGAMENTOS", "PGSANT.REM", true));

        BANCOS_LAYOUT.add(new LayoutBancoItem("341", "Itaú (341) - Itaú Sispag Pagamentos CNAB 240",
                "ITAU_SISPAG_2025.10_AJUSTADO.sql", "ITAU SISPAG PAGAMENTOS", "PGITAU.REM", true));

        BANCOS_LAYOUT.add(new LayoutBancoItem("001", "Banco do Brasil (001) - BB Pagamentos CNAB 240",
                "BB PAGAMENTO.sql", "BANCO DO BRASIL PAGAMENTOS", "PGBB.REM", true));

        BANCOS_LAYOUT.add(new LayoutBancoItem("237", "Bradesco (237) - Bradesco Multipag CNAB 240",
                "Bradesco 240 - Pagamento (Validado).sql", "BRADESCO MULTIPAG PAGAMENTOS", "PGBRAD.REM", true));

        BANCOS_LAYOUT.add(new LayoutBancoItem("104", "Caixa Econômica (104) - Caixa Pagamentos CNAB 240",
                "Layout CNAB240 - CAIXA.sql", "CAIXA ECONOMICA PAGAMENTOS", "PGCEF.REM", true));

        BANCOS_LAYOUT.add(new LayoutBancoItem("756", "Sicoob (756) - Sicoob Pagamentos CNAB 240",
                "SICOOB 240 - Pagamento (Validado).sql", "SICOOB PAGAMENTOS", "PGSIC.REM", true));

        BANCOS_LAYOUT.add(new LayoutBancoItem("041", "Banrisul (041) - Banrisul Pagamentos CNAB 240",
                "BANRISUL - REM_RET (AUT).sql", "BANRISUL PAGAMENTOS", "PGBANR.REM", true));

        BANCOS_LAYOUT.add(new LayoutBancoItem("422", "Banco Safra (422) - Safra Pagamentos CNAB 240",
                "SAFRA - REM_RET (VALIDAR).sql", "SAFRA PAGAMENTOS", "PGSAFRA.REM", true));
    }

    private JComboBox<LayoutBancoItem> cbBanco;
    private JCheckBox chkJ52Pix;
    private JCheckBox chkQrCodeTxid;
    private JTextField txtNomeLayout;
    private JTextArea txtPreviewSql;
    private JButton btnGerarPreview;
    private JButton btnSalvarSql;
    private JButton btnCopiarSql;
    private JLabel lblStatusSql;

    public GeradorSqlLayoutDialog(Frame parent) {
        super(parent, "Gerador de Script SQL de Insert de Layout de Banco - SOUL MV", true);
        setSize(1000, 720);
        setMinimumSize(new Dimension(880, 600));
        setLocationRelativeTo(parent);

        JPanel cp = new JPanel(new BorderLayout(10, 10));
        cp.setBorder(new EmptyBorder(12, 12, 12, 12));
        setContentPane(cp);

        // --- BANNER SUPERIOR ---
        JPanel pBanner = new JPanel(new BorderLayout(6, 4));
        pBanner.setBackground(new Color(25, 75, 140));
        pBanner.setBorder(new EmptyBorder(10, 14, 10, 14));
        JLabel lblTitulo = new JLabel("Gerador de Carga SQL de Layout Bancário (SOUL MV / DBAMV)");
        lblTitulo.setFont(new Font("Segoe UI", Font.BOLD, 15));
        lblTitulo.setForeground(Color.WHITE);
        JLabel lblSub = new JLabel("Gera os inserts oficiais de DBAMV.LAYOUT_ARQUIVO, REG_LAYOUT_ARQUIVO, TABELA_REG_LAY_ARQ e CAMPO_REG_LAY_ARQ (base Git MV)");
        lblSub.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        lblSub.setForeground(new Color(225, 238, 255));
        pBanner.add(lblTitulo, BorderLayout.NORTH);
        pBanner.add(lblSub, BorderLayout.SOUTH);
        cp.add(pBanner, BorderLayout.NORTH);

        // --- PAINEL DE CONTROLES E CONFIGURAÇÃO ---
        JPanel pConfig = new JPanel(new GridBagLayout());
        pConfig.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(" Parâmetros do Layout Bancário "),
                new EmptyBorder(8, 10, 8, 10)
        ));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 6, 5, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Linha 0: Seleção do Banco
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.15;
        pConfig.add(new JLabel("Banco / Layout:"), gbc);

        gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 0.85;
        cbBanco = new JComboBox<>(BANCOS_LAYOUT.toArray(new LayoutBancoItem[0]));
        cbBanco.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        cbBanco.addActionListener(e -> atualizarCamposPorBanco());
        pConfig.add(cbBanco, gbc);

        // Linha 1: Nome do Layout no MV
        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.15;
        pConfig.add(new JLabel("Descrição Layout (MV):"), gbc);

        gbc.gridx = 1; gbc.gridy = 1; gbc.weightx = 0.85;
        txtNomeLayout = new JTextField(40);
        txtNomeLayout.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        pConfig.add(txtNomeLayout, gbc);

        // Linha 2: Opções de Segmentos (J52 obrigatório, flag J52 PIX e flag separada QRCODE/TXID)
        gbc.gridx = 0; gbc.gridy = 2;
        pConfig.add(new JLabel("Segmentos Opcionais:"), gbc);

        gbc.gridx = 1; gbc.gridy = 2;
        JPanel pOpcoes = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));

        JLabel lblJ52Fixo = new JLabel("✔ J-52 Boleto: INCLUÍDO (Padrão)");
        lblJ52Fixo.setFont(new Font("Segoe UI", Font.BOLD, 11));
        lblJ52Fixo.setForeground(new Color(0, 110, 0));
        pOpcoes.add(lblJ52Fixo);

        // Flag 1: Gerar Segmento J52 PIX
        chkJ52Pix = new JCheckBox("Gerar Segmento J52 PIX", true);
        chkJ52Pix.setFont(new Font("Segoe UI", Font.BOLD, 12));
        chkJ52Pix.setForeground(new Color(25, 75, 140));
        chkJ52Pix.setToolTipText("Marque para gerar o registro de Segmento J52 específico para PIX.");
        chkJ52Pix.addActionListener(e -> {
            // Se desmarcar J52 PIX, desabilita a flag de QR Code/TXID
            chkQrCodeTxid.setEnabled(chkJ52Pix.isSelected());
            if (!chkJ52Pix.isSelected()) {
                chkQrCodeTxid.setSelected(false);
            }
            atualizarNomeLayoutAutomatico();
        });
        pOpcoes.add(chkJ52Pix);

        // Flag 2: SEPARADA para QR Code e TXID (caso o cliente não tenha esses processos)
        chkQrCodeTxid = new JCheckBox("Com Mapeamento QR Code e TXID", false);
        chkQrCodeTxid.setFont(new Font("Segoe UI", Font.BOLD, 11));
        chkQrCodeTxid.setForeground(new Color(130, 60, 0));
        chkQrCodeTxid.setToolTipText("Marque se a instalação do cliente possui os campos ITCON_PAG.DS_QR_CODE e DS_TXID no MV.");
        chkQrCodeTxid.addActionListener(e -> atualizarNomeLayoutAutomatico());
        pOpcoes.add(chkQrCodeTxid);

        pConfig.add(pOpcoes, gbc);

        // Linha 3: Botão de Gerar Preview
        gbc.gridx = 1; gbc.gridy = 3;
        JPanel pBtnGerar = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 4));
        btnGerarPreview = new JButton("⚡ GERAR SCRIPT SQL");
        btnGerarPreview.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnGerarPreview.setBackground(new Color(230, 240, 255));
        btnGerarPreview.setPreferredSize(new Dimension(200, 30));
        btnGerarPreview.addActionListener(e -> gerarScriptSqlPreview());
        pBtnGerar.add(btnGerarPreview);

        lblStatusSql = new JLabel(" Selecione o banco e clique em 'GERAR SCRIPT SQL'.");
        lblStatusSql.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        lblStatusSql.setForeground(new Color(80, 80, 80));
        pBtnGerar.add(Box.createHorizontalStrut(15));
        pBtnGerar.add(lblStatusSql);

        pConfig.add(pBtnGerar, gbc);

        // --- PAINEL CENTRAL (PREVIEW DO SQL) ---
        JPanel pCenter = new JPanel(new BorderLayout(5, 5));
        pCenter.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(" Pré-visualização do Script SQL Gerado "),
                new EmptyBorder(4, 4, 4, 4)
        ));

        txtPreviewSql = new JTextArea();
        txtPreviewSql.setFont(new Font("Consolas", Font.PLAIN, 11));
        txtPreviewSql.setEditable(false);
        txtPreviewSql.setBackground(new Color(250, 250, 252));
        JScrollPane sp = new JScrollPane(txtPreviewSql);
        pCenter.add(sp, BorderLayout.CENTER);

        JPanel pMain = new JPanel(new BorderLayout(8, 8));
        pMain.add(pConfig, BorderLayout.NORTH);
        pMain.add(pCenter, BorderLayout.CENTER);
        cp.add(pMain, BorderLayout.CENTER);

        // --- PAINEL INFERIOR (BOTÕES DE SALVAR E COPIAR) ---
        JPanel pBottom = new JPanel(new BorderLayout());
        pBottom.setBorder(new EmptyBorder(4, 4, 4, 4));

        JLabel lblDicaCommit = new JLabel("<html><i>Gera tabelas temporárias TEMP_DEP/TEMP_EMP e finaliza com COMMIT. Tabelas do MV mapeadas: MULTI_EMPRESAS, CON_COR, CON_PAG, ITCON_PAG, FORNECEDOR, PROCESSO.</i></html>");
        lblDicaCommit.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        lblDicaCommit.setForeground(new Color(90, 90, 90));
        pBottom.add(lblDicaCommit, BorderLayout.WEST);

        JPanel pActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));

        btnCopiarSql = new JButton("Copiar SQL");
        btnCopiarSql.setPreferredSize(new Dimension(110, 28));
        btnCopiarSql.addActionListener(e -> copiarParaClipboard());
        pActions.add(btnCopiarSql);

        btnSalvarSql = new JButton("💾 Salvar Arquivo (.sql)...");
        btnSalvarSql.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnSalvarSql.setBackground(new Color(220, 245, 220));
        btnSalvarSql.setPreferredSize(new Dimension(190, 28));
        btnSalvarSql.addActionListener(e -> salvarArquivoSql());
        pActions.add(btnSalvarSql);

        JButton btnFechar = new JButton("Fechar");
        btnFechar.setPreferredSize(new Dimension(80, 28));
        btnFechar.addActionListener(e -> dispose());
        pActions.add(btnFechar);

        pBottom.add(pActions, BorderLayout.EAST);
        cp.add(pBottom, BorderLayout.SOUTH);

        atualizarCamposPorBanco();
    }

    private void atualizarCamposPorBanco() {
        LayoutBancoItem item = (LayoutBancoItem) cbBanco.getSelectedItem();
        if (item == null) return;
        chkJ52Pix.setEnabled(item.suportaPix);
        chkQrCodeTxid.setEnabled(item.suportaPix && chkJ52Pix.isSelected());
        atualizarNomeLayoutAutomatico();
    }

    private void atualizarNomeLayoutAutomatico() {
        LayoutBancoItem item = (LayoutBancoItem) cbBanco.getSelectedItem();
        if (item == null) return;
        String nome = item.dsNomePadrao;
        if (chkJ52Pix.isSelected()) {
            if (chkQrCodeTxid.isSelected()) {
                nome += " - COM J52 E PIX (QRCODE/TXID)";
            } else {
                nome += " - COM J52 E PIX";
            }
        } else {
            nome += " - COM J52";
        }
        txtNomeLayout.setText(nome);
    }

    private void gerarScriptSqlPreview() {
        LayoutBancoItem item = (LayoutBancoItem) cbBanco.getSelectedItem();
        if (item == null) return;

        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        lblStatusSql.setText("Gerando script SQL...");

        try {
            String sqlBase = carregarSqlBase(item.arquivoSqlBase);
            if (sqlBase == null || sqlBase.trim().isEmpty()) {
                JOptionPane.showMessageDialog(this,
                        "O arquivo de layout base '" + item.arquivoSqlBase + "' não foi localizado nas pastas do sistema.",
                        "Arquivo Base Não Localizado", JOptionPane.ERROR_MESSAGE);
                lblStatusSql.setText("Arquivo base não encontrado.");
                return;
            }

            boolean gerarJ52Pix = chkJ52Pix.isSelected();
            boolean gerarQrCodeTxid = chkQrCodeTxid.isSelected();
            String nomeCustom = txtNomeLayout.getText().trim();
            if (nomeCustom.isEmpty()) nomeCustom = item.dsNomePadrao;

            String sqlFinal = processarSqlLayout(sqlBase, item, nomeCustom, gerarJ52Pix, gerarQrCodeTxid);
            txtPreviewSql.setText(sqlFinal);
            txtPreviewSql.setCaretPosition(0);

            int qtdLinhas = sqlFinal.split("\r\n|\r|\n").length;
            lblStatusSql.setText(String.format("✔ Script SQL gerado com sucesso! (%d linhas, %.1f KB)",
                    qtdLinhas, sqlFinal.length() / 1024.0));
            lblStatusSql.setForeground(new Color(0, 120, 0));

        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao gerar SQL: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
            lblStatusSql.setText("Erro ao gerar SQL.");
            lblStatusSql.setForeground(Color.RED);
        } finally {
            setCursor(Cursor.getDefaultCursor());
        }
    }

    private String carregarSqlBase(String nomeArquivo) {
        List<File> candidatos = new ArrayList<>();
        candidatos.add(new File("sql_layouts", nomeArquivo));
        try {
            File jarDir = new File(GeradorSqlLayoutDialog.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParentFile();
            if (jarDir != null) {
                candidatos.add(new File(new File(jarDir, "sql_layouts"), nomeArquivo));
            }
        } catch (Exception ignored) {}

        for (File f : candidatos) {
            if (f.exists()) {
                try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "ISO-8859-1"))) {
                    StringBuilder sb = new StringBuilder();
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line).append("\n");
                    }
                    return sb.toString();
                } catch (Exception ignored) {}
            }
        }
        return null;
    }

    private String processarSqlLayout(String sqlOriginal, LayoutBancoItem item, String nomeLayout,
                                      boolean incluirJ52Pix, boolean incluirQrCodeTxid) {
        if ("033".equals(item.codigoBanco)) {
            return processarSqlSantander(sqlOriginal, nomeLayout, incluirJ52Pix, incluirQrCodeTxid);
        }
        if ("341".equals(item.codigoBanco)) {
            return processarSqlItau(sqlOriginal, nomeLayout, incluirJ52Pix, incluirQrCodeTxid);
        }
        return processarSqlGenerico(sqlOriginal, item, nomeLayout, incluirJ52Pix, incluirQrCodeTxid);
    }

    private String processarSqlSantander(String sqlOriginal, String nomeLayout, boolean incluirJ52Pix, boolean incluirQrCodeTxid) {
        String padrao = "(INSERT\\s+INTO\\s+REG_LAYOUT_ARQUIVO.*?)(?=INSERT\\s+INTO\\s+REG_LAYOUT_ARQUIVO|DROP\\s+TABLE|\\Z)";
        Matcher matcher = Pattern.compile(padrao, Pattern.DOTALL | Pattern.CASE_INSENSITIVE).matcher(sqlOriginal);

        List<String> blocos = new ArrayList<>();
        int startCabecalho = 0;
        int endCabecalho = 0;
        int lastEnd = 0;

        if (matcher.find()) {
            startCabecalho = 0;
            endCabecalho = matcher.start();
            blocos.add(matcher.group(1));
            lastEnd = matcher.end();
            while (matcher.find()) {
                blocos.add(matcher.group(1));
                lastEnd = matcher.end();
            }
        }

        if (blocos.isEmpty()) {
            return sqlOriginal;
        }

        String cabecalho = sqlOriginal.substring(startCabecalho, endCabecalho);
        String rodape = sqlOriginal.substring(lastEnd);

        String cabecalhoMod = cabecalho.replaceAll("'(SANTANDER[^']*)'", "'" + escapeSql(nomeLayout) + "'");

        List<String> blocosFinais = new ArrayList<>();

        for (int i = 0; i < blocos.size(); i++) {
            if (i >= 9) break;

            String bloco = blocos.get(i);
            blocosFinais.add(bloco);

            // Bloco 6 (índice 5) é o SEGMENTO J52. Se tiver J52 PIX, injetamos logo após ele
            if (i == 5 && incluirJ52Pix) {
                String blocoPix = criarBlocoJ52PixSantander(bloco, incluirQrCodeTxid);
                blocosFinais.add(blocoPix);
            }
        }

        // Ajustar QT_REGISTROS no layout_arquivo
        cabecalhoMod = cabecalhoMod.replaceAll(",(\\s*\\d+\\s*),\\s*'([^']+)'\\s*,\\s*'([^']*)'\\s*,\\s*'([1-3])'", ", " + blocosFinais.size() + ", '$2', '$3', '$4'");

        StringBuilder sb = new StringBuilder();
        sb.append(cabecalhoMod);
        for (String b : blocosFinais) {
            sb.append(b);
        }
        sb.append(rodape);
        return sb.toString();
    }

    private String criarBlocoJ52PixSantander(String blocoJ52Original, boolean incluirQrCodeTxid) {
        String b = blocoJ52Original;
        b = b.replaceFirst("(?i)'SEGMENTO J52 '", "'SEGMENTO J52 PIX '");
        b = b.replaceFirst("(?i)VALUES\\s*\\(\\s*160", "VALUES ( 168");
        b = b.replaceFirst(",\\s*21\\s*,\\s*'N'\\s*,\\s*'0'", ", 22, 'N', '0'");

        Pattern pC13 = Pattern.compile("(INSERT\\s+INTO\\s+DBAMV\\.CAMPO_REG_LAY_ARQ.*?VALUES\\s*\\(.*?\\b13\\b.*?\\);)", Pattern.DOTALL);
        Matcher mC13 = pC13.matcher(b);
        if (mC13.find()) {
            String prefixo = b.substring(0, mC13.end());
            String camposFinais;

            if (incluirQrCodeTxid) {
                // Modo completo com QR Code e TXID
                camposFinais = "\n\n" +
                        " INSERT INTO DBAMV.CAMPO_REG_LAY_ARQ\n" +
                        "  ( CD_CAMPO_REG_LAY_ARQ\n" +
                        " ,NR_SEQUENCIAL\n" +
                        " ,SN_FIXO\n" +
                        "  ,DS_CAMPO\n" +
                        "  ,SN_CHAVE\n" +
                        "  ,TP_DADO\n" +
                        "  ,NR_POSICAO_INICIAL\n" +
                        "  ,NR_POSICAO_FINAL\n" +
                        "  ,NR_TAMANHO\n" +
                        "  ,NR_DECIMAL\n" +
                        "  ,CD_REG_LAYOUT_ARQUIVO\n" +
                        "  ,TP_CAMPO\n" +
                        "  ,CD_TOTALIZADOR\n" +
                        "  ,SN_GROUP_BY\n" +
                        "  ,SN_ORDER_BY\n" +
                        "  ,TP_ORDEM\n" +
                        "  ,TP_OPERADOR_HAVING\n" +
                        "  ,VL_HAVING\n" +
                        "  ,TP_ALINHAMENTO )\n" +
                        "  VALUES\n" +
                        "  ( DBAMV.SEQ_CAMPO_REG_LAY_ARQ.NEXTVAL\n" +
                        "  ,14\n" +
                        "  ,'N'\n" +
                        "  ,'ITCON_PAG.DS_QR_CODE'\n" +
                        "  ,'N'\n" +
                        "  ,'A'\n" +
                        "  ,132\n" +
                        "  ,208\n" +
                        "  ,77\n" +
                        "  ,0\n" +
                        "  ,DBAMV.SEQ_REG_LAYOUT_ARQUIVO.CURRVAL\n" +
                        "  ,'NE'\n" +
                        "  ,'0'\n" +
                        "  ,'N'\n" +
                        "  ,'N'\n" +
                        "  ,'N'\n" +
                        "  ,'N'\n" +
                        "  ,0\n" +
                        "  ,'E');\n\n\n\n" +
                        " INSERT INTO DBAMV.CAMPO_REG_LAY_ARQ\n" +
                        "  ( CD_CAMPO_REG_LAY_ARQ\n" +
                        " ,NR_SEQUENCIAL\n" +
                        " ,SN_FIXO\n" +
                        "  ,DS_CAMPO\n" +
                        "  ,SN_CHAVE\n" +
                        "  ,TP_DADO\n" +
                        "  ,NR_POSICAO_INICIAL\n" +
                        "  ,NR_POSICAO_FINAL\n" +
                        "  ,NR_TAMANHO\n" +
                        "  ,NR_DECIMAL\n" +
                        "  ,CD_REG_LAYOUT_ARQUIVO\n" +
                        "  ,TP_CAMPO\n" +
                        "  ,CD_TOTALIZADOR\n" +
                        "  ,SN_GROUP_BY\n" +
                        "  ,SN_ORDER_BY\n" +
                        "  ,TP_ORDEM\n" +
                        "  ,TP_OPERADOR_HAVING\n" +
                        "  ,VL_HAVING\n" +
                        "  ,TP_ALINHAMENTO )\n" +
                        "  VALUES\n" +
                        "  ( DBAMV.SEQ_CAMPO_REG_LAY_ARQ.NEXTVAL\n" +
                        "  ,15\n" +
                        "  ,'N'\n" +
                        "  ,'ITCON_PAG.DS_TXID'\n" +
                        "  ,'N'\n" +
                        "  ,'A'\n" +
                        "  ,209\n" +
                        "  ,240\n" +
                        "  ,32\n" +
                        "  ,0\n" +
                        "  ,DBAMV.SEQ_REG_LAYOUT_ARQUIVO.CURRVAL\n" +
                        "  ,'NE'\n" +
                        "  ,'0'\n" +
                        "  ,'N'\n" +
                        "  ,'N'\n" +
                        "  ,'N'\n" +
                        "  ,'N'\n" +
                        "  ,0\n" +
                        "  ,'E');\n\n\n";
            } else {
                // Modo cliente sem processo de QR Code / TXID: preenche posições 132 a 240 com brancos (compatível)
                camposFinais = "\n\n" +
                        " INSERT INTO DBAMV.CAMPO_REG_LAY_ARQ\n" +
                        "  ( CD_CAMPO_REG_LAY_ARQ\n" +
                        " ,NR_SEQUENCIAL\n" +
                        " ,SN_FIXO\n" +
                        "  ,DS_CAMPO\n" +
                        "  ,SN_CHAVE\n" +
                        "  ,TP_DADO\n" +
                        "  ,NR_POSICAO_INICIAL\n" +
                        "  ,NR_POSICAO_FINAL\n" +
                        "  ,NR_TAMANHO\n" +
                        "  ,NR_DECIMAL\n" +
                        "  ,CD_REG_LAYOUT_ARQUIVO\n" +
                        "  ,TP_CAMPO\n" +
                        "  ,CD_TOTALIZADOR\n" +
                        "  ,SN_GROUP_BY\n" +
                        "  ,SN_ORDER_BY\n" +
                        "  ,TP_ORDEM\n" +
                        "  ,TP_OPERADOR_HAVING\n" +
                        "  ,VL_HAVING\n" +
                        "  ,TP_ALINHAMENTO )\n" +
                        "  VALUES\n" +
                        "  ( DBAMV.SEQ_CAMPO_REG_LAY_ARQ.NEXTVAL\n" +
                        "  ,14\n" +
                        "  ,'S'\n" +
                        "  ,' '\n" +
                        "  ,'N'\n" +
                        "  ,'A'\n" +
                        "  ,132\n" +
                        "  ,240\n" +
                        "  ,109\n" +
                        "  ,0\n" +
                        "  ,DBAMV.SEQ_REG_LAYOUT_ARQUIVO.CURRVAL\n" +
                        "  ,'NE'\n" +
                        "  ,'0'\n" +
                        "  ,'N'\n" +
                        "  ,'N'\n" +
                        "  ,'N'\n" +
                        "  ,'N'\n" +
                        "  ,0\n" +
                        "  ,'E');\n\n\n";
            }
            return prefixo + camposFinais;
        }
        return b;
    }

    private String processarSqlItau(String sqlOriginal, String nomeLayout, boolean incluirJ52Pix, boolean incluirQrCodeTxid) {
        String res = sqlOriginal.replaceAll("'(ITAU SISPAG PAGAMENTOS[^']*)'", "'" + escapeSql(nomeLayout) + "'");
        if (!incluirJ52Pix) {
            res = res.replaceAll("(?s)-- SEGMENTO: SEGMENTO J52 PIX.*?-- SEGMENTO: SEGMENTO O", "-- SEGMENTO: SEGMENTO O");
            res = res.replace("v_cd_reg_seg_j52pix   NUMBER;\n", "");
            res = res.replaceAll(",\\s*9\\s*,\\s*'PGITAU\\.REM'", ", 8, 'PGITAU.REM'");
        } else if (!incluirQrCodeTxid) {
            // Substitui os campos 14 e 15 do J52 PIX por brancos
            res = res.replaceAll("(?s)ITCON_PAG\\.DS_QR_CODE.*?ITCON_PAG\\.DS_TXID.*?;", " ' ' );");
        }
        return res;
    }

    private String processarSqlGenerico(String sqlOriginal, LayoutBancoItem item, String nomeLayout,
                                        boolean incluirJ52Pix, boolean incluirQrCodeTxid) {
        String res = sqlOriginal.replaceAll("'(ITAU|BRADESCO|BANCO DO BRASIL|CAIXA|SICOOB|BANRISUL|SAFRA)([^']*)'", "'" + escapeSql(nomeLayout) + "'");

        if (incluirJ52Pix && !sqlOriginal.contains("J52 PIX") && sqlOriginal.contains("SEGMENTO J52")) {
            Pattern pJ52 = Pattern.compile("(INSERT\\s+INTO\\s+REG_LAYOUT_ARQUIVO.*?SEGMENTO J52.*?)(?=INSERT\\s+INTO\\s+REG_LAYOUT_ARQUIVO|DROP\\s+TABLE|\\Z)", Pattern.DOTALL | Pattern.CASE_INSENSITIVE);
            Matcher m = pJ52.matcher(res);
            if (m.find()) {
                String blocoOriginal = m.group(1);
                String blocoPix = criarBlocoJ52PixSantander(blocoOriginal, incluirQrCodeTxid);
                res = res.substring(0, m.end()) + blocoPix + res.substring(m.end());
            }
        }
        return res;
    }

    private String escapeSql(String s) {
        if (s == null) return "";
        return s.replace("'", "''");
    }

    private void copiarParaClipboard() {
        String sql = txtPreviewSql.getText();
        if (sql.trim().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Gere o script SQL antes de copiar.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }
        java.awt.datatransfer.StringSelection sel = new java.awt.datatransfer.StringSelection(sql);
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(sel, null);
        JOptionPane.showMessageDialog(this, "Script SQL copiado para a Área de Transferência!", "Copiado", JOptionPane.INFORMATION_MESSAGE);
    }

    private void salvarArquivoSql() {
        String sql = txtPreviewSql.getText();
        if (sql.trim().isEmpty()) {
            JOptionPane.showMessageDialog(this, "Gere o script SQL antes de salvar.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }

        LayoutBancoItem item = (LayoutBancoItem) cbBanco.getSelectedItem();
        String nomeSugerido = "CARGA_LAYOUT_" + (item != null ? item.codigoBanco + "_" + item.dsNomePadrao.replace(" ", "_") : "LAYOUT") +
                "_" + (chkJ52Pix.isSelected() ? (chkQrCodeTxid.isSelected() ? "J52_PIX_QRCODE" : "J52_PIX") : "J52") + ".sql";

        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Salvar Script SQL de Carga de Layout");
        fc.setSelectedFile(new File(nomeSugerido));
        fc.setFileFilter(new FileNameExtensionFilter("Arquivo SQL (*.sql)", "sql"));

        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File dest = fc.getSelectedFile();
            if (!dest.getName().toLowerCase().endsWith(".sql")) {
                dest = new File(dest.getAbsolutePath() + ".sql");
            }
            if (dest.exists()) {
                int resp = JOptionPane.showConfirmDialog(this,
                        "O arquivo já existe:\n" + dest.getAbsolutePath() + "\n\nDeseja substituí-lo?",
                        "Confirmar Substituição", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (resp != JOptionPane.YES_OPTION) return;
            }

            try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(dest), "ISO-8859-1"))) {
                pw.print(sql);
                JOptionPane.showMessageDialog(this,
                        "Script SQL salvo com sucesso em:\n" + dest.getAbsolutePath(),
                        "Sucesso", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Erro ao salvar arquivo: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}
