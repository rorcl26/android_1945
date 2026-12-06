package com.warspace1945;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;

import java.util.Random;

/**
 * 輕量級程序化復古街機音頻混音器 (Single AudioTrack MODE_STREAM Mixer)。
 * 無須外部 mp3/wav 檔案、絕不耗盡 Android 9 AudioFlinger 音軌上限，安全回退不崩潰。
 */
public final class SoundEngine implements Entities.SoundSink, GameEngine.BgmController {
    private static final int SAMPLE_RATE = 22050;
    private static final int MAX_VOICES = 10;

    private final short[][] sfxBuffers = new short[12][];
    private short[] bgmBuffer;

    private final int[] voiceSfx = new int[MAX_VOICES];
    private final int[] voicePos = new int[MAX_VOICES];
    private final Object lock = new Object();

    private volatile boolean bgmEnabled = false;
    private volatile boolean running = false;
    private int bgmPos = 0;
    private Thread audioThread;

    public SoundEngine() {
        for (int i = 0; i < MAX_VOICES; i++) voiceSfx[i] = -1;
        synthesizeAll();
    }

    public void start() {
        if (running) return;
        running = true;
        audioThread = new Thread(this::mixLoop, "WarSpaceAudio");
        audioThread.setPriority(Thread.NORM_PRIORITY + 1);
        audioThread.start();
    }

    public void stop() {
        running = false;
        bgmEnabled = false;
        if (audioThread != null) {
            try {
                audioThread.join(250);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            audioThread = null;
        }
    }

    @Override
    public void play(int sfxId) {
        if (!running || sfxId < 0 || sfxId >= sfxBuffers.length || sfxBuffers[sfxId] == null) return;
        synchronized (lock) {
            int slot = -1;
            for (int i = 0; i < MAX_VOICES; i++) {
                if (voiceSfx[i] == -1) {
                    slot = i;
                    break;
                }
            }
            if (slot == -1) slot = 0;
            voiceSfx[slot] = sfxId;
            voicePos[slot] = 0;
        }
    }

    @Override
    public void onBgmStateChanged(boolean playing) {
        this.bgmEnabled = playing;
    }

    private void mixLoop() {
        AudioTrack track = null;
        try {
            int minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT);
            int bufBytes = Math.max(minBuf, 2048);
            track = new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build())
                    .setAudioFormat(new AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build())
                    .setBufferSizeInBytes(bufBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build();
            track.play();

            final int chunk = 512;
            final short[] out = new short[chunk];
            while (running) {
                for (int i = 0; i < chunk; i++) {
                    int mix = 0;
                    if (bgmEnabled && bgmBuffer != null && bgmBuffer.length > 0) {
                        mix += (bgmBuffer[bgmPos] * 28) / 100;
                        bgmPos++;
                        if (bgmPos >= bgmBuffer.length) bgmPos = 0;
                    }
                    synchronized (lock) {
                        for (int v = 0; v < MAX_VOICES; v++) {
                            int id = voiceSfx[v];
                            if (id >= 0) {
                                short[] buf = sfxBuffers[id];
                                int p = voicePos[v];
                                if (p < buf.length) {
                                    mix += (buf[p] * 60) / 100;
                                    voicePos[v] = p + 1;
                                } else {
                                    voiceSfx[v] = -1;
                                }
                            }
                        }
                    }
                    if (mix > 32767) mix = 32767;
                    else if (mix < -32768) mix = -32768;
                    out[i] = (short) mix;
                }
                track.write(out, 0, chunk);
            }
        } catch (Throwable ignored) {
            // 無音效設備時靜默安全回退
        } finally {
            if (track != null) {
                try {
                    track.stop();
                    track.release();
                } catch (Throwable ignored) {}
            }
        }
    }

    private void synthesizeAll() {
        Random r = new Random(1945L);
        sfxBuffers[GameConfig.SFX_SHOOT]          = synthSweep(0.065f, 1050f, 240f, 28f, false, r);
        sfxBuffers[GameConfig.SFX_LASER]          = synthSweep(0.095f, 1480f, 520f, 18f, false, r);
        sfxBuffers[GameConfig.SFX_EXPLOSION]      = synthExplosion(0.24f, 180f, 36f, 11f, r);
        sfxBuffers[GameConfig.SFX_TANK_EXPLOSION] = synthExplosion(0.38f, 110f, 26f, 7f, r);
        sfxBuffers[GameConfig.SFX_SHIP_EXPLOSION] = synthExplosion(0.55f, 85f, 20f, 4.8f, r);
        sfxBuffers[GameConfig.SFX_BOSS_EXPLOSION] = synthExplosion(0.90f, 92f, 16f, 3.2f, r);
        sfxBuffers[GameConfig.SFX_POWERUP]        = synthArpeggio(new float[]{523f, 659f, 784f, 1046f}, 0.055f);
        sfxBuffers[GameConfig.SFX_PLAYER_HIT]     = synthExplosion(0.18f, 260f, 70f, 15f, r);
        sfxBuffers[GameConfig.SFX_ROLL]           = synthSweep(0.24f, 340f, 860f, 6f, false, r);
        sfxBuffers[GameConfig.SFX_SHIELD]         = synthSweep(0.28f, 480f, 960f, 5f, false, r);
        sfxBuffers[GameConfig.SFX_BOSS_ALERT]     = synthAlert();
        sfxBuffers[GameConfig.SFX_VICTORY]        = synthArpeggio(new float[]{523f, 659f, 784f, 1046f, 1318f}, 0.11f);
        bgmBuffer = synthBgm();
    }

    private static short[] synthSweep(float dur, float f0, float f1, float decay, boolean noisy, Random r) {
        int n = Math.max(1, (int) (SAMPLE_RATE * dur));
        short[] out = new short[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            float t = i / (float) SAMPLE_RATE;
            float frac = i / (float) n;
            float freq = f0 + (f1 - f0) * frac;
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double s = Math.sin(phase) * 0.7 + (Math.sin(phase * 0.5) >= 0 ? 0.25 : -0.25);
            if (noisy) s = s * 0.5 + (r.nextDouble() * 2.0 - 1.0) * 0.5;
            s *= Math.exp(-t * decay);
            out[i] = (short) (Math.max(-1.0, Math.min(1.0, s)) * 28000);
        }
        return out;
    }

    private static short[] synthExplosion(float dur, float f0, float f1, float decay, Random r) {
        int n = Math.max(1, (int) (SAMPLE_RATE * dur));
        short[] out = new short[n];
        double phase = 0.0;
        for (int i = 0; i < n; i++) {
            float t = i / (float) SAMPLE_RATE;
            float freq = f0 + (f1 - f0) * (i / (float) n);
            phase += 2.0 * Math.PI * freq / SAMPLE_RATE;
            double noise = r.nextDouble() * 2.0 - 1.0;
            double s = (0.62 * noise + 0.38 * Math.sin(phase)) * Math.exp(-t * decay);
            out[i] = (short) (Math.max(-1.0, Math.min(1.0, s)) * 30000);
        }
        return out;
    }

    private static short[] synthArpeggio(float[] notes, float noteDur) {
        int per = Math.max(1, (int) (SAMPLE_RATE * noteDur));
        short[] out = new short[per * notes.length];
        for (int k = 0; k < notes.length; k++) {
            float f = notes[k];
            for (int i = 0; i < per; i++) {
                float t = i / (float) SAMPLE_RATE;
                double env = Math.exp(-t * 10.0);
                double s = (Math.sin(2.0 * Math.PI * f * t) * 0.7 + Math.sin(4.0 * Math.PI * f * t) * 0.25) * env;
                out[k * per + i] = (short) (s * 24000);
            }
        }
        return out;
    }

    private static short[] synthAlert() {
        int n = (int) (SAMPLE_RATE * 0.55f);
        short[] out = new short[n];
        for (int i = 0; i < n; i++) {
            float t = i / (float) SAMPLE_RATE;
            float f = ((int) (t * 8f) % 2 == 0) ? 740f : 520f;
            double s = (Math.sin(2.0 * Math.PI * f * t) >= 0 ? 0.55 : -0.55) * Math.exp(-t * 1.4);
            out[i] = (short) (s * 22000);
        }
        return out;
    }

    // 1945 復古熱血街機進行曲循環 BGM (~4.8 秒無縫循環)
    private static short[] synthBgm() {
        float[] melody = {
            330f, 392f, 440f, 523f, 494f, 440f, 392f, 330f,
            294f, 349f, 440f, 587f, 523f, 440f, 392f, 330f,
            330f, 440f, 523f, 659f, 587f, 523f, 494f, 440f,
            392f, 440f, 494f, 523f, 440f, 392f, 330f, 294f
        };
        float[] bass = {
            110f, 110f, 131f, 131f, 147f, 147f, 165f, 165f,
            147f, 147f, 110f, 110f, 131f, 131f, 165f, 165f,
            110f, 110f, 131f, 131f, 147f, 147f, 165f, 165f,
            196f, 196f, 165f, 165f, 147f, 147f, 110f, 110f
        };
        int step = (int) (SAMPLE_RATE * 0.15f);
        short[] out = new short[step * melody.length];
        for (int k = 0; k < melody.length; k++) {
            float fm = melody[k];
            float fb = bass[k];
            for (int i = 0; i < step; i++) {
                float t = i / (float) SAMPLE_RATE;
                double env = Math.exp(-t * 6.5);
                double lead = (Math.sin(2.0 * Math.PI * fm * t) >= 0 ? 0.35 : -0.35) * env;
                double sub = Math.sin(2.0 * Math.PI * fb * t) * 0.40 * Math.exp(-t * 3.5);
                double s = lead + sub;
                out[k * step + i] = (short) (Math.max(-1.0, Math.min(1.0, s)) * 18000);
            }
        }
        return out;
    }
}
