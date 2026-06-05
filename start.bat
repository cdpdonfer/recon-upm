@echo off
chcp 65001 >nul
echo ============================================
echo  Visor de Precedentes - Recon Fer
echo ============================================
echo.

python --version >nul 2>&1
if errorlevel 1 (
    echo Python no encontrado.
    echo Abre visor_precedentes.html en Chrome y usa "Seleccionar fichero".
    pause
    start visor_precedentes.html
    exit /b
)

echo Iniciando servidor local en puerto 8080...
echo.

for /f "tokens=2 delims=:" %%a in ('ipconfig ^| findstr /i "IPv4"') do (
    set IP=%%a
    goto :found
)
:found
set IP=%IP: =%

echo  Acceso local:  http://localhost:8080/visor_precedentes.html
echo  Acceso movil:  http://%IP%:8080/visor_precedentes.html
echo.
echo  Pulsa Ctrl+C para detener el servidor.
echo.

start "" http://localhost:8080/visor_precedentes.html
python -m http.server 8080
