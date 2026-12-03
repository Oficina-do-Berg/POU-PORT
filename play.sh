#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"

# 1. Native Linux jpackage bundle (PouPC-Linux/bin/PouPC or PouPC/bin/PouPC)
if [ -x "$ROOT_DIR/PouPC-Linux/bin/PouPC" ]; then
    exec "$ROOT_DIR/PouPC-Linux/bin/PouPC" "$@"
elif [ -x "$ROOT_DIR/PouPC/bin/PouPC" ]; then
    exec "$ROOT_DIR/PouPC/bin/PouPC" "$@"
fi

# 2. Portable fat-JAR execution using system Java 21+ (works out of the box with existing PouPC/app/pou-pc.jar!)
find_java() {
    if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then
        echo "$JAVA_HOME/bin/java"
        return 0
    fi
    if command -v java >/dev/null 2>&1; then
        command -v java
        return 0
    fi
    for j in /usr/lib/jvm/java-21*/bin/java /usr/lib/jvm/temurin-21*/bin/java /usr/lib/jvm/msopenjdk-21*/bin/java; do
        if [ -x "$j" ]; then
            echo "$j"
            return 0
        fi
    done
    return 1
}

JAVA_BIN="$(find_java || true)"
if [ -z "$JAVA_BIN" ]; then
    echo "[ERRO] Java 21+ nao encontrado."
    echo "Instale o OpenJDK 21 (ex: sudo apt install openjdk-21-jre  ou  ./build-linux.sh) e tente novamente."
    exit 1
fi

JAR_PATH=""
if [ -f "$ROOT_DIR/pou-pc/target/pou-pc-1.0.0.jar" ]; then
    JAR_PATH="$ROOT_DIR/pou-pc/target/pou-pc-1.0.0.jar"
elif [ -f "$ROOT_DIR/app/pou-pc.jar" ]; then
    JAR_PATH="$ROOT_DIR/app/pou-pc.jar"
elif [ -f "$ROOT_DIR/PouPC/app/pou-pc.jar" ]; then
    JAR_PATH="$ROOT_DIR/PouPC/app/pou-pc.jar"
fi

if [ -n "$JAR_PATH" ]; then
    SAVE_FLAG=()
    # Keep portable saves inside <root>/PouPC/saves if running PouPC/app/pou-pc.jar
    exec "$JAVA_BIN" -Xmx512m -XX:+UseG1GC -cp "$JAR_PATH" pou.pc.Main "$@"
fi

echo "[ERRO] JAR compilado nao encontrado. Execute ./build-linux.sh primeiro."
exit 1