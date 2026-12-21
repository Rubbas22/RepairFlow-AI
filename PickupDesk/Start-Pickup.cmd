@echo off
setlocal
cd /d "%~dp0"
set "PY=%LocalAppData%\Programs\Python\Python312\python.exe"
if exist "%PY%" (
  "%PY%" -B desk.py
) else (
  py -3.12 -B desk.py
)
if errorlevel 1 pause
