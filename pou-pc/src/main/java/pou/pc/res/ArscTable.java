package pou.pc.res;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Complete zero-dependency parser and resolver for Android {@code resources.arsc}.
 * Supports UTF-8 and UTF-16 string pools, standard {@code ResTable_type} entries as well as
 * {@code FLAG_SPARSE (0x01)}, {@code FLAG_OFFSET16 (0x02)}, and {@code FLAG_COMPACT (0x08)},
 * locale/density/qualifier matching, {@code TYPE_REFERENCE} chain resolution, and bag/map entries.
 */
public final class ArscTable {
    public static final int CHUNK_TABLE = 0x0002;
    public static final int CHUNK_PACKAGE = 0x0200;
    public static final int CHUNK_TYPE = 0x0201;
    public static final int CHUNK_TYPE_SPEC = 0x0202;

    public static final int TYPE_FLAG_SPARSE = 0x01;
    public static final int TYPE_FLAG_OFFSET16 = 0x02;
    public static final int TYPE_FLAG_COMPACT = 0x08;

    public static final int ENTRY_FLAG_COMPLEX = 0x0001;
    public static final int ENTRY_FLAG_PUBLIC = 0x0002;
    public static final int ENTRY_FLAG_WEAK = 0x0004;
    public static final int ENTRY_FLAG_COMPACT = 0x0008;

    public static final int DEFAULT_TARGET_DENSITY = 480;
    private static final int DEFAULT_TARGET_SDK = 37;
    private static final int DEFAULT_SMALLEST_SW_DP = 360;
    private static final int DEFAULT_SW_DP = 360;
    private static final int DEFAULT_SH_DP = 640;
    private static final int MAX_REFERENCE_DEPTH = 20;

    /** Bag item inside a complex ({@code FLAG_COMPLEX}) entry. */
    public record BagItem(int name, ResValue value) {}

    private record ResolvedEntry(
            ArscTable ownerTable,
            int resourceId,
            ResConfig config,
            boolean isComplex,
            int parentRef,
            ResValue simpleValue,
            List<BagItem> bagItems) {}

    private static final class TypeChunk {
        final int chunkPos;
        final int headerSize;
        final int flags;
        final int entryCount;
        final int entriesStart;
        final ResConfig config;

        TypeChunk(int chunkPos, int headerSize, int flags, int entryCount, int entriesStart, ResConfig config) {
            this.chunkPos = chunkPos;
            this.headerSize = headerSize;
            this.flags = flags;
            this.entryCount = entryCount;
            this.entriesStart = entriesStart;
            this.config = config;
        }
    }

    private static final class TypeBucket {
        final int typeId;
        final String typeName;
        final List<TypeChunk> chunks = new ArrayList<>();
        int[] entryKeyIndices = new int[0];
        final Map<String, Integer> entryNameToId = new HashMap<>();

        TypeBucket(int typeId, String typeName) {
            this.typeId = typeId;
            this.typeName = typeName;
        }

        void ensureCapacity(int size) {
            if (size > entryKeyIndices.length) {
                int oldLen = entryKeyIndices.length;
                int newLen = Math.max(size, oldLen * 2);
                entryKeyIndices = Arrays.copyOf(entryKeyIndices, newLen);
                Arrays.fill(entryKeyIndices, oldLen, newLen, -1);
            }
        }
    }

    private static final class PackageBucket {
        final int packageId;
        final String packageName;
        final StringPool typeStrings;
        final StringPool keyStrings;
        final int typeIdOffset;
        final Map<Integer, TypeBucket> typesById = new LinkedHashMap<>();
        final Map<String, TypeBucket> typesByName = new LinkedHashMap<>();

        PackageBucket(int packageId, String packageName, StringPool typeStrings, StringPool keyStrings, int typeIdOffset) {
            this.packageId = packageId;
            this.packageName = packageName;
            this.typeStrings = typeStrings;
            this.keyStrings = keyStrings;
            this.typeIdOffset = typeIdOffset;
        }

        TypeBucket getOrCreateType(int typeId) {
            return typesById.computeIfAbsent(typeId, tid -> {
                String name = resolveTypeName(tid);
                TypeBucket bucket = new TypeBucket(tid, name);
                typesByName.put(name, bucket);
                return bucket;
            });
        }

        private String resolveTypeName(int typeId) {
            int idx = typeId - 1 - typeIdOffset;
            String name = typeStrings != null ? typeStrings.getOrNull(idx) : null;
            if (name == null && typeStrings != null) {
                name = typeStrings.getOrNull(typeId - 1);
            }
            return name != null ? name : ("type" + typeId);
        }
    }

    private final ByteBuffer buf;
    private final StringPool globalStrings;
    private final Map<Integer, PackageBucket> packagesById = new LinkedHashMap<>();
    private final Map<String, PackageBucket> packagesByName = new LinkedHashMap<>();
    private final PackageBucket primaryPackage;
    private final List<ArscTable> linkedTables = new ArrayList<>();

    private ArscTable(
            ByteBuffer buf,
            StringPool globalStrings,
            List<PackageBucket> packages) {
        this.buf = buf;
        this.globalStrings = globalStrings;
        for (PackageBucket pkg : packages) {
            packagesById.put(pkg.packageId, pkg);
            packagesByName.put(pkg.packageName, pkg);
        }
        this.primaryPackage = packages.isEmpty() ? null : packages.get(0);
    }

    public static ArscTable fromApk(Path apkPath) throws IOException {
        try (ZipFile zip = new ZipFile(apkPath.toFile())) {
            return fromZip(zip);
        }
    }

    public static ArscTable fromZip(ZipFile zip) throws IOException {
        ZipEntry entry = zip.getEntry("resources.arsc");
        if (entry == null) {
            throw new IOException("APK does not contain resources.arsc");
        }
        try (InputStream is = zip.getInputStream(entry)) {
            return parse(is.readAllBytes());
        }
    }

    public static ArscTable parse(InputStream in) throws IOException {
        return parse(in.readAllBytes());
    }

    /** Parses raw {@code resources.arsc} bytes into an {@link ArscTable}. */
    public static ArscTable parse(byte[] data) {
        if (data == null || data.length < 12) {
            throw new IllegalArgumentException("Invalid resources.arsc buffer");
        }
        ByteBuffer buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        int type = buf.getShort(0) & 0xFFFF;
        int headerSize = buf.getShort(2) & 0xFFFF;
        int size = buf.getInt(4);
        if (type != CHUNK_TABLE) {
            throw new IllegalArgumentException(String.format("Expected ResTable 0x0002, got 0x%04x", type));
        }
        int limit = Math.min(size, data.length);

        StringPool globalStrings = null;
        List<PackageBucket> packages = new ArrayList<>();

        int pos = headerSize;
        while (pos + 8 <= limit) {
            int chunkType = buf.getShort(pos) & 0xFFFF;
            int chunkSize = buf.getInt(pos + 4);
            if (chunkSize < 8 || pos + chunkSize > limit) {
                throw new IllegalArgumentException(
                        String.format("Invalid top chunk size %d at %d (limit %d)", chunkSize, pos, limit));
            }
            if (chunkType == StringPool.CHUNK_TYPE && globalStrings == null) {
                globalStrings = StringPool.parse(buf, pos);
            } else if (chunkType == CHUNK_PACKAGE) {
                packages.add(parsePackage(buf, pos, pos + chunkSize));
            }
            pos += chunkSize;
        }
        if (globalStrings == null) {
            throw new IllegalStateException("resources.arsc missing global StringPool");
        }
        return new ArscTable(buf, globalStrings, packages);
    }

    private static PackageBucket parsePackage(ByteBuffer buf, int pkgStart, int pkgEnd) {
        int headerSize = buf.getShort(pkgStart + 2) & 0xFFFF;
        int pkgId = buf.getInt(pkgStart + 8);
        String pkgName = readUtf16Z(buf, pkgStart + 12, 256);
        int typeStringsOff = buf.getInt(pkgStart + 268);
        int keyStringsOff = buf.getInt(pkgStart + 276);
        int typeIdOffset = headerSize >= 288 ? buf.getInt(pkgStart + 284) : 0;

        StringPool typeStrings = typeStringsOff > 0 ? StringPool.parse(buf, pkgStart + typeStringsOff) : null;
        StringPool keyStrings = keyStringsOff > 0 ? StringPool.parse(buf, pkgStart + keyStringsOff) : null;
        PackageBucket pkg = new PackageBucket(pkgId, pkgName, typeStrings, keyStrings, typeIdOffset);

        int pos = pkgStart + headerSize;
        while (pos + 8 <= pkgEnd) {
            int chunkType = buf.getShort(pos) & 0xFFFF;
            int chunkHeaderSize = buf.getShort(pos + 2) & 0xFFFF;
            int chunkSize = buf.getInt(pos + 4);
            if (chunkSize < 8 || pos + chunkSize > pkgEnd) {
                throw new IllegalArgumentException(
                        String.format("Invalid package chunk size %d at %d", chunkSize, pos));
            }
            if (chunkType == CHUNK_TYPE_SPEC) {
                int typeId = buf.get(pos + 8) & 0xFF;
                int entryCount = buf.getInt(pos + 12);
                pkg.getOrCreateType(typeId).ensureCapacity(entryCount);
            } else if (chunkType == CHUNK_TYPE) {
                int typeId = buf.get(pos + 8) & 0xFF;
                int flags = buf.get(pos + 9) & 0xFF;
                int entryCount = buf.getInt(pos + 12);
                int entriesStart = buf.getInt(pos + 16);
                ResConfig config = ResConfig.parse(buf, pos + 20);

                TypeBucket typeBucket = pkg.getOrCreateType(typeId);
                TypeChunk typeChunk = new TypeChunk(pos, chunkHeaderSize, flags, entryCount, entriesStart, config);
                typeBucket.chunks.add(typeChunk);
                indexChunkEntryNames(buf, pkg, typeBucket, typeChunk);
            }
            pos += chunkSize;
        }
        return pkg;
    }

    private static void indexChunkEntryNames(
            ByteBuffer buf, PackageBucket pkg, TypeBucket typeBucket, TypeChunk chunk) {
        boolean isSparse = (chunk.flags & TYPE_FLAG_SPARSE) != 0;
        boolean isOffset16 = (chunk.flags & TYPE_FLAG_OFFSET16) != 0;
        boolean isTypeCompact = (chunk.flags & TYPE_FLAG_COMPACT) != 0;
        int offsetsBase = chunk.chunkPos + chunk.headerSize;
        int entriesBase = chunk.chunkPos + chunk.entriesStart;

        if (!isSparse) {
            typeBucket.ensureCapacity(chunk.entryCount);
        }

        for (int i = 0; i < chunk.entryCount; i++) {
            int entryId;
            int entryOff;
            if (isSparse) {
                entryId = buf.getShort(offsetsBase + i * 4) & 0xFFFF;
                int off16 = buf.getShort(offsetsBase + i * 4 + 2) & 0xFFFF;
                entryOff = off16 * 4;
                typeBucket.ensureCapacity(entryId + 1);
            } else if (isOffset16) {
                entryId = i;
                int off16 = buf.getShort(offsetsBase + i * 2) & 0xFFFF;
                if (off16 == 0xFFFF) continue;
                entryOff = off16 * 4;
            } else {
                entryId = i;
                entryOff = buf.getInt(offsetsBase + i * 4);
                if (entryOff == -1) continue;
            }

            if (typeBucket.entryKeyIndices[entryId] != -1) {
                continue;
            }
            int absEntry = entriesBase + entryOff;
            int firstWord = buf.getShort(absEntry) & 0xFFFF;
            int flags = buf.getShort(absEntry + 2) & 0xFFFF;
            boolean compact = isTypeCompact || (flags & ENTRY_FLAG_COMPACT) != 0;
            int keyIdx = compact ? firstWord : buf.getInt(absEntry + 4);
            typeBucket.entryKeyIndices[entryId] = keyIdx;

            String keyName = pkg.keyStrings != null ? pkg.keyStrings.getOrNull(keyIdx) : null;
            if (keyName != null) {
                int resId = (pkg.packageId << 24) | (typeBucket.typeId << 16) | entryId;
                typeBucket.entryNameToId.putIfAbsent(keyName, resId);
            }
        }
    }

    private static String readUtf16Z(ByteBuffer buf, int offset, int maxBytes) {
        byte[] bytes = new byte[maxBytes];
        for (int i = 0; i < maxBytes; i++) {
            bytes[i] = buf.get(offset + i);
        }
        String raw = new String(bytes, StandardCharsets.UTF_16LE);
        int nul = raw.indexOf('\0');
        return nul >= 0 ? raw.substring(0, nul) : raw;
    }

    /** Attaches an auxiliary ARSC table (e.g. framework resources) for cross-package reference resolution. */
    public void linkTable(ArscTable externalTable) {
        if (externalTable != null && externalTable != this && !linkedTables.contains(externalTable)) {
            linkedTables.add(externalTable);
        }
    }

    public StringPool getGlobalStringPool() {
        return globalStrings;
    }

    public String getPackageName() {
        return primaryPackage != null ? primaryPackage.packageName : null;
    }

    public List<String> getTypeNames() {
        if (primaryPackage == null) {
            return Collections.emptyList();
        }
        List<String> names = new ArrayList<>();
        for (TypeBucket tb : primaryPackage.typesById.values()) {
            names.add(tb.typeName);
        }
        return names;
    }

    public Set<Locale> getAvailableLocales() {
        Set<Locale> locales = new LinkedHashSet<>();
        for (PackageBucket pkg : packagesById.values()) {
            for (TypeBucket tb : pkg.typesById.values()) {
                for (TypeChunk tc : tb.chunks) {
                    if (tc.config.hasLocale()) {
                        locales.add(tc.config.toLocale());
                    }
                }
            }
        }
        return locales;
    }

    public List<Integer> getAllResourceIds() {
        List<Integer> ids = new ArrayList<>();
        for (PackageBucket pkg : packagesById.values()) {
            for (TypeBucket tb : pkg.typesById.values()) {
                addTypeResourceIds(pkg.packageId, tb, ids);
            }
        }
        return ids;
    }

    public List<Integer> getResourceIdsByType(String typeName) {
        if (primaryPackage == null || typeName == null) {
            return Collections.emptyList();
        }
        TypeBucket tb = primaryPackage.typesByName.get(typeName);
        if (tb == null) {
            return Collections.emptyList();
        }
        List<Integer> ids = new ArrayList<>();
        addTypeResourceIds(primaryPackage.packageId, tb, ids);
        return ids;
    }

    private static void addTypeResourceIds(int pkgId, TypeBucket tb, List<Integer> out) {
        for (int i = 0; i < tb.entryKeyIndices.length; i++) {
            if (tb.entryKeyIndices[i] != -1) {
                out.add((pkgId << 24) | (tb.typeId << 16) | i);
            }
        }
    }

    // --- Name / Identifier Lookup ---

    /**
     * Resolves a resource name to its 32-bit ID ({@code 0xPPTTNNNN}), matching Android's
     * {@code Resources.getIdentifier(name, defType, defPackage)}. Supports {@code "pkg:type/entry"},
     * {@code "type/entry"}, or {@code "entry"} with {@code defType}/{@code defPackage}.
     * Returns {@code 0} if not found.
     */
    public int getIdentifier(String name, String defType, String defPackage) {
        if (name == null || name.isEmpty()) {
            return 0;
        }
        String pkgName = defPackage;
        String typeName = defType;
        String entryName = name;

        int colon = entryName.indexOf(':');
        if (colon >= 0) {
            pkgName = entryName.substring(0, colon);
            entryName = entryName.substring(colon + 1);
        }
        int slash = entryName.indexOf('/');
        if (slash >= 0) {
            typeName = entryName.substring(0, slash);
            entryName = entryName.substring(slash + 1);
        }
        if (typeName == null || typeName.isEmpty() || entryName.isEmpty()) {
            return 0;
        }

        PackageBucket pkg = (pkgName != null && !pkgName.isEmpty())
                ? findPackageByName(pkgName)
                : primaryPackage;
        if (pkg != null) {
            TypeBucket tb = pkg.typesByName.get(typeName);
            if (tb != null) {
                Integer id = tb.entryNameToId.get(entryName);
                if (id != null) {
                    return id;
                }
            }
        }
        for (ArscTable ext : linkedTables) {
            int found = ext.getIdentifier(entryName, typeName, pkgName);
            if (found != 0) {
                return found;
            }
        }
        return 0;
    }

    public String getResourceEntryName(int id) {
        PackageBucket pkg = findPackageById((id >>> 24) & 0xFF);
        if (pkg != null) {
            int typeId = (id >>> 16) & 0xFF;
            int entryId = id & 0xFFFF;
            TypeBucket tb = pkg.typesById.get(typeId);
            if (tb != null && entryId < tb.entryKeyIndices.length) {
                int keyIdx = tb.entryKeyIndices[entryId];
                if (keyIdx >= 0 && pkg.keyStrings != null) {
                    return pkg.keyStrings.getOrNull(keyIdx);
                }
            }
        }
        for (ArscTable ext : linkedTables) {
            String s = ext.getResourceEntryName(id);
            if (s != null) return s;
        }
        return null;
    }

    public String getResourceTypeName(int id) {
        PackageBucket pkg = findPackageById((id >>> 24) & 0xFF);
        if (pkg != null) {
            TypeBucket tb = pkg.typesById.get((id >>> 16) & 0xFF);
            if (tb != null) {
                return tb.typeName;
            }
        }
        for (ArscTable ext : linkedTables) {
            String s = ext.getResourceTypeName(id);
            if (s != null) return s;
        }
        return null;
    }

    public String getResourcePackageName(int id) {
        PackageBucket pkg = findPackageById((id >>> 24) & 0xFF);
        if (pkg != null) {
            return pkg.packageName;
        }
        for (ArscTable ext : linkedTables) {
            String s = ext.getResourcePackageName(id);
            if (s != null) return s;
        }
        return null;
    }

    /** Returns {@code "package:type/entry"} for {@code id}, or {@code null} if unknown. */
    public String getResourceName(int id) {
        String pkg = getResourcePackageName(id);
        String type = getResourceTypeName(id);
        String entry = getResourceEntryName(id);
        if (pkg == null || type == null || entry == null) {
            return null;
        }
        return pkg + ":" + type + "/" + entry;
    }

    // --- Typed Value Getters ---

    public String getString(int id) {
        return getString(id, Locale.ROOT);
    }

    /**
     * Resolves a string resource for {@code locale} (e.g. {@code pt-BR -> pt -> default}),
     * following {@code TYPE_REFERENCE} chains.
     */
    public String getString(int id, Locale locale) {
        ResolvedEntry resolved = resolveFinalEntry(id, locale, DEFAULT_TARGET_DENSITY);
        if (resolved == null || resolved.isComplex || resolved.simpleValue == null) {
            return null;
        }
        ResValue v = resolved.simpleValue;
        if (v.isNull() || v.isReference()) {
            return null;
        }
        if (v.isString()) {
            return resolved.ownerTable.globalStrings.getOrNull(v.data());
        }
        return v.format(resolved.ownerTable.globalStrings);
    }

    /**
     * Returns the APK zip entry path (e.g. {@code "res/0R.mp3"} or {@code "res/FS.png"})
     * for a {@code raw}, {@code drawable}, {@code mipmap}, {@code layout}, {@code xml}, {@code anim},
     * {@code animator}, {@code interpolator}, or {@code color} selector resource, or {@code null}
     * if the resource does not resolve to a file path string.
     */
    public String getFilePath(int id) {
        return getFilePath(id, Locale.ROOT, DEFAULT_TARGET_DENSITY);
    }

    public String getFilePath(int id, Locale locale, int targetDensity) {
        ResolvedEntry resolved = resolveFinalEntry(id, locale, targetDensity);
        if (resolved == null || resolved.isComplex || resolved.simpleValue == null) {
            return null;
        }
        ResValue v = resolved.simpleValue;
        if (!v.isString()) {
            return null;
        }
        return resolved.ownerTable.globalStrings.getOrNull(v.data());
    }

    public int getColor(int id) {
        return getColor(id, Locale.ROOT);
    }

    public int getColor(int id, Locale locale) {
        ResolvedEntry resolved = resolveFinalEntry(id, locale, DEFAULT_TARGET_DENSITY);
        ResValue v = requireSimpleValue(id, resolved, "color");
        if (v.isColor()) {
            return v.toArgbColor();
        }
        if (v.isReference()) {
            throw new IllegalStateException(
                    String.format("Unresolved external color reference 0x%08x for 0x%08x", v.data(), id));
        }
        throw new IllegalStateException(
                String.format("Resource 0x%08x is not a color (type=0x%02x, val=%s)",
                        id, v.dataType(), v.format(resolved.ownerTable.globalStrings)));
    }

    public int getInteger(int id) {
        return getInteger(id, Locale.ROOT);
    }

    public int getInteger(int id, Locale locale) {
        ResolvedEntry resolved = resolveFinalEntry(id, locale, DEFAULT_TARGET_DENSITY);
        ResValue v = requireSimpleValue(id, resolved, "integer");
        if (v.isInteger()) {
            return v.data();
        }
        throw new IllegalStateException(
                String.format("Resource 0x%08x is not an integer (type=0x%02x)", id, v.dataType()));
    }

    public boolean getBoolean(int id) {
        return getBoolean(id, Locale.ROOT);
    }

    public boolean getBoolean(int id, Locale locale) {
        ResolvedEntry resolved = resolveFinalEntry(id, locale, DEFAULT_TARGET_DENSITY);
        ResValue v = requireSimpleValue(id, resolved, "bool");
        if (v.isBoolean() || v.isInteger()) {
            return v.data() != 0;
        }
        throw new IllegalStateException(
                String.format("Resource 0x%08x is not a boolean (type=0x%02x)", id, v.dataType()));
    }

    public float getDimension(int id, float density, float scaledDensity) {
        return getDimension(id, Locale.ROOT, density, scaledDensity);
    }

    public float getDimension(int id, Locale locale, float density, float scaledDensity) {
        ResolvedEntry resolved = resolveFinalEntry(id, locale, DEFAULT_TARGET_DENSITY);
        ResValue v = requireSimpleValue(id, resolved, "dimen");
        return v.toDimensionPixels(density, scaledDensity);
    }

    public String[] getStringArray(int id) {
        return getStringArray(id, Locale.ROOT);
    }

    public String[] getStringArray(int id, Locale locale) {
        BagResolution bag = resolveBagItems(id, locale, DEFAULT_TARGET_DENSITY);
        String[] result = new String[bag.items.size()];
        for (int i = 0; i < bag.items.size(); i++) {
            ResValue rawVal = bag.items.get(i).value();
            result[i] = resolveBagValueToString(bag.owner, rawVal, locale);
        }
        return result;
    }

    public int[] getIntArray(int id) {
        return getIntArray(id, Locale.ROOT);
    }

    public int[] getIntArray(int id, Locale locale) {
        BagResolution bag = resolveBagItems(id, locale, DEFAULT_TARGET_DENSITY);
        int[] result = new int[bag.items.size()];
        for (int i = 0; i < bag.items.size(); i++) {
            ResValue rawVal = bag.items.get(i).value();
            result[i] = resolveBagValueToInt(bag.owner, rawVal, locale, id);
        }
        return result;
    }

    public Optional<ResValue> resolveValue(int id, Locale locale) {
        return resolveValue(id, locale, DEFAULT_TARGET_DENSITY);
    }

    public Optional<ResValue> resolveValue(int id, Locale locale, int targetDensity) {
        ResolvedEntry resolved = resolveFinalEntry(id, locale, targetDensity);
        if (resolved == null || resolved.isComplex || resolved.simpleValue == null) {
            return Optional.empty();
        }
        return Optional.of(resolved.simpleValue);
    }

    public List<BagItem> getBagEntries(int id, Locale locale) {
        return resolveBagItems(id, locale, DEFAULT_TARGET_DENSITY).items;
    }

    // --- Internal Entry & Reference Resolution ---

    private record BagResolution(ArscTable owner, List<BagItem> items) {}

    private String resolveBagValueToString(ArscTable owner, ResValue val, Locale locale) {
        if (val.isReference() && val.data() != 0) {
            String s = getString(val.data(), locale);
            if (s != null) {
                return s;
            }
        }
        if (val.isString()) {
            return owner.globalStrings.getOrNull(val.data());
        }
        return val.format(owner.globalStrings);
    }

    private int resolveBagValueToInt(ArscTable owner, ResValue val, Locale locale, int arrayId) {
        ResValue cur = val;
        ArscTable curOwner = owner;
        if (cur.isReference() && cur.data() != 0) {
            ResolvedEntry resolved = resolveFinalEntry(cur.data(), locale, DEFAULT_TARGET_DENSITY);
            if (resolved != null && !resolved.isComplex && resolved.simpleValue != null) {
                cur = resolved.simpleValue;
                curOwner = resolved.ownerTable;
            }
        }
        if (cur.isInteger() || cur.isBoolean()) {
            return cur.data();
        }
        if (cur.isColor()) {
            return cur.toArgbColor();
        }
        throw new IllegalStateException(
                String.format("Non-integer item in array 0x%08x (type=0x%02x, val=%s)",
                        arrayId, cur.dataType(), cur.format(curOwner.globalStrings)));
    }

    private BagResolution resolveBagItems(int id, Locale locale, int targetDensity) {
        ResolvedEntry entry = resolveFinalEntry(id, locale, targetDensity);
        if (entry == null) {
            throw new IllegalArgumentException(String.format("Resource 0x%08x not found", id));
        }
        if (!entry.isComplex) {
            throw new IllegalStateException(String.format("Resource 0x%08x is not a bag/array entry", id));
        }

        // Merge inherited parent bag entries if parentRef != 0
        Map<Integer, BagItem> merged = new LinkedHashMap<>();
        if (entry.parentRef != 0) {
            Set<Integer> visited = new HashSet<>();
            visited.add(id);
            collectParentBagItems(entry.parentRef, locale, targetDensity, visited, merged);
        }
        for (BagItem item : entry.bagItems) {
            merged.put(item.name(), item);
        }
        List<BagItem> sorted = new ArrayList<>(merged.values());
        // Sort by unsigned 32-bit name so 0x01000000+i / 0x02000000+i stay in ascending index order
        sorted.sort((a, b) -> Integer.compareUnsigned(a.name(), b.name()));
        return new BagResolution(entry.ownerTable, sorted);
    }

    private void collectParentBagItems(
            int parentId, Locale locale, int targetDensity, Set<Integer> visited, Map<Integer, BagItem> out) {
        if (!visited.add(parentId)) {
            return;
        }
        ResolvedEntry parent = resolveFinalEntry(parentId, locale, targetDensity);
        if (parent == null || !parent.isComplex) {
            return;
        }
        if (parent.parentRef != 0) {
            collectParentBagItems(parent.parentRef, locale, targetDensity, visited, out);
        }
        for (BagItem item : parent.bagItems) {
            out.put(item.name(), item);
        }
    }

    private static ResValue requireSimpleValue(int id, ResolvedEntry resolved, String expectedKind) {
        if (resolved == null) {
            throw new IllegalArgumentException(String.format("Resource 0x%08x (%s) not found", id, expectedKind));
        }
        if (resolved.isComplex || resolved.simpleValue == null) {
            throw new IllegalStateException(String.format("Resource 0x%08x (%s) is complex, not scalar", id, expectedKind));
        }
        return resolved.simpleValue;
    }

    private ResolvedEntry resolveFinalEntry(int id, Locale locale, int targetDensity) {
        Locale reqLocale = locale != null ? locale : Locale.ROOT;
        int currentId = id;
        Set<Integer> visited = new HashSet<>();

        for (int depth = 0; depth < MAX_REFERENCE_DEPTH; depth++) {
            if (!visited.add(currentId)) {
                throw new IllegalStateException(String.format("Cyclic resource reference at 0x%08x", currentId));
            }
            ResolvedEntry direct = resolveDirectEntry(currentId, reqLocale, targetDensity);
            if (direct == null) {
                return null;
            }
            if (direct.isComplex || direct.simpleValue == null || !direct.simpleValue.isReference()) {
                return direct;
            }
            int nextId = direct.simpleValue.data();
            if (nextId == 0) {
                return direct;
            }
            if (!hasPackage((nextId >>> 24) & 0xFF)) {
                return direct;
            }
            currentId = nextId;
        }
        throw new IllegalStateException(String.format("Resource reference chain exceeded %d hops for 0x%08x",
                MAX_REFERENCE_DEPTH, id));
    }

    private ResolvedEntry resolveDirectEntry(int id, Locale locale, int targetDensity) {
        int pkgId = (id >>> 24) & 0xFF;
        PackageBucket pkg = packagesById.get(pkgId);
        if (pkg != null) {
            return resolveInPackage(pkg, id, locale, targetDensity);
        }
        for (ArscTable ext : linkedTables) {
            ResolvedEntry found = ext.resolveDirectEntry(id, locale, targetDensity);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private ResolvedEntry resolveInPackage(PackageBucket pkg, int id, Locale locale, int targetDensity) {
        int typeId = (id >>> 16) & 0xFF;
        int entryId = id & 0xFFFF;
        TypeBucket tb = pkg.typesById.get(typeId);
        if (tb == null) {
            return null;
        }

        TypeChunk bestChunk = null;
        int bestOffset = -1;
        TypeChunk fallbackChunk = null;
        int fallbackOffset = -1;

        for (TypeChunk tc : tb.chunks) {
            int entryOff = findEntryOffset(tc, entryId);
            if (entryOff < 0) {
                continue;
            }
            if (tc.config.matches(locale, DEFAULT_TARGET_SDK, DEFAULT_SMALLEST_SW_DP, DEFAULT_SW_DP, DEFAULT_SH_DP)) {
                if (bestChunk == null || tc.config.isBetterThan(bestChunk.config, locale, targetDensity)) {
                    bestChunk = tc;
                    bestOffset = entryOff;
                }
            } else if (!tc.config.hasLocale() && bestChunk == null) {
                if (fallbackChunk == null || tc.config.isBetterThan(fallbackChunk.config, locale, targetDensity)) {
                    fallbackChunk = tc;
                    fallbackOffset = entryOff;
                }
            }
        }

        TypeChunk chosen = bestChunk != null ? bestChunk : fallbackChunk;
        int chosenOff = bestChunk != null ? bestOffset : fallbackOffset;
        if (chosen == null) {
            return null;
        }
        return readEntryAt(id, chosen, chosenOff);
    }

    private int findEntryOffset(TypeChunk chunk, int entryId) {
        int offsetsBase = chunk.chunkPos + chunk.headerSize;
        if ((chunk.flags & TYPE_FLAG_SPARSE) != 0) {
            int lo = 0;
            int hi = chunk.entryCount - 1;
            while (lo <= hi) {
                int mid = (lo + hi) >>> 1;
                int midIdx = buf.getShort(offsetsBase + mid * 4) & 0xFFFF;
                if (midIdx < entryId) {
                    lo = mid + 1;
                } else if (midIdx > entryId) {
                    hi = mid - 1;
                } else {
                    int off16 = buf.getShort(offsetsBase + mid * 4 + 2) & 0xFFFF;
                    return off16 * 4;
                }
            }
            return -1;
        }
        if (entryId >= chunk.entryCount) {
            return -1;
        }
        if ((chunk.flags & TYPE_FLAG_OFFSET16) != 0) {
            int off16 = buf.getShort(offsetsBase + entryId * 2) & 0xFFFF;
            return off16 == 0xFFFF ? -1 : off16 * 4;
        }
        return buf.getInt(offsetsBase + entryId * 4);
    }

    private ResolvedEntry readEntryAt(int resId, TypeChunk chunk, int entryOffset) {
        int absEntry = chunk.chunkPos + chunk.entriesStart + entryOffset;
        int firstWord = buf.getShort(absEntry) & 0xFFFF;
        int flags = buf.getShort(absEntry + 2) & 0xFFFF;
        boolean compact = (chunk.flags & TYPE_FLAG_COMPACT) != 0 || (flags & ENTRY_FLAG_COMPACT) != 0;

        if (compact) {
            int dataType = (flags >>> 8) & 0xFF;
            int data = buf.getInt(absEntry + 4);
            return new ResolvedEntry(this, resId, chunk.config, false, 0, new ResValue(dataType, data), null);
        }

        if ((flags & ENTRY_FLAG_COMPLEX) == 0) {
            ResValue value = ResValue.read(buf, absEntry + firstWord);
            return new ResolvedEntry(this, resId, chunk.config, false, 0, value, null);
        }

        int parentRef = buf.getInt(absEntry + 8);
        int count = buf.getInt(absEntry + 12);
        List<BagItem> items = new ArrayList<>(count);
        int mapPos = absEntry + firstWord;
        for (int i = 0; i < count; i++) {
            int itemName = buf.getInt(mapPos);
            ResValue itemValue = ResValue.read(buf, mapPos + 4);
            items.add(new BagItem(itemName, itemValue));
            mapPos += 12;
        }
        return new ResolvedEntry(this, resId, chunk.config, true, parentRef, null, items);
    }

    private boolean hasPackage(int pkgId) {
        if (packagesById.containsKey(pkgId)) {
            return true;
        }
        for (ArscTable ext : linkedTables) {
            if (ext.hasPackage(pkgId)) {
                return true;
            }
        }
        return false;
    }

    private PackageBucket findPackageById(int pkgId) {
        return packagesById.get(pkgId);
    }

    private PackageBucket findPackageByName(String pkgName) {
        return packagesByName.get(pkgName);
    }
}
