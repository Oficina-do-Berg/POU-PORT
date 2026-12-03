@echo off
setlocal
title Pou PC - Build Windows (Ported by Berg)

echo ============================================================
echo   Pou PC - Compilacao Portatil Windows (Ported by Berg)
echo ============================================================
echo.

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0pou-pc\build-windows.ps1" -OutputDir "%~dp0."
if errorlevel 1 (
    echo.
    echo [ERRO] A compilacao falhou. Verifique a mensagem acima.
    if /I not "%~1"=="--nopause" pause
    exit /b 1
)

echo.
echo Pronto! Voce ja pode abrir "%~dp0PouPC\PouPC.exe".
echo.
if /I not "%~1"=="--nopause" pause
exit /b 0