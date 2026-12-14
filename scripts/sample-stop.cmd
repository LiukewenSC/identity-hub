@echo off
chcp 65001 >nul 2>&1
setlocal

if not defined GIT_BASH set "GIT_BASH=C:\Java\Git\bin\bash.exe"
if not exist "%GIT_BASH%" set "GIT_BASH=C:\Program Files\Git\bin\bash.exe"
if not exist "%GIT_BASH%" set "GIT_BASH=C:\Program Files (x86)\Git\bin\bash.exe"
if not exist "%GIT_BASH%" (
    for /f "delims=" %%G in ('where git 2^>nul') do (
        for %%B in ("%%~dpG..\bin\bash.exe") do if exist "%%~fB" set "GIT_BASH=%%~fB"
    )
)
if not exist "%GIT_BASH%" (
    echo [ERROR] Git Bash not found. Set GIT_BASH to bash.exe.
    exit /b 1
)

pushd "%~dp0"
"%GIT_BASH%" "sample-stop.sh" %*
set "CODE=%ERRORLEVEL%"
popd
exit /b %CODE%
