@echo off
title Validador ERP SOUL MV - Portal Web v3.2.0
cd /d "%~dp0"

echo ===================================================================
echo   VALIDADOR ERP SOUL MV - PORTAL WEB (CNAB E CONTABIL v3.2.0)
echo ===================================================================

:: Liberar porta 8080 caso ja exista instancia anterior
powershell -NoProfile -Command "$c = Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue; if ($c) { Stop-Process -Id $c.OwningProcess -Force }" >nul 2>&1

start "" javaw -jar "%~dp0Validador_ERP_SOUL_MV.jar" --server
timeout /t 2 /nobreak >nul 2>&1

echo   Servidor local ativo em: http://localhost:8080
start "" "http://localhost:8080"

if exist "%~dp0bin\cloudflared.exe" (
    echo.
    echo   Iniciando Tunel Permanente Cloudflare HTTPS...
    "%~dp0bin\cloudflared.exe" tunnel --url http://localhost:8080
) else (
    pause
)
