package android.media;

import pou.pc.audio.AudioDecoder;
import pou.pc.audio.PouAudioHub;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

public class AudioTrack {
    public static final int MODE_STATIC = 0;
    public static final int MODE_STREAM = 1;
    public static final int SUCCESS = 0;

    public interface OnPlaybackPositionUpdateListener {
        void onMarkerReached(AudioTrack track);

        void onPeriodicNotification(AudioTrack track);
    }

    private final int baseSampleRate;
    private final int channels;
    private volatile int playbackSampleRate;
    private volatile float leftGain = 1.0f;
    private volatile float rightGain = 1.0f;
    private volatile int markerInFrames = -1;
    private volatile OnPlaybackPositionUpdateListener positionListener;

    private short[] sampleBuffer = new short[8192];
    private int sampleCount = 0;
    private volatile int activeStreamId = 0;
    private volatile boolean playing = false;
    private volatile boolean markerFired = false;
    private Thread monitorThread;

    public AudioTrack(
            int streamType,
            int sampleRateInHz,
            int channelConfig,
            int audioFormat,
            int bufferSizeInBytes,
            int mode) {
        this.baseSampleRate = sampleRateInHz > 0 ? sampleRateInHz : 44100;
        this.playbackSampleRate = this.baseSampleRate;
        // Android CHANNEL_OUT_STEREO == 12, CHANNEL_OUT_MONO == 4
        this.channels = (channelConfig == 12) ? 2 : 1;
    }

    public static int getMinBufferSize(int sampleRateInHz, int channelConfig, int audioFormat) {
        int rate = sampleRateInHz > 0 ? sampleRateInHz : 44100;
        int ch = (channelConfig == 12) ? 2 : 1;
        return Math.max(4096, (rate / 10) * ch * 2);
    }

    public synchronized int write(short[] audioData, int offsetInShorts, int sizeInShorts) {
        if (audioData == null || sizeInShorts <= 0) {
            return 0;
        }
        ensureCapacity(sampleCount + sizeInShorts);
        System.arraycopy(audioData, offsetInShorts, sampleBuffer, sampleCount, sizeInShorts);
        sampleCount += sizeInShorts;
        if (playing && activeStreamId == 0) {
            launchBufferedStream();
        }
        return sizeInShorts;
    }

    public synchronized int write(byte[] audioData, int offsetInBytes, int sizeInBytes) {
        if (audioData == null || sizeInBytes <= 1) {
            return 0;
        }
        int shorts = sizeInBytes / 2;
        ensureCapacity(sampleCount + shorts);
        ByteBuffer.wrap(audioData, offsetInBytes, shorts * 2)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer()
                .get(sampleBuffer, sampleCount, shorts);
        sampleCount += shorts;
        if (playing && activeStreamId == 0) {
            launchBufferedStream();
        }
        return shorts * 2;
    }

    public synchronized void play() {
        playing = true;
        markerFired = false;
        if (activeStreamId > 0) {
            PouAudioHub.engine().resume(activeStreamId);
        } else if (sampleCount > 0) {
            launchBufferedStream();
        }
    }

    private void launchBufferedStream() {
        short[] copy = Arrays.copyOf(sampleBuffer, sampleCount);
        float rate = (float) playbackSampleRate / (float) baseSampleRate;
        AudioDecoder.DecodedPcm pcm = new AudioDecoder.DecodedPcm(copy, baseSampleRate, channels);
        int sid = PouAudioHub.engine().playPcm(pcm, leftGain, rightGain, 100, 0, rate);
        activeStreamId = sid;
        startMarkerMonitor(sid, copy.length / channels);
    }

    private void startMarkerMonitor(int sid, int totalFrames) {
        if (sid <= 0) {
            return;
        }
        Thread t = new Thread(() -> {
            while (playing && activeStreamId == sid) {
                int pos = PouAudioHub.engine().getStreamFramePosition(sid);
                int marker = this.markerInFrames;
                if (!markerFired && marker > 0) {
                    if ((pos >= marker) || (pos < 0 && totalFrames >= marker)) {
                        markerFired = true;
                        OnPlaybackPositionUpdateListener l = this.positionListener;
                        if (l != null) {
                            l.onMarkerReached(this);
                        }
                        break;
                    }
                }
                if (pos < 0) {
                    if (!markerFired && marker > 0) {
                        markerFired = true;
                        OnPlaybackPositionUpdateListener l = this.positionListener;
                        if (l != null) {
                            l.onMarkerReached(this);
                        }
                    }
                    break;
                }
                try {
                    Thread.sleep(15L);
                } catch (InterruptedException e) {
                    break;
                }
            }
        }, "pou-audiotrack-monitor");
        t.setDaemon(true);
        t.start();
        this.monitorThread = t;
    }

    public synchronized void pause() {
        playing = false;
        if (activeStreamId > 0) {
            PouAudioHub.engine().pause(activeStreamId);
        }
    }

    public synchronized void stop() {
        playing = false;
        if (activeStreamId > 0) {
            PouAudioHub.engine().stop(activeStreamId);
            activeStreamId = 0;
        }
    }

    public synchronized void flush() {
        sampleCount = 0;
    }

    public synchronized void release() {
        stop();
        sampleCount = 0;
        sampleBuffer = new short[0];
    }

    public int getPlaybackHeadPosition() {
        int sid = this.activeStreamId;
        if (sid <= 0) {
            return 0;
        }
        int pos = PouAudioHub.engine().getStreamFramePosition(sid);
        return Math.max(0, pos);
    }

    public int setNotificationMarkerPosition(int markerInFrames) {
        this.markerInFrames = markerInFrames;
        this.markerFired = false;
        return SUCCESS;
    }

    public void setPlaybackPositionUpdateListener(OnPlaybackPositionUpdateListener listener) {
        this.positionListener = listener;
    }

    public int setPlaybackRate(int sampleRateInHz) {
        if (sampleRateInHz > 0) {
            this.playbackSampleRate = sampleRateInHz;
            int sid = this.activeStreamId;
            if (sid > 0) {
                PouAudioHub.engine().setRate(sid, (float) sampleRateInHz / (float) baseSampleRate);
            }
        }
        return SUCCESS;
    }

    public int setStereoVolume(float leftGain, float rightGain) {
        this.leftGain = leftGain;
        this.rightGain = rightGain;
        int sid = this.activeStreamId;
        if (sid > 0) {
            PouAudioHub.engine().setVolume(sid, leftGain, rightGain);
        }
        return SUCCESS;
    }

    private void ensureCapacity(int needed) {
        if (needed > sampleBuffer.length) {
            int newCap = Math.max(needed, sampleBuffer.length * 2);
            sampleBuffer = Arrays.copyOf(sampleBuffer, newCap);
        }
    }
}
