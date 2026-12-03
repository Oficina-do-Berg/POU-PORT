package pou.pc.importer;

import com.googlecode.d2j.CallSite;
import com.googlecode.d2j.DexConstants;
import com.googlecode.d2j.DexType;
import com.googlecode.d2j.Field;
import com.googlecode.d2j.Method;
import com.googlecode.d2j.MethodHandle;
import com.googlecode.d2j.Proto;
import com.googlecode.d2j.dex.Dex2Asm;
import com.googlecode.d2j.dex.DexExceptionHandler;
import com.googlecode.d2j.dex.ExDex2Asm;
import com.googlecode.d2j.dex.LambadaNameSafeClassAdapter;
import com.googlecode.d2j.node.DexClassNode;
import com.googlecode.d2j.node.DexFileNode;
import com.googlecode.d2j.node.DexMethodNode;
import com.googlecode.d2j.reader.BaseDexFileReader;
import com.googlecode.d2j.reader.DexFileReader;
import com.googlecode.d2j.reader.MultiDexFileReader;
import com.googlecode.d2j.reader.Op;
import com.googlecode.d2j.visitors.DexClassVisitor;
import com.googlecode.d2j.visitors.DexCodeVisitor;
import com.googlecode.d2j.visitors.DexFieldVisitor;
import com.googlecode.d2j.visitors.DexFileVisitor;
import com.googlecode.d2j.visitors.DexMethodVisitor;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Translates an Android APK/DEX into clean JVM bytecode while stripping ad, billing,
 * analytics, and support-library bloat via a fast pre-IR DEX reachability scan.
 */
public final class DexGameConverter {

    /**
     * Configuration controlling seed entrypoints, bloat package exclusions, and bytecode generation.
     */
    public static final class Config {
        private Set<String> seedPrefixes = Set.of("Lme/pou/");
        private Set<String> seedClasses = Set.of();
        private Set<String> bloatPrefixes = defaultBloatPrefixes();
        private boolean computeFrames = true;
        private ClassLoader hierarchyClassLoader = DexGameConverter.class.getClassLoader();

        public Set<String> getSeedPrefixes() {
            return seedPrefixes;
        }

        public Config seedPrefixes(Set<String> seedPrefixes) {
            this.seedPrefixes = Set.copyOf(seedPrefixes);
            return this;
        }

        public Set<String> getSeedClasses() {
            return seedClasses;
        }

        public Config seedClasses(Set<String> seedClasses) {
            this.seedClasses = Set.copyOf(seedClasses);
            return this;
        }

        public Set<String> getBloatPrefixes() {
            return bloatPrefixes;
        }

        public Config bloatPrefixes(Set<String> bloatPrefixes) {
            this.bloatPrefixes = Set.copyOf(bloatPrefixes);
            return this;
        }

        public boolean isComputeFrames() {
            return computeFrames;
        }

        public Config computeFrames(boolean computeFrames) {
            this.computeFrames = computeFrames;
            return this;
        }

        public ClassLoader getHierarchyClassLoader() {
            return hierarchyClassLoader;
        }

        public Config hierarchyClassLoader(ClassLoader hierarchyClassLoader) {
            this.hierarchyClassLoader = hierarchyClassLoader;
            return this;
        }
    }

    /**
     * Summary and in-memory output of a conversion run.
     */
    public static final class ConversionResult {
        private final int totalDexClasses;
        private final int nonBloatScannedClasses;
        private final int keptClasses;
        private final int skippedClasses;
        private final int convertedClasses;
        private final int fileExceptions;
        private final int methodExceptions;
        private final List<String> exceptionDetails;
        private final long scanTimeMs;
        private final long translateTimeMs;
        private final long totalTimeMs;
        private final long jarSizeBytes;
        private final Map<String, byte[]> classBytes;

        ConversionResult(
                int totalDexClasses,
                int nonBloatScannedClasses,
                int keptClasses,
                int skippedClasses,
                int convertedClasses,
                int fileExceptions,
                int methodExceptions,
                List<String> exceptionDetails,
                long scanTimeMs,
                long translateTimeMs,
                long totalTimeMs,
                long jarSizeBytes,
                Map<String, byte[]> classBytes) {
            this.totalDexClasses = totalDexClasses;
            this.nonBloatScannedClasses = nonBloatScannedClasses;
            this.keptClasses = keptClasses;
            this.skippedClasses = skippedClasses;
            this.convertedClasses = convertedClasses;
            this.fileExceptions = fileExceptions;
            this.methodExceptions = methodExceptions;
            this.exceptionDetails = Collections.unmodifiableList(exceptionDetails);
            this.scanTimeMs = scanTimeMs;
            this.translateTimeMs = translateTimeMs;
            this.totalTimeMs = totalTimeMs;
            this.jarSizeBytes = jarSizeBytes;
            this.classBytes = Collections.unmodifiableMap(classBytes);
        }

        public int getTotalDexClasses() {
            return totalDexClasses;
        }

        public int getNonBloatScannedClasses() {
            return nonBloatScannedClasses;
        }

        public int getKeptClasses() {
            return keptClasses;
        }

        public int getSkippedClasses() {
            return skippedClasses;
        }

        public int getConvertedClasses() {
            return convertedClasses;
        }

        public int getFileExceptions() {
            return fileExceptions;
        }

        public int getMethodExceptions() {
            return methodExceptions;
        }

        public List<String> getExceptionDetails() {
            return exceptionDetails;
        }

        public long getScanTimeMs() {
            return scanTimeMs;
        }

        public long getTranslateTimeMs() {
            return translateTimeMs;
        }

        public long getTotalTimeMs() {
            return totalTimeMs;
        }

        public long getJarSizeBytes() {
            return jarSizeBytes;
        }

        public Map<String, byte[]> getClassBytes() {
            return classBytes;
        }
    }

    private static Set<String> defaultBloatPrefixes() {
        return Set.of(
                "Ljava/",
                "Ljavax/",
                "Lsun/",
                "Ldalvik/",
                "Landroid/",
                "Landroidx/",
                "Lkotlin/",
                "Lkotlinx/",
                "Lcom/google/",
                "Lcom/android/",
                "Lads_mobile_sdk/",
                "Lcom/inmobi/",
                "Lcom/fyber/",
                "Lcom/unity3d/",
                "Lcom/vungle/",
                "Lcom/iab/",
                "Lcom/amazon/",
                "Lcom/samsungapps/",
                "Lorg/chromium/",
                "Lokhttp3/",
                "Lokio/",
                "Ldagger/",
                "Lretrofit2/",
                "Lcom/squareup/",
                "Lorg/json/",
                "Lorg/xmlpull/",
                "Lorg/apache/",
                "Lorg/w3c/",
                "Lorg/xml/",
                "Ljunit/",
                "Lorg/jetbrains/",
                "Lorg/intellij/",
                "Lcom/digitalturbine/",
                "Lcom/applovin/",
                "Lcom/chartboost/",
                "Lcom/facebook/",
                "Lcom/ironsource/",
                "Lcom/bytedance/",
                "Lcom/mbridge/",
                "Lcom/smaato/",
                "Lcom/tapjoy/",
                "Lcom/adjust/",
                "Lio/reactivex/",
                "Lcom/fasterxml/",
                "Lcom/bumptech/",
                "Linternal/"
        );
    }

    public ConversionResult convert(Path apkOrDexPath, Path outputJarPath) throws IOException {
        return convert(apkOrDexPath, outputJarPath, new Config());
    }

    public ConversionResult convert(Path apkOrDexPath, Path outputJarPath, Config config) throws IOException {
        Objects.requireNonNull(apkOrDexPath, "apkOrDexPath");
        Objects.requireNonNull(config, "config");

        long tStart = System.nanoTime();
        BaseDexFileReader reader = openDexReader(apkOrDexPath);

        long tScanStart = System.nanoTime();
        ReachabilityScan scan = scanReachableClasses(reader, config);
        long tScanEnd = System.nanoTime();

        long tTransStart = System.nanoTime();
        DexFileNode filteredDex = readFilteredDex(reader, scan.keepDescriptors, scan.exceptionDetails);
        Map<String, byte[]> classBytes = translateToJvmBytes(
                filteredDex, config, scan.exceptionDetails, scan.fileExceptions, scan.methodExceptions);
        RenderLoopPatcher.patchRenderLoopClasses(classBytes);
        WidescreenPatcher.patchWidescreenClasses(classBytes);

        long jarSize = 0L;
        if (outputJarPath != null) {
            jarSize = writeJar(outputJarPath, classBytes);
        }
        long tEnd = System.nanoTime();

        return new ConversionResult(
                scan.totalDexClasses,
                scan.nonBloatScannedClasses,
                scan.keepDescriptors.size(),
                scan.totalDexClasses - scan.keepDescriptors.size(),
                classBytes.size(),
                scan.fileExceptions.value,
                scan.methodExceptions.value,
                scan.exceptionDetails,
                (tScanEnd - tScanStart) / 1_000_000L,
                (tEnd - tTransStart) / 1_000_000L,
                (tEnd - tStart) / 1_000_000L,
                jarSize,
                classBytes
        );
    }

    private static BaseDexFileReader openDexReader(Path path) throws IOException {
        String fileName = path.getFileName().toString().toLowerCase();
        if (fileName.endsWith(".dex")) {
            return new DexFileReader(Files.readAllBytes(path));
        }

        // Open APK/ZIP directly and load only classes*.dex so assets/images stay out of memory.
        Map<String, DexFileReader> dexByName = new TreeMap<>(Comparator.naturalOrder());
        try (ZipFile zip = new ZipFile(path.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name.startsWith("classes") && name.endsWith(".dex") && !name.contains("/")) {
                    try (InputStream in = zip.getInputStream(entry)) {
                        dexByName.put(name, new DexFileReader(in.readAllBytes()));
                    }
                }
            }
        }
        if (dexByName.isEmpty()) {
            throw new IOException("No classes*.dex entries found in " + path);
        }
        if (dexByName.size() == 1) {
            return dexByName.values().iterator().next();
        }
        return new MultiDexFileReader(dexByName.values());
    }

    private static final class IntBox {
        int value;
    }

    private static final class ReachabilityScan {
        int totalDexClasses;
        int nonBloatScannedClasses;
        final Set<String> keepDescriptors = new HashSet<>();
        final IntBox fileExceptions = new IntBox();
        final IntBox methodExceptions = new IntBox();
        final List<String> exceptionDetails = new ArrayList<>();
    }

    /**
     * Pass 1: Scans class headers and instructions of non-bloat classes directly from DEX,
     * returning NULL from DexFileVisitor.visit(...) for bloat packages so DexFileReader skips them completely.
     */
    private static ReachabilityScan scanReachableClasses(BaseDexFileReader reader, Config config) {
        ReachabilityScan scan = new ReachabilityScan();
        Map<String, Set<String>> refs = new HashMap<>(4096);
        List<String> seeds = new ArrayList<>();

        DexFileVisitor scanner = new DexFileVisitor() {
            @Override
            public DexClassVisitor visit(int access, String className, String superName, String[] interfaceNames) {
                scan.totalDexClasses++;
                if (isBloat(className, config.bloatPrefixes)) {
                    return null; // Skip reading fields, methods, code, and debug info for bloat classes.
                }
                scan.nonBloatScannedClasses++;
                Set<String> out = refs.computeIfAbsent(className, k -> new HashSet<>());
                addDescriptor(out, superName);
                if (interfaceNames != null) {
                    for (String iface : interfaceNames) {
                        addDescriptor(out, iface);
                    }
                }
                if (isSeed(className, config)) {
                    seeds.add(className);
                }

                return new DexClassVisitor() {
                    @Override
                    public DexFieldVisitor visitField(int acc, Field field, Object value) {
                        addDescriptor(out, field.getType());
                        return null;
                    }

                    @Override
                    public DexMethodVisitor visitMethod(int acc, Method method) {
                        addMethodDescriptors(out, method);
                        return new DexMethodVisitor() {
                            @Override
                            public DexCodeVisitor visitCode() {
                                return new RefCollectingCodeVisitor(out);
                            }
                        };
                    }
                };
            }
        };

        int scanFlags = DexFileReader.SKIP_DEBUG
                | DexFileReader.SKIP_ANNOTATION
                | DexFileReader.SKIP_FIELD_CONSTANT
                | DexFileReader.IGNORE_READ_EXCEPTION;
        reader.accept(scanner, scanFlags);

        // BFS from game seed classes over non-bloat defined DEX classes.
        Deque<String> queue = new ArrayDeque<>(seeds);
        scan.keepDescriptors.addAll(seeds);
        while (!queue.isEmpty()) {
            String cur = queue.poll();
            Set<String> neighbors = refs.get(cur);
            if (neighbors == null) {
                continue;
            }
            for (String nxt : neighbors) {
                if (refs.containsKey(nxt) && scan.keepDescriptors.add(nxt)) {
                    queue.add(nxt);
                }
            }
        }
        return scan;
    }

    private static final class RefCollectingCodeVisitor extends DexCodeVisitor {
        private final Set<String> out;

        RefCollectingCodeVisitor(Set<String> out) {
            this.out = out;
        }

        @Override
        public void visitTypeStmt(Op op, int a, int b, String type) {
            addDescriptor(out, type);
        }

        @Override
        public void visitFilledNewArrayStmt(Op op, int[] args, String type) {
            addDescriptor(out, type);
        }

        @Override
        public void visitConstStmt(Op op, int ra, Object value) {
            if (value instanceof DexType dt) {
                addDescriptor(out, dt.desc);
            }
        }

        @Override
        public void visitFieldStmt(Op op, int a, int b, Field field) {
            addDescriptor(out, field.getOwner());
            addDescriptor(out, field.getType());
        }

        @Override
        public void visitMethodStmt(Op op, int[] args, Method method) {
            addDescriptor(out, method.getOwner());
            addMethodDescriptors(out, method);
        }

        @Override
        public void visitMethodStmt(Op op, int[] args, Method method, Proto proto) {
            addDescriptor(out, method.getOwner());
            addMethodDescriptors(out, method);
            addProtoDescriptors(out, proto);
        }

        @Override
        public void visitMethodStmt(Op op, int[] args, CallSite callSite) {
            addProtoDescriptors(out, callSite.getMethodProto());
            addMethodHandleDescriptors(out, callSite.getBootstrapMethodHandler());
            if (callSite.getExtraArguments() != null) {
                for (Object extra : callSite.getExtraArguments()) {
                    if (extra instanceof DexType dt) {
                        addDescriptor(out, dt.desc);
                    } else if (extra instanceof MethodHandle mh) {
                        addMethodHandleDescriptors(out, mh);
                    } else if (extra instanceof Proto p) {
                        addProtoDescriptors(out, p);
                    }
                }
            }
        }

        @Override
        public void visitTryCatch(
                com.googlecode.d2j.DexLabel start,
                com.googlecode.d2j.DexLabel end,
                com.googlecode.d2j.DexLabel[] handlers,
                String[] types) {
            if (types != null) {
                for (String t : types) {
                    addDescriptor(out, t);
                }
            }
        }
    }

    /**
     * Pass 2a: Reads only the kept reachable classes into a DexFileNode, skipping all other DEX classes.
     */
    private static DexFileNode readFilteredDex(
            BaseDexFileReader reader, Set<String> keepDescriptors, List<String> exceptionDetails) {
        DexFileNode filtered = new DexFileNode();
        DexFileVisitor filter = new DexFileVisitor(filtered) {
            @Override
            public DexClassVisitor visit(int access, String className, String superName, String[] interfaceNames) {
                if (!keepDescriptors.contains(className)) {
                    return null;
                }
                return super.visit(access, className, superName, interfaceNames);
            }
        };
        try {
            reader.accept(filter, DexFileReader.SKIP_DEBUG | DexFileReader.IGNORE_READ_EXCEPTION);
        } catch (Exception e) {
            exceptionDetails.add("DEX read exception: " + e);
        }
        return filtered;
    }

    /**
     * Pass 2b: Translates the filtered DexFileNode into JVM class bytes using ExDex2Asm.
     */
    private static Map<String, byte[]> translateToJvmBytes(
            DexFileNode dexNode,
            Config config,
            List<String> exceptionDetails,
            IntBox fileExceptions,
            IntBox methodExceptions) {

        Map<String, String> parentsByName = new HashMap<>(dexNode.clzs.size() * 2);
        Set<String> interfaceInternalNames = new HashSet<>();
        for (DexClassNode clz : dexNode.clzs) {
            String internal = toInternalName(clz.className);
            if (clz.superClass != null) {
                parentsByName.put(internal, toInternalName(clz.superClass));
            }
            if ((clz.access & DexConstants.ACC_INTERFACE) != 0) {
                interfaceInternalNames.add(internal);
            }
        }

        DexExceptionHandler handler = new DexExceptionHandler() {
            @Override
            public void handleFileException(Exception e) {
                fileExceptions.value++;
                exceptionDetails.add("File exception: " + e);
            }

            @Override
            public void handleMethodTranslateException(
                    Method method, DexMethodNode methodNode, org.objectweb.asm.MethodVisitor mv, Exception e) {
                methodExceptions.value++;
                exceptionDetails.add("Method translate exception in " + method + ": " + e);
                mv.visitTypeInsn(Opcodes.NEW, "java/lang/RuntimeException");
                mv.visitInsn(Opcodes.DUP);
                mv.visitLdcInsn("d2j fail translate: " + method + ": " + e);
                mv.visitMethodInsn(
                        Opcodes.INVOKESPECIAL,
                        "java/lang/RuntimeException",
                        "<init>",
                        "(Ljava/lang/String;)V",
                        false);
                mv.visitInsn(Opcodes.ATHROW);
            }
        };

        Map<String, byte[]> output = new LinkedHashMap<>(dexNode.clzs.size() * 2);
        int cwFlags = config.computeFrames ? ClassWriter.COMPUTE_FRAMES : ClassWriter.COMPUTE_MAXS;

        ExDex2Asm dex2Asm = new ExDex2Asm(handler);
        dex2Asm.convertDex(dexNode, internalName -> {
            ClassWriter cw = new HierarchyAwareClassWriter(
                    cwFlags, parentsByName, interfaceInternalNames, config.hierarchyClassLoader);
            LambadaNameSafeClassAdapter safeAdapter = new LambadaNameSafeClassAdapter(cw, false);
            return new ClassVisitor(Opcodes.ASM9, safeAdapter) {
                @Override
                public void visitEnd() {
                    super.visitEnd();
                    String mappedName = safeAdapter.getClassName();
                    output.put(mappedName, cw.toByteArray());
                }
            };
        });

        return output;
    }

    private static final class HierarchyAwareClassWriter extends ClassWriter {
        private final Map<String, String> parentsByName;
        private final Set<String> interfaceInternalNames;
        private final ClassLoader hierarchyClassLoader;

        HierarchyAwareClassWriter(
                int flags,
                Map<String, String> parentsByName,
                Set<String> interfaceInternalNames,
                ClassLoader hierarchyClassLoader) {
            super(flags);
            this.parentsByName = parentsByName;
            this.interfaceInternalNames = interfaceInternalNames;
            this.hierarchyClassLoader = hierarchyClassLoader;
        }

        @Override
        protected String getCommonSuperClass(String type1, String type2) {
            if (type1.equals(type2)) {
                return type1;
            }
            if (isKnownInterface(type1) || isKnownInterface(type2)) {
                return "java/lang/Object";
            }

            Set<String> ancestors1 = new HashSet<>();
            String cur = type1;
            while (cur != null) {
                ancestors1.add(cur);
                cur = resolveSuper(cur);
            }

            cur = type2;
            while (cur != null) {
                if (ancestors1.contains(cur)) {
                    return cur;
                }
                cur = resolveSuper(cur);
            }

            if (hierarchyClassLoader != null) {
                try {
                    return super.getCommonSuperClass(type1, type2);
                } catch (Throwable ignored) {
                    // Missing android.*/3rd-party SDK class on converter classpath; safe fallback to Object.
                }
            }
            return "java/lang/Object";
        }

        private boolean isKnownInterface(String internalName) {
            if (interfaceInternalNames.contains(internalName)) {
                return true;
            }
            if (parentsByName.containsKey(internalName) || hierarchyClassLoader == null) {
                return false;
            }
            try {
                Class<?> c = Class.forName(internalName.replace('/', '.'), false, hierarchyClassLoader);
                return c.isInterface();
            } catch (Throwable ignored) {
                return false;
            }
        }

        private String resolveSuper(String internalName) {
            String dexParent = parentsByName.get(internalName);
            if (dexParent != null) {
                return dexParent;
            }
            if ("java/lang/Object".equals(internalName) || hierarchyClassLoader == null) {
                return null;
            }
            try {
                Class<?> c = Class.forName(internalName.replace('/', '.'), false, hierarchyClassLoader);
                if (c.isInterface()) {
                    return "java/lang/Object";
                }
                Class<?> sup = c.getSuperclass();
                return sup == null ? null : sup.getName().replace('.', '/');
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    private static long writeJar(Path outputJarPath, Map<String, byte[]> classBytes) throws IOException {
        Path parent = outputJarPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (JarOutputStream jos = new JarOutputStream(
                new BufferedOutputStream(Files.newOutputStream(outputJarPath), 65536))) {
            for (Map.Entry<String, byte[]> e : classBytes.entrySet()) {
                JarEntry entry = new JarEntry(e.getKey() + ".class");
                jos.putNextEntry(entry);
                jos.write(e.getValue());
                jos.closeEntry();
            }
        }
        return Files.size(outputJarPath);
    }

    private static boolean isSeed(String className, Config config) {
        if (config.seedClasses.contains(className)) {
            return true;
        }
        for (String prefix : config.seedPrefixes) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBloat(String className, Set<String> bloatPrefixes) {
        for (String prefix : bloatPrefixes) {
            if (className.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static void addMethodHandleDescriptors(Set<String> out, MethodHandle mh) {
        if (mh == null) {
            return;
        }
        if (mh.getMethod() != null) {
            addDescriptor(out, mh.getMethod().getOwner());
            addMethodDescriptors(out, mh.getMethod());
        }
        if (mh.getField() != null) {
            addDescriptor(out, mh.getField().getOwner());
            addDescriptor(out, mh.getField().getType());
        }
    }

    private static void addMethodDescriptors(Set<String> out, Method method) {
        addDescriptor(out, method.getReturnType());
        if (method.getParameterTypes() != null) {
            for (String p : method.getParameterTypes()) {
                addDescriptor(out, p);
            }
        }
    }

    private static void addProtoDescriptors(Set<String> out, Proto proto) {
        if (proto == null) {
            return;
        }
        addDescriptor(out, proto.getReturnType());
        if (proto.getParameterTypes() != null) {
            for (String p : proto.getParameterTypes()) {
                addDescriptor(out, p);
            }
        }
    }

    private static void addDescriptor(Set<String> out, String desc) {
        if (desc == null || desc.isEmpty()) {
            return;
        }
        int i = 0;
        while (i < desc.length() && desc.charAt(i) == '[') {
            i++;
        }
        if (i < desc.length() && desc.charAt(i) == 'L' && desc.endsWith(";")) {
            out.add(desc.substring(i));
        }
    }

    private static String toInternalName(String desc) {
        if (desc.startsWith("L") && desc.endsWith(";")) {
            return desc.substring(1, desc.length() - 1);
        }
        return desc;
    }
}
