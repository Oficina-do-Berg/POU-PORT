package android.media;

import android.content.Context;
import pou.pc.audio.PouAudioHub;

import java.io.InputStream;

public class MediaPlayer {

    private static volatile MediaPlayer activeMusicOwner;

    private byte[] encodedBytes;
    private boolean looping;
    private float leftVolume = 1.0f;
    private float rightVolume = 1.0f;
    private boolean started;
    private boolean paused;
    private boolean released;

    public MediaPlayer() {
    }

    private MediaPlayer(byte[] encodedBytes) {
        this.encodedBytes = encodedBytes;
    }

    public static MediaPlayer create(Context context, int resid) {
        if (context == null || resid == 0) {
            return null;
        }
        try (InputStream in = context.getResources().openRawResource(resid)) {
            if (in == null) {
                return null;
            }
            byte[] bytes = in.readAllBytes();
            if (bytes.length == 0) {
                return null;
            }
            return new MediaPlayer(bytes);
        } catch (Exception e) {
            return null;
        }
    }

    public synchronized void start() {
        if (released || encodedBytes == null) {
            return;
        }
        if (started && paused && activeMusicOwner == this) {
            paused = false;
            PouAudioHub.engine().setMusicVolume(leftVolume, rightVolume);
            PouAudioHub.engine().resumeMusic();
            return;
        }
        try {
            activeMusicOwner = this;
            started = true;
            paused = false;
            PouAudioHub.engine().playMusic(encodedBytes, looping);
            PouAudioHub.engine().setMusicVolume(leftVolume, rightVolume);
        } catch (Exception ignored) {
        }
    }

    public synchronized void pause() {
        if (released || !started) {
            return;
        }
        paused = true;
        if (activeMusicOwner == this) {
            PouAudioHub.engine().pauseMusic();
        }
    }

    public synchronized void stop() {
        started = false;
        paused = false;
        if (activeMusicOwner == this) {
            PouAudioHub.engine().stopMusic();
            activeMusicOwner = null;
        }
    }

    public synchronized void release() {
        stop();
        released = true;
        encodedBytes = null;
    }

    public synchronized void setLooping(boolean looping) {
        this.looping = looping;
    }

    public synchronized boolean isLooping() {
        return looping;
    }

    public synchronized void setVolume(float leftVolume, float rightVolume) {
        this.leftVolume = leftVolume;
        this.rightVolume = rightVolume;
        if (activeMusicOwner == this) {
            PouAudioHub.engine().setMusicVolume(leftVolume, rightVolume);
        }
    }

    public synchronized boolean isPlaying() {
        return !released && started && !paused && activeMusicOwner == this && PouAudioHub.engine().isMusicPlaying();
    }
}
