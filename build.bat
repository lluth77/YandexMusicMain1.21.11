@echo off
chcp 65001 >nul
cd /d "%~dp0"
echo === Java ===
java -version
echo.
echo === Сборка (первый раз долго, нужен интернет/VPN) ===
call gradlew.bat build
echo.
if exist build\libs (
  echo === ГОТОВО. Мод лежит здесь: %CD%\build\libs ===
  dir /b build\libs
) else (
  echo === Сборка не удалась. Скопируй текст выше и отправь мне ===
)
echo.
pause
