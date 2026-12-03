package pou.pc.importer;

import pou.pc.res.ArscTable;
import pou.pc.res.BinaryXmlParser;
import pou.pc.res.XmlNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Validates a user-provided {@code Pou.apk}, parses {@code AndroidManifest.xml} and
 * {@code resources.arsc}, translates Pou's game DEX classes to JVM bytecode while stripping
 * ad/analytics bloat, synthesizes missing 3rd-party SDK no-op stubs, and caches the result.
 */
public final class ApkImporter {

    private static final String CACHE_FORMAT_VERSION = "pou-pc-cache-v6";
    private static final String EXPECTED_PACKAGE = "me.pou.app";
    private static final String DEFAULT_MAIN_ACTIVITY = "me.pou.app.App";

    public record ImportedApk(
            Path apkPath,
            Path gameJarPath,
            Path stubsJarPath,
            ArscTable arscTable,
            XmlNode manifestRoot,
            String packageName,
            String versionName,
            int versionCode,
            String mainActivityClass,
            boolean loadedFromCache
    ) {
    }

    private ApkImporter() {
    }

    public static ImportedApk importApk(
            Path apkPath,
            Path cacheRootDir,
            ClassLoader runtimeClassLoader,
            Consumer<String> statusCallback) throws IOException {
        Objects.requireNonNull(apkPath, "apkPath");
        Objects.requireNonNull(cacheRootDir, "cacheRootDir");
        Consumer<String> progress = statusCallback != null ? statusCallback : s -> {};

        if (!Files.isRegularFile(apkPath)) {
            throw new IOException("Arquivo APK não encontrado: " + apkPath);
        }

        progress.accept("Lendo recursos e manifesto do APK...");
        ArscTable arsc;
        XmlNode manifest;
        try (ZipFile zip = new ZipFile(apkPath.toFile())) {
            if (zip.getEntry("classes.dex") == null) {
                throw new IOException("APK inválido: classes.dex não encontrado.");
            }
            arsc = ArscTable.fromZip(zip);
            ZipEntry manifestEntry = zip.getEntry("AndroidManifest.xml");
            if (manifestEntry == null) {
                throw new IOException("APK inválido: AndroidManifest.xml não encontrado.");
            }
            try (InputStream in = zip.getInputStream(manifestEntry)) {
                manifest = BinaryXmlParser.parse(in, arsc);
            }
        }

        String packageName = attrValue(manifest, "package", "");
        if (!EXPECTED_PACKAGE.equals(packageName)) {
            throw new IOException(
                    "Este APK não parece ser o Pou original (pacote encontrado: '"
                            + packageName + "', esperado: '" + EXPECTED_PACKAGE + "').");
        }

        String versionName = attrResolved(manifest, "versionName", "1.4");
        int versionCode = parseIntSafe(attrResolved(manifest, "versionCode", "290"), 290);
        String mainActivity = findLauncherActivity(manifest, packageName);

        progress.accept("Verificando cache do APK (" + versionName + ")...");
        String apkSha256 = sha256File(apkPath);
        String runtimeStamp = computeRuntimeStamp(runtimeClassLoader);
        String expectedMarker = CACHE_FORMAT_VERSION + "\napk=" + apkSha256 + "\nruntime=" + runtimeStamp + "\n";

        Path apkCacheDir = cacheRootDir.resolve(apkSha256.substring(0, 16));
        Files.createDirectories(apkCacheDir);

        Path gameJar = apkCacheDir.resolve("pou-game.jar");
        Path stubsJar = apkCacheDir.resolve("pou-stubs.jar");
        Path markerFile = apkCacheDir.resolve("cache.stamp");

        if (Files.isRegularFile(gameJar) && Files.isRegularFile(stubsJar) && Files.isRegularFile(markerFile)) {
            String existingMarker = Files.readString(markerFile, StandardCharsets.UTF_8);
            if (expectedMarker.equals(existingMarker)) {
                progress.accept("Carregando versão em cache...");
                return new ImportedApk(
                        apkPath, gameJar, stubsJar, arsc, manifest,
                        packageName, versionName, versionCode, mainActivity, true);
            }
        }

        progress.accept("Convertendo bytecode do Pou e removendo SDKs de anúncios...");
        Path tempGameJar = apkCacheDir.resolve("pou-game.jar.tmp");
        DexGameConverter converter = new DexGameConverter();
        DexGameConverter.Config config = new DexGameConverter.Config()
                .computeFrames(true)
                .hierarchyClassLoader(runtimeClassLoader != null
                        ? runtimeClassLoader
                        : ApkImporter.class.getClassLoader());

        DexGameConverter.ConversionResult convResult = converter.convert(apkPath, tempGameJar, config);
        if (convResult.getFileExceptions() > 0 || convResult.getConvertedClasses() == 0) {
            throw new IOException("Falha ao converter classes DEX do APK: " + convResult.getExceptionDetails());
        }

        progress.accept("Sintetizando stubs para SDKs externos removidos...");
        AutoStubGenerator.StubResult stubResult = AutoStubGenerator.generateStubs(
                convResult.getClassBytes(),
                runtimeClassLoader != null ? runtimeClassLoader : ApkImporter.class.getClassLoader());

        Path tempStubsJar = apkCacheDir.resolve("pou-stubs.jar.tmp");
        writeClassMapJar(stubResult.getStubClassBytes(), tempStubsJar);

        Files.move(tempGameJar, gameJar, StandardCopyOption.REPLACE_EXISTING);
        Files.move(tempStubsJar, stubsJar, StandardCopyOption.REPLACE_EXISTING);
        Files.writeString(markerFile, expectedMarker, StandardCharsets.UTF_8);

        progress.accept("Importação concluída (" + convResult.getConvertedClasses() + " classes do jogo, "
                + convResult.getSkippedClasses() + " classes de anúncios/bloat descartadas)!");

        return new ImportedApk(
                apkPath, gameJar, stubsJar, arsc, manifest,
                packageName, versionName, versionCode, mainActivity, false);
    }

    private static void writeClassMapJar(Map<String, byte[]> classes, Path jarPath) throws IOException {
        try (JarOutputStream jos = new JarOutputStream(Files.newOutputStream(jarPath))) {
            for (Map.Entry<String, byte[]> e : classes.entrySet()) {
                String entryName = e.getKey().endsWith(".class") ? e.getKey() : e.getKey() + ".class";
                JarEntry je = new JarEntry(entryName);
                je.setTime(0L);
                jos.putNextEntry(je);
                jos.write(e.getValue());
                jos.closeEntry();
            }
        }
    }

    private static String attrValue(XmlNode node, String localName, String fallback) {
        for (XmlNode.XmlAttribute a : node.getAttributes()) {
            if (localName.equals(a.getName())) {
                String v = a.getValue();
                return v != null ? v : fallback;
            }
        }
        return fallback;
    }

    private static String attrResolved(XmlNode node, String localName, String fallback) {
        for (XmlNode.XmlAttribute a : node.getAttributes()) {
            if (localName.equals(a.getName())) {
                String v = a.getResolvedValue(Locale.ROOT);
                return v != null ? v : fallback;
            }
        }
        return fallback;
    }

    private static int parseIntSafe(String s, int fallback) {
        if (s == null || s.isEmpty()) {
            return fallback;
        }
        try {
            if (s.startsWith("0x") || s.startsWith("0X")) {
                return Integer.parseUnsignedInt(s.substring(2), 16);
            }
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static String findLauncherActivity(XmlNode manifest, String packageName) {
        for (XmlNode appNode : manifest.getChildren()) {
            if (!"application".equals(appNode.getTagName())) {
                continue;
            }
            for (XmlNode child : appNode.getChildren()) {
                if (!"activity".equals(child.getTagName()) && !"activity-alias".equals(child.getTagName())) {
                    continue;
                }
                String name = attrValue(child, "name", null);
                if (name == null || name.isEmpty()) {
                    continue;
                }
                if (hasLauncherIntent(child)) {
                    if (name.startsWith(".")) {
                        return packageName + name;
                    }
                    if (!name.contains(".")) {
                        return packageName + "." + name;
                    }
                    return name;
                }
            }
        }
        return DEFAULT_MAIN_ACTIVITY;
    }

    private static boolean hasLauncherIntent(XmlNode activityNode) {
        for (XmlNode filter : activityNode.getChildren()) {
            if (!"intent-filter".equals(filter.getTagName())) {
                continue;
            }
            boolean hasMain = false;
            boolean hasLauncher = false;
            for (XmlNode item : filter.getChildren()) {
                if ("action".equals(item.getTagName())
                        && "android.intent.action.MAIN".equals(attrValue(item, "name", ""))) {
                    hasMain = true;
                } else if ("category".equals(item.getTagName())
                        && "android.intent.category.LAUNCHER".equals(attrValue(item, "name", ""))) {
                    hasLauncher = true;
                }
            }
            if (hasMain && hasLauncher) {
                return true;
            }
        }
        return false;
    }

    private static String sha256File(Path path) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            try (InputStream in = Files.newInputStream(path)) {
                int r;
                while ((r = in.read(buf)) != -1) {
                    md.update(buf, 0, r);
                }
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String computeRuntimeStamp(ClassLoader cl) {
        try {
            var url = (cl != null ? cl : ApkImporter.class.getClassLoader())
                    .getResource("pou/pc/importer/ApkImporter.class");
            if (url != null) {
                var conn = url.openConnection();
                return String.valueOf(conn.getLastModified());
            }
        } catch (IOException ignored) {
        }
        return "dev";
    }
}
