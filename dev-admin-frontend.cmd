@echo off
setlocal
cd /d "%~dp0admin-frontend"
call npm.cmd run dev
