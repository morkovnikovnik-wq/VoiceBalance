@echo off
setlocal EnableExtensions
set "ROOT=%~dp0"
set "GRADLE_HOME=%ROOT%tools\gradle-9.8.0"

echo ================================================
echo VoiceBalance 0.2.5 - build and package check
echo Minecraft target: 26.4 / Fabric / Java 25 / Simple Voice Chat API 2.6.27
echo Controls: rebindable keyboard modifier + wheel (default Left Alt)
echo HUD: current personal volume percentage above the player
echo Auto leveling: per-player digital audio level in dBFS
echo ================================================

REM Find JDK without parenthesized IF blocks.
if defined JAVA_HOME goto check_java_home
if exist "%USERPROFILE%\Desktop\jdk-25.0.5.1+2\bin\javac.exe" goto use_desktop_jdk
goto check_path

:check_java_home
if not exist "%JAVA_HOME%\bin\javac.exe" goto check_desktop
goto jdk_found

:check_desktop
if exist "%USERPROFILE%\Desktop\jdk-25.0.5.1+2\bin\javac.exe" goto use_desktop_jdk
goto check_path

:use_desktop_jdk
set "JAVA_HOME=%USERPROFILE%\Desktop\jdk-25.0.5.1+2"
goto jdk_found

:check_path
where javac.exe >nul 2>nul
if errorlevel 1 goto no_jdk
echo [1/4] javac found in PATH:
javac -version
if errorlevel 1 goto fail
goto java_ready

:jdk_found
set "PATH=%JAVA_HOME%\bin;%PATH%"
echo [1/4] JDK found at: %JAVA_HOME%
java -version
javac -version
if errorlevel 1 goto fail
goto java_ready

:no_jdk
echo [FAIL] JDK 25 compiler was not found.
echo Checked JAVA_HOME, the Desktop JDK folder, and PATH.
echo JDK is required before the build can continue.
pause
exit /b 1

:java_ready
if exist "%GRADLE_HOME%\bin\gradle.bat" goto gradle_ready
if not exist "%ROOT%tools" mkdir "%ROOT%tools"
echo [2/4] Downloading Gradle 9.8.0. First run only, about 145 MB.
curl.exe -L --fail --retry 3 --retry-delay 2 --output "%ROOT%tools\gradle-9.8.0-bin.zip" "https://services.gradle.org/distributions/gradle-9.8.0-bin.zip"
if errorlevel 1 goto fail
powershell -NoProfile -ExecutionPolicy Bypass -Command "Expand-Archive -Force '%ROOT%tools\gradle-9.8.0-bin.zip' '%ROOT%tools'"
if errorlevel 1 goto fail
goto build_mod

:gradle_ready
echo [2/4] Gradle 9.8.0 is available.

:build_mod
cd /d "%ROOT%"
echo [3/4] Compiling and building the mod...
call "%GRADLE_HOME%\bin\gradle.bat" --no-daemon clean build
if errorlevel 1 goto fail

set "JAR="
for /f "usebackq delims=" %%F in (`powershell -NoProfile -Command "Get-ChildItem -LiteralPath '%ROOT%build\libs' -Filter '*.jar' -File | Where-Object { $_.Name -notlike '*-sources.jar' } | Select-Object -First 1 -ExpandProperty FullName"`) do set "JAR=%%F"
if not defined JAR goto no_jar

echo [4/4] Checking JAR structure and crash signature...
powershell -NoProfile -ExecutionPolicy Bypass -File "%ROOT%CHECK-JAR.ps1" "%JAR%"
if errorlevel 1 goto fail

if not exist "%ROOT%release" mkdir "%ROOT%release"
copy /Y "%JAR%" "%ROOT%release\VoiceBalance-0.2.5+mc26.4.jar" >nul
if errorlevel 1 goto fail

echo.
echo [PASS] Build and static checks completed.
echo IMPORTANT: install ONLY release\VoiceBalance-0.2.5+mc26.4.jar
 echo This does not prove in-game behavior; a short Minecraft test is still needed.
explorer "%ROOT%release"
pause
exit /b 0

:no_jar
echo [FAIL] Gradle finished but no JAR was found in build\libs.
goto fail

:fail
echo.
echo [FAIL] Check did not pass. Send the full text from this window.
pause
exit /b 1
