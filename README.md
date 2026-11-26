# Validador ERP SOUL MV — Layout CNAB & Contábil (v3.2.0 Web)

Portal Web corporativo desenvolvido para validação homologada de arquivos de remessa bancária **CNAB 240 / CNAB 400** e **Importação Contábil & Folha (136 posições)** no padrão **SOUL MV**.

Idealizado por: **Erick Farias | SOUL MV**

---

## Principais Funcionalidades

- **Validação CNAB Multi-Bancos (CNAB 240 / 400)**:
  - Suporte aos layouts Banco do Brasil (`001`), Santander (`033`), Banrisul (`041`), Caixa (`104`), Bradesco (`237`), Itaú Sispag (`341`), Safra (`422`), Sicredi (`748`) e Sicoob (`756`).
  - Resumo executivo instantâneo do lote (Quantidade de pagamentos, Valor Total R$, PIX, TED e Boletos).
  - Prevenção automática de pagamentos duplicados no mesmo lote.
- **Raio-X do CNAB**:
  - Decodificador visual linha a linha das 240 posições para conferência rápida sem abrir manuais extensos.
- **Gerador de Script SQL Layout (`DBAMV`) & Manuais Oficiais em PDF**:
  - Download integrado dos manuais técnicos FEBRABAN/Bancos e geração de carga SQL para `REG_LAYOUT_ARQUIVO`.
- **Validação de Importação Contábil & Folha**:
  - Conferência posicional (136 colunas) e batimento automático de partidas Débito x Crédito.
- **Controle de Acesso Criptografado (AES + SHA-256) & Painel Administrativo**:
  - Autenticação individual, solicitação de acesso integrada, fila de sugestões de melhorias e auditoria completa para perfil Administrador.

---

## Deploy em Nuvem (Render via Docker)

Este repositório já inclui `Dockerfile` multi-stage e `render.yaml` prontos para publicação imediata no **Render**:

1. Acesse [dashboard.render.com](https://dashboard.render.com) ➜ **New +** ➜ **Web Service** (ou **Blueprint**).
2. Conecte o repositório `erickfarias123/validador-layout-cnab`.
3. O Render detectará automaticamente o runtime **Docker** e o endpoint de healthcheck `/api/health`.
4. Clique em **Create Web Service** para gerar sua URL pública `https://validador-layout-cnab.onrender.com`.

---

## Execução Local (Windows / Linux)

```bash
java -jar Validador_ERP_SOUL_MV.jar
```
Ou no Windows com túnel público HTTPS integrado:
```bat
start_web.bat
```
Acesse no navegador: `http://localhost:8080`
