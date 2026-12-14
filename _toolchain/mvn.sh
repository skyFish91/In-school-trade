#!/usr/bin/env bash
# mvn.sh — git-bash 下调用 Maven 的包装脚本
# 解决中文路径 + MSYS 路径转换导致的 ClassNotFoundException
# 内存吃紧的机器可用 MVN_JAVA_OPTS 传 JVM 参数，例如：
#   MVN_JAVA_OPTS="-Xms64m -Xmx480m -XX:+UseSerialGC" ./_toolchain/mvn.sh -B compile
set -e
TC="$(cd "$(dirname "$0")" && pwd -W)"
MVN_HOME="$TC/apache-maven-3.9.9"
MAVEN_HOME="$MVN_HOME"
exec java ${MVN_JAVA_OPTS:-} \
  -Dclassworlds.conf="$MVN_HOME/bin/m2.conf" \
  -Dmaven.home="$MVN_HOME" \
  -Dmaven.multiModuleProjectDirectory="$(pwd -W)" \
  -Dmaven.repo.local="$TC/m2repo" \
  -classpath "$MVN_HOME/boot/plexus-classworlds-2.8.0.jar" \
  org.codehaus.plexus.classworlds.launcher.Launcher "$@"
