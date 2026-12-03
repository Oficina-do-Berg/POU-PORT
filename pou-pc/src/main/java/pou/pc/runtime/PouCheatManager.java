package pou.pc.runtime;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Objects;

/**
 * Native bytecode-verified Cheat Engine for Pou PC ({@code xm3}, {@code xx}, {@code v03},
 * {@code sg3}/{@code vg3}, {@code g3}/{@code b3}/{@code yg3}, {@code fz2}, {@code q2}).
 *
 * <p>Every cheat mutates Pou's live runtime structures cleanly, refreshes the active HUD
 * ({@code v54.P()}, {@code v54.Q()}, fridge/potion shelves), and triggers a real save via
 * {@code App.C1()} so changes persist cleanly inside {@code saves/}.</p>
 */
public final class PouCheatManager {

    public static final int INFINITE_COINS_FLOOR = 999_999;

    private final PouGameSession session;

    public PouCheatManager(PouGameSession session) {
        this.session = Objects.requireNonNull(session, "session");
    }

    // -------------------------------------------------------------------------
    // 1. Coins (xm3.D = xx, xx.N() = balance, xx.d = extra coins v03)
    // -------------------------------------------------------------------------

    public int getCoins() {
        try {
            Object xm3 = getXm3();
            Object xx = getField(xm3, "D");
            if (xx == null) {
                return 0;
            }
            Object val = invokeNoArg(xx, "N");
            return val instanceof Number n ? n.intValue() : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public boolean addCoins(int delta) {
        if (delta == 0) {
            return false;
        }
        try {
            Object xm3 = getXm3();
            Object xx = getField(xm3, "D");
            if (xx == null) {
                return false;
            }
            Object extraV03 = getField(xx, "d");
            if (extraV03 == null) {
                return false;
            }
            invokeInt(extraV03, "a", delta);
            refreshCoinHud();
            persistSave();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean setCoins(int targetAmount) {
        int clamped = Math.max(0, Math.min(99_999_999, targetAmount));
        try {
            int current = getCoins();
            int diff = clamped - current;
            if (diff == 0) {
                refreshCoinHud();
                return true;
            }
            Object xm3 = getXm3();
            Object xx = getField(xm3, "D");
            if (xx == null) {
                return false;
            }
            if (diff > 0) {
                Object extraV03 = getField(xx, "d");
                if (extraV03 != null) {
                    invokeInt(extraV03, "a", diff);
                }
            } else {
                // Spend difference into xx.f ("s" spent) so balance lands cleanly on targetAmount
                Object spentV03 = getField(xx, "f");
                if (spentV03 != null) {
                    invokeInt(spentV03, "a", -diff);
                }
            }
            refreshCoinHud();
            persistSave();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // -------------------------------------------------------------------------
    // 2. Status, Care, Clean, Cure & Garden
    // -------------------------------------------------------------------------

    /** Fills Hunger, Health, Fun, and Energy to 100%, cures sickness, burns fat, cleans dirty/poops, waters flowers. */
    public boolean maxAllStatsAndCare(boolean saveNow) {
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return false;
            }
            Object scene = getActiveScene();
            Object um2 = getUm2(scene);

            // Use Pou's real stat methods B(fullness), G(health), D(fun), A(energy) so um2 visuals update cleanly
            invokeStatAdd(xm3, "B", 100, um2, scene);
            invokeStatAdd(xm3, "G", 100, um2, scene);
            invokeStatAdd(xm3, "D", 100, um2, scene);
            invokeStatAdd(xm3, "A", 100, um2, scene);

            // Clamp exact double/boolean state cleanly
            setDouble(xm3, "k", 100.0);
            setBoolean(xm3, "m", false);
            setDouble(xm3, "p", 100.0);
            setBoolean(xm3, "q", false);
            setDouble(xm3, "u", 100.0);
            setDouble(xm3, "x", 100.0);
            setDouble(xm3, "v", 100.0);
            setDouble(xm3, "l", 0.0); // Fat Burner
            setBoolean(xm3, "z", false); // Not sleepy

            // Clean dirty spots & reset dirty countdown
            clearDirtyAndPoopsInternal(xm3, scene, um2);

            // Water garden flowers
            waterGardenInternal(xm3, scene);

            refreshCoinHud();
            if (saveNow) {
                persistSave();
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean cleanPoopsAndDirt() {
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return false;
            }
            Object scene = getActiveScene();
            Object um2 = getUm2(scene);
            clearDirtyAndPoopsInternal(xm3, scene, um2);
            refreshCoinHud();
            persistSave();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean waterGardenFlowers() {
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return false;
            }
            waterGardenInternal(xm3, getActiveScene());
            refreshCoinHud();
            persistSave();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean burnFat() {
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return false;
            }
            setDouble(xm3, "l", 0.0);
            Object scene = getActiveScene();
            Object um2 = getUm2(scene);
            if (um2 != null) {
                // Refresh Pou visual fatness via xm3.Q(currentSize, um2, scene)
                float curSize = getFloat(xm3, "j", 1.0f);
                invokeSizeUpdate(xm3, curSize, um2, scene);
            }
            persistSave();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean setPouAgeSize(float size) {
        float clamped = Math.max(0.5f, Math.min(1.0f, size));
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return false;
            }
            Object scene = getActiveScene();
            Object um2 = getUm2(scene);
            if (!invokeSizeUpdate(xm3, clamped, um2, scene)) {
                setFloat(xm3, "j", clamped);
            }
            persistSave();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // -------------------------------------------------------------------------
    // 3. Level & XP (xm3.h = v03 level, xm3.w0 = v03 maxLevel 270, xm3.g = xpLeft)
    // -------------------------------------------------------------------------

    public int getLevel() {
        try {
            Object xm3 = getXm3();
            Object val = invokeNoArg(xm3, "i");
            return val instanceof Number n ? n.intValue() : 1;
        } catch (Throwable ignored) {
            return 1;
        }
    }

    public int getMaxLevel() {
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return 270;
            }
            Object w0 = getStaticField(xm3.getClass(), "w0");
            Object val = invokeNoArg(w0, "d");
            return val instanceof Number n ? n.intValue() : 270;
        } catch (Throwable ignored) {
            return 270;
        }
    }

    public boolean levelUpBy(int levels) {
        if (levels <= 0) {
            return false;
        }
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return false;
            }
            Object scene = getActiveScene();
            int maxLvl = getMaxLevel();
            int curLvl = getLevel();
            if (levels == 1 && curLvl < maxLvl && scene != null) {
                // Single level-up uses Pou's native xm3.a(xpLeft, v54) for full animation + level reward!
                int xpLeft = Math.max(1, getInt(xm3, "g", 55));
                Method addXp = findMethodByArity(xm3.getClass(), "a", 2);
                if (addXp != null) {
                    addXp.setAccessible(true);
                    addXp.invoke(xm3, xpLeft, scene);
                    persistSave();
                    return true;
                }
            }
            int target = Math.min(maxLvl, curLvl + levels);
            return setLevel(target);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public boolean setLevel(int targetLevel) {
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return false;
            }
            int maxLvl = getMaxLevel();
            int clamped = Math.max(1, Math.min(maxLvl, targetLevel));
            invokeInt(xm3, "P", clamped);
            invokeNoArg(xm3, "L"); // Unlock all sg3 items unlocked up to this level
            refreshLevelHud();
            refreshCoinHud();
            persistSave();
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    // -------------------------------------------------------------------------
    // 4. Shop Unlocks, Potions, Foods & Achievements
    // -------------------------------------------------------------------------

    /**
     * Unlocks EVERY shop item across both Pou item systems:
     * <ul>
     *   <li>{@code sg3}/{@code vg3} collections (wallpapers, potions, showers, soaps, lamps, phones,
     *       mustaches, lipsticks, scenes, roofs, flowers, goals, clouds, pools, floaters)</li>
     *   <li>{@code g3}/{@code b3}/{@code yg3} catalogs (foods, colors, outfits, hats, glasses, wigs,
     *       shoes, masks, necklaces, stickers, balls, pets, cars, etc.)</li>
     * </ul>
     */
    public int unlockAllShopItems() {
        int unlockedCount = 0;
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return 0;
            }
            Class<?> c = xm3.getClass();
            while (c != null && c != Object.class) {
                for (Field f : c.getDeclaredFields()) {
                    if (Modifier.isStatic(f.getModifiers())) {
                        continue;
                    }
                    // Skip D (xx coins manager)
                    if ("D".equals(f.getName())) {
                        continue;
                    }
                    f.setAccessible(true);
                    Object val;
                    try {
                        val = f.get(xm3);
                    } catch (Throwable t) {
                        continue;
                    }
                    if (val == null) {
                        continue;
                    }
                    if (isSubclassNamed(val.getClass(), "sg3") && val instanceof List<?> sgList) {
                        for (Object vg3 : sgList) {
                            if (vg3 == null) {
                                continue;
                            }
                            setBoolean(vg3, "k", false);
                            setBoolean(vg3, "l", true);
                            unlockedCount++;
                        }
                    } else if (isSubclassNamed(val.getClass(), "g3")) {
                        Object catalog = getField(val, "a");
                        Object defsObj = invokeNoArg(catalog, "d");
                        if (defsObj instanceof List<?> defs) {
                            if (defs.size() <= 300) {
                                Method getOrCreate = findMethod(val.getClass(), "i", int.class);
                                Method register = findMethodByArity(val.getClass(), "b", 1);
                                if (getOrCreate != null) {
                                    getOrCreate.setAccessible(true);
                                }
                                if (register != null) {
                                    register.setAccessible(true);
                                }
                                for (Object def : defs) {
                                    if (def == null || getOrCreate == null) {
                                        continue;
                                    }
                                    Object idObj = invokeNoArg(def, "f");
                                    if (!(idObj instanceof Number n)) {
                                        continue;
                                    }
                                    Object b3Item = getOrCreate.invoke(val, n.intValue());
                                    if (b3Item != null) {
                                        setBoolean(b3Item, "d", true);
                                        setBoolean(b3Item, "e", true);
                                        if (register != null) {
                                            try {
                                                register.invoke(val, b3Item);
                                            } catch (Throwable ignored) {
                                            }
                                        }
                                        unlockedCount++;
                                    }
                                }
                            } else {
                                // Large multi-color wardrobe catalog (>300 variants): unlock all level-gated
                                // variants cleanly via max level without bloating g3.c / save JSON!
                                unlockedCount += defs.size();
                            }
                        }
                    }
                }
                c = c.getSuperclass();
            }
            // Raise level unlock floor so large multi-color wardrobe catalogs are all immediately unlocked too
            invokeInt(xm3, "P", getMaxLevel());
            invokeNoArg(xm3, "L");
            refreshLevelHud();
            refreshCoinHud();
            persistSave();
        } catch (Throwable ignored) {
        }
        return unlockedCount;
    }

    /** Adds {@code qty} of EVERY potion (Health, Fat Burner, Energizer, Hunger, Baby, Adult, Max) to Lab shelf. */
    public int addAllPotions(int qty) {
        int count = 0;
        if (qty <= 0) {
            return 0;
        }
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return 0;
            }
            Object potionsListObj = getField(xm3, "G");
            if (potionsListObj instanceof List<?> potions) {
                for (Object vg3 : potions) {
                    if (vg3 == null) {
                        continue;
                    }
                    setBoolean(vg3, "k", false);
                    setBoolean(vg3, "l", true);
                    Object giftedV03 = getField(vg3, "g");
                    if (giftedV03 != null) {
                        invokeInt(giftedV03, "a", qty);
                        count++;
                    }
                }
            }
            // Refresh potion shelf (xm3.t0.F()) and active room tray (fz2.i0())
            Object shelf = getField(xm3, "t0");
            invokeNoArg(shelf, "F");
            Object scene = getActiveScene();
            if (scene != null && "fz2".equals(scene.getClass().getSimpleName())) {
                invokeNoArg(scene, "i0");
            }
            persistSave();
        } catch (Throwable ignored) {
        }
        return count;
    }

    /** Adds {@code qty} of EVERY food item to the Kitchen fridge. */
    public int addAllFoods(int qty) {
        int count = 0;
        if (qty <= 0) {
            return 0;
        }
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return 0;
            }
            Object foodsG3 = getField(xm3, "F");
            if (foodsG3 == null) {
                return 0;
            }
            Object catalog = getField(foodsG3, "a");
            Object defsObj = invokeNoArg(catalog, "d");
            if (defsObj instanceof List<?> defs) {
                Method getOrCreate = findMethod(foodsG3.getClass(), "i", int.class);
                Method register = findMethodByArity(foodsG3.getClass(), "b", 1);
                if (getOrCreate != null) {
                    getOrCreate.setAccessible(true);
                }
                if (register != null) {
                    register.setAccessible(true);
                }
                for (Object def : defs) {
                    if (def == null || getOrCreate == null) {
                        continue;
                    }
                    Object idObj = invokeNoArg(def, "f");
                    if (!(idObj instanceof Number n)) {
                        continue;
                    }
                    Object foodItem = getOrCreate.invoke(foodsG3, n.intValue());
                    if (foodItem != null) {
                        setBoolean(foodItem, "d", true);
                        Object countV03 = getField(foodItem, "f");
                        if (countV03 != null) {
                            invokeInt(countV03, "a", qty);
                        }
                        if (register != null) {
                            try {
                                register.invoke(foodsG3, foodItem);
                            } catch (Throwable ignored) {
                            }
                        }
                        count++;
                    }
                }
            }
            // Refresh Kitchen fridge (xm3.s0.E()) and active room tray (fz2.g0())
            Object fridge = getField(xm3, "s0");
            invokeNoArg(fridge, "E");
            Object scene = getActiveScene();
            if (scene != null && "fz2".equals(scene.getClass().getSimpleName())) {
                invokeNoArg(scene, "g0");
            }
            persistSave();
        } catch (Throwable ignored) {
        }
        return count;
    }

    /** Unlocks all Pou achievements (xm3.v0 = q2 extends ArrayList<l2>) and triggers special wallpaper unlocks. */
    public int unlockAllAchievements() {
        int count = 0;
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return 0;
            }
            Object achListObj = getField(xm3, "v0");
            Object scene = getActiveScene();
            if (achListObj instanceof List<?> achs) {
                for (Object ach : achs) {
                    if (ach == null) {
                        continue;
                    }
                    if (!getBoolean(ach, "c", false)) {
                        setBoolean(ach, "c", true);
                        Method onUnlock = findMethodByArity(ach.getClass(), "a", 2);
                        if (onUnlock != null && scene != null) {
                            try {
                                onUnlock.setAccessible(true);
                                onUnlock.invoke(ach, xm3, scene);
                            } catch (Throwable ignored) {
                            }
                        }
                        count++;
                    }
                }
            }
            refreshCoinHud();
            persistSave();
        } catch (Throwable ignored) {
        }
        return count;
    }

    // -------------------------------------------------------------------------
    // 5. Continuous Toggle Maintenance (called gently every ~1.5s from window)
    // -------------------------------------------------------------------------

    public void tickActiveToggles(boolean infiniteCoins, boolean infiniteStats) {
        if (session.isClosed()) {
            return;
        }
        if (infiniteCoins) {
            int bal = getCoins();
            if (bal < INFINITE_COINS_FLOOR) {
                addCoins(INFINITE_COINS_FLOOR - bal);
            }
        }
        if (infiniteStats) {
            try {
                Object xm3 = getXm3();
                if (xm3 != null) {
                    double k = getDouble(xm3, "k", 100.0);
                    double p = getDouble(xm3, "p", 100.0);
                    double u = getDouble(xm3, "u", 100.0);
                    double x = getDouble(xm3, "x", 100.0);
                    boolean dirty = getBoolean(xm3, "t", false);
                    boolean sick = getBoolean(xm3, "q", false);
                    boolean dry = getBoolean(xm3, "B", false);
                    if (k < 99.0 || p < 99.0 || u < 99.0 || x < 99.0 || dirty || sick || dry) {
                        maxAllStatsAndCare(false);
                    }
                }
            } catch (Throwable ignored) {
            }
        }
    }

    // -------------------------------------------------------------------------
    // Internal Reflection Helpers
    // -------------------------------------------------------------------------

    private void clearDirtyAndPoopsInternal(Object xm3, Object scene, Object um2) {
        setBoolean(xm3, "t", false);
        setInt(xm3, "r", 21_600_000);
        setInt(xm3, "s", 0);
        if (um2 != null) {
            Object vm2 = getField(um2, "t");
            if (vm2 != null) {
                setFloat(vm2, "o", 0f);
                if (scene != null) {
                    Method fade = findMethodByArity(vm2.getClass(), "g", 1);
                    if (fade != null) {
                        try {
                            fade.setAccessible(true);
                            fade.invoke(vm2, scene);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
        }
        if (scene != null && "fz2".equals(scene.getClass().getSimpleName())) {
            Object poopList = getField(scene, "T1");
            if (poopList instanceof List<?> rawPoops) {
                synchronized (rawPoops) {
                    rawPoops.clear();
                }
            }
        }
    }

    private void waterGardenInternal(Object xm3, Object scene) {
        setBoolean(xm3, "B", false);
        setBoolean(xm3, "C", false);
        setInt(xm3, "A", 21_600_000);
        if (scene != null) {
            Method water = findMethodByArity(xm3.getClass(), "K", 2);
            if (water != null) {
                try {
                    water.setAccessible(true);
                    water.invoke(xm3, scene, Boolean.TRUE);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private void refreshCoinHud() {
        invokeNoArg(getActiveScene(), "P");
    }

    private void refreshLevelHud() {
        invokeNoArg(getActiveScene(), "Q");
    }

    private void persistSave() {
        try {
            Object app = session.getActivity();
            if (app != null) {
                invokeNoArg(app, "C1");
            }
        } catch (Throwable ignored) {
        }
    }

    private Object getXm3() {
        Object app = session.getActivity();
        if (app != null) {
            Object xm3 = getField(app, "j");
            if (xm3 != null) {
                return xm3;
            }
        }
        Object scene = getActiveScene();
        return scene != null ? getField(scene, "j") : null;
    }

    private Object getActiveScene() {
        try {
            Object app = session.getActivity();
            if (app == null || session.isClosed()) {
                return null;
            }
            Class<?> appViewCls = Class.forName("me.pou.app.view.AppView", false, app.getClass().getClassLoader());
            return getStaticField(appViewCls, "s");
        } catch (Throwable ignored) {
            return null;
        }
    }

    private Object getUm2(Object scene) {
        if (scene == null) {
            return null;
        }
        Object um2 = invokeNoArg(scene, "g");
        if (um2 != null) {
            return um2;
        }
        um2 = getField(scene, "x0");
        if (um2 != null) {
            return um2;
        }
        return getField(scene, "G0");
    }

    private void invokeStatAdd(Object xm3, String methodName, int amount, Object um2, Object scene) {
        if (xm3 == null || um2 == null || scene == null) {
            return;
        }
        try {
            Method m = findMethodByArity(xm3.getClass(), methodName, 3);
            if (m != null) {
                m.setAccessible(true);
                m.invoke(xm3, amount, um2, scene);
            }
        } catch (Throwable ignored) {
        }
    }

    private boolean invokeSizeUpdate(Object xm3, float size, Object um2, Object scene) {
        if (xm3 == null || um2 == null || scene == null) {
            return false;
        }
        try {
            Method m = findMethodByArity(xm3.getClass(), "Q", 3);
            if (m != null) {
                m.setAccessible(true);
                m.invoke(xm3, size, um2, scene);
                return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static Object invokeNoArg(Object target, String name) {
        if (target == null) {
            return null;
        }
        try {
            Method m = findMethod(target.getClass(), name);
            if (m != null) {
                m.setAccessible(true);
                return m.invoke(target);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void invokeInt(Object target, String name, int arg) {
        if (target == null) {
            return;
        }
        try {
            Method m = findMethod(target.getClass(), name, int.class);
            if (m != null) {
                m.setAccessible(true);
                m.invoke(target, arg);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Object getStaticField(Class<?> cls, String name) {
        try {
            Field f = cls.getDeclaredField(name);
            f.setAccessible(true);
            return f.get(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object getField(Object obj, String name) {
        if (obj == null) {
            return null;
        }
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return null;
            }
        }
        return null;
    }

    private static int getInt(Object obj, String name, int def) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.getInt(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return def;
            }
        }
        return def;
    }

    private static float getFloat(Object obj, String name, float def) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.getFloat(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return def;
            }
        }
        return def;
    }

    private static double getDouble(Object obj, String name, double def) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.getDouble(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return def;
            }
        }
        return def;
    }

    private static boolean getBoolean(Object obj, String name, boolean def) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.getBoolean(obj);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return def;
            }
        }
        return def;
    }

    private static void setInt(Object obj, String name, int val) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.setInt(obj, val);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return;
            }
        }
    }

    private static void setFloat(Object obj, String name, float val) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.setFloat(obj, val);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return;
            }
        }
    }

    private static void setDouble(Object obj, String name, double val) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.setDouble(obj, val);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return;
            }
        }
    }

    private static void setBoolean(Object obj, String name, boolean val) {
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                f.setBoolean(obj, val);
                return;
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (Throwable t) {
                return;
            }
        }
    }

    private static Method findMethod(Class<?> cls, String name, Class<?>... params) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                return c.getDeclaredMethod(name, params);
            } catch (NoSuchMethodException e) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static Method findMethodByArity(Class<?> cls, String name, int arity) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            for (Method m : c.getDeclaredMethods()) {
                if (name.equals(m.getName()) && m.getParameterCount() == arity) {
                    return m;
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    private static boolean isSubclassNamed(Class<?> cls, String simpleName) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            if (simpleName.equals(c.getSimpleName())) {
                return true;
            }
            c = c.getSuperclass();
        }
        return false;
    }
}
