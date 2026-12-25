@echo off
setlocal EnableExtensions DisableDelayedExpansion
title JanNetra - Local server
pushd "%~dp0server" || goto missing
echo Starting JanNetra...
call :check_node
if not errorlevel 1 goto start
where winget.exe >nul 2>&1 || goto need_node
echo Node.js 22 or newer is required. Installing Node.js LTS with Windows Package Manager...
winget.exe install --id OpenJS.NodeJS.LTS --exact --source winget
set "PATH=%ProgramFiles%\nodejs;%PATH%"
call :check_node
if errorlevel 1 goto need_node

:start
node launch.mjs
if errorlevel 1 goto failed
popd
exit /b 0

:check_node
where npm.cmd >nul 2>&1 || exit /b 1
node -e "process.exit(Number(process.versions.node.split('.')[0]) >= 22 ? 0 : 1)" >nul 2>&1
exit /b %errorlevel%

:need_node
echo Install Node.js LTS from https://nodejs.org/ with npm, then reopen this launcher.
:failed
popd
pause
exit /b 1

:missing
echo Keep Start-JanNetra.bat in the project folder next to the server folder.
pause
exit /b 1
