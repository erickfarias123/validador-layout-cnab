import java.util.*;

public class DetectorPagamentosDuplicados {

    public static class ChavePagamento {
        public final int linha;
        public final String tipoPagto; // "PIX", "TED/CC", "BOLETO", "CONCESSIONARIA"
        public final String identificador; // Chave PIX, Código de barras ou Favorecido
        public final String favorecido;
        public final double valor;
        public final String dataVencPgto;
        public final String linhaRaw;

        public ChavePagamento(int linha, String tipoPagto, String identificador, String favorecido, double valor, String dataVencPgto, String linhaRaw) {
            this.linha = linha;
            this.tipoPagto = tipoPagto;
            this.identificador = identificador != null ? identificador.trim() : "";
            this.favorecido = favorecido != null ? favorecido.trim() : "";
            this.valor = valor;
            this.dataVencPgto = dataVencPgto != null ? dataVencPgto.trim() : "";
            this.linhaRaw = linhaRaw;
        }

        public String getChaveExata() {
            if (!identificador.isEmpty() && identificador.length() > 5) {
                return tipoPagto + "|" + identificador + "|" + String.format(Locale.US, "%.2f", valor);
            }
            return tipoPagto + "|" + favorecido.toUpperCase() + "|" + String.format(Locale.US, "%.2f", valor) + "|" + dataVencPgto;
        }
    }

    public static List<ValidadorCnabApp.Inconsistencia> detectarDuplicidades(List<String> linhas) {
        List<ValidadorCnabApp.Inconsistencia> alertas = new ArrayList<>();
        if (linhas == null || linhas.isEmpty()) return alertas;

        Map<String, ChavePagamento> mapaPagamentos = new HashMap<>();

        for (int i = 0; i < linhas.size(); i++) {
            String l = linhas.get(i);
            int numLinha = i + 1;
            if (l.length() < 15) continue;

            String tp = getSub(l, 8, 8);
            if (!"3".equals(tp)) continue;

            String seg = getSub(l, 14, 14);

            // Segmento A - Crédito em Conta / TED / PIX
            if ("A".equals(seg)) {
                String camara = getSub(l, 18, 20);
                String fav = getSub(l, 44, 73).trim();
                String dtPg = getSub(l, 94, 101);
                String vlStr = getSub(l, 120, 134);
                double vl = 0;
                try { vl = Long.parseLong(vlStr.trim()) / 100.0; } catch (Exception ignored) {}

                String bco = getSub(l, 21, 23);
                String ag = getSub(l, 24, 28);
                String cc = getSub(l, 30, 41);
                String contaId = bco + "-" + ag + "-" + cc;

                String tipo = ("009".equals(camara) || "045".equals(camara)) ? "PIX" : "TED/CC";
                ChavePagamento cp = new ChavePagamento(numLinha, tipo, contaId, fav, vl, dtPg, l);
                String k = cp.getChaveExata();

                if (mapaPagamentos.containsKey(k)) {
                    ChavePagamento anterior = mapaPagamentos.get(k);
                    alertas.add(new ValidadorCnabApp.Inconsistencia(
                            numLinha, "Segmento A", "120-134", "Possível Pagamento Duplicado no Lote",
                            String.format("R$ %.2f para %s", vl, trunc(fav, 25)),
                            "Verificar com a Tesouraria se este pagamento não foi lançado em duplicidade.",
                            "ALERTA",
                            String.format("Pagamento IDÊNTICO detectado anteriormente na LINHA %d (Mesma conta, mesmo favorecido e mesmo valor de R$ %.2f).", anterior.linha, vl)
                    ));
                } else {
                    mapaPagamentos.put(k, cp);
                }
            }

            // Segmento J - Boletos
            else if ("J".equals(seg)) {
                String id52 = getSub(l, 18, 19);
                if (!"52".equals(id52)) {
                    String barra = getSub(l, 18, 61).trim();
                    String vlStr = getSub(l, 153, 167);
                    double vl = 0;
                    try { vl = Long.parseLong(vlStr.trim()) / 100.0; } catch (Exception ignored) {}
                    String fav = getSub(l, 62, 91).trim();

                    ChavePagamento cp = new ChavePagamento(numLinha, "BOLETO", barra, fav, vl, "", l);
                    String k = cp.getChaveExata();

                    if (mapaPagamentos.containsKey(k)) {
                        ChavePagamento anterior = mapaPagamentos.get(k);
                        alertas.add(new ValidadorCnabApp.Inconsistencia(
                                numLinha, "Segmento J", "018-061", "Boleto Duplicado no Mesmo Arquivo",
                                "Código de Barras Idêntico",
                                "Verificar se o mesmo boleto não foi faturado 2 vezes no Contas a Pagar.",
                                "ALERTA",
                                String.format("O mesmo código de barras já consta para pagamento na LINHA %d no valor de R$ %.2f.", anterior.linha, vl)
                        ));
                    } else {
                        mapaPagamentos.put(k, cp);
                    }
                }
            }

            // Segmento O - Concessionárias
            else if ("O".equals(seg)) {
                String barraO = getSub(l, 18, 65).trim();
                String vlStr = getSub(l, 122, 136);
                double vl = 0;
                try { vl = Long.parseLong(vlStr.trim()) / 100.0; } catch (Exception ignored) {}
                String fav = getSub(l, 66, 95).trim();

                ChavePagamento cp = new ChavePagamento(numLinha, "CONCESSIONARIA", barraO, fav, vl, "", l);
                String k = cp.getChaveExata();

                if (mapaPagamentos.containsKey(k)) {
                    ChavePagamento anterior = mapaPagamentos.get(k);
                    alertas.add(new ValidadorCnabApp.Inconsistencia(
                            numLinha, "Segmento O", "018-065", "Fatura de Concessionária Duplicada",
                            "Código de Barras Idêntico",
                            "A mesma conta de água/luz/tributo já foi inserida para pagamento neste lote.",
                            "ALERTA",
                            String.format("Código de barras idêntico já incluído na LINHA %d no valor de R$ %.2f.", anterior.linha, vl)
                        ));
                } else {
                    mapaPagamentos.put(k, cp);
                }
            }
        }

        return alertas;
    }

    private static String getSub(String s, int de, int ate) {
        if (s == null) return "";
        int start = Math.max(0, de - 1);
        int end = Math.min(s.length(), ate);
        if (start >= end) return "";
        return s.substring(start, end);
    }

    private static String trunc(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }
}
