@echo off
echo ========================================
echo   Convershop-AI Frontend Dev Server
echo ========================================
echo.
cd /d "%~dp0"
echo [1/2] Checking dependencies...
if not exist "node_modules\" (
    echo Installing dependencies...
    call npm install
)
echo.
echo [2/2] Starting Vite dev server...
echo.
call npx vite --host 0.0.0.0 --port 3000
pause
