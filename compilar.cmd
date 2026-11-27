@echo off
rem Compila o PT Controle (ptctl.jar). Precisa do JDK 8 ou mais novo no PATH.
rem Antes, copie para a pasta lib:
rem   pt-cep-java-framework-9.0.0.0.jar  (de "C:\Program Files\Cisco Packet Tracer 9.0.1\help\default\ipc")
rem   commons-logging-1.1.1.jar, commons-lang-2.5.jar, commons-codec-1.6.jar, commons-collections-3.2.jar (Maven Central)
setlocal
cd /d "%~dp0"
set CP=lib\pt-cep-java-framework-9.0.0.0.jar;lib\commons-logging-1.1.1.jar;lib\commons-lang-2.5.jar;lib\commons-codec-1.6.jar;lib\commons-collections-3.2.jar
for %%f in (%CP:;= %) do if not exist %%f (echo Falta %%f & exit /b 1)
if exist build rmdir /s /q build
mkdir build
javac --release 8 -encoding UTF-8 -nowarn -cp "%CP%" -d build src\PtCtl.java || exit /b 1
jar cfm ptctl.jar manifest.txt -C build . || exit /b 1
echo ptctl.jar gerado.
