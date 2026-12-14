@echo off
chcp 65001 >nul
title 商品配图入库
cd /d "%~dp0"

echo ==========================================
echo   商品配图入库
echo ==========================================
echo.
echo  将更新：
echo    - 28 件商品封面
echo    - 5 个用户头像
echo    - 实名认证证件照
echo    - 自提点投放现场照
echo.
echo  下面会提示输入 MySQL root 密码（仅本次使用，不保存）
echo.

set "MYSQL=D:\MySQL_New_Install\MySQL Server 8.0\bin\mysql.exe"
if not exist "%MYSQL%" set "MYSQL=mysql"

"%MYSQL%" -uroot -p campus_transactions < db\07-item-covers.sql

if errorlevel 1 (
    echo.
    echo  [失败] 请检查密码是否正确、MySQL 服务是否已启动
) else (
    echo.
    echo  [完成] 浏览器按 Ctrl+F5 强制刷新即可看到新图
)

echo.
pause
