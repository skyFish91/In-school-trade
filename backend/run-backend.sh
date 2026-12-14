#!/usr/bin/env bash
# run-backend.sh — 启动后端（不打包，改了代码重新 compile 即可）
set -e
cd "$(dirname "$0")"

TC="$(cd ../_toolchain && pwd -W)"

# 1) 编译
"$TC/mvn.sh" -o -q compile

# 2) 生成运行时 classpath（只做一次，缺了再生成）
if [ ! -f target/cp.txt ]; then
  "$TC/mvn.sh" -o -q dependency:build-classpath -Dmdep.outputFile=target/cp.txt -DincludeScope=runtime
fi

CP="target/classes;$(tr '\\' '/' < target/cp.txt)"
exec java -Dfile.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -Dsun.stderr.encoding=UTF-8 \
  -cp "$CP" com.campus.trade.CampusTradeApplication
