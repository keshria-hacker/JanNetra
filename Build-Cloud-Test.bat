@echo off
setlocal EnableExtensions DisableDelayedExpansion
title JanNetra - Build cloud test APK
pushd "%~dp0android" || exit /b 1
if not defined JAVA_HOME if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
if not defined ANDROID_HOME if exist "%LOCALAPPDATA%\Android\Sdk" set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"
echo Enter the public HTTPS address from your own Render dashboard.
echo Do not enter passwords or admin keys.
set "JANNETRA_TEST_URL="
set /p "JANNETRA_TEST_URL=Server URL: "
powershell.exe -NoProfile -NonInteractive -Command "$ErrorActionPreference='Stop'; $url=$env:JANNETRA_TEST_URL; if ($url -cnotmatch '^https://[a-z0-9][a-z0-9-]*[.]onrender[.]com/?$') {throw 'Expected https://your-service.onrender.com'}; $r=Invoke-RestMethod -Uri ($url.TrimEnd('/')+'/health') -TimeoutSec 120 -MaximumRedirection 0; if ($r.service -ne 'jannetra-test' -or $r.ok -ne $true) {throw 'JanNetra test server is not ready.'}"
if errorlevel 1 goto failed
call gradlew.bat :app:assembleDebug
if errorlevel 1 goto failed
copy /y "app\build\outputs\apk\debug\app-debug.apk" "..\JanNetra-Cloud-Test.apk" >nul
if errorlevel 1 goto failed
echo Ready. Share JanNetra-Cloud-Test.apk with testers for fictional data only.
popd
pause
exit /b 0
:failed
echo Build failed. Check your service URL and Android Studio SDK installation.
popd
pause
exit /b 1
