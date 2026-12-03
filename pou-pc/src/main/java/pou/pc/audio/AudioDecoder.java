package pou.pc.audio;

import com.jcraft.jogg.Packet;
import com.jcraft.jogg.Page;
import com.jcraft.jogg.StreamState;
import com.jcraft.jogg.SyncState;
import com.jcraft.jorbis.Block;
import com.jcraft.jorbis.Comment;
import com.jcraft.jorbis.DspState;
import com.jcraft.jorbis.Info;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.DecoderException;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * Pure-Java decoder for Ogg Vorbis (.ogg), MPEG Layer I/II/III (.mp3), and WAV (.wav)
 * into signed 16-bit interleaved PCM ({@code short[]}).
 *
 * <p>Uses JOrbis directly for Ogg Vorbis (supporting arbitrary sample rates such as 8287 Hz,
 * 22050 Hz, 44100 Hz, and 48000 Hz, as well as short single-page SFX) and JLayer directly
 * for MP3 (MPEG-1/2/2.5 mono and stereo with ID3v2 headers).
 */
public final class AudioDecoder {

    /**
     * Immutable container for decoded 16-bit signed PCM audio.
     *
     * @param samples    interleaved 16-bit signed PCM samples (length = frameCount * channels)
     * @param sampleRate sample rate in Hz (e.g. 8287, 22050, 44100, 48000)
     * @param channels   channel count (1 = mono, 2 = stereo)
     */
    public record DecodedPcm(short[] samples, int sampleRate, int channels) {
        public DecodedPcm {
            if (samples == null) {
                throw new IllegalArgumentException("samples must not be null");
            }
            if (sampleRate <= 0) {
                throw new IllegalArgumentException("sampleRate must be positive: " + sampleRate);
            }
            if (channels != 1 && channels != 2) {
                throw new IllegalArgumentException("channels must be 1 or 2: " + channels);
            }
        }

        public int frameCount() {
            return samples.length / channels;
        }

        public double durationSeconds() {
            return (double) frameCount() / sampleRate;
        }
    }

    /**
     * Incremental 16-bit signed interleaved PCM stream suitable for streaming music playback.
     */
    public interface PcmStream extends AutoCloseable {
        int sampleRate();

        int channels();

        /**
         * Reads up to {@code maxFrames} interleaved PCM frames into {@code dst} starting at
         * frame index {@code dstFrameOffset} (sample index {@code dstFrameOffset * channels()}).
         *
         * @return number of frames read (0..maxFrames), or {@code -1} when end-of-stream is reached
         */
        int readFrames(short[] dst, int dstFrameOffset, int maxFrames) throws IOException;

        /**
         * Rewinds the stream back to the beginning for looping playback.
         */
        void rewind() throws IOException;

        @Override
        void close() throws IOException;
    }

    private AudioDecoder() {
    }

    /**
     * Decodes encoded audio bytes (.ogg, .mp3, or .wav) completely into signed 16-bit interleaved PCM.
     */
    public static DecodedPcm decode(byte[] encodedBytes) throws IOException, UnsupportedAudioFileException {
        if (encodedBytes == null || encodedBytes.length < 4) {
            throw new IllegalArgumentException("Audio byte array is null or too short");
        }
        try (PcmStream stream = openStream(encodedBytes)) {
            int channels = stream.channels();
            int sampleRate = stream.sampleRate();
            ShortCollector collector = new ShortCollector(Math.max(4096, encodedBytes.length * 4));
            final int chunkFrames = 4096;
            short[] scratch = new short[chunkFrames * channels];

            int readFrames;
            while ((readFrames = stream.readFrames(scratch, 0, chunkFrames)) != -1) {
                if (readFrames > 0) {
                    collector.addAll(scratch, readFrames * channels);
                }
            }

            if (collector.size() == 0) {
                throw new UnsupportedAudioFileException("Audio stream produced zero PCM frames");
            }
            return new DecodedPcm(collector.toArray(), sampleRate, channels);
        }
    }

    /**
     * Decodes an input stream (.ogg, .mp3, or .wav) completely into signed 16-bit interleaved PCM.
     */
    public static DecodedPcm decode(InputStream inputStream) throws IOException, UnsupportedAudioFileException {
        if (inputStream == null) {
            throw new IllegalArgumentException("inputStream must not be null");
        }
        return decode(inputStream.readAllBytes());
    }

    /**
     * Opens an incremental 16-bit PCM decoder stream over encoded audio bytes (.ogg, .mp3, or .wav).
     */
    public static PcmStream openStream(byte[] encodedBytes) throws IOException, UnsupportedAudioFileException {
        if (encodedBytes == null || encodedBytes.length < 4) {
            throw new IllegalArgumentException("Audio byte array is null or too short");
        }
        if (isOgg(encodedBytes)) {
            return new VorbisPcmStream(encodedBytes);
        }
        if (isWav(encodedBytes)) {
            return new WavPcmStream(encodedBytes);
        }
        if (isMp3(encodedBytes)) {
            return new Mp3PcmStream(encodedBytes);
        }
        throw new UnsupportedAudioFileException("Unrecognized audio header magic");
    }

    /**
     * Wraps a pre-decoded {@link DecodedPcm} buffer as a rewindable {@link PcmStream}.
     */
    public static PcmStream wrapPcm(DecodedPcm pcm) {
        if (pcm == null) {
            throw new IllegalArgumentException("pcm must not be null");
        }
        return new ArrayPcmStream(pcm);
    }

    private static boolean isOgg(byte[] data) {
        return data.length >= 4
                && data[0] == 'O' && data[1] == 'g' && data[2] == 'g' && data[3] == 'S';
    }

    private static boolean isWav(byte[] data) {
        return data.length >= 12
                && data[0] == 'R' && data[1] == 'I' && data[2] == 'F' && data[3] == 'F'
                && data[8] == 'W' && data[9] == 'A' && data[10] == 'V' && data[11] == 'E';
    }

    private static boolean isMp3(byte[] data) {
        if (data.length >= 3 && data[0] == 'I' && data[1] == 'D' && data[2] == '3') {
            return true;
        }
        int limit = Math.min(data.length - 1, 4096);
        for (int i = 0; i < limit; i++) {
            if ((data[i] & 0xFF) == 0xFF && (data[i + 1] & 0xE0) == 0xE0) {
                return true;
            }
        }
        return false;
    }

    private static final class ArrayPcmStream implements PcmStream {
        private final DecodedPcm pcm;
        private int framePos;

        ArrayPcmStream(DecodedPcm pcm) {
            this.pcm = pcm;
        }

        @Override
        public int sampleRate() {
            return pcm.sampleRate();
        }

        @Override
        public int channels() {
            return pcm.channels();
        }

        @Override
        public int readFrames(short[] dst, int dstFrameOffset, int maxFrames) {
            int totalFrames = pcm.frameCount();
            if (framePos >= totalFrames) {
                return -1;
            }
            int framesToCopy = Math.min(maxFrames, totalFrames - framePos);
            int ch = pcm.channels();
            System.arraycopy(pcm.samples(), framePos * ch, dst, dstFrameOffset * ch, framesToCopy * ch);
            framePos += framesToCopy;
            return framesToCopy;
        }

        @Override
        public void rewind() {
            framePos = 0;
        }

        @Override
        public void close() {
        }
    }

    private static final class VorbisPcmStream implements PcmStream {
        private static final int INPUT_CHUNK_BYTES = 4096;

        private final byte[] oggBytes;
        private SyncState oy;
        private StreamState os;
        private Page og;
        private Packet op;
        private Info vi;
        private Comment vc;
        private DspState vd;
        private Block vb;

        private int sampleRate;
        private int channels;
        private int byteOffset;
        private boolean eos;
        private boolean initialized;
        private boolean closed;

        private final ShortCollector staging = new ShortCollector(8192);
        private int stagingSamplePos;

        VorbisPcmStream(byte[] oggBytes) throws UnsupportedAudioFileException {
            this.oggBytes = oggBytes;
            initDecoder();
        }

        private void initDecoder() throws UnsupportedAudioFileException {
            cleanupJorbis();
            oy = new SyncState();
            oy.init();
            os = new StreamState();
            og = new Page();
            op = new Packet();
            vi = new Info();
            vc = new Comment();
            vd = new DspState();
            vb = new Block(vd);

            byteOffset = 0;
            eos = false;
            initialized = false;
            staging.clear();
            stagingSamplePos = 0;

            boolean ok = false;
            try {
                // Pull first Ogg page and parse 3 Vorbis headers
                while (true) {
                    int pageRes = oy.pageout(og);
                    if (pageRes == 0) {
                        if (!feedMoreBytes()) {
                            throw new UnsupportedAudioFileException("Truncated Ogg Vorbis stream before headers");
                        }
                        continue;
                    }
                    if (pageRes == -1) {
                        continue;
                    }
                    break;
                }

                os.init(og.serialno());
                vi.init();
                vc.init();
                if (os.pagein(og) < 0) {
                    throw new UnsupportedAudioFileException("Error reading first Ogg page");
                }
                if (os.packetout(op) != 1) {
                    throw new UnsupportedAudioFileException("Error reading initial Vorbis header packet");
                }
                if (vi.synthesis_headerin(vc, op) < 0) {
                    throw new UnsupportedAudioFileException("Ogg stream does not contain Vorbis audio");
                }

                int remainingHeaders = 2;
                while (remainingHeaders > 0) {
                    int pageRes = oy.pageout(og);
                    if (pageRes == 0) {
                        if (!feedMoreBytes()) {
                            throw new UnsupportedAudioFileException("EOF while reading Vorbis headers");
                        }
                        continue;
                    }
                    if (pageRes == 1) {
                        os.pagein(og);
                        while (remainingHeaders > 0) {
                            int pktRes = os.packetout(op);
                            if (pktRes == 0) {
                                break;
                            }
                            if (pktRes == -1) {
                                throw new UnsupportedAudioFileException("Corrupt secondary Vorbis header");
                            }
                            if (vi.synthesis_headerin(vc, op) < 0) {
                                throw new UnsupportedAudioFileException("Invalid secondary Vorbis header");
                            }
                            remainingHeaders--;
                        }
                    }
                }

                this.sampleRate = vi.rate;
                this.channels = vi.channels;
                if (sampleRate <= 0 || (channels != 1 && channels != 2)) {
                    throw new UnsupportedAudioFileException(
                            "Unsupported Vorbis format: rate=" + sampleRate + ", ch=" + channels);
                }

                vd.synthesis_init(vi);
                vb.init(vd);
                initialized = true;

                // Drain any audio packets present on the 3rd header page
                drainCurrentPagePackets();
                if (og.eos() != 0) {
                    eos = true;
                }
                ok = true;
            } finally {
                if (!ok) {
                    cleanupJorbis();
                }
            }
        }

        private boolean feedMoreBytes() {
            int remaining = oggBytes.length - byteOffset;
            if (remaining <= 0) {
                return false;
            }
            int chunk = Math.min(INPUT_CHUNK_BYTES, remaining);
            int idx = oy.buffer(chunk);
            System.arraycopy(oggBytes, byteOffset, oy.data, idx, chunk);
            oy.wrote(chunk);
            byteOffset += chunk;
            return true;
        }

        private void drainCurrentPagePackets() {
            float[][][] pcmOut = new float[1][][];
            int[] index = new int[channels];

            while (true) {
                int pktRes = os.packetout(op);
                if (pktRes == 0) {
                    break;
                }
                if (pktRes == -1) {
                    continue;
                }
                if (vb.synthesis(op) == 0) {
                    vd.synthesis_blockin(vb);
                }
                int samples;
                while ((samples = vd.synthesis_pcmout(pcmOut, index)) > 0) {
                    float[][] pcm = pcmOut[0];
                    staging.ensureAdditional(samples * channels);
                    for (int i = 0; i < samples; i++) {
                        for (int ch = 0; ch < channels; ch++) {
                            int val = Math.round(pcm[ch][index[ch] + i] * 32767.0f);
                            if (val > 32767) {
                                val = 32767;
                            } else if (val < -32768) {
                                val = -32768;
                            }
                            staging.addUnchecked((short) val);
                        }
                    }
                    vd.synthesis_read(samples);
                }
            }
        }

        private void decodeNextPage() {
            staging.clear();
            stagingSamplePos = 0;

            while (!eos && staging.size() == 0) {
                int pageRes = oy.pageout(og);
                if (pageRes == 0) {
                    if (!feedMoreBytes()) {
                        eos = true;
                    }
                    continue;
                }
                if (pageRes == -1) {
                    continue;
                }
                os.pagein(og);
                drainCurrentPagePackets();
                if (og.eos() != 0) {
                    eos = true;
                }
            }
        }

        @Override
        public int sampleRate() {
            return sampleRate;
        }

        @Override
        public int channels() {
            return channels;
        }

        @Override
        public int readFrames(short[] dst, int dstFrameOffset, int maxFrames) throws IOException {
            if (closed) {
                throw new IOException("Stream closed");
            }
            if (maxFrames <= 0) {
                return 0;
            }

            int framesCopied = 0;
            while (framesCopied < maxFrames) {
                int availableSamples = staging.size() - stagingSamplePos;
                if (availableSamples > 0) {
                    int availableFrames = availableSamples / channels;
                    int toCopyFrames = Math.min(maxFrames - framesCopied, availableFrames);
                    int toCopySamples = toCopyFrames * channels;
                    System.arraycopy(
                            staging.rawBuffer(),
                            stagingSamplePos,
                            dst,
                            (dstFrameOffset + framesCopied) * channels,
                            toCopySamples);
                    stagingSamplePos += toCopySamples;
                    framesCopied += toCopyFrames;
                } else if (eos) {
                    break;
                } else {
                    decodeNextPage();
                }
            }

            return (framesCopied == 0 && eos) ? -1 : framesCopied;
        }

        @Override
        public void rewind() throws IOException {
            if (closed) {
                throw new IOException("Stream closed");
            }
            try {
                initDecoder();
            } catch (UnsupportedAudioFileException e) {
                throw new IOException("Failed to rewind Ogg Vorbis stream", e);
            }
        }

        private void cleanupJorbis() {
            if (initialized) {
                os.clear();
                vb.clear();
                vd.clear();
                vi.clear();
                initialized = false;
            }
            if (oy != null) {
                oy.clear();
                oy = null;
            }
        }

        @Override
        public void close() {
            if (!closed) {
                closed = true;
                cleanupJorbis();
            }
        }
    }

    private static final class Mp3PcmStream implements PcmStream {
        private final byte[] mp3Bytes;
        private Bitstream bitstream;
        private Decoder decoder;
        private int sampleRate;
        private int channels;
        private short[] pending = new short[0];
        private int pendingSamplePos;
        private int pendingSampleLen;
        private boolean eof;
        private boolean closed;

        Mp3PcmStream(byte[] mp3Bytes) throws UnsupportedAudioFileException {
            this.mp3Bytes = mp3Bytes;
            resetDecoder();
            // Prime first frame to resolve sampleRate and channels immediately
            try {
                while (pendingSamplePos >= pendingSampleLen && !eof) {
                    decodeNextFrame();
                }
            } catch (IOException e) {
                closeQuietly();
                throw new UnsupportedAudioFileException("Failed to initialize MP3 stream: " + e.getMessage());
            }
            if (sampleRate <= 0 || (channels != 1 && channels != 2)) {
                closeQuietly();
                throw new UnsupportedAudioFileException("MP3 stream contained no valid audio frames");
            }
        }

        private void resetDecoder() {
            closeBitstream();
            this.bitstream = new Bitstream(new ByteArrayInputStream(mp3Bytes));
            this.decoder = new Decoder();
            this.pendingSamplePos = 0;
            this.pendingSampleLen = 0;
            this.eof = false;
        }

        private void decodeNextFrame() throws IOException {
            try {
                Header header = bitstream.readFrame();
                if (header == null) {
                    eof = true;
                    return;
                }
                SampleBuffer output = (SampleBuffer) decoder.decodeFrame(header, bitstream);
                int len = output.getBufferLength();
                if (sampleRate == 0 && len > 0) {
                    sampleRate = output.getSampleFrequency();
                    channels = output.getChannelCount();
                }
                if (pending.length < len) {
                    pending = new short[len];
                }
                System.arraycopy(output.getBuffer(), 0, pending, 0, len);
                pendingSamplePos = 0;
                pendingSampleLen = len;
                bitstream.closeFrame();
            } catch (BitstreamException | DecoderException e) {
                throw new IOException("MP3 frame decode error", e);
            }
        }

        @Override
        public int sampleRate() {
            return sampleRate;
        }

        @Override
        public int channels() {
            return channels;
        }

        @Override
        public int readFrames(short[] dst, int dstFrameOffset, int maxFrames) throws IOException {
            if (closed) {
                throw new IOException("Stream closed");
            }
            if (maxFrames <= 0) {
                return 0;
            }

            int framesCopied = 0;
            while (framesCopied < maxFrames) {
                int availSamples = pendingSampleLen - pendingSamplePos;
                if (availSamples > 0) {
                    int availFrames = availSamples / channels;
                    int toCopyFrames = Math.min(maxFrames - framesCopied, availFrames);
                    int toCopySamples = toCopyFrames * channels;
                    System.arraycopy(
                            pending,
                            pendingSamplePos,
                            dst,
                            (dstFrameOffset + framesCopied) * channels,
                            toCopySamples);
                    pendingSamplePos += toCopySamples;
                    framesCopied += toCopyFrames;
                } else if (eof) {
                    break;
                } else {
                    decodeNextFrame();
                }
            }

            return (framesCopied == 0 && eof) ? -1 : framesCopied;
        }

        @Override
        public void rewind() throws IOException {
            if (closed) {
                throw new IOException("Stream closed");
            }
            resetDecoder();
        }

        private void closeBitstream() {
            if (bitstream != null) {
                try {
                    bitstream.close();
                } catch (BitstreamException ignored) {
                }
                bitstream = null;
            }
        }

        private void closeQuietly() {
            closed = true;
            closeBitstream();
        }

        @Override
        public void close() {
            if (!closed) {
                closeQuietly();
            }
        }
    }

    private static final class WavPcmStream implements PcmStream {
        private final byte[] wavBytes;
        private AudioInputStream pcmStream;
        private int sampleRate;
        private int channels;
        private boolean eof;
        private boolean closed;
        private byte[] byteScratch = new byte[8192];

        WavPcmStream(byte[] wavBytes) throws IOException, UnsupportedAudioFileException {
            this.wavBytes = wavBytes;
            openWavStream();
        }

        private void openWavStream() throws IOException, UnsupportedAudioFileException {
            closeStream();
            AudioInputStream raw = AudioSystem.getAudioInputStream(new ByteArrayInputStream(wavBytes));
            AudioFormat base = raw.getFormat();
            if (base.getEncoding() == AudioFormat.Encoding.PCM_SIGNED
                    && base.getSampleSizeInBits() == 16 && !base.isBigEndian()) {
                this.pcmStream = raw;
            } else {
                AudioFormat target = new AudioFormat(
                        AudioFormat.Encoding.PCM_SIGNED,
                        base.getSampleRate(),
                        16,
                        base.getChannels(),
                        base.getChannels() * 2,
                        base.getSampleRate(),
                        false
                );
                try {
                    this.pcmStream = AudioSystem.getAudioInputStream(target, raw);
                } catch (RuntimeException e) {
                    raw.close();
                    throw new UnsupportedAudioFileException("Cannot convert WAV stream: " + e.getMessage());
                }
            }
            AudioFormat fmt = pcmStream.getFormat();
            this.sampleRate = Math.round(fmt.getSampleRate());
            this.channels = fmt.getChannels();
            this.eof = false;
        }

        @Override
        public int sampleRate() {
            return sampleRate;
        }

        @Override
        public int channels() {
            return channels;
        }

        @Override
        public int readFrames(short[] dst, int dstFrameOffset, int maxFrames) throws IOException {
            if (closed) {
                throw new IOException("Stream closed");
            }
            if (eof || maxFrames <= 0) {
                return eof ? -1 : 0;
            }
            int frameBytes = channels * 2;
            int bytesWanted = maxFrames * frameBytes;
            if (byteScratch.length < bytesWanted) {
                byteScratch = new byte[bytesWanted];
            }
            int totalBytes = 0;
            while (totalBytes < bytesWanted) {
                int r = pcmStream.read(byteScratch, totalBytes, bytesWanted - totalBytes);
                if (r == -1) {
                    eof = true;
                    break;
                }
                totalBytes += r;
            }
            int framesRead = totalBytes / frameBytes;
            if (framesRead == 0 && eof) {
                return -1;
            }
            ByteBuffer.wrap(byteScratch, 0, framesRead * frameBytes)
                    .order(ByteOrder.LITTLE_ENDIAN)
                    .asShortBuffer()
                    .get(dst, dstFrameOffset * channels, framesRead * channels);
            return framesRead;
        }

        @Override
        public void rewind() throws IOException {
            if (closed) {
                throw new IOException("Stream closed");
            }
            try {
                openWavStream();
            } catch (UnsupportedAudioFileException e) {
                throw new IOException("Failed to rewind WAV stream", e);
            }
        }

        private void closeStream() {
            if (pcmStream != null) {
                try {
                    pcmStream.close();
                } catch (IOException ignored) {
                }
                pcmStream = null;
            }
        }

        @Override
        public void close() {
            if (!closed) {
                closed = true;
                closeStream();
            }
        }
    }

    /**
     * Growable primitive {@code short[]} buffer to avoid boxing overhead during decoding.
     */
    private static final class ShortCollector {
        private short[] buf;
        private int size;

        ShortCollector(int initialCapacity) {
            this.buf = new short[Math.max(1024, initialCapacity)];
        }

        void ensureAdditional(int count) {
            int needed = size + count;
            if (needed > buf.length) {
                int next = Math.max(needed, buf.length + (buf.length >> 1));
                buf = Arrays.copyOf(buf, next);
            }
        }

        void addUnchecked(short v) {
            buf[size++] = v;
        }

        void addAll(short[] src, int len) {
            ensureAdditional(len);
            System.arraycopy(src, 0, buf, size, len);
            size += len;
        }

        void clear() {
            size = 0;
        }

        int size() {
            return size;
        }

        short[] rawBuffer() {
            return buf;
        }

        short[] toArray() {
            return Arrays.copyOf(buf, size);
        }
    }
}
