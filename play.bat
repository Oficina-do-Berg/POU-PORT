@echo off
setlocal
title Pou PC ? Ported by Berg

if not exist "%~dp0PouPC\PouPC.exe" (
    echo [INFO] Primeira execucao detectada. Compilando PouPC.exe portatil...
    call "%~dp0build.bat" --nopause
    if errorlevel 1 exit /b 1
)

start "" "%~dp0PouPC\PouPC.exe" %*
exit /b 0