package android.media;

import pou.pc.audio.PcmSoundEngine;
import pou.pc.audio.PouAudioHub;

public class AudioRecord {
    public static final int STATE_UNINITIALIZED = 0;
    public static final int STATE_INITIALIZED = 1;
    public static final int RECORDSTATE_STOPPED = 1;
    public static final int RECORDSTATE_RECORDING = 3;
    public static final int SUCCESS = 0;

    private final int sampleRate;
    private final int channels;
    private volatile PcmSoundEngine.CaptureSession session;
    private volatile int recordingState = RECORDSTATE_STOPPED;
    private volatile int state = STATE_INITIALIZED;

    public AudioRecord(int audioSource, int sampleRateInHz, int channelConfig, int audioFormat, int bufferSizeInBytes) {
        this.sampleRate = sampleRateInHz > 0 ? sampleRateInHz : 44100;
        // Android AudioFormat.CHANNEL_IN_STEREO == 12, CHANNEL_IN_MONO == 16
        this.channels = (channelConfig == 12) ? 2 : 1;
    }

    public static int getMinBufferSize(int sampleRateInHz, int channelConfig, int audioFormat) {
        int rate = sampleRateInHz > 0 ? sampleRateInHz : 44100;
        int ch = (channelConfig == 12) ? 2 : 1;
        return Math.max(4096, (rate / 10) * ch * 2);
    }

    public synchronized void startRecording() {
        if (state != STATE_INITIALIZED) {
            return;
        }
        if (session == null) {
            session = PouAudioHub.engine().openCapture(sampleRate, channels);
        }
        recordingState = RECORDSTATE_RECORDING;
    }

    public int read(short[] audioData, int offsetInShorts, int sizeInShorts) {
        PcmSoundEngine.CaptureSession s = this.session;
        if (s == null || recordingState != RECORDSTATE_RECORDING) {
            return 0;
        }
        return s.read(audioData, offsetInShorts, sizeInShorts);
    }

    public synchronized void stop() {
        recordingState = RECORDSTATE_STOPPED;
        PcmSoundEngine.CaptureSession s = this.session;
        this.session = null;
        if (s != null) {
            s.close();
        }
    }

    public synchronized void release() {
        stop();
        state = STATE_UNINITIALIZED;
    }

    public int getState() {
        return state;
    }

    public int getRecordingState() {
        return recordingState;
    }
}
