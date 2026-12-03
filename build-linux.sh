#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJ_DIR="$ROOT_DIR/pou-pc"
TOOLS_DIR="$PROJ_DIR/.tools"
OUT_APP_DIR="$ROOT_DIR/PouPC-Linux"

echo "============================================================"
echo "  Pou PC — Build Portatil Linux (Ported by Berg)"
echo "============================================================"
echo

# 1. Auto-detectar JDK 21+ com jlink e jpackage
JDK_BIN=""
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/jpackage" ]; then
    JDK_BIN="$JAVA_HOME/bin"
elif command -v jpackage >/dev/null 2>&1; then
    JDK_BIN="$(dirname "$(readlink -f "$(command -v jpackage)")")"
else
    for d in /usr/lib/jvm/java-21*/bin /usr/lib/jvm/temurin-21*/bin /usr/lib/jvm/msopenjdk-21*/bin /usr/lib/jvm/jdk-21*/bin; do
        if [ -x "$d/jpackage" ]; then
            JDK_BIN="$d"
            break
        fi
    done
fi

if [ -z "$JDK_BIN" ]; then
    echo "[ERRO] JDK 21+ com jlink/jpackage nao encontrado!"
    echo "Instale OpenJDK 21 JDK (ex: sudo apt install openjdk-21-jdk)."
    exit 1
fi
echo "[OK] JDK: $JDK_BIN"

# 2. Auto-detectar Maven (PATH, pou-pc/.tools, ou baixar Maven 3.9.9)
MVN_CMD=""
if command -v mvn >/dev/null 2>&1; then
    MVN_CMD="$(command -v mvn)"
elif [ -x "$TOOLS_DIR/apache-maven-3.9.9/bin/mvn" ]; then
    MVN_CMD="$TOOLS_DIR/apache-maven-3.9.9/bin/mvn"
else
    echo "[INFO] Maven nao encontrado. Baixando Apache Maven 3.9.9 em pou-pc/.tools ..."
    mkdir -p "$TOOLS_DIR"
    MVN_URL="https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.tar.gz"
    MVN_TGZ="$TOOLS_DIR/maven.tar.gz"
    if command -v curl >/dev/null 2>&1; then
        curl -fsSL "$MVN_URL" -o "$MVN_TGZ"
    elif command -v wget >/dev/null 2>&1; then
        wget -q "$MVN_URL" -O "$MVN_TGZ"
    else
        echo "[ERRO] Nem curl nem wget encontrados para baixar o Maven."
        exit 1
    fi
    tar -xzf "$MVN_TGZ" -C "$TOOLS_DIR"
    rm -f "$MVN_TGZ"
    chmod +x "$TOOLS_DIR/apache-maven-3.9.9/bin/mvn"
    MVN_CMD="$TOOLS_DIR/apache-maven-3.9.9/bin/mvn"
fi
echo "[OK] Maven: $MVN_CMD"

# 3. Compilar fat-JAR via Maven
echo "=== 1. Compilando e gerando fat-JAR via Maven ==="
"$MVN_CMD" -f "$PROJ_DIR/pom.xml" package -DskipTests
JAR_FILE="$PROJ_DIR/target/pou-pc-1.0.0.jar"
if [ ! -f "$JAR_FILE" ]; then
    echo "[ERRO] JAR nao encontrado: $JAR_FILE"
    exit 1
fi

# 4. Extrair icone PNG oficial do APK (res/2c.png ou icon150.png)
APK_FOUND=""
for f in "$ROOT_DIR"/*Pou*.apk "$OUT_APP_DIR/saves/apk/pou.apk" "$ROOT_DIR/PouPC/saves/apk/pou.apk"; do
    if [ -f "$f" ]; then
        APK_FOUND="$f"
        break
    fi
done

PNG_ICON="$PROJ_DIR/target/pou.png"
HAS_ICON=0
if [ -n "$APK_FOUND" ] && command -v unzip >/dev/null 2>&1; then
    if unzip -p "$APK_FOUND" "res/2c.png" > "$PNG_ICON" 2>/dev/null && [ -s "$PNG_ICON" ]; then
        HAS_ICON=1
    elif unzip -p "$APK_FOUND" "assets/images/pou/icon150.png" > "$PNG_ICON" 2>/dev/null && [ -s "$PNG_ICON" ]; then
        HAS_ICON=1
    else
        rm -f "$PNG_ICON"
    fi
fi

# 5. Preservar pasta saves/ existente
PRESERVED_SAVES="$PROJ_DIR/target/preserved-saves-linux"
rm -rf "$PRESERVED_SAVES"
if [ -d "$OUT_APP_DIR/saves" ]; then
    echo "=== Preservando pasta saves/ existente ==="
    cp -a "$OUT_APP_DIR/saves" "$PRESERVED_SAVES"
fi

STAGING="$PROJ_DIR/target/jpackage-input-linux"
RUNTIME_DIR="$PROJ_DIR/target/minimal-jre-linux"
rm -rf "$STAGING" "$RUNTIME_DIR" "$OUT_APP_DIR"
mkdir -p "$STAGING"
cp "$JAR_FILE" "$STAGING/pou-pc.jar"

# 6. Criar JRE minima com jlink
echo "=== 2. Criando JRE minima com jlink ==="
"$JDK_BIN/jlink" \
    --add-modules java.base,java.desktop,java.logging,java.net.http,java.xml,jdk.crypto.ec \
    --strip-debug \
    --no-header-files \
    --no-man-pages \
    --compress=zip-6 \
    --output "$RUNTIME_DIR"

# 7. Empacotar app-image portatil Linux com jpackage
echo "=== 3. Empacotando executavel portatil Linux com jpackage ==="
JPKG_ARGS=(
    --type app-image
    --name PouPC
    --app-version 1.0.0
    --vendor "Berg"
    --description "Pou PC — Ported by Berg"
    --input "$STAGING"
    --main-jar pou-pc.jar
    --main-class pou.pc.Main
    --runtime-image "$RUNTIME_DIR"
    --java-options "-Xmx512m"
    --java-options "-XX:+UseG1GC"
    --dest "$ROOT_DIR"
)
# Renomear temporariamente se PouPC (Windows) existir no mesmo diretorio
TEMP_DEST="$PROJ_DIR/target/linux-out"
rm -rf "$TEMP_DEST"
mkdir -p "$TEMP_DEST"
JPKG_ARGS[${#JPKG_ARGS[@]}-1]="$TEMP_DEST"
if [ "$HAS_ICON" -eq 1 ]; then
    JPKG_ARGS+=(--icon "$PNG_ICON")
fi
"$JDK_BIN/jpackage" "${JPKG_ARGS[@]}"
mv "$TEMP_DEST/PouPC" "$OUT_APP_DIR"
rm -rf "$TEMP_DEST"

if [ -d "$PRESERVED_SAVES" ]; then
    cp -a "$PRESERVED_SAVES" "$OUT_APP_DIR/saves"
    rm -rf "$PRESERVED_SAVES"
else
    mkdir -p "$OUT_APP_DIR/saves"
fi

cat > "$OUT_APP_DIR/PouPC.sh" << 'EOF'
#!/usr/bin/env bash
DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
exec "$DIR/bin/PouPC" "$@"
EOF
chmod +x "$OUT_APP_DIR/PouPC.sh" "$OUT_APP_DIR/bin/PouPC" "$ROOT_DIR/play.sh"

echo
echo "=== CONCLUIDO! ==="
echo "Executavel Linux: $OUT_APP_DIR/bin/PouPC  (ou $OUT_APP_DIR/PouPC.sh)"
echo "Tambem pode abrir via: ./play.sh"