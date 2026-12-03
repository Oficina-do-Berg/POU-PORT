param(
    [string]$MvnCmd = "",
    [string]$JdkBin = "",
    [string]$OutputDir = "..",
    [string]$ApkPath = ""
)

$ErrorActionPreference = "Stop"
$projectDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $projectDir

# 0. Verificar se PouPC.exe esta aberto
$running = Get-Process -Name "PouPC*" -ErrorAction SilentlyContinue
if ($running) {
    throw "O PouPC.exe esta aberto no momento! Feche o jogo antes de compilar."
}

# 0.1. Auto-detectar JDK 21+ (com jlink.exe e jpackage.exe)
if (-not $JdkBin -or -not (Test-Path (Join-Path $JdkBin "jpackage.exe"))) {
    $jdkCandidates = @()
    if ($env:JAVA_HOME) { $jdkCandidates += (Join-Path $env:JAVA_HOME "bin") }
    $whereJpkg = Get-Command jpackage.exe -ErrorAction SilentlyContinue
    if ($whereJpkg) { $jdkCandidates += (Split-Path -Parent $whereJpkg.Source) }
    foreach ($base in @("C:\Program Files\Microsoft", "C:\Program Files\Eclipse Adoptium", "C:\Program Files\Java", "C:\Program Files\Zulu", "C:\Program Files\Amazon Corretto")) {
        if (Test-Path $base) {
            Get-ChildItem $base -Directory -Filter "jdk-*" -ErrorAction SilentlyContinue |
                Sort-Object Name -Descending |
                ForEach-Object { $jdkCandidates += (Join-Path $_.FullName "bin") }
        }
    }
    $JdkBin = $jdkCandidates | Where-Object { Test-Path (Join-Path $_ "jpackage.exe") } | Select-Object -First 1
    if (-not $JdkBin) {
        throw "JDK 21+ com jpackage.exe nao encontrado! Instale o Microsoft OpenJDK 21 ou Eclipse Temurin JDK 21."
    }
}
Write-Host "[OK] JDK: $JdkBin"

# 0.2. Auto-detectar Maven (PATH, pou-pc\.tools, ou baixar Maven 3.9.9 portatil)
if (-not $MvnCmd -or -not (Test-Path $MvnCmd)) {
    $whereMvn = Get-Command mvn.cmd -ErrorAction SilentlyContinue
    if ($whereMvn) {
        $MvnCmd = $whereMvn.Source
    } else {
        $toolsDir = Join-Path $projectDir ".tools"
        $localMvn = Join-Path $toolsDir "apache-maven-3.9.9\bin\mvn.cmd"
        if (-not (Test-Path $localMvn)) {
            Write-Host "[INFO] Baixando Apache Maven 3.9.9 portatil em $toolsDir ..."
            New-Item -ItemType Directory -Force -Path $toolsDir | Out-Null
            $mvnZip = Join-Path $toolsDir "maven.zip"
            Invoke-WebRequest -Uri "https://archive.apache.org/dist/maven/maven-3/3.9.9/binaries/apache-maven-3.9.9-bin.zip" -OutFile $mvnZip -UseBasicParsing
            Expand-Archive -Path $mvnZip -DestinationPath $toolsDir -Force
            Remove-Item $mvnZip -Force
        }
        $MvnCmd = $localMvn
    }
}
Write-Host "[OK] Maven: $MvnCmd"

function Build-MultiResIcoFromApk {
    param([string]$ApkFile, [string]$OutIco)
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    Add-Type -AssemblyName System.Drawing
    $zip = [System.IO.Compression.ZipFile]::OpenRead($ApkFile)
    try {
        $entry = $zip.GetEntry("res/2c.png")
        if (-not $entry) { $entry = $zip.GetEntry("assets/images/pou/icon150.png") }
        if (-not $entry) { return $false }
        $msIn = New-Object System.IO.MemoryStream
        $s = $entry.Open()
        $s.CopyTo($msIn)
        $s.Dispose()
        $msIn.Position = 0
        $srcImg = [System.Drawing.Image]::FromStream($msIn)
    } finally {
        $zip.Dispose()
    }

    $sizes = @(256, 128, 64, 48, 32, 16)
    $pngBlobs = New-Object System.Collections.Generic.List[byte[]]
    foreach ($sz in $sizes) {
        $bmp = New-Object System.Drawing.Bitmap($sz, $sz, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb)
        $g = [System.Drawing.Graphics]::FromImage($bmp)
        $g.Clear([System.Drawing.Color]::Transparent)
        $g.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
        $g.SmoothingMode = [System.Drawing.Drawing2D.SmoothingMode]::HighQuality
        $g.PixelOffsetMode = [System.Drawing.Drawing2D.PixelOffsetMode]::HighQuality
        $g.DrawImage($srcImg, 0, 0, $sz, $sz)
        $g.Dispose()
        $ms = New-Object System.IO.MemoryStream
        $bmp.Save($ms, [System.Drawing.Imaging.ImageFormat]::Png)
        $pngBlobs.Add($ms.ToArray())
        $ms.Dispose()
        $bmp.Dispose()
    }
    $srcImg.Dispose()

    $outStream = [System.IO.File]::Create($OutIco)
    $bw = New-Object System.IO.BinaryWriter($outStream)
    # ICONDIR header (6 bytes)
    $bw.Write([UInt16]0)                 # reserved
    $bw.Write([UInt16]1)                 # type = ICO
    $bw.Write([UInt16]$sizes.Count)      # image count
    $offset = 6 + 16 * $sizes.Count
    for ($i = 0; $i -lt $sizes.Count; $i++) {
        $sz = $sizes[$i]
        $blob = $pngBlobs[$i]
        $dim = if ($sz -ge 256) { [byte]0 } else { [byte]$sz }
        $bw.Write($dim)                  # width (0 = 256)
        $bw.Write($dim)                  # height (0 = 256)
        $bw.Write([byte]0)               # palette colors
        $bw.Write([byte]0)               # reserved
        $bw.Write([UInt16]1)             # planes
        $bw.Write([UInt16]32)            # bpp
        $bw.Write([UInt32]$blob.Length)  # image byte size
        $bw.Write([UInt32]$offset)       # offset from start of file
        $offset += $blob.Length
    }
    foreach ($blob in $pngBlobs) {
        $bw.Write($blob)
    }
    $bw.Flush()
    $bw.Dispose()
    $outStream.Dispose()
    return $true
}

Write-Host "=== 1. Compilando e gerando fat-JAR via Maven ==="
& $MvnCmd -f "$projectDir\pom.xml" package -DskipTests
if ($LASTEXITCODE -ne 0) { throw "Maven package failed" }

$jarFile = Join-Path $projectDir "target\pou-pc-1.0.0.jar"
if (-not (Test-Path $jarFile)) { throw "Shaded JAR not found: $jarFile" }

$stagingInput = Join-Path $projectDir "target\jpackage-input"
$runtimeDir   = Join-Path $projectDir "target\minimal-jre"
$icoPath      = Join-Path $projectDir "target\pou.ico"
$resolvedOut  = (Resolve-Path $OutputDir).Path
$appDir       = Join-Path $resolvedOut "PouPC"

if (-not $ApkPath) {
    $foundApk = Get-ChildItem -Path $resolvedOut -Filter "*Pou*.apk" -File -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($foundApk) {
        $ApkPath = $foundApk.FullName
    } else {
        $savedApk = Join-Path $appDir "saves\apk\pou.apk"
        if (Test-Path $savedApk) { $ApkPath = $savedApk }
    }
}
$hasIcon = $false
if ($ApkPath -and (Test-Path $ApkPath)) {
    Write-Host "=== 1.5. Gerando icone multi-resolucao (pou.ico) do APK ==="
    $hasIcon = Build-MultiResIcoFromApk -ApkFile $ApkPath -OutIco $icoPath
    if ($hasIcon) { Write-Host "Icone gerado: $icoPath" }
}

$preservedSaves = Join-Path $projectDir "target\preserved-saves"
if (Test-Path $preservedSaves) { Remove-Item $preservedSaves -Recurse -Force }
$existingSaves = Join-Path $appDir "saves"
$legacyUserdata = Join-Path $appDir "userdata"
if (Test-Path $existingSaves) {
    Write-Host "=== Preservando pasta saves/ existente ==="
    Copy-Item $existingSaves $preservedSaves -Recurse -Force
} elseif (Test-Path $legacyUserdata) {
    Write-Host "=== Migrando pasta userdata/ existente para saves/ ==="
    Copy-Item $legacyUserdata $preservedSaves -Recurse -Force
}

if (Test-Path $stagingInput) { Remove-Item $stagingInput -Recurse -Force }
if (Test-Path $runtimeDir)   { Remove-Item $runtimeDir -Recurse -Force }
if (Test-Path $appDir)       { Remove-Item $appDir -Recurse -Force }

New-Item -ItemType Directory -Force -Path $stagingInput | Out-Null
Copy-Item $jarFile (Join-Path $stagingInput "pou-pc.jar")

Write-Host "=== 2. Criando JRE minima com jlink ==="
$jlink = Join-Path $JdkBin "jlink.exe"
& $jlink `
    --add-modules java.base,java.desktop,java.logging,java.net.http,java.xml,jdk.crypto.ec `
    --strip-debug `
    --no-header-files `
    --no-man-pages `
    --compress=zip-6 `
    --output $runtimeDir
if ($LASTEXITCODE -ne 0) { throw "jlink failed" }

Write-Host "=== 3. Empacotando executavel nativo Windows (PouPC.exe) com jpackage ==="
$jpackage = Join-Path $JdkBin "jpackage.exe"
$jpkgArgs = @(
    "--type", "app-image",
    "--name", "PouPC",
    "--app-version", "1.0.0",
    "--vendor", "Berg",
    "--description", "Pou PC — Ported by Berg",
    "--input", $stagingInput,
    "--main-jar", "pou-pc.jar",
    "--main-class", "pou.pc.Main",
    "--runtime-image", $runtimeDir,
    "--java-options", "-Xmx512m",
    "--java-options", "-XX:+UseG1GC",
    "--dest", $resolvedOut
)
if ($hasIcon -and (Test-Path $icoPath)) {
    $jpkgArgs += @("--icon", $icoPath)
}
& $jpackage @jpkgArgs
if ($LASTEXITCODE -ne 0) { throw "jpackage failed" }

$finalSavesDir = Join-Path $appDir "saves"
if (Test-Path $preservedSaves) {
    Write-Host "=== Restaurando pasta saves/ em $finalSavesDir ==="
    Copy-Item $preservedSaves $finalSavesDir -Recurse -Force
    Remove-Item $preservedSaves -Recurse -Force
} else {
    New-Item -ItemType Directory -Force -Path $finalSavesDir | Out-Null
}

$exePath = Join-Path $appDir "PouPC.exe"
$totalMB = [math]::Round(((Get-ChildItem $appDir -Recurse -File | Measure-Object Length -Sum).Sum / 1MB), 1)
Write-Host ""
Write-Host "=== CONCLUIDO! ==="
Write-Host "Executavel: $exePath"
Write-Host "Icone embutido: $hasIcon"
Write-Host "Tamanho total do pacote portatil (com JRE embutida): $totalMB MB"
