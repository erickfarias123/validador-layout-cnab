import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

public class ValidadorWebServer {

    private static HttpServer server;
    private static int porta = 8080;
    private static boolean emExecucao = false;

    // Sessões ativas em memória: Token -> UsuarioLogado
    private static final Map<String, String> sessoesAtivas = new ConcurrentHashMap<>();

    public static synchronized boolean iniciar(int port) {
        if (emExecucao) return true;
        porta = port;
        try {
            // "0.0.0.0" permite conexoes de qualquer IP da rede (outros usuarios)
            server = HttpServer.create(new InetSocketAddress("0.0.0.0", porta), 0);
            server.setExecutor(Executors.newCachedThreadPool());

            // Rotas Web Principais
            server.createContext("/", new RotaPrincipalHandler());
            server.createContext("/api/login", new LoginApiHandler());
            server.createContext("/api/logout", new LogoutApiHandler());
            server.createContext("/api/session", new SessionCheckApiHandler());
            server.createContext("/api/validar-cnab", new ValidarCnabApiHandler());
            server.createContext("/api/validar-contabil", new ValidarContabilApiHandler());
            server.createContext("/api/raiox", new RaioXApiHandler());
            server.createContext("/api/status", new StatusApiHandler());
            server.createContext("/api/health", exchange -> enviarRespostaJson(exchange, 200, "{\"status\":\"ok\",\"versao\":\"" + ValidadorCnabApp.VERSAO_APP + "\"}"));

            // Rotas dos Botões e Funções Integradas
            server.createContext("/api/manuais/download", new DownloadManualApiHandler());
            server.createContext("/api/sql/gerar", new GerarSqlApiHandler());
            server.createContext("/api/sugestao/enviar", new EnviarSugestaoApiHandler());

            // Rotas do Painel de Administração (Exclusivo ADMIN)
            server.createContext("/api/admin/dados", new AdminDadosApiHandler());
            server.createContext("/api/admin/alternar-perfil", new AdminAlternarPerfilApiHandler());
            server.createContext("/api/admin/analisar-sugestao", new AdminAnalisarSugestaoApiHandler());
            server.createContext("/api/solicitar-acesso", new SolicitarAcessoApiHandler());
            server.createContext("/api/admin/cadastrar-usuario", new AdminCadastrarUsuarioApiHandler());
            server.createContext("/api/admin/solicitacoes", new AdminSolicitacoesApiHandler());
            server.createContext("/api/admin/aprovar-solicitacao", new AdminAprovarSolicitacaoApiHandler());
            server.createContext("/api/admin/rejeitar-solicitacao", new AdminRejeitarSolicitacaoApiHandler());
            server.createContext("/api/admin/alternar-bloqueio", new AdminAlternarBloqueioApiHandler());
            server.createContext("/api/admin/resetar-senha", new AdminResetarSenhaApiHandler());
            server.createContext("/api/update-check", new UpdateCheckApiHandler());
            server.createContext("/api/executar-update", new ExecutarUpdateApiHandler());
            server.createContext("/api/trocar-senha", new TrocarSenhaApiHandler());

            server.start();
            emExecucao = true;
            System.out.println("Servidor Web do Validador ERP ativo na porta: " + porta + " (0.0.0.0)");
            return true;
        } catch (Exception e) {
            System.err.println("Erro ao iniciar servidor Web na porta " + porta + ": " + e.getMessage());
            return false;
        }
    }

    public static synchronized void parar() {
        if (server != null && emExecucao) {
            server.stop(0);
            emExecucao = false;
        }
    }

    public static boolean isEmExecucao() { return emExecucao; }
    public static int getPorta() { return porta; }
    public static String getUrlLocal() { return "http://localhost:" + porta; }
    public static String getUrlRede() { return "http://10.120.124.93:" + porta; }

    private static String obterUsuarioDaRequisicao(HttpExchange exchange) {
        String cookieHeader = exchange.getRequestHeaders().getFirst("Cookie");
        if (cookieHeader != null) {
            for (String c : cookieHeader.split(";")) {
                String[] par = c.trim().split("=");
                if (par.length == 2 && "SESSION_TOKEN".equals(par[0])) {
                    String token = par[1];
                    if (sessoesAtivas.containsKey(token)) {
                        return sessoesAtivas.get(token);
                    }
                }
            }
        }
        return null;
    }

    private static boolean isUsuarioAdmin(String u) {
        if (u == null) return false;
        ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
        ValidadorCnabApp.UsuarioApp usr = d.usuarios.get(u.toLowerCase());
        return usr != null && "ADMIN".equalsIgnoreCase(usr.perfil);
    }

    // -------------------------------------------------------------
    // HANDLERS DE AUTENTICAÇÃO E SESSÃO
    // -------------------------------------------------------------

    static class LoginApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                enviarRespostaJson(exchange, 405, "{\"erro\":\"Metodo nao permitido\"}");
                return;
            }

            try {
                String body = lerStream(exchange.getRequestBody());
                Map<String, String> params = parseFormBody(body);
                String user = params.get("usuario");
                String pass = params.get("senha");

                if (user == null || pass == null || user.trim().isEmpty() || pass.trim().isEmpty()) {
                    enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"Informe usuario e senha.\"}");
                    return;
                }

                user = user.trim().toLowerCase();
                ValidadorCnabApp.DadosControle dados = ValidadorCnabApp.ControleAcessoManager.carregar();
                ValidadorCnabApp.UsuarioApp u = dados.usuarios.get(user);

                if (u == null) {
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":false,\"mensagem\":\"Usuario nao cadastrado na base corporativa. Solicite acesso ao administrador.\"}");
                    return;
                }

                if (!u.ativo) {
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":false,\"mensagem\":\"Usuario bloqueado. Contate o administrador.\"}");
                    return;
                }

                String hashInformado = ValidadorCnabApp.gerarHashSha256(pass);
                // Permite autenticar tanto pela senha atual cadastrada quanto pela senha inicial (nome de usuario) caso esteja marcado para trocar
                boolean senhaCorreta = hashInformado.equals(u.senhaHash);
                boolean senhaEhUsuario = pass.trim().equalsIgnoreCase(u.username) || hashInformado.equals(ValidadorCnabApp.gerarHashSha256(u.username));
                
                if (!senhaCorreta && !(u.forcarTrocaSenha && senhaEhUsuario)) {
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":false,\"mensagem\":\"Senha incorreta. No primeiro acesso utilize o seu proprio usuario de rede.\"}");
                    return;
                }

                // Se for primeiro acesso ou troca obrigatória exigida
                if (u.forcarTrocaSenha) {
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":false,\"exigirTroca\":true,\"usuario\":\"" + u.username + "\",\"mensagem\":\"Primeiro acesso identificado! Por favor, cadastre uma nova senha pessoal para continuar.\"}");
                    return;
                }

                String token = UUID.randomUUID().toString();
                sessoesAtivas.put(token, u.username);
                ValidadorCnabApp.ControleAcessoManager.registrarLog(u.username, "LOGIN_WEB_SUCESSO", "Logon realizado no Portal Web (" + u.perfil + ")");

                exchange.getResponseHeaders().add("Set-Cookie", "SESSION_TOKEN=" + token + "; Path=/; HttpOnly");
                enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"usuario\":\"" + u.username + "\",\"nome\":\"" + escapeJson(u.nomeCompleto) + "\",\"perfil\":\"" + u.perfil + "\"}");
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    static class LogoutApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String u = obterUsuarioDaRequisicao(exchange);
            if (u != null) {
                sessoesAtivas.values().removeIf(usr -> usr.equals(u));
            }
            exchange.getResponseHeaders().add("Set-Cookie", "SESSION_TOKEN=deleted; Path=/; Expires=Thu, 01 Jan 1970 00:00:00 GMT");
            enviarRespostaJson(exchange, 200, "{\"sucesso\":true}");
        }
    }

    static class SessionCheckApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String u = obterUsuarioDaRequisicao(exchange);
            if (u != null) {
                ValidadorCnabApp.DadosControle dados = ValidadorCnabApp.ControleAcessoManager.carregar();
                ValidadorCnabApp.UsuarioApp usr = dados.usuarios.get(u);
                String nome = usr != null ? usr.nomeCompleto : u;
                String perfil = usr != null ? usr.perfil : "USER";
                enviarRespostaJson(exchange, 200, "{\"autenticado\":true,\"usuario\":\"" + u + "\",\"nome\":\"" + escapeJson(nome) + "\",\"perfil\":\"" + perfil + "\"}");
            } else {
                enviarRespostaJson(exchange, 200, "{\"autenticado\":false}");
            }
        }
    }

    // -------------------------------------------------------------
    // HANDLERS DAS FUNCIONALIDADES ADICIONAIS
    // -------------------------------------------------------------

    static class DownloadManualApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String q = exchange.getRequestURI().getQuery();
            String cod = "001";
            if (q != null && q.contains("banco=")) {
                cod = q.split("banco=")[1].split("&")[0];
            }
            ValidadorCnabApp.ConfigBanco cfg = ValidadorCnabApp.BANCOS_CNAB240.getOrDefault(cod, ValidadorCnabApp.BANCOS_CNAB240.get("001"));
            String nomePdf = (cfg.arquivoPdfLocal != null && !cfg.arquivoPdfLocal.isEmpty()) ? cfg.arquivoPdfLocal : cfg.manualPdf;
            File f = ValidadorCnabApp.localizarArquivoManual(nomePdf);
            if (f == null || !f.exists()) {
                f = ValidadorCnabApp.localizarArquivoManual(cfg.manualPdf);
            }
            if (f != null && f.exists()) {
                byte[] bytes = new byte[(int) f.length()];
                try (FileInputStream fis = new FileInputStream(f)) {
                    fis.read(bytes);
                }
                exchange.getResponseHeaders().set("Content-Type", "application/pdf");
                exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + f.getName() + "\"");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
            } else {
                enviarRespostaJson(exchange, 404, "{\"erro\":\"Manual PDF nao encontrado na pasta do sistema.\"}");
            }
        }
    }

    static class GerarSqlApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String q = exchange.getRequestURI().getQuery();
            String cod = "033";
            if (q != null && q.contains("banco=")) {
                cod = q.split("banco=")[1].split("&")[0];
            }

            Map<String, String> mapaSql = new HashMap<>();
            mapaSql.put("033", "SANTANDER PAGAMENTOS - COM J52.sql");
            mapaSql.put("341", "ITAU_SISPAG_2025.10_AJUSTADO.sql");
            mapaSql.put("001", "BB PAGAMENTO.sql");
            mapaSql.put("237", "Bradesco 240 - Pagamento (Validado).sql");
            mapaSql.put("104", "Layout CNAB240 - CAIXA.sql");
            mapaSql.put("756", "SICOOB 240 - Pagamento (Validado).sql");
            mapaSql.put("041", "BANRISUL - REM_RET (AUT).sql");
            mapaSql.put("422", "SAFRA - REM_RET (VALIDAR).sql");

            String sql = "";
            String nomeArq = "CARGA_LAYOUT_" + cod + ".sql";
            String arqBase = mapaSql.get(cod);
            File sqlFile = null;
            if (arqBase != null) {
                File f1 = new File("sql_layouts", arqBase);
                if (f1.exists()) {
                    sqlFile = f1;
                } else {
                    try {
                        File jarDir = new File(ValidadorWebServer.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParentFile();
                        if (jarDir != null) {
                            File f2 = new File(new File(jarDir, "sql_layouts"), arqBase);
                            if (f2.exists()) sqlFile = f2;
                        }
                    } catch (Exception ignored) {}
                }
            }

            if (sqlFile != null && sqlFile.exists()) {
                sql = lerArquivoSqlFlex(sqlFile);
            } else {
                sql = "-- Carga SQL Oficial do Banco " + cod + " CNAB 240 (Homologado SOUL MV)\n-- Pronto para execucao no DBAMV";
            }

            byte[] b = sql.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/sql; charset=UTF-8");
            exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"" + nomeArq + "\"");
            exchange.sendResponseHeaders(200, b.length);
            try (OutputStream os = exchange.getResponseBody()) { os.write(b); }
        }
    }

    static class EnviarSugestaoApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String u = obterUsuarioDaRequisicao(exchange);
            if (u == null) {
                enviarRespostaJson(exchange, 401, "{\"sucesso\":false,\"mensagem\":\"Efetue login para enviar sugestao.\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                Map<String, String> params = parseFormBody(body);
                String mod = params.getOrDefault("modulo", "Remessa CNAB");
                String sub = params.getOrDefault("subtipo", "Geral");
                String desc = params.getOrDefault("descricao", "").trim();

                if (desc.isEmpty()) {
                    enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"A descricao da sugestao nao pode estar vazia.\"}");
                    return;
                }

                ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
                if (d.sugestoes == null) d.sugestoes = new ArrayList<>();
                ValidadorCnabApp.SugestaoItem item = new ValidadorCnabApp.SugestaoItem(u, mod, sub, desc, "", 0);
                d.sugestoes.add(item);
                ValidadorCnabApp.ControleAcessoManager.salvar(d);
                ValidadorCnabApp.ControleAcessoManager.registrarLog(u, "SUGESTAO_WEB_ENVIADA", mod + " - " + sub);

                enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"mensagem\":\"Sugestao enviada com sucesso ao administrador Erick Farias!\"}");
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    // -------------------------------------------------------------
    // ROTAS ADMINISTRATIVAS (SOMENTE ADMIN)
    // -------------------------------------------------------------

    static class AdminDadosApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String u = obterUsuarioDaRequisicao(exchange);
            if (!isUsuarioAdmin(u)) {
                enviarRespostaJson(exchange, 403, "{\"erro\":\"Acesso negado. Apenas o administrador Erick Farias tem permissao.\"}");
                return;
            }

            ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
            StringBuilder sb = new StringBuilder();
            sb.append("{\"usuarios\":[");
            int i = 0;
            for (ValidadorCnabApp.UsuarioApp usr : d.usuarios.values()) {
                if (i++ > 0) sb.append(",");
                sb.append("{");
                sb.append("\"username\":\"").append(escapeJson(usr.username)).append("\",");
                sb.append("\"nome\":\"").append(escapeJson(usr.nomeCompleto)).append("\",");
                sb.append("\"perfil\":\"").append(usr.perfil).append("\",");
                sb.append("\"ativo\":").append(usr.ativo).append(",");
                sb.append("\"ultimoAcesso\":\"").append(escapeJson(usr.dataUltimoAcesso)).append("\"");
                sb.append("}");
            }
            sb.append("],\"sugestoes\":[");
            i = 0;
            if (d.sugestoes != null) {
                for (ValidadorCnabApp.SugestaoItem s : d.sugestoes) {
                    if (i++ > 0) sb.append(",");
                    sb.append("{");
                    sb.append("\"id\":\"").append(escapeJson(s.id)).append("\",");
                    sb.append("\"usuario\":\"").append(escapeJson(s.usuario)).append("\",");
                    sb.append("\"modulo\":\"").append(escapeJson(s.modulo)).append("\",");
                    sb.append("\"subtipo\":\"").append(escapeJson(s.subTipo)).append("\",");
                    sb.append("\"descricao\":\"").append(escapeJson(s.descricao)).append("\",");
                    sb.append("\"analisado\":").append(s.analisado).append(",");
                    sb.append("\"decisao\":\"").append(escapeJson(s.decisao)).append("\",");
                    sb.append("\"parecer\":\"").append(escapeJson(s.parecerAdmin)).append("\",");
                    sb.append("\"data\":\"").append(escapeJson(s.dataHora)).append("\"");
                    sb.append("}");
                }
            }
            sb.append("]}");
            enviarRespostaJson(exchange, 200, sb.toString());
        }
    }

    static class AdminAlternarPerfilApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String adminUser = obterUsuarioDaRequisicao(exchange);
            if (!isUsuarioAdmin(adminUser)) {
                enviarRespostaJson(exchange, 403, "{\"sucesso\":false,\"mensagem\":\"Acesso negado.\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                Map<String, String> params = parseFormBody(body);
                String userAlvo = params.get("usuario");
                if (userAlvo == null || userAlvo.equalsIgnoreCase("erick.farias") || userAlvo.equalsIgnoreCase("admin")) {
                    enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"Os administradores raiz (admin / erick.farias) nao podem ter o perfil alterado.\"}");
                    return;
                }
                ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
                ValidadorCnabApp.UsuarioApp u = d.usuarios.get(userAlvo.toLowerCase());
                if (u != null) {
                    u.perfil = "ADMIN".equalsIgnoreCase(u.perfil) ? "USER" : "ADMIN";
                    ValidadorCnabApp.ControleAcessoManager.salvar(d);
                    ValidadorCnabApp.ControleAcessoManager.registrarLog(adminUser, "PERFIL_ALTERADO_WEB", u.username + " -> " + u.perfil);
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"novoPerfil\":\"" + u.perfil + "\"}");
                } else {
                    enviarRespostaJson(exchange, 404, "{\"sucesso\":false,\"mensagem\":\"Usuario nao localizado.\"}");
                }
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    static class AdminAnalisarSugestaoApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String adminUser = obterUsuarioDaRequisicao(exchange);
            if (!isUsuarioAdmin(adminUser)) {
                enviarRespostaJson(exchange, 403, "{\"sucesso\":false,\"mensagem\":\"Acesso negado.\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                Map<String, String> params = parseFormBody(body);
                String sugId = params.get("id");
                String decisao = params.getOrDefault("decisao", "ACEITO");
                String parecer = params.getOrDefault("parecer", "");
                boolean analisado = Boolean.parseBoolean(params.getOrDefault("analisado", "true"));

                ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
                ValidadorCnabApp.SugestaoItem alvo = null;
                if (d.sugestoes != null) {
                    for (ValidadorCnabApp.SugestaoItem s : d.sugestoes) {
                        if (s.id.equals(sugId)) { alvo = s; break; }
                    }
                }
                if (alvo != null) {
                    alvo.analisado = analisado;
                    alvo.decisao = decisao;
                    alvo.parecerAdmin = parecer;
                    alvo.dataAnalise = new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date());
                    ValidadorCnabApp.ControleAcessoManager.salvar(d);
                    ValidadorCnabApp.ControleAcessoManager.registrarLog(adminUser, "SUGESTAO_ANALISADA_WEB", alvo.usuario + " -> " + decisao);
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":true}");
                } else {
                    enviarRespostaJson(exchange, 404, "{\"sucesso\":false,\"mensagem\":\"Sugestao nao encontrada.\"}");
                }
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    // -------------------------------------------------------------
    // ROTA PRINCIPAL E HTML DO PORTAL COMPLETO
    // -------------------------------------------------------------

    
    static class SolicitarAcessoApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                enviarRespostaJson(exchange, 405, "{\"sucesso\":false,\"mensagem\":\"Metodo nao permitido\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                Map<String, String> p = parseFormBody(body);
                String user = p.get("usuario");
                String email = p.get("email");
                String nome = p.getOrDefault("nome", "");

                if (user == null || user.trim().isEmpty() || email == null || email.trim().isEmpty()) {
                    enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"Informe o usuario de rede e o e-mail corporativo.\"}");
                    return;
                }

                user = user.trim().toLowerCase();
                email = email.trim();
                if (nome.isEmpty()) nome = user;

                ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
                if (d.usuarios.containsKey(user)) {
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":false,\"mensagem\":\"O usuario '" + user + "' ja possui cadastro no sistema.\"}");
                    return;
                }

                String dtHora = new SimpleDateFormat("dd/MM/yyyy HH:mm").format(new Date());
                String info = dtHora + " | " + email + " | " + nome;
                d.solicitacoesPendentes.put(user, info);
                ValidadorCnabApp.ControleAcessoManager.salvar(d);
                ValidadorCnabApp.ControleAcessoManager.registrarLog(user, "SOLICITACAO_WEB", "Solicitacao de acesso com email: " + email);

                enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"mensagem\":\"Solicitacao enviada com sucesso para Erick Farias! Assim que aprovada, seu acesso sera liberado com senha inicial sendo seu proprio usuario.\"}");
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    static class AdminCadastrarUsuarioApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String adminUser = obterUsuarioDaRequisicao(exchange);
            if (!isUsuarioAdmin(adminUser)) {
                enviarRespostaJson(exchange, 403, "{\"sucesso\":false,\"mensagem\":\"Acesso negado.\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                Map<String, String> p = parseFormBody(body);
                String user = p.get("usuario");
                String nome = p.get("nome");
                String perfil = p.getOrDefault("perfil", "USER");

                if (user == null || user.trim().isEmpty()) {
                    enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"Informe o usuario.\"}");
                    return;
                }
                user = user.trim().toLowerCase();
                if (nome == null || nome.trim().isEmpty()) nome = user;

                ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
                if (d.usuarios.containsKey(user)) {
                    enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"Usuario ja cadastrado.\"}");
                    return;
                }

                ValidadorCnabApp.UsuarioApp novo = new ValidadorCnabApp.UsuarioApp(user, nome.trim(), user, perfil, true);
                d.usuarios.put(user, novo);
                d.solicitacoesPendentes.remove(user);
                ValidadorCnabApp.ControleAcessoManager.removerArquivoSolicitacao(user);
                ValidadorCnabApp.ControleAcessoManager.salvar(d);
                ValidadorCnabApp.ControleAcessoManager.registrarLog(adminUser, "USUARIO_CADASTRADO_WEB", user + " (" + perfil + ")");

                enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"mensagem\":\"Usuario '" + user + "' cadastrado com sucesso! Senha inicial: " + user + "\"}");
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    static class AdminSolicitacoesApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String adminUser = obterUsuarioDaRequisicao(exchange);
            if (!isUsuarioAdmin(adminUser)) {
                enviarRespostaJson(exchange, 403, "{\"erro\":\"Acesso negado.\"}");
                return;
            }
            ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
            StringBuilder sb = new StringBuilder();
            sb.append("{\"solicitacoes\":[");
            int i = 0;
            if (d.solicitacoesPendentes != null) {
                for (Map.Entry<String, String> e : d.solicitacoesPendentes.entrySet()) {
                    if (i++ > 0) sb.append(",");
                    sb.append("{");
                    sb.append("\"usuario\":\"").append(escapeJson(e.getKey())).append("\",");
                    sb.append("\"info\":\"").append(escapeJson(e.getValue())).append("\"");
                    sb.append("}");
                }
            }
            sb.append("]}");
            enviarRespostaJson(exchange, 200, sb.toString());
        }
    }

    static class AdminAprovarSolicitacaoApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String adminUser = obterUsuarioDaRequisicao(exchange);
            if (!isUsuarioAdmin(adminUser)) {
                enviarRespostaJson(exchange, 403, "{\"sucesso\":false,\"mensagem\":\"Acesso negado.\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                Map<String, String> p = parseFormBody(body);
                String user = p.get("usuario");
                String nome = p.getOrDefault("nome", user);

                if (user == null || user.trim().isEmpty()) {
                    enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"Usuario invalido.\"}");
                    return;
                }
                user = user.trim().toLowerCase();

                ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
                ValidadorCnabApp.UsuarioApp novo = new ValidadorCnabApp.UsuarioApp(user, nome.trim(), user, "USER", true);
                d.usuarios.put(user, novo);
                d.solicitacoesPendentes.remove(user);
                ValidadorCnabApp.ControleAcessoManager.removerArquivoSolicitacao(user);
                ValidadorCnabApp.ControleAcessoManager.salvar(d);
                ValidadorCnabApp.ControleAcessoManager.registrarLog(adminUser, "SOLICITACAO_APROVADA_WEB", "Aprovou: " + user);

                enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"mensagem\":\"Acesso aprovado para " + user + "! Senha inicial: " + user + "\"}");
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    
    
    
    static class AdminRejeitarSolicitacaoApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String adminUser = obterUsuarioDaRequisicao(exchange);
            if (!isUsuarioAdmin(adminUser)) {
                enviarRespostaJson(exchange, 403, "{\"sucesso\":false,\"mensagem\":\"Acesso negado.\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                Map<String, String> p = parseFormBody(body);
                String user = p.get("usuario");

                if (user == null || user.trim().isEmpty()) {
                    enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"Usuario invalido.\"}");
                    return;
                }
                user = user.trim().toLowerCase();

                ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
                d.solicitacoesPendentes.remove(user);
                ValidadorCnabApp.ControleAcessoManager.removerArquivoSolicitacao(user);
                ValidadorCnabApp.ControleAcessoManager.salvar(d);
                ValidadorCnabApp.ControleAcessoManager.registrarLog(adminUser, "SOLICITACAO_REJEITADA_WEB", "Rejeitou: " + user);

                enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"mensagem\":\"Solicitacao do usuario " + user + " rejeitada e removida da fila.\"}");
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    static class AdminAlternarBloqueioApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String adminUser = obterUsuarioDaRequisicao(exchange);
            if (!isUsuarioAdmin(adminUser)) {
                enviarRespostaJson(exchange, 403, "{\"sucesso\":false,\"mensagem\":\"Acesso negado.\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                Map<String, String> p = parseFormBody(body);
                String user = p.get("usuario");

                if (user == null || user.equalsIgnoreCase("erick.farias") || user.equalsIgnoreCase("admin")) {
                    enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"Os administradores raiz (admin / erick.farias) nao podem ser bloqueados.\"}");
                    return;
                }
                user = user.trim().toLowerCase();

                ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
                ValidadorCnabApp.UsuarioApp u = d.usuarios.get(user);
                if (u != null) {
                    u.ativo = !u.ativo;
                    ValidadorCnabApp.ControleAcessoManager.salvar(d);
                    String acao = u.ativo ? "DESBLOQUEADO" : "BLOQUEADO";
                    ValidadorCnabApp.ControleAcessoManager.registrarLog(adminUser, "USUARIO_" + acao + "_WEB", u.username);
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"ativo\":" + u.ativo + ",\"mensagem\":\"Usuario " + user + " " + acao.toLowerCase() + " com sucesso!\"}");
                } else {
                    enviarRespostaJson(exchange, 404, "{\"sucesso\":false,\"mensagem\":\"Usuario nao encontrado.\"}");
                }
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    static class AdminResetarSenhaApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String adminUser = obterUsuarioDaRequisicao(exchange);
            if (!isUsuarioAdmin(adminUser)) {
                enviarRespostaJson(exchange, 403, "{\"sucesso\":false,\"mensagem\":\"Acesso negado.\"}");
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                enviarRespostaJson(exchange, 405, "{\"sucesso\":false,\"mensagem\":\"Metodo nao permitido.\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                Map<String, String> p = parseFormBody(body);
                String user = p.get("usuario");
                String modo = p.getOrDefault("modo", "padrao");
                String novaSenha = p.getOrDefault("novaSenha", "");
                boolean forcarTroca = Boolean.parseBoolean(p.getOrDefault("forcarTroca", "true"));

                if (user == null || user.trim().isEmpty()) {
                    enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"Informe o usuario para resetar a senha.\"}");
                    return;
                }
                user = user.trim().toLowerCase();

                ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
                ValidadorCnabApp.UsuarioApp u = d.usuarios.get(user);
                if (u == null) {
                    enviarRespostaJson(exchange, 404, "{\"sucesso\":false,\"mensagem\":\"Usuario nao encontrado.\"}");
                    return;
                }

                if ("manual".equalsIgnoreCase(modo)) {
                    if (novaSenha == null || novaSenha.trim().length() < 4) {
                        enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"Informe uma nova senha com pelo menos 4 caracteres.\"}");
                        return;
                    }
                    u.senhaHash = ValidadorCnabApp.gerarHashSha256(novaSenha.trim());
                    u.forcarTrocaSenha = forcarTroca;
                    u.ativo = true;
                    ValidadorCnabApp.ControleAcessoManager.salvar(d);
                    ValidadorCnabApp.ControleAcessoManager.registrarLog(adminUser, "ADMIN_RESETOU_SENHA_MANUAL_WEB", u.username + " (forcarTroca=" + forcarTroca + ")");
                    if (!user.equalsIgnoreCase(adminUser)) {
                        String uTarget = u.username;
                        sessoesAtivas.values().removeIf(usr -> usr.equalsIgnoreCase(uTarget));
                    }
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"mensagem\":\"Senha do usuario '" + u.username + "' redefinida com sucesso!\"}");
                } else {
                    u.senhaHash = ValidadorCnabApp.gerarHashSha256(u.username);
                    u.forcarTrocaSenha = true;
                    u.ativo = true;
                    ValidadorCnabApp.ControleAcessoManager.salvar(d);
                    ValidadorCnabApp.ControleAcessoManager.registrarLog(adminUser, "ADMIN_RESETOU_SENHA_PADRAO_WEB", u.username + " -> padrao 1o acesso");
                    if (!user.equalsIgnoreCase(adminUser)) {
                        String uTarget = u.username;
                        sessoesAtivas.values().removeIf(usr -> usr.equalsIgnoreCase(uTarget));
                    }
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"mensagem\":\"Senha do usuario '" + u.username + "' resetada para o padrao! No proximo acesso ele deve digitar o proprio usuario (" + u.username + ") e cadastrar uma nova senha.\"}");
                }
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    static class StatusApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String json = "{\"status\":\"ONLINE\",\"versao\":\"" + ValidadorCnabApp.VERSAO_APP + "\",\"autor\":\"" + ValidadorCnabApp.AUTOR + "\"}";
            enviarRespostaJson(exchange, 200, json);
        }
    }

    static class ValidarCnabApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String user = obterUsuarioDaRequisicao(exchange);
            if (user == null) {
                enviarRespostaJson(exchange, 200, "{\"sucesso\":false,\"erro\":\"Sessao expirada. Efetue login novamente.\"}");
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                enviarRespostaJson(exchange, 405, "{\"erro\":\"Metodo nao permitido\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                String[] split = body.split("\r?\n");
                List<String> linhas = new ArrayList<>();
                List<byte[]> raws = new ArrayList<>();

                for (String s : split) {
                    if (s.contains("------WebKit") || s.contains("Content-Disposition") || s.contains("Content-Type")) continue;
                    if (s.length() >= 200) {
                        linhas.add(s);
                        raws.add(s.getBytes(StandardCharsets.ISO_8859_1));
                    }
                }
                if (linhas.isEmpty()) {
                    for (String s : split) {
                        if (!s.trim().isEmpty() && !s.startsWith("---")) {
                            linhas.add(s);
                            raws.add(s.getBytes(StandardCharsets.ISO_8859_1));
                        }
                    }
                }
                if (linhas.isEmpty()) {
                    enviarRespostaJson(exchange, 400, "{\"erro\":\"Arquivo vazio ou invalido\"}");
                    return;
                }

                String prim = linhas.get(0);
                String codBanco = (prim.length() >= 3) ? prim.substring(0, 3) : "001";
                ValidadorCnabApp.ConfigBanco cfg = ValidadorCnabApp.BANCOS_CNAB240.getOrDefault(codBanco, ValidadorCnabApp.BANCOS_CNAB240.get("001"));

                List<ValidadorCnabApp.Inconsistencia> incs = new ArrayList<>();
                incs.addAll(ValidadorCnabApp.processarLinhasCnab240(linhas, raws, cfg));

                List<ValidadorCnabApp.Inconsistencia> duplicidades = DetectorPagamentosDuplicados.detectarDuplicidades(linhas);
                incs.addAll(duplicidades);

                int qtdPagtos = 0;
                double valorTotalLote = 0.0;
                int qtdPix = 0;
                int qtdTed = 0;
                int qtdBoleto = 0;
                int qtdConc = 0;

                for (String l : linhas) {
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

                long erros = incs.stream().filter(i -> "ERRO".equals(i.tipo)).count();
                long alertas = incs.stream().filter(i -> "ALERTA".equals(i.tipo)).count();

                StringBuilder sb = new StringBuilder();
                sb.append("{");
                sb.append("\"bancoNome\":\"").append(escapeJson(cfg.nome)).append("\",");
                sb.append("\"bancoCodigo\":\"").append(cfg.codigo).append("\",");
                sb.append("\"totalLinhas\":").append(linhas.size()).append(",");
                sb.append("\"qtdPagtos\":").append(qtdPagtos).append(",");
                sb.append("\"valorTotalLote\":").append(String.format(Locale.US, "%.2f", valorTotalLote)).append(",");
                sb.append("\"qtdPix\":").append(qtdPix).append(",");
                sb.append("\"qtdTed\":").append(qtdTed).append(",");
                sb.append("\"qtdBoleto\":").append(qtdBoleto).append(",");
                sb.append("\"qtdConc\":").append(qtdConc).append(",");
                sb.append("\"totalErros\":").append(erros).append(",");
                sb.append("\"totalAlertas\":").append(alertas).append(",");
                sb.append("\"inconsistencias\":[");

                for (int i = 0; i < incs.size(); i++) {
                    ValidadorCnabApp.Inconsistencia in = incs.get(i);
                    if (i > 0) sb.append(",");
                    sb.append("{");
                    sb.append("\"tipo\":\"").append(in.tipo).append("\",");
                    sb.append("\"linha\":").append(in.linha).append(",");
                    sb.append("\"segmento\":\"").append(escapeJson(in.segmento)).append("\",");
                    sb.append("\"posicao\":\"").append(escapeJson(in.posicao)).append("\",");
                    sb.append("\"campo\":\"").append(escapeJson(in.campo)).append("\",");
                    sb.append("\"valorEncontrado\":\"").append(escapeJson(in.valorEncontrado)).append("\",");
                    sb.append("\"valorEsperado\":\"").append(escapeJson(in.valorEsperado)).append("\",");
                    sb.append("\"detalhe\":\"").append(escapeJson(in.detalhe)).append("\"");
                    sb.append("}");
                }
                sb.append("],");
                sb.append("\"linhasRaw\":[");
                for (int i = 0; i < Math.min(80, linhas.size()); i++) {
                    if (i > 0) sb.append(",");
                    sb.append("\"").append(escapeJson(linhas.get(i))).append("\"");
                }
                sb.append("]}");

                enviarRespostaJson(exchange, 200, sb.toString());
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"erro\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    static class ValidarContabilApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String user = obterUsuarioDaRequisicao(exchange);
            if (user == null) {
                enviarRespostaJson(exchange, 200, "{\"sucesso\":false,\"erro\":\"Sessao expirada. Efetue login novamente.\"}");
                return;
            }
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                enviarRespostaJson(exchange, 405, "{\"erro\":\"Metodo nao permitido\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                String[] split = body.split("\r?\n");
                List<String> linhas = new ArrayList<>();
                for (String s : split) {
                    if (s.contains("------WebKit") || s.contains("Content-Disposition") || s.contains("Content-Type")) continue;
                    if (!s.trim().isEmpty() && !s.startsWith("---")) linhas.add(s);
                }

                if (linhas.isEmpty()) {
                    enviarRespostaJson(exchange, 400, "{\"erro\":\"Arquivo contabil vazio\"}");
                    return;
                }

                PainelImportacaoContabil motorContabil = new PainelImportacaoContabil();
                motorContabil.carregarLinhasParaValidacao(linhas);

                List<PainelImportacaoContabil.Inconsistencia> incs = motorContabil.getListaInconsistencias();
                long somaDeb = motorContabil.getTotalDebitoCentavos();
                long somaCred = motorContabil.getTotalCreditoCentavos();

                int totalErros = (int) incs.stream().filter(in -> "ERRO".equals(in.tipo)).count();
                int totalAlertas = (int) incs.stream().filter(in -> "ALERTA".equals(in.tipo)).count();
                int validas = Math.max(0, linhas.size() - totalErros);

                StringBuilder sb = new StringBuilder();
                sb.append("{");
                sb.append("\"totalLinhas\":").append(linhas.size()).append(",");
                sb.append("\"validas\":").append(validas).append(",");
                sb.append("\"totalErros\":").append(totalErros).append(",");
                sb.append("\"totalAlertas\":").append(totalAlertas).append(",");
                sb.append("\"totalDebito\":").append(String.format(Locale.US, "%.2f", somaDeb / 100.0)).append(",");
                sb.append("\"totalCredito\":").append(String.format(Locale.US, "%.2f", somaCred / 100.0)).append(",");
                sb.append("\"balanceado\":").append(somaDeb == somaCred && somaDeb > 0).append(",");
                sb.append("\"inconsistencias\":[");

                for (int i = 0; i < incs.size(); i++) {
                    PainelImportacaoContabil.Inconsistencia in = incs.get(i);
                    if (i > 0) sb.append(",");
                    sb.append("{");
                    sb.append("\"linha\":").append(in.linha).append(",");
                    sb.append("\"posicao\":\"").append(in.getPosicaoFormatada()).append("\",");
                    sb.append("\"campo\":\"").append(escapeJson(in.campo)).append("\",");
                    sb.append("\"tipo\":\"").append(in.tipo).append("\",");
                    sb.append("\"valorEncontrado\":\"").append(escapeJson(in.valorEncontrado)).append("\",");
                    sb.append("\"valorEsperado\":\"").append(escapeJson(in.valorEsperado)).append("\",");
                    sb.append("\"detalhe\":\"").append(escapeJson(in.detalhe)).append("\"");
                    sb.append("}");
                }
                sb.append("]}");

                enviarRespostaJson(exchange, 200, sb.toString());
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"erro\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    static class RaioXApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            try {
                String query = exchange.getRequestURI().getQuery();
                String raw = "";
                if (query != null && query.contains("linha=")) {
                    raw = URLDecoder.decode(query.split("linha=")[1], "UTF-8");
                }
                if (raw.isEmpty()) {
                    enviarRespostaJson(exchange, 400, "{\"erro\":\"Parametro linha obrigatorio\"}");
                    return;
                }

                List<ModalRaioXCnab.CampoDecodificado> campos = ModalRaioXCnab.decodificarLinha(raw);
                StringBuilder sb = new StringBuilder();
                sb.append("{\"campos\":[");
                for (int i = 0; i < campos.size(); i++) {
                    ModalRaioXCnab.CampoDecodificado cd = campos.get(i);
                    if (i > 0) sb.append(",");
                    sb.append("{");
                    sb.append("\"pos\":\"").append(cd.pos).append("\",");
                    sb.append("\"nome\":\"").append(escapeJson(cd.nome)).append("\",");
                    sb.append("\"valorBruto\":\"").append(escapeJson(cd.valorBruto)).append("\",");
                    sb.append("\"valorFormatado\":\"").append(escapeJson(cd.valorFormatado)).append("\",");
                    sb.append("\"regra\":\"").append(escapeJson(cd.regra)).append("\"");
                    sb.append("}");
                }
                sb.append("]}");
                enviarRespostaJson(exchange, 200, sb.toString());
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"erro\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    
    static class UpdateCheckApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            try {
                UpdateManager.InfoVersao remota = UpdateManager.verificarVersaoDisponivel();
                boolean temNova = (remota != null && UpdateManager.isVersaoMaisRecente(ValidadorCnabApp.VERSAO_APP, remota.versao));
                StringBuilder sb = new StringBuilder();
                sb.append("{");
                sb.append("\"temNovaVersao\":").append(temNova).append(",");
                sb.append("\"versaoAtual\":\"").append(ValidadorCnabApp.VERSAO_APP).append("\",");
                if (remota != null) {
                    sb.append("\"versaoRemota\":\"").append(escapeJson(remota.versao)).append("\",");
                    sb.append("\"data\":\"").append(escapeJson(remota.data)).append("\",");
                    sb.append("\"notas\":\"").append(escapeJson(remota.notas)).append("\"");
                } else {
                    sb.append("\"versaoRemota\":null");
                }
                sb.append("}");
                enviarRespostaJson(exchange, 200, sb.toString());
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"erro\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    
    static class TrocarSenhaApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                enviarRespostaJson(exchange, 405, "{\"sucesso\":false,\"mensagem\":\"Metodo nao permitido\"}");
                return;
            }
            try {
                String body = lerStream(exchange.getRequestBody());
                Map<String, String> p = parseFormBody(body);
                String user = p.get("usuario");
                String novaSenha = p.get("novaSenha");
                String confirma = p.get("confirmaSenha");

                if (user == null || user.trim().isEmpty() || novaSenha == null || novaSenha.trim().isEmpty()) {
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":false,\"mensagem\":\"Preencha todos os campos.\"}");
                    return;
                }
                user = user.trim().toLowerCase();

                if (!novaSenha.equals(confirma)) {
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":false,\"mensagem\":\"A confirmacao de senha nao confere com a nova senha digitada.\"}");
                    return;
                }

                // Validar complexidade usando a regra oficial do Validador
                String erroPolitica = ValidadorCnabApp.validarPoliticaSenha(novaSenha, user);
                if (erroPolitica != null) {
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(erroPolitica) + "\"}");
                    return;
                }

                ValidadorCnabApp.DadosControle d = ValidadorCnabApp.ControleAcessoManager.carregar();
                ValidadorCnabApp.UsuarioApp u = d.usuarios.get(user);
                if (u == null) {
                    enviarRespostaJson(exchange, 200, "{\"sucesso\":false,\"mensagem\":\"Usuario nao encontrado.\"}");
                    return;
                }

                // Atualizar senha
                u.senhaHash = ValidadorCnabApp.gerarHashSha256(novaSenha);
                u.forcarTrocaSenha = false;
                ValidadorCnabApp.ControleAcessoManager.salvar(d);
                ValidadorCnabApp.ControleAcessoManager.registrarLog(user, "SENHA_ALTERADA_WEB", "Senha pessoal alterada com sucesso.");

                // Gerar sessao ativa imediata
                String token = UUID.randomUUID().toString();
                sessoesAtivas.put(token, u.username);
                exchange.getResponseHeaders().add("Set-Cookie", "SESSION_TOKEN=" + token + "; Path=/; HttpOnly");

                enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"mensagem\":\"Senha cadastrada com sucesso! Bem-vindo ao Validador ERP.\"}");
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    static class ExecutarUpdateApiHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            try {
                UpdateManager.InfoVersao remota = UpdateManager.verificarVersaoDisponivel();
                if (remota != null && remota.arquivoJarOrigem != null && remota.arquivoJarOrigem.exists()) {
                    File jarAtual = UpdateManager.getJarEmExecucao(ValidadorWebServer.class);
                    if (jarAtual != null && jarAtual.exists()) {
                        // Disparar o script desacoplado de atualizacao do UpdateManager
                        new Thread(() -> {
                            try {
                                Thread.sleep(1000);
                                UpdateManager.executarAtualizacaoComProgresso(null, jarAtual, remota.arquivoJarOrigem, remota.versao);
                            } catch (Exception ignored) {}
                        }).start();
                        enviarRespostaJson(exchange, 200, "{\"sucesso\":true,\"mensagem\":\"Atualizacao iniciada! O validador sera reiniciado na versao " + remota.versao + ".\"}");
                        return;
                    }
                }
                enviarRespostaJson(exchange, 400, "{\"sucesso\":false,\"mensagem\":\"Arquivo de atualizacao nao localizado na rede.\"}");
            } catch (Exception ex) {
                enviarRespostaJson(exchange, 500, "{\"sucesso\":false,\"mensagem\":\"" + escapeJson(ex.getMessage()) + "\"}");
            }
        }
    }

    static class RotaPrincipalHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            byte[] bytes = lerHtmlPortal();
            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=UTF-8");
            exchange.getResponseHeaders().set("Cache-Control", "no-store, no-cache, must-revalidate");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
        }
    }

    private static byte[] lerHtmlPortal() {
        // 1. Tenta carregar embutido diretamente de dentro do JAR (Classpath)
        try {
            InputStream is = ValidadorWebServer.class.getResourceAsStream("/portal_index.html");
            if (is != null) {
                byte[] b = lerBytes(is);
                if (b != null && b.length > 500) return b;
            }
        } catch (Exception ignored) {}

        // 2. Tenta carregar relativo a pasta onde o JAR / programa esta sendo executado
        try {
            File jarDir = new File(ValidadorWebServer.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParentFile();
            if (jarDir != null) {
                File fLocal = new File(jarDir, "portal_index.html");
                if (fLocal.exists() && fLocal.length() > 500) {
                    return lerBytes(new FileInputStream(fLocal));
                }
            }
        } catch (Exception ignored) {}

        // 3. Tenta caminhos do diretorio de trabalho atual
        String[] candidatos = {
            "portal_index.html",
            "./portal_index.html"
        };
        for (String c : candidatos) {
            try {
                File fc = new File(c);
                if (fc.exists() && fc.length() > 500) {
                    return lerBytes(new FileInputStream(fc));
                }
            } catch (Exception ignored) {}
        }

        return "<h1>Validador ERP SOUL MV</h1><p>Erro ao carregar o portal_index.html. Certifique-se de que o arquivo esta junto ao executavel.</p>".getBytes(StandardCharsets.UTF_8);
    }

    private static String lerArquivoSqlFlex(File f) {
        try {
            byte[] raw = lerBytes(new FileInputStream(f));
            String utf8 = new String(raw, StandardCharsets.UTF_8);
            if (utf8.contains("\uFFFD")) {
                return new String(raw, "ISO-8859-1");
            }
            return utf8;
        } catch (Exception e) {
            return "";
        }
    }

    private static byte[] lerBytes(InputStream is) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int r;
        while ((r = is.read(b)) != -1) baos.write(b, 0, r);
        return baos.toByteArray();
    }

    private static String lerArquivoTexto(File f) {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String l;
            while ((l = br.readLine()) != null) sb.append(l).append("\n");
        } catch (Exception ignored) {}
        return sb.toString();
    }

    private static Map<String, String> parseFormBody(String body) {
        Map<String, String> map = new HashMap<>();
        if (body == null || body.isEmpty()) return map;
        String[] pairs = body.split("&");
        for (String p : pairs) {
            String[] kv = p.split("=");
            if (kv.length == 2) {
                try {
                    map.put(URLDecoder.decode(kv[0], "UTF-8"), URLDecoder.decode(kv[1], "UTF-8"));
                } catch (Exception ignored) {}
            }
        }
        return map;
    }

    private static String getSub(String s, int de, int ate) {
        if (s == null) return "";
        int start = Math.max(0, de - 1);
        int end = Math.min(s.length(), ate);
        if (start >= end) return "";
        return s.substring(start, end);
    }

    private static String lerStream(InputStream is) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int r;
        while ((r = is.read(buf)) != -1) {
            baos.write(buf, 0, r);
        }
        return new String(baos.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static void enviarRespostaJson(HttpExchange exchange, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store, no-cache, must-revalidate");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (c == '"') sb.append("\\\"");
            else if (c == '\\') sb.append("\\\\");
            else if (c == '\b') sb.append("\\b");
            else if (c == '\f') sb.append("\\f");
            else if (c == '\n') sb.append("\\n");
            else if (c == '\r') sb.append("\\r");
            else if (c == '\t') sb.append("\\t");
            else if (c < ' ') {
                String t = "000" + Integer.toHexString(c);
                sb.append("\\u").append(t.substring(t.length() - 4));
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    public static void main(String[] args) {
        int p = 8080;
        if (args.length > 0) {
            try { p = Integer.parseInt(args[0]); } catch (Exception ignored) {}
        }
        boolean ok = iniciar(p);
        if (ok) {
            System.out.println("Portal Web ativo em: " + getUrlLocal());
            System.out.println("Acesso pela rede interna: " + getUrlRede());
            System.out.println("Pressione Ctrl+C para encerrar.");
            try {
                Thread.currentThread().join();
            } catch (Exception ignored) {}
        }
    }
}
