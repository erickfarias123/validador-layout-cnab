import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;
import java.util.List;

public class ModalRaioXCnab extends JDialog {

    public static class CampoDecodificado {
        public final String pos;
        public final String nome;
        public final String valorBruto;
        public final String valorFormatado;
        public final String regra;

        public CampoDecodificado(String pos, String nome, String valorBruto, String valorFormatado, String regra) {
            this.pos = pos;
            this.nome = nome;
            this.valorBruto = valorBruto;
            this.valorFormatado = valorFormatado;
            this.regra = regra;
        }
    }

    public ModalRaioXCnab(Frame parent, int numLinha, String linhaRaw, String bancoNome) {
        super(parent, "🔍 Raio-X & Tradutor do Registro CNAB — Linha " + numLinha, true);
        setSize(920, 620);
        setLocationRelativeTo(parent);
        setResizable(true);

        JPanel p = new JPanel(new BorderLayout(12, 12));
        p.setBackground(TemaSoulHtml5.BG_APP);
        p.setBorder(new EmptyBorder(14, 16, 14, 16));
        setContentPane(p);

        // Header Superior
        TemaSoulHtml5.HeroHeaderPanel pHeader = new TemaSoulHtml5.HeroHeaderPanel();
        pHeader.setLayout(new BorderLayout(8, 4));
        pHeader.setBorder(new EmptyBorder(12, 16, 12, 16));

        String tipoSeg = identificarTipoRegistro(linhaRaw);
        JLabel lblTitulo = new JLabel("Linha " + numLinha + ": " + tipoSeg);
        lblTitulo.setFont(new Font("Segoe UI", Font.BOLD, 15));
        lblTitulo.setForeground(Color.WHITE);

        JLabel lblSub = new JLabel("Banco: " + bancoNome + "  •  Total de Colunas: " + linhaRaw.length() + " posições");
        lblSub.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        lblSub.setForeground(new Color(220, 235, 255));

        pHeader.add(lblTitulo, BorderLayout.NORTH);
        pHeader.add(lblSub, BorderLayout.SOUTH);
        p.add(pHeader, BorderLayout.NORTH);

        // Centro: Split com Linha Bruta e Tabela de Campos Decodificados
        JPanel pCenter = new JPanel(new BorderLayout(0, 10));
        pCenter.setOpaque(false);

        // Card da Linha Bruta
        TemaSoulHtml5.CardPanel pRaw = new TemaSoulHtml5.CardPanel(10, Color.WHITE, TemaSoulHtml5.CARD_BORDER);
        pRaw.setLayout(new BorderLayout(6, 4));
        pRaw.setBorder(new EmptyBorder(8, 12, 8, 12));

        JLabel lblRawTit = new JLabel("Conteúdo Físico Bruto do Arquivo:");
        lblRawTit.setFont(TemaSoulHtml5.FONT_CORPO_BOLD);
        lblRawTit.setForeground(TemaSoulHtml5.TEXTO_TITULO);
        pRaw.add(lblRawTit, BorderLayout.NORTH);

        JTextField txtRaw = new JTextField(linhaRaw);
        txtRaw.setFont(new Font("Consolas", Font.PLAIN, 12));
        txtRaw.setEditable(false);
        txtRaw.setBackground(new Color(245, 248, 252));
        txtRaw.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(TemaSoulHtml5.CARD_BORDER, 1),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));
        pRaw.add(txtRaw, BorderLayout.CENTER);
        pCenter.add(pRaw, BorderLayout.NORTH);

        // Tabela com os campos decodificados
        List<CampoDecodificado> campos = decodificarLinha(linhaRaw);
        String[] cols = {"Posição", "Nome do Campo", "Valor Bruto", "Tradução / Conteúdo Formatado", "Regra / Significado Oficial"};
        DefaultTableModel model = new DefaultTableModel(cols, 0) {
            public boolean isCellEditable(int r, int c) { return false; }
        };

        for (CampoDecodificado cd : campos) {
            model.addRow(new Object[]{cd.pos, cd.nome, cd.valorBruto, cd.valorFormatado, cd.regra});
        }

        JTable table = new JTable(model);
        TemaSoulHtml5.estilizarTabelaHtml5(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(75);
        table.getColumnModel().getColumn(0).setMaxWidth(85);
        table.getColumnModel().getColumn(1).setPreferredWidth(170);
        table.getColumnModel().getColumn(2).setPreferredWidth(130);
        table.getColumnModel().getColumn(3).setPreferredWidth(260);
        table.getColumnModel().getColumn(4).setPreferredWidth(240);

        TemaSoulHtml5.CardPanel pTableCard = new TemaSoulHtml5.CardPanel(10, Color.WHITE, TemaSoulHtml5.CARD_BORDER);
        pTableCard.setLayout(new BorderLayout());
        pTableCard.setBorder(new EmptyBorder(6, 6, 6, 6));
        pTableCard.add(new JScrollPane(table), BorderLayout.CENTER);

        pCenter.add(pTableCard, BorderLayout.CENTER);
        p.add(pCenter, BorderLayout.CENTER);

        // Rodapé
        JPanel pBot = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
        pBot.setOpaque(false);
        JButton btnFechar = TemaSoulHtml5.criarBotaoPrimario("Fechar Tradutor", null);
        btnFechar.setPreferredSize(new Dimension(150, 30));
        btnFechar.addActionListener(e -> dispose());
        pBot.add(btnFechar);
        p.add(pBot, BorderLayout.SOUTH);
    }

    private static String getSub(String s, int de, int ate) {
        if (s == null) return "";
        int start = Math.max(0, de - 1);
        int end = Math.min(s.length(), ate);
        if (start >= end) return "";
        return s.substring(start, end);
    }

    private static String identificarTipoRegistro(String l) {
        if (l.length() < 14) return "Registro Indefinido";
        String tp = getSub(l, 8, 8);
        if ("0".equals(tp)) return "Header de Arquivo (Início da Remessa)";
        if ("1".equals(tp)) return "Header de Lote";
        if ("3".equals(tp)) {
            String seg = getSub(l, 14, 14);
            return "Segmento " + seg + " (Detalhe do Pagamento)";
        }
        if ("5".equals(tp)) return "Trailer de Lote (Fechamento do Lote)";
        if ("9".equals(tp)) return "Trailer de Arquivo (Fechamento Geral)";
        return "Registro Tipo " + tp;
    }

    public static List<CampoDecodificado> decodificarLinha(String l) {
        List<CampoDecodificado> list = new ArrayList<>();
        if (l == null || l.isEmpty()) return list;

        String tp = getSub(l, 8, 8);
        list.add(new CampoDecodificado("001-003", "Código do Banco", getSub(l, 1, 3), traduzirBanco(getSub(l, 1, 3)), "Código compensação BACEN"));
        list.add(new CampoDecodificado("004-007", "Lote de Serviço", getSub(l, 4, 7), "Lote " + getSub(l, 4, 7), "Identificador do lote de pagamentos"));
        list.add(new CampoDecodificado("008-008", "Tipo de Registro", tp, traduzirTipoReg(tp), "0=Header Arq, 1=Header Lote, 3=Detalhe, 5=Trailer Lote, 9=Trailer Arq"));

        // Segmento 3 - Detalhes
        if ("3".equals(tp)) {
            String seg = getSub(l, 14, 14);
            list.add(new CampoDecodificado("009-013", "Nº Sequencial Registro", getSub(l, 9, 13), "#" + getSub(l, 9, 13).trim(), "Sequencial das linhas do lote"));
            list.add(new CampoDecodificado("014-014", "Código do Segmento", seg, "Segmento " + seg, "Segmento de liquidação do registro"));

            if ("A".equals(seg)) {
                list.add(new CampoDecodificado("015-017", "Tipo de Movimento", getSub(l, 15, 17), traduzirMovimento(getSub(l, 15, 17)), "000=Inclusão, 009=Exclusão"));
                list.add(new CampoDecodificado("018-020", "Câmara Compensação", getSub(l, 18, 20), traduzirCamara(getSub(l, 18, 20)), "018=TED, 700=DOC, 000=Crédito em Conta, 009=PIX"));
                list.add(new CampoDecodificado("021-023", "Banco Favorecido", getSub(l, 21, 23), traduzirBanco(getSub(l, 21, 23)), "Destino do pagamento"));
                list.add(new CampoDecodificado("024-029", "Agência Favorecido", getSub(l, 24, 29), "Ag: " + getSub(l, 24, 28) + "-" + getSub(l, 29, 29), "Agência com dígito verificador"));
                list.add(new CampoDecodificado("030-042", "Conta Corrente", getSub(l, 30, 42), "CC: " + getSub(l, 30, 41) + "-" + getSub(l, 42, 42), "Conta favorecido com dígito"));
                list.add(new CampoDecodificado("044-073", "Nome do Favorecido", getSub(l, 44, 73), getSub(l, 44, 73).trim(), "Pessoa Física ou Jurídica a receber"));
                list.add(new CampoDecodificado("074-093", "Seu Número (ERP MV)", getSub(l, 74, 93), getSub(l, 74, 93).trim(), "Número do documento / lançamento no ERP"));
                list.add(new CampoDecodificado("094-101", "Data de Pagamento", getSub(l, 94, 101), formatarData(getSub(l, 94, 101)), "Data agendada da liquidação"));
                list.add(new CampoDecodificado("120-134", "Valor do Pagamento", getSub(l, 120, 134), formatarMoeda(getSub(l, 120, 134)), "Valor em Reais (com 2 casas decimais)"));
            } else if ("B".equals(seg)) {
                String tpInsc = getSub(l, 18, 18);
                list.add(new CampoDecodificado("018-018", "Tipo Inscrição Favorecido", tpInsc, "1".equals(tpInsc) ? "CPF (Pessoa Física)" : "CNPJ (Pessoa Jurídica)", "1=CPF, 2=CNPJ"));
                list.add(new CampoDecodificado("019-032", "CPF / CNPJ Favorecido", getSub(l, 19, 32), formatarCpfCnpj(getSub(l, 19, 32), tpInsc), "Documento da Receita Federal"));
                list.add(new CampoDecodificado("033-062", "Endereço Favorecido", getSub(l, 33, 62), getSub(l, 33, 62).trim(), "Logradouro"));
                list.add(new CampoDecodificado("068-127", "Informação 11 (Chave PIX / Compl)", getSub(l, 68, 127), getSub(l, 68, 127).trim(), "Chave PIX, e-mail, celular ou complemento"));
                list.add(new CampoDecodificado("128-135", "Data Vencimento", getSub(l, 128, 135), formatarData(getSub(l, 128, 135)), "Vencimento do título"));
            } else if ("J".equals(seg)) {
                String id52 = getSub(l, 18, 19);
                if ("52".equals(id52)) {
                    list.add(new CampoDecodificado("018-019", "Identificação Registro", id52, "Sub-segmento J-52 (PIX / CIP)", "Complemento de boleto registrado e PIX"));
                    list.add(new CampoDecodificado("021-035", "CPF/CNPJ Sacado (Devedor)", getSub(l, 21, 35), getSub(l, 21, 35).trim(), "Documento de quem está pagando"));
                    list.add(new CampoDecodificado("077-091", "CPF/CNPJ Cedente (Beneficiário)", getSub(l, 77, 91), getSub(l, 77, 91).trim(), "Documento do emissor do boleto"));
                } else {
                    list.add(new CampoDecodificado("018-061", "Código de Barras Boleto", getSub(l, 18, 61), getSub(l, 18, 61), "44 posições numéricas do código de barras"));
                    list.add(new CampoDecodificado("062-091", "Nome do Beneficiário", getSub(l, 62, 91), getSub(l, 62, 91).trim(), "Emissor do boleto"));
                    list.add(new CampoDecodificado("092-099", "Data Vencimento", getSub(l, 92, 99), formatarData(getSub(l, 92, 99)), "Vencimento impresso no boleto"));
                    list.add(new CampoDecodificado("100-114", "Valor do Título", getSub(l, 100, 114), formatarMoeda(getSub(l, 100, 114)), "Valor nominal do documento"));
                    list.add(new CampoDecodificado("145-152", "Data Pagamento", getSub(l, 145, 152), formatarData(getSub(l, 145, 152)), "Data agendada"));
                    list.add(new CampoDecodificado("153-167", "Valor a Pagar", getSub(l, 153, 167), formatarMoeda(getSub(l, 153, 167)), "Valor final debitado"));
                }
            } else if ("O".equals(seg)) {
                list.add(new CampoDecodificado("018-065", "Código de Barras Concessionária", getSub(l, 18, 65), getSub(l, 18, 65), "48 posições (Água, Energia, Gás, Tributos)"));
                list.add(new CampoDecodificado("066-095", "Nome Concessionária / Órgão", getSub(l, 66, 95), getSub(l, 66, 95).trim(), "Nome da concessionária pública"));
                list.add(new CampoDecodificado("096-103", "Data Vencimento", getSub(l, 96, 103), formatarData(getSub(l, 96, 103)), "Vencimento da fatura"));
                list.add(new CampoDecodificado("122-136", "Valor a Pagar", getSub(l, 122, 136), formatarMoeda(getSub(l, 122, 136)), "Valor em centavos"));
                list.add(new CampoDecodificado("137-144", "Data Pagamento", getSub(l, 137, 144), formatarData(getSub(l, 137, 144)), "Data agendada"));
            }
        } else if ("0".equals(tp)) {
            list.add(new CampoDecodificado("018-032", "CNPJ da Empresa Pagadora", getSub(l, 18, 32), formatarCpfCnpj(getSub(l, 18, 32), "2"), "CNPJ titular da conta no ERP"));
            list.add(new CampoDecodificado("033-052", "Código Convênio / Contrato", getSub(l, 33, 52), getSub(l, 33, 52).trim(), "Número do convênio bancário cadastrado"));
            list.add(new CampoDecodificado("073-102", "Nome da Empresa", getSub(l, 73, 102), getSub(l, 73, 102).trim(), "Razão social cadastrada no banco"));
            list.add(new CampoDecodificado("103-132", "Nome do Banco", getSub(l, 103, 132), getSub(l, 103, 132).trim(), "Instituição financeira"));
            list.add(new CampoDecodificado("144-151", "Data de Geração do Arquivo", getSub(l, 144, 151), formatarData(getSub(l, 144, 151)), "Data em que o ERP gerou a remessa"));
            list.add(new CampoDecodificado("152-157", "Hora de Geração", getSub(l, 152, 157), formatarHora(getSub(l, 152, 157)), "Hora/min/seg de geração"));
            list.add(new CampoDecodificado("158-163", "Nº Sequencial Remessa (NSA)", getSub(l, 158, 163), "#" + getSub(l, 158, 163).trim(), "Número do arquivo para o banco"));
        } else if ("5".equals(tp)) {
            list.add(new CampoDecodificado("018-023", "Qtd. Registros do Lote", getSub(l, 18, 23), getSub(l, 18, 23) + " linhas", "Total de linhas físicas neste lote"));
            list.add(new CampoDecodificado("024-041", "Valor Total do Lote", getSub(l, 24, 41), formatarMoeda(getSub(l, 24, 41)), "Somatória dos pagamentos do lote"));
        } else if ("9".equals(tp)) {
            list.add(new CampoDecodificado("018-023", "Qtd. de Lotes no Arquivo", getSub(l, 18, 23), getSub(l, 18, 23) + " lotes", "Quantidade de lotes contidos na remessa"));
            list.add(new CampoDecodificado("024-029", "Qtd. Total de Linhas", getSub(l, 24, 29), getSub(l, 24, 29) + " linhas", "Total geral de registros"));
        }

        return list;
    }

    private static String traduzirBanco(String cod) {
        if ("001".equals(cod)) return "Banco do Brasil (001)";
        if ("104".equals(cod)) return "Caixa Econômica (104)";
        if ("341".equals(cod)) return "Itaú Unibanco (341)";
        if ("237".equals(cod)) return "Bradesco (237)";
        if ("033".equals(cod)) return "Santander (033)";
        if ("756".equals(cod)) return "Sicoob (756)";
        if ("748".equals(cod)) return "Sicredi (748)";
        return "Banco Código " + cod;
    }

    private static String traduzirTipoReg(String tp) {
        if ("0".equals(tp)) return "0 - Header de Arquivo";
        if ("1".equals(tp)) return "1 - Header de Lote";
        if ("3".equals(tp)) return "3 - Detalhe de Pagamento / Título";
        if ("5".equals(tp)) return "5 - Trailer de Lote";
        if ("9".equals(tp)) return "9 - Trailer de Arquivo";
        return tp;
    }

    private static String traduzirMovimento(String cod) {
        if ("000".equals(cod)) return "000 - Inclusão de Pagamento";
        if ("009".equals(cod)) return "009 - Exclusão de Pagamento";
        return cod;
    }

    private static String traduzirCamara(String cod) {
        if ("018".equals(cod)) return "018 - TED (Transferência Eletrônica)";
        if ("700".equals(cod)) return "700 - DOC";
        if ("000".equals(cod)) return "000 - Crédito em Conta Corrente/Poupança";
        if ("009".equals(cod) || "045".equals(cod)) return cod + " - PIX (Transferência Instantânea)";
        return cod;
    }

    private static String formatarData(String s) {
        if (s == null || s.length() != 8) return s;
        return s.substring(0, 2) + "/" + s.substring(2, 4) + "/" + s.substring(4, 8);
    }

    private static String formatarHora(String s) {
        if (s == null || s.length() != 6) return s;
        return s.substring(0, 2) + ":" + s.substring(2, 4) + ":" + s.substring(4, 6);
    }

    private static String formatarMoeda(String s) {
        try {
            long cent = Long.parseLong(s.trim());
            DecimalFormat df = new DecimalFormat("#,##0.00", new DecimalFormatSymbols(new Locale("pt", "BR")));
            return "R$ " + df.format(cent / 100.0);
        } catch (Exception e) {
            return s;
        }
    }

    private static String formatarCpfCnpj(String doc, String tp) {
        String num = doc.trim();
        if ("1".equals(tp) && num.length() >= 11) {
            String c = num.substring(num.length() - 11);
            return c.substring(0, 3) + "." + c.substring(3, 6) + "." + c.substring(6, 9) + "-" + c.substring(9, 11);
        } else if (num.length() >= 14) {
            String c = num.substring(num.length() - 14);
            return c.substring(0, 2) + "." + c.substring(2, 5) + "." + c.substring(5, 8) + "/" + c.substring(8, 12) + "-" + c.substring(12, 14);
        }
        return num;
    }
}
