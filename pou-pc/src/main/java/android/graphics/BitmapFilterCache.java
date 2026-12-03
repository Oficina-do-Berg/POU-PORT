package android.graphics;

import java.awt.image.BufferedImage;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Bounded LRU cache for {@link ColorFilter}-transformed {@link Bitmap} images.
 * Uses {@code setRGB} instead of stealing {@code DataBufferInt} so every filtered sprite
 * remains GPU-managed and eligible for Direct3D VRAM acceleration at high FPS.
 */
final class BitmapFilterCache {
    private static final int MAX_ENTRIES = 256;
    private static final long MAX_BYTES = 64L * 1024L * 1024L;

    private record CacheKey(long bitmapId, int mutationVersion, ColorFilter filter) {}

    private static final Map<CacheKey, BufferedImage> CACHE = new LinkedHashMap<>(64, 0.75f, true);
    private static long currentBytes = 0;

    private BitmapFilterCache() {}

    static BufferedImage getFiltered(Bitmap bitmap, ColorFilter filter) {
        BufferedImage srcImg = bitmap.internalGetBufferedImage();
        if (filter == null) {
            return srcImg;
        }
        CacheKey key = new CacheKey(bitmap.internalGetId(), bitmap.internalGetMutationVersion(), filter);
        synchronized (CACHE) {
            BufferedImage hit = CACHE.get(key);
            if (hit != null) {
                return hit;
            }
        }

        int w = srcImg.getWidth();
        int h = srcImg.getHeight();
        int[] srcPixels = bitmap.internalReadPixelsCopy();
        int[] dstPixels = new int[w * h];
        filter.filterPixels(srcPixels, dstPixels, w * h);

        BufferedImage filtered = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        filtered.setRGB(0, 0, w, h, dstPixels, 0, w);

        long entryBytes = (long) w * h * 4L;
        synchronized (CACHE) {
            CACHE.put(key, filtered);
            currentBytes += entryBytes;
            evictIfNeeded();
        }
        return filtered;
    }

    static void evictBitmap(long bitmapId) {
        synchronized (CACHE) {
            Iterator<Map.Entry<CacheKey, BufferedImage>> it = CACHE.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<CacheKey, BufferedImage> e = it.next();
                if (e.getKey().bitmapId == bitmapId) {
                    BufferedImage img = e.getValue();
                    currentBytes -= (long) img.getWidth() * img.getHeight() * 4L;
                    it.remove();
                }
            }
        }
    }

    static void clear() {
        synchronized (CACHE) {
            CACHE.clear();
            currentBytes = 0;
        }
    }

    static int size() {
        synchronized (CACHE) {
            return CACHE.size();
        }
    }

    private static void evictIfNeeded() {
        Iterator<Map.Entry<CacheKey, BufferedImage>> it = CACHE.entrySet().iterator();
        while ((CACHE.size() > MAX_ENTRIES || currentBytes > MAX_BYTES) && it.hasNext()) {
            Map.Entry<CacheKey, BufferedImage> eldest = it.next();
            BufferedImage img = eldest.getValue();
            currentBytes -= (long) img.getWidth() * img.getHeight() * 4L;
            it.remove();
        }
    }
}
