import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.*;
import java.net.InetAddress;
import java.net.URI;
import java.security.Key;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;

public class ValidadorCnabApp extends JFrame {


    // Controle de Versão e Identificação
    public static final String VERSAO_APP       = "v3.2.0";
    public static final String DATA_CRIACAO      = "05/10/2026";
    public static final String DATA_MODIFICACAO  = "19/10/2026";
    public static final String AUTOR             = "Erick Farias";
    public static final String ADMIN_PADRAO      = "erick.farias";

    // Modelo de Inconsistência
    public static class Inconsistencia {
        public final int linha;
        public final String segmento;
        public final String posicao;
        public final String campo;
        public final String valorEncontrado;
        public final String valorEsperado;
        public final String tipo; // "ERRO" ou "ALERTA"
        public final String detalhe;

        public Inconsistencia(int linha, String segmento, String posicao, String campo,
                              String valorEncontrado, String valorEsperado, String tipo, String detalhe) {
            this.linha = linha;
            this.segmento = segmento;
            this.posicao = posicao;
            this.campo = campo;
            this.valorEncontrado = valorEncontrado;
            this.valorEsperado = valorEsperado;
            this.tipo = tipo;
            this.detalhe = detalhe;
        }

        public String getPosicaoFormatada() {
            return posicao;
        }
    }

    // Ambiente e Caminhos da Base de Dados Criptografada (Suporte Nuvem/Linux DATA_DIR + Windows Rede Corporativa)
    public static final boolean IS_WINDOWS            = System.getProperty("os.name", "").toLowerCase().contains("win");
    public static final String DATA_DIR_PADRAO        = (System.getenv("DATA_DIR") != null && !System.getenv("DATA_DIR").trim().isEmpty())
            ? System.getenv("DATA_DIR").trim()
            : "dados_local";
    public static final String PATH_DADOS_PROJETO     = DATA_DIR_PADRAO + File.separator + "controle_acesso.dat";
    public static final String PATH_DIR_SOLIC_PROJETO = DATA_DIR_PADRAO + File.separator + "solicitacoes";
    public static final String PATH_DIR_SUG_PROJETO   = DATA_DIR_PADRAO + File.separator + "sugestoes";

    public static final String PATH_CONFIG_LOCAL      = System.getProperty("user.home") + File.separator + "validador_cnab_config.properties";
    public static final String PATH_GDRIVE_MEUDRIVE   = "G:\\Meu Drive\\Validador_Dados_Corp\\controle_acesso.dat";
    public static final String PATH_DIR_SOLIC_GDRIVE  = "G:\\Meu Drive\\Validador_Dados_Corp\\solicitacoes";
    public static final String PATH_REDE_PUBLICA      = "P:\\Validador_Dados\\controle_acesso.dat";
    public static final String PATH_DIR_SOLICITACOES  = "P:\\Validador_Dados\\solicitacoes";
    public static final String PATH_REDE_UNC          = "\\\\melnos\\publico\\Validador_Dados\\controle_acesso.dat";
    public static final String PATH_BACKUP_LOCAL      = System.getProperty("user.home") + File.separator + "Validador_Dados" + File.separator + "controle_acesso.dat";
    public static final String PATH_BACKUP_ADMIN      = "C:\\Validador_Dados\\controle_acesso.dat";
    public static final String PATH_DIR_SUGESTOES_GDRIVE = "G:\\Meu Drive\\Validador_Dados_Corp\\sugestoes";
    public static final String PATH_DIR_SUGESTOES_REDE   = "P:\\Validador_Dados\\sugestoes";
    public static final String PATH_DIR_SUGESTOES_LOCAL  = System.getProperty("user.home") + File.separator + "Validador_Dados" + File.separator + "sugestoes";

    // Usuário autenticado na sessão atual
    private static String usuarioLogado = "";
    private static String perfilLogado  = "USER";

    // --------------------------------------------------------------------------
    // MODELO DE DADOS DE USUÁRIO E CONTROLE DE ACESSO
    // --------------------------------------------------------------------------
    public static class UsuarioApp implements Serializable {
        private static final long serialVersionUID = 1L;
        public String username;
        public String nomeCompleto;
        public String senhaHash; // SHA-256 (com salt embutido ou padrão)
        public String perfil;    // "ADMIN" ou "USER"
        public boolean ativo = true;
        public boolean forcarTrocaSenha = true;
        public String dataCadastro;
        public String dataUltimoAcesso;

        public UsuarioApp(String username, String nomeCompleto, String senhaPlana, String perfil, boolean forcarTrocaSenha) {
            this.username = username.toLowerCase().trim();
            this.nomeCompleto = nomeCompleto != null ? nomeCompleto.trim() : username;
            this.senhaHash = gerarHashSha256(senhaPlana);
            this.perfil = perfil;
            this.ativo = true;
            this.forcarTrocaSenha = forcarTrocaSenha;
            this.dataCadastro = new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date());
            this.dataUltimoAcesso = "-";
        }
    }

    public static class SugestaoItem implements Serializable {
        private static final long serialVersionUID = 2L;
        public String id;
        public String usuario;
        public String dataHora;
        public String modulo;      // "Validação de Remessa CNAB" ou "Importação Contábil e Financeiro"
        public String subTipo;     // Banco ou Tipo de Importação
        public String descricao;
        public String nomeAnexo;
        public long tamanhoAnexo;
        public boolean analisado = false;           // Checkbox de analisado
        public String decisao = "PENDENTE";        // "ACEITO", "REJEITADO" ou "PENDENTE"
        public String parecerAdmin = "";           // Informação/Parecer do Administrador
        public String dataAnalise = "";            // Data em que foi analisado

        public SugestaoItem(String usuario, String modulo, String subTipo, String descricao, String nomeAnexo, long tamanhoAnexo) {
            this.id = new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()) + "_" + usuario;
            this.usuario = usuario;
            this.dataHora = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date());
            this.modulo = modulo;
            this.subTipo = subTipo;
            this.descricao = descricao;
            this.nomeAnexo = nomeAnexo != null ? nomeAnexo : "";
            this.tamanhoAnexo = tamanhoAnexo;
            this.analisado = false;
            this.decisao = "PENDENTE";
            this.parecerAdmin = "";
            this.dataAnalise = "-";
        }
    }

    public static class DadosControle implements Serializable {
        private static final long serialVersionUID = 4L;
        public Map<String, UsuarioApp> usuarios = new LinkedHashMap<>(); // username -> UsuarioApp
        public Map<String, String> solicitacoesPendentes = new LinkedHashMap<>(); // username -> data|maquina
        public List<String> logsAuditoria = new ArrayList<>();
        public List<SugestaoItem> sugestoes = new ArrayList<>();
    }

    public static String gerarHashSha256(String senha) {
        if (senha == null) senha = "";
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            // Salt estático com id do sistema
            String textoComSalt = "SOUL_MV_VALIDADOR_SALT_2026_" + senha;
            byte[] hash = md.digest(textoComSalt.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (byte b : hash) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new RuntimeException("Erro ao gerar hash SHA-256", e);
        }
    }

    public static boolean verificarHash(String senhaPlana, String hashArmazenado) {
        if (senhaPlana == null || hashArmazenado == null) return false;
        return gerarHashSha256(senhaPlana).equals(hashArmazenado);
    }

    // Regra de validação da nova senha:
    // Mínimo 8 caracteres, números, letras, pelo menos 1 letra maiúscula e pelo menos 1 caractere especial
    public static String validarPoliticaSenha(String senha, String username) {
        if (senha == null || senha.length() < 8) {
            return "A senha deve ter no mínimo 8 caracteres.";
        }
        if (senha.equalsIgnoreCase(username)) {
            return "A nova senha não pode ser idêntica ao nome de usuário.";
        }
        boolean temNumero = false;
        boolean temLetraMinuscula = false;
        boolean temLetraMaiuscula = false;
        boolean temEspecial = false;

        for (char c : senha.toCharArray()) {
            if (Character.isDigit(c)) temNumero = true;
            else if (Character.isUpperCase(c)) temLetraMaiuscula = true;
            else if (Character.isLowerCase(c)) temLetraMinuscula = true;
            else if (!Character.isWhitespace(c)) temEspecial = true;
        }

        if (!temNumero) {
            return "A senha deve conter ao menos um número (0-9).";
        }
        if (!temLetraMinuscula && !temLetraMaiuscula) {
            return "A senha deve conter letras.";
        }
        if (!temLetraMaiuscula) {
            return "A senha deve conter ao menos uma letra MAIÚSCULA (A-Z).";
        }
        if (!temEspecial) {
            return "A senha deve conter ao menos um caractere especial (!@#$%&*_-+...).";
        }
        return null; // Senha válida!
    }

    // --------------------------------------------------------------------------
    // GERENCIADOR DE DADOS E CRIPTOGRAFIA AES
    // --------------------------------------------------------------------------
    public static class ControleAcessoManager {
        private static final byte[] AES_KEY = new byte[]{
                0x45, 0x72, 0x69, 0x63, 0x6B, 0x46, 0x61, 0x72,
                0x69, 0x61, 0x73, 0x4D, 0x56, 0x32, 0x30, 0x30
        };

        public static File getArquivoControle() {
            // 0. Modo Nuvem / Linux ou DATA_DIR explícito
            if (!IS_WINDOWS || System.getenv("DATA_DIR") != null) {
                File fProj = new File(PATH_DADOS_PROJETO);
                if (fProj.getParentFile() != null && !fProj.getParentFile().exists()) {
                    fProj.getParentFile().mkdirs();
                }
                return fProj;
            }

            // 1. Caminho configurado manualmente pelo usuário
            File cfgFile = new File(PATH_CONFIG_LOCAL);
            if (cfgFile.exists()) {
                try (InputStream is = new FileInputStream(cfgFile)) {
                    Properties p = new Properties();
                    p.load(is);
                    String customPath = p.getProperty("caminho_base_dados");
                    if (customPath != null && !customPath.trim().isEmpty()) {
                        File fCustom = new File(customPath.trim());
                        if (fCustom.exists() && fCustom.length() > 0) {
                            return fCustom;
                        }
                    }
                } catch (Exception ignored) {}
            }

            // 2. Busca sequencial inteligente nos locais que já contenham a base ativa
            String[] candidatosProntos = {
                    PATH_REDE_PUBLICA,    // P:\Validador_Dados\controle_acesso.dat
                    PATH_REDE_UNC,        // \\melnos\publico\Validador_Dados\controle_acesso.dat
                    PATH_GDRIVE_MEUDRIVE, // G:\Meu Drive\Validador_Dados_Corp\controle_acesso.dat
                    PATH_BACKUP_ADMIN,    // C:\Validador_Dados\controle_acesso.dat
                    PATH_BACKUP_LOCAL,    // Local do usuário
                    PATH_DADOS_PROJETO    // Pasta dados_local do projeto
            };

            for (String c : candidatosProntos) {
                File f = new File(c);
                if (f.exists() && f.length() > 0) {
                    return f;
                }
            }

            // 3. Se ainda não existir o arquivo em nenhum lugar, prepara o caminho da rede P:\ ou G:\
            File fPub = new File(PATH_REDE_PUBLICA);
            if (fPub.getParentFile() != null) {
                File rootP = fPub.getParentFile().getParentFile(); // P:\
                if (fPub.getParentFile().exists() || (rootP != null && rootP.exists())) {
                    if (!fPub.getParentFile().exists()) fPub.getParentFile().mkdirs();
                    if (fPub.getParentFile().exists()) return fPub;
                }
            }

            File fGDrive = new File(PATH_GDRIVE_MEUDRIVE);
            if (fGDrive.getParentFile() != null && fGDrive.getParentFile().getParentFile() != null && fGDrive.getParentFile().getParentFile().exists()) {
                if (!fGDrive.getParentFile().exists()) fGDrive.getParentFile().mkdirs();
                if (fGDrive.getParentFile().exists()) return fGDrive;
            }

            File fAdmin = new File(PATH_BACKUP_ADMIN);
            if (fAdmin.exists()) return fAdmin;

            File fLoc = new File(PATH_BACKUP_LOCAL);
            if (fLoc.getParentFile() != null && !fLoc.getParentFile().exists()) {
                fLoc.getParentFile().mkdirs();
            }
            return fLoc;
        }

        public static void salvarCaminhoPersonalizado(String novoCaminho) {
            try {
                Properties p = new Properties();
                p.setProperty("caminho_base_dados", novoCaminho != null ? novoCaminho.trim() : "");
                try (OutputStream os = new FileOutputStream(PATH_CONFIG_LOCAL)) {
                    p.store(os, "Configuracao do Validador CNAB - SOUL MV");
                }
            } catch (Exception ignored) {}
        }

        /**
         * Carregador resiliente: Se o arquivo na rede tiver sido apagado pela rotina diária da empresa,
         * o sistema restaura automaticamente o cadastro a partir do backup local ou do mestre de Erick Farias!
         */
        public static synchronized DadosControle carregar() {
            File[] candidatos = (!IS_WINDOWS || System.getenv("DATA_DIR") != null)
                    ? new File[]{
                            new File(PATH_DADOS_PROJETO),
                            new File("dados_local" + File.separator + "controle_acesso.dat"),
                            new File(PATH_BACKUP_LOCAL)
                    }
                    : new File[]{
                            new File(PATH_REDE_PUBLICA),
                            new File(PATH_GDRIVE_MEUDRIVE),
                            new File(PATH_BACKUP_ADMIN),
                            new File(PATH_BACKUP_LOCAL),
                            new File(PATH_DADOS_PROJETO)
                    };

            // 1. Identificar qual base possui a data e hora de gravacao mais recente
            File baseMaisRecente = null;
            long maiorModif = -1;

            for (File c : candidatos) {
                if (c.exists() && c.length() > 0 && c.lastModified() > maiorModif) {
                    maiorModif = c.lastModified();
                    baseMaisRecente = c;
                }
            }

            DadosControle dados = null;
            if (baseMaisRecente != null) {
                dados = carregarDeArquivo(baseMaisRecente);
            }

            // 2. Se mesmo assim nao carregou, tenta a busca padrao do getArquivoControle()
            if (dados == null) {
                File file = getArquivoControle();
                if (file.exists() && file.length() > 0) {
                    dados = carregarDeArquivo(file);
                }
            }

            // 3. Mescla apenas usuarios que porventura existam em bases antigas mas nao na principal
            if (dados != null) {
                for (File c : candidatos) {
                    if (c.exists() && c.length() > 0 && (baseMaisRecente == null || !c.getAbsoluteFile().equals(baseMaisRecente.getAbsoluteFile()))) {
                        DadosControle bkp = carregarDeArquivo(c);
                        if (bkp != null && bkp.usuarios != null) {
                            for (Map.Entry<String, UsuarioApp> e : bkp.usuarios.entrySet()) {
                                if (!dados.usuarios.containsKey(e.getKey())) {
                                    dados.usuarios.put(e.getKey(), e.getValue());
                                }
                            }
                        }
                    }
                }
            }

            // Se ainda não existir nenhum dado em lugar nenhum, inicializa base nova
            if (dados == null) {
                dados = new DadosControle();
                UsuarioApp admin = new UsuarioApp(ADMIN_PADRAO, "Erick Farias (Administrador)", ADMIN_PADRAO, "ADMIN", true);
                dados.usuarios.put(ADMIN_PADRAO.toLowerCase(), admin);
                dados.logsAuditoria.add(formatarLog(ADMIN_PADRAO, "SISTEMA_INICIALIZADO", "Base inicializada com perfil Administrador"));
                salvar(dados);
            }

            // Sempre garante os administradores ativos (erick.farias e admin)
            boolean alterouAdmins = false;
            if (!dados.usuarios.containsKey(ADMIN_PADRAO.toLowerCase())) {
                UsuarioApp admin = new UsuarioApp(ADMIN_PADRAO, "Erick Farias (Administrador)", ADMIN_PADRAO, "ADMIN", true);
                dados.usuarios.put(ADMIN_PADRAO.toLowerCase(), admin);
                alterouAdmins = true;
            }
            if (!dados.usuarios.containsKey("admin")) {
                UsuarioApp adminMaster = new UsuarioApp("admin", "Administrador Geral (Erick Farias)", "Admin@123", "ADMIN", false);
                dados.usuarios.put("admin", adminMaster);
                alterouAdmins = true;
            }
            if (alterouAdmins) {
                salvar(dados);
            }

            // Sincroniza solicitações gravadas em arquivos individuais da rede (garante 100% de entrega)
            sincronizarArquivosSolicitacoes(dados);

            return dados;
        }

        private static DadosControle carregarDeArquivo(File f) {
            try {
                byte[] encBytes = new byte[(int) f.length()];
                try (FileInputStream fis = new FileInputStream(f)) {
                    fis.read(encBytes);
                }
                Key key = new SecretKeySpec(AES_KEY, "AES");
                Cipher cipher = Cipher.getInstance("AES");
                cipher.init(Cipher.DECRYPT_MODE, key);
                byte[] plainBytes = cipher.doFinal(encBytes);
                try (ObjectInputStream ois = new ObjectInputStream(new ByteArrayInputStream(plainBytes))) {
                    return (DadosControle) ois.readObject();
                }
            } catch (Exception ex) {
                return null;
            }
        }

        public static synchronized void salvar(DadosControle dados) {
            try {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                try (ObjectOutputStream oos = new ObjectOutputStream(baos)) {
                    oos.writeObject(dados);
                }
                byte[] plainBytes = baos.toByteArray();

                Key key = new SecretKeySpec(AES_KEY, "AES");
                Cipher cipher = Cipher.getInstance("AES");
                cipher.init(Cipher.ENCRYPT_MODE, key);
                byte[] encryptedBytes = cipher.doFinal(plainBytes);

                // 1. Grava no destino principal (Rede P:\)
                File file = getArquivoControle();
                if (file.getParentFile() != null && !file.getParentFile().exists()) {
                    file.getParentFile().mkdirs();
                }
                try (FileOutputStream fos = new FileOutputStream(file)) {
                    fos.write(encryptedBytes);
                }

                // 2. Grava nos backups permanentes (quando em Windows sem DATA_DIR exclusivo)
                String[] redundancias = (!IS_WINDOWS || System.getenv("DATA_DIR") != null)
                        ? new String[]{ PATH_DADOS_PROJETO }
                        : new String[]{ PATH_GDRIVE_MEUDRIVE, PATH_BACKUP_ADMIN, PATH_BACKUP_LOCAL, PATH_REDE_PUBLICA, PATH_DADOS_PROJETO };
                for (String r : redundancias) {
                    try {
                        File fRed = new File(r);
                        if (!fRed.getCanonicalPath().equalsIgnoreCase(file.getCanonicalPath())) {
                            if (fRed.getParentFile() != null) {
                                if (!fRed.getParentFile().exists()) fRed.getParentFile().mkdirs();
                                if (fRed.getParentFile().exists()) {
                                    try (FileOutputStream fosR = new FileOutputStream(fRed)) {
                                        fosR.write(encryptedBytes);
                                    }
                                }
                            }
                        }
                    } catch (Exception ignored) {}
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }

        /**
         * Registra a solicitação de acesso tanto no mapa interno quanto em um arquivo individual
         * na pasta solicitacoes/solic_<usuario>.txt para NUNCA se perder por concorrência!
         */
        public static synchronized void registrarSolicitacaoAcesso(String userLower) {
            String dataHora = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date());

            // 1. Grava arquivo individual
            String[] dirsSolic = (!IS_WINDOWS || System.getenv("DATA_DIR") != null)
                    ? new String[]{ PATH_DIR_SOLIC_PROJETO }
                    : new String[]{ PATH_DIR_SOLIC_GDRIVE, PATH_DIR_SOLICITACOES, PATH_DIR_SOLIC_PROJETO };
            for (String ds : dirsSolic) {
                try {
                    File dirSol = new File(ds);
                    if (!dirSol.exists() && dirSol.getParentFile() != null && dirSol.getParentFile().exists()) {
                        dirSol.mkdirs();
                    }
                    if (dirSol.exists()) {
                        File arqSol = new File(dirSol, "solic_" + userLower + ".txt");
                        try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(arqSol), "UTF-8"))) {
                            pw.println(userLower);
                            pw.println(dataHora);
                        }
                    }
                } catch (Exception ignored) {}
            }

            // 2. Grava na base de dados
            try {
                DadosControle d = carregar();
                d.solicitacoesPendentes.put(userLower, dataHora + "|Sessao_Ativa");
                salvar(d);
            } catch (Exception ignored) {}
        }

        /**
         * Remove o arquivo individual quando Erick Farias aprova ou recusa a solicitação.
         */
        public static synchronized void removerArquivoSolicitacao(String userLower) {
            String[] dirsSolic = (!IS_WINDOWS || System.getenv("DATA_DIR") != null)
                    ? new String[]{ PATH_DIR_SOLIC_PROJETO }
                    : new String[]{ PATH_DIR_SOLIC_GDRIVE, PATH_DIR_SOLICITACOES, PATH_DIR_SOLIC_PROJETO };
            for (String ds : dirsSolic) {
                try {
                    File arqSol = new File(ds, "solic_" + userLower + ".txt");
                    if (arqSol.exists()) arqSol.delete();
                } catch (Exception ignored) {}
            }
        }

        /**
         * Lê todos os arquivos da pasta de solicitações da rede e agrega no painel de solicitações.
         */
        private static void sincronizarArquivosSolicitacoes(DadosControle d) {
            String[] dirsSolic = (!IS_WINDOWS || System.getenv("DATA_DIR") != null)
                    ? new String[]{ PATH_DIR_SOLIC_PROJETO }
                    : new String[]{ PATH_DIR_SOLIC_GDRIVE, PATH_DIR_SOLICITACOES, PATH_DIR_SOLIC_PROJETO };
            for (String ds : dirsSolic) {
                try {
                    File dirSol = new File(ds);
                    if (dirSol.exists() && dirSol.isDirectory()) {
                        File[] files = dirSol.listFiles((dir, name) -> name.startsWith("solic_") && name.endsWith(".txt"));
                        if (files != null) {
                            for (File f : files) {
                                try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
                                    String user = br.readLine();
                                    String dt = br.readLine();
                                    if (user != null && !user.trim().isEmpty()) {
                                        user = user.trim().toLowerCase();
                                        if (!d.usuarios.containsKey(user)) {
                                            if (!d.solicitacoesPendentes.containsKey(user)) {
                                                d.solicitacoesPendentes.put(user, (dt != null ? dt : "-") + "|Sessao_Ativa");
                                            }
                                        } else {
                                            f.delete();
                                        }
                                    }
                                } catch (Exception ignored) {}
                            }
                        }
                    }
                } catch (Exception ignored) {}
            }
        }

        public static synchronized void registrarLog(String user, String acao, String detalhe) {
            try {
                DadosControle d = carregar();
                d.logsAuditoria.add(formatarLog(user, acao, detalhe));
                if (d.logsAuditoria.size() > 5000) {
                    d.logsAuditoria = d.logsAuditoria.subList(d.logsAuditoria.size() - 5000, d.logsAuditoria.size());
                }
                salvar(d);
            } catch (Exception ignored) {}
        }

        public static synchronized void registrarSugestao(SugestaoItem sug, File arquivoAnexo) throws Exception {
            DadosControle d = carregar();
            if (d.sugestoes == null) d.sugestoes = new ArrayList<>();
            d.sugestoes.add(sug);
            salvar(d);

            // Gravar anexo no Google Drive / Rede se houver
            if (arquivoAnexo != null && arquivoAnexo.exists()) {
                String[] dirsDest = { PATH_DIR_SUGESTOES_GDRIVE, PATH_DIR_SUGESTOES_REDE, PATH_DIR_SUGESTOES_LOCAL };
                for (String dirStr : dirsDest) {
                    try {
                        File dir = new File(dirStr);
                        if (!dir.exists() && dir.getParentFile() != null && dir.getParentFile().exists()) dir.mkdirs();
                        if (dir.exists()) {
                            File destAnexo = new File(dir, sug.id + "_" + arquivoAnexo.getName());
                            copiarArquivo(arquivoAnexo, destAnexo);
                        }
                    } catch (Exception ignored) {}
                }
            }

            registrarLog(sug.usuario, "SUGESTAO_ENVIADA", sug.modulo + " (" + sug.subTipo + ") - " + sug.nomeAnexo);
        }

        public static File localizarAnexo(String idSugestao, String nomeAnexo) {
            String[] dirs = { PATH_DIR_SUGESTOES_GDRIVE, PATH_DIR_SUGESTOES_REDE, PATH_DIR_SUGESTOES_LOCAL };
            for (String d : dirs) {
                File f = new File(d, idSugestao + "_" + nomeAnexo);
                if (f.exists()) return f;
                File fDirect = new File(d, nomeAnexo);
                if (fDirect.exists()) return fDirect;
            }
            return null;
        }

        private static void copiarArquivo(File src, File dst) throws IOException {
            try (InputStream in = new FileInputStream(src); OutputStream out = new FileOutputStream(dst)) {
                byte[] buf = new byte[8192];
                int len;
                while ((len = in.read(buf)) > 0) out.write(buf, 0, len);
            }
        }

                private static String formatarLog(String user, String acao, String detalhe) {
            String dataHora = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date());
            return String.format("%s | %s | %s | %s", dataHora, user, acao, detalhe);
        }
    }

    // --------------------------------------------------------------------------
    // DIÁLOGO DE TROCA DE SENHA OBRIGATÓRIA OU VOLUNTÁRIA
    // --------------------------------------------------------------------------
    public static class TrocaSenhaDialog extends JDialog {
        private JPasswordField txtSenhaAtual;
        private JPasswordField txtNovaSenha;
        private JPasswordField txtConfirmaSenha;
        private boolean sucesso = false;
        private final String username;
        private final boolean exigirSenhaAtual;

        public TrocaSenhaDialog(Frame parent, String username, boolean exigirSenhaAtual, String motivo) {
            super(parent, "Definição de Senha do Validador - SOUL MV", true);
            this.username = username;
            this.exigirSenhaAtual = exigirSenhaAtual;

            setSize(490, 420);
            setResizable(false);
            setLocationRelativeTo(parent);
            setDefaultCloseOperation(DISPOSE_ON_CLOSE);

            JPanel cp = new JPanel(new BorderLayout(10, 10));
            cp.setBorder(new EmptyBorder(12, 12, 12, 12));
            setContentPane(cp);

            // Banner topo
            JPanel pBanner = new JPanel(new BorderLayout(4, 4));
            pBanner.setBackground(new Color(25, 75, 140));
            pBanner.setBorder(new EmptyBorder(10, 12, 10, 12));
            JLabel lblTitulo = new JLabel("Alteração de Senha do Validador");
            lblTitulo.setFont(new Font("Segoe UI", Font.BOLD, 15));
            lblTitulo.setForeground(Color.WHITE);
            JLabel lblSub = new JLabel(motivo != null ? motivo : "Crie sua nova senha segura para os próximos acessos");
            lblSub.setFont(new Font("Segoe UI", Font.PLAIN, 11));
            lblSub.setForeground(new Color(225, 238, 255));
            pBanner.add(lblTitulo, BorderLayout.NORTH);
            pBanner.add(lblSub, BorderLayout.SOUTH);
            cp.add(pBanner, BorderLayout.NORTH);

            // Campos
            JPanel pForm = new JPanel(new GridBagLayout());
            pForm.setBorder(new EmptyBorder(10, 10, 5, 10));
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new Insets(5, 5, 5, 5);
            gbc.fill = GridBagConstraints.HORIZONTAL;

            int row = 0;
            gbc.gridx = 0; gbc.gridy = row; gbc.weightx = 0.35;
            pForm.add(new JLabel("Usuário:"), gbc);
            gbc.gridx = 1; gbc.gridy = row; gbc.weightx = 0.65;
            JTextField txtUserDisp = new JTextField(username);
            txtUserDisp.setEditable(false);
            pForm.add(txtUserDisp, gbc);

            if (exigirSenhaAtual) {
                row++;
                gbc.gridx = 0; gbc.gridy = row;
                pForm.add(new JLabel("Senha Inicial / Atual:"), gbc);
                gbc.gridx = 1; gbc.gridy = row;
                txtSenhaAtual = new JPasswordField();
                txtSenhaAtual.setToolTipText("No primeiro acesso, digite seu usuário de rede ou a senha informada pelo administrador.");
                pForm.add(txtSenhaAtual, gbc);
            }

            row++;
            gbc.gridx = 0; gbc.gridy = row;
            pForm.add(new JLabel("Nova Senha:"), gbc);
            gbc.gridx = 1; gbc.gridy = row;
            txtNovaSenha = new JPasswordField();
            pForm.add(txtNovaSenha, gbc);

            row++;
            gbc.gridx = 0; gbc.gridy = row;
            pForm.add(new JLabel("Confirmar Senha:"), gbc);
            gbc.gridx = 1; gbc.gridy = row;
            txtConfirmaSenha = new JPasswordField();
            pForm.add(txtConfirmaSenha, gbc);

            // Requisitos de segurança
            row++;
            gbc.gridx = 0; gbc.gridy = row; gbc.gridwidth = 2;
            JLabel lblReq = new JLabel("<html><b>Regras obrigatórias da nova senha:</b><br>" +
                    "• Mínimo de 8 caracteres<br>" +
                    "• Conter números e letras<br>" +
                    "• Ao menos 1 letra <b>MAIÚSCULA</b> (A-Z)<br>" +
                    "• Ao menos 1 caractere <b>especial</b> (!@#$%&*_-+...)<br>" +
                    "• Não pode ser igual ao próprio usuário</html>");
            lblReq.setFont(new Font("Segoe UI", Font.PLAIN, 11));
            lblReq.setForeground(new Color(60, 60, 60));
            lblReq.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(new Color(210, 220, 235), 1),
                    new EmptyBorder(6, 8, 6, 8)
            ));
            pForm.add(lblReq, gbc);

            cp.add(pForm, BorderLayout.CENTER);

            // Botões
            JPanel pBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 5));
            JButton btnCanc = new JButton("Cancelar");
            btnCanc.addActionListener(e -> dispose());
            pBtns.add(btnCanc);

            JButton btnSalvar = new JButton("SALVAR NOVA SENHA");
            btnSalvar.setFont(new Font("Segoe UI", Font.BOLD, 12));
            btnSalvar.setBackground(new Color(220, 245, 225));
            btnSalvar.addActionListener(e -> salvarNovaSenha());
            pBtns.add(btnSalvar);
            getRootPane().setDefaultButton(btnSalvar);

            cp.add(pBtns, BorderLayout.SOUTH);
        }

        private void salvarNovaSenha() {
            String nova = new String(txtNovaSenha.getPassword());
            String conf = new String(txtConfirmaSenha.getPassword());

            DadosControle dados = ControleAcessoManager.carregar();
            UsuarioApp user = dados.usuarios.get(username.toLowerCase());
            if (user == null) {
                JOptionPane.showMessageDialog(this, "Usuário não encontrado na base de dados.", "Erro", JOptionPane.ERROR_MESSAGE);
                return;
            }

            if (exigirSenhaAtual) {
                String atual = new String(txtSenhaAtual.getPassword()).trim();
                boolean hashBate = verificarHash(atual, user.senhaHash);
                boolean usernameBate = atual.equalsIgnoreCase(username);
                if (!hashBate && !usernameBate) {
                    JOptionPane.showMessageDialog(this,
                            "A senha atual informada está incorreta.\n(No primeiro acesso, digite o seu próprio usuário de rede no campo Senha Inicial).",
                            "Senha Incorreta", JOptionPane.ERROR_MESSAGE);
                    txtSenhaAtual.setText("");
                    txtSenhaAtual.requestFocus();
                    return;
                }
            }

            if (!nova.equals(conf)) {
                JOptionPane.showMessageDialog(this, "A confirmação não coincide com a nova senha.", "Aviso", JOptionPane.WARNING_MESSAGE);
                txtConfirmaSenha.setText("");
                txtConfirmaSenha.requestFocus();
                return;
            }

            String erroPolitica = validarPoliticaSenha(nova, username);
            if (erroPolitica != null) {
                JOptionPane.showMessageDialog(this, erroPolitica, "Política de Senha Fraca", JOptionPane.WARNING_MESSAGE);
                txtNovaSenha.requestFocus();
                return;
            }

            // Atualiza usuário
            user.senhaHash = gerarHashSha256(nova);
            user.forcarTrocaSenha = false; // troca concluída
            ControleAcessoManager.salvar(dados);
            ControleAcessoManager.registrarLog(username, "SENHA_ALTERADA", "Senha alterada com sucesso conforme política de segurança.");

            JOptionPane.showMessageDialog(this,
                    "Senha alterada com sucesso!\nA partir de agora, utilize sua nova senha para entrar no Validador.",
                    "Sucesso", JOptionPane.INFORMATION_MESSAGE);
            sucesso = true;
            dispose();
        }

        public boolean isSucesso() {
            return sucesso;
        }
    }

    // --------------------------------------------------------------------------
    // JANELA DE LOGIN DO VALIDADOR
    // --------------------------------------------------------------------------
    public static class LoginDialog extends JDialog {
        private JTextField txtUser;
        private JPasswordField txtPass;
        private boolean autenticado = false;

        public LoginDialog(Frame parent) {
            super(parent, "Acesso ao Validador CNAB - SOUL MV", true);
            setSize(540, 350);
            setResizable(false);
            setLocationRelativeTo(parent);
            setDefaultCloseOperation(DISPOSE_ON_CLOSE);

            JPanel p = new JPanel(new BorderLayout(12, 12));
            p.setBackground(TemaSoulHtml5.BG_APP);
            p.setBorder(new EmptyBorder(16, 16, 16, 16));
            setContentPane(p);

            // Banner topo HTML5 Gradiente
            TemaSoulHtml5.HeroHeaderPanel pBanner = new TemaSoulHtml5.HeroHeaderPanel();
            pBanner.setLayout(new BorderLayout(8, 4));
            pBanner.setBorder(new EmptyBorder(14, 18, 14, 18));
            JLabel lblTitulo = new JLabel("Validador ERP - SOUL MV");
            lblTitulo.setFont(new Font("Segoe UI", Font.BOLD, 16));
            lblTitulo.setForeground(Color.WHITE);
            JLabel lblSub = new JLabel("Controle de Acesso Corporativo e Auditoria • Padrão HTML5");
            lblSub.setFont(new Font("Segoe UI", Font.PLAIN, 11));
            lblSub.setForeground(new Color(220, 235, 255));
            pBanner.add(lblTitulo, BorderLayout.NORTH);
            pBanner.add(lblSub, BorderLayout.SOUTH);
            p.add(pBanner, BorderLayout.NORTH);

            // Card Central HTML5
            TemaSoulHtml5.CardPanel pCard = new TemaSoulHtml5.CardPanel(14, Color.WHITE, TemaSoulHtml5.CARD_BORDER);
            pCard.setLayout(new GridBagLayout());
            pCard.setBorder(new EmptyBorder(16, 18, 16, 18));
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new Insets(7, 6, 7, 6);
            gbc.fill = GridBagConstraints.HORIZONTAL;

            JLabel lblU = new JLabel("Usuário de Rede:");
            lblU.setFont(TemaSoulHtml5.FONT_CORPO_BOLD);
            lblU.setForeground(TemaSoulHtml5.TEXTO_TITULO);
            gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.28;
            pCard.add(lblU, gbc);

            gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 0.72;
            String winUser = System.getProperty("user.name");
            txtUser = new JTextField(winUser != null ? winUser.toLowerCase() : "");
            txtUser.setFont(new Font("Segoe UI", Font.BOLD, 12));
            txtUser.setEditable(false);
            txtUser.setBackground(new Color(245, 248, 252));
            txtUser.setForeground(TemaSoulHtml5.TEXTO_TITULO);
            txtUser.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(TemaSoulHtml5.CARD_BORDER, 1),
                    BorderFactory.createEmptyBorder(6, 8, 6, 8)));
            txtUser.setToolTipText("O login é vinculado obrigatoriamente à sessão do Windows atual desta máquina.");
            pCard.add(txtUser, gbc);

            JLabel lblS = new JLabel("Senha do Validador:");
            lblS.setFont(TemaSoulHtml5.FONT_CORPO_BOLD);
            lblS.setForeground(TemaSoulHtml5.TEXTO_TITULO);
            gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0.28;
            pCard.add(lblS, gbc);

            gbc.gridx = 1; gbc.gridy = 1; gbc.weightx = 0.72;
            txtPass = new JPasswordField();
            txtPass.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            txtPass.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(TemaSoulHtml5.CARD_BORDER, 1),
                    BorderFactory.createEmptyBorder(6, 8, 6, 8)));
            pCard.add(txtPass, gbc);

            // Dica de primeiro acesso
            gbc.gridx = 1; gbc.gridy = 2;
            JLabel lblDica = new JLabel("<html><span style='color:#506580;'>No primeiro acesso, a senha é o seu próprio usuário de rede.<br>O sistema solicitará a troca de senha na sequência.</span></html>");
            lblDica.setFont(new Font("Segoe UI", Font.PLAIN, 10));
            pCard.add(lblDica, gbc);

            p.add(pCard, BorderLayout.CENTER);

            // Rodapé com Botão de Configuração e Botões de Ação com Espaço Adequado
            JPanel pSouth = new JPanel(new BorderLayout(5, 5));
            pSouth.setBorder(new EmptyBorder(5, 0, 0, 0));

            // Lado Esquerdo: Botão Configurar Base + Status Conectada
            JPanel pCfg = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 4));
            JButton btnConfigBase = new JButton("⚙ Configurar Base...");
            btnConfigBase.setFont(new Font("Segoe UI", Font.PLAIN, 10));
            btnConfigBase.setPreferredSize(new Dimension(135, 26));
            btnConfigBase.setForeground(new Color(70, 70, 70));
            btnConfigBase.setToolTipText("Visualizar ou alterar o caminho do arquivo de controle de senhas e acessos");
            btnConfigBase.addActionListener(e -> configurarCaminhoBase());
            pCfg.add(btnConfigBase);

            File arqAtivo = ControleAcessoManager.getArquivoControle();
            boolean baseOk = arqAtivo.exists() && arqAtivo.length() > 0;
            JLabel lblBaseInfo = new JLabel(baseOk ? "● Conectada" : "○ Pendente");
            lblBaseInfo.setFont(new Font("Segoe UI", Font.BOLD, 10));
            lblBaseInfo.setForeground(baseOk ? new Color(0, 130, 0) : new Color(180, 80, 0));
            lblBaseInfo.setToolTipText(baseOk ? "Conectado a: " + arqAtivo.getAbsolutePath() : "Clique em 'Configurar Base' para selecionar o arquivo na rede P:\\ ou local");
            pCfg.add(lblBaseInfo);

            // Verificação imediata na tela de Login: Se houver nova versão na rede, exibe botão chamativo de Atualização
            try {
                UpdateManager.InfoVersao rem = UpdateManager.verificarVersaoDisponivel();
                if (rem != null && UpdateManager.isVersaoMaisRecente(VERSAO_APP, rem.versao)) {
                    JButton btnUpdateLogin = new JButton("⚡ Atualizar para " + rem.versao);
                    btnUpdateLogin.setFont(new Font("Segoe UI", Font.BOLD, 10));
                    btnUpdateLogin.setBackground(new Color(255, 230, 180));
                    btnUpdateLogin.setForeground(new Color(180, 50, 0));
                    btnUpdateLogin.setToolTipText("Clique para atualizar o Validador automaticamente para a versão " + rem.versao);
                    btnUpdateLogin.addActionListener(ev -> {
                        File jarLocal = UpdateManager.getJarEmExecucao(ValidadorCnabApp.class);
                        UpdateManager.executarAtualizacaoComProgresso(this, jarLocal, rem.arquivoJarOrigem, rem.versao);
                    });
                    pCfg.add(btnUpdateLogin);
                }
            } catch (Exception ignored) {}

            pSouth.add(pCfg, BorderLayout.WEST);

            // Lado Direito: Botão Sair + Botão Entrar
            JPanel pBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
            JButton btnCancelar = TemaSoulHtml5.criarBotaoSecundario("Sair", null);
            btnCancelar.setPreferredSize(new Dimension(85, 30));
            btnCancelar.addActionListener(e -> {
                dispose();
                System.exit(0);
            });
            pBtns.add(btnCancelar);

            JButton btnEntrar = TemaSoulHtml5.criarBotaoPrimario("ENTRAR NO VALIDADOR ➔", null);
            btnEntrar.setPreferredSize(new Dimension(195, 30));
            getRootPane().setDefaultButton(btnEntrar);

            btnEntrar.addActionListener(e -> efetuarLogin());
            pBtns.add(btnEntrar);
            pSouth.add(pBtns, BorderLayout.EAST);

            p.add(pSouth, BorderLayout.SOUTH);
        }

        private void efetuarLogin() {
            String winSessao = System.getProperty("user.name");
            if (winSessao == null) winSessao = "";
            winSessao = winSessao.trim().toLowerCase();

            String user = txtUser.getText().trim().toLowerCase();
            String pass = new String(txtPass.getPassword());

            // Regra de Segurança Rigorosa: Trava contra uso de credenciais de terceiros em outra máquina
            if (!user.equalsIgnoreCase(winSessao)) {
                JOptionPane.showMessageDialog(this,
                        "Acesso Bloqueado por Segurança:\n" +
                                "O usuário do Validador ('" + user + "') deve ser idêntico ao usuário logado no Windows ('" + winSessao + "').\n" +
                                "Não é permitido utilizar credenciais de outros usuários nesta estação.",
                        "Violação de Segurança de Sessão", JOptionPane.ERROR_MESSAGE);
                return;
            }

            if (user.isEmpty() || pass.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Por favor, preencha o usuário e a senha.", "Aviso", JOptionPane.WARNING_MESSAGE);
                return;
            }

            DadosControle dados = ControleAcessoManager.carregar();
            String userLower = user.toLowerCase();

            UsuarioApp usuarioObj = dados.usuarios.get(userLower);

            // Se o usuário não existir no cadastro
            if (usuarioObj == null) {
                ControleAcessoManager.registrarLog(user, "ACESSO_NAO_AUTORIZADO", "Tentativa de login de usuário não cadastrado.");

                int resp = JOptionPane.showConfirmDialog(this,
                        "O usuário de rede '" + user + "' ainda não possui autorização de Erick Farias para usar o Validador.\n\n" +
                                "Deseja enviar uma solicitação de acesso agora para Erick Farias?",
                        "Acesso Restrito", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);

                if (resp == JOptionPane.YES_OPTION) {
                    try {
                        ControleAcessoManager.registrarSolicitacaoAcesso(userLower);
                        JOptionPane.showMessageDialog(this,
                                "Solicitação de acesso enviada com sucesso para Erick Farias!\nAssim que aprovada no painel, seu acesso será liberado na hora.",
                                "Solicitação Enviada", JOptionPane.INFORMATION_MESSAGE);
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(this, "Erro ao registrar solicitação: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
                    }
                }
                return;
            }

            // Se o usuário estiver inativo/bloqueado
            if (!usuarioObj.ativo) {
                ControleAcessoManager.registrarLog(user, "ACESSO_BLOQUEADO", "Tentativa de login de usuário inativo/bloqueado.");
                JOptionPane.showMessageDialog(this,
                        "O seu acesso ao Validador foi suspenso/bloqueado pelo administrador (" + AUTOR + ").\nEntre em contato para liberação.",
                        "Acesso Bloqueado", JOptionPane.ERROR_MESSAGE);
                return;
            }

            // Validação de senha por hash SHA-256 (com suporte a primeiro acesso por username)
            boolean senhaValida = verificarHash(pass, usuarioObj.senhaHash);
            if (!senhaValida && usuarioObj.forcarTrocaSenha && pass.equalsIgnoreCase(userLower)) {
                senhaValida = true;
            }

            if (!senhaValida) {
                ControleAcessoManager.registrarLog(user, "FALHA_SENHA", "Senha incorreta informada.");
                JOptionPane.showMessageDialog(this,
                        "Senha incorreta para o usuário '" + user + "'.\n" +
                                "(Dica: no primeiro acesso a senha padrão inicial é o seu próprio usuário de rede: " + userLower + ").",
                        "Falha de Autenticação", JOptionPane.ERROR_MESSAGE);
                txtPass.setText("");
                txtPass.requestFocus();
                return;
            }

            // Se houver a flag 'forcarTrocaSenha' (primeiro acesso ou reset feito pelo admin)
            if (usuarioObj.forcarTrocaSenha) {
                JOptionPane.showMessageDialog(this,
                        "Identificado que este é o seu primeiro acesso (ou sua senha foi resetada).\n" +
                                "Por motivos de segurança corporativa, você deve cadastrar uma nova senha agora.",
                        "Troca Obrigatória de Senha", JOptionPane.INFORMATION_MESSAGE);

                TrocaSenhaDialog dlgTroca = new TrocaSenhaDialog(null, userLower, true, "Primeiro acesso: cadastre sua nova senha");
                dlgTroca.setVisible(true);

                if (!dlgTroca.isSucesso()) {
                    JOptionPane.showMessageDialog(this, "A troca de senha é obrigatória para prosseguir.", "Aviso", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                // Recarrega objeto após troca de senha
                dados = ControleAcessoManager.carregar();
                usuarioObj = dados.usuarios.get(userLower);
            }

            // Sucesso!
            usuarioLogado = userLower;
            perfilLogado = usuarioObj.perfil != null ? usuarioObj.perfil : "USER";
            usuarioObj.dataUltimoAcesso = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date());
            ControleAcessoManager.salvar(dados);

            ControleAcessoManager.registrarLog(userLower, "LOGIN_SUCESSO", "Logon realizado com sucesso (" + perfilLogado + ")");
            autenticado = true;
            dispose();
        }

        private void configurarCaminhoBase() {
            File atual = ControleAcessoManager.getArquivoControle();
            String caminhoAtual = atual.getAbsolutePath();

            JPanel pnl = new JPanel(new BorderLayout(8, 8));
            pnl.add(new JLabel("<html><b>Caminho do Arquivo de Base de Dados (controle_acesso.dat):</b><br>" +
                    "O Validador vem pré-configurado para localizar a base na rede ou localmente.<br>" +
                    "Se necessário, especifique um novo local de rede (UNC ou unidade mapeada):</html>"), BorderLayout.NORTH);

            JTextField txtPath = new JTextField(caminhoAtual, 40);
            JButton btnProc = new JButton("Procurar...");
            btnProc.addActionListener(ev -> {
                JFileChooser fc = new JFileChooser();
                fc.setDialogTitle("Selecionar controle_acesso.dat");
                if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                    txtPath.setText(fc.getSelectedFile().getAbsolutePath());
                }
            });

            JPanel pMid = new JPanel(new BorderLayout(5, 5));
            pMid.add(txtPath, BorderLayout.CENTER);
            pMid.add(btnProc, BorderLayout.EAST);
            pnl.add(pMid, BorderLayout.CENTER);

            int op = JOptionPane.showConfirmDialog(this, pnl, "Configuração do Caminho da Base de Dados", JOptionPane.OK_CANCEL_OPTION);
            if (op == JOptionPane.OK_OPTION) {
                String novo = txtPath.getText().trim();
                if (!novo.isEmpty()) {
                    ControleAcessoManager.salvarCaminhoPersonalizado(novo);
                    JOptionPane.showMessageDialog(this,
                            "Caminho configurado com sucesso!\nO sistema agora utilizará:\n" + novo,
                            "Configuração Salva", JOptionPane.INFORMATION_MESSAGE);
                }
            }
        }

        public boolean isAutenticado() {
            return autenticado;
        }
    }

    // --------------------------------------------------------------------------
    // PAINEL ADMINISTRATIVO (EXCLUSIVO ERICK FARIAS)
    // --------------------------------------------------------------------------
    public static class PainelAdminDialog extends JDialog {
        private DefaultTableModel modelUsuarios;
        private DefaultTableModel modelSolicitacoes;
        private DefaultTableModel modelAuditoria;
        private DefaultTableModel modelSugestoes;

        public PainelAdminDialog(Frame parent) {
            super(parent, "Painel de Gestão de Usuários, Senhas & Auditoria - Administrador (Erick Farias)", true);
            setSize(980, 620);
            setLocationRelativeTo(parent);

            JPanel cp = new JPanel(new BorderLayout(8, 8));
            cp.setBorder(new EmptyBorder(10, 10, 10, 10));
            setContentPane(cp);

            JTabbedPane tabs = new JTabbedPane();

            // 1. ABA GESTÃO DE USUÁRIOS E SENHAS
            tabs.addTab(" Gestão de Usuários e Senhas ", criarAbaUsuarios());

            // 2. ABA SOLICITAÇÕES PENDENTES
            tabs.addTab(" Solicitações Pendentes ", criarAbaSolicitacoes());

            // 3. ABA AUDITORIA E LOGS
            tabs.addTab(" Trilha de Auditoria & Logs ", criarAbaAuditoria());

            // 4. ABA SUGESTÕES DOS USUÁRIOS
            tabs.addTab(" Sugestões & Melhorias dos Usuários ", criarAbaSugestoesAdmin());

            cp.add(tabs, BorderLayout.CENTER);

            JPanel pBot = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            JButton btnFechar = new JButton("Fechar Painel");
            btnFechar.addActionListener(e -> dispose());
            pBot.add(btnFechar);
            cp.add(pBot, BorderLayout.SOUTH);

            recarregarTodosDados();
        }

        private JPanel criarAbaUsuarios() {
            JPanel p = new JPanel(new BorderLayout(8, 8));
            p.setBorder(new EmptyBorder(8, 8, 8, 8));

            String[] cols = {"Usuário", "Nome Completo", "Status", "Perfil", "Exigir Troca Senha", "Último Acesso"};
            modelUsuarios = new DefaultTableModel(cols, 0) {
                public boolean isCellEditable(int r, int c) { return false; }
            };
            JTable table = new JTable(modelUsuarios);
            table.setRowHeight(24);
            p.add(new JScrollPane(table), BorderLayout.CENTER);

            JPanel pBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 4));

            JButton btnAdd = new JButton("+ Cadastrar Novo Usuário");
            btnAdd.setFont(new Font("Segoe UI", Font.BOLD, 12));
            btnAdd.setBackground(new Color(230, 245, 230));
            btnAdd.addActionListener(e -> cadastrarNovoUsuario());
            pBtns.add(btnAdd);

            JButton btnResetSenha = new JButton("🔑 Alterar / Resetar Senha");
            btnResetSenha.setFont(new Font("Segoe UI", Font.BOLD, 11));
            btnResetSenha.setToolTipText("Permite ao administrador alterar a senha diretamente, sem precisar da senha antiga.");
            btnResetSenha.addActionListener(e -> alterarSenhaUsuarioAdmin(table));
            pBtns.add(btnResetSenha);

            JButton btnAlterarPerfil = new JButton("Alternar Perfil (ADMIN / USER)");
            btnAlterarPerfil.setFont(new Font("Segoe UI", Font.BOLD, 11));
            btnAlterarPerfil.setToolTipText("Permite promover um colaborador a ADMIN (ex: férias) ou retornar para USER");
            btnAlterarPerfil.addActionListener(e -> alternarPerfilUsuario(table));
            pBtns.add(btnAlterarPerfil);

            JButton btnToggleForcar = new JButton("Alternar Flag 'Exigir Troca'");
            btnToggleForcar.addActionListener(e -> alternarFlagExigirTroca(table));
            pBtns.add(btnToggleForcar);

            JButton btnBloquear = new JButton("Ativar / Bloquear");
            btnBloquear.addActionListener(e -> alternarStatusBloqueio(table));
            pBtns.add(btnBloquear);

            JButton btnRemover = new JButton("Excluir Usuário");
            btnRemover.addActionListener(e -> removerUsuario(table));
            pBtns.add(btnRemover);

            p.add(pBtns, BorderLayout.SOUTH);
            return p;
        }

        private void cadastrarNovoUsuario() {
            JTextField txtNovoUser = new JTextField();
            JTextField txtNovoNome = new JTextField();
            JCheckBox chkExigir = new JCheckBox("Exigir troca de senha no primeiro login", true);
            JComboBox<String> cbPerfil = new JComboBox<>(new String[]{"USER", "ADMIN"});

            Object[] fields = {
                    "Usuário de Rede (ex: joao.silva):", txtNovoUser,
                    "Nome Completo:", txtNovoNome,
                    "Perfil:", cbPerfil,
                    chkExigir,
                    "<html><font color='gray'>Nota: A senha padrão inicial será o próprio nome de usuário.</font></html>"
            };

            int op = JOptionPane.showConfirmDialog(this, fields, "Cadastrar Novo Colega", JOptionPane.OK_CANCEL_OPTION);
            if (op == JOptionPane.OK_OPTION) {
                String u = txtNovoUser.getText().trim().toLowerCase();
                String n = txtNovoNome.getText().trim();
                String perfil = (String) cbPerfil.getSelectedItem();
                boolean exigir = chkExigir.isSelected();

                if (u.isEmpty()) {
                    JOptionPane.showMessageDialog(this, "O usuário de rede não pode ser vazio.", "Aviso", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                if (n.isEmpty()) n = u;

                DadosControle d = ControleAcessoManager.carregar();
                if (d.usuarios.containsKey(u)) {
                    JOptionPane.showMessageDialog(this, "O usuário '" + u + "' já está cadastrado.", "Aviso", JOptionPane.WARNING_MESSAGE);
                    return;
                }

                // Cria usuário com a senha inicial sendo o próprio usuário
                UsuarioApp novo = new UsuarioApp(u, n, u, perfil, exigir);
                d.usuarios.put(u, novo);
                d.solicitacoesPendentes.remove(u);
                ControleAcessoManager.salvar(d);
                ControleAcessoManager.registrarLog(usuarioLogado, "USUARIO_CADASTRADO", "Cadastrou colega: " + u + " (" + n + ")");
                recarregarTodosDados();
                JOptionPane.showMessageDialog(this,
                        "Usuário '" + u + "' cadastrado com sucesso!\nSenha inicial: " + u + "\nExigir troca no login: " + (exigir ? "SIM" : "NÃO"),
                        "Sucesso", JOptionPane.INFORMATION_MESSAGE);
            }
        }

        private void alterarSenhaUsuarioAdmin(JTable table) {
            int row = table.getSelectedRow();
            if (row < 0) {
                JOptionPane.showMessageDialog(this, "Selecione um usuário na tabela para alterar a senha.", "Aviso", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String u = (String) modelUsuarios.getValueAt(row, 0);

            JPasswordField txtNova = new JPasswordField();
            JPasswordField txtConf = new JPasswordField();
            JCheckBox chkForcar = new JCheckBox("Forçar o usuário a alterar esta senha no próximo login", true);

            Object[] fields = {
                    "Usuário: " + u,
                    "<html><b>Como administrador, você não precisa saber a senha antiga do colega.</b></html>",
                    "Nova Senha:", txtNova,
                    "Confirmar Nova Senha:", txtConf,
                    chkForcar,
                    "<html><font color='gray'>Requisitos: Mín. 8 dígitos, letras, números, 1 maiúscula e especial.</font></html>"
            };

            int op = JOptionPane.showConfirmDialog(this, fields, "Alterar Senha do Usuário: " + u, JOptionPane.OK_CANCEL_OPTION);
            if (op == JOptionPane.OK_OPTION) {
                String sNova = new String(txtNova.getPassword());
                String sConf = new String(txtConf.getPassword());

                if (!sNova.equals(sConf)) {
                    JOptionPane.showMessageDialog(this, "A confirmação da senha não coincide.", "Aviso", JOptionPane.WARNING_MESSAGE);
                    return;
                }

                String erroPolitica = validarPoliticaSenha(sNova, u);
                if (erroPolitica != null) {
                    JOptionPane.showMessageDialog(this, erroPolitica, "Política de Senha Inválida", JOptionPane.WARNING_MESSAGE);
                    return;
                }

                DadosControle d = ControleAcessoManager.carregar();
                UsuarioApp user = d.usuarios.get(u.toLowerCase());
                if (user != null) {
                    user.senhaHash = gerarHashSha256(sNova);
                    user.forcarTrocaSenha = chkForcar.isSelected();
                    ControleAcessoManager.salvar(d);
                    ControleAcessoManager.registrarLog(usuarioLogado, "ADMIN_RESETOU_SENHA", "Redefiniu senha de " + u + " (Exigir troca=" + chkForcar.isSelected() + ")");
                    recarregarTodosDados();
                    JOptionPane.showMessageDialog(this, "Senha do usuário '" + u + "' atualizada com sucesso pelo administrador!", "Sucesso", JOptionPane.INFORMATION_MESSAGE);
                }
            }
        }

        private void alternarPerfilUsuario(JTable table) {
            int row = table.getSelectedRow();
            if (row < 0) {
                JOptionPane.showMessageDialog(this, "Selecione um usuário na tabela para alterar o perfil.", "Aviso", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String u = (String) modelUsuarios.getValueAt(row, 0);
            if (u.equalsIgnoreCase(ADMIN_PADRAO)) {
                JOptionPane.showMessageDialog(this, "O perfil do administrador principal (" + ADMIN_PADRAO + ") não pode ser rebaixado.", "Aviso", JOptionPane.WARNING_MESSAGE);
                return;
            }
            DadosControle d = ControleAcessoManager.carregar();
            UsuarioApp user = d.usuarios.get(u.toLowerCase());
            if (user != null) {
                String novoPerfil = "ADMIN".equalsIgnoreCase(user.perfil) ? "USER" : "ADMIN";
                int conf = JOptionPane.showConfirmDialog(this,
                        "Deseja alterar o perfil do usuário '" + u + "' de " + user.perfil + " para " + novoPerfil + "?",
                        "Confirmar Alteração de Perfil", JOptionPane.YES_NO_OPTION);
                if (conf == JOptionPane.YES_OPTION) {
                    user.perfil = novoPerfil;
                    ControleAcessoManager.salvar(d);
                    ControleAcessoManager.registrarLog(usuarioLogado, "PERFIL_ALTERADO", u + " -> " + novoPerfil);
                    recarregarTodosDados();
                    JOptionPane.showMessageDialog(this, "Perfil de '" + u + "' alterado para " + novoPerfil + " com sucesso!", "Sucesso", JOptionPane.INFORMATION_MESSAGE);
                }
            }
        }

        private void alternarFlagExigirTroca(JTable table) {
            int row = table.getSelectedRow();
            if (row < 0) return;
            String u = (String) modelUsuarios.getValueAt(row, 0);
            DadosControle d = ControleAcessoManager.carregar();
            UsuarioApp user = d.usuarios.get(u.toLowerCase());
            if (user != null) {
                user.forcarTrocaSenha = !user.forcarTrocaSenha;
                ControleAcessoManager.salvar(d);
                ControleAcessoManager.registrarLog(usuarioLogado, "FLAG_TROCA_SENHA_ALTERADA", u + " forcarTroca=" + user.forcarTrocaSenha);
                recarregarTodosDados();
            }
        }

        private void alternarStatusBloqueio(JTable table) {
            int row = table.getSelectedRow();
            if (row < 0) return;
            String u = (String) modelUsuarios.getValueAt(row, 0);
            if (u.equalsIgnoreCase(ADMIN_PADRAO)) {
                JOptionPane.showMessageDialog(this, "Não é permitido bloquear o administrador principal.", "Aviso", JOptionPane.WARNING_MESSAGE);
                return;
            }
            DadosControle d = ControleAcessoManager.carregar();
            UsuarioApp user = d.usuarios.get(u.toLowerCase());
            if (user != null) {
                user.ativo = !user.ativo;
                ControleAcessoManager.salvar(d);
                ControleAcessoManager.registrarLog(usuarioLogado, user.ativo ? "USUARIO_REATIVADO" : "USUARIO_BLOQUEADO", u);
                recarregarTodosDados();
            }
        }

        private void removerUsuario(JTable table) {
            int row = table.getSelectedRow();
            if (row < 0) return;
            String u = (String) modelUsuarios.getValueAt(row, 0);
            if (u.equalsIgnoreCase(ADMIN_PADRAO)) {
                JOptionPane.showMessageDialog(this, "Não é permitido excluir o administrador principal.", "Aviso", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int conf = JOptionPane.showConfirmDialog(this, "Deseja excluir permanentemente o acesso de '" + u + "'?", "Confirmar Exclusão", JOptionPane.YES_NO_OPTION);
            if (conf == JOptionPane.YES_OPTION) {
                DadosControle d = ControleAcessoManager.carregar();
                d.usuarios.remove(u.toLowerCase());
                ControleAcessoManager.salvar(d);
                ControleAcessoManager.registrarLog(usuarioLogado, "USUARIO_EXCLUIDO", u);
                recarregarTodosDados();
            }
        }

        private JPanel criarAbaSolicitacoes() {
            JPanel p = new JPanel(new BorderLayout(8, 8));
            p.setBorder(new EmptyBorder(8, 8, 8, 8));

            String[] cols = {"Usuário Solicitante", "Data / Hora Solicitação", "Computador / Hostname"};
            modelSolicitacoes = new DefaultTableModel(cols, 0) {
                public boolean isCellEditable(int r, int c) { return false; }
            };
            JTable table = new JTable(modelSolicitacoes);
            table.setRowHeight(24);
            p.add(new JScrollPane(table), BorderLayout.CENTER);

            JPanel pBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
            JButton btnAprovar = new JButton("✔ Aprovar Solicitação de Acesso");
            btnAprovar.setFont(new Font("Segoe UI", Font.BOLD, 12));
            btnAprovar.setBackground(new Color(220, 245, 220));
            btnAprovar.addActionListener(e -> {
                int row = table.getSelectedRow();
                if (row < 0) {
                    JOptionPane.showMessageDialog(this, "Selecione uma solicitação para aprovar.", "Aviso", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                String u = (String) modelSolicitacoes.getValueAt(row, 0);
                String nome = JOptionPane.showInputDialog(this, "Nome completo do colega '" + u + "':", u);
                if (nome == null) return;

                DadosControle d = ControleAcessoManager.carregar();
                UsuarioApp novo = new UsuarioApp(u, nome.trim(), u, "USER", true);
                d.usuarios.put(u.toLowerCase(), novo);
                d.solicitacoesPendentes.remove(u.toLowerCase());
                ControleAcessoManager.removerArquivoSolicitacao(u.toLowerCase());
                ControleAcessoManager.salvar(d);
                ControleAcessoManager.registrarLog(usuarioLogado, "SOLICITACAO_APROVADA", "Aprovou acesso para: " + u);
                recarregarTodosDados();
                JOptionPane.showMessageDialog(this,
                        "Acesso aprovado para '" + u + "'!\n" +
                                "Senha inicial temporária: " + u + "\nO sistema solicitará a troca de senha no primeiro login.",
                        "Sucesso", JOptionPane.INFORMATION_MESSAGE);
            });
            pBtns.add(btnAprovar);

            JButton btnRecusar = new JButton("✖ Recusar Solicitação");
            btnRecusar.addActionListener(e -> {
                int row = table.getSelectedRow();
                if (row < 0) return;
                String u = (String) modelSolicitacoes.getValueAt(row, 0);
                DadosControle d = ControleAcessoManager.carregar();
                d.solicitacoesPendentes.remove(u.toLowerCase());
                ControleAcessoManager.removerArquivoSolicitacao(u.toLowerCase());
                ControleAcessoManager.salvar(d);
                ControleAcessoManager.registrarLog(usuarioLogado, "SOLICITACAO_RECUSADA", "Recusou acesso para: " + u);
                recarregarTodosDados();
            });
            pBtns.add(btnRecusar);

            p.add(pBtns, BorderLayout.SOUTH);
            return p;
        }


        private JComboBox<String> cbFiltroDecisao;

        private JPanel criarAbaSugestoesAdmin() {
            JPanel p = new JPanel(new BorderLayout(8, 8));
            p.setBorder(new EmptyBorder(8, 8, 8, 8));

            // Filtro superior por status/decisão
            JPanel pTopFilter = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
            pTopFilter.add(new JLabel("Filtrar por Status da Análise:"));
            cbFiltroDecisao = new JComboBox<>(new String[]{"Todas as Sugestões", "Pendentes de Análise", "Aceitas / Homologadas", "Rejeitadas"});
            cbFiltroDecisao.setFont(new Font("Segoe UI", Font.PLAIN, 12));
            cbFiltroDecisao.addActionListener(e -> recarregarTodosDados());
            pTopFilter.add(cbFiltroDecisao);
            p.add(pTopFilter, BorderLayout.NORTH);

            String[] cols = {"Analisado?", "Decisão", "Data / Hora", "Usuário", "Módulo", "Subtipo / Banco", "Descrição", "Anexo", "Parecer do Administrador"};
            modelSugestoes = new DefaultTableModel(cols, 0) {
                @Override
                public boolean isCellEditable(int r, int c) { return false; }
                @Override
                public Class<?> getColumnClass(int columnIndex) {
                    if (columnIndex == 0) return Boolean.class;
                    return String.class;
                }
            };
            JTable table = new JTable(modelSugestoes);
            table.setRowHeight(24);
            table.getColumnModel().getColumn(0).setPreferredWidth(75);
            table.getColumnModel().getColumn(1).setPreferredWidth(95);
            table.getColumnModel().getColumn(2).setPreferredWidth(120);
            table.getColumnModel().getColumn(3).setPreferredWidth(100);
            table.getColumnModel().getColumn(4).setPreferredWidth(160);
            table.getColumnModel().getColumn(5).setPreferredWidth(130);
            table.getColumnModel().getColumn(6).setPreferredWidth(220);
            table.getColumnModel().getColumn(7).setPreferredWidth(110);
            table.getColumnModel().getColumn(8).setPreferredWidth(220);

            // Renderizador colorido para a coluna Decisão
            table.getColumnModel().getColumn(1).setCellRenderer(new DefaultTableCellRenderer() {
                @Override
                public Component getTableCellRendererComponent(JTable t, Object val, boolean sel, boolean foc, int row, int col) {
                    Component c = super.getTableCellRendererComponent(t, val, sel, foc, row, col);
                    setHorizontalAlignment(SwingConstants.CENTER);
                    setFont(getFont().deriveFont(Font.BOLD));
                    String s = (val != null) ? val.toString() : "";
                    if ("ACEITO".equalsIgnoreCase(s)) {
                        setForeground(new Color(0, 130, 0));
                    } else if ("REJEITADO".equalsIgnoreCase(s)) {
                        setForeground(new Color(200, 30, 30));
                    } else {
                        setForeground(new Color(200, 120, 0));
                    }
                    return c;
                }
            });

            p.add(new JScrollPane(table), BorderLayout.CENTER);

            // Botões de Ação na barra inferior
            JPanel pBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));

            JButton btnAnalisar = new JButton("✔ Analisar / Definir Decisão (Aceitar / Rejeitar)");
            btnAnalisar.setFont(new Font("Segoe UI", Font.BOLD, 12));
            btnAnalisar.setBackground(new Color(230, 245, 230));
            btnAnalisar.addActionListener(e -> analisarSugestaoAdmin(table));
            pBtns.add(btnAnalisar);

            JButton btnVerDetalhe = new JButton("Ver Detalhes");
            btnVerDetalhe.setFont(new Font("Segoe UI", Font.PLAIN, 11));
            btnVerDetalhe.addActionListener(e -> verDetalhesSugestaoAdmin(table));
            pBtns.add(btnVerDetalhe);

            JButton btnBaixarAnexo = new JButton("Abrir Anexo");
            btnBaixarAnexo.setFont(new Font("Segoe UI", Font.PLAIN, 11));
            btnBaixarAnexo.addActionListener(e -> abrirAnexoAdmin(table));
            pBtns.add(btnBaixarAnexo);

            JButton btnAtualizar = new JButton("Atualizar");
            btnAtualizar.addActionListener(e -> recarregarTodosDados());
            pBtns.add(btnAtualizar);

            p.add(pBtns, BorderLayout.SOUTH);
            return p;
        }

        private void analisarSugestaoAdmin(JTable table) {
            int row = table.getSelectedRow();
            if (row < 0) {
                JOptionPane.showMessageDialog(this, "Selecione uma sugestão na tabela para analisar.", "Aviso", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String dataHora = (String) modelSugestoes.getValueAt(row, 2);
            String user = (String) modelSugestoes.getValueAt(row, 3);
            String desc = (String) modelSugestoes.getValueAt(row, 6);

            DadosControle d = ControleAcessoManager.carregar();
            SugestaoItem itemAlvo = null;
            if (d.sugestoes != null) {
                for (SugestaoItem si : d.sugestoes) {
                    if (si.dataHora.equals(dataHora) && si.usuario.equalsIgnoreCase(user)) {
                        itemAlvo = si;
                        break;
                    }
                }
            }

            if (itemAlvo == null) {
                JOptionPane.showMessageDialog(this, "Sugestão não encontrada nos registros.", "Erro", JOptionPane.ERROR_MESSAGE);
                return;
            }

            JCheckBox chkMarcarAnalisado = new JCheckBox("Marcar como Analisado", itemAlvo.analisado);
            JComboBox<String> cbDecisao = new JComboBox<>(new String[]{"PENDENTE", "ACEITO", "REJEITADO"});
            cbDecisao.setSelectedItem(itemAlvo.decisao != null ? itemAlvo.decisao.toUpperCase() : "PENDENTE");

            JTextArea txtParecer = new JTextArea(itemAlvo.parecerAdmin != null ? itemAlvo.parecerAdmin : "", 4, 30);
            txtParecer.setLineWrap(true);
            txtParecer.setWrapStyleWord(true);

            Object[] fields = {
                    "Usuário: " + itemAlvo.usuario + " (" + itemAlvo.modulo + " - " + itemAlvo.subTipo + ")",
                    "Descrição: " + itemAlvo.descricao,
                    " ",
                    chkMarcarAnalisado,
                    "Decisão da Melhoria:", cbDecisao,
                    "Parecer / Informação do Administrador (Erick Farias):", new JScrollPane(txtParecer)
            };

            int op = JOptionPane.showConfirmDialog(this, fields, "Análise de Sugestão - " + itemAlvo.usuario, JOptionPane.OK_CANCEL_OPTION);
            if (op == JOptionPane.OK_OPTION) {
                itemAlvo.analisado = chkMarcarAnalisado.isSelected();
                itemAlvo.decisao = (String) cbDecisao.getSelectedItem();
                itemAlvo.parecerAdmin = txtParecer.getText().trim();
                itemAlvo.dataAnalise = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date());

                ControleAcessoManager.salvar(d);
                ControleAcessoManager.registrarLog(usuarioLogado, "SUGESTAO_ANALISADA",
                        itemAlvo.usuario + " -> " + itemAlvo.decisao + " (" + itemAlvo.parecerAdmin + ")");
                recarregarTodosDados();
                JOptionPane.showMessageDialog(this, "Análise registrada com sucesso!", "Sucesso", JOptionPane.INFORMATION_MESSAGE);
            }
        }

        private void verDetalhesSugestaoAdmin(JTable table) {
            int row = table.getSelectedRow();
            if (row < 0) return;
            String dt = (String) modelSugestoes.getValueAt(row, 2);
            String u = (String) modelSugestoes.getValueAt(row, 3);
            DadosControle d = ControleAcessoManager.carregar();
            if (d.sugestoes != null) {
                for (SugestaoItem si : d.sugestoes) {
                    if (si.dataHora.equals(dt) && si.usuario.equalsIgnoreCase(u)) {
                        StringBuilder sb = new StringBuilder();
                        sb.append("DETALHES DA SUGESTÃO / MELHORIA:\n");
                        sb.append("--------------------------------------------------\n");
                        sb.append("Usuário:      ").append(si.usuario).append("\n");
                        sb.append("Data/Hora:    ").append(si.dataHora).append("\n");
                        sb.append("Módulo:       ").append(si.modulo).append("\n");
                        sb.append("Subtipo:      ").append(si.subTipo).append("\n");
                        sb.append("Analisado:    ").append(si.analisado ? "SIM" : "NÃO").append("\n");
                        sb.append("Decisão:      ").append(si.decisao).append("\n");
                        sb.append("Data Análise: ").append(si.dataAnalise).append("\n");
                        sb.append("Anexo:        ").append(si.nomeAnexo.isEmpty() ? "Sem anexo" : si.nomeAnexo).append("\n\n");
                        sb.append("Descrição do Usuário:\n").append(si.descricao).append("\n\n");
                        sb.append("Parecer do Administrador:\n").append(si.parecerAdmin.isEmpty() ? "Nenhum parecer cadastrado" : si.parecerAdmin).append("\n");

                        JTextArea ta = new JTextArea(sb.toString(), 14, 50);
                        ta.setEditable(false);
                        ta.setCaretPosition(0);
                        JOptionPane.showMessageDialog(this, new JScrollPane(ta), "Sugestão - " + si.usuario, JOptionPane.INFORMATION_MESSAGE);
                        break;
                    }
                }
            }
        }

        private void abrirAnexoAdmin(JTable table) {
            int row = table.getSelectedRow();
            if (row < 0) return;
            String dt = (String) modelSugestoes.getValueAt(row, 2);
            String u = (String) modelSugestoes.getValueAt(row, 3);
            DadosControle d = ControleAcessoManager.carregar();
            if (d.sugestoes != null) {
                for (SugestaoItem si : d.sugestoes) {
                    if (si.dataHora.equals(dt) && si.usuario.equalsIgnoreCase(u)) {
                        if (si.nomeAnexo == null || si.nomeAnexo.trim().isEmpty()) {
                            JOptionPane.showMessageDialog(this, "Esta sugestão não possui anexo.", "Aviso", JOptionPane.INFORMATION_MESSAGE);
                            return;
                        }
                        File anexo = ControleAcessoManager.localizarAnexo(si.id, si.nomeAnexo);
                        if (anexo != null && anexo.exists()) {
                            try {
                                Desktop.getDesktop().open(anexo);
                            } catch (Exception ex) {
                                JOptionPane.showMessageDialog(this, "Arquivo localizado em: " + anexo.getAbsolutePath(), "Arquivo Salvo", JOptionPane.INFORMATION_MESSAGE);
                            }
                        } else {
                            JOptionPane.showMessageDialog(this, "Arquivo anexo '" + si.nomeAnexo + "' não encontrado nas pastas de rede.", "Não Localizado", JOptionPane.WARNING_MESSAGE);
                        }
                        break;
                    }
                }
            }
        }

        private JPanel criarAbaAuditoria() {
            JPanel p = new JPanel(new BorderLayout(8, 8));
            p.setBorder(new EmptyBorder(8, 8, 8, 8));

            String[] cols = {"Data / Hora", "Usuário", "Ação Realizada", "Detalhes do Evento"};
            modelAuditoria = new DefaultTableModel(cols, 0) {
                public boolean isCellEditable(int r, int c) { return false; }
            };
            JTable table = new JTable(modelAuditoria);
            table.setRowHeight(22);
            table.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
            p.add(new JScrollPane(table), BorderLayout.CENTER);

            JPanel pBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 4));
            JButton btnAtualizar = new JButton("Atualizar Logs");
            btnAtualizar.addActionListener(e -> recarregarTodosDados());
            pBtns.add(btnAtualizar);

            JButton btnExportarLogs = new JButton("Exportar Auditoria (.txt)...");
            btnExportarLogs.addActionListener(e -> {
                JFileChooser fc = new JFileChooser();
                fc.setSelectedFile(new File("auditoria_validador_" + new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()) + ".txt"));
                if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                    try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(fc.getSelectedFile()), "UTF-8"))) {
                        pw.println("RELATORIO DE AUDITORIA E ACESSOS - VALIDADOR SOUL MV");
                        pw.println("Gerado em: " + new Date() + " por " + usuarioLogado);
                        pw.println("====================================================================================================");
                        DadosControle d = ControleAcessoManager.carregar();
                        for (String l : d.logsAuditoria) {
                            pw.println(l);
                        }
                        JOptionPane.showMessageDialog(this, "Logs exportados com sucesso!", "Sucesso", JOptionPane.INFORMATION_MESSAGE);
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(this, "Erro: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
                    }
                }
            });
            pBtns.add(btnExportarLogs);

            p.add(pBtns, BorderLayout.SOUTH);
            return p;
        }

        private void recarregarTodosDados() {
            DadosControle d = ControleAcessoManager.carregar();

            // 1. Tabela Usuários
            modelUsuarios.setRowCount(0);
            for (UsuarioApp u : d.usuarios.values()) {
                String status = u.ativo ? "ATIVO" : "BLOQUEADO";
                String exigir = u.forcarTrocaSenha ? "SIM (Pendente)" : "NÃO (Ok)";
                modelUsuarios.addRow(new Object[]{u.username, u.nomeCompleto, status, u.perfil, exigir, u.dataUltimoAcesso});
            }

            // 2. Tabela Solicitações
            modelSolicitacoes.setRowCount(0);
            for (Map.Entry<String, String> entry : d.solicitacoesPendentes.entrySet()) {
                String u = entry.getKey();
                String[] parts = entry.getValue().split("\\|");
                String data = parts.length > 0 ? parts[0] : "";
                String host = parts.length > 1 ? parts[1] : "";
                modelSolicitacoes.addRow(new Object[]{u, data, host});
            }

            // 3. Tabela Auditoria
            modelAuditoria.setRowCount(0);
            for (int i = d.logsAuditoria.size() - 1; i >= 0; i--) {
                String l = d.logsAuditoria.get(i);
                String[] p = l.split(" \\| ");
                if (p.length >= 4) {
                    if (p.length == 4) {
                        modelAuditoria.addRow(new Object[]{p[0], p[1], p[2], p[3]});
                    } else if (p.length >= 6) {
                        modelAuditoria.addRow(new Object[]{p[0], p[1], p[4], p[5]});
                    }
                }
            }

            // 4. Tabela Sugestões com suporte a checkbox de analisado e filtro de decisão
            if (modelSugestoes != null) {
                modelSugestoes.setRowCount(0);
                String filtro = (cbFiltroDecisao != null) ? (String) cbFiltroDecisao.getSelectedItem() : "Todas as Sugestões";
                if (d.sugestoes != null) {
                    for (int i = d.sugestoes.size() - 1; i >= 0; i--) {
                        SugestaoItem s = d.sugestoes.get(i);
                        // Filtro
                        if ("Pendentes de Análise".equals(filtro) && s.analisado) continue;
                        if ("Aceitas / Homologadas".equals(filtro) && (!s.analisado || !"ACEITO".equalsIgnoreCase(s.decisao))) continue;
                        if ("Rejeitadas".equals(filtro) && (!s.analisado || !"REJEITADO".equalsIgnoreCase(s.decisao))) continue;

                        String dec = s.decisao != null ? s.decisao.toUpperCase() : "PENDENTE";
                        String parecer = s.parecerAdmin != null && !s.parecerAdmin.isEmpty() ? s.parecerAdmin : "-";
                        String anexo = s.nomeAnexo != null && !s.nomeAnexo.isEmpty() ? s.nomeAnexo : "-";

                        modelSugestoes.addRow(new Object[]{
                                Boolean.valueOf(s.analisado),
                                dec,
                                s.dataHora,
                                s.usuario,
                                s.modulo,
                                s.subTipo,
                                s.descricao,
                                anexo,
                                parecer
                        });
                    }
                }
            }
        }
    }

    // --------------------------------------------------------------------------
    // DEMAIS ESTRUTURAS DO VALIDADOR (CNAB 240 / 400, PDF, GUI)
    // --------------------------------------------------------------------------
    public static class ConfigBanco {
        public final String codigo;
        public final String nome;
        public final String manualPdf;
        public final String arquivoPdfLocal;
        public final String urlOnline;
        public final String padraoNomeBanco;
        public final Set<String> versoesHeader;
        public final Set<String> versoesLote;

        public ConfigBanco(String codigo, String nome, String manualPdf, String arquivoPdfLocal,
                           String urlOnline, String padraoNomeBanco,
                           String[] versoesHeader, String[] versoesLote) {
            this.codigo = codigo;
            this.nome = nome;
            this.manualPdf = manualPdf;
            this.arquivoPdfLocal = arquivoPdfLocal;
            this.urlOnline = urlOnline;
            this.padraoNomeBanco = padraoNomeBanco;
            this.versoesHeader = new HashSet<>(Arrays.asList(versoesHeader));
            this.versoesLote = new HashSet<>(Arrays.asList(versoesLote));
        }
    }

    public static final Map<String, ConfigBanco> BANCOS_CNAB240 = new LinkedHashMap<>();

    static {
        BANCOS_CNAB240.put("001", new ConfigBanco("001", "Banco do Brasil",
                "Manual BB Pagamentos CNAB 240 (v087)", "Manual_Banco_do_Brasil_CNAB240.pdf",
                "https://www.bb.com.br", "BANCO DO BRASIL",
                new String[]{"084", "087", "030", "080"}, new String[]{"040", "042", "030", "020"}));

        BANCOS_CNAB240.put("104", new ConfigBanco("104", "Caixa Econômica Federal",
                "Manual Operacional CAIXA CNAB 240 (37.270 v029)", "Manual_Caixa_Economica_CNAB240.pdf",
                "https://www.caixa.gov.br", "CAIXA",
                new String[]{"080", "050", "040"}, new String[]{"041", "040", "030", "020"}));

        BANCOS_CNAB240.put("341", new ConfigBanco("341", "Itaú",
                "Manual SISPAG Itaú CNAB 240 (v085)", "Manual_Itau_Sispag_CNAB240.pdf",
                "https://download.itau.com.br/bankline/sispag_cnab.pdf", "ITAU",
                new String[]{"080", "081", "083", "085", "087"}, new String[]{"040", "030"}));

        BANCOS_CNAB240.put("341_400", new ConfigBanco("341", "Itaú Cobrança 400",
                "Manual Itaú Cobrança CNAB 400", "Manual_Itau_Cobranca_CNAB400.pdf",
                "https://download.itau.com.br", "ITAU",
                new String[]{"01"}, new String[]{"01"}));

        BANCOS_CNAB240.put("237", new ConfigBanco("237", "Bradesco",
                "Manual BRADESCO Multipag CNAB 240", "Manual_Bradesco_Multipag_CNAB240.pdf",
                "https://banco.bradesco", "BRADESCO",
                new String[]{"080", "084", "089", "050"}, new String[]{"040", "045", "030"}));

        BANCOS_CNAB240.put("033", new ConfigBanco("033", "Santander",
                "Manual Santander Pagamentos Fornecedores CNAB 240", "Manual_Santander_Pagamentos_CNAB240.pdf",
                "https://www.santander.com.br", "SANTANDER",
                new String[]{"040", "060", "080", "050"}, new String[]{"040", "030", "020"}));

        BANCOS_CNAB240.put("756", new ConfigBanco("756", "Sicoob",
                "Manual SICOOB Pagamento CNAB 240", "Manual_Sicoob_Pagamentos_CNAB240.pdf",
                "https://www.sicoob.com.br", "SICOOB",
                new String[]{"081", "087", "080", "040"}, new String[]{"040", "030"}));

        BANCOS_CNAB240.put("748", new ConfigBanco("748", "Sicredi",
                "Manual SICREDI Pagamentos CNAB 240", "Manual_Sicredi_Pagamentos_CNAB240.pdf",
                "https://www.sicredi.com.br", "SICREDI",
                new String[]{"080", "082", "040"}, new String[]{"040", "030"}));
    }

    // Componentes da Tela Principal
    private JComboBox<String> cbLayout;
    private JButton btnAbrirManual;
    private JButton btnPainelAdmin;
    private JButton btnGeradorSql;
    private JTextField txtArquivo;
    private JButton btnProcurar;
    private JButton btnValidar;
    private JButton btnExportarPdf;
    private JButton btnExportarTxt;
    private DashboardCnabResumo dashboardCnab;
    private JLabel lblStatus;
    private JTable tabelaErros;
    private DefaultTableModel tableModel;
    private TableRowSorter<DefaultTableModel> sorter;
    private JTextField txtFiltro;
    private JLabel lblResumo;
    private JTabbedPane mainTabs;
    private JEditorPane txtNovidades;
    private JButton btnVerificarAtualizacao;

    private List<Inconsistencia> listaInconsistencias = new ArrayList<>();
    private List<String> linhasArquivo = new ArrayList<>();
    private List<byte[]> linhasRaw = new ArrayList<>();
    private ConfigBanco bancoAtual = BANCOS_CNAB240.get("001");

    public ValidadorCnabApp() {
        super("Validador ERP - SOUL MV [" + VERSAO_APP + " - " + DATA_MODIFICACAO + "]");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1240, 750);
        setMinimumSize(new Dimension(1000, 580));
        setLocationRelativeTo(null);

        initComponents();
    }

    private void initComponents() {
        JPanel contentPane = new JPanel(new BorderLayout(10, 10));
        contentPane.setBackground(TemaSoulHtml5.BG_APP);
        contentPane.setBorder(new EmptyBorder(12, 14, 12, 14));
        setContentPane(contentPane);

        // --- PAINEL SUPERIOR (Card Moderno HTML5) ---
        TemaSoulHtml5.CardPanel panelTop = new TemaSoulHtml5.CardPanel(12, Color.WHITE, TemaSoulHtml5.CARD_BORDER);
        panelTop.setLayout(new BoxLayout(panelTop, BoxLayout.Y_AXIS));
        panelTop.setBorder(new EmptyBorder(12, 14, 12, 14));

        // Linha 1: Layout do Banco + Botão Manual + Botão Admin
        JPanel rowLayout = new JPanel(new BorderLayout(8, 4));

        JPanel rowLayoutLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        rowLayoutLeft.add(new JLabel("Banco / Manual PDF:"));
        cbLayout = new JComboBox<>(new String[]{
                "Automático (Detectar pelo arquivo)",
                "Banco do Brasil (001) - Manual BB Pagamentos CNAB 240",
                "Caixa Econômica (104) - Manual CAIXA CNAB 240 (37.270 v029)",
                "Itaú (341) - Manual Sispag CNAB 240 (v085)",
                "Bradesco (237) - Manual Multipag CNAB 240",
                "Santander (033) - Manual Santander Fornecedores CNAB 240",
                "Sicoob (756) - Manual Sicoob Pagamentos CNAB 240",
                "Sicredi (748) - Manual Sicredi Pagamentos CNAB 240",
                "Itaú (341) - Cobrança Bancária CNAB 400"
        });
        cbLayout.setPreferredSize(new Dimension(450, 26));
        cbLayout.addActionListener(e -> atualizarEstadoBotaoManual());
        rowLayoutLeft.add(cbLayout);

        btnAbrirManual = TemaSoulHtml5.criarBotaoSecundario("Salvar Manual (PDF)", null);
        btnAbrirManual.setPreferredSize(new Dimension(185, 28));
        btnAbrirManual.setEnabled(false);
        btnAbrirManual.setToolTipText("Selecione um banco específico para salvar o manual oficial em PDF.");
        btnAbrirManual.addActionListener(e -> abrirManualDoBancoSelecionado());
        rowLayoutLeft.add(btnAbrirManual);

        rowLayout.add(rowLayoutLeft, BorderLayout.CENTER);

        // Botões de Ações Administrativas e Ferramentas
        JPanel rowLayoutRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));

        JButton btnAbrirWeb = TemaSoulHtml5.criarBotaoPrimario("🌐 Abrir Portal Web (Navegador)", null);
        btnAbrirWeb.setPreferredSize(new Dimension(240, 28));
        btnAbrirWeb.setToolTipText("Abre o Validador ERP diretamente no navegador web (Chrome/Edge) na intranet");
        btnAbrirWeb.addActionListener(e -> abrirPortalWebNavegador());
        rowLayoutRight.add(btnAbrirWeb);

        Icon icoPapelSql = criarIconePapelSql(16, new Color(40, 120, 60));
        btnGeradorSql = TemaSoulHtml5.criarBotaoSecundario("Gerar SQL Layout...", icoPapelSql);
        btnGeradorSql.setPreferredSize(new Dimension(170, 28));
        btnGeradorSql.setToolTipText("Gerar script SQL de insert de Layout de Banco para SOUL MV (com opção J52 PIX)");
        btnGeradorSql.addActionListener(e -> abrirGeradorSqlLayout());
        rowLayoutRight.add(btnGeradorSql);

        Icon icoAdmin = criarIconeAdminBoneco(16, new Color(25, 75, 140));
        btnPainelAdmin = TemaSoulHtml5.criarBotaoSecundario("Painel Admin", icoAdmin);
        btnPainelAdmin.setPreferredSize(new Dimension(135, 28));
        btnPainelAdmin.setToolTipText("Controle de Acessos, Usuários Autorizados e Auditoria");
        btnPainelAdmin.addActionListener(e -> abrirPainelAdmin());
        // Somente exibe/habilita se o usuário for ADMIN
        if (!"ADMIN".equals(perfilLogado)) {
            btnPainelAdmin.setEnabled(false);
            btnPainelAdmin.setToolTipText("Apenas o administrador (Erick Farias) tem acesso a este painel.");
        }
        rowLayoutRight.add(btnPainelAdmin);
        rowLayout.add(rowLayoutRight, BorderLayout.EAST);

        panelTop.add(rowLayout);

        // Linha 2: Arquivo
        JPanel rowFile = new JPanel(new BorderLayout(8, 4));
        rowFile.setBorder(new EmptyBorder(4, 8, 4, 8));
        JLabel lblArq = new JLabel("Arquivo (.rem/.txt): ");
        lblArq.setPreferredSize(new Dimension(120, 26));
        rowFile.add(lblArq, BorderLayout.WEST);

        txtArquivo = new JTextField();
        txtArquivo.setFont(new Font("Consolas", Font.PLAIN, 12));
        rowFile.add(txtArquivo, BorderLayout.CENTER);

        JPanel panelFileBtns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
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

        // --- PAINEL DA ABA DE REMESSA CNAB (Contém o Seletor de Banco/Arquivo no topo + Tabela Central) ---
        JPanel panelAbaCnab = new JPanel(new BorderLayout(0, 8));
        panelAbaCnab.setBorder(new EmptyBorder(6, 6, 6, 6));
        panelAbaCnab.add(panelTop, BorderLayout.NORTH);

        // --- PAINEL CENTRAL (TABELA E RESULTADOS CNAB) ---
        JPanel panelCenter = new JPanel(new BorderLayout(0, 8));

        lblStatus = new JLabel(" Selecione o arquivo de remessa (.rem/.txt) e clique em 'VALIDAR ARQUIVO'.", JLabel.LEFT);
        lblStatus.setOpaque(true);
        lblStatus.setBackground(new Color(240, 240, 240));
        lblStatus.setForeground(new Color(60, 60, 60));
        lblStatus.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblStatus.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(210, 210, 210), 1),
                new EmptyBorder(8, 12, 8, 12)
        ));
        JPanel pNorthStatus = new JPanel(new BorderLayout(0, 4));
        pNorthStatus.setOpaque(false);
        pNorthStatus.add(lblStatus, BorderLayout.NORTH);
        dashboardCnab = new DashboardCnabResumo();
        pNorthStatus.add(dashboardCnab, BorderLayout.SOUTH);
        panelCenter.add(pNorthStatus, BorderLayout.NORTH);

        // Barra de Filtro Rápido
        JPanel panelFiltro = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 4));
        panelFiltro.add(new JLabel("Filtrar resultado:"));
        txtFiltro = new JTextField(25);
        txtFiltro.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyReleased(java.awt.event.KeyEvent evt) {
                String text = txtFiltro.getText();
                if (text.trim().length() == 0) {
                    sorter.setRowFilter(null);
                } else {
                    sorter.setRowFilter(RowFilter.regexFilter("(?i)" + text));
                }
            }
        });
        panelFiltro.add(txtFiltro);
        panelFiltro.add(new JLabel("(digite texto para filtrar)"));

        JButton btnRaioX = TemaSoulHtml5.criarBotaoSecundario("🔍 Raio-X / Traduzir Linha Selecionada", null);
        btnRaioX.setPreferredSize(new Dimension(245, 26));
        btnRaioX.setToolTipText("Abre o visualizador amigável decodificando todos os campos da linha selecionada");
        btnRaioX.addActionListener(e -> abrirRaioXLinhaSelecionada());
        panelFiltro.add(btnRaioX);

        // Tabela de Inconsistências
        String[] colunas = {"Gravidade", "Linha", "Segmento", "Posição", "Campo", "Valor Encontrado", "O que deveria ser (Manual Oficial PDF)"};
        tableModel = new DefaultTableModel(colunas, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        tabelaErros = new JTable(tableModel);
        tabelaErros.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        tabelaErros.setRowHeight(24);
        tabelaErros.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 12));
        tabelaErros.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);

        sorter = new TableRowSorter<>(tableModel);
        tabelaErros.setRowSorter(sorter);
        TemaSoulHtml5.estilizarTabelaHtml5(tabelaErros);

        tabelaErros.getColumnModel().getColumn(0).setPreferredWidth(80);
        tabelaErros.getColumnModel().getColumn(0).setMaxWidth(90);
        tabelaErros.getColumnModel().getColumn(1).setPreferredWidth(60);
        tabelaErros.getColumnModel().getColumn(1).setMaxWidth(70);
        tabelaErros.getColumnModel().getColumn(2).setPreferredWidth(140);
        tabelaErros.getColumnModel().getColumn(3).setPreferredWidth(90);
        tabelaErros.getColumnModel().getColumn(3).setMaxWidth(100);
        tabelaErros.getColumnModel().getColumn(4).setPreferredWidth(210);
        tabelaErros.getColumnModel().getColumn(5).setPreferredWidth(170);
        tabelaErros.getColumnModel().getColumn(6).setPreferredWidth(430);

        tabelaErros.setDefaultRenderer(Object.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
                                                           boolean hasFocus, int row, int column) {
                Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
                String tipo = (String) table.getValueAt(row, 0);

                if (!isSelected) {
                    if ("ERRO".equals(tipo)) {
                        c.setBackground(new Color(255, 240, 240));
                        if (column == 0) {
                            c.setForeground(new Color(180, 0, 0));
                            setFont(getFont().deriveFont(Font.BOLD));
                        } else {
                            c.setForeground(Color.BLACK);
                        }
                    } else {
                        c.setBackground(new Color(255, 252, 240));
                        if (column == 0) {
                            c.setForeground(new Color(180, 100, 0));
                            setFont(getFont().deriveFont(Font.BOLD));
                        } else {
                            c.setForeground(Color.BLACK);
                        }
                    }
                } else {
                    c.setBackground(table.getSelectionBackground());
                    c.setForeground(table.getSelectionForeground());
                }

                if (column == 0 || column == 1 || column == 3) {
                    setHorizontalAlignment(JLabel.CENTER);
                } else {
                    setHorizontalAlignment(JLabel.LEFT);
                }

                return c;
            }
        });

        tabelaErros.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    mostrarDetalhesInconsistencia();
                }
            }
        });

        JPanel panelTableWrapper = new JPanel(new BorderLayout());
        panelTableWrapper.add(panelFiltro, BorderLayout.NORTH);
        panelTableWrapper.add(new JScrollPane(tabelaErros), BorderLayout.CENTER);

        panelCenter.add(panelTableWrapper, BorderLayout.CENTER);
        panelAbaCnab.add(panelCenter, BorderLayout.CENTER);

        // --- ABAS PRINCIPAIS DO SISTEMA (NOVIDADES DA VERSÃO & VALIDADOR) ---
        mainTabs = new JTabbedPane();
        TemaSoulHtml5.estilizarTabbedPane(mainTabs);

        // Aba 1: Novidades da Versão com Ícone de Livro
        Icon iconLivro = criarIconeLivro(16, new Color(25, 75, 140));
        mainTabs.addTab(" Novidades da Versão ", iconLivro, criarPainelNovidades());

        // Aba 2: Validação de Remessa CNAB com Ícone de Moeda ($)
        Icon iconMoeda = criarIconeMoedaDolar(16, new Color(210, 140, 20));
        mainTabs.addTab(" Validação de Remessa CNAB ", iconMoeda, panelAbaCnab);

        // Aba 3: Importação Contábil e Financeiro com Símbolo da Contabilidade (Balança)
        Icon iconContabil = criarIconeContabilidade(16, new Color(40, 110, 180));
        PainelImportacaoContabil painelContabil = new PainelImportacaoContabil();
        mainTabs.addTab(" Importação Contábil e Financeiro ", iconContabil, painelContabil);

        // Aba 4: Canal de Sugestões e Melhorias dos Usuários com Ícone de Ideia
        Icon iconSugestao = criarIconeSugestao(16, new Color(230, 150, 10));
        mainTabs.addTab(" Sugestão ", iconSugestao, criarPainelSugestoesUsuario());

        // Alternador de visibilidade dos botões de exportação e resumo conforme a aba selecionada
        mainTabs.addChangeListener(e -> {
            int selIdx = mainTabs.getSelectedIndex();
            // Apenas a aba 1 (Validação de Remessa CNAB) exibe os botões de exportar relatório e o resumo bancário
            boolean isAbaCnab = (selIdx == 1);
            lblResumo.setVisible(isAbaCnab);
            btnExportarPdf.setVisible(isAbaCnab);
            btnExportarTxt.setVisible(isAbaCnab);
        });

        contentPane.add(mainTabs, BorderLayout.CENTER);

        // --- PAINEL INFERIOR (RESUMO + AUTOR / CRÉDITOS COM DATA E VERSÃO + EXPORTAR) ---
        JPanel panelBottom = new JPanel(new BorderLayout(8, 6));
        panelBottom.setBorder(new EmptyBorder(6, 4, 4, 4));

        lblResumo = new JLabel("Total de registros: 0 | Inconsistências: 0");
        lblResumo.setFont(new Font("Segoe UI", Font.BOLD, 12));
        lblResumo.setForeground(new Color(50, 50, 50));
        panelBottom.add(lblResumo, BorderLayout.WEST);

        JPanel panelRightBottom = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));

        Icon icoPdf = criarIconePdf(16);
        btnExportarPdf = TemaSoulHtml5.criarBotaoSucesso("Exportar Relatório (PDF)...", icoPdf);
        btnExportarPdf.setPreferredSize(new Dimension(215, 30));
        btnExportarPdf.addActionListener(e -> exportarRelatorioPdf());
        panelRightBottom.add(btnExportarPdf);

        Icon icoTxt = criarIconeTxt(16);
        btnExportarTxt = TemaSoulHtml5.criarBotaoSecundario("TXT...", icoTxt);
        btnExportarTxt.setPreferredSize(new Dimension(90, 30));
        btnExportarTxt.addActionListener(e -> exportarRelatorioTxt());
        panelRightBottom.add(btnExportarTxt);

        // Bloco de Identificação, Versão, Datas e Usuário no canto inferior direito
        String textoAutor = String.format("Idealizado por: %s   •   Versão: %s   •   Criado em: %s   •   Modificado em: %s   •   Usuário: %s",
                AUTOR, VERSAO_APP, DATA_CRIACAO, DATA_MODIFICACAO, usuarioLogado);

        JLabel lblAutor = new JLabel(textoAutor);
        lblAutor.setFont(new Font("Segoe UI", Font.PLAIN, 10)); // Ajustado: um pouco menor e discreto
        lblAutor.setForeground(new Color(40, 70, 120));
        panelRightBottom.add(lblAutor);

        // Por padrão inicia na aba 0 (Novidades), portanto esconde controles do CNAB
        lblResumo.setVisible(false);
        btnExportarPdf.setVisible(false);
        btnExportarTxt.setVisible(false);

        panelBottom.add(panelRightBottom, BorderLayout.EAST);
        contentPane.add(panelBottom, BorderLayout.SOUTH);
    }



    private JPanel criarPainelImportacaoFolhaBloqueado() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setBackground(new Color(248, 249, 252));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(10, 10, 10, 10);
        gbc.gridx = 0; gbc.gridy = 0;

        JLabel lblIcon = new JLabel("🔒", JLabel.CENTER);
        lblIcon.setFont(new Font("Segoe UI", Font.PLAIN, 48));
        p.add(lblIcon, gbc);

        gbc.gridy = 1;
        JLabel lblTitulo = new JLabel("Validador de Layout de Importação de Folha", JLabel.CENTER);
        lblTitulo.setFont(new Font("Segoe UI", Font.BOLD, 18));
        lblTitulo.setForeground(new Color(25, 75, 140));
        p.add(lblTitulo, gbc);

        gbc.gridy = 2;
        JLabel lblDesc = new JLabel("<html><center>Este módulo está em desenvolvimento e será disponibilizado na próxima atualização.<br>" +
                "Ele permitirá validar os arquivos de remessa e layout de importação da Folha de Pagamento para o SOUL MV.<br><br>" +
                "<b>Status: Bloqueado / Em Construção</b></center></html>", JLabel.CENTER);
        lblDesc.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        lblDesc.setForeground(new Color(100, 100, 100));
        p.add(lblDesc, gbc);

        return p;
    }


    // --------------------------------------------------------------------------
    // MÉTODOS DE DESENHO DE ÍCONES PARA AS ABAS (LIVRO, MOEDA $, CONTABILIDADE)
    // --------------------------------------------------------------------------


    public static Icon criarIconePdf(int size) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(210, 45, 45));
        g.fillRoundRect(2, 1, size - 4, size - 2, 3, 3);
        g.setColor(Color.WHITE);
        g.setFont(new Font("Segoe UI", Font.BOLD, 9));
        g.drawString("PDF", 2, size - 4);
        g.dispose();
        return new ImageIcon(img);
    }

    public static Icon criarIconeTxt(int size) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(60, 90, 130));
        g.drawRoundRect(2, 1, size - 4, size - 2, 2, 2);
        g.setColor(new Color(80, 110, 150));
        g.drawLine(5, 5, size - 5, 5);
        g.drawLine(5, 8, size - 5, 8);
        g.drawLine(5, 11, size - 7, 11);
        g.dispose();
        return new ImageIcon(img);
    }

    public static Icon criarIconeSugestao(int size, Color cor) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(245, 185, 30));
        g.fillOval(size / 4, 1, size / 2, size / 2);
        g.setColor(new Color(170, 120, 15));
        g.drawOval(size / 4, 1, size / 2, size / 2);
        g.setColor(new Color(120, 130, 140));
        g.fillRect(size / 2 - 2, size / 2 + 1, 4, 4);
        g.dispose();
        return new ImageIcon(img);
    }

        public static Icon criarIconeAtualizacao(int size, Color cor) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(cor);
        g.setStroke(new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawArc(2, 2, size - 5, size - 5, 45, 250);
        int[] xPts = {size - 4, size - 1, size - 6};
        int[] yPts = {2, 6, 8};
        g.fillPolygon(xPts, yPts, 3);
        g.dispose();
        return new ImageIcon(img);
    }

    public static Icon criarIconePapelSql(int size, Color cor) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(248, 250, 255));
        g.fillRect(3, 1, size - 6, size - 2);
        g.setColor(cor);
        g.drawRect(3, 1, size - 6, size - 2);
        g.setColor(new Color(40, 120, 60));
        g.drawLine(5, 5, size - 5, 5);
        g.drawLine(5, 8, size - 5, 8);
        g.drawLine(5, 11, size - 7, 11);
        g.dispose();
        return new ImageIcon(img);
    }

    public static Icon criarIconeAdminBoneco(int size, Color cor) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(cor);
        int headSize = size / 3;
        g.fillOval(size / 2 - headSize / 2, 2, headSize, headSize);
        g.fillArc(2, size / 2, size - 4, size / 2 + 2, 0, 180);
        g.dispose();
        return new ImageIcon(img);
    }

        public static Icon criarIconeLivro(int size, Color cor) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Capa
        g.setColor(cor);
        g.fillRoundRect(1, 1, size - 2, size - 2, 3, 3);
        // Lombada
        g.setColor(new Color(15, 45, 90));
        g.fillRect(1, 1, 4, size - 2);
        // Páginas
        g.setColor(Color.WHITE);
        g.fillRect(6, 3, size - 8, size - 6);
        // Linhas de texto
        g.setColor(new Color(160, 175, 200));
        g.drawLine(8, 6, size - 4, 6);
        g.drawLine(8, 9, size - 4, 9);
        g.drawLine(8, 12, size - 6, 12);

        g.dispose();
        return new ImageIcon(img);
    }

    public static Icon criarIconeMoedaDolar(int size, Color cor) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Moeda redonda
        g.setColor(new Color(235, 165, 25));
        g.fillOval(1, 1, size - 2, size - 2);
        g.setColor(new Color(175, 115, 10));
        g.drawOval(1, 1, size - 3, size - 3);

        // Símbolo $
        g.setColor(Color.WHITE);
        g.setFont(new Font("Segoe UI", Font.BOLD, 12));
        FontMetrics fm = g.getFontMetrics();
        int x = (size - fm.stringWidth("$")) / 2;
        int y = ((size - fm.getHeight()) / 2) + fm.getAscent();
        g.drawString("$", x, y);

        g.dispose();
        return new ImageIcon(img);
    }

    public static Icon criarIconeContabilidade(int size, Color cor) {
        java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(size, size, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Símbolo Oficial da Balança Contábil
        g.setColor(cor);
        // Haste vertical e base
        g.fillRect(size / 2 - 1, 2, 2, size - 6);
        g.fillRect(4, size - 3, size - 8, 2);
        // Haste horizontal
        g.fillRect(2, 4, size - 4, 2);
        // Correntes e pratos
        g.drawLine(3, 5, 3, 9);
        g.drawLine(size - 4, 5, size - 4, 9);
        g.fillArc(1, 8, 5, 4, 180, 180);
        g.fillArc(size - 6, 8, 5, 4, 180, 180);

        g.dispose();
        return new ImageIcon(img);
    }


    private JPanel criarPainelSugestoesUsuario() {
        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(12, 15, 12, 15));

        // Banner informativo
        JPanel pBanner = new JPanel(new BorderLayout(4, 4));
        pBanner.setBackground(new Color(25, 75, 140));
        pBanner.setBorder(new EmptyBorder(10, 12, 10, 12));
        JLabel lblTit = new JLabel("Canal de Sugestões, Melhorias e Validações");
        lblTit.setFont(new Font("Segoe UI", Font.BOLD, 15));
        lblTit.setForeground(Color.WHITE);
        JLabel lblSub = new JLabel("Envie ideias de aprimoramento e novos layouts com anexo de até 50 MB para análise de Erick Farias");
        lblSub.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        lblSub.setForeground(new Color(225, 238, 255));
        pBanner.add(lblTit, BorderLayout.NORTH);
        pBanner.add(lblSub, BorderLayout.SOUTH);
        p.add(pBanner, BorderLayout.NORTH);

        // Formulário
        JPanel pForm = new JPanel(new GridBagLayout());
        pForm.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createTitledBorder(" Dados da Sugestão / Solicitação de Melhoria "),
                new EmptyBorder(10, 12, 10, 12)
        ));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // 1. Usuário Solicitante (Fixado com usuário logado)
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0.18;
        pForm.add(new JLabel("Usuário Solicitante:"), gbc);

        gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 0.82;
        JTextField txtSugUser = new JTextField(usuarioLogado != null && !usuarioLogado.isEmpty() ? usuarioLogado : System.getProperty("user.name"));
        txtSugUser.setEditable(false);
        txtSugUser.setFont(new Font("Segoe UI", Font.BOLD, 12));
        txtSugUser.setBackground(new Color(245, 245, 245));
        pForm.add(txtSugUser, gbc);

        // 2. Módulo (Remessa CNAB ou Importação Contábil e Financeiro)
        gbc.gridx = 0; gbc.gridy = 1;
        pForm.add(new JLabel("Módulo Relacionado:"), gbc);

        gbc.gridx = 1; gbc.gridy = 1;
        JComboBox<String> cbModuloSug = new JComboBox<>(new String[]{
                "Validação de Remessa CNAB (Bancos)",
                "Importação Contábil e Financeiro"
        });
        cbModuloSug.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        pForm.add(cbModuloSug, gbc);

        // 3. Subtipo / Banco Dinâmico
        gbc.gridx = 0; gbc.gridy = 2;
        JLabel lblSubTipo = new JLabel("Banco Selecionado:");
        pForm.add(lblSubTipo, gbc);

        gbc.gridx = 1; gbc.gridy = 2;
        JComboBox<String> cbSubTipo = new JComboBox<>(new String[]{
                "Santander (033)", "Itaú (341)", "Banco do Brasil (001)", "Bradesco (237)",
                "Caixa Econômica (104)", "Sicoob (756)", "Banrisul (041)", "Safra (422)", "Outro Banco / Novo Layout"
        });
        cbSubTipo.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        pForm.add(cbSubTipo, gbc);

        // Alternar lista dinâmica
        cbModuloSug.addActionListener(e -> {
            int sel = cbModuloSug.getSelectedIndex();
            cbSubTipo.removeAllItems();
            if (sel == 0) {
                lblSubTipo.setText("Banco Selecionado:");
                cbSubTipo.addItem("Santander (033)");
                cbSubTipo.addItem("Itaú (341)");
                cbSubTipo.addItem("Banco do Brasil (001)");
                cbSubTipo.addItem("Bradesco (237)");
                cbSubTipo.addItem("Caixa Econômica (104)");
                cbSubTipo.addItem("Sicoob (756)");
                cbSubTipo.addItem("Banrisul (041)");
                cbSubTipo.addItem("Safra (422)");
                cbSubTipo.addItem("Outro Banco / Novo Layout");
            } else {
                lblSubTipo.setText("Tipo de Importação:");
                cbSubTipo.addItem("Folha de Pagamento - Contabilidade (136 posições - O_PAGAMENTO)");
                cbSubTipo.addItem("Contas a Pagar");
                cbSubTipo.addItem("Contas a Receber");
                cbSubTipo.addItem("Fornecedores");
                cbSubTipo.addItem("Caixa");
                cbSubTipo.addItem("Custos");
                cbSubTipo.addItem("Patrimônio");
                cbSubTipo.addItem("Outro Layout Contábil/Financeiro");
            }
        });

        // 4. Campo de texto aberto para descrever a sugestão
        gbc.gridx = 0; gbc.gridy = 3;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        pForm.add(new JLabel("Descreva sua Sugestão:"), gbc);

        gbc.gridx = 1; gbc.gridy = 3;
        gbc.weighty = 0.5;
        gbc.fill = GridBagConstraints.BOTH;
        JTextArea txtDescricaoSug = new JTextArea(6, 40);
        txtDescricaoSug.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        txtDescricaoSug.setLineWrap(true);
        txtDescricaoSug.setWrapStyleWord(true);
        JScrollPane spDesc = new JScrollPane(txtDescricaoSug);
        pForm.add(spDesc, gbc);

        // 5. Anexo de arquivo (máximo 50 MB)
        gbc.gridx = 0; gbc.gridy = 4;
        gbc.weighty = 0;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        pForm.add(new JLabel("Arquivo Anexo (máx 50 MB):"), gbc);

        gbc.gridx = 1; gbc.gridy = 4;
        JPanel pAnexo = new JPanel(new BorderLayout(6, 0));
        JTextField txtAnexoPath = new JTextField();
        txtAnexoPath.setEditable(false);
        txtAnexoPath.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        pAnexo.add(txtAnexoPath, BorderLayout.CENTER);

        final File[] fileAnexoHolder = new File[1];

        JButton btnAnexar = new JButton("Anexar Arquivo...");
        btnAnexar.addActionListener(e -> {
            JFileChooser fc = new JFileChooser();
            fc.setDialogTitle("Selecione um arquivo de evidência, layout ou documentação (Máx. 50 MB)");
            if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
                File sel = fc.getSelectedFile();
                long maxBytes = 50L * 1024L * 1024L; // 50 MB
                if (sel.length() > maxBytes) {
                    JOptionPane.showMessageDialog(this,
                            "O arquivo selecionado possui " + String.format("%.2f MB", sel.length() / (1024.0 * 1024.0)) +
                                    ". O tamanho máximo permitido é de 50 MB.",
                            "Arquivo Muito Grande", JOptionPane.WARNING_MESSAGE);
                    return;
                }
                fileAnexoHolder[0] = sel;
                txtAnexoPath.setText(sel.getName() + " (" + String.format("%.2f MB", sel.length() / (1024.0 * 1024.0)) + ")");
            }
        });
        pAnexo.add(btnAnexar, BorderLayout.EAST);
        pForm.add(pAnexo, gbc);

        p.add(pForm, BorderLayout.CENTER);

        // Botões de Enviar e Limpar
        JPanel pBtnsSug = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 5));
        JButton btnLimpar = new JButton("Limpar");
        btnLimpar.addActionListener(e -> {
            txtDescricaoSug.setText("");
            txtAnexoPath.setText("");
            fileAnexoHolder[0] = null;
        });
        pBtnsSug.add(btnLimpar);

        JButton btnEnviarSugestao = new JButton("Enviar Sugestão para Erick Farias");
        btnEnviarSugestao.setFont(new Font("Segoe UI", Font.BOLD, 12));
        btnEnviarSugestao.setBackground(new Color(225, 245, 225));
        btnEnviarSugestao.addActionListener(e -> {
            String desc = txtDescricaoSug.getText().trim();
            if (desc.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Por favor, digite a descrição da sua sugestão antes de enviar.", "Aviso", JOptionPane.WARNING_MESSAGE);
                txtDescricaoSug.requestFocus();
                return;
            }
            String mod = (String) cbModuloSug.getSelectedItem();
            String sub = (String) cbSubTipo.getSelectedItem();
            String u = txtSugUser.getText().trim();
            File anexo = fileAnexoHolder[0];

            setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
            try {
                SugestaoItem item = new SugestaoItem(u, mod, sub, desc, anexo != null ? anexo.getName() : "", anexo != null ? anexo.length() : 0);
                ControleAcessoManager.registrarSugestao(item, anexo);
                JOptionPane.showMessageDialog(this,
                        "Sua sugestão foi enviada com sucesso para Erick Farias!\n" +
                                "Obrigado por contribuir para a evolução do Validador ERP.",
                        "Sugestão Enviada", JOptionPane.INFORMATION_MESSAGE);
                txtDescricaoSug.setText("");
                txtAnexoPath.setText("");
                fileAnexoHolder[0] = null;
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Erro ao enviar sugestão: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
            } finally {
                setCursor(Cursor.getDefaultCursor());
            }
        });
        pBtnsSug.add(btnEnviarSugestao);

        p.add(pBtnsSug, BorderLayout.SOUTH);
        return p;
    }

    private JPanel criarPainelNovidades() {
        TemaSoulHtml5.CardPanel p = new TemaSoulHtml5.CardPanel(14, Color.WHITE, TemaSoulHtml5.CARD_BORDER);
        p.setLayout(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(14, 16, 14, 16));

        txtNovidades = new JEditorPane();
        txtNovidades.setContentType("text/html");
        txtNovidades.setEditable(false);
        txtNovidades.setText(gerarHtmlNovidades());
        txtNovidades.setCaretPosition(0);

        JScrollPane sp = new JScrollPane(txtNovidades);
        sp.setBorder(BorderFactory.createLineBorder(TemaSoulHtml5.CARD_BORDER, 1));
        p.add(sp, BorderLayout.CENTER);

        JPanel pBotoesNovidades = new JPanel(new BorderLayout());
        pBotoesNovidades.setOpaque(false);

        JPanel pLeftNovidades = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 5));
        pLeftNovidades.setOpaque(false);
        Icon icoCheckUpd = criarIconeAtualizacao(16, new Color(25, 75, 140));
        JButton btnCheckUpdNovidades = TemaSoulHtml5.criarBotaoSecundario("Verificar Atualização", icoCheckUpd);
        btnCheckUpdNovidades.setPreferredSize(new Dimension(185, 30));
        btnCheckUpdNovidades.setToolTipText("Verificar se há novas versões disponíveis na rede corporativa.");
        btnCheckUpdNovidades.addActionListener(e -> verificarAtualizacaoManual(true));
        pLeftNovidades.add(btnCheckUpdNovidades);
        pBotoesNovidades.add(pLeftNovidades, BorderLayout.WEST);

        JPanel pRightNovidades = new JPanel(new FlowLayout(FlowLayout.RIGHT, 0, 5));
        pRightNovidades.setOpaque(false);
        JButton btnIrValidar = TemaSoulHtml5.criarBotaoPrimario("Prosseguir para Validação de Remessa ➔", null);
        btnIrValidar.setPreferredSize(new Dimension(290, 30));
        btnIrValidar.addActionListener(e -> mainTabs.setSelectedIndex(1));
        pRightNovidades.add(btnIrValidar);
        pBotoesNovidades.add(pRightNovidades, BorderLayout.EAST);

        p.add(pBotoesNovidades, BorderLayout.SOUTH);
        return p;
    }

    private String gerarHtmlNovidades() {
        return "<html><body style='font-family:Segoe UI, sans-serif; color:#252525; padding:12px;'>" +
                "<div style='background-color:#123a73; color:#ffffff; padding:16px; border-radius:8px;'>" +
                "<h2 style='margin:0 0 4px 0;'>✨ Validador ERP SOUL MV — Versão " + VERSAO_APP + " (Homologação Visual HTML5)</h2>" +
                "<p style='margin:0; font-size:11px; color:#dcebff;'>Idealizado por: <b>" + AUTOR + "</b> | Data de Modificação: <b>" + DATA_MODIFICACAO + "</b> | Ambiente: <b>Homologação Local</b></p>" +
                "</div>" +
                "<div style='margin-top:16px;'>" +
                "<h3 style='color:#123a73; border-bottom:2px solid #123a73; padding-bottom:4px; margin-bottom:8px;'>🚀 Novidades da Versão " + VERSAO_APP + " (Para sua Análise):</h3>" +
                "<ul style='line-height:1.6; font-size:12px;'>" +
                "<li><b>🎨 Restruturação Visual Completa (Padrão SOUL MV HTML5):</b> Nova interface corporativa moderna com paleta de cores limpa (#F4F6FA), cards brancos flutuantes com cantos arredondados, cabeçalho em gradiente institucional, botões flat com efeitos hover e tabelas zebradas de alta legibilidade.</li>" +
                "<li><b>🔍 Raio-X & Tradutor do CNAB (Ponto 1):</b> Novo botão <i>'🔍 Raio-X / Traduzir Linha Selecionada'</i> que decodifica qualquer linha bruta de 240 posições em uma tabela amigável, traduzindo automaticamente nomes de bancos, agência/conta com traço, datas (DD/MM/AAAA), valores monetários (R$ 0,00) e CPFs/CNPJs sem necessidade de abrir manuais.</li>" +
                "<li><b>⚠️ Detector de Pagamentos em Duplicidade (Ponto 2):</b> Motor de auditoria inteligente que alerta pagamentos idênticos no mesmo lote (mesmo código de barras de boletos, mesmas faturas de concessionárias ou mesmo favorecido + mesmo valor em TED/PIX), prevenindo pagamentos em dobro pela tesouraria.</li>" +
                "<li><b>📊 Dashboard Executivo da Remessa CNAB (Ponto 5):</b> Cartões visuais no topo da tela bancária exibindo instantaneamente o Banco Detectado, Total de Pagamentos, Valor Total do Lote (R$), Composição por tipo (PIX, TED, Boletos e Contas) e Status Geral da Auditoria.</li>" +
                "<li><b>📊 Dashboard Amigável da Importação Contábil & Folha:</b> Novo botão <i>'📊 Dashboard da Importação'</i> com indicadores gráficos de Linhas com Sucesso (%), Linhas com Erro, Alertas, Batimento Matemático de Débito x Crédito e diagnóstico consolidado dos erros impeditivos que bloqueiam o SOUL MV.</li>" +
                "<li><b>🛠️ Correção do Erro ORA-01747 no Layout Santander (FIEA):</b> Correção definitiva no script SQL e no gerador de layout Santander: eliminação da sobreposição de posições da data de pagamento (ajustada de 155..32 para 155..162) e higienização da expressão de agência (posições 24..28), resolvendo o erro <i>ORA-01747 / ORA-20001 no Header de Lote e Segmento A</i> ao gerar arquivos no ERP.</li>" +
                "</ul>" +
                "</div>" +
                "<div style='margin-top:14px;'>" +
                "<h3 style='color:#444444; border-bottom:1px solid #d0d0d0; padding-bottom:4px; margin-bottom:8px;'>📋 Histórico das versões anteriores:</h3>" +
                "<table cellpadding='5' cellspacing='0' style='width:100%; font-size:11.5px; border-collapse:collapse;'>" +
                "<tr style='background-color:#f0f4fa;'><td style='width:90px;'><b>v3.1.1</b></td><td><b>Gestão de Sugestões & Perfis:</b> Tabela de sugestões no Admin com checkbox Analisado, Aceito/Rejeitado, parecer técnico, canal com anexo até 50 MB e alternância de perfil ADMIN/USER.</td></tr>" +
                "<tr><td><b>v2.2.4</b></td><td><b>Carga SQL Santander Oficial:</b> Eliminação de erro ORA-00947, higienização de literais e auto-update com encerramento limpo.</td></tr>" +
                "<tr style='background-color:#f0f4fa;'><td><b>v2.2.3</b></td><td><b>Google Drive Corporativo (G:\\):</b> Conexão híbrida e resiliente entre G:\\Meu Drive\\Validador_Dados_Corp\\ e P:\\Validador_Dados.</td></tr>" +
                "<tr><td><b>v2.2.1</b></td><td><b>Abas no Topo & Correção de Acentuação:</b> Reorganização dos seletores bancários dentro da aba CNAB e ícones vetoriais.</td></tr>" +
                "<tr style='background-color:#f0f4fa;'><td><b>v2.1.0</b></td><td><b>Auto-Update e Aba de Novidades:</b> Verificação automática de versões na rede, aviso em 1 clique e separação das flags J52 PIX e QR Code/TXID.</td></tr>" +
                "</table>" +
                "</div>" +
                "</body></html>";
    }

    public void verificarAtualizacaoManual(boolean mostrarMsgSeAtualizado) {
        setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        try {
            UpdateManager.InfoVersao remota = UpdateManager.verificarVersaoDisponivel();
            if (remota != null && UpdateManager.isVersaoMaisRecente(VERSAO_APP, remota.versao)) {
                int resp = JOptionPane.showConfirmDialog(this,
                        "Existe uma nova versão disponível do Validador!\n\n" +
                                "• Versão Atual: " + VERSAO_APP + "\n" +
                                "• Nova Versão: " + remota.versao + " (" + remota.data + ")\n" +
                                "• Publicada por: " + remota.autor + "\n\n" +
                                "Notas da Atualização:\n" + remota.notas.replace("\\n", "\n") + "\n\n" +
                                "Deseja atualizar o sistema agora?",
                        "Nova Atualização Disponível (" + remota.versao + ")",
                        JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE);

                if (resp == JOptionPane.YES_OPTION) {
                    File jarAtual = UpdateManager.getJarEmExecucao(ValidadorCnabApp.class);
                    UpdateManager.executarAtualizacaoComProgresso(this, jarAtual, remota.arquivoJarOrigem, remota.versao);
                }
            } else {
                if (mostrarMsgSeAtualizado) {
                    JOptionPane.showMessageDialog(this,
                            "O Validador já está atualizado com a versão mais recente (" + VERSAO_APP + ").\n" +
                                    "Nenhuma nova atualização encontrada na rede.",
                            "Sistema Atualizado", JOptionPane.INFORMATION_MESSAGE);
                }
            }
        } catch (Exception ex) {
            if (mostrarMsgSeAtualizado) {
                JOptionPane.showMessageDialog(this, "Não foi possível verificar atualizações na rede: " + ex.getMessage(), "Aviso", JOptionPane.WARNING_MESSAGE);
            }
        } finally {
            setCursor(Cursor.getDefaultCursor());
        }
    }

    private void abrirGeradorSqlLayout() {
        GeradorSqlLayoutDialog dlg = new GeradorSqlLayoutDialog(this);
        dlg.setVisible(true);
    }

    
    private void abrirPortalWebNavegador() {
        if (!ValidadorWebServer.isEmExecucao()) {
            ValidadorWebServer.iniciar(8080);
        }
        try {
            Desktop.getDesktop().browse(new java.net.URI("http://localhost:8080"));
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Acesse pelo navegador no endereço:\n" + ValidadorWebServer.getUrlLocal(), "Portal Web", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    private void abrirPainelAdmin() {
        PainelAdminDialog dlg = new PainelAdminDialog(this);
        dlg.setVisible(true);
    }

    private void atualizarEstadoBotaoManual() {
        String sel = (String) cbLayout.getSelectedItem();
        if (sel == null || sel.startsWith("Automático")) {
            btnAbrirManual.setEnabled(false);
            btnAbrirManual.setText("Salvar Manual (PDF)");
            btnAbrirManual.setToolTipText("Selecione um banco específico para salvar o manual oficial em PDF.");
        } else {
            ConfigBanco cfg = obterConfigPorNomeSelecao(sel);
            btnAbrirManual.setEnabled(true);
            if (cfg != null) {
                btnAbrirManual.setText("Salvar Manual " + cfg.nome + " (PDF)");
                btnAbrirManual.setToolTipText("Escolha onde salvar o manual oficial em PDF do " + cfg.nome);
            } else {
                btnAbrirManual.setText("Salvar Manual (PDF)");
            }
        }
    }

    private ConfigBanco obterConfigPorNomeSelecao(String sel) {
        if (sel.contains("001")) return BANCOS_CNAB240.get("001");
        if (sel.contains("104")) return BANCOS_CNAB240.get("104");
        if (sel.contains("Cobrança Bancária CNAB 400")) return BANCOS_CNAB240.get("341_400");
        if (sel.contains("341")) return BANCOS_CNAB240.get("341");
        if (sel.contains("237")) return BANCOS_CNAB240.get("237");
        if (sel.contains("033")) return BANCOS_CNAB240.get("033");
        if (sel.contains("756")) return BANCOS_CNAB240.get("756");
        if (sel.contains("748")) return BANCOS_CNAB240.get("748");
        return null;
    }

    private void abrirManualDoBancoSelecionado() {
        String sel = (String) cbLayout.getSelectedItem();
        if (sel == null || sel.startsWith("Automático")) {
            JOptionPane.showMessageDialog(this,
                    "O modo 'Automático' detecta o banco com base no arquivo.\nPara salvar o manual, selecione o banco desejado na lista.",
                    "Aviso", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        ConfigBanco cfg = obterConfigPorNomeSelecao(sel);
        if (cfg == null) {
            JOptionPane.showMessageDialog(this, "Banco não localizado.", "Erro", JOptionPane.ERROR_MESSAGE);
            return;
        }

        File pdfOrigem = localizarArquivoManual(cfg.arquivoPdfLocal);

        if (pdfOrigem == null || !pdfOrigem.exists()) {
            if (cfg.urlOnline != null && !cfg.urlOnline.isEmpty()) {
                int resp = JOptionPane.showConfirmDialog(this,
                        "O arquivo PDF local '" + cfg.arquivoPdfLocal + "' não foi encontrado na pasta 'manuais/'.\n\nDeseja acessar a página oficial do banco na internet?",
                        "Manual Offline Não Localizado", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
                if (resp == JOptionPane.YES_OPTION) {
                    try {
                        Desktop.getDesktop().browse(new URI(cfg.urlOnline));
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(this, "Erro ao abrir navegador: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
                    }
                }
            } else {
                JOptionPane.showMessageDialog(this,
                        "O manual em PDF '" + cfg.arquivoPdfLocal + "' não foi encontrado na pasta 'manuais/'.",
                        "Manual Não Encontrado", JOptionPane.WARNING_MESSAGE);
            }
            return;
        }

        // Pergunta onde o usuário deseja salvar o manual PDF
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Salvar Manual Oficial (" + cfg.nome + ") - Escolha onde deseja salvar");
        fc.setSelectedFile(new File(cfg.arquivoPdfLocal));
        fc.setFileFilter(new FileNameExtensionFilter("Documento PDF (*.pdf)", "pdf"));

        File arqOrigem = new File(txtArquivo.getText().trim());
        if (arqOrigem.exists() && arqOrigem.getParentFile() != null) {
            fc.setCurrentDirectory(arqOrigem.getParentFile());
        } else {
            File userDownloads = new File(System.getProperty("user.home"), "Downloads");
            if (userDownloads.exists()) fc.setCurrentDirectory(userDownloads);
        }

        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File dest = fc.getSelectedFile();
            if (!dest.getName().toLowerCase().endsWith(".pdf")) {
                dest = new File(dest.getAbsolutePath() + ".pdf");
            }

            if (dest.exists()) {
                int sobrescrever = JOptionPane.showConfirmDialog(this,
                        "O arquivo já existe:\n" + dest.getAbsolutePath() + "\n\nDeseja substituí-lo?",
                        "Confirmar Substituição", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (sobrescrever != JOptionPane.YES_OPTION) {
                    return;
                }
            }

            try {
                copiarArquivo(pdfOrigem, dest);
                ControleAcessoManager.registrarLog(usuarioLogado, "SALVOU_MANUAL_PDF", cfg.nome + " -> " + dest.getName());
                int resp = JOptionPane.showConfirmDialog(this,
                        "Manual do " + cfg.nome + " salvo com sucesso em:\n" + dest.getAbsolutePath() + "\n\nDeseja abrir o manual agora?",
                        "Manual Salvo com Sucesso", JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE);
                if (resp == JOptionPane.YES_OPTION) {
                    Desktop.getDesktop().open(dest);
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Erro ao salvar manual: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static void copiarArquivo(File source, File dest) throws IOException {
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(dest)) {
            byte[] buf = new byte[8192];
            int length;
            while ((length = in.read(buf)) > 0) {
                out.write(buf, 0, length);
            }
        }
    }

    public static File localizarArquivoManual(String nomePdf) {
        if (nomePdf == null || nomePdf.isEmpty()) return null;

        File fLocal = new File("manuais", nomePdf);
        if (fLocal.exists()) return fLocal;

        try {
            File jarDir = new File(ValidadorCnabApp.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParentFile();
            if (jarDir != null) {
                File f = new File(new File(jarDir, "manuais"), nomePdf);
                if (f.exists()) return f;
                if (jarDir.getParentFile() != null) {
                    File fParent = new File(new File(jarDir.getParentFile(), "manuais"), nomePdf);
                    if (fParent.exists()) return fParent;
                }
            }
        } catch (Exception ignored) {}

        return null;
    }

    private void escolherArquivo() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Selecionar Arquivo Remessa Bancária");
        fc.setFileFilter(new FileNameExtensionFilter("Arquivos de Remessa (*.rem, *.txt)", "rem", "txt", "REM", "TXT"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            txtArquivo.setText(fc.getSelectedFile().getAbsolutePath());
            executarValidacao();
        }
    }

    public void carregarEValidarArquivo(String caminho) {
        txtArquivo.setText(caminho);
        executarValidacao();
    }

    private void executarValidacao() {
        if (mainTabs != null) {
            mainTabs.setSelectedIndex(1); // Alterna automaticamente para a aba de resultados
        }
        String path = txtArquivo.getText().trim();
        if (path.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Selecione um arquivo de remessa.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }

        File file = new File(path);
        if (!file.exists()) {
            JOptionPane.showMessageDialog(this, "Arquivo não encontrado:\n" + path, "Erro", JOptionPane.ERROR_MESSAGE);
            return;
        }

        tableModel.setRowCount(0);
        listaInconsistencias.clear();
        linhasArquivo.clear();
        linhasRaw.clear();

        try {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(file), "ISO-8859-1"))) {
                String line;
                while ((line = br.readLine()) != null) {
                    linhasArquivo.add(line);
                }
            }
            try (BufferedReader brRaw = new BufferedReader(new InputStreamReader(new FileInputStream(file), "ISO-8859-1"))) {
                String line;
                while ((line = brRaw.readLine()) != null) {
                    linhasRaw.add(line.getBytes("ISO-8859-1"));
                }
            }
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, "Erro ao abrir arquivo: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
            return;
        }

        if (linhasArquivo.isEmpty()) {
            JOptionPane.showMessageDialog(this, "O arquivo está vazio.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }

        String selecionado = (String) cbLayout.getSelectedItem();
        String codBancoEscolhido = null;

        if (selecionado.contains("Automático")) {
            String primLinha = linhasArquivo.get(0);
            if (primLinha.length() >= 3) {
                String b = primLinha.substring(0, 3);
                if (BANCOS_CNAB240.containsKey(b)) {
                    codBancoEscolhido = b;
                }
            }
            if (codBancoEscolhido == null) {
                codBancoEscolhido = "001";
            }
        } else if (selecionado.contains("001")) {
            codBancoEscolhido = "001";
        } else if (selecionado.contains("104")) {
            codBancoEscolhido = "104";
        } else if (selecionado.contains("Cobrança Bancária CNAB 400")) {
            codBancoEscolhido = "341_400";
        } else if (selecionado.contains("341")) {
            codBancoEscolhido = "341";
        } else if (selecionado.contains("237")) {
            codBancoEscolhido = "237";
        } else if (selecionado.contains("033")) {
            codBancoEscolhido = "033";
        } else if (selecionado.contains("756")) {
            codBancoEscolhido = "756";
        } else if (selecionado.contains("748")) {
            codBancoEscolhido = "748";
        } else {
            codBancoEscolhido = "001";
        }

        bancoAtual = BANCOS_CNAB240.get(codBancoEscolhido);
        if (bancoAtual == null) {
            bancoAtual = BANCOS_CNAB240.get("001");
        }

        if (selecionado.contains("Automático")) {
            btnAbrirManual.setEnabled(true);
            btnAbrirManual.setText("Salvar Manual " + bancoAtual.nome + " (PDF)");
            btnAbrirManual.setToolTipText("Escolha onde salvar o manual oficial em PDF do banco detectado: " + bancoAtual.manualPdf);
        }

        listaInconsistencias.addAll(processarLinhasCnab240(linhasArquivo, linhasRaw, bancoAtual));

        // PONTO 2: Detector de Pagamentos em Duplicidade no mesmo lote
        List<Inconsistencia> duplicidades = DetectorPagamentosDuplicados.detectarDuplicidades(linhasArquivo);
        listaInconsistencias.addAll(duplicidades);

        // PONTO 5: Estatísticas para o Dashboard Resumo Executivo
        int qtdPagtos = 0;
        double valorTotalLote = 0.0;
        int qtdPix = 0;
        int qtdTed = 0;
        int qtdBoleto = 0;
        int qtdConc = 0;

        for (String l : linhasArquivo) {
            if (l.length() >= 15 && "3".equals(getSub(l, 8, 8))) {
                String seg = getSub(l, 14, 14);
                if ("A".equals(seg)) {
                    qtdPagtos++;
                    String cam = getSub(l, 18, 20);
                    if ("009".equals(cam) || "045".equals(cam)) qtdPix++;
                    else qtdTed++;
                    try { valorTotalLote += Long.parseLong(getSub(l, 120, 134).trim()) / 100.0; } catch (Exception ignored) {}
                } else if ("J".equals(seg) && !"52".equals(getSub(l, 18, 19))) {
                    qtdPagtos++;
                    qtdBoleto++;
                    try { valorTotalLote += Long.parseLong(getSub(l, 153, 167).trim()) / 100.0; } catch (Exception ignored) {}
                } else if ("O".equals(seg)) {
                    qtdPagtos++;
                    qtdConc++;
                    try { valorTotalLote += Long.parseLong(getSub(l, 122, 136).trim()) / 100.0; } catch (Exception ignored) {}
                }
            }
        }

        for (Inconsistencia inc : listaInconsistencias) {
            tableModel.addRow(new Object[]{
                    inc.tipo,
                    inc.linha,
                    inc.segmento,
                    inc.posicao,
                    inc.campo,
                    inc.valorEncontrado,
                    inc.valorEsperado
            });
        }

        long erros = listaInconsistencias.stream().filter(i -> "ERRO".equals(i.tipo)).count();
        long alertas = listaInconsistencias.stream().filter(i -> "ALERTA".equals(i.tipo)).count();

        // Registrar auditoria da validação realizada
        ControleAcessoManager.registrarLog(usuarioLogado, "VALIDOU_ARQUIVO",
                bancoAtual.nome + " (" + file.getName() + ") - " + linhasArquivo.size() + " linhas, " + erros + " erros, " + alertas + " alertas");

        if (erros == 0 && alertas == 0) {
            lblStatus.setText(String.format(" ✔ SUCESSO: Arquivo 100%% VÁLIDO conforme o %s! (%d linhas analisadas)",
                    bancoAtual.manualPdf, linhasArquivo.size()));
            lblStatus.setBackground(new Color(220, 250, 220));
            lblStatus.setForeground(new Color(0, 110, 0));
        } else if (erros == 0) {
            lblStatus.setText(String.format(" ⚠ ATENÇÃO (%s): Nenhum erro impeditivo, mas foram identificados %d alertas (%d linhas).",
                    bancoAtual.nome, alertas, linhasArquivo.size()));
            lblStatus.setBackground(new Color(255, 248, 220));
            lblStatus.setForeground(new Color(160, 100, 0));
        } else {
            lblStatus.setText(String.format(" ✖ REPROVADO (%s): %d ERROS e %d ALERTAS segundo o %s (%d linhas analisadas).",
                    bancoAtual.nome, erros, alertas, bancoAtual.manualPdf, linhasArquivo.size()));
            lblStatus.setBackground(new Color(255, 230, 230));
            lblStatus.setForeground(new Color(180, 0, 0));
        }

        if (dashboardCnab != null) {
            dashboardCnab.atualizar(bancoAtual.nome, qtdPagtos, valorTotalLote, qtdPix, qtdTed, qtdBoleto, qtdConc, erros, alertas);
        }
        lblResumo.setText(String.format("Banco: %s (%s) | Linhas: %d | Erros: %d | Alertas: %d",
                bancoAtual.nome, bancoAtual.codigo, linhasArquivo.size(), erros, alertas));
    }

    public static List<Inconsistencia> processarLinhasCnab240(List<String> linhasArquivo, List<byte[]> linhasRaw, ConfigBanco cfg) {
        List<Inconsistencia> inconsistencias = new ArrayList<>();
        int contLotes = 0;
        int regNoLote = 0;
        String loteAtual = null;
        double totalValorLoteCalc = 0.0;
        boolean esperandoJ52 = false;
        int ultimoSegJLinha = 0;

        for (int i = 0; i < linhasArquivo.size(); i++) {
            int numLinha = i + 1;
            String linha = linhasArquivo.get(i).replace("\r", "").replace("\n", "");
            byte[] rawBytes = (linhasRaw != null && i < linhasRaw.size()) ? linhasRaw.get(i) : linha.getBytes();
            int tam = linha.length();

            String banco = getSub(linha, 1, 3);
            String lote = getSub(linha, 4, 7);
            String tipoReg = getSub(linha, 8, 8);

            if ("1".equals(tipoReg)) {
                contLotes++;
                regNoLote = 1;
                loteAtual = lote;
            } else if ("3".equals(tipoReg) || "5".equals(tipoReg)) {
                regNoLote++;
            }

            // REGRA FUNDAMENTAL: TAMANHO DE LINHA
            if (tam != 240) {
                String nomeReg = (i == 1 ? "Header de Lote" : (i == 0 ? "Header de Arquivo" : (i == linhasArquivo.size() - 1 ? "Trailer de Arquivo" : "GERAL")));
                inconsistencias.add(new Inconsistencia(
                        numLinha, nomeReg, "-", "Tamanho do Registro",
                        tam + " colunas",
                        "Tamanho da linha Inválido. Foram Identificadas: " + tam + " colunas. Adequar a linha para conter 240 caracteres. Ajustar a codificação do arquivo para ANSI.",
                        "ERRO",
                        "Erro de estrutura: impede o processamento do lote/arquivo pelo banco."
                ));
                continue;
            }

            // 0 - HEADER DE ARQUIVO
            if ("0".equals(tipoReg)) {
                if (numLinha != 1) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "008-008", "Posição do Registro", tipoReg, "Deve ser a 1ª linha do arquivo", "ERRO", ""));
                }
                if (!cfg.codigo.equals(banco)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "001-003", "Código do Banco", banco,
                            cfg.codigo + " (" + cfg.nome + ")", "ERRO", "O arquivo deve iniciar com o código oficial do banco."));
                }
                if (!"0000".equals(lote)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "004-007", "Lote do Header de Arquivo", lote, "0000", "ERRO", ""));
                }
                String versao = getSub(linha, 15, 17);
                if (!versao.trim().isEmpty() && !cfg.versoesHeader.contains(versao)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "015-017", "Versão do Layout", versao,
                            cfg.versoesHeader.toString() + " (" + cfg.manualPdf + ")", "ALERTA",
                            "Versão informada diverge das versões previstas no manual oficial do " + cfg.nome));
                }
                String tpInsc = getSub(linha, 18, 18);
                if (!"1".equals(tpInsc) && !"2".equals(tpInsc)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "018-018", "Tipo Inscrição Empresa", tpInsc, "1 (CPF) ou 2 (CNPJ)", "ERRO", ""));
                }
                String inscricao = getSub(linha, 19, 32);
                if (!isNumerico(inscricao) || Long.parseLong(inscricao) == 0) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "019-032", "CNPJ/CPF Empresa", inscricao, "14 dígitos numéricos válidos", "ERRO", ""));
                }

                if ("001".equals(cfg.codigo)) {
                    String convBB = getSub(linha, 33, 41);
                    if (!isNumerico(convBB) || Long.parseLong(convBB) == 0) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "33 a 41", "07.0 BB1 - Nº do Convênio",
                                "[" + convBB + "]", "Número do Convênio não localizado para a Agência e Conta informadas. Informar o Número do Convênio referente a Agência e Conta.", "ERRO",
                                "Manual BB: 07.0 BB1 - Convênio de pagamento com zeros à esquerda (não pode ser zeros)."));
                    }
                    String codBB = getSub(linha, 42, 45);
                    if (!"0126".equals(codBB)) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "42 a 45", "07.0 BB2 - Código",
                                "[" + codBB + "]", "Conteúdo informado é inválido. Os valores possíveis para esse campo são: 0126", "ERRO",
                                "Manual BB: 07.0 BB2 - Código da aplicação no Banco do Brasil."));
                    }
                    String testeBB = getSub(linha, 51, 52);
                    if (!"  ".equals(testeBB) && !"TS".equals(testeBB)) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "51 a 52", "07.0 BB4 - Em produção = Brancos / Em teste = 'TS'",
                                "[" + testeBB + "]", "Conteúdo informado é inválido. Os valores possíveis para esse campo são:  , TS", "ERRO",
                                "Manual BB: 07.0 BB4 - Em produção deve ser brancos, em teste deve ser 'TS'."));
                    }
                } else if ("104".equals(cfg.codigo)) {
                    String convCaixa = getSub(linha, 33, 38);
                    if (!isNumerico(convCaixa) || Integer.parseInt(convCaixa) == 0) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "33 a 38", "Código Convênio CAIXA",
                                "[" + convCaixa + "]", "6 dígitos numéricos (Convênio CAIXA)", "ALERTA",
                                "Manual CAIXA campo 0.11: Código do convênio informado pela CAIXA."));
                    }
                }

                String agencia = getSub(linha, 53, 57);
                if (!isNumerico(agencia) || Integer.parseInt(agencia) == 0) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "053-057", "Agência Debitada", agencia, "5 dígitos numéricos", "ERRO", ""));
                }
                String conta = getSub(linha, 59, 70);
                if (!isNumerico(conta) || Long.parseLong(conta) == 0) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "059-070", "Conta Corrente Debitada", conta, "12 dígitos numéricos (com zeros à esquerda)", "ERRO", ""));
                }
                String codRem = getSub(linha, 143, 143);
                if (!"1".equals(codRem)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "143-143", "Código Remessa/Retorno", codRem, "1 (Remessa)", "ERRO", ""));
                }
                String dtGer = getSub(linha, 144, 151);
                if (!isDataValida(dtGer)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "144-151", "Data de Geração", dtGer, "Data válida no formato DDMMAAAA", "ERRO", ""));
                }
                String hrGer = getSub(linha, 152, 157);
                if (!isHoraValida(hrGer)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Arquivo", "152-157", "Hora de Geração", hrGer, "Hora válida no formato HHMMSS", "ALERTA", ""));
                }
            }

            // 1 - HEADER DE LOTE
            else if ("1".equals(tipoReg)) {
                totalValorLoteCalc = 0.0;

                if (!cfg.codigo.equals(banco)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Lote", "001-003", "Código do Banco", banco, cfg.codigo, "ERRO", ""));
                }
                if (!isNumerico(lote) || Integer.parseInt(lote) == 0) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Lote", "004-007", "Número do Lote", lote, String.format("%04d", contLotes), "ERRO", ""));
                } else if (Integer.parseInt(lote) != contLotes) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Lote", "004-007", "Sequência de Lote", lote, String.format("Sequencial esperado: %04d", contLotes), "ALERTA", ""));
                }
                String tpOp = getSub(linha, 9, 9);
                if (!"C".equals(tpOp) && !"F".equals(tpOp)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Lote", "009-009", "Tipo de Operação", tpOp, "'C' (Crédito) ou 'F' (Financiamento)", "ERRO", ""));
                }
                String verLote = getSub(linha, 14, 16);
                if (!verLote.trim().isEmpty() && !cfg.versoesLote.contains(verLote)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Lote", "014-016", "Versão Layout do Lote", verLote,
                            cfg.versoesLote.toString() + " (" + cfg.manualPdf + ")", "ALERTA", "Versão do lote informada difere do manual do " + cfg.nome));
                }
                String cnpjLote = getSub(linha, 19, 32);
                if (!isNumerico(cnpjLote) || Long.parseLong(cnpjLote) == 0) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Header de Lote", "019-032", "CNPJ Empresa no Lote", cnpjLote, "14 dígitos numéricos válidos", "ERRO", ""));
                }

                if ("001".equals(cfg.codigo)) {
                    String convBB = getSub(linha, 33, 41);
                    if (!convBB.trim().isEmpty() && (!isNumerico(convBB) || Long.parseLong(convBB) == 0)) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Header de Lote", "33 a 41", "11.1 BB1 - Nº do Convênio",
                                "[" + convBB + "]", "Número do Convênio não localizado para a Agência e Conta informadas. Informar o Número do Convênio referente a Agência e Conta.", "ERRO",
                                "Manual BB: 11.1 BB1 - Número do convênio do lote."));
                    }
                    String codBB = getSub(linha, 42, 45);
                    if (!codBB.trim().isEmpty() && !"0126".equals(codBB)) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Header de Lote", "42 a 45", "11.1 BB2 - Código",
                                "[" + codBB + "]", "Conteúdo informado é inválido. Os valores possíveis para esse campo são: 0126", "ERRO", ""));
                    }
                    String testeBB = getSub(linha, 51, 52);
                    if (!testeBB.trim().isEmpty() && !"  ".equals(testeBB) && !"TS".equals(testeBB)) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Header de Lote", "51 a 52", "11.1 BB4 - Arquivo teste",
                                "[" + testeBB + "]", "Conteúdo informado é inválido. Os valores possíveis para esse campo são:  , TS", "ERRO", ""));
                    }
                } else if ("104".equals(cfg.codigo)) {
                    String convLoteCaixa = getSub(linha, 33, 38);
                    if (!isNumerico(convLoteCaixa) || Integer.parseInt(convLoteCaixa) == 0) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Header de Lote", "33 a 38", "Convênio CAIXA no Lote",
                                "[" + convLoteCaixa + "]", "6 dígitos numéricos (Manual CAIXA campo 1.11)", "ALERTA", ""));
                    }
                }
            }

            // 3 - DETALHE
            else if ("3".equals(tipoReg)) {
                String codSeg = getSub(linha, 14, 14);

                if (esperandoJ52 && !"J".equals(codSeg)) {
                    inconsistencias.add(new Inconsistencia(
                            ultimoSegJLinha, "Segmento J", "014-014", "Falta Segmento J-52",
                            "Seguido por Segmento " + codSeg + " na linha " + numLinha,
                            "Segmento J-52 obrigatório imediatamente após o Segmento J",
                            "ERRO", "Exigência BACEN/CIP para liquidação de boletos registrados."
                    ));
                    esperandoJ52 = false;
                }

                if (!cfg.codigo.equals(banco)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Segmento " + codSeg, "001-003", "Código do Banco", banco, cfg.codigo, "ERRO", ""));
                }
                if (loteAtual != null && !lote.equals(loteAtual)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Segmento " + codSeg, "004-007", "Lote do Registro", lote, "Deveria ser " + loteAtual, "ERRO", ""));
                }

                // SEGMENTO A
                if ("A".equals(codSeg)) {
                    String bcoFav = getSub(linha, 21, 23);
                    String agFav = getSub(linha, 24, 28);
                    String dvAg = getSub(linha, 29, 29);
                    String ccFav = getSub(linha, 30, 41);
                    String dvCc = getSub(linha, 42, 42);

                    if (cfg.codigo.equals(bcoFav)) {
                        if ("001".equals(cfg.codigo)) {
                            String dvAgCalc = calcularModulo11BB(agFav);
                            if (!dvAg.trim().isEmpty() && !dvAg.equals(dvAgCalc)) {
                                inconsistencias.add(new Inconsistencia(numLinha, "Segmento A", "029-029", "11.3A - Dígito Verificador da Agência",
                                        "[" + dvAg + "]", "Dígito inválido. Verificar o DV.", "ERRO", "DV da agência calculado: " + dvAgCalc));
                            }
                            String dvCcCalc = calcularModulo11BB(ccFav);
                            if (!dvCc.trim().isEmpty() && !dvCc.equals(dvCcCalc)) {
                                inconsistencias.add(new Inconsistencia(numLinha, "Segmento A", "042-042", "13.3A - Dígito Verificador da Conta Corrente/Poupança",
                                        "[" + dvCc + "]", "Dígito inválido. Verificar o DV.", "ERRO", "DV da conta calculado: " + dvCcCalc));
                            }
                        }
                    }

                    if (!isNumerico(bcoFav) || Integer.parseInt(bcoFav) == 0) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Segmento A", "021-023", "Banco Favorecido", bcoFav, "Código de 3 dígitos do banco", "ERRO", ""));
                    }
                    String nomeFav = getSub(linha, 44, 73).trim();
                    if (nomeFav.isEmpty()) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Segmento A", "044-073", "Nome do Favorecido", "Vazio / Espaços", "Nome do Favorecido (obrigatório)", "ERRO", ""));
                    }
                    String dtPgto = getSub(linha, 94, 101);
                    if (!isDataValida(dtPgto)) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Segmento A", "094-101", "Data de Pagamento", dtPgto, "Data válida no formato DDMMAAAA", "ERRO", ""));
                    }
                    String vlPgtoStr = getSub(linha, 120, 134);
                    if (!isNumerico(vlPgtoStr) || Long.parseLong(vlPgtoStr) <= 0) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Segmento A", "120-134", "Valor do Pagamento", vlPgtoStr, "15 dígitos numéricos > 0 (centavos)", "ERRO", ""));
                    } else {
                        totalValorLoteCalc += Long.parseLong(vlPgtoStr) / 100.0;
                    }
                }

                // SEGMENTO B
                else if ("B".equals(codSeg)) {
                    String tpInscB = getSub(linha, 18, 18);
                    if (!"1".equals(tpInscB) && !"2".equals(tpInscB)) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Segmento B", "018-018", "Tipo Inscrição Favorecido", tpInscB, "1 (CPF) ou 2 (CNPJ)", "ERRO", ""));
                    }
                    String docB = getSub(linha, 19, 32);
                    if (!isNumerico(docB) || Long.parseLong(docB) == 0) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Segmento B", "019-032", "CPF/CNPJ Favorecido", docB, "14 dígitos numéricos válidos", "ERRO", ""));
                    }

                    if (rawBytes != null && rawBytes.length >= 127) {
                        Set<Character> specials = new LinkedHashSet<>();
                        for (int k = 67; k < Math.min(127, rawBytes.length); k++) {
                            int bVal = rawBytes[k] & 0xFF;
                            if (bVal > 127) {
                                specials.add((char) bVal);
                            }
                        }
                        if (!specials.isEmpty()) {
                            String info11 = getSub(linha, 68, 127).trim();
                            StringBuilder sbSpec = new StringBuilder();
                            for (Character c : specials) {
                                if (sbSpec.length() > 0) sbSpec.append(", ");
                                sbSpec.append(c);
                            }
                            inconsistencias.add(new Inconsistencia(numLinha, "Segmento B", "68 a 127", "10.3B - Informação 11",
                                    "[" + info11 + "]",
                                    "Foi informado caractere especial. Remover o caractere especial. Caracteres especiais observados: " + sbSpec,
                                    "ERRO",
                                    "Manuais FEBRABAN / BB: Não é permitida a inclusão de caracteres acentuados ou especiais em arquivos de remessa."));
                        }
                    }
                }

                // SEGMENTO J e J-52
                else if ("J".equals(codSeg)) {
                    String id52 = getSub(linha, 18, 19);
                    if ("52".equals(id52)) {
                        esperandoJ52 = false;
                        String numSac = getSub(linha, 21, 35);
                        if (!isNumerico(numSac) || Long.parseLong(numSac) == 0) {
                            inconsistencias.add(new Inconsistencia(numLinha, "Segmento J-52", "021-035", "Inscrição Sacado", numSac, "15 dígitos numéricos", "ERRO", ""));
                        }
                        String numCed = getSub(linha, 77, 91);
                        if (!isNumerico(numCed) || Long.parseLong(numCed) == 0) {
                            inconsistencias.add(new Inconsistencia(numLinha, "Segmento J-52", "077-091", "Inscrição Cedente", numCed, "15 dígitos numéricos obrigatórios", "ERRO",
                                    "O banco rejeitará o boleto sem CPF/CNPJ do cedente no J-52."));
                        }
                    } else {
                        esperandoJ52 = true;
                        ultimoSegJLinha = numLinha;

                        String barra = getSub(linha, 18, 61);
                        if (barra.length() != 44 || !isNumerico(barra)) {
                            inconsistencias.add(new Inconsistencia(numLinha, "Segmento J", "018-061", "Código de Barras Boleto", barra, "Exatamente 44 dígitos numéricos", "ERRO", ""));
                        }
                        String dtVenc = getSub(linha, 92, 99);
                        if (!isDataValida(dtVenc)) {
                            inconsistencias.add(new Inconsistencia(numLinha, "Segmento J", "092-099", "Data Vencimento Boleto", dtVenc, "Data válida no formato DDMMAAAA", "ERRO", ""));
                        }
                        String dtPgtoJ = getSub(linha, 145, 152);
                        if (!isDataValida(dtPgtoJ)) {
                            inconsistencias.add(new Inconsistencia(numLinha, "Segmento J", "145-152", "Data de Pagamento", dtPgtoJ, "Data válida no formato DDMMAAAA", "ERRO", ""));
                        }
                        String vlPgtoJ = getSub(linha, 153, 167);
                        if (!isNumerico(vlPgtoJ) || Long.parseLong(vlPgtoJ) <= 0) {
                            inconsistencias.add(new Inconsistencia(numLinha, "Segmento J", "153-167", "Valor do Pagamento", vlPgtoJ, "15 dígitos numéricos > 0", "ERRO", ""));
                        } else {
                            totalValorLoteCalc += Long.parseLong(vlPgtoJ) / 100.0;
                        }
                    }
                }

                // SEGMENTO O
                else if ("O".equals(codSeg)) {
                    String barraO = getSub(linha, 18, 65);
                    if (barraO.length() != 48 || !isNumerico(barraO)) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Segmento O", "018-065", "Código Barras Concessionária", barraO, "Exatamente 48 dígitos numéricos", "ERRO", ""));
                    }
                    String dtVencO = getSub(linha, 96, 103);
                    if (!isDataValida(dtVencO)) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Segmento O", "096-103", "Data de Vencimento", dtVencO, "Data válida no formato DDMMAAAA", "ERRO", ""));
                    }
                    String dtPgtoO = getSub(linha, 137, 144);
                    if (!isDataValida(dtPgtoO)) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Segmento O", "137-144", "Data de Pagamento", dtPgtoO, "Data válida no formato DDMMAAAA", "ERRO", ""));
                    }
                    String vlPgtoO = getSub(linha, 122, 136);
                    if (!isNumerico(vlPgtoO) || Long.parseLong(vlPgtoO) <= 0) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Segmento O", "122-136", "Valor a Pagar", vlPgtoO, "15 dígitos numéricos > 0", "ERRO", ""));
                    } else {
                        totalValorLoteCalc += Long.parseLong(vlPgtoO) / 100.0;
                    }
                }
            }

            // 5 - TRAILER DE LOTE
            else if ("5".equals(tipoReg)) {
                if (esperandoJ52) {
                    inconsistencias.add(new Inconsistencia(ultimoSegJLinha, "Segmento J", "014-014", "Falta Segmento J-52", "Fechamento de Lote (Tipo 5)", "Segmento J-52 obrigatório após Segmento J", "ERRO", ""));
                    esperandoJ52 = false;
                }
                if (!cfg.codigo.equals(banco)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Trailer de Lote", "001-003", "Código do Banco", banco, cfg.codigo, "ERRO", ""));
                }
                String qtdRegLote = getSub(linha, 18, 23);
                if (!isNumerico(qtdRegLote)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Trailer de Lote", "018-023", "Qtd Registros do Lote", qtdRegLote, "6 dígitos numéricos", "ERRO", ""));
                } else if (Integer.parseInt(qtdRegLote) != regNoLote) {
                    inconsistencias.add(new Inconsistencia(
                            numLinha, "Trailer de Lote", "018-023", "Qtd Registros Lote Divergente",
                            qtdRegLote, String.format("%06d (%d linhas neste lote)", regNoLote, regNoLote), "ERRO",
                            "Contador de linhas do lote no trailer não bate com a contagem real."
                    ));
                }
                String vlTotalLote = getSub(linha, 24, 41);
                if (!isNumerico(vlTotalLote)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Trailer de Lote", "024-041", "Valor Total do Lote", vlTotalLote, "18 dígitos numéricos", "ERRO", ""));
                } else {
                    double totalDeclarado = Long.parseLong(vlTotalLote) / 100.0;
                    if (Math.abs(totalDeclarado - totalValorLoteCalc) > 0.01) {
                        DecimalFormat df = new DecimalFormat("#,##0.00", new DecimalFormatSymbols(new Locale("pt", "BR")));
                        inconsistencias.add(new Inconsistencia(
                                numLinha, "Trailer de Lote", "024-041", "Soma Valores Lote Divergente",
                                "R$ " + df.format(totalDeclarado),
                                "R$ " + df.format(totalValorLoteCalc) + " (Soma dos pagamentos)", "ERRO",
                                "O valor total somado nos segmentos do lote difere do total declarado no trailer."
                        ));
                    }
                }

                if ("001".equals(cfg.codigo)) {
                    String avisoDeb = getSub(linha, 60, 65);
                    if (!isNumerico(avisoDeb)) {
                        inconsistencias.add(new Inconsistencia(numLinha, "Trailer de Lote", "60 a 65", "08.5 - Número Aviso Débito",
                                "[" + avisoDeb + "]", "Foi informado caractere não numérico ou brancos. Campo numérico: Verificar o preenchimento. / Preencher com zeros à esquerda.", "ERRO",
                                "Manual BB: 08.5 - Campo numérico de 6 dígitos."));
                        inconsistencias.add(new Inconsistencia(numLinha, "Trailer de Lote", "60 a 65", "08.5 - Conteúdo Inválido",
                                "[" + avisoDeb + "]", "Conteúdo informado é inválido.", "ERRO", ""));
                    }
                }
            }

            // 9 - TRAILER DE ARQUIVO
            else if ("9".equals(tipoReg)) {
                if (numLinha != linhasArquivo.size()) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Trailer de Arquivo", "008-008", "Posição do Registro", tipoReg, "Deve ser a última linha do arquivo", "ERRO", ""));
                }
                if (!cfg.codigo.equals(banco)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Trailer de Arquivo", "001-003", "Código do Banco", banco, cfg.codigo, "ERRO", ""));
                }
                String lote9999 = getSub(linha, 4, 7);
                if (!"9999".equals(lote9999)) {
                    inconsistencias.add(new Inconsistencia(numLinha, "Trailer de Arquivo", "004-007", "Lote do Trailer", lote9999, "9999", "ERRO", ""));
                }
                String qtdLotes = getSub(linha, 18, 23);
                if (!isNumerico(qtdLotes) || Integer.parseInt(qtdLotes) != contLotes) {
                    inconsistencias.add(new Inconsistencia(
                            numLinha, "Trailer de Arquivo", "018-023", "Qtd de Lotes no Arquivo",
                            qtdLotes, String.format("%06d (%d lotes existentes)", contLotes, contLotes), "ERRO", ""
                    ));
                }
                String qtdTotalReg = getSub(linha, 24, 29);
                int totalLinhas = linhasArquivo.size();
                if (!isNumerico(qtdTotalReg) || Integer.parseInt(qtdTotalReg) != totalLinhas) {
                    inconsistencias.add(new Inconsistencia(
                            numLinha, "Trailer de Arquivo", "024-029", "Qtd Total de Linhas no Arquivo",
                            qtdTotalReg, String.format("%06d (%d linhas físicas)", totalLinhas, totalLinhas), "ERRO",
                            "O trailer do arquivo deve declarar a quantidade exata de linhas do arquivo."
                    ));
                }
            }
        }
        return inconsistencias;
    }

        private void abrirRaioXLinhaSelecionada() {
        int row = tabelaErros.getSelectedRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(this, "Selecione uma linha na tabela de inconsistências para abrir o Raio-X Tradutor.", "Aviso", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int modelRow = tabelaErros.convertRowIndexToModel(row);
        Inconsistencia inc = listaInconsistencias.get(modelRow);
        int numLinha = inc.linha;
        if (numLinha >= 1 && numLinha <= linhasArquivo.size()) {
            String raw = linhasArquivo.get(numLinha - 1);
            ModalRaioXCnab modal = new ModalRaioXCnab(this, numLinha, raw, bancoAtual != null ? bancoAtual.nome : "CNAB");
            modal.setVisible(true);
        }
    }

    private void mostrarDetalhesInconsistencia() {
        int row = tabelaErros.getSelectedRow();
        if (row < 0) return;
        int modelRow = tabelaErros.convertRowIndexToModel(row);
        Inconsistencia inc = listaInconsistencias.get(modelRow);

        String linhaConteudo = (inc.linha >= 1 && inc.linha <= linhasArquivo.size())
                ? linhasArquivo.get(inc.linha - 1)
                : "";

        StringBuilder msg = new StringBuilder();
        msg.append("Linha: ").append(inc.linha).append("\n");
        msg.append("Segmento: ").append(inc.segmento).append("\n");
        msg.append("Posição: ").append(inc.posicao).append("\n");
        msg.append("Campo: ").append(inc.campo).append("\n\n");
        msg.append("Valor Encontrado:\n").append(inc.valorEncontrado).append("\n\n");
        msg.append("O que deveria ser (Regra do Manual Oficial PDF):\n").append(inc.valorEsperado).append("\n");
        if (inc.detalhe != null && !inc.detalhe.isEmpty()) {
            msg.append("\nDetalhes / Orientação do Banco:\n").append(inc.detalhe).append("\n");
        }
        if (!linhaConteudo.isEmpty()) {
            msg.append("\nConteúdo da linha física:\n").append(linhaConteudo);
        }

        JTextArea ta = new JTextArea(msg.toString());
        ta.setEditable(false);
        ta.setFont(new Font("Consolas", Font.PLAIN, 12));
        ta.setLineWrap(true);
        ta.setWrapStyleWord(true);
        JScrollPane sp = new JScrollPane(ta);
        sp.setPreferredSize(new Dimension(650, 320));

        JOptionPane.showMessageDialog(this, sp, "Detalhe da Inconsistência - Linha " + inc.linha,
                "ERRO".equals(inc.tipo) ? JOptionPane.ERROR_MESSAGE : JOptionPane.WARNING_MESSAGE);
    }

    private void exportarRelatorioPdf() {
        if (listaInconsistencias.isEmpty() && linhasArquivo.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Nenhuma análise disponível para exportar.", "Aviso", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Salvar Relatório de Auditoria em PDF - Escolha onde deseja salvar");

        File arquivoOrigem = new File(txtArquivo.getText().trim());
        if (arquivoOrigem.exists() && arquivoOrigem.getParentFile() != null) {
            fc.setCurrentDirectory(arquivoOrigem.getParentFile());
        }

        String nomeBase = arquivoOrigem.getName();
        if (nomeBase.isEmpty()) nomeBase = "remessa";
        if (nomeBase.contains(".")) {
            nomeBase = nomeBase.substring(0, nomeBase.lastIndexOf('.'));
        }

        String nomeSugerido = "Relatorio_Validacao_" + nomeBase + "_" + new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()) + ".pdf";
        fc.setSelectedFile(new File(nomeSugerido));
        fc.setFileFilter(new FileNameExtensionFilter("Documento PDF (*.pdf)", "pdf"));

        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File dest = fc.getSelectedFile();
            if (!dest.getName().toLowerCase().endsWith(".pdf")) {
                dest = new File(dest.getAbsolutePath() + ".pdf");
            }

            if (dest.exists()) {
                int sobrescrever = JOptionPane.showConfirmDialog(this,
                        "O arquivo já existe:\n" + dest.getAbsolutePath() + "\n\nDeseja substituí-lo?",
                        "Confirmar Substituição", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (sobrescrever != JOptionPane.YES_OPTION) {
                    return;
                }
            }

            try {
                gerarRelatorioPdf(dest);
                int resp = JOptionPane.showConfirmDialog(this,
                        "Relatório PDF gerado com sucesso em:\n" + dest.getAbsolutePath() + "\n\nDeseja abrir o arquivo agora?",
                        "Sucesso", JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE);
                if (resp == JOptionPane.YES_OPTION) {
                    Desktop.getDesktop().open(dest);
                }
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Erro ao gerar PDF: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void gerarRelatorioPdf(File dest) throws Exception {
        long erros = 0;
        long alertas = 0;
        for (Inconsistencia inc : listaInconsistencias) {
            if ("ERRO".equals(inc.tipo)) erros++;
            else alertas++;
        }

        float marginX = 36f;
        float contentWidth = 842f - 2 * marginX; // 770 pt em A4 Paisagem (842x595)

        float colTipo = 44f;
        float colLin = 36f;
        float colSeg = 90f;
        float colPos = 55f;
        float colCampo = 145f;
        float colEncont = 140f;
        float colEsper = 260f; // total = 770 pt

        float xTipo = marginX;
        float xLin = xTipo + colTipo;
        float xSeg = xLin + colLin;
        float xPos = xSeg + colSeg;
        float xCampo = xPos + colPos;
        float xEncont = xCampo + colCampo;
        float xEsper = xEncont + colEncont;

        int rowsPage1 = 16;
        int rowsOtherPages = 20;
        int totalRows = listaInconsistencias.size();
        int totalPages = 1;
        if (totalRows > rowsPage1) {
            totalPages = 1 + (int) Math.ceil((double) (totalRows - rowsPage1) / rowsOtherPages);
        }

        List<String> pageStreams = new ArrayList<>();
        int rowIdx = 0;
        String nomeArq = new File(txtArquivo.getText()).getName();

        for (int p = 1; p <= totalPages; p++) {
            StringBuilder sb = new StringBuilder();
            float curY = 595f;

            // 1. Header Banner
            if (p == 1) {
                curY -= 48f;
                sb.append("0.12 0.31 0.58 rg\n"); // Azul SOUL MV
                sb.append(String.format(Locale.US, "%.2f %.2f %.2f 48 re f\n", marginX, curY, contentWidth));

                sb.append("1 1 1 rg\n"); // Branco
                sb.append("BT\n");
                sb.append("/F1 15 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (SOUL MV - RELATORIO DE VALIDACAO DE LAYOUT CNAB) Tj\n", marginX + 14, curY + 28));
                sb.append("/F2 9.5 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (Auditoria de Remessa Bancaria contra Manuais Oficiais dos Bancos) Tj\n", marginX + 14, curY + 12));
                sb.append("ET\n");

                // 2. Metadata Card (Height 68)
                curY -= 76f;
                sb.append("0.96 0.97 0.98 rg\n");
                sb.append(String.format(Locale.US, "%.2f %.2f %.2f 68 re f\n", marginX, curY, contentWidth));
                sb.append("0.80 0.83 0.87 RG 0.75 w\n");
                sb.append(String.format(Locale.US, "%.2f %.2f %.2f 68 re s\n", marginX, curY, contentWidth));

                sb.append("0.15 0.15 0.15 rg\n");
                sb.append("BT\n");
                sb.append("/F1 9 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (Arquivo Analisado:) Tj\n", marginX + 12, curY + 50));
                sb.append("/F2 9 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (%s) Tj\n", marginX + 105, curY + 50, escapePdfText(trunc(nomeArq, 65))));

                sb.append("/F1 9 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (Banco / Manual:) Tj\n", marginX + 12, curY + 32));
                sb.append("/F2 9 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (%s) Tj\n", marginX + 105, curY + 32, escapePdfText(bancoAtual.manualPdf)));

                sb.append("/F1 9 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (Data da Analise:) Tj\n", marginX + 12, curY + 14));
                sb.append("/F2 9 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (%s    |    Total de Linhas no Arquivo: %d) Tj\n",
                        marginX + 105, curY + 14, new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date()), linhasArquivo.size()));

                sb.append("/F1 9 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (Resultado da Auditoria:) Tj\n", marginX + 440, curY + 45));
                sb.append("ET\n");

                if (erros == 0 && alertas == 0) {
                    sb.append("0.85 0.96 0.85 rg\n");
                    sb.append(String.format(Locale.US, "%.2f %.2f 300 24 re f\n", marginX + 440, curY + 14));
                    sb.append("0.0 0.50 0.0 rg\n");
                    sb.append("BT /F1 9.5 Tf\n");
                    sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (APROVADO: 100%% Conforme com o Manual Oficial) Tj ET\n", marginX + 450, curY + 22));
                } else {
                    sb.append("0.98 0.88 0.88 rg\n");
                    sb.append(String.format(Locale.US, "%.2f %.2f 300 24 re f\n", marginX + 440, curY + 14));
                    sb.append("0.75 0.0 0.0 rg\n");
                    sb.append("BT /F1 9.5 Tf\n");
                    sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (REPROVADO: %d Erro(s) e %d Alerta(s) encontrados) Tj ET\n", marginX + 450, curY + 22, erros, alertas));
                }

                curY -= 12f;
            } else {
                curY -= 30f;
                sb.append("0.12 0.31 0.58 rg\n");
                sb.append(String.format(Locale.US, "%.2f %.2f %.2f 22 re f\n", marginX, curY, contentWidth));
                sb.append("1 1 1 rg\n");
                sb.append("BT /F1 9.5 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (SOUL MV - VALIDACAO DE LAYOUT CNAB [%s] - Pagina %d de %d) Tj ET\n",
                        marginX + 10, curY + 7, escapePdfText(trunc(nomeArq, 40)), p, totalPages));
                curY -= 12f;
            }

            // 3. Table Header
            curY -= 18f;
            sb.append("0.20 0.25 0.32 rg\n");
            sb.append(String.format(Locale.US, "%.2f %.2f %.2f 18 re f\n", marginX, curY, contentWidth));

            sb.append("1 1 1 rg\n");
            sb.append("BT /F1 8 Tf\n");
            sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (TIPO) Tj\n", xTipo + 4, curY + 5.5));
            sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (LIN) Tj\n", xLin + 4, curY + 5.5));
            sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (SEGMENTO) Tj\n", xSeg + 4, curY + 5.5));
            sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (POSICAO) Tj\n", xPos + 4, curY + 5.5));
            sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (NOME DO CAMPO) Tj\n", xCampo + 4, curY + 5.5));
            sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (CONTEUDO OBSERVADO) Tj\n", xEncont + 4, curY + 5.5));
            sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (SOLUCAO / REGRA DO MANUAL OFICIAL PDF) Tj\n", xEsper + 4, curY + 5.5));
            sb.append("ET\n");

            // 4. Table Rows
            int pageRows = (p == 1) ? rowsPage1 : rowsOtherPages;
            int rowsWritten = 0;

            while (rowIdx < totalRows && rowsWritten < pageRows) {
                Inconsistencia inc = listaInconsistencias.get(rowIdx);

                String esp1 = inc.valorEsperado;
                String esp2 = "";
                if (esp1 != null && esp1.length() > 58) {
                    int splitPos = esp1.lastIndexOf(' ', 58);
                    if (splitPos <= 0) splitPos = 58;
                    esp2 = esp1.substring(splitPos).trim();
                    esp1 = esp1.substring(0, splitPos).trim();
                }

                float rowHeight = esp2.isEmpty() ? 19f : 27f;
                curY -= rowHeight;

                if (rowIdx % 2 == 1) {
                    sb.append("0.96 0.97 0.98 rg\n");
                    sb.append(String.format(Locale.US, "%.2f %.2f %.2f %.2f re f\n", marginX, curY, contentWidth, rowHeight));
                }

                sb.append("0.88 0.90 0.92 RG 0.5 w\n");
                sb.append(String.format(Locale.US, "%.2f %.2f m %.2f %.2f l s\n", marginX, curY, marginX + contentWidth, curY));

                float textBaseline = esp2.isEmpty() ? (curY + 5.5f) : (curY + 13.5f);

                sb.append("BT\n");
                if ("ERRO".equals(inc.tipo)) {
                    sb.append("0.75 0.0 0.0 rg /F1 7.5 Tf\n");
                } else {
                    sb.append("0.75 0.40 0.0 rg /F1 7.5 Tf\n");
                }
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (%s) Tj\n", xTipo + 4, textBaseline, escapePdfText(inc.tipo)));

                sb.append("0.15 0.15 0.15 rg /F2 8 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (%d) Tj\n", xLin + 4, textBaseline, inc.linha));
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (%s) Tj\n", xSeg + 4, textBaseline, escapePdfText(trunc(inc.segmento, 16))));
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (%s) Tj\n", xPos + 4, textBaseline, escapePdfText(inc.posicao)));
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (%s) Tj\n", xCampo + 4, textBaseline, escapePdfText(trunc(inc.campo, 26))));
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (%s) Tj\n", xEncont + 4, textBaseline, escapePdfText(trunc(inc.valorEncontrado, 25))));

                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (%s) Tj\n", xEsper + 4, textBaseline, escapePdfText(esp1)));
                if (!esp2.isEmpty()) {
                    sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (%s) Tj\n", xEsper + 4, curY + 4f, escapePdfText(trunc(esp2, 58))));
                }
                sb.append("ET\n");

                rowIdx++;
                rowsWritten++;
            }

            if (totalRows == 0) {
                curY -= 35f;
                sb.append("0.85 0.96 0.85 rg\n");
                sb.append(String.format(Locale.US, "%.2f %.2f %.2f 30 re f\n", marginX, curY, contentWidth));
                sb.append("0.0 0.50 0.0 rg\n");
                sb.append("BT /F1 10.5 Tf\n");
                sb.append(String.format(Locale.US, "1 0 0 1 %.2f %.2f Tm (NENHUMA INCONSISTENCIA ENCONTRADA. O ARQUIVO ESTA 100%% EM CONFORMIDADE COM O MANUAL DO BANCO.) Tj ET\n", marginX + 20, curY + 10));
            }

            // 5. Footer on each page
            sb.append("0.75 0.78 0.82 RG 0.5 w\n");
            sb.append(String.format(Locale.US, "%.2f 35 m %.2f 35 l s\n", marginX, marginX + contentWidth));

            sb.append("0.30 0.30 0.30 rg\n");
            sb.append("BT\n");
            sb.append("/F1 8 Tf\n");
            sb.append(String.format(Locale.US, "1 0 0 1 %.2f 22 Tm (Idealizado por: %s | SOUL MV   -   Versao: %s   -   Criado: %s   -   Modificado: %s) Tj\n",
                    marginX, escapePdfText(AUTOR), escapePdfText(VERSAO_APP), escapePdfText(DATA_CRIACAO), escapePdfText(DATA_MODIFICACAO)));
            sb.append(String.format(Locale.US, "/F2 8 Tf 1 0 0 1 %.2f 22 Tm (Pagina %d de %d) Tj\n",
                    marginX + contentWidth - 65, p, totalPages));
            sb.append("ET\n");

            pageStreams.add(sb.toString());
        }

        SimplePdfWriterLandscape writer = new SimplePdfWriterLandscape();
        byte[] pdfBytes = writer.buildPdf(pageStreams);
        try (FileOutputStream fos = new FileOutputStream(dest)) {
            fos.write(pdfBytes);
        }
    }

    public static class SimplePdfWriterLandscape {
        private ByteArrayOutputStream baos = new ByteArrayOutputStream();
        private List<Integer> xrefs = new ArrayList<>();
        private int objCount = 0;

        public SimplePdfWriterLandscape() {
            writeString("%PDF-1.4\n");
            writeString("%\u00E2\u00E3\u00CF\u00D3\n");
        }

        private void writeString(String s) {
            try {
                baos.write(s.getBytes("ISO-8859-1"));
            } catch (Exception e) {}
        }

        public int startObject() {
            objCount++;
            xrefs.add(baos.size());
            writeString(objCount + " 0 obj\n");
            return objCount;
        }

        public void endObject() {
            writeString("endobj\n");
        }

        public byte[] buildPdf(List<String> pageStreams) {
            int numPages = pageStreams.size();

            startObject();
            writeString("<< /Type /Catalog /Pages 2 0 R >>\n");
            endObject();

            int firstPageId = 3;
            int lastPageId = firstPageId + numPages - 1;
            int firstStreamId = lastPageId + 1;
            int f1Id = firstStreamId + numPages;
            int f2Id = f1Id + 1;

            startObject();
            StringBuilder kids = new StringBuilder("[");
            for (int p = 0; p < numPages; p++) {
                kids.append((firstPageId + p)).append(" 0 R ");
            }
            kids.append("]");
            writeString("<< /Type /Pages /Kids " + kids + " /Count " + numPages + " >>\n");
            endObject();

            for (int p = 0; p < numPages; p++) {
                startObject();
                int streamId = firstStreamId + p;
                writeString("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 842 595] " +
                        "/Contents " + streamId + " 0 R " +
                        "/Resources << /Font << /F1 " + f1Id + " 0 R /F2 " + f2Id + " 0 R >> >> >>\n");
                endObject();
            }

            for (int p = 0; p < numPages; p++) {
                startObject();
                byte[] streamBytes;
                try {
                    streamBytes = pageStreams.get(p).getBytes("ISO-8859-1");
                } catch (Exception e) {
                    streamBytes = new byte[0];
                }
                writeString("<< /Length " + streamBytes.length + " >>\nstream\n");
                try {
                    baos.write(streamBytes);
                } catch (Exception e) {}
                writeString("\nendstream\n");
                endObject();
            }

            startObject();
            writeString("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>\n");
            endObject();

            startObject();
            writeString("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>\n");
            endObject();

            int startXref = baos.size();
            writeString("xref\n0 " + (objCount + 1) + "\n");
            writeString("0000000000 65535 f \n");
            for (int offset : xrefs) {
                writeString(String.format("%010d 00000 n \n", offset));
            }

            writeString("trailer\n<< /Size " + (objCount + 1) + " /Root 1 0 R >>\n");
            writeString("startxref\n" + startXref + "\n%%EOF\n");

            return baos.toByteArray();
        }
    }

    private static String escapePdfText(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '(') sb.append("\\(");
            else if (c == ')') sb.append("\\)");
            else if (c == '\\') sb.append("\\\\");
            else if (c < 32 || (c > 126 && c < 160)) sb.append(' ');
            else sb.append(c);
        }
        return sb.toString();
    }

    private void exportarRelatorioTxt() {
        if (listaInconsistencias.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Nenhuma inconsistência para exportar.", "Aviso", JOptionPane.INFORMATION_MESSAGE);
            return;
        }

        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Salvar Relatório de Inconsistências (TXT)");

        File arquivoOrigem = new File(txtArquivo.getText().trim());
        if (arquivoOrigem.exists() && arquivoOrigem.getParentFile() != null) {
            fc.setCurrentDirectory(arquivoOrigem.getParentFile());
        }

        String nomeBase = arquivoOrigem.getName();
        if (nomeBase.isEmpty()) nomeBase = "remessa";
        if (nomeBase.contains(".")) {
            nomeBase = nomeBase.substring(0, nomeBase.lastIndexOf('.'));
        }

        fc.setSelectedFile(new File("Relatorio_Validacao_" + nomeBase + "_" + new SimpleDateFormat("yyyyMMdd_HHmmss").format(new Date()) + ".txt"));
        fc.setFileFilter(new FileNameExtensionFilter("Arquivo Texto (*.txt)", "txt"));

        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File dest = fc.getSelectedFile();
            if (!dest.getName().toLowerCase().endsWith(".txt")) {
                dest = new File(dest.getAbsolutePath() + ".txt");
            }

            if (dest.exists()) {
                int sobrescrever = JOptionPane.showConfirmDialog(this,
                        "O arquivo já existe:\n" + dest.getAbsolutePath() + "\n\nDeseja substituí-lo?",
                        "Confirmar Substituição", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                if (sobrescrever != JOptionPane.YES_OPTION) {
                    return;
                }
            }

            try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(dest), "UTF-8"))) {
                pw.println("====================================================================================================");
                pw.println("RELATÓRIO DE VALIDAÇÃO DE LAYOUT CNAB 240 - SOUL MV");
                pw.println("Arquivo Analisado : " + txtArquivo.getText());
                pw.println("Layout / Banco    : " + cbLayout.getSelectedItem());
                pw.println("Data da Análise   : " + new SimpleDateFormat("dd/MM/yyyy HH:mm:ss").format(new Date()));
                pw.println("Total de Linhas   : " + linhasArquivo.size());
                pw.println("Inconsistências   : " + listaInconsistencias.size());
                pw.printf("Idealizado por    : %s | SOUL MV   •   Versão: %s   •   Criado: %s   •   Modificado: %s   •   Usuário: %s%n",
                        AUTOR, VERSAO_APP, DATA_CRIACAO, DATA_MODIFICACAO, usuarioLogado);
                pw.println("====================================================================================================");
                pw.println();
                pw.printf("%-7s | %-5s | %-16s | %-9s | %-30s | %-20s | %s%n",
                        "TIPO", "LINHA", "SEGMENTO", "POSIÇÃO", "CAMPO", "ENCONTRADO", "ESPERADO NO MANUAL");
                pw.println(new String(new char[130]).replace("\0", "-"));

                for (Inconsistencia inc : listaInconsistencias) {
                    pw.printf("%-7s | %-5d | %-16s | %-9s | %-30s | %-20s | %s%n",
                            inc.tipo, inc.linha, inc.segmento, inc.posicao,
                            trunc(inc.campo, 30), trunc(inc.valorEncontrado, 20), inc.valorEsperado);
                    if (inc.detalhe != null && !inc.detalhe.isEmpty()) {
                        pw.println("        -> Detalhe: " + inc.detalhe);
                    }
                }
                pw.println();
                pw.println("====================================================================================================");
                JOptionPane.showMessageDialog(this, "Relatório TXT salvo com sucesso em:\n" + dest.getAbsolutePath(), "Sucesso", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Erro ao salvar relatório: " + ex.getMessage(), "Erro", JOptionPane.ERROR_MESSAGE);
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

    private static boolean isDataValida(String s) {
        if (s == null || s.length() != 8 || !isNumerico(s)) return false;
        try {
            int d = Integer.parseInt(s.substring(0, 2));
            int m = Integer.parseInt(s.substring(2, 4));
            int a = Integer.parseInt(s.substring(4, 8));
            if (m < 1 || m > 12 || d < 1 || d > 31 || a < 2000 || a > 2100) return false;
            Calendar cal = Calendar.getInstance();
            cal.setLenient(false);
            cal.set(a, m - 1, d);
            cal.getTime();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean isHoraValida(String s) {
        if (s == null || s.length() != 6 || !isNumerico(s)) return false;
        try {
            int h = Integer.parseInt(s.substring(0, 2));
            int m = Integer.parseInt(s.substring(2, 4));
            int sec = Integer.parseInt(s.substring(4, 6));
            return h >= 0 && h <= 23 && m >= 0 && m <= 59 && sec >= 0 && sec <= 59;
        } catch (Exception e) {
            return false;
        }
    }

    private static String calcularModulo11BB(String numero) {
        int[] pesos = {2, 3, 4, 5, 6, 7, 8, 9};
        int soma = 0;
        int pIdx = 0;
        String s = numero.trim();
        for (int i = s.length() - 1; i >= 0; i--) {
            char ch = s.charAt(i);
            if (Character.isDigit(ch)) {
                soma += (ch - '0') * pesos[pIdx % pesos.length];
                pIdx++;
            }
        }
        int resto = soma % 11;
        int dv = 11 - resto;
        if (dv == 10) return "X";
        if (dv == 11 || dv == 0) return "0";
        return String.valueOf(dv);
    }

    private static String trunc(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max);
    }

    public static void main(String[] args) {
        // Modo CLI
        if (args.length > 0 && (args[0].equals("--cli") || (args.length > 1 && args[1].equals("--cli")))) {
            String arq = args[0].equals("--cli") ? args[1] : args[0];
            try {
                File f = new File(arq);
                List<String> linhas = new ArrayList<>();
                List<byte[]> raws = new ArrayList<>();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "ISO-8859-1"))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        linhas.add(line);
                        raws.add(line.getBytes("ISO-8859-1"));
                    }
                }
                String b = linhas.get(0).substring(0, 3);
                ConfigBanco cfg = BANCOS_CNAB240.getOrDefault(b, BANCOS_CNAB240.get("001"));
                List<Inconsistencia> incs = processarLinhasCnab240(linhas, raws, cfg);

                System.out.println("====================================================================================================");
                System.out.println("VALIDACAO CNAB 240 - BANCO: " + cfg.nome + " (" + cfg.codigo + ") | MANUAL: " + cfg.manualPdf);
                System.out.println("ARQUIVO: " + f.getName());
                System.out.println("====================================================================================================");
                if (incs.isEmpty()) {
                    System.out.println("[OK] SUCESSO: Arquivo 100% VALIDO conforme o " + cfg.manualPdf + "!");
                } else {
                    long erros = incs.stream().filter(i -> "ERRO".equals(i.tipo)).count();
                    long alertas = incs.stream().filter(i -> "ALERTA".equals(i.tipo)).count();
                    System.out.println("Inconsistencias: " + incs.size() + " (" + erros + " erros, " + alertas + " alertas)\n");
                    System.out.printf("%-7s | %-4s | %-18s | %-9s | %-30s | %-20s | %s%n",
                            "TIPO", "LIN", "SEGMENTO", "POSICAO", "CAMPO", "ENCONTRADO", "ESPERADO NO MANUAL");
                    System.out.println(new String(new char[130]).replace("\0", "-"));
                    for (Inconsistencia inc : incs) {
                        System.out.printf("%-7s | %-4d | %-18s | %-9s | %-30s | %-20s | %s%n",
                                inc.tipo, inc.linha, inc.segmento, inc.posicao,
                                trunc(inc.campo, 30), trunc(inc.valorEncontrado, 20), inc.valorEsperado);
                    }
                }
                System.out.println("====================================================================================================");
                System.out.printf("Idealizado por: %s | SOUL MV   •   Versão: %s   •   Criado: %s   •   Modificado: %s%n",
                        AUTOR, VERSAO_APP, DATA_CRIACAO, DATA_MODIFICACAO);
            } catch (Exception e) {
                System.err.println("Erro: " + e.getMessage());
            }
            return;
        }

        int portaWeb = 8080;
        try {
            String envPort = System.getenv("PORT");
            if (envPort != null && !envPort.trim().isEmpty()) {
                portaWeb = Integer.parseInt(envPort.trim());
            }
        } catch (Exception ignored) {}

        boolean modoServer = GraphicsEnvironment.isHeadless()
                || (args.length > 0 && args[0].equalsIgnoreCase("--server"));

        if (!modoServer) {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {}
        }

        // Estratégia Híbrida / Nuvem:
        // 1. Sempre inicia o Servidor Web na porta configurada (PORT ou 8080)
        ValidadorWebServer.iniciar(portaWeb);

        // Se o usuário executar passando argumento "--desktop" (em ambiente gráfico), abre a janela Java Swing
        if (!modoServer && args.length > 0 && args[0].equalsIgnoreCase("--desktop")) {
            SwingUtilities.invokeLater(() -> {
                LoginDialog loginDlg = new LoginDialog(null);
                loginDlg.setVisible(true);
                if (loginDlg.isAutenticado()) {
                    ValidadorCnabApp app = new ValidadorCnabApp();
                    app.setVisible(true);
                    SwingUtilities.invokeLater(() -> app.verificarAtualizacaoManual(false));
                } else {
                    System.exit(0);
                }
            });
            return;
        }

        // No Desktop local (sem --server), abre diretamente no Navegador Web em formato HTML5
        if (!modoServer) {
            try {
                Desktop.getDesktop().browse(new java.net.URI("http://localhost:" + portaWeb));
            } catch (Exception ex) {
                System.out.println("Acesse o validador no navegador: http://localhost:" + portaWeb);
            }
        } else {
            System.out.println("Modo Servidor Nuvem/Headless ativo em http://0.0.0.0:" + portaWeb);
        }

        // Mantem o servidor ativo em background
        try {
            Thread.currentThread().join();
        } catch (Exception ignored) {}
    }
}

