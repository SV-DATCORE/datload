@echo off
setlocal EnableExtensions DisableDelayedExpansion

rem The app gives both folders in DATLOAD_UPDATE_FOLDER and DATLOAD_INSTALLATION_FOLDER, and what it does afterwards
rem in DATLOAD_AFTER_UPDATE: window, background or closed.
rem They are not arguments, and they are never given to "call": a path can contain spaces, accents, percent signs,
rem ampersands or parentheses, and cmd would cut it or change it.

set "APP_NAME=Datload"
set "NATIVE_MESSAGING_HOST_NAME=DatloadNativeMessagingHost"
set "CLI_NAME=DatloadCli"
rem all that belongs to the app in the installation folder, the rest can belong to the user
set APP_FILES="app" "runtime" "%APP_NAME%.exe" "%APP_NAME%.ico" "%NATIVE_MESSAGING_HOST_NAME%.exe" "%CLI_NAME%.exe"
rem the old version waits here until the new one is copied
set "OLD_VERSION=.datload-old"

if not defined DATLOAD_UPDATE_FOLDER goto missingFolder
if not defined DATLOAD_INSTALLATION_FOLDER goto missingFolder
rem nothing is stopped or moved when there is nothing to install
if not exist "%DATLOAD_UPDATE_FOLDER%\%APP_NAME%.exe" goto missingUpdate

call :stopProcess "%NATIVE_MESSAGING_HOST_NAME%.exe" || goto stillRunning
call :stopProcess "%CLI_NAME%.exe" || goto stillRunning
call :stopProcess "%APP_NAME%.exe" || goto stillRunning

if exist "%DATLOAD_INSTALLATION_FOLDER%\%OLD_VERSION%\" rmdir /S /Q "%DATLOAD_INSTALLATION_FOLDER%\%OLD_VERSION%"
mkdir "%DATLOAD_INSTALLATION_FOLDER%\%OLD_VERSION%" || goto updateFailed
for %%f in (%APP_FILES%) do call :keepOld "%%~f" || goto updateFailed

echo copying "%DATLOAD_UPDATE_FOLDER%" to "%DATLOAD_INSTALLATION_FOLDER%"
xcopy "%DATLOAD_UPDATE_FOLDER%" "%DATLOAD_INSTALLATION_FOLDER%" /E /I /Y /Q <nul || goto updateFailed

echo removing the old version and "%DATLOAD_UPDATE_FOLDER%"
rmdir /S /Q "%DATLOAD_INSTALLATION_FOLDER%\%OLD_VERSION%"
rmdir /S /Q "%DATLOAD_UPDATE_FOLDER%"

call :startApp || goto notStarted
exit /b 0

:missingFolder
echo the folders of the update are not defined
exit /b 2

:missingUpdate
echo the update does not contain %APP_NAME%.exe
exit /b 3

:stillRunning
echo the app can't be stopped, it is not updated
exit /b 4

:updateFailed
echo the update can't be installed, it is still in "%DATLOAD_UPDATE_FOLDER%"
echo the old version is put back
for %%f in (%APP_FILES%) do call :restoreOld "%%~f"
rem it is only removed when it is empty
rmdir "%DATLOAD_INSTALLATION_FOLDER%\%OLD_VERSION%"
call :startApp
exit /b 5

:notStarted
echo the new version is installed but it can't be started
exit /b 6

:startApp
if "%DATLOAD_AFTER_UPDATE%"=="closed" exit /b 0
set "APP_OPTION="
if "%DATLOAD_AFTER_UPDATE%"=="background" set "APP_OPTION=--background"
echo starting "%DATLOAD_INSTALLATION_FOLDER%\%APP_NAME%.exe" %APP_OPTION%
start "" /D "%DATLOAD_INSTALLATION_FOLDER%" "%DATLOAD_INSTALLATION_FOLDER%\%APP_NAME%.exe" %APP_OPTION% || exit /b 1
exit /b 0

:stopProcess
echo stopping %~1
taskkill /IM "%~1" /F
for /L %%i in (1,1,30) do (
    rem the default format of tasklist cuts the long names
    tasklist /FI "IMAGENAME eq %~1" /FO CSV /NH | find /I "%~1" >nul 2>&1 || exit /b 0
    ping 127.0.0.1 -n 2 >nul 2>&1
)
exit /b 1

:keepOld
if not exist "%DATLOAD_INSTALLATION_FOLDER%\%~1" exit /b 0
rem Windows can hold the files for a moment after the end of the app
for /L %%i in (1,1,10) do (
    move "%DATLOAD_INSTALLATION_FOLDER%\%~1" "%DATLOAD_INSTALLATION_FOLDER%\%OLD_VERSION%\%~1" >nul && exit /b 0
    ping 127.0.0.1 -n 2 >nul 2>&1
)
exit /b 1

:restoreOld
if not exist "%DATLOAD_INSTALLATION_FOLDER%\%OLD_VERSION%\%~1" exit /b 0
if exist "%DATLOAD_INSTALLATION_FOLDER%\%~1\" rmdir /S /Q "%DATLOAD_INSTALLATION_FOLDER%\%~1"
if exist "%DATLOAD_INSTALLATION_FOLDER%\%~1" del /F /Q "%DATLOAD_INSTALLATION_FOLDER%\%~1"
move "%DATLOAD_INSTALLATION_FOLDER%\%OLD_VERSION%\%~1" "%DATLOAD_INSTALLATION_FOLDER%\%~1" >nul
exit /b 0
