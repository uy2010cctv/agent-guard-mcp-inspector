@echo off
cd /d "%~dp0"
where gradle >nul 2>nul
if errorlevel 1 (
  echo Install JDK 21 and Gradle 8.10.2, or use GitHub Actions. 1>&2
  exit /b 1
)
call gradle %*
