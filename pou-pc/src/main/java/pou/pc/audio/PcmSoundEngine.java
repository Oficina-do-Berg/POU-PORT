package pou.pc.audio;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Pure-Java real-time software audio mixer and capture backend for Pou PC.
 *
 * <p>Replaces Android's {@code SoundPool}, {@code MediaPlayer}, {@code AudioTrack},
 * and {@code AudioRecord} using standard Java Sound ({@code javax.sound.sampled}):
 * <ul>
 *   <li><b>SoundPool SFX</b>: Polyphonic voice mixer with per-stream left/right volume,
 *       priority eviction, looping ({@code 0}, {@code -1}, or {@code N > 0}), live {@code setRate},
 *       and software linear-interpolation resampling for arbitrary {@code rate} in {@code [0.5f, 2.0f]}
 *       across any source sample rate (8287 Hz, 22050 Hz, 44100 Hz, 48000 Hz, etc.).</li>
 *   <li><b>MediaPlayer BGM</b>: Streaming ({@link AudioDecoder.PcmStream}) or cached
 *       ({@link AudioDecoder.DecodedPcm}) background music channel with seamless looping,
 *       pause/resume, and volume control.</li>
 *   <li><b>AudioRecord Mic Capture</b>: {@link TargetDataLine} 16-bit PCM capture with
 *       automatic graceful silence fallback when no microphone is connected or accessible.</li>
 * </ul>
 */
public final class PcmSoundEngine implements AutoCloseable {

    public static final int OUTPUT_SAMPLE_RATE = 44100;
    public static final int OUTPUT_CHANNELS = 2;
    public static final int DEFAULT_MAX_STREAMS = 50;
    public static final float MIN_RATE = 0.5f;
    public static final float MAX_RATE = 2.0f;

    private static final int MIX_CHUNK_FRAMES = 512;
    private static final int HARDWARE_BUFFER_FRAMES = 4096;
    private static final AudioFormat OUTPUT_FORMAT = new AudioFormat(
            AudioFormat.Encoding.PCM_SIGNED,
            OUTPUT_SAMPLE_RATE,
            16,
            OUTPUT_CHANNELS,
            OUTPUT_CHANNELS * 2,
            OUTPUT_SAMPLE_RATE,
            false
    );

    private final int maxStreams;
    private final Map<Integer, AudioDecoder.DecodedPcm> soundBank = new ConcurrentHashMap<>();
    private final AtomicInteger nextSoundId = new AtomicInteger(1);
    private final AtomicInteger nextStreamId = new AtomicInteger(1);

    private final Object mixerLock = new Object();
    private final LinkedHashMap<Integer, VoiceState> activeVoices = new LinkedHashMap<>();
    private MusicState musicState;

    private float[] mixScratch = new float[MIX_CHUNK_FRAMES * OUTPUT_CHANNELS];
    private final boolean outputThreadEnabled;
    private final SourceDataLine outputLine;
    private final boolean audioOutputAvailable;
    private Thread mixerThread;
    private volatile boolean closed;

    /**
     * Creates and starts a live audio engine using the default system output device.
     * Falls back silently to software-only mixing if no audio output device is available.
     */
    public PcmSoundEngine() {
        this(DEFAULT_MAX_STREAMS, true);
    }

    /**
     * Creates a headless software mixer without opening a hardware {@code SourceDataLine}
     * or spawning a background thread. Call {@link #renderMix(short[], int)} manually to advance audio.
     */
    public static PcmSoundEngine createHeadless(int maxStreams) {
        return new PcmSoundEngine(maxStreams, false);
    }

    public PcmSoundEngine(int maxStreams, boolean startOutputThread) {
        if (maxStreams <= 0) {
            throw new IllegalArgumentException("maxStreams must be positive: " + maxStreams);
        }
        this.maxStreams = maxStreams;
        this.outputThreadEnabled = startOutputThread;

        if (startOutputThread) {
            SourceDataLine line = tryOpenOutputLine();
            this.outputLine = line;
            this.audioOutputAvailable = (line != null);
            this.mixerThread = new Thread(this::runMixerLoop, "pou-pcm-mixer");
            this.mixerThread.setDaemon(true);
            this.mixerThread.setPriority(Math.min(Thread.MAX_PRIORITY, Thread.NORM_PRIORITY + 2));
            this.mixerThread.start();
        } else {
            this.outputLine = null;
            this.audioOutputAvailable = false;
        }
    }

    private static SourceDataLine tryOpenOutputLine() {
        try {
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, OUTPUT_FORMAT);
            if (!AudioSystem.isLineSupported(info)) {
                return null;
            }
            SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info);
            line.open(OUTPUT_FORMAT, HARDWARE_BUFFER_FRAMES * OUTPUT_CHANNELS * 2);
            line.start();
            return line;
        } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
            return null;
        }
    }

    public boolean isAudioOutputAvailable() {
        return audioOutputAvailable;
    }

    // -------------------------------------------------------------------------
    // SoundBank & SoundPool-style SFX API
    // -------------------------------------------------------------------------

    /**
     * Decodes an encoded sound effect (.ogg, .mp3, .wav) into memory and returns its {@code soundId} (>= 1).
     */
    public int loadSound(byte[] encodedBytes) throws IOException, UnsupportedAudioFileException {
        return loadSound(AudioDecoder.decode(encodedBytes));
    }

    /**
     * Decodes an encoded sound effect stream into memory and returns its {@code soundId} (>= 1).
     */
    public int loadSound(InputStream inputStream) throws IOException, UnsupportedAudioFileException {
        return loadSound(AudioDecoder.decode(inputStream));
    }

    /**
     * Registers already-decoded 16-bit PCM into the sound bank and returns its {@code soundId} (>= 1).
     */
    public int loadSound(AudioDecoder.DecodedPcm pcm) {
        if (pcm == null) {
            throw new IllegalArgumentException("pcm must not be null");
        }
        if (closed) {
            return 0;
        }
        int id = nextSoundId.getAndIncrement();
        soundBank.put(id, pcm);
        return id;
    }

    public boolean unloadSound(int soundId) {
        return soundBank.remove(soundId) != null;
    }

    public AudioDecoder.DecodedPcm getSound(int soundId) {
        return soundBank.get(soundId);
    }

    /**
     * Plays a loaded sound effect by {@code soundId}.
     *
     * @param soundId     ID returned by {@link #loadSound}
     * @param leftVolume  left channel gain [0.0f .. 2.0f]
     * @param rightVolume right channel gain [0.0f .. 2.0f]
     * @param priority    stream priority (higher values resist eviction when polyphony cap is reached)
     * @param loop        0 = play once, -1 = loop forever, N > 0 = repeat N extra times
     * @param rate        playback speed/pitch multiplier, clamped to [0.5f, 2.0f]
     * @return {@code streamId} (>= 1), or 0 if {@code soundId} was not found or engine is closed
     */
    public int play(int soundId, float leftVolume, float rightVolume, int priority, int loop, float rate) {
        if (closed) {
            return 0;
        }
        AudioDecoder.DecodedPcm pcm = soundBank.get(soundId);
        if (pcm == null) {
            return 0;
        }
        return playPcm(pcm, leftVolume, rightVolume, priority, loop, rate);
    }

    /**
     * Plays raw 16-bit PCM samples directly (useful for recorded {@code AudioRecord} / {@code AudioTrack} voice playback).
     */
    public int playPcm(
            short[] samples,
            int sampleRate,
            int channels,
            float leftVolume,
            float rightVolume,
            int priority,
            int loop,
            float rate) {
        if (closed || samples == null || samples.length == 0) {
            return 0;
        }
        return playPcm(new AudioDecoder.DecodedPcm(samples, sampleRate, channels),
                leftVolume, rightVolume, priority, loop, rate);
    }

    public int playPcm(
            AudioDecoder.DecodedPcm pcm,
            float leftVolume,
            float rightVolume,
            int priority,
            int loop,
            float rate) {
        if (closed || pcm == null || pcm.frameCount() == 0) {
            return 0;
        }

        int streamId = nextStreamId.getAndIncrement();
        VoiceState voice = new VoiceState(
                streamId,
                pcm,
                clampVolume(leftVolume),
                clampVolume(rightVolume),
                priority,
                normalizeLoopCount(loop),
                clampRate(rate)
        );

        synchronized (mixerLock) {
            if (closed) {
                return 0;
            }
            if (activeVoices.size() >= maxStreams) {
                evictLowestPriorityVoice();
            }
            activeVoices.put(streamId, voice);
        }
        return streamId;
    }

    private void evictLowestPriorityVoice() {
        VoiceState victim = null;
        for (VoiceState v : activeVoices.values()) {
            if (victim == null || v.priority < victim.priority
                    || (v.priority == victim.priority && v.streamId < victim.streamId)) {
                victim = v;
            }
        }
        if (victim != null) {
            activeVoices.remove(victim.streamId);
        }
    }

    public void stop(int streamId) {
        if (streamId <= 0) {
            return;
        }
        synchronized (mixerLock) {
            activeVoices.remove(streamId);
        }
    }

    public void pause(int streamId) {
        if (streamId <= 0) {
            return;
        }
        synchronized (mixerLock) {
            VoiceState v = activeVoices.get(streamId);
            if (v != null) {
                v.paused = true;
            }
        }
    }

    public void resume(int streamId) {
        if (streamId <= 0) {
            return;
        }
        synchronized (mixerLock) {
            VoiceState v = activeVoices.get(streamId);
            if (v != null) {
                v.paused = false;
            }
        }
    }

    public void setVolume(int streamId, float leftVolume, float rightVolume) {
        if (streamId <= 0) {
            return;
        }
        float lv = clampVolume(leftVolume);
        float rv = clampVolume(rightVolume);
        synchronized (mixerLock) {
            VoiceState v = activeVoices.get(streamId);
            if (v != null) {
                v.leftVolume = lv;
                v.rightVolume = rv;
            }
        }
    }

    public void setRate(int streamId, float rate) {
        if (streamId <= 0) {
            return;
        }
        float clamped = clampRate(rate);
        synchronized (mixerLock) {
            VoiceState v = activeVoices.get(streamId);
            if (v != null) {
                v.rate = clamped;
            }
        }
    }

    public void setLoop(int streamId, int loop) {
        if (streamId <= 0) {
            return;
        }
        int normalized = normalizeLoopCount(loop);
        synchronized (mixerLock) {
            VoiceState v = activeVoices.get(streamId);
            if (v != null) {
                v.remainingLoops = normalized;
            }
        }
    }

    public void setPriority(int streamId, int priority) {
        if (streamId <= 0) {
            return;
        }
        synchronized (mixerLock) {
            VoiceState v = activeVoices.get(streamId);
            if (v != null) {
                v.priority = priority;
            }
        }
    }

    public void pauseAll() {
        synchronized (mixerLock) {
            for (VoiceState v : activeVoices.values()) {
                v.paused = true;
            }
        }
    }

    public void resumeAll() {
        synchronized (mixerLock) {
            for (VoiceState v : activeVoices.values()) {
                v.paused = false;
            }
        }
    }

    public void stopAll() {
        synchronized (mixerLock) {
            activeVoices.clear();
        }
    }

    public boolean isStreamPlaying(int streamId) {
        if (streamId <= 0) {
            return false;
        }
        synchronized (mixerLock) {
            VoiceState v = activeVoices.get(streamId);
            return v != null && !v.paused;
        }
    }

    /**
     * Returns the current integer frame position in the source PCM buffer for {@code streamId},
     * or {@code -1} if the stream is no longer active. Useful for syncing Pou's mouth animation
     * during {@code AudioTrack}-style voice playback.
     */
    public int getStreamFramePosition(int streamId) {
        if (streamId <= 0) {
            return -1;
        }
        synchronized (mixerLock) {
            VoiceState v = activeVoices.get(streamId);
            return v == null ? -1 : (int) v.framePos;
        }
    }

    public int getActiveStreamCount() {
        synchronized (mixerLock) {
            return activeVoices.size();
        }
    }

    // -------------------------------------------------------------------------
    // MediaPlayer-style Background Music API
    // -------------------------------------------------------------------------

    /**
     * Streams and plays background music from encoded audio bytes (.mp3, .ogg, .wav).
     * Stops and releases any previously active music track.
     */
    public void playMusic(byte[] encodedBytes, boolean looping)
            throws IOException, UnsupportedAudioFileException {
        if (closed) {
            return;
        }
        AudioDecoder.PcmStream stream = AudioDecoder.openStream(encodedBytes);
        startMusicStream(stream, looping);
    }

    /**
     * Plays background music from a pre-decoded cached {@link AudioDecoder.DecodedPcm}.
     */
    public void playMusic(AudioDecoder.DecodedPcm pcm, boolean looping) {
        if (closed) {
            return;
        }
        startMusicStream(AudioDecoder.wrapPcm(pcm), looping);
    }

    private void startMusicStream(AudioDecoder.PcmStream stream, boolean looping) {
        MusicState next = new MusicState(stream, looping);
        MusicState old;
        synchronized (mixerLock) {
            if (closed) {
                streamCloseQuietly(stream);
                return;
            }
            old = this.musicState;
            if (old != null) {
                next.leftVolume = old.leftVolume;
                next.rightVolume = old.rightVolume;
            }
            this.musicState = next;
        }
        if (old != null) {
            old.closeQuietly();
        }
    }

    public void pauseMusic() {
        synchronized (mixerLock) {
            if (musicState != null) {
                musicState.paused = true;
            }
        }
    }

    public void resumeMusic() {
        synchronized (mixerLock) {
            if (musicState != null) {
                musicState.paused = false;
            }
        }
    }

    public void stopMusic() {
        MusicState old;
        synchronized (mixerLock) {
            old = this.musicState;
            this.musicState = null;
        }
        if (old != null) {
            old.closeQuietly();
        }
    }

    public void setMusicVolume(float volume) {
        setMusicVolume(volume, volume);
    }

    public void setMusicVolume(float leftVolume, float rightVolume) {
        float lv = clampVolume(leftVolume);
        float rv = clampVolume(rightVolume);
        synchronized (mixerLock) {
            if (musicState != null) {
                musicState.leftVolume = lv;
                musicState.rightVolume = rv;
            }
        }
    }

    public boolean isMusicPlaying() {
        synchronized (mixerLock) {
            return musicState != null && !musicState.paused && !musicState.finished;
        }
    }

    public boolean isMusicPaused() {
        synchronized (mixerLock) {
            return musicState != null && musicState.paused;
        }
    }

    // -------------------------------------------------------------------------
    // Software Mixing & Resampling Core
    // -------------------------------------------------------------------------

    /**
     * Renders {@code frames} stereo frames (44100 Hz, 16-bit interleaved L/R) into {@code stereoOut}
     * by mixing all active SFX voices and the active background music track.
     *
     * <p>Exposed publicly so automated tests and custom audio sinks can inspect exact resampled
     * and mixed PCM output deterministically without relying on audio hardware.
     */
    public void renderMix(short[] stereoOut, int frames) {
        if (frames <= 0) {
            return;
        }
        int neededSamples = frames * OUTPUT_CHANNELS;
        if (stereoOut.length < neededSamples) {
            throw new IllegalArgumentException(
                    "stereoOut length " + stereoOut.length + " < needed " + neededSamples);
        }

        MusicState finishedMusic = null;
        synchronized (mixerLock) {
            if (mixScratch.length < neededSamples) {
                mixScratch = new float[neededSamples];
            }
            Arrays.fill(mixScratch, 0, neededSamples, 0.0f);

            Iterator<VoiceState> it = activeVoices.values().iterator();
            while (it.hasNext()) {
                VoiceState voice = it.next();
                if (!voice.paused) {
                    voice.mixInto(mixScratch, frames);
                    if (voice.finished) {
                        it.remove();
                    }
                }
            }

            if (musicState != null && !musicState.paused && !musicState.finished) {
                musicState.mixInto(mixScratch, frames);
                if (musicState.finished) {
                    finishedMusic = musicState;
                    musicState = null;
                }
            }

            for (int i = 0; i < neededSamples; i++) {
                int s = Math.round(mixScratch[i]);
                if (s > 32767) {
                    s = 32767;
                } else if (s < -32768) {
                    s = -32768;
                }
                stereoOut[i] = (short) s;
            }
        }

        if (finishedMusic != null) {
            finishedMusic.closeQuietly();
        }
    }

    private void runMixerLoop() {
        short[] pcmChunk = new short[MIX_CHUNK_FRAMES * OUTPUT_CHANNELS];
        byte[] byteChunk = new byte[MIX_CHUNK_FRAMES * OUTPUT_CHANNELS * 2];
        ByteBuffer bb = ByteBuffer.wrap(byteChunk).order(ByteOrder.LITTLE_ENDIAN);
        long sleepMs = Math.max(1L, (MIX_CHUNK_FRAMES * 1000L) / OUTPUT_SAMPLE_RATE);

        while (!closed) {
            renderMix(pcmChunk, MIX_CHUNK_FRAMES);

            if (outputLine != null) {
                bb.clear();
                bb.asShortBuffer().put(pcmChunk);
                outputLine.write(byteChunk, 0, byteChunk.length);
            } else {
                try {
                    Thread.sleep(sleepMs);
                } catch (InterruptedException e) {
                    if (closed) {
                        break;
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // AudioRecord-style Microphone Capture API (with graceful silence fallback)
    // -------------------------------------------------------------------------

    /**
     * Checks whether the host OS exposes a supported {@link TargetDataLine} for the requested format.
     */
    public static boolean isMicrophoneAvailable(int sampleRate, int channels) {
        AudioFormat fmt = new AudioFormat(
                AudioFormat.Encoding.PCM_SIGNED,
                sampleRate,
                16,
                channels,
                channels * 2,
                sampleRate,
                false
        );
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, fmt);
        return AudioSystem.isLineSupported(info);
    }

    /**
     * Opens a microphone capture session for the given sample rate and channel count (e.g. 44100 Hz, mono).
     * Never throws if no microphone is present or permission is denied; instead falls back silently
     * to delivering zeroed (silent) PCM frames paced at real-time speed.
     */
    public CaptureSession openCapture(int sampleRate, int channels) {
        return new CaptureSession(sampleRate, channels, false);
    }

    /**
     * Opens a capture session forced into silence-fallback mode (useful for deterministic testing).
     */
    public CaptureSession openSilentCapture(int sampleRate, int channels) {
        return new CaptureSession(sampleRate, channels, true);
    }

    /**
     * Microphone capture handle replacing Android's {@code AudioRecord}.
     */
    public static final class CaptureSession implements AutoCloseable {
        private final int sampleRate;
        private final int channels;
        private final TargetDataLine line;
        private final boolean hardwareActive;
        private byte[] byteScratch = new byte[4096];
        private volatile boolean closed;

        private CaptureSession(int sampleRate, int channels, boolean forceSilentFallback) {
            if (sampleRate <= 0 || (channels != 1 && channels != 2)) {
                throw new IllegalArgumentException(
                        "Invalid capture format: rate=" + sampleRate + ", ch=" + channels);
            }
            this.sampleRate = sampleRate;
            this.channels = channels;

            TargetDataLine opened = null;
            if (!forceSilentFallback) {
                opened = tryOpenTargetLine(sampleRate, channels);
            }
            this.line = opened;
            this.hardwareActive = (opened != null);
        }

        private static TargetDataLine tryOpenTargetLine(int sampleRate, int channels) {
            AudioFormat fmt = new AudioFormat(
                    AudioFormat.Encoding.PCM_SIGNED,
                    sampleRate,
                    16,
                    channels,
                    channels * 2,
                    sampleRate,
                    false
            );
            try {
                DataLine.Info info = new DataLine.Info(TargetDataLine.class, fmt);
                if (!AudioSystem.isLineSupported(info)) {
                    return null;
                }
                TargetDataLine tdl = (TargetDataLine) AudioSystem.getLine(info);
                int bufferBytes = Math.max(4096, (sampleRate / 5) * channels * 2);
                tdl.open(fmt, bufferBytes);
                tdl.start();
                return tdl;
            } catch (LineUnavailableException | IllegalArgumentException | SecurityException e) {
                return null;
            }
        }

        /**
         * Returns {@code true} if capturing from real microphone hardware, or {@code false}
         * if running in graceful silence fallback mode.
         */
        public boolean isHardwareActive() {
            return hardwareActive;
        }

        /**
         * Reads up to {@code sampleCount} 16-bit signed PCM samples into {@code dst[offset .. offset + sampleCount)}.
         * In fallback silence mode, writes zeros and sleeps the corresponding real-time duration so
         * caller recording loops never crash or spin CPU.
         *
         * @return number of samples written to {@code dst}, or {@code 0} once closed
         */
        public int read(short[] dst, int offset, int sampleCount) {
            if (closed || sampleCount <= 0) {
                return 0;
            }
            if (offset < 0 || offset + sampleCount > dst.length) {
                throw new IndexOutOfBoundsException("dst bounds exceeded");
            }

            if (!hardwareActive || line == null) {
                Arrays.fill(dst, offset, offset + sampleCount, (short) 0);
                long frames = Math.max(1L, sampleCount / channels);
                long sleepMs = Math.max(1L, (frames * 1000L) / sampleRate);
                try {
                    Thread.sleep(sleepMs);
                } catch (InterruptedException ignored) {
                }
                return closed ? 0 : sampleCount;
            }

            int frameAlignedSamples = (sampleCount / channels) * channels;
            int bytesNeeded = frameAlignedSamples * 2;
            if (bytesNeeded == 0) {
                return 0;
            }
            if (byteScratch.length < bytesNeeded) {
                byteScratch = new byte[bytesNeeded];
            }
            int bytesRead = line.read(byteScratch, 0, bytesNeeded);
            if (bytesRead <= 0) {
                return 0;
            }
            int samplesRead = (bytesRead / (channels * 2)) * channels;
            ByteBuffer.wrap(byteScratch, 0, samplesRead * 2)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .asShortBuffer()
                    .get(dst, offset, samplesRead);
            return samplesRead;
        }

        @Override
        public void close() {
            if (!closed) {
                closed = true;
                if (line != null) {
                    try {
                        line.stop();
                    } catch (RuntimeException ignored) {
                    }
                    try {
                        line.close();
                    } catch (RuntimeException ignored) {
                    }
                }
            }
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;

        Thread t = this.mixerThread;
        if (t != null) {
            t.interrupt();
        }
        if (outputLine != null) {
            try {
                outputLine.stop();
            } catch (RuntimeException ignored) {
            }
            try {
                outputLine.close();
            } catch (RuntimeException ignored) {
            }
        }

        MusicState oldMusic;
        synchronized (mixerLock) {
            activeVoices.clear();
            oldMusic = this.musicState;
            this.musicState = null;
        }
        if (oldMusic != null) {
            oldMusic.closeQuietly();
        }
        soundBank.clear();

        if (t != null && t != Thread.currentThread()) {
            try {
                t.join(500);
            } catch (InterruptedException ignored) {
            }
        }
    }

    // -------------------------------------------------------------------------
    // Helpers & Internal Mixer Voices
    // -------------------------------------------------------------------------

    public static float clampRate(float rate) {
        if (Float.isNaN(rate)) {
            return 1.0f;
        }
        return Math.max(MIN_RATE, Math.min(MAX_RATE, rate));
    }

    private static float clampVolume(float volume) {
        if (Float.isNaN(volume)) {
            return 0.0f;
        }
        return Math.max(0.0f, Math.min(2.0f, volume));
    }

    private static int normalizeLoopCount(int loop) {
        return loop < 0 ? -1 : loop;
    }

    private static void streamCloseQuietly(AudioDecoder.PcmStream stream) {
        try {
            stream.close();
        } catch (IOException ignored) {
        }
    }

    private static final class VoiceState {
        final int streamId;
        final AudioDecoder.DecodedPcm pcm;
        final int totalFrames;
        final int channels;
        final double baseStep;

        float leftVolume;
        float rightVolume;
        int priority;
        int remainingLoops;
        float rate;

        double framePos;
        boolean paused;
        boolean finished;

        VoiceState(
                int streamId,
                AudioDecoder.DecodedPcm pcm,
                float leftVolume,
                float rightVolume,
                int priority,
                int remainingLoops,
                float rate) {
            this.streamId = streamId;
            this.pcm = pcm;
            this.totalFrames = pcm.frameCount();
            this.channels = pcm.channels();
            this.baseStep = (double) pcm.sampleRate() / OUTPUT_SAMPLE_RATE;
            this.leftVolume = leftVolume;
            this.rightVolume = rightVolume;
            this.priority = priority;
            this.remainingLoops = remainingLoops;
            this.rate = rate;
        }

        void mixInto(float[] mix, int frames) {
            if (finished || totalFrames <= 0) {
                finished = true;
                return;
            }

            final short[] samples = pcm.samples();
            final double step = baseStep * rate;
            final float lv = leftVolume;
            final float rv = rightVolume;
            double pos = this.framePos;

            for (int f = 0; f < frames; f++) {
                if (pos >= totalFrames) {
                    if (remainingLoops == -1) {
                        pos %= totalFrames;
                    } else if (remainingLoops > 0) {
                        remainingLoops--;
                        pos %= totalFrames;
                    } else {
                        finished = true;
                        break;
                    }
                }

                int i0 = (int) pos;
                double frac = pos - i0;
                int i1 = i0 + 1;
                boolean wrapLoop = remainingLoops != 0;
                if (i1 >= totalFrames) {
                    i1 = wrapLoop ? 0 : -1;
                }

                float l0;
                float r0;
                float l1;
                float r1;
                if (channels == 1) {
                    l0 = samples[i0];
                    r0 = l0;
                    l1 = (i1 >= 0) ? samples[i1] : 0.0f;
                    r1 = l1;
                } else {
                    int base0 = i0 << 1;
                    l0 = samples[base0];
                    r0 = samples[base0 + 1];
                    if (i1 >= 0) {
                        int base1 = i1 << 1;
                        l1 = samples[base1];
                        r1 = samples[base1 + 1];
                    } else {
                        l1 = 0.0f;
                        r1 = 0.0f;
                    }
                }

                float l = (float) (l0 + (l1 - l0) * frac);
                float r = (float) (r0 + (r1 - r0) * frac);

                int outIdx = f << 1;
                mix[outIdx] += l * lv;
                mix[outIdx + 1] += r * rv;

                pos += step;
            }

            this.framePos = pos;
        }
    }

    private static final class MusicState {
        private static final int STREAM_CHUNK_FRAMES = 2048;

        final AudioDecoder.PcmStream stream;
        final int channels;
        final double step;
        final boolean looping;

        final short[] chunk;
        int validFrames;
        double framePos;
        boolean eofReached;

        float leftVolume = 1.0f;
        float rightVolume = 1.0f;
        boolean paused;
        boolean finished;

        MusicState(AudioDecoder.PcmStream stream, boolean looping) {
            this.stream = stream;
            this.channels = stream.channels();
            this.step = (double) stream.sampleRate() / OUTPUT_SAMPLE_RATE;
            this.looping = looping;
            this.chunk = new short[STREAM_CHUNK_FRAMES * this.channels];
        }

        void mixInto(float[] mix, int frames) {
            if (finished) {
                return;
            }

            final float lv = leftVolume;
            final float rv = rightVolume;

            for (int f = 0; f < frames; f++) {
                if ((int) framePos + 1 >= validFrames && !eofReached) {
                    refillChunk();
                }

                if ((int) framePos >= validFrames) {
                    finished = true;
                    break;
                }

                int i0 = (int) framePos;
                double frac = framePos - i0;
                int i1 = i0 + 1;
                boolean hasNext = i1 < validFrames;

                float l0;
                float r0;
                float l1;
                float r1;
                if (channels == 1) {
                    l0 = chunk[i0];
                    r0 = l0;
                    l1 = hasNext ? chunk[i1] : 0.0f;
                    r1 = l1;
                } else {
                    int base0 = i0 << 1;
                    l0 = chunk[base0];
                    r0 = chunk[base0 + 1];
                    if (hasNext) {
                        int base1 = i1 << 1;
                        l1 = chunk[base1];
                        r1 = chunk[base1 + 1];
                    } else {
                        l1 = 0.0f;
                        r1 = 0.0f;
                    }
                }

                float l = (float) (l0 + (l1 - l0) * frac);
                float r = (float) (r0 + (r1 - r0) * frac);

                int outIdx = f << 1;
                mix[outIdx] += l * lv;
                mix[outIdx + 1] += r * rv;

                framePos += step;
            }
        }

        private void refillChunk() {
            int keepStart = Math.min((int) framePos, validFrames);
            int keptFrames = validFrames - keepStart;
            if (keptFrames > 0 && keepStart > 0) {
                System.arraycopy(chunk, keepStart * channels, chunk, 0, keptFrames * channels);
            }
            framePos -= keepStart;
            validFrames = keptFrames;

            try {
                while (validFrames < STREAM_CHUNK_FRAMES) {
                    int space = STREAM_CHUNK_FRAMES - validFrames;
                    int read = stream.readFrames(chunk, validFrames, space);
                    if (read == -1) {
                        if (looping) {
                            stream.rewind();
                            int afterRewind = stream.readFrames(chunk, validFrames, space);
                            if (afterRewind <= 0) {
                                eofReached = true;
                                break;
                            }
                            validFrames += afterRewind;
                        } else {
                            eofReached = true;
                            break;
                        }
                    } else if (read == 0) {
                        break;
                    } else {
                        validFrames += read;
                    }
                }
            } catch (IOException e) {
                eofReached = true;
            }
        }

        void closeQuietly() {
            streamCloseQuietly(stream);
        }
    }
}
