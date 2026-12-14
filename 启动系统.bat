@echo off
chcp 65001 >nul
title 校园闲置交易平台 - 启动器
cd /d "%~dp0"

echo ==========================================
echo   校园闲置交易平台  一键启动
echo ==========================================
echo.

if not exist "backend\target\campus-trade-backend-1.0.0.jar" (
    echo [1/2] 未找到 jar，正在打包后端，请稍候...
    pushd backend
    call ..\_toolchain\mvn.sh -B -q package -Dmaven.test.skip=true
    if errorlevel 1 (
        echo 打包失败，请检查是否已安装 JDK 17
        pause
        exit /b 1
    )
    popd
) else (
    echo [1/2] 后端 jar 已就绪
)

if not exist "frontend\node_modules" (
    echo 正在安装前端依赖，请稍候...
    pushd frontend
    call npm install --registry=https://registry.npmmirror.com
    popd
)

echo [2/2] 启动服务...
start "校园闲置-后端 :8080" cmd /c "cd /d %~dp0backend && java -Xms64m -Xmx320m -XX:+UseSerialGC -XX:MaxMetaspaceSize=256m -XX:ReservedCodeCacheSize=64m -Dfile.encoding=UTF-8 -jar target\campus-trade-backend-1.0.0.jar --server.port=8080"
timeout /t 12 /nobreak >nul
start "校园闲置-前端 :5173" cmd /c "cd /d %~dp0frontend && npm run dev"
timeout /t 5 /nobreak >nul
start "" http://localhost:5173

echo.
echo 已启动：
echo   前端  http://localhost:5173
echo   后端  http://localhost:8080/api
echo.
echo 测试账号（密码均为 123456）：
echo   买家    20210003
echo   卖家    20210001
echo   管理员  admin
echo.
pause
