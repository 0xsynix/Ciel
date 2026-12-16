@echo off
rem Builds the Ciel desktop app for Windows: an NSIS installer in apps\web\desktop\release.
rem Needs Node 22+ and pnpm (run "corepack enable" once to get the pinned pnpm).
rem Optional: set VITE_PARTY_SERVER_URL=https://your-server first, for Listen Together and accounts.
setlocal
rem Waits for a key at the end so a double-clicked window stays readable; pass /nopause to skip.
set "PAUSE_AT_END=1"
if /i "%~1"=="/nopause" set "PAUSE_AT_END="
cd /d "%~dp0..\apps\web" || goto :fail

rem Explorer keeps the PATH it started with, so a Node or pnpm installed since then is
rem missing from a double-clicked window: add their standard folders when needed.
where node >nul 2>nul || if exist "%ProgramFiles%\nodejs\node.exe" set "PATH=%ProgramFiles%\nodejs;%PATH%"
where pnpm >nul 2>nul || if exist "%APPDATA%\npm\pnpm.cmd" set "PATH=%APPDATA%\npm;%PATH%"

where node >nul 2>nul || (
  echo Node not found. Install Node 22+ from https://nodejs.org, then run this again.
  goto :fail
)
where pnpm >nul 2>nul || (
  echo pnpm not found. In a new terminal run: corepack enable  ^(or: npm install -g pnpm^)
  goto :fail
)

rem electron-builder cannot replace the last build while it is running; appending nothing fails only then.
set "LAST_BUILD=%CD%\desktop\release\win-unpacked\Ciel.exe"
if exist "%LAST_BUILD%" (
  2>nul (>>"%LAST_BUILD%" call ) || (
    echo The Ciel from the last build is still running. Close it, then run this again.
    goto :fail
  )
)

echo Installing dependencies...
call pnpm install --frozen-lockfile || goto :fail

echo Building the Windows installer...
cd desktop
call node scripts/icon.mjs || goto :fail
call node scripts/build.mjs --with-app || goto :fail
call pnpm exec electron-builder --win --publish never || goto :fail

echo.
echo Done. The installer is in "%CD%\release".
if defined PAUSE_AT_END pause
exit /b 0

:fail
echo.
echo Build failed (see the messages above).
if defined PAUSE_AT_END pause
exit /b 1
