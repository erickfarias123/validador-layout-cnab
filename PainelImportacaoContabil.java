import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.*;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;

public class PainelImportacaoContabil extends JPanel {

    public static class Inconsistencia {
        public final int linha;
        public final int posInicio;
        public final int posFim;
        public final String campo;
        public final String valorEncontrado;
        public final String valorEsperado;
        public final String tipo;
        public final String detalhe;

        public Inconsistencia(int linha, int posInicio, int posFim, String campo,
                              String valorEncontrado, String valorEsperado, String tipo, String detalhe) {
            this.linha = linha;
            this.posInicio = posInicio;
            this.posFim = posFim;
            this.campo = campo;
            this.valorEncontrado = valorEncontrado;
            this.valorEsperado = valorEsperado;
            this.tipo = tipo;
            this.detalhe = detalhe;
        }

        public String getPosicaoFormatada() {
            if (posInicio == posFim) {
                return String.format("%03d", posInicio);
            }
            return String.format("%03d-%03d", posInicio, posFim);
        }
    }

    private static class GrupoPartida {
        public final String idPartida;
        public final int linha;
        public long totalDebitoCentavos = 0;
        public long totalCreditoCentavos = 0;
        public int countDebito = 0;
        public int countCredito = 0;

        public GrupoPartida(String idPartida, int linha) {
            this.idPartida = idPartida;
            this.linha = linha;
        }
    }

    private JComboBox<String> cbLayout;
    private JTextField txtArquivo;
    private JButton btnProcurar;
    private JButton btnValidar;
    private JButton btnLayoutAjuda;
    private JButton btnGerarExemplo;

    private JLabel lblTotalLinhas;
    private JLabel lblLinhasValidas;
    private JLabel lblTotalErros;
    private JLabel lblTotalAlertas;
    private JLabel lblTotalDebito;
    private JLabel lblTotalCredito;

    private JTable tabelaErros;
    private DefaultTableModel tableModel;
    private TableRowSorter<DefaultTableModel> sorter;
    private JLabel lblStatus;
    private JButton btnExportarTxt;
    private JButton btnExportarCsv;
    private JButton btnCopiarTabela;
    private JTextField txtFiltro;

    private final List<Inconsistencia> listaInconsistencias = new ArrayList<>();
    private final List<String> linhasArquivo = new ArrayList<>();
    private final Map<String, GrupoPartida> gruposPartida = new LinkedHashMap<>();

    public PainelImportacaoContabil() {
        setLayout(new BorderLayout(10, 10));
        setBorder(new EmptyBorder(10, 10, 10, 10));
        initComponents();
    }

    private void initComponents() {
        JPanel contentPane = this;

        // --- PAINEL SUPERIOR (Card Moderno HTML5) ---
        TemaSoulHtml5.CardPanel panelTop = new TemaSoulHtml5.CardPanel(12, Color.WHITE, TemaSoulHtml5.CARD_BORDER);
        panelTop.setLayout(new BoxLayout(panelTop, BoxLayout.Y_AXIS));
        panelTop.setBorder(new EmptyBorder(12, 14, 12, 14));

        // Linha 1: Seleção do Layout
        JPanel rowLayout = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        rowLayout.add(new JLabel("Tipo de Importação:"));
        cbLayout = new JComboBox<>(new String[]{
                "Folha de Pagamento - Contabilidade (136 posições - O_PAGAMENTO)",
                "Contas a Pagar (Em breve / Aguardando layout)",
                "Contas a Receber (Em breve / Aguardando layout)",
                "Fornecedores (Em breve / Aguardando layout)",
                "Caixa (Em breve / Aguardando layout)",
                "Custos (Em breve / Aguardando layout)",
                "Patrimônio (Em breve / Aguardando layout)"
        });
        cbLayout.setPreferredSize(new Dimension(480, 26));
        rowLayout.add(cbLayout);

        btnLayoutAjuda = TemaSoulHtml5.criarBotaoSecundario("Ver Estrutura e Exemplos...", null);
        btnLayoutAjuda.setPreferredSize(new Dimension(230, 28));
        btnLayoutAjuda.addActionListener(e -> exibirEstruturaLayout());
        rowLayout.add(btnLayoutAjuda);

        btnGerarExemplo = TemaSoulHtml5.criarBotaoSecundario("Gerar Exemplos Oficiais", null);
        btnGerarExemplo.setPreferredSize(new Dimension(190, 28));
        btnGerarExemplo.addActionListener(e -> gerarArquivoExemplo());
        rowLayout.add(btnGerarExemplo);

        panelTop.add(rowLayout);

        // Linha 2: Caminho do Arquivo e Ações
        JPanel rowFile = new JPanel(new BorderLayout(8, 4));
        rowFile.setBorder(new EmptyBorder(4, 8, 4, 8));
        JLabel lblArq = new JLabel("Arquivo de Importação:");
        lblArq.setPreferredSize(new Dimension(145, 26));
        rowFile.add(lblArq, BorderLayout.WEST);

        txtArquivo = new JTextField();
        txtArquivo.setFont(new Font("Consolas", Font.PLAIN, 12));
        rowFile.add(txtArquivo, BorderLayout.CENTER);

        JPanel panelFileBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        btnProcurar = TemaSoulHtml5.criarBotaoSecundario("Procurar...", null);
        btnProcurar.setPreferredSize(new Dimension(110, 28));
        btnProcurar.addActionListener(e -> escolherArquivo());
        panelFileBtns.add(btnProcurar);

        btnValidar = TemaSoulHtml5.criarBotaoPrimario("VALIDAR ARQUIVO ➔", null);
        btnValidar.setPreferredSize(new Dimension(180, 28));
        btnValidar.addActionListener(e -> executarValidacao());
        panelFileBtns.add(btnValidar);

        rowFile.add(panelFileBtns, BorderLayout.EAST);
        panelTop.add(rowFile);

        // Linha 3: Resumo Estatístico em Cards / Badges
        JPanel rowResumo = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 6));
        rowResumo.setBackground(new Color(248, 249, 250));
        rowResumo.setBorder(BorderFactory.createLineBorder(new Color(222, 226, 230), 1));

        lblTotalLinhas = criarBadge("Linhas: 0", new Color(70, 80, 95));
        lblLinhasValidas = criarBadge("Válidas: 0", new Color(40, 167, 69));
        lblTotalErros = criarBadge("Erros: 0", new Color(220, 53, 69));
        lblTotalAlertas = criarBadge("Alertas: 0", new Color(255, 140, 0));
        lblTotalDebito = criarBadge("Total Débito: R$ 0,00", new Color(23, 162, 184));
        lblTotalCredito = criarBadge("Total Crédito: R$ 0,00", new Color(40, 116, 166));

        rowResumo.add(lblTotalLinhas);
        rowResumo.add(lblLinhasValidas);
        rowResumo.add(lblTotalErros);
        rowResumo.add(lblTotalAlertas);
        rowResumo.add(lblTotalDebito);
        rowResumo.add(lblTotalCredito);

        panelTop.add(rowResumo);
        contentPane.add(panelTop, BorderLayout.NORTH);

        // --- PAINEL CENTRAL (TABELA DE INCONSISTÊNCIAS) ---
        JPanel panelCenter = new JPanel(new BorderLayout(8, 8));

        // Filtro rápido de busca na tabela
        JPanel panelFiltro = new JPanel(new BorderLayout(8, 4));
        JLabel lblFiltro = new JLabel("Filtrar Resultados (digite para filtrar campo, valor ou texto): ");
        txtFiltro = new JTextField();
        txtFiltro.addCaretListener(e -> aplicarFiltro());
        panelFiltro.add(lblFiltro, BorderLayout.WEST);
        panelFiltro.add(txtFiltro, BorderLayout.CENTER);
        panelCenter.add(panelFiltro, BorderLayout.NORTH);

        // Configuração da Tabela
        String[] colunas = {"Linha", "Posição", "Campo", "Tipo", "Valor Encontrado", "Valor Esperado", "Regra / Detalhes"};
        tableModel = new DefaultTableModel(colunas, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
            @Override
            public Class<?> getColumnClass(int columnIndex) {
                if (columnIndex == 0) return Integer.class;
                return String.class;
            }
        };

        tabelaErros = new JTable(tableModel);
        sorter = new TableRowSorter<>(tableModel);
        tabelaErros.setRowSorter(sorter);
        TemaSoulHtml5.estilizarTabelaHtml5(tabelaErros);
        tabelaErros.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        tabelaErros.setRowHeight(24);
        tabelaErros.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        tabelaErros.getTableHeader().setReorderingAllowed(false);

        // Largura das colunas
        tabelaErros.getColumnModel().getColumn(0).setPreferredWidth(60);   // Linha
        tabelaErros.getColumnModel().getColumn(1).setPreferredWidth(85);   // Posição
        tabelaErros.getColumnModel().getColumn(2).setPreferredWidth(230);  // Campo
        tabelaErros.getColumnModel().getColumn(3).setPreferredWidth(75);   // Tipo
        tabelaErros.getColumnModel().getColumn(4).setPreferredWidth(170);  // Valor Encontrado
        tabelaErros.getColumnModel().getColumn(5).setPreferredWidth(230);  // Valor Esperado
        tabelaErros.getColumnModel().getColumn(6).setPreferredWidth(380);  // Regra / Detalhes

        tabelaErros.getColumnModel().getColumn(3).setCellRenderer(new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                setHorizontalAlignment(SwingConstants.CENTER);
                setFont(getFont().deriveFont(Font.BOLD));
                String tipo = (value != null) ? value.toString() : "";
                if ("ERRO".equals(tipo)) {
                    setForeground(new Color(200, 20, 20));
                } else if ("ALERTA".equals(tipo)) {
                    setForeground(new Color(210, 110, 0));
                } else {
                    setForeground(Color.BLACK);
                }
                return c;
            }
        });

        tabelaErros.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && tabelaErros.getSelectedRow() != -1) {
                    exibirDetalheLinha();
                }
            }
        });

        JScrollPane scrollPane = new JScrollPane(tabelaErros);
        panelCenter.add(scrollPane, BorderLayout.CENTER);
        contentPane.add(panelCenter, BorderLayout.CENTER);

        // --- PAINEL INFERIOR (STATUS E BOTÕES DE EXPORTAÇÃO) ---
        JPanel panelBottom = new JPanel(new BorderLayout(10, 8));

        lblStatus = new JLabel("Pronto. Selecione o arquivo e clique em Validar Arquivo.");
        lblStatus.setFont(new Font("Segoe UI", Font.ITALIC, 12));
        panelBottom.add(lblStatus, BorderLayout.WEST);

        JPanel panelExportBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));

        btnCopiarTabela = TemaSoulHtml5.criarBotaoSecundario("Copiar Inconsistências", null);
        btnCopiarTabela.setPreferredSize(new Dimension(170, 28));
        btnCopiarTabela.addActionListener(e -> copiarParaClipboard());
        panelExportBtns.add(btnCopiarTabela);

        btnExportarTxt = TemaSoulHtml5.criarBotaoSecundario("Gerar Relatório de Erros (TXT)...", null);
        btnExportarTxt.setPreferredSize(new Dimension(215, 28));
        btnExportarTxt.addActionListener(e -> exportarRelatorioTxt());
        panelExportBtns.add(btnExportarTxt);

        btnExportarCsv = TemaSoulHtml5.criarBotaoSecundario("Exportar CSV...", null);
        btnExportarCsv.setPreferredSize(new Dimension(130, 28));
        btnExportarCsv.addActionListener(e -> exportarCsv());
        panelExportBtns.add(btnExportarCsv);

        JButton btnDash = TemaSoulHtml5.criarBotaoPrimario("📊 Dashboard da Importação", null);
        btnDash.setPreferredSize(new Dimension(210, 28));
        btnDash.setToolTipText("Exibe o dashboard visual amigável de linhas válidas, erros e batimento de partidas");
        btnDash.addActionListener(e -> abrirDashboardAmigavel());
        panelExportBtns.add(btnDash);

        panelBottom.add(panelExportBtns, BorderLayout.EAST);
        contentPane.add(panelBottom, BorderLayout.SOUTH);
    }

    private JLabel criarBadge(String texto, Color cor) {
        JLabel lbl = new JLabel(texto) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(cor);
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 8, 8);
                g2.dispose();
                super.paintComponent(g);
            }
        };
        lbl.setFont(new Font("Segoe UI", Font.BOLD, 11));
        lbl.setForeground(Color.WHITE);
        lbl.setOpaque(false);
        lbl.setBorder(BorderFactory.createEmptyBorder(5, 12, 5, 12));
        return lbl;
    }

    private void escolherArquivo() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Selecionar Arquivo para Validação");
        fc.setFileFilter(new FileNameExtensionFilter("Arquivos de Importação (*.txt, *.rem, *.prn, *.csv)", "txt", "rem", "prn", "csv"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            txtArquivo.setText(fc.getSelectedFile().getAbsolutePath());
        }
    }

    private void aplicarFiltro() {
        String texto = txtFiltro.getText().trim();
        if (texto.isEmpty()) {
            sorter.setRowFilter(null);
        } else {
            sorter.setRowFilter(RowFilter.regexFilter("(?i)" + java.util.regex.Pattern.quote(texto)));
        }
    }

    private void executarValidacao() {
        String caminho = txtArquivo.getText().trim();
        if (caminho.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Por favor, selecione um arquivo de importação.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }

        File arquivo = new File(caminho);
        if (!arquivo.exists() || !arquivo.isFile()) {
            JOptionPane.showMessageDialog(this, "Arquivo não encontrado:\n" + caminho, "Erro", JOptionPane.ERROR_MESSAGE);
            return;
        }

        int indexLayout = cbLayout.getSelectedIndex();
        if (indexLayout != 0) {
            JOptionPane.showMessageDialog(this,
                    "O layout selecionado (" + cbLayout.getSelectedItem() + ") está reservado e aguardando a estrutura.\n" +
                            "Para a primeira etapa, selecione 'Folha de Pagamento - Contabilidade (136 posições)'.\n\n" +
                            "Assim que você informar o layout do Contas a Pagar/Receber, ele será integrado neste mesmo módulo!",
                    "Layout em Implementação", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        // Executar leitura
        linhasArquivo.clear();
        listaInconsistencias.clear();
        gruposPartida.clear();
        tableModel.setRowCount(0);

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(arquivo), "ISO-8859-1"))) {
            String l;
            while ((l = reader.readLine()) != null) {
                linhasArquivo.add(l);
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao ler arquivo: " + ex.getMessage(), "Erro de Leitura", JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (linhasArquivo.isEmpty()) {
            JOptionPane.showMessageDialog(this, "O arquivo selecionado está vazio.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }

        // Motor de Validação da Folha de Pagamento
        validarLayoutFolha();

        // Atualizar Tabela
        for (Inconsistencia inc : listaInconsistencias) {
            tableModel.addRow(new Object[]{
                    inc.linha,
                    inc.getPosicaoFormatada(),
                    inc.campo,
                    inc.tipo,
                    inc.valorEncontrado,
                    inc.valorEsperado,
                    inc.detalhe
            });
        }

        atualizarResumoEstatisticas();
    }

    private void validarLayoutFolha() {
        DecimalFormat dfMoeda = new DecimalFormat("#,##0.00", new DecimalFormatSymbols(new Locale("pt", "BR")));

        for (int i = 0; i < linhasArquivo.size(); i++) {
            int numLinha = i + 1;
            String linhaRaw = linhasArquivo.get(i);
            int tam = linhaRaw.length();
            String linha = linhaRaw;

            // 1. Tamanho da Linha
            if (tam != 136) {
                if (tam >= 80 && tam < 136) {
                    listaInconsistencias.add(new Inconsistencia(
                            numLinha, 1, tam, "Tamanho da Linha (Sem Padding)",
                            tam + " caracteres", "136 caracteres (com espaços à direita)", "ALERTA",
                            "Linha possui os campos preenchidos, porém a Descrição/Empresa não foi completada com espaços até a coluna 136."
                    ));
                    StringBuilder sb = new StringBuilder(linha);
                    while (sb.length() < 136) sb.append(' ');
                    linha = sb.toString();
                } else {
                    listaInconsistencias.add(new Inconsistencia(
                            numLinha, 1, tam, "Tamanho da Linha",
                            tam + " caracteres", "136 caracteres", "ERRO",
                            "Tamanho inválido. Cada linha deve conter rigorosamente 136 caracteres para processamento no SOUL MV."
                    ));
                    continue;
                }
            }

            // 01. Número de identificação da conta partida (Pos 1 a 8) - Obrigatório
            String c01 = getSub(linha, 1, 8);
            if (!isNumerico(c01)) {
                listaInconsistencias.add(new Inconsistencia(
                        numLinha, 1, 8, "01 - Identificação Conta Partida",
                        "[" + c01 + "]", "8 dígitos numéricos (com zeros à esquerda)", "ERRO",
                        "Campo obrigatório numérico. Deve agrupar as linhas de uma mesma partida contábil."
                ));
            }

            // 02. Data da contabilização (Pos 9 a 16) - Obrigatório DDMMAAAA
            String c02 = getSub(linha, 9, 16);
            if (!validarData(c02)) {
                listaInconsistencias.add(new Inconsistencia(
                        numLinha, 9, 16, "02 - Data da Contabilização",
                        "[" + c02 + "]", "Data válida DDMMAAAA (ex: 31012026)", "ERRO",
                        "Data inválida ou com mês/dia inexistente no calendário."
                ));
            }

            // 03. Código reduzido de crédito (Pos 17 a 26) - Numérico opcional
            String c03 = getSub(linha, 17, 26);
            if (!c03.trim().isEmpty() && !isNumerico(c03)) {
                listaInconsistencias.add(new Inconsistencia(
                        numLinha, 17, 26, "03 - Cód. Reduzido Crédito",
                        "[" + c03 + "]", "10 dígitos numéricos ou brancos", "ERRO",
                        "Contém caracteres não numéricos. Preencher com zeros à esquerda ou espaços."
                ));
            }

            // 04. Código reduzido de débito (Pos 27 a 36) - Numérico opcional
            String c04 = getSub(linha, 27, 36);
            if (!c04.trim().isEmpty() && !isNumerico(c04)) {
                listaInconsistencias.add(new Inconsistencia(
                        numLinha, 27, 36, "04 - Cód. Reduzido Débito",
                        "[" + c04 + "]", "10 dígitos numéricos ou brancos", "ERRO",
                        "Contém caracteres não numéricos. Preencher com zeros à esquerda ou espaços."
                ));
            }

            // Integridade Contábil básica da linha: ao menos Crédito ou Débito deve ser informado
            long valCred = parseLongSeguro(c03);
            long valDeb = parseLongSeguro(c04);
            if (valCred == 0 && valDeb == 0) {
                listaInconsistencias.add(new Inconsistencia(
                        numLinha, 17, 36, "Contas Contábeis (Crédito / Débito)",
                        "Ambos zerados ou vazios", "Informar conta de Crédito e/ou Débito", "ERRO",
                        "O lançamento contábil deve possuir ao menos uma conta reduzida de Crédito ou Débito."
                ));
            }

            // 05. Valor do lançamento contábil (Pos 37 a 48) - 10 int + 2 dec - PROIBIDO ponto/vírgula
            String c05 = getSub(linha, 37, 48);
            if (c05.contains(".") || c05.contains(",")) {
                listaInconsistencias.add(new Inconsistencia(
                        numLinha, 37, 48, "05 - Valor Lançamento Contábil",
                        "[" + c05 + "]", "12 dígitos numéricos SEM PONTO NEM VÍRGULA", "ERRO",
                        "PROIBIDO colocar ponto ou vírgula para indicar valor decimal no SOUL MV! Use zeros à esquerda (ex: R$ 1.500,00 = 000000150000)."
                ));
            } else if (!isNumerico(c05)) {
                listaInconsistencias.add(new Inconsistencia(
                        numLinha, 37, 48, "05 - Valor Lançamento Contábil",
                        "[" + c05 + "]", "12 dígitos numéricos maiores que zero", "ERRO",
                        "Valor não numérico ou preenchido com caracteres inválidos."
                ));
            } else {
                long valorCentavos = Long.parseLong(c05);
                if (valorCentavos <= 0) {
                    listaInconsistencias.add(new Inconsistencia(
                            numLinha, 37, 48, "05 - Valor Lançamento Contábil",
                            "[" + c05 + "]", "Valor maior que zero", "ALERTA",
                            "Valor do lançamento contábil está zerado nesta linha."
                    ));
                }

                // Acumula para validação de partidas dobradas
                if (!c01.trim().isEmpty()) {
                    GrupoPartida gp = gruposPartida.computeIfAbsent(c01.trim(), k -> new GrupoPartida(k, numLinha));
                    if (valDeb > 0) {
                        gp.totalDebitoCentavos += valorCentavos;
                        gp.countDebito++;
                    }
                    if (valCred > 0) {
                        gp.totalCreditoCentavos += valorCentavos;
                        gp.countCredito++;
                    }
                }
            }

            // 06. Código do Histórico Padrão (Pos 49 a 52) - Opcional numérico
            String c06 = getSub(linha, 49, 52);
            if (!c06.trim().isEmpty() && !isNumerico(c06)) {
                listaInconsistencias.add(new Inconsistencia(
                        numLinha, 49, 52, "06 - Cód. Histórico Padrão",
                        "[" + c06 + "]", "4 dígitos numéricos ou brancos", "ERRO",
                        "Contém caracteres não numéricos no código do histórico padrão."
                ));
            }

            // 07. Código do setor de crédito (Pos 53 a 56)
            String c07 = getSub(linha, 53, 56);
            if (!c07.trim().isEmpty() && !isNumerico(c07)) {
                listaInconsistencias.add(new Inconsistencia(
                        numLinha, 53, 56, "07 - Cód. Setor Crédito",
                        "[" + c07 + "]", "4 dígitos numéricos ou brancos", "ERRO",
                        "Contém caracteres não numéricos no setor de crédito."
                ));
            }

            // 08. Código do setor de débito (Pos 57 a 60)
            String c08 = getSub(linha, 57, 60);
            if (!c08.trim().isEmpty() && !isNumerico(c08)) {
                listaInconsistencias.add(new Inconsistencia(
                        numLinha, 57, 60, "08 - Cód. Setor Débito",
                        "[" + c08 + "]", "4 dígitos numéricos ou brancos", "ERRO",
                        "Contém caracteres não numéricos no setor de débito."
                ));
            }

            // 09. Valor do lançamento para o setor (Pos 61 a 72) - PROIBIDO ponto/vírgula
            String c09 = getSub(linha, 61, 72);
            if (!c09.trim().isEmpty()) {
                if (c09.contains(".") || c09.contains(",")) {
                    listaInconsistencias.add(new Inconsistencia(
                            numLinha, 61, 72, "09 - Valor Rateio Setor",
                            "[" + c09 + "]", "12 dígitos numéricos SEM PONTO NEM VÍRGULA", "ERRO",
                            "PROIBIDO colocar ponto ou vírgula no valor de setor! Preencha com zeros à esquerda."
                    ));
                } else if (!isNumerico(c09)) {
                    listaInconsistencias.add(new Inconsistencia(
                            numLinha, 61, 72, "09 - Valor Rateio Setor",
                            "[" + c09 + "]", "12 dígitos numéricos", "ERRO",
                            "Valor de setor contém caracteres não numéricos."
                    ));
                } else {
                    long valSetor = Long.parseLong(c09);
                    if (valSetor > 0) {
                        long setCred = parseLongSeguro(c07);
                        long setDeb = parseLongSeguro(c08);
                        if (setCred == 0 && setDeb == 0) {
                            listaInconsistencias.add(new Inconsistencia(
                                    numLinha, 53, 72, "Setor x Valor Rateio",
                                    "Valor informado mas sem código de setor", "Informar Cód. Setor Crédito ou Débito", "ERRO",
                                    "Foi informado valor para o setor (R$ " + dfMoeda.format(valSetor / 100.0) + "), porém as colunas 53-56 e 57-60 estão zeradas/em branco."
                            ));
                        }
                    }
                }
            }

            // 11. Código da Empresa Origem (Pos 133 a 136)
            String c11 = getSub(linha, 133, 136);
            String c11Trim = c11.trim();
            if (!c11Trim.isEmpty() && !isNumerico(c11Trim)) {
                listaInconsistencias.add(new Inconsistencia(
                        numLinha, 133, 136, "11 - Código Empresa Origem",
                        "[" + c11 + "]", "Código numérico da empresa (ex: 0001 ou 1)", "ERRO",
                        "Contém caracteres não numéricos no código da empresa."
                ));
            }
        }

        // Validação de Partidas Contábeis (Balanço Débito = Crédito por Partida)
        for (GrupoPartida gp : gruposPartida.values()) {
            if (gp.totalDebitoCentavos > 0 && gp.totalCreditoCentavos > 0) {
                if (gp.totalDebitoCentavos != gp.totalCreditoCentavos) {
                    listaInconsistencias.add(new Inconsistencia(
                            gp.linha, 1, 8, "Partida Desbalanceada (Conta Partida " + gp.idPartida + ")",
                            "Déb: R$ " + dfMoeda.format(gp.totalDebitoCentavos / 100.0) + " != Créd: R$ " + dfMoeda.format(gp.totalCreditoCentavos / 100.0),
                            "Débito = Crédito na mesma partida", "ERRO",
                            "A soma de débitos e créditos agrupados pelo número de partida " + gp.idPartida + " não fecha em zero. Diferença: R$ " +
                                    dfMoeda.format(Math.abs(gp.totalDebitoCentavos - gp.totalCreditoCentavos) / 100.0)
                    ));
                }
            } else if (gp.totalDebitoCentavos > 0 && gp.totalCreditoCentavos == 0) {
                listaInconsistencias.add(new Inconsistencia(
                        gp.linha, 1, 8, "Partida sem Contrapartida (Conta Partida " + gp.idPartida + ")",
                        "Apenas Débito (R$ " + dfMoeda.format(gp.totalDebitoCentavos / 100.0) + ")",
                        "Possuir contrapartida a Crédito", "ALERTA",
                        "Partida possui apenas lançamentos a débito. O SOUL MV pode rejeitar o lote caso a contrapartida não esteja definida."
                ));
            } else if (gp.totalCreditoCentavos > 0 && gp.totalDebitoCentavos == 0) {
                listaInconsistencias.add(new Inconsistencia(
                        gp.linha, 1, 8, "Partida sem Contrapartida (Conta Partida " + gp.idPartida + ")",
                        "Apenas Crédito (R$ " + dfMoeda.format(gp.totalCreditoCentavos / 100.0) + ")",
                        "Possuir contrapartida a Débito", "ALERTA",
                        "Partida possui apenas lançamentos a crédito. O SOUL MV pode rejeitar o lote caso a contrapartida não esteja definida."
                ));
            }
        }
    }

    private void atualizarResumoEstatisticas() {
        int totalLinhas = linhasArquivo.size();
        int erros = 0;
        int alertas = 0;
        Set<Integer> linhasComProblema = new HashSet<>();

        for (Inconsistencia inc : listaInconsistencias) {
            if ("ERRO".equals(inc.tipo)) erros++;
            if ("ALERTA".equals(inc.tipo)) alertas++;
            linhasComProblema.add(inc.linha);
        }

        int validas = Math.max(0, totalLinhas - linhasComProblema.size());

        lblTotalLinhas.setText("Linhas: " + totalLinhas);
        lblLinhasValidas.setText("Válidas: " + validas);
        lblTotalErros.setText("Erros: " + erros);
        lblTotalAlertas.setText("Alertas: " + alertas);

        long somaDebitoCent = 0;
        long somaCreditoCent = 0;
        for (GrupoPartida gp : gruposPartida.values()) {
            somaDebitoCent += gp.totalDebitoCentavos;
            somaCreditoCent += gp.totalCreditoCentavos;
        }

        DecimalFormat df = new DecimalFormat("#,##0.00", new DecimalFormatSymbols(new Locale("pt", "BR")));
        lblTotalDebito.setText("Total Débito: R$ " + df.format(somaDebitoCent / 100.0));
        lblTotalCredito.setText("Total Crédito: R$ " + df.format(somaCreditoCent / 100.0));

        if (erros == 0 && alertas == 0) {
            lblStatus.setText("SUCESSO: Arquivo 100% VÁLIDO conforme layout oficial SOUL MV (" + totalLinhas + " linhas analisadas).");
            lblStatus.setForeground(new Color(0, 130, 0));
        } else if (erros == 0) {
            lblStatus.setText("ATENÇÃO: Arquivo sem erros impeditivos, porém foram identificados " + alertas + " alertas.");
            lblStatus.setForeground(new Color(200, 110, 0));
        } else {
            lblStatus.setText("REPROVADO: Arquivo possui " + erros + " erro(s) e " + alertas + " alerta(s). Verifique a tabela.");
            lblStatus.setForeground(new Color(200, 20, 20));
        }
    }

    private void exibirDetalheLinha() {
        int selectedRow = tabelaErros.getSelectedRow();
        if (selectedRow == -1) return;
        int modelRow = tabelaErros.convertRowIndexToModel(selectedRow);

        Inconsistencia inc = listaInconsistencias.get(modelRow);
        int numLinha = inc.linha;
        String linhaTexto = (numLinha > 0 && numLinha <= linhasArquivo.size()) ? linhasArquivo.get(numLinha - 1) : "";

        StringBuilder sb = new StringBuilder();
        sb.append("DETALHES DA INCONSISTÊNCIA CONTÁBIL:\n");
        sb.append("----------------------------------------------------------------------------------------------------\n");
        sb.append("Linha do Arquivo: ").append(inc.linha).append("\n");
        sb.append("Posição do Campo: ").append(inc.getPosicaoFormatada()).append("\n");
        sb.append("Nome do Campo:    ").append(inc.campo).append("\n");
        sb.append("Gravidade:        ").append(inc.tipo).append("\n");
        sb.append("Valor Encontrado: ").append(inc.valorEncontrado).append("\n");
        sb.append("Valor Esperado:   ").append(inc.valorEsperado).append("\n\n");
        sb.append("Orientação Técnica:\n").append(inc.detalhe).append("\n\n");
        sb.append("Conteúdo Real da Linha no Arquivo (136 posições):\n");
        sb.append("----------------------------------------------------------------------------------------------------\n");
        sb.append(linhaTexto).append("\n");
        sb.append("----------------------------------------------------------------------------------------------------\n");
        sb.append("Tamanho Real Lido: ").append(linhaTexto.length()).append(" caracteres\n");

        JTextArea ta = new JTextArea(sb.toString(), 16, 75);
        ta.setFont(new Font("Consolas", Font.PLAIN, 12));
        ta.setEditable(false);
        ta.setCaretPosition(0);

        JOptionPane.showMessageDialog(this, new JScrollPane(ta), "Inconsistência na Linha " + inc.linha,
                "ERRO".equals(inc.tipo) ? JOptionPane.ERROR_MESSAGE : JOptionPane.WARNING_MESSAGE);
    }

    private void exibirEstruturaLayout() {
        String msg = "LAYOUT OFICIAL DE IMPORTAÇÃO DE FOLHA DE PAGAMENTO (136 POSIÇÕES - SOUL MV)\n\n" +
                "Item | Campo                                    | Tipo        | Tam | Posição\n" +
                "-----+------------------------------------------+-------------+-----+---------\n" +
                " 01  | Número de identificação da conta partida | Numérico    | 08  | 001-008\n" +
                " 02  | Data da contabilização (DDMMAAAA)        | Data        | 08  | 009-016\n" +
                " 03  | Código reduzido de crédito               | Numérico    | 10  | 017-026\n" +
                " 04  | Código reduzido de débito                | Numérico    | 10  | 027-036\n" +
                " 05  | Valor do lançamento contábil             | Numérico    | 12  | 037-048 (SEM PONTO!)\n" +
                " 06  | Código do Histórico Padrão               | Numérico    | 04  | 049-052\n" +
                " 07  | Código do setor de crédito               | Numérico    | 04  | 053-056\n" +
                " 08  | Código do setor de débito                | Numérico    | 04  | 057-060\n" +
                " 09  | Valor do lançamento para o setor         | Numérico    | 12  | 061-072 (SEM PONTO!)\n" +
                " 10  | Descrição / Complemento                  | Alfanumérico| 60  | 073-132\n" +
                " 11  | Código da Empresa Origem                 | Numérico    | 04  | 133-136\n\n" +
                "EXEMPLOS PRÁTICOS:\n" +
                "Exemplo 1 (1 Débito para 1 Crédito com setor):\n" +
                "00000001310120260000001001          0000001500000001    0005000000150000PAGTO SALARIOS JANEIRO 2026                 0001\n" +
                "0000000131012026          000000200200000015000000010005    000000150000PAGTO SALARIOS JANEIRO 2026                 0001\n\n" +
                "Exemplo 2 (1 Débito para vários Créditos):\n" +
                "00000002310120260000001001          0000003000000002    0005000000300000PROVISAO SALARIOS MATRIZ                    0001\n" +
                "0000000231012026          000000200200000020000000020005    000000200000PROVISAO SALARIOS LIQUIDO                   0001\n" +
                "0000000231012026          000000200300000010000000020005    000000100000PROVISAO INSS RETIDO                        0001";

        JTextArea ta = new JTextArea(msg, 24, 85);
        ta.setFont(new Font("Consolas", Font.PLAIN, 12));
        ta.setEditable(false);
        ta.setCaretPosition(0);

        JOptionPane.showMessageDialog(this, new JScrollPane(ta), "Estrutura do Layout de Importação", JOptionPane.INFORMATION_MESSAGE);
    }

    private void gerarArquivoExemplo() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Salvar Arquivo de Exemplo Oficial (136 posições)");
        fc.setSelectedFile(new File("exemplo_layout_folha_136.txt"));
        fc.setFileFilter(new FileNameExtensionFilter("Arquivo Texto (*.txt)", "txt"));

        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File dest = fc.getSelectedFile();
            try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(dest), "ISO-8859-1"))) {
                pw.println("00000001310120260000001001          0000001500000001    0005000000150000PAGTO SALARIOS JANEIRO 2026                 0001");
                pw.println("0000000131012026          000000200200000015000000010005    000000150000PAGTO SALARIOS JANEIRO 2026                 0001");
                pw.println("00000002310120260000001001          0000003000000002    0005000000300000PROVISAO SALARIOS MATRIZ                    0001");
                pw.println("0000000231012026          000000200200000020000000020005    000000200000PROVISAO SALARIOS LIQUIDO                   0001");
                pw.println("0000000231012026          000000200300000010000000020005    000000100000PROVISAO INSS RETIDO                        0001");
                int resp = JOptionPane.showConfirmDialog(this,
                        "Arquivo de exemplo gerado com sucesso em:\n" + dest.getAbsolutePath() + "\n\nDeseja abrir o arquivo agora?",
                        "Arquivo de Exemplo Gerado", JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE);
                if (resp == JOptionPane.YES_OPTION) {
                    try {
                        Desktop.getDesktop().open(dest);
                    } catch (Exception exOpen) {
                        JOptionPane.showMessageDialog(this, "Não foi possível abrir automaticamente: " + exOpen.getMessage(), "Aviso", JOptionPane.WARNING_MESSAGE);
                    }
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Erro ao gerar arquivo de exemplo: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    
    private void abrirDashboardAmigavel() {
        if (linhasArquivo.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Nenhum arquivo validado para exibir o dashboard.", "Aviso", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        int totalLinhas = linhasArquivo.size();
        int erros = 0;
        int alertas = 0;
        Set<Integer> linhasComProblema = new HashSet<>();

        for (Inconsistencia inc : listaInconsistencias) {
            if ("ERRO".equals(inc.tipo)) erros++;
            if ("ALERTA".equals(inc.tipo)) alertas++;
            linhasComProblema.add(inc.linha);
        }
        int validas = Math.max(0, totalLinhas - linhasComProblema.size());

        long somaDebitoCent = 0;
        long somaCreditoCent = 0;
        for (GrupoPartida gp : gruposPartida.values()) {
            somaDebitoCent += gp.totalDebitoCentavos;
            somaCreditoCent += gp.totalCreditoCentavos;
        }

        Frame parentFrame = (Frame) SwingUtilities.getWindowAncestor(this);
        ModalDashboardContabil modal = new ModalDashboardContabil(
                parentFrame, totalLinhas, validas, erros, alertas,
                somaDebitoCent, somaCreditoCent, listaInconsistencias, linhasArquivo
        );
        modal.setVisible(true);
    }

    private void copiarParaClipboard() {
        if (listaInconsistencias.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Não há inconsistências na tabela para copiar.", "Aviso", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        StringBuilder sb = new StringBuilder();
        sb.append("Linha\tPosição\tCampo\tTipo\tValor Encontrado\tValor Esperado\tRegra / Detalhes\n");
        for (Inconsistencia inc : listaInconsistencias) {
            sb.append(inc.linha).append("\t")
                    .append(inc.getPosicaoFormatada()).append("\t")
                    .append(inc.campo).append("\t")
                    .append(inc.tipo).append("\t")
                    .append(inc.valorEncontrado).append("\t")
                    .append(inc.valorEsperado).append("\t")
                    .append(inc.detalhe).append("\n");
        }

        StringSelection sel = new StringSelection(sb.toString());
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(sel, null);
        JOptionPane.showMessageDialog(this, "Tabela copiada com sucesso para a Área de Transferência!", "Sucesso", JOptionPane.INFORMATION_MESSAGE);
    }

    private void exportarRelatorioTxt() {
        if (listaInconsistencias.isEmpty() && linhasArquivo.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Nenhum arquivo validado para exportação.", "Aviso", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Salvar Relatório de Inconsistências (TXT)");
        fc.setSelectedFile(new File("Relatorio_Importacao_Contabil_" + new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()) + ".txt"));
        fc.setFileFilter(new FileNameExtensionFilter("Arquivo Texto (*.txt)", "txt"));

        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File dest = fc.getSelectedFile();
            if (!dest.getName().toLowerCase().endsWith(".txt")) {
                dest = new File(dest.getAbsolutePath() + ".txt");
            }

            try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(dest), "UTF-8"))) {
                pw.println("====================================================================================================");
                pw.println("RELATÓRIO DE AUDITORIA DE IMPORTAÇÃO CONTÁBIL - SOUL MV");
                pw.println("Arquivo Analisado : " + txtArquivo.getText());
                pw.println("Layout / Módulo   : " + cbLayout.getSelectedItem());
                pw.println("Data da Auditoria : " + new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date()));
                pw.println("Total de Linhas   : " + linhasArquivo.size());
                pw.println("Inconsistências   : " + listaInconsistencias.size());
                pw.println("Total Débito      : " + lblTotalDebito.getText());
                pw.println("Total Crédito     : " + lblTotalCredito.getText());
                pw.println("Idealizado por    : Erick Farias | SOUL MV");
                pw.println("====================================================================================================");
                pw.println();

                for (Inconsistencia inc : listaInconsistencias) {
                    pw.printf("[%s] Linha %-4d | Posição: %-8s | Campo: %-32s%n",
                            inc.tipo, inc.linha, inc.getPosicaoFormatada(), inc.campo);
                    pw.printf("       Encontrado: %s%n", inc.valorEncontrado);
                    pw.printf("       Esperado  : %s%n", inc.valorEsperado);
                    if (inc.detalhe != null && !inc.detalhe.isEmpty()) {
                        pw.printf("       Regra     : %s%n", inc.detalhe);
                    }
                    pw.println("----------------------------------------------------------------------------------------------------");
                }
                JOptionPane.showMessageDialog(this, "Relatório TXT salvo com sucesso em:\n" + dest.getAbsolutePath(), "Sucesso", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Erro ao salvar relatório: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void exportarCsv() {
        if (listaInconsistencias.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Nenhuma inconsistência para exportar.", "Aviso", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Salvar Inconsistências em CSV");
        fc.setSelectedFile(new File("Inconsistencias_Importacao_" + new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()) + ".csv"));
        fc.setFileFilter(new FileNameExtensionFilter("Arquivo CSV (*.csv)", "csv"));

        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File dest = fc.getSelectedFile();
            if (!dest.getName().toLowerCase().endsWith(".csv")) {
                dest = new File(dest.getAbsolutePath() + ".csv");
            }

            try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(dest), "ISO-8859-1"))) {
                pw.println("Linha;Posicao;Campo;Tipo;ValorEncontrado;ValorEsperado;RegraDetalhe");
                for (Inconsistencia inc : listaInconsistencias) {
                    pw.printf("%d;\"%s\";\"%s\";\"%s\";\"%s\";\"%s\";\"%s\"%n",
                            inc.linha,
                            inc.getPosicaoFormatada(),
                            inc.campo.replace("\"", "\"\""),
                            inc.tipo,
                            inc.valorEncontrado.replace("\"", "\"\""),
                            inc.valorEsperado.replace("\"", "\"\""),
                            inc.detalhe.replace("\"", "\"\"")
                    );
                }
                JOptionPane.showMessageDialog(this, "Arquivo CSV gerado com sucesso em:\n" + dest.getAbsolutePath(), "Sucesso", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Erro ao salvar CSV: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static String getSub(String s, int de, int ate) {
        if (s == null) return "";
        int start = Math.max(0, de - 1);
        int end = Math.min(s.length(), ate);
        if (start >= end) return "";
        return s.substring(start, end);
    }

    private static boolean isNumerico(String s) {
        if (s == null || s.trim().isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            if (!Character.isDigit(s.charAt(i))) return false;
        }
        return true;
    }

    private static long parseLongSeguro(String s) {
        if (s == null || s.trim().isEmpty()) return 0;
        try {
            return Long.parseLong(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static boolean validarData(String ddmmaaaa) {
        if (ddmmaaaa == null || ddmmaaaa.length() != 8 || !isNumerico(ddmmaaaa)) return false;
        try {
            int d = Integer.parseInt(ddmmaaaa.substring(0, 2));
            int m = Integer.parseInt(ddmmaaaa.substring(2, 4));
            int a = Integer.parseInt(ddmmaaaa.substring(4, 8));
            if (m < 1 || m > 12 || d < 1 || d > 31 || a < 1980 || a > 2100) return false;
            Calendar cal = Calendar.getInstance();
            cal.setLenient(false);
            cal.set(a, m - 1, d);
            cal.getTime();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public void carregarLinhasParaValidacao(List<String> linhas) {
        this.linhasArquivo.clear();
        this.linhasArquivo.addAll(linhas);
        this.listaInconsistencias.clear();
        this.gruposPartida.clear();
        validarLayoutFolha();
    }

    public List<Inconsistencia> getListaInconsistencias() {
        return new ArrayList<>(this.listaInconsistencias);
    }

    public long getTotalDebitoCentavos() {
        long soma = 0;
        for (GrupoPartida gp : gruposPartida.values()) {
            soma += gp.totalDebitoCentavos;
        }
        return soma;
    }

    public long getTotalCreditoCentavos() {
        long soma = 0;
        for (GrupoPartida gp : gruposPartida.values()) {
            soma += gp.totalCreditoCentavos;
        }
        return soma;
    }

}
