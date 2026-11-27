@echo off
rem Gera o PTControle.pta a partir do PTControle.xml com o meta.exe do Packet Tracer.
rem Antes, troque TROQUE-POR-UMA-CHAVE no PTControle.xml e no config.properties pela mesma chave.
setlocal
cd /d "%~dp0"
findstr /c:"TROQUE-POR-UMA-CHAVE" PTControle.xml >nul && (echo Troque a chave no PTControle.xml antes. & exit /b 1)
set META="C:\Program Files\Cisco Packet Tracer 9.0.1\bin\meta.exe"
%META% PTControle.pta PTControle.xml -i ptcontrole.cmd || exit /b 1
echo PTControle.pta gerado. Cadastre em Extensions ^> IPC ^> Configure Apps ^> Add.
