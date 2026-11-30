@echo off
rem Auteur : haroun moussa / QAgent
rem Double-cliquer pour lancer la demonstration : demarre QAgent, analyse panier-demo, ouvre les bugs trouves.
cd /d "%~dp0"
powershell -NoProfile -ExecutionPolicy Bypass -File "demo\lancer-demo.ps1" %*
pause
