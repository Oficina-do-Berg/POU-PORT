package pou.pc.audio;

/**
 * Shared singleton holder for the PC {@link PcmSoundEngine} so {@code SoundPool},
 * {@code MediaPlayer}, {@code AudioTrack}, and {@code AudioRecord} share one mixer line.
 */
public final class PouAudioHub {

    private static volatile PcmSoundEngine instance;

    private PouAudioHub() {
    }

    public static PcmSoundEngine engine() {
        PcmSoundEngine e = instance;
        if (e == null) {
            synchronized (PouAudioHub.class) {
                e = instance;
                if (e == null) {
                    e = new PcmSoundEngine(64, true);
                    instance = e;
                }
            }
        }
        return e;
    }

    public static synchronized void shutdown() {
        if (instance != null) {
            instance.close();
            instance = null;
        }
    }
}
