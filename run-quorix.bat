@echo off
setlocal
if exist "%USERPROFILE%\.tools\jdk-21.0.13.1+2\bin\java.exe" (
    set "JAVA_HOME=%USERPROFILE%\.tools\jdk-21.0.13.1+2"
    set "PATH=%JAVA_HOME%\bin;%USERPROFILE%\.tools\apache-maven-3.9.9\bin;%PATH%"
)
cd /d "%~dp0"
if exist "target\quorix-2.5.2.jar" (
    java -jar "target\quorix-2.5.2.jar"
) else (
    mvn javafx:run
)
