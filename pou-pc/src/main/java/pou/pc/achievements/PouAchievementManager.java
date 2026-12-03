package pou.pc.achievements;

import pou.pc.runtime.PouGameSession;

import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Live RecompAchievements SDK v1 manager and real-time Pou progression evaluator.
 *
 * <p>Reads Pou's live {@code xm3} state strictly read-only ({@code v03.d()}, {@code g3.l()},
 * {@code sg3.z()}, {@code xm3.v0} native {@code l2} flags, {@code xm3.K} minigames, {@code xm3.u0}
 * care counters, {@code xm3.D} coins) — never mutating Pou's save structures — and:</p>
 * <ul>
 *   <li>Streams unlocks, leaderboards, rich presence, {@code save_loaded}, and {@code casual}
 *       flags to Recomp Launcher over the {@code RL_SESSION} named pipe when launched from it.</li>
 *   <li>Persists local unlocks to {@code <saveRoot>/pou_achievements.json}.</li>
 *   <li>Drives a standalone animated achievement toast queue (auto-silenced if the launcher sends
 *       {@code {"t":"quiet"}}).</li>
 * </ul>
 */
public final class PouAchievementManager implements Closeable {

    private static final long TOAST_DURATION_MS = 4500L;
    private static final Pattern JSON_STR_PATTERN = Pattern.compile("\"([^\"]+)\"");

    public record ActiveToast(
            PouAchievementCatalog.AchievementDef def,
            long startTimeMs,
            long durationMs
    ) {
        public float progress(long nowMs) {
            return Math.max(0f, Math.min(1f, (float) (nowMs - startTimeMs) / (float) Math.max(1L, durationMs)));
        }
    }

    private final PouGameSession session;
    private final Path localStorePath;
    private final Object lock = new Object();

    private RecompIpcPipe pipe;
    private final ByteArrayOutputStream inBuf = new ByteArrayOutputStream(4096);
    private final byte[] readChunk = new byte[4096];
    private long frame = 0L;
    private volatile boolean quietToasts = false;
    private volatile boolean launcherConnected = false;
    private volatile boolean casualFlagged = false;
    private String lastPresence = "";

    private final Set<String> sessionEventsSent = new HashSet<>();
    private final Set<String> localUnlocked = new HashSet<>();
    private final Map<Integer, Integer> lastLeaderboardValues = new HashMap<>();
    private final Deque<PouAchievementCatalog.AchievementDef> toastQueue = new ArrayDeque<>();
    private volatile ActiveToast activeToast = null;

    public PouAchievementManager(PouGameSession session) {
        this.session = Objects.requireNonNull(session, "session");
        this.localStorePath = session.getRuntimeConfig().getSaveRoot().resolve("pou_achievements.json");
        loadLocalUnlocked();
        connectLauncherPipe();
    }

    private void connectLauncherPipe() {
        String rlSession = System.getenv("RL_SESSION");
        if (rlSession == null || rlSession.isBlank()) {
            return;
        }
        RecompIpcPipe connected = RecompIpcPipe.connect(rlSession.trim());
        if (connected != null) {
            synchronized (lock) {
                this.pipe = connected;
                this.launcherConnected = true;
                sendJsonLocked("{\"t\":\"hello\",\"sdk\":1,\"console\":\"pc\",\"memory\":false,\"game\":\""
                        + PouAchievementCatalog.GAME_ID + "\",\"version\":\""
                        + PouAchievementCatalog.PORT_VERSION + "\"}");
                // Notify save_loaded if a Pou save already exists on disk
                Path pouPrefs = session.getRuntimeConfig().getPrefsDir().resolve("me.pou.app_preferences.json");
                if (Files.isRegularFile(pouPrefs)) {
                    sendJsonLocked("{\"t\":\"save_loaded\",\"frame\":0}");
                }
            }
        }
    }

    public boolean isLauncherConnected() {
        return launcherConnected;
    }

    public boolean isQuietToasts() {
        return quietToasts;
    }

    public boolean isCasualFlagged() {
        return casualFlagged;
    }

    public Path getLocalStorePath() {
        return localStorePath;
    }

    public Set<String> getUnlockedEventsSnapshot() {
        synchronized (lock) {
            return new HashSet<>(localUnlocked);
        }
    }

    public int getUnlockedCount() {
        synchronized (lock) {
            return localUnlocked.size();
        }
    }

    public int getUnlockedPoints() {
        synchronized (lock) {
            int pts = 0;
            for (PouAchievementCatalog.AchievementDef d : PouAchievementCatalog.all()) {
                if (localUnlocked.contains(d.event())) {
                    pts += d.points();
                }
            }
            return pts;
        }
    }

    public ActiveToast getActiveToast() {
        long now = System.currentTimeMillis();
        synchronized (lock) {
            if (activeToast != null && (now - activeToast.startTimeMs()) >= activeToast.durationMs()) {
                activeToast = null;
            }
            if (activeToast == null && !quietToasts && !toastQueue.isEmpty()) {
                activeToast = new ActiveToast(toastQueue.pollFirst(), now, TOAST_DURATION_MS);
            }
            return activeToast;
        }
    }

    /** Flags the current session as Casual in Recomp Launcher (e.g. when a cheat is used). */
    public void notifyCasual(String reason) {
        casualFlagged = true;
        synchronized (lock) {
            sendJsonLocked("{\"t\":\"casual\",\"reason\":\""
                    + PouAchievementCatalog.escapeJson(reason != null ? reason : "cheat_menu") + "\"}");
        }
    }

    /** Pumps incoming Recomp Launcher pipe messages and evaluates Pou's live {@code xm3} state. */
    public void pollAndEvaluate() {
        if (session.isClosed()) {
            return;
        }
        synchronized (lock) {
            frame++;
            pumpPipeLocked();
        }
        evaluateLivePouState();
    }

    /** Fires a RecompAchievements v1 event (idempotent per session; persists locally; queues toast). */
    public void fireEvent(String eventName) {
        if (eventName == null || eventName.isEmpty()) {
            return;
        }
        synchronized (lock) {
            if (sessionEventsSent.add(eventName)) {
                sendJsonLocked("{\"t\":\"event\",\"name\":\""
                        + PouAchievementCatalog.escapeJson(eventName)
                        + "\",\"frame\":" + frame + "}");
            }
            if (localUnlocked.add(eventName)) {
                saveLocalUnlockedLocked();
                if (!quietToasts) {
                    PouAchievementCatalog.AchievementDef def = PouAchievementCatalog.findByEvent(eventName);
                    if (def != null) {
                        toastQueue.addLast(def);
                    }
                }
            }
        }
    }

    public void submitLeaderboard(int boardId, int value) {
        if (value <= 0) {
            return;
        }
        synchronized (lock) {
            Integer prev = lastLeaderboardValues.get(boardId);
            if (prev != null && prev == value) {
                return;
            }
            lastLeaderboardValues.put(boardId, value);
            sendJsonLocked("{\"t\":\"lboard\",\"id\":" + boardId
                    + ",\"value\":" + value + ",\"frame\":" + frame + "}");
        }
    }

    public void setPresence(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        synchronized (lock) {
            if (pipe == null || text.equals(lastPresence)) {
                return;
            }
            lastPresence = text;
            sendJsonLocked("{\"t\":\"presence\",\"text\":\""
                    + PouAchievementCatalog.escapeJson(text) + "\"}");
        }
    }

    // -------------------------------------------------------------------------
    // Live Read-Only Evaluation of Pou's xm3 State
    // -------------------------------------------------------------------------

    private void evaluateLivePouState() {
        try {
            Object xm3 = getXm3();
            if (xm3 == null) {
                return;
            }
            Object scene = getActiveScene();

            // 1. Level & Growth
            int level = invokeIntNoArg(xm3, "i", 1);
            int ageStage = invokeIntNoArg(xm3, "j", 1);
            if (ageStage >= 2) fireEvent("grow_kid");
            if (ageStage >= 3) fireEvent("grow_adult");
            if (level >= 5) fireEvent("level_5");
            if (level >= 10) fireEvent("level_10");
            if (level >= 20) fireEvent("level_20");
            if (level >= 30) fireEvent("level_30");
            if (level >= 50) fireEvent("level_50");
            if (level >= 75) fireEvent("level_75");
            if (level >= 100) fireEvent("level_100");
            if (level >= 150) fireEvent("level_150");
            if (level >= 270) fireEvent("level_max");
            submitLeaderboard(1, level);

            // 2. Mirror ALL 212 Native Pou Achievements (xm3.v0 = q2 extends ArrayList<l2>)
            int nativeUnlockedCount = 0;
            Object v0Obj = getField(xm3, "v0");
            if (v0Obj instanceof List<?> nativeList) {
                int sz = nativeList.size();
                for (int i = 0; i < sz; i++) {
                    Object l2 = nativeList.get(i);
                    if (l2 == null) {
                        continue;
                    }
                    boolean unlocked = getBoolean(l2, "c", false);
                    if (unlocked) {
                        nativeUnlockedCount++;
                        int l2Id = getInt(l2, "a", 0);
                        PouAchievementCatalog.AchievementDef mapped = PouAchievementCatalog.findByNativeL2Id(l2Id);
                        if (mapped != null) {
                            fireEvent(mapped.event());
                        }
                    }
                }
            }
            if (nativeUnlockedCount >= 50) fireEvent("native_ach_50");
            if (nativeUnlockedCount >= 212) fireEvent("native_ach_all");

            // 3. Extended Care (Poops cleaned, Petting coins, Potions used, Perfect 100% needs)
            Object coinsMgr = getField(xm3, "D"); // xx
            if (coinsMgr != null) {
                int bal = invokeIntNoArg(coinsMgr, "N", 0);
                if (bal >= 1_000) fireEvent("coins_1k");
                if (bal >= 10_000) fireEvent("coins_10k");
                if (bal >= 50_000) fireEvent("coins_50k");
                if (bal >= 100_000) fireEvent("coins_100k");

                int spent = readV03Field(coinsMgr, "f") + readV03Field(coinsMgr, "e");
                if (spent >= 5_000) fireEvent("big_spender_5k");

                int gameCoins = readV03Field(coinsMgr, "l");
                if (gameCoins >= 5_000) fireEvent("minigame_earner_5k");

                int petCoins = readV03Field(coinsMgr, "i");
                if (petCoins >= 50) fireEvent("pet_pou_50");

                int poopsCleaned = readV03Field(coinsMgr, "k") / 5;
                if (poopsCleaned >= 1) fireEvent("clean_poop_1");
                if (poopsCleaned >= 25) fireEvent("clean_poop_25");
                if (poopsCleaned >= 100) fireEvent("clean_poop_100");
            }

            // Total potions consumed (sum of vg3.i.d() across xm3.G)
            int potionsUsed = 0;
            Object potionsObj = getField(xm3, "G");
            if (potionsObj instanceof List<?> potions) {
                for (Object nm2 : potions) {
                    potionsUsed += readV03Field(nm2, "i");
                }
            }
            if (potionsUsed >= 25) fireEvent("potion_master");

            // Perfect care (all 4 needs >= 99.5)
            double fullness = getDouble(xm3, "k", 0.0);
            double health = getDouble(xm3, "p", 0.0);
            double fun = getDouble(xm3, "u", 0.0);
            double energy = getDouble(xm3, "x", 0.0);
            if (fullness >= 99.5 && health >= 99.5 && fun >= 99.5 && energy >= 99.5) {
                fireEvent("perfect_care");
            }

            // 4. Wardrobe, Pets, Garage & Home Customization (read-only g3.l().size() & sg3.z().size())
            int outfits = countG3Owned(xm3, "W");
            int hats = countG3Owned(xm3, "Z");
            int glasses = countG3Owned(xm3, "S");
            int shoes = countG3Owned(xm3, "n0");
            int wigs = countG3Owned(xm3, "X");
            int masks = countG3Owned(xm3, "r0");
            int neckwear = countG3Owned(xm3, "b0");
            int bodyColors = countG3Owned(xm3, "N");
            int eyeColors = countG3Owned(xm3, "O");
            int stickers = countG3Owned(xm3, "a0");
            int pets = countG3Owned(xm3, "m0");
            int cars = countG3Owned(xm3, "l0");
            int skateboards = countG3Owned(xm3, "p0");
            int balls = countG3Owned(xm3, "J");
            int wallpapers = countSg3Owned(xm3, "E");
            int scenes = countSg3Owned(xm3, "c0");

            if (outfits >= 1) fireEvent("first_outfit");
            if (outfits >= 5) fireEvent("wardrobe_5");
            if (outfits >= 15) fireEvent("wardrobe_15");
            if (hats >= 1) fireEvent("hat_collector_1");
            if (hats >= 5) fireEvent("hat_collector_5");
            if (glasses >= 1) fireEvent("glasses_style");
            if (shoes >= 1) fireEvent("shoes_style");
            if (wigs >= 1) fireEvent("wig_style");
            if (masks >= 1) fireEvent("mask_style");
            if (neckwear >= 1) fireEvent("neckwear_style");
            if (bodyColors >= 3) fireEvent("body_color_3");
            if (eyeColors >= 3) fireEvent("eye_color_3");
            if (stickers >= 3) fireEvent("sticker_collector");
            if (outfits + hats + glasses + shoes + wigs + masks + neckwear >= 25) {
                fireEvent("full_fashionista");
            }
            if (pets >= 1) fireEvent("first_pet");
            if (pets >= 3) fireEvent("pet_lover");
            if (pets >= 6) fireEvent("all_pets");
            if (cars >= 1) fireEvent("first_car");
            if (cars >= 4) fireEvent("garage_collector");
            if (skateboards >= 1) fireEvent("first_skateboard");
            if (wallpapers >= 5) fireEvent("home_decorator_5");
            if (wallpapers >= 15) fireEvent("home_decorator_15");
            if (scenes >= 3) fireEvent("outside_scenes_3");
            if (balls >= 3) fireEvent("ball_collector");

            // 5. Minigames (Extended + Leaderboards via xm3.K = t51, read-only g(id))
            Object gamesMgr = getField(xm3, "K");
            if (gamesMgr != null) {
                Method getGameEntry = findMethod(gamesMgr.getClass(), "g", int.class);
                if (getGameEntry != null) {
                    getGameEntry.setAccessible(true);
                    int distinctGamesPlayed = 0;
                    for (int gid = 1; gid <= 32; gid++) {
                        Object z41 = getGameEntry.invoke(gamesMgr, gid);
                        if (z41 == null) {
                            continue;
                        }
                        int plays = readV03Field(z41, "h") + readV03Field(z41, "i");
                        int highScore = readV03Field(z41, "l");
                        if (plays > 0 || highScore > 0) {
                            distinctGamesPlayed++;
                        }
                        if (gid == 8 && readV03Field(z41, "j") >= 1) {
                            fireEvent("tic_tac_pou_win");
                        } else if (gid == 9 && readV03Field(z41, "j") >= 1) {
                            fireEvent("four_pous_win");
                        } else if (gid == 31) {
                            if (plays >= 1) fireEvent("beach_volley_play");
                            if (plays >= 10) fireEvent("beach_volley_vet");
                        } else if (gid == 28) {
                            int bEasy = readV03Field(z41, "q");
                            int bMed = readV03Field(z41, "r");
                            int bHard = readV03Field(z41, "s");
                            if (bEasy > 0) fireEvent("sudoku_easy");
                            if (bMed > 0) fireEvent("sudoku_medium");
                            if (bHard > 0) {
                                fireEvent("sudoku_hard");
                                submitLeaderboard(10, bHard);
                            }
                        }
                    }
                    if (distinctGamesPlayed >= 10) fireEvent("arcade_explorer");
                    if (distinctGamesPlayed >= 28) fireEvent("arcade_master");

                    // Submit score leaderboards (2..9)
                    for (PouAchievementCatalog.LeaderboardDef lb : PouAchievementCatalog.leaderboards()) {
                        if (lb.gameId() > 0 && lb.gameId() != 28) {
                            Object z41 = getGameEntry.invoke(gamesMgr, lb.gameId());
                            int hs = readV03Field(z41, "l");
                            if (hs > 0) {
                                submitLeaderboard(lb.id(), hs);
                            }
                        }
                    }
                }
            }

            // 6. Rich Presence update for Recomp Launcher
            updatePresence(level, scene);
        } catch (Throwable ignored) {
        }
    }

    private void updatePresence(int level, Object scene) {
        if (!launcherConnected || scene == null) {
            return;
        }
        String cls = scene.getClass().getSimpleName();
        String where = switch (cls) {
            case "fz2" -> switch (getInt(scene, "l0", 1)) {
                case 1 -> "Kitchen";
                case 2 -> "Bathroom";
                case 3 -> "Lab";
                case 4 -> "Game Room";
                case 5 -> "Bedroom";
                case 6 -> "Hall";
                default -> "Home";
            };
            case "ig2" -> switch (getInt(scene, "l0", 1)) {
                case 1 -> "Outside (House)";
                case 2 -> "Outside (Pet)";
                case 3 -> "Outside (Garden)";
                case 4 -> "Outside (Playground)";
                case 5 -> "Outside (Garage)";
                default -> "Outside";
            };
            default -> "Playing Minigame";
        };
        setPresence("Lv. " + level + " • " + where);
    }

    // -------------------------------------------------------------------------
    // Pipe I/O & Local JSON Store
    // -------------------------------------------------------------------------

    private void pumpPipeLocked() {
        if (pipe == null) {
            return;
        }
        while (true) {
            int n = pipe.tryRead(readChunk);
            if (n < 0) {
                pipe.close();
                pipe = null;
                launcherConnected = false;
                break;
            }
            if (n == 0) {
                break;
            }
            if (inBuf.size() + n > 256 * 1024) {
                inBuf.reset();
                continue;
            }
            inBuf.write(readChunk, 0, n);
            byte[] all = inBuf.toByteArray();
            int start = 0;
            for (int i = 0; i < all.length; i++) {
                if (all[i] == '\n') {
                    String line = new String(all, start, i - start, StandardCharsets.UTF_8).trim();
                    handleLauncherLineLocked(line);
                    start = i + 1;
                }
            }
            if (start > 0) {
                inBuf.reset();
                if (start < all.length) {
                    inBuf.write(all, start, all.length - start);
                }
            }
        }
    }

    private void handleLauncherLineLocked(String line) {
        if (line.isEmpty()) {
            return;
        }
        if (line.contains("\"t\":\"quiet\"") || line.contains("\"t\": \"quiet\"")) {
            quietToasts = true;
            activeToast = null;
            toastQueue.clear();
        } else if (line.contains("\"t\":\"list\"") || line.contains("\"t\": \"list\"")) {
            sendJsonLocked("{\"t\":\"list_ok\",\"rules\":0,\"boards\":0,\"presence\":false}");
        }
    }

    private void sendJsonLocked(String jsonLine) {
        if (pipe == null) {
            return;
        }
        if (!pipe.writeLine(jsonLine)) {
            pipe.close();
            pipe = null;
            launcherConnected = false;
        }
    }

    private void loadLocalUnlocked() {
        if (!Files.isRegularFile(localStorePath)) {
            return;
        }
        try {
            String text = Files.readString(localStorePath, StandardCharsets.UTF_8);
            int arrIdx = text.indexOf("\"unlocked\"");
            if (arrIdx < 0) {
                return;
            }
            int openBracket = text.indexOf('[', arrIdx);
            int closeBracket = text.indexOf(']', openBracket);
            if (openBracket < 0 || closeBracket < 0) {
                return;
            }
            String body = text.substring(openBracket + 1, closeBracket);
            Matcher m = JSON_STR_PATTERN.matcher(body);
            synchronized (lock) {
                while (m.find()) {
                    String ev = m.group(1);
                    if (PouAchievementCatalog.findByEvent(ev) != null) {
                        localUnlocked.add(ev);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private void saveLocalUnlockedLocked() {
        try {
            if (localStorePath.getParent() != null) {
                Files.createDirectories(localStorePath.getParent());
            }
            List<String> sorted = new ArrayList<>(localUnlocked);
            Collections.sort(sorted);
            StringBuilder sb = new StringBuilder(sorted.size() * 24 + 64);
            sb.append("{\n  \"version\": 1,\n  \"unlocked\": [");
            for (int i = 0; i < sorted.size(); i++) {
                if (i == 0) {
                    sb.append("\n");
                }
                sb.append("    \"").append(PouAchievementCatalog.escapeJson(sorted.get(i))).append("\"");
                sb.append(i + 1 < sorted.size() ? ",\n" : "\n  ");
            }
            sb.append("]\n}\n");
            Files.writeString(localStorePath, sb.toString(), StandardCharsets.UTF_8);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            if (pipe != null) {
                pipe.close();
                pipe = null;
            }
            launcherConnected = false;
        }
    }

    // -------------------------------------------------------------------------
    // Read-Only Reflection Helpers
    // -------------------------------------------------------------------------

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
            Field s = appViewCls.getDeclaredField("s");
            s.setAccessible(true);
            return s.get(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int countG3Owned(Object xm3, String fieldName) {
        Object g3 = getField(xm3, fieldName);
        if (g3 == null) {
            return 0;
        }
        try {
            Method l = findMethod(g3.getClass(), "l");
            if (l != null) {
                l.setAccessible(true);
                Object res = l.invoke(g3);
                if (res instanceof List<?> list) {
                    return list.size();
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static int countSg3Owned(Object xm3, String fieldName) {
        Object sg3 = getField(xm3, fieldName);
        if (sg3 == null) {
            return 0;
        }
        try {
            Method z = findMethod(sg3.getClass(), "z");
            if (z != null) {
                z.setAccessible(true);
                Object res = z.invoke(sg3);
                if (res instanceof List<?> list) {
                    return list.size();
                }
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }

    private static int readV03Field(Object obj, String fieldName) {
        if (obj == null) {
            return 0;
        }
        Object v03 = getField(obj, fieldName);
        return v03 != null ? invokeIntNoArg(v03, "d", 0) : 0;
    }

    private static int invokeIntNoArg(Object target, String name, int def) {
        if (target == null) {
            return def;
        }
        try {
            Method m = findMethod(target.getClass(), name);
            if (m != null) {
                m.setAccessible(true);
                Object v = m.invoke(target);
                if (v instanceof Number n) {
                    return n.intValue();
                }
            }
        } catch (Throwable ignored) {
        }
        return def;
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
}
