@echo off
setlocal
set GRADLE_VERSION=9.8.2
set GRADLE_SHA256=21bd5da2de49b642904077f38c0efdc7778e92b3ed0889392dca61b97e389607
if "%GRADLE_USER_HOME%"=="" set GRADLE_USER_HOME=%USERPROFILE%\.gradle
set GRADLE_DIR=%GRADLE_USER_HOME%\wrapper\dists\nexa-gradle-%GRADLE_VERSION%
set GRADLE_EXE=%GRADLE_DIR%\gradle-%GRADLE_VERSION%\bin\gradle.bat
if not exist "%GRADLE_EXE%" (
  if not exist "%GRADLE_DIR%" mkdir "%GRADLE_DIR%"
  powershell -NoProfile -ExecutionPolicy Bypass -Command "$ErrorActionPreference='Stop'; $archive='%GRADLE_DIR%\gradle-%GRADLE_VERSION%-bin.zip'; Invoke-WebRequest 'https://services.gradle.org/distributions/gradle-%GRADLE_VERSION%-bin.zip' -OutFile $archive; $actual=(Get-FileHash -Algorithm SHA256 $archive).Hash.ToLowerInvariant(); if ($actual -ne '%GRADLE_SHA256%') { throw 'Gradle SHA-256 checksum mismatch' }; Expand-Archive -Force $archive '%GRADLE_DIR%'"
  if errorlevel 1 exit /b 1
)
call "%GRADLE_EXE%" %*
endlocal
