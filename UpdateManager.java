import java.io.*;
import java.lang.management.ManagementFactory;
import java.net.URL;
import java.security.CodeSource;
import java.util.*;
import java.awt.*;
import javax.swing.*;
import javax.swing.border.EmptyBorder;

public class UpdateManager {

    public static class InfoVersao {
        public String versao = "";
        public String data = "";
        public String autor = "";
        public String notas = "";
        public String nomeJar = "Validador_CNAB_MultiBancos.jar";
        public File arquivoJarOrigem = null;
    }

    private static final String[] CAMINHOS_VERSAO = {
            "G:\\Meu Drive\\Validador_Dados_Corp\\versao_atual.properties",
            "G:\\Drives compartilhados\\Validador_Dados_Corp\\versao_atual.properties",
            "P:\\Validador_Dados\\versao_atual.properties",
            "\\\\melnos\\publico\\Validador_Dados\\versao_atual.properties",
            "C:\\Validador_Dados\\versao_atual.properties"
    };

    /**
     * Localiza e lê as informações da versão mais recente disponível na rede ou local compartilhado.
     */
    public static InfoVersao verificarVersaoDisponivel() {
        for (String c : CAMINHOS_VERSAO) {
            File f = new File(c);
            if (f.exists() && f.isFile()) {
                try {
                    Properties props = new Properties();
                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (line.startsWith("\ufeff")) line = line.substring(1);
                            line = line.trim();
                            if (line.startsWith("#") || line.startsWith("!") || line.isEmpty()) continue;
                            int eq = line.indexOf('=');
                            if (eq > 0) {
                                String k = line.substring(0, eq).trim();
                                if (k.startsWith("\ufeff")) k = k.substring(1).trim();
                                String v = line.substring(eq + 1).trim();
                                props.setProperty(k, v);
                            }
                        }
                    }

                    InfoVersao info = new InfoVersao();
                    info.versao = props.getProperty("versao", "").trim();
                    if (info.versao.isEmpty()) {
                        for (String key : props.stringPropertyNames()) {
                            if (key.contains("versao")) {
                                info.versao = props.getProperty(key, "").trim();
                                break;
                            }
                        }
                    }

                    info.data = props.getProperty("data", "").trim();
                    info.autor = props.getProperty("autor", "Erick Farias").trim();
                    info.notas = props.getProperty("notas", "").trim();
                    info.nomeJar = props.getProperty("arquivo_jar", "Validador_CNAB_MultiBancos.jar").trim();

                    File jarOrigem = new File(f.getParentFile(), info.nomeJar);
                    if (jarOrigem.exists()) {
                        info.arquivoJarOrigem = jarOrigem;
                    }
                    if (!info.versao.isEmpty()) {
                        return info;
                    }
                } catch (Exception ignored) {}
            }
        }
        return null;
    }

    /**
     * Compara duas versões semânticas (ex: v2.1.0 vs v2.2.0).
     */
    public static boolean isVersaoMaisRecente(String vLocal, String vRemota) {
        if (vRemota == null || vRemota.trim().isEmpty()) return false;
        if (vLocal == null || vLocal.trim().isEmpty()) return true;

        try {
            int[] numsLocal = parseVersaoNumerica(vLocal);
            int[] numsRemoto = parseVersaoNumerica(vRemota);
            int maxLen = Math.max(numsLocal.length, numsRemoto.length);

            for (int i = 0; i < maxLen; i++) {
                int l = i < numsLocal.length ? numsLocal[i] : 0;
                int r = i < numsRemoto.length ? numsRemoto[i] : 0;
                if (r > l) return true;
                if (r < l) return false;
            }
        } catch (Exception e) {
            return !vLocal.equalsIgnoreCase(vRemota);
        }
        return false;
    }

    private static int[] parseVersaoNumerica(String v) {
        String limpa = v.replaceAll("[^0-9.]", "");
        String[] partes = limpa.split("\\.");
        java.util.List<Integer> list = new ArrayList<>();
        for (String p : partes) {
            if (!p.trim().isEmpty()) {
                try {
                    list.add(Integer.parseInt(p.trim()));
                } catch (NumberFormatException ignored) {}
            }
        }
        int[] res = new int[list.size()];
        for (int i = 0; i < list.size(); i++) res[i] = list.get(i);
        return res;
    }

    /**
     * Identifica o arquivo JAR que está atualmente em execução ou busca na pasta ativa.
     */
    public static File getJarEmExecucao(Class<?> mainClass) {
        try {
            CodeSource cs = mainClass.getProtectionDomain().getCodeSource();
            if (cs != null) {
                URL loc = cs.getLocation();
                File f = new File(loc.toURI());
                if (f.isFile() && f.getName().toLowerCase().endsWith(".jar")) {
                    return f;
                }
                if (f.isDirectory()) {
                    File candidate = new File(f, "Validador_CNAB_MultiBancos.jar");
                    if (candidate.exists()) return candidate;
                }
            }
        } catch (Exception ignored) {}

        // Fallback 1: pasta do diretório corrente
        try {
            File cur = new File(System.getProperty("user.dir"), "Validador_CNAB_MultiBancos.jar");
            if (cur.exists()) return cur;
        } catch (Exception ignored) {}

        // Fallback 2: Desktop
        try {
            File dsk = new File(System.getProperty("user.home") + "\\Desktop\\Validador_CNAB_MultiBancos.jar");
            if (dsk.exists()) return dsk;
        } catch (Exception ignored) {}

        return null;
    }

    /**
     * Executa a atualização com janela visual de progresso (Carregamento / Copiando / Concluído).
     */
    public static void executarAtualizacaoComProgresso(Component parent, File jarAtual, File novoJarOrigem, String versaoAlvo) {
        if (novoJarOrigem == null || !novoJarOrigem.exists()) {
            JOptionPane.showMessageDialog(parent,
                    "O arquivo da nova versão não foi localizado na rede em:\\n" +
                            (novoJarOrigem != null ? novoJarOrigem.getAbsolutePath() : "P:\\Validador_Dados"),
                    "Arquivo Não Encontrado", JOptionPane.ERROR_MESSAGE);
            return;
        }

        // Se não conseguiu identificar o jarAtual automaticamente, pergunta à pessoa onde está a pasta dela
        if (jarAtual == null || !jarAtual.exists()) {
            JFileChooser fc = new JFileChooser();
            fc.setDialogTitle("Localize o seu arquivo Validador_CNAB_MultiBancos.jar para atualizar");
            fc.setSelectedFile(new File("Validador_CNAB_MultiBancos.jar"));
            if (fc.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
                jarAtual = fc.getSelectedFile();
            } else {
                return;
            }
        }

        final File fJarDestino = jarAtual;
        final File fJarOrigem = novoJarOrigem;
        final File dirDestino = fJarDestino.getParentFile();

        // Janela de Diálogo com barra de progresso (Carregamento Visual)
        JDialog dlgProgress = new JDialog((Frame) SwingUtilities.getWindowAncestor(parent), "Atualizando Validador CNAB - SOUL MV", true);
        dlgProgress.setSize(480, 200);
        dlgProgress.setResizable(false);
        dlgProgress.setLocationRelativeTo(parent);
        dlgProgress.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);

        JPanel p = new JPanel(new BorderLayout(10, 10));
        p.setBorder(new EmptyBorder(15, 15, 15, 15));
        dlgProgress.setContentPane(p);

        JLabel lblTitulo = new JLabel("Atualizando para a versão " + versaoAlvo + "...", JLabel.LEFT);
        lblTitulo.setFont(new Font("Segoe UI", Font.BOLD, 14));
        lblTitulo.setForeground(new Color(25, 75, 140));
        p.add(lblTitulo, BorderLayout.NORTH);

        JPanel pMid = new JPanel(new GridLayout(3, 1, 4, 4));
        JLabel lblStatus = new JLabel("Conectando à pasta de rede e baixando arquivo...");
        lblStatus.setFont(new Font("Segoe UI", Font.PLAIN, 12));
        pMid.add(lblStatus);

        JProgressBar pb = new JProgressBar();
        pb.setIndeterminate(true);
        pMid.add(pb);

        JLabel lblPasta = new JLabel("Pasta de destino: " + dirDestino.getAbsolutePath());
        lblPasta.setFont(new Font("Segoe UI", Font.PLAIN, 10));
        lblPasta.setForeground(new Color(110, 110, 110));
        pMid.add(lblPasta);
        p.add(pMid, BorderLayout.CENTER);

        // Worker em background
        SwingWorker<Boolean, String> worker = new SwingWorker<Boolean, String>() {
            @Override
            protected Boolean doInBackground() throws Exception {
                publish("Baixando nova versão do servidor...");
                Thread.sleep(800);

                File tempNovo = new File(dirDestino, "Validador_CNAB_MultiBancos.jar.update");
                copiarArquivo(fJarOrigem, tempNovo);

                publish("Arquivo baixado com sucesso! Preparando substituição...");
                Thread.sleep(600);

                // Script autônomo com cd /d na pasta de destino, eliminando erro de 'arquivo em lotes'
                File scriptBat = new File(dirDestino, "exec_atualizacao.bat");
                String pid = "";
                try {
                    String jvmName = ManagementFactory.getRuntimeMXBean().getName();
                    if (jvmName.contains("@")) pid = jvmName.split("@")[0];
                } catch (Exception ignored) {}

                StringBuilder bat = new StringBuilder();
                bat.append("@echo off\r\n");
                bat.append("cd /d \"").append(dirDestino.getAbsolutePath()).append("\"\r\n");
                bat.append("title Atualizando Validador ERP - SOUL MV...\r\n");
                bat.append("echo Aguardando liberacao do arquivo...\r\n");
                bat.append("timeout /t 2 /nobreak > nul\r\n");

                if (!pid.isEmpty()) {
                    bat.append("taskkill /PID ").append(pid).append(" /F > nul 2>&1\r\n");
                }

                bat.append("set TENTATIVAS=0\r\n");
                bat.append(":TENTAR_COPIA\r\n");
                bat.append("set /a TENTATIVAS+=1\r\n");
                bat.append("copy /y \"").append(tempNovo.getName()).append("\" \"").append(fJarDestino.getName()).append("\" > nul 2>&1\r\n");
                bat.append("if not errorlevel 1 goto COPIA_SUCESSO\r\n");
                bat.append("move /y \"").append(tempNovo.getName()).append("\" \"").append(fJarDestino.getName()).append("\" > nul 2>&1\r\n");
                bat.append("if not errorlevel 1 goto COPIA_SUCESSO\r\n");
                bat.append("if %TENTATIVAS% GEQ 10 goto FALHA\r\n");
                bat.append("timeout /t 1 /nobreak > nul\r\n");
                bat.append("goto TENTAR_COPIA\r\n");

                bat.append(":COPIA_SUCESSO\r\n");
                bat.append("if exist \"").append(tempNovo.getName()).append("\" del \"").append(tempNovo.getName()).append("\" > nul 2>&1\r\n");
                bat.append("echo [OK] Executavel atualizado com sucesso!\r\n");
                bat.append("start javaw -jar \"").append(fJarDestino.getName()).append("\"\r\n");
                bat.append("timeout /t 1 /nobreak > nul\r\n");
                bat.append("(goto) 2>nul & del \"%~f0\"\r\n");

                bat.append(":FALHA\r\n");
                bat.append("echo [ERRO] Nao foi possivel substituir o executavel automaticamente.\r\n");
                bat.append("pause\r\n");
                bat.append("exit\r\n");

                try (PrintWriter pw = new PrintWriter(new OutputStreamWriter(new FileOutputStream(scriptBat), "ASCII"))) {
                    pw.print(bat.toString());
                }

                publish("Substituindo executável e reiniciando...");
                Thread.sleep(600);

                ProcessBuilder pb = new ProcessBuilder("cmd.exe", "/c", "start", "\"Atualizador\"", "/min", scriptBat.getAbsolutePath());
                pb.directory(dirDestino);
                pb.start();

                return true;
            }

            @Override
            protected void process(java.util.List<String> chunks) {
                if (!chunks.isEmpty()) {
                    lblStatus.setText(chunks.get(chunks.size() - 1));
                }
            }

            @Override
            protected void done() {
                dlgProgress.dispose();
                try {
                    if (get()) {
                        System.exit(0); // Encerra processo Java para o script assumir e reiniciar
                    }
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(parent,
                            "Erro durante a cópia da atualização: " + ex.getMessage() + "\\n" +
                                    "Você pode copiar manualmente o arquivo de:\\n" + fJarOrigem.getAbsolutePath(),
                            "Falha", JOptionPane.ERROR_MESSAGE);
                }
            }
        };

        worker.execute();
        dlgProgress.setVisible(true);
    }

    private static void copiarArquivo(File src, File dst) throws IOException {
        try (InputStream in = new FileInputStream(src);
             OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[8192];
            int len;
            while ((len = in.read(buf)) > 0) {
                out.write(buf, 0, len);
            }
        }
    }
}
