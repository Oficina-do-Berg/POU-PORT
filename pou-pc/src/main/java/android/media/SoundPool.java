package android.media;

import android.content.Context;
import pou.pc.audio.PouAudioHub;

import java.io.InputStream;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class SoundPool {

    public interface OnLoadCompleteListener {
        void onLoadComplete(SoundPool soundPool, int sampleId, int status);
    }

    private final Set<Integer> ownedSoundIds = ConcurrentHashMap.newKeySet();
    private final Set<Integer> ownedStreamIds = ConcurrentHashMap.newKeySet();
    private volatile OnLoadCompleteListener loadListener;
    private volatile boolean released;

    public SoundPool(int maxStreams, int streamType, int srcQuality) {
    }

    public void setOnLoadCompleteListener(OnLoadCompleteListener listener) {
        this.loadListener = listener;
    }

    public int load(Context context, int resId, int priority) {
        if (released || context == null || resId == 0) {
            return 0;
        }
        try (InputStream in = context.getResources().openRawResource(resId)) {
            if (in == null) {
                return 0;
            }
            int soundId = PouAudioHub.engine().loadSound(in);
            if (soundId > 0) {
                ownedSoundIds.add(soundId);
                OnLoadCompleteListener l = this.loadListener;
                if (l != null) {
                    l.onLoadComplete(this, soundId, 0);
                }
            }
            return soundId;
        } catch (Exception e) {
            return 0;
        }
    }

    public final int play(int soundID, float leftVolume, float rightVolume, int priority, int loop, float rate) {
        if (released || soundID <= 0) {
            return 0;
        }
        int streamId = PouAudioHub.engine().play(soundID, leftVolume, rightVolume, priority, loop, rate);
        if (streamId > 0) {
            ownedStreamIds.add(streamId);
        }
        return streamId;
    }

    public final void stop(int streamID) {
        if (streamID > 0) {
            ownedStreamIds.remove(streamID);
            PouAudioHub.engine().stop(streamID);
        }
    }

    public final void pause(int streamID) {
        if (streamID > 0) {
            PouAudioHub.engine().pause(streamID);
        }
    }

    public final void resume(int streamID) {
        if (streamID > 0) {
            PouAudioHub.engine().resume(streamID);
        }
    }

    public final void autoPause() {
        for (int sid : ownedStreamIds) {
            PouAudioHub.engine().pause(sid);
        }
    }

    public final void autoResume() {
        for (int sid : ownedStreamIds) {
            PouAudioHub.engine().resume(sid);
        }
    }

    public final void setVolume(int streamID, float leftVolume, float rightVolume) {
        if (streamID > 0) {
            PouAudioHub.engine().setVolume(streamID, leftVolume, rightVolume);
        }
    }

    public final void setRate(int streamID, float rate) {
        if (streamID > 0) {
            PouAudioHub.engine().setRate(streamID, rate);
        }
    }

    public final void setPriority(int streamID, int priority) {
        if (streamID > 0) {
            PouAudioHub.engine().setPriority(streamID, priority);
        }
    }

    public final void setLoop(int streamID, int loop) {
        if (streamID > 0) {
            PouAudioHub.engine().setLoop(streamID, loop);
        }
    }

    public final boolean unload(int soundID) {
        ownedSoundIds.remove(soundID);
        return PouAudioHub.engine().unloadSound(soundID);
    }

    public final void release() {
        released = true;
        for (int sid : ownedStreamIds) {
            PouAudioHub.engine().stop(sid);
        }
        ownedStreamIds.clear();
        for (int soundId : ownedSoundIds) {
            PouAudioHub.engine().unloadSound(soundId);
        }
        ownedSoundIds.clear();
    }
}
