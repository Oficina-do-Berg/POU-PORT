package pou.pc.importer;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.BasicValue;
import org.objectweb.asm.tree.analysis.SimpleVerifier;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;

/**
 * Scans converted JVM class bytes using ASM to find every referenced external type,
 * method, and field missing from both the JDK / runtime classpath and the game classes,
 * infers missing superclass/interface/throwable constraints from bytecode call sites,
 * and synthesizes JVM-verifier-clean stub .class files.
 */
public final class AutoStubGenerator {

    private static final String OBJECT_INTERNAL = "java/lang/Object";
    private static final String EXCEPTION_INTERNAL = "java/lang/Exception";
    private static final String THROWABLE_INTERNAL = "java/lang/Throwable";
    private static final int MAX_CONSTRAINT_PASSES = 25;

    private AutoStubGenerator() {
    }

    /**
     * Metadata & synthesized class bytes returned by {@link #generateStubs}.
     */
    public static final class StubResult {
        private final int scannedGameClasses;
        private final int interfacesSynthesized;
        private final int concreteClassesSynthesized;
        private final int exceptionClassesSynthesized;
        private final int methodsSynthesized;
        private final int fieldsSynthesized;
        private final Map<String, byte[]> stubClassBytes;
        private final List<String> diagnostics;

        StubResult(
                int scannedGameClasses,
                int interfacesSynthesized,
                int concreteClassesSynthesized,
                int exceptionClassesSynthesized,
                int methodsSynthesized,
                int fieldsSynthesized,
                Map<String, byte[]> stubClassBytes,
                List<String> diagnostics) {
            this.scannedGameClasses = scannedGameClasses;
            this.interfacesSynthesized = interfacesSynthesized;
            this.concreteClassesSynthesized = concreteClassesSynthesized;
            this.exceptionClassesSynthesized = exceptionClassesSynthesized;
            this.methodsSynthesized = methodsSynthesized;
            this.fieldsSynthesized = fieldsSynthesized;
            this.stubClassBytes = Collections.unmodifiableMap(stubClassBytes);
            this.diagnostics = Collections.unmodifiableList(diagnostics);
        }

        public int getScannedGameClasses() {
            return scannedGameClasses;
        }

        public int getMissingClassesCount() {
            return stubClassBytes.size();
        }

        public int getInterfacesSynthesized() {
            return interfacesSynthesized;
        }

        public int getConcreteClassesSynthesized() {
            return concreteClassesSynthesized;
        }

        public int getExceptionClassesSynthesized() {
            return exceptionClassesSynthesized;
        }

        public int getMethodsSynthesized() {
            return methodsSynthesized;
        }

        public int getFieldsSynthesized() {
            return fieldsSynthesized;
        }

        public Map<String, byte[]> getStubClassBytes() {
            return stubClassBytes;
        }

        public List<String> getDiagnostics() {
            return diagnostics;
        }
    }

    private record MemberSig(String name, String descriptor) {
    }

    private static final class GameClassInfo {
        final String internalName;
        String superName;
        final Set<MemberSig> declaredMethods = new HashSet<>();
        final Set<MemberSig> declaredFields = new HashSet<>();

        GameClassInfo(String internalName) {
            this.internalName = internalName;
        }
    }

    private static final class StubSpec {
        final String internalName;
        boolean mustBeInterface;
        boolean mustBeClass;
        boolean mustExtendThrowable;
        String superName;
        final Set<String> directSuperConstraints = new LinkedHashSet<>();
        final Set<String> interfaces = new LinkedHashSet<>();
        final Map<MemberSig, Boolean> methods = new LinkedHashMap<>(); // sig -> isStatic
        final Map<MemberSig, Boolean> fields = new LinkedHashMap<>();  // sig -> isStatic

        StubSpec(String internalName) {
            this.internalName = internalName;
        }

        boolean isInterface() {
            return mustBeInterface && !mustBeClass;
        }

        String resolvedSuperName() {
            if (isInterface()) {
                return OBJECT_INTERNAL;
            }
            if (superName != null) {
                return superName;
            }
            return mustExtendThrowable ? EXCEPTION_INTERNAL : OBJECT_INTERNAL;
        }
    }

    public static StubResult generateStubs(Path gameJarPath, ClassLoader runtimeClassLoader) throws IOException {
        Map<String, byte[]> gameClasses = readJarClasses(gameJarPath);
        return generateStubs(gameClasses, runtimeClassLoader);
    }

    public static StubResult generateStubs(
            Map<String, byte[]> gameClasses, ClassLoader runtimeClassLoader) {
        Objects.requireNonNull(gameClasses, "gameClasses");
        ClassLoader effectiveLoader = runtimeClassLoader != null
                ? runtimeClassLoader
                : ClassLoader.getPlatformClassLoader();

        // Pass 1: Collect declared members and hierarchy of all in-JAR game classes.
        Map<String, GameClassInfo> gameHierarchy = collectGameHierarchy(gameClasses);

        // Pass 2: Scan all bytecode instructions & signatures for missing external dependencies.
        Map<String, StubSpec> stubs = new LinkedHashMap<>();
        Map<String, Boolean> runtimePresentCache = new HashMap<>();
        Set<String> classesReferencingStubs = new LinkedHashSet<>();

        for (Map.Entry<String, byte[]> entry : gameClasses.entrySet()) {
            ClassReader cr = new ClassReader(entry.getValue());
            ReferenceScannerVisitor scanner = new ReferenceScannerVisitor(
                    gameHierarchy, stubs, effectiveLoader, runtimePresentCache);
            cr.accept(scanner, ClassReader.SKIP_DEBUG);
            if (scanner.touchedStub) {
                classesReferencingStubs.add(entry.getKey());
            }
        }

        // Apply name-based throwable hint for concrete exception/error types.
        for (StubSpec spec : stubs.values()) {
            if (!spec.isInterface() && looksLikeThrowableName(spec.internalName)) {
                spec.mustBeClass = true;
                spec.mustExtendThrowable = true;
            }
        }

        // Pass 3: Infer missing superclass/interface/throwable relationships from bytecode verification constraints.
        List<String> diagnostics = new ArrayList<>();
        Map<String, byte[]> stubBytes = new LinkedHashMap<>(stubs.size() * 2);
        emitAllStubs(stubs, effectiveLoader, stubBytes, diagnostics, new int[5]);

        Map<String, ClassNode> candidateNodes = loadCandidateClassNodes(gameClasses, classesReferencingStubs);
        Map<String, List<MethodNode>> pendingMethods = new LinkedHashMap<>();
        for (Map.Entry<String, ClassNode> e : candidateNodes.entrySet()) {
            pendingMethods.put(e.getKey(), new ArrayList<>(e.getValue().methods));
        }

        for (int pass = 0; pass < MAX_CONSTRAINT_PASSES && !pendingMethods.isEmpty(); pass++) {
            boolean changed = inferAssignabilityConstraints(
                    gameClasses, candidateNodes, pendingMethods, gameHierarchy, stubs, stubBytes, effectiveLoader);
            if (!changed) {
                break;
            }
            rebuildSuperHierarchy(stubs, effectiveLoader);
            stubBytes.clear();
            emitAllStubs(stubs, effectiveLoader, stubBytes, diagnostics, new int[5]);
        }

        // Final emission with accurate counts & diagnostics.
        diagnostics.clear();
        stubBytes.clear();
        int[] counts = new int[5]; // [iface, concrete, exception, methods, fields]
        emitAllStubs(stubs, effectiveLoader, stubBytes, diagnostics, counts);

        return new StubResult(
                gameClasses.size(),
                counts[0],
                counts[1],
                counts[2],
                counts[3],
                counts[4],
                stubBytes,
                diagnostics
        );
    }

    private static Map<String, GameClassInfo> collectGameHierarchy(Map<String, byte[]> gameClasses) {
        Map<String, GameClassInfo> gameHierarchy = new HashMap<>(gameClasses.size() * 2);
        for (byte[] bytes : gameClasses.values()) {
            ClassReader cr = new ClassReader(bytes);
            cr.accept(new ClassVisitor(Opcodes.ASM9) {
                private GameClassInfo info;

                @Override
                public void visit(int version, int access, String name, String sig, String superName, String[] ifaces) {
                    info = new GameClassInfo(name);
                    info.superName = superName;
                    gameHierarchy.put(name, info);
                }

                @Override
                public FieldVisitor visitField(int access, String name, String desc, String sig, Object val) {
                    info.declaredFields.add(new MemberSig(name, desc));
                    return null;
                }

                @Override
                public MethodVisitor visitMethod(int access, String name, String desc, String sig, String[] ex) {
                    info.declaredMethods.add(new MemberSig(name, desc));
                    return null;
                }
            }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        }
        return gameHierarchy;
    }

    private static Map<String, ClassNode> loadCandidateClassNodes(
            Map<String, byte[]> gameClasses, Set<String> classesReferencingStubs) {
        Map<String, ClassNode> nodes = new LinkedHashMap<>(classesReferencingStubs.size() * 2);
        for (String className : classesReferencingStubs) {
            ClassNode cn = new ClassNode();
            new ClassReader(gameClasses.get(className)).accept(cn, ClassReader.SKIP_DEBUG);
            nodes.put(className, cn);
        }
        return nodes;
    }

    private static boolean inferAssignabilityConstraints(
            Map<String, byte[]> gameClasses,
            Map<String, ClassNode> candidateNodes,
            Map<String, List<MethodNode>> pendingMethods,
            Map<String, GameClassInfo> gameHierarchy,
            Map<String, StubSpec> stubs,
            Map<String, byte[]> stubBytes,
            ClassLoader runtimeLoader) {

        InMemoryClassLoader verifyLoader = new InMemoryClassLoader(gameClasses, stubBytes, runtimeLoader);
        boolean[] changed = {false};
        Map<String, List<MethodNode>> nextPending = new LinkedHashMap<>();

        for (Map.Entry<String, List<MethodNode>> entry : pendingMethods.entrySet()) {
            String className = entry.getKey();
            ClassNode cn = candidateNodes.get(className);

            Type currentType = Type.getObjectType(cn.name);
            Type currentSuper = cn.superName != null ? Type.getObjectType(cn.superName) : null;
            List<Type> currentIfaces = new ArrayList<>();
            if (cn.interfaces != null) {
                for (String iface : cn.interfaces) {
                    currentIfaces.add(Type.getObjectType(iface));
                }
            }
            boolean isInterface = (cn.access & Opcodes.ACC_INTERFACE) != 0;

            SimpleVerifier verifier = new SimpleVerifier(
                    Opcodes.ASM9, currentType, currentSuper, currentIfaces, isInterface) {
                @Override
                protected Class<?> getClass(Type t) {
                    try {
                        return super.getClass(t);
                    } catch (TypeNotPresentException e) {
                        return null;
                    }
                }

                @Override
                protected boolean isSubTypeOf(BasicValue value, BasicValue expected) {
                    boolean ok;
                    try {
                        ok = super.isSubTypeOf(value, expected);
                    } catch (Throwable ignored) {
                        ok = false;
                    }
                    if (!ok && value != null && expected != null) {
                        Type valueType = value.getType();
                        Type expectedType = expected.getType();
                        if (valueType != null && expectedType != null
                                && valueType.getSort() == Type.OBJECT
                                && expectedType.getSort() == Type.OBJECT) {
                            if (recordConstraint(
                                    expectedType.getInternalName(),
                                    valueType.getInternalName(),
                                    gameHierarchy,
                                    stubs,
                                    verifyLoader)) {
                                changed[0] = true;
                            }
                        }
                    }
                    return ok;
                }
            };
            verifier.setClassLoader(verifyLoader);

            List<MethodNode> failedInClass = new ArrayList<>();
            for (MethodNode mn : entry.getValue()) {
                Analyzer<BasicValue> analyzer = new Analyzer<>(verifier);
                try {
                    analyzer.analyze(cn.name, mn);
                } catch (Throwable ignored) {
                    failedInClass.add(mn);
                }
            }
            if (!failedInClass.isEmpty()) {
                nextPending.put(className, failedInClass);
            }
        }
        pendingMethods.clear();
        pendingMethods.putAll(nextPending);
        return changed[0];
    }

    private static boolean recordConstraint(
            String targetInternal,
            String valueInternal,
            Map<String, GameClassInfo> gameHierarchy,
            Map<String, StubSpec> stubs,
            ClassLoader verifyLoader) {

        if (targetInternal.equals(valueInternal)
                || OBJECT_INTERNAL.equals(targetInternal)
                || "null".equals(valueInternal)
                || "null".equals(targetInternal)) {
            return false;
        }
        String stubOwnerName = findStubInHierarchy(valueInternal, gameHierarchy, stubs);
        if (stubOwnerName == null || stubOwnerName.equals(targetInternal)) {
            return false;
        }
        StubSpec spec = stubs.get(stubOwnerName);
        if (spec == null) {
            return false;
        }

        if (THROWABLE_INTERNAL.equals(targetInternal) || EXCEPTION_INTERNAL.equals(targetInternal)) {
            if (!spec.mustExtendThrowable) {
                spec.mustBeClass = true;
                spec.mustExtendThrowable = true;
                return true;
            }
            return false;
        }

        boolean targetIsInterface = isInterfaceType(targetInternal, stubs, verifyLoader);
        if (targetIsInterface) {
            return spec.interfaces.add(targetInternal);
        }

        if (spec.isInterface() || reachesDirect(targetInternal, stubOwnerName, stubs)) {
            return false;
        }
        return spec.directSuperConstraints.add(targetInternal);
    }

    private static boolean reachesDirect(String from, String target, Map<String, StubSpec> stubs) {
        Set<String> visited = new HashSet<>();
        List<String> stack = new ArrayList<>();
        stack.add(from);
        while (!stack.isEmpty()) {
            String cur = stack.remove(stack.size() - 1);
            if (cur.equals(target)) {
                return true;
            }
            if (!visited.add(cur)) {
                continue;
            }
            StubSpec spec = stubs.get(cur);
            if (spec != null) {
                stack.addAll(spec.directSuperConstraints);
            }
        }
        return false;
    }

    /**
     * Converts the poset of direct superclass constraints into a valid single-inheritance tree.
     */
    private static void rebuildSuperHierarchy(Map<String, StubSpec> stubs, ClassLoader runtimeLoader) {
        for (StubSpec spec : stubs.values()) {
            spec.superName = null;
        }

        Map<String, Integer> ancestorDepth = new HashMap<>();
        for (StubSpec spec : stubs.values()) {
            ancestorDepth.put(spec.internalName, countTransitiveDirect(spec.internalName, stubs));
        }

        for (StubSpec spec : stubs.values()) {
            if (spec.isInterface() || spec.directSuperConstraints.isEmpty()) {
                continue;
            }
            List<String> sorted = new ArrayList<>(spec.directSuperConstraints);
            sorted.sort((a, b) -> {
                int cmp = Integer.compare(
                        ancestorDepth.getOrDefault(b, 0), ancestorDepth.getOrDefault(a, 0));
                return cmp != 0 ? cmp : a.compareTo(b);
            });
            spec.superName = sorted.get(0);
        }

        for (StubSpec spec : stubs.values()) {
            if (spec.isInterface() || spec.directSuperConstraints.size() <= 1) {
                continue;
            }
            for (String req : spec.directSuperConstraints) {
                if (isReachableInSuperTree(spec.internalName, req, stubs, runtimeLoader)) {
                    continue;
                }
                String chainTop = spec.superName;
                Set<String> seen = new HashSet<>();
                while (chainTop != null && seen.add(chainTop)) {
                    StubSpec topSpec = stubs.get(chainTop);
                    if (topSpec == null) {
                        chainTop = null;
                        break;
                    }
                    String parent = topSpec.resolvedSuperName();
                    if (OBJECT_INTERNAL.equals(parent)) {
                        break;
                    }
                    chainTop = parent;
                }
                if (chainTop != null
                        && !chainTop.equals(req)
                        && !isReachableInSuperTree(req, chainTop, stubs, runtimeLoader)) {
                    StubSpec topSpec = stubs.get(chainTop);
                    if (topSpec != null && !topSpec.isInterface()) {
                        topSpec.superName = req;
                    }
                }
            }
        }
    }

    private static int countTransitiveDirect(String start, Map<String, StubSpec> stubs) {
        Set<String> visited = new HashSet<>();
        List<String> stack = new ArrayList<>();
        stack.add(start);
        while (!stack.isEmpty()) {
            String cur = stack.remove(stack.size() - 1);
            if (!visited.add(cur)) {
                continue;
            }
            StubSpec spec = stubs.get(cur);
            if (spec != null) {
                stack.addAll(spec.directSuperConstraints);
            }
        }
        return visited.size() - 1;
    }

    private static boolean isReachableInSuperTree(
            String child, String target, Map<String, StubSpec> stubs, ClassLoader runtimeLoader) {
        String cur = child;
        Set<String> seen = new HashSet<>();
        while (cur != null && seen.add(cur)) {
            if (cur.equals(target)) {
                return true;
            }
            StubSpec spec = stubs.get(cur);
            if (spec != null) {
                cur = spec.resolvedSuperName();
            } else {
                return isSubtype(cur, target, runtimeLoader);
            }
        }
        return false;
    }

    private static String findStubInHierarchy(
            String internalName, Map<String, GameClassInfo> gameHierarchy, Map<String, StubSpec> stubs) {
        String cur = internalName;
        Set<String> seen = new HashSet<>();
        while (cur != null && seen.add(cur)) {
            if (stubs.containsKey(cur)) {
                return cur;
            }
            GameClassInfo info = gameHierarchy.get(cur);
            if (info == null) {
                return null;
            }
            cur = info.superName;
        }
        return null;
    }

    private static boolean isInterfaceType(String internalName, Map<String, StubSpec> stubs, ClassLoader loader) {
        StubSpec targetSpec = stubs.get(internalName);
        if (targetSpec != null) {
            return targetSpec.isInterface();
        }
        try {
            return Class.forName(internalName.replace('/', '.'), false, loader).isInterface();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isSubtype(String candidateSub, String candidateSuper, ClassLoader loader) {
        try {
            Class<?> subCls = Class.forName(candidateSub.replace('/', '.'), false, loader);
            Class<?> supCls = Class.forName(candidateSuper.replace('/', '.'), false, loader);
            return supCls.isAssignableFrom(subCls);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void emitAllStubs(
            Map<String, StubSpec> stubs,
            ClassLoader effectiveLoader,
            Map<String, byte[]> outBytes,
            List<String> diagnostics,
            int[] outCounts) {

        InMemoryClassLoader currentLoader = new InMemoryClassLoader(Map.of(), outBytes, effectiveLoader);

        List<StubSpec> ordered = topologicalOrder(stubs);
        Set<String> neededInterfaceImpls = collectNeededInterfaceImpls(stubs);

        for (StubSpec spec : ordered) {
            if (spec.mustBeInterface && spec.mustBeClass) {
                diagnostics.add("Conflict on " + spec.internalName
                        + ": used as both class and interface; emitting class.");
            }
            boolean emitInterface = spec.isInterface();
            String superName = spec.resolvedSuperName();

            if (emitInterface) {
                outCounts[0]++;
            } else if (spec.mustExtendThrowable) {
                outCounts[2]++;
            } else {
                outCounts[1]++;
            }

            Set<MemberSig> inheritedMethodsToSkip = collectInheritedMethodsToSkip(
                    superName, currentLoader, emitInterface, spec.mustExtendThrowable);

            int[] memberCounts = new int[2];
            byte[] synthesized = emitStubClass(
                    spec, emitInterface, superName, stubs, neededInterfaceImpls, inheritedMethodsToSkip, memberCounts);
            outCounts[3] += memberCounts[0];
            outCounts[4] += memberCounts[1];
            outBytes.put(spec.internalName, synthesized);
        }

        // Emit concrete implementations for stubbed interfaces returned by stub methods or static fields.
        for (String ifaceInternal : neededInterfaceImpls) {
            StubSpec ifaceSpec = stubs.get(ifaceInternal);
            if (ifaceSpec != null && ifaceSpec.isInterface()) {
                byte[] implBytes = emitInterfaceImplClass(ifaceSpec, stubs, neededInterfaceImpls);
                outBytes.put(ifaceImplName(ifaceInternal), implBytes);
                outCounts[1]++;
            }
        }
    }

    private static String ifaceImplName(String ifaceInternal) {
        return ifaceInternal + "$StubImpl";
    }

    private static Set<String> collectNeededInterfaceImpls(Map<String, StubSpec> stubs) {
        Set<String> needed = new LinkedHashSet<>();
        for (StubSpec spec : stubs.values()) {
            for (MemberSig msig : spec.methods.keySet()) {
                if ("<init>".equals(msig.name)) {
                    continue;
                }
                Type ret = Type.getReturnType(msig.descriptor);
                if (ret.getSort() == Type.OBJECT) {
                    StubSpec retSpec = stubs.get(ret.getInternalName());
                    if (retSpec != null && retSpec.isInterface()) {
                        needed.add(ret.getInternalName());
                    }
                }
            }
            for (Map.Entry<MemberSig, Boolean> fe : spec.fields.entrySet()) {
                if (fe.getValue() || spec.isInterface()) {
                    Type ft = Type.getType(fe.getKey().descriptor);
                    if (ft.getSort() == Type.OBJECT) {
                        StubSpec fSpec = stubs.get(ft.getInternalName());
                        if (fSpec != null && fSpec.isInterface()) {
                            needed.add(ft.getInternalName());
                        }
                    }
                }
            }
        }
        return needed;
    }

    private static byte[] emitInterfaceImplClass(
            StubSpec ifaceSpec, Map<String, StubSpec> allStubs, Set<String> neededInterfaceImpls) {
        String implName = ifaceImplName(ifaceSpec.internalName);
        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        cw.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC, implName, null, OBJECT_INTERNAL, new String[]{ifaceSpec.internalName});
        emitConstructor(cw, OBJECT_INTERNAL, "()V");

        Set<MemberSig> implemented = new HashSet<>();
        emitInterfaceMethodsRecursive(
                cw, ifaceSpec, implName, allStubs, neededInterfaceImpls, implemented, new HashSet<>());
        cw.visitEnd();
        return cw.toByteArray();
    }

    private static void emitInterfaceMethodsRecursive(
            ClassWriter cw,
            StubSpec spec,
            String ownerInternal,
            Map<String, StubSpec> allStubs,
            Set<String> neededInterfaceImpls,
            Set<MemberSig> implemented,
            Set<String> visitedIfaces) {
        if (!visitedIfaces.add(spec.internalName)) {
            return;
        }
        for (Map.Entry<MemberSig, Boolean> e : spec.methods.entrySet()) {
            if (e.getValue() || "<init>".equals(e.getKey().name)) {
                continue;
            }
            if (implemented.add(e.getKey())) {
                emitMethodStub(cw, ownerInternal, e.getKey(), false, allStubs, neededInterfaceImpls);
            }
        }
        for (String parentIface : spec.interfaces) {
            StubSpec parentSpec = allStubs.get(parentIface);
            if (parentSpec != null && parentSpec.isInterface()) {
                emitInterfaceMethodsRecursive(
                        cw, parentSpec, ownerInternal, allStubs, neededInterfaceImpls, implemented, visitedIfaces);
            }
        }
    }

    private static List<StubSpec> topologicalOrder(Map<String, StubSpec> stubs) {
        List<StubSpec> ordered = new ArrayList<>(stubs.size());
        Set<String> visited = new HashSet<>(stubs.size() * 2);
        Set<String> visiting = new HashSet<>();
        for (StubSpec spec : stubs.values()) {
            visitTopo(spec, stubs, visiting, visited, ordered);
        }
        return ordered;
    }

    private static void visitTopo(
            StubSpec spec,
            Map<String, StubSpec> stubs,
            Set<String> visiting,
            Set<String> visited,
            List<StubSpec> ordered) {
        if (visited.contains(spec.internalName) || !visiting.add(spec.internalName)) {
            return;
        }
        StubSpec sup = stubs.get(spec.resolvedSuperName());
        if (sup != null) {
            visitTopo(sup, stubs, visiting, visited, ordered);
        }
        for (String iface : spec.interfaces) {
            StubSpec ifaceSpec = stubs.get(iface);
            if (ifaceSpec != null) {
                visitTopo(ifaceSpec, stubs, visiting, visited, ordered);
            }
        }
        visiting.remove(spec.internalName);
        visited.add(spec.internalName);
        ordered.add(spec);
    }

    public static void writeJar(Path jarPath, Map<String, byte[]> classBytes) throws IOException {
        Path parent = jarPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (JarOutputStream jos = new JarOutputStream(
                new BufferedOutputStream(Files.newOutputStream(jarPath), 65536))) {
            for (Map.Entry<String, byte[]> entry : classBytes.entrySet()) {
                jos.putNextEntry(new JarEntry(entry.getKey() + ".class"));
                jos.write(entry.getValue());
                jos.closeEntry();
            }
        }
    }

    private static Map<String, byte[]> readJarClasses(Path jarPath) throws IOException {
        Map<String, byte[]> classes = new LinkedHashMap<>();
        try (JarFile jar = new JarFile(jarPath.toFile())) {
            Enumeration<JarEntry> entries = jar.entries();
            while (entries.hasMoreElements()) {
                JarEntry entry = entries.nextElement();
                String name = entry.getName();
                if (name.endsWith(".class") && !entry.isDirectory()) {
                    try (InputStream in = jar.getInputStream(entry)) {
                        String internalName = name.substring(0, name.length() - ".class".length());
                        classes.put(internalName, in.readAllBytes());
                    }
                }
            }
        }
        return classes;
    }

    private static final class InMemoryClassLoader extends URLClassLoader {
        private final Map<String, byte[]> primary;
        private final Map<String, byte[]> secondary;

        InMemoryClassLoader(Map<String, byte[]> primary, Map<String, byte[]> secondary, ClassLoader parent) {
            super(new URL[0], parent);
            this.primary = primary;
            this.secondary = secondary;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            String internal = name.replace('.', '/');
            byte[] bytes = primary.get(internal);
            if (bytes == null) {
                bytes = secondary.get(internal);
            }
            if (bytes != null) {
                return defineClass(name, bytes, 0, bytes.length);
            }
            return super.findClass(name);
        }
    }

    private static final class ReferenceScannerVisitor extends ClassVisitor {
        private final Map<String, GameClassInfo> gameHierarchy;
        private final Map<String, StubSpec> stubs;
        private final ClassLoader runtimeLoader;
        private final Map<String, Boolean> runtimeCache;
        boolean touchedStub;

        ReferenceScannerVisitor(
                Map<String, GameClassInfo> gameHierarchy,
                Map<String, StubSpec> stubs,
                ClassLoader runtimeLoader,
                Map<String, Boolean> runtimeCache) {
            super(Opcodes.ASM9);
            this.gameHierarchy = gameHierarchy;
            this.stubs = stubs;
            this.runtimeLoader = runtimeLoader;
            this.runtimeCache = runtimeCache;
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            boolean isInterface = (access & Opcodes.ACC_INTERFACE) != 0;
            if (superName != null && !isInterface) {
                StubSpec sup = ensureStub(superName);
                if (sup != null) {
                    sup.mustBeClass = true;
                }
            }
            if (interfaces != null) {
                for (String iface : interfaces) {
                    StubSpec ifaceSpec = ensureStub(iface);
                    if (ifaceSpec != null) {
                        ifaceSpec.mustBeInterface = true;
                    }
                }
            }
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            registerTypesInDescriptor(descriptor);
            return null;
        }

        @Override
        public MethodVisitor visitMethod(
                int access, String name, String descriptor, String signature, String[] exceptions) {
            registerTypesInMethodDescriptor(descriptor);
            if (exceptions != null) {
                for (String ex : exceptions) {
                    StubSpec exSpec = ensureStub(ex);
                    if (exSpec != null) {
                        exSpec.mustBeClass = true;
                        exSpec.mustExtendThrowable = true;
                    }
                }
            }
            return new MethodScannerVisitor();
        }

        private final class MethodScannerVisitor extends MethodVisitor {
            MethodScannerVisitor() {
                super(Opcodes.ASM9);
            }

            @Override
            public void visitTypeInsn(int opcode, String type) {
                String internal = unwrapArrayElementType(type);
                if (internal == null) {
                    return;
                }
                StubSpec spec = ensureStub(internal);
                if (spec != null && opcode == Opcodes.NEW) {
                    spec.mustBeClass = true;
                }
            }

            @Override
            public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
                registerTypesInDescriptor(descriptor);
                String targetOwner = unwrapArrayElementType(owner);
                if (targetOwner == null) {
                    return;
                }
                boolean isStatic = (opcode == Opcodes.GETSTATIC || opcode == Opcodes.PUTSTATIC);
                String missingOwner = resolveMissingOwnerForMember(targetOwner, new MemberSig(name, descriptor), true);
                if (missingOwner == null) {
                    return;
                }
                StubSpec spec = ensureStub(missingOwner);
                if (spec != null) {
                    if (!isStatic) {
                        spec.mustBeClass = true;
                    }
                    spec.fields.putIfAbsent(new MemberSig(name, descriptor), isStatic);
                }
            }

            @Override
            public void visitMethodInsn(int opcode, String owner, String name, String descriptor, boolean isInterface) {
                registerTypesInMethodDescriptor(descriptor);
                if (owner != null && owner.startsWith("[")) {
                    String elem = unwrapArrayElementType(owner);
                    if (elem != null) {
                        ensureStub(elem);
                    }
                    return;
                }
                if (owner == null || owner.isEmpty()) {
                    return;
                }
                boolean isStatic = (opcode == Opcodes.INVOKESTATIC);
                boolean isCtor = "<init>".equals(name);
                MemberSig sig = new MemberSig(name, descriptor);

                String missingOwner = (opcode == Opcodes.INVOKEVIRTUAL)
                        ? resolveMissingOwnerForMember(owner, sig, false)
                        : (isPresent(owner) ? null : owner);
                if (missingOwner == null) {
                    return;
                }

                StubSpec spec = ensureStub(missingOwner);
                if (spec == null) {
                    return;
                }
                if (opcode == Opcodes.INVOKEINTERFACE || isInterface) {
                    spec.mustBeInterface = true;
                } else if (opcode == Opcodes.INVOKESPECIAL && isCtor) {
                    spec.mustBeClass = true;
                } else if (opcode == Opcodes.INVOKEVIRTUAL && !isObjectMethod(sig)) {
                    spec.mustBeClass = true;
                }
                if (!"<clinit>".equals(name)) {
                    spec.methods.putIfAbsent(sig, isStatic);
                }
            }

            @Override
            public void visitInvokeDynamicInsn(String name, String descriptor, Handle bsm, Object... bsmArgs) {
                registerTypesInMethodDescriptor(descriptor);
                if (bsm != null) {
                    ensureStub(unwrapArrayElementType(bsm.getOwner()));
                    registerTypesInMethodDescriptor(bsm.getDesc());
                }
                if (bsmArgs != null) {
                    for (Object arg : bsmArgs) {
                        if (arg instanceof Type t) {
                            registerAsmType(t);
                        } else if (arg instanceof Handle h) {
                            ensureStub(unwrapArrayElementType(h.getOwner()));
                            registerTypesInMethodDescriptor(h.getDesc());
                        }
                    }
                }
            }

            @Override
            public void visitLdcInsn(Object value) {
                if (value instanceof Type t) {
                    registerAsmType(t);
                }
            }

            @Override
            public void visitMultiANewArrayInsn(String descriptor, int numDimensions) {
                registerTypesInDescriptor(descriptor);
            }

            @Override
            public void visitTryCatchBlock(Label start, Label end, Label handler, String type) {
                if (type != null) {
                    StubSpec spec = ensureStub(type);
                    if (spec != null) {
                        spec.mustBeClass = true;
                        spec.mustExtendThrowable = true;
                    }
                }
            }
        }

        private String resolveMissingOwnerForMember(String owner, MemberSig sig, boolean isField) {
            String cur = owner;
            Set<String> seen = new HashSet<>();
            while (cur != null && seen.add(cur)) {
                GameClassInfo info = gameHierarchy.get(cur);
                if (info == null) {
                    return isPresent(cur) ? null : cur;
                }
                if (isField ? info.declaredFields.contains(sig) : info.declaredMethods.contains(sig)) {
                    return null;
                }
                cur = info.superName;
            }
            return null;
        }

        private void registerTypesInDescriptor(String descriptor) {
            if (descriptor != null) {
                registerAsmType(Type.getType(descriptor));
            }
        }

        private void registerTypesInMethodDescriptor(String methodDesc) {
            if (methodDesc == null) {
                return;
            }
            Type mt = Type.getMethodType(methodDesc);
            for (Type arg : mt.getArgumentTypes()) {
                registerAsmType(arg);
            }
            registerAsmType(mt.getReturnType());
        }

        private void registerAsmType(Type type) {
            if (type == null) {
                return;
            }
            if (type.getSort() == Type.METHOD) {
                for (Type arg : type.getArgumentTypes()) {
                    registerAsmType(arg);
                }
                registerAsmType(type.getReturnType());
                return;
            }
            Type elem = (type.getSort() == Type.ARRAY) ? type.getElementType() : type;
            if (elem.getSort() == Type.OBJECT) {
                ensureStub(elem.getInternalName());
            }
        }

        private StubSpec ensureStub(String internalName) {
            if (internalName == null || internalName.isEmpty() || isPresent(internalName)) {
                return null;
            }
            touchedStub = true;
            return stubs.computeIfAbsent(internalName, StubSpec::new);
        }

        private boolean isPresent(String internalName) {
            if (gameHierarchy.containsKey(internalName)) {
                return true;
            }
            return runtimeCache.computeIfAbsent(internalName, this::isOnRuntimeClasspath);
        }

        private boolean isOnRuntimeClasspath(String internalName) {
            if (internalName.startsWith("java/")) {
                return true;
            }
            if (runtimeLoader.getResource(internalName + ".class") != null) {
                return true;
            }
            try {
                Class.forName(internalName.replace('/', '.'), false, runtimeLoader);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }
    }

    private static Set<MemberSig> collectInheritedMethodsToSkip(
            String superName, ClassLoader loader, boolean isInterface, boolean isThrowable) {
        Set<MemberSig> skip = new HashSet<>();
        addObjectMethods(skip);
        if (isInterface) {
            return skip;
        }
        try {
            Class<?> cls = Class.forName(superName.replace('/', '.'), false, loader);
            for (Class<?> c = cls; c != null; c = c.getSuperclass()) {
                for (java.lang.reflect.Method m : c.getDeclaredMethods()) {
                    if (Modifier.isPublic(m.getModifiers()) || Modifier.isProtected(m.getModifiers())) {
                        if (Modifier.isFinal(m.getModifiers()) || isThrowable) {
                            skip.add(new MemberSig(m.getName(), Type.getMethodDescriptor(m)));
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
            // Fallback to Object methods only.
        }
        return skip;
    }

    private static void addObjectMethods(Set<MemberSig> set) {
        set.add(new MemberSig("toString", "()Ljava/lang/String;"));
        set.add(new MemberSig("hashCode", "()I"));
        set.add(new MemberSig("equals", "(Ljava/lang/Object;)Z"));
        set.add(new MemberSig("getClass", "()Ljava/lang/Class;"));
        set.add(new MemberSig("notify", "()V"));
        set.add(new MemberSig("notifyAll", "()V"));
        set.add(new MemberSig("wait", "()V"));
        set.add(new MemberSig("wait", "(J)V"));
        set.add(new MemberSig("wait", "(JI)V"));
        set.add(new MemberSig("clone", "()Ljava/lang/Object;"));
    }

    private static boolean isObjectMethod(MemberSig sig) {
        return ("toString".equals(sig.name) && "()Ljava/lang/String;".equals(sig.descriptor))
                || ("hashCode".equals(sig.name) && "()I".equals(sig.descriptor))
                || ("equals".equals(sig.name) && "(Ljava/lang/Object;)Z".equals(sig.descriptor))
                || ("getClass".equals(sig.name) && "()Ljava/lang/Class;".equals(sig.descriptor))
                || ("notify".equals(sig.name) && "()V".equals(sig.descriptor))
                || ("notifyAll".equals(sig.name) && "()V".equals(sig.descriptor))
                || ("wait".equals(sig.name) && ("()V".equals(sig.descriptor)
                        || "(J)V".equals(sig.descriptor)
                        || "(JI)V".equals(sig.descriptor)));
    }

    private static boolean looksLikeThrowableName(String internalName) {
        int slash = internalName.lastIndexOf('/');
        String simple = slash >= 0 ? internalName.substring(slash + 1) : internalName;
        return simple.endsWith("Exception") || simple.endsWith("Error") || simple.endsWith("Throwable");
    }

    private static byte[] emitStubClass(
            StubSpec spec,
            boolean isInterface,
            String superName,
            Map<String, StubSpec> allStubs,
            Set<String> neededInterfaceImpls,
            Set<MemberSig> inheritedMethodsToSkip,
            int[] outCounts) {

        ClassWriter cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS);
        int classAccess = isInterface
                ? (Opcodes.ACC_PUBLIC | Opcodes.ACC_INTERFACE | Opcodes.ACC_ABSTRACT)
                : Opcodes.ACC_PUBLIC;
        String[] ifaces = spec.interfaces.isEmpty() ? null : spec.interfaces.toArray(String[]::new);
        cw.visit(Opcodes.V1_8, classAccess, spec.internalName, null, superName, ifaces);

        // Emit fields.
        List<MemberSig> staticInitFields = new ArrayList<>();
        for (Map.Entry<MemberSig, Boolean> e : spec.fields.entrySet()) {
            MemberSig fsig = e.getKey();
            boolean isStatic = e.getValue() || isInterface;
            int fAccess = Opcodes.ACC_PUBLIC | (isStatic ? Opcodes.ACC_STATIC : 0)
                    | (isInterface ? Opcodes.ACC_FINAL : 0);
            Object defaultConstant = isStatic ? constantValueForField(fsig.descriptor) : null;
            cw.visitField(fAccess, fsig.name, fsig.descriptor, null, defaultConstant).visitEnd();
            outCounts[1]++;
            if (isStatic && defaultConstant == null && needsStaticInit(fsig.descriptor, allStubs, neededInterfaceImpls)) {
                staticInitFields.add(fsig);
            }
        }

        if (!staticInitFields.isEmpty()) {
            MethodVisitor clinit = cw.visitMethod(Opcodes.ACC_STATIC, "<clinit>", "()V", null, null);
            clinit.visitCode();
            for (MemberSig fsig : staticInitFields) {
                emitDefaultValue(clinit, fsig.descriptor, false, allStubs, neededInterfaceImpls);
                clinit.visitFieldInsn(Opcodes.PUTSTATIC, spec.internalName, fsig.name, fsig.descriptor);
            }
            clinit.visitInsn(Opcodes.RETURN);
            clinit.visitMaxs(0, 0);
            clinit.visitEnd();
        }

        boolean emittedNoArgCtor = false;
        if (!isInterface) {
            for (Map.Entry<MemberSig, Boolean> e : spec.methods.entrySet()) {
                MemberSig msig = e.getKey();
                boolean isStatic = e.getValue();
                if ("<init>".equals(msig.name)) {
                    emitConstructor(cw, superName, msig.descriptor);
                    outCounts[0]++;
                    if ("()V".equals(msig.descriptor)) {
                        emittedNoArgCtor = true;
                    }
                    continue;
                }
                if (!isStatic && inheritedMethodsToSkip.contains(msig)) {
                    continue;
                }
                emitMethodStub(cw, spec.internalName, msig, isStatic, allStubs, neededInterfaceImpls);
                outCounts[0]++;
            }
            if (!emittedNoArgCtor) {
                emitConstructor(cw, superName, "()V");
                outCounts[0]++;
            }
        } else {
            for (Map.Entry<MemberSig, Boolean> e : spec.methods.entrySet()) {
                MemberSig msig = e.getKey();
                boolean isStatic = e.getValue();
                if ("<init>".equals(msig.name)) {
                    continue;
                }
                if (isStatic) {
                    emitMethodStub(cw, spec.internalName, msig, true, allStubs, neededInterfaceImpls);
                } else {
                    if (inheritedMethodsToSkip.contains(msig)) {
                        continue;
                    }
                    MethodVisitor mv = cw.visitMethod(
                            Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT,
                            msig.name,
                            msig.descriptor,
                            null,
                            null);
                    mv.visitEnd();
                }
                outCounts[0]++;
            }
        }

        cw.visitEnd();
        return cw.toByteArray();
    }

    private static void emitConstructor(ClassWriter cw, String superName, String descriptor) {
        MethodVisitor mv = cw.visitMethod(Opcodes.ACC_PUBLIC, "<init>", descriptor, null, null);
        mv.visitCode();
        mv.visitVarInsn(Opcodes.ALOAD, 0);
        mv.visitMethodInsn(Opcodes.INVOKESPECIAL, superName, "<init>", "()V", false);
        mv.visitInsn(Opcodes.RETURN);
        mv.visitMaxs(0, 0);
        mv.visitEnd();
    }

    private static void emitMethodStub(
            ClassWriter cw,
            String ownerInternal,
            MemberSig msig,
            boolean isStatic,
            Map<String, StubSpec> allStubs,
            Set<String> neededInterfaceImpls) {
        int access = Opcodes.ACC_PUBLIC | (isStatic ? Opcodes.ACC_STATIC : 0);
        MethodVisitor mv = cw.visitMethod(access, msig.name, msig.descriptor, null, null);
        mv.visitCode();
        Type returnType = Type.getReturnType(msig.descriptor);
        if (returnType.getSort() == Type.VOID) {
            mv.visitInsn(Opcodes.RETURN);
        } else {
            boolean fluentSelf = !isStatic
                    && returnType.getSort() == Type.OBJECT
                    && ownerInternal.equals(returnType.getInternalName());
            emitDefaultValue(mv, returnType.getDescriptor(), fluentSelf, allStubs, neededInterfaceImpls);
            mv.visitInsn(returnType.getOpcode(Opcodes.IRETURN));
        }
        mv.visitMaxs(0, 0);
        mv.visitEnd();
    }

    private static Object constantValueForField(String desc) {
        if ("Ljava/lang/String;".equals(desc)) {
            return "";
        }
        return null;
    }

    private static boolean needsStaticInit(
            String desc, Map<String, StubSpec> allStubs, Set<String> neededInterfaceImpls) {
        if ("Ljava/util/List;".equals(desc)
                || "Ljava/util/Collection;".equals(desc)
                || "Ljava/util/Set;".equals(desc)
                || "Ljava/util/Map;".equals(desc)) {
            return true;
        }
        Type t = Type.getType(desc);
        if (t.getSort() == Type.OBJECT) {
            String internal = t.getInternalName();
            return canInstantiateConcreteStub(internal, allStubs) || neededInterfaceImpls.contains(internal);
        }
        return false;
    }

    private static void emitDefaultValue(
            MethodVisitor mv,
            String desc,
            boolean fluentSelf,
            Map<String, StubSpec> allStubs,
            Set<String> neededInterfaceImpls) {
        Type t = Type.getType(desc);
        switch (t.getSort()) {
            case Type.BOOLEAN, Type.BYTE, Type.CHAR, Type.SHORT, Type.INT -> mv.visitInsn(Opcodes.ICONST_0);
            case Type.LONG -> mv.visitInsn(Opcodes.LCONST_0);
            case Type.FLOAT -> mv.visitInsn(Opcodes.FCONST_0);
            case Type.DOUBLE -> mv.visitInsn(Opcodes.DCONST_0);
            case Type.ARRAY -> mv.visitInsn(Opcodes.ACONST_NULL);
            case Type.OBJECT -> {
                String internal = t.getInternalName();
                if (fluentSelf) {
                    mv.visitVarInsn(Opcodes.ALOAD, 0);
                } else if ("java/lang/String".equals(internal)) {
                    mv.visitLdcInsn("");
                } else if ("java/util/List".equals(internal) || "java/util/Collection".equals(internal)) {
                    mv.visitMethodInsn(
                            Opcodes.INVOKESTATIC, "java/util/Collections", "emptyList", "()Ljava/util/List;", false);
                } else if ("java/util/Set".equals(internal)) {
                    mv.visitMethodInsn(
                            Opcodes.INVOKESTATIC, "java/util/Collections", "emptySet", "()Ljava/util/Set;", false);
                } else if ("java/util/Map".equals(internal)) {
                    mv.visitMethodInsn(
                            Opcodes.INVOKESTATIC, "java/util/Collections", "emptyMap", "()Ljava/util/Map;", false);
                } else if (canInstantiateConcreteStub(internal, allStubs)) {
                    mv.visitTypeInsn(Opcodes.NEW, internal);
                    mv.visitInsn(Opcodes.DUP);
                    mv.visitMethodInsn(Opcodes.INVOKESPECIAL, internal, "<init>", "()V", false);
                } else if (neededInterfaceImpls.contains(internal)) {
                    String impl = ifaceImplName(internal);
                    mv.visitTypeInsn(Opcodes.NEW, impl);
                    mv.visitInsn(Opcodes.DUP);
                    mv.visitMethodInsn(Opcodes.INVOKESPECIAL, impl, "<init>", "()V", false);
                } else {
                    mv.visitInsn(Opcodes.ACONST_NULL);
                }
            }
            default -> mv.visitInsn(Opcodes.ACONST_NULL);
        }
    }

    private static boolean canInstantiateConcreteStub(String internalName, Map<String, StubSpec> allStubs) {
        StubSpec spec = allStubs.get(internalName);
        return spec != null && !spec.isInterface() && !spec.mustExtendThrowable;
    }

    private static String unwrapArrayElementType(String typeOrInternal) {
        if (typeOrInternal == null || typeOrInternal.isEmpty()) {
            return null;
        }
        if (typeOrInternal.charAt(0) == '[') {
            Type t = Type.getType(typeOrInternal);
            Type elem = t.getElementType();
            return elem.getSort() == Type.OBJECT ? elem.getInternalName() : null;
        }
        return typeOrInternal;
    }
}
