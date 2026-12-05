package app.exteraless.design;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTrack;
import android.widget.Toast;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.util.HashMap;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * «Аудио-эмодзи»: короткие звуки при нажатии на крупное эмодзи в чате. Все звуки синтезируются в коде
 * (собственные, не копии звуков Google/Pixel). Не играют в беззвучном режиме. По умолчанию выключено.
 */
public final class AudioEmoji {
    private static final String PREFS = "ultimate_design";
    private static final String KEY = "audio_emoji";
    private static final int SR = 22050;

    private static volatile int enabled = -1;
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor();
    private static final HashMap<String, short[]> CACHE = new HashMap<>();
    private static final Random RND = new Random();

    private AudioEmoji() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled() {
        int v = enabled;
        if (v < 0) {
            try {
                v = prefs().getBoolean(KEY, false) ? 1 : 0;
            } catch (Throwable t) {
                v = 0;
            }
            enabled = v;
        }
        return v == 1;
    }

    public static String describe() {
        return isEnabled() ? "Включены" : "Выключены";
    }

    public static void showDialog(final BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Аудио-эмодзи");
        builder.setItems(new CharSequence[]{"Выключить", "Включить"}, (dialog, which) -> {
            enabled = which;
            try {
                prefs().edit().putBoolean(KEY, which == 1).apply();
            } catch (Throwable ignore) {
            }
            if (which == 1) {
                Toast.makeText(ApplicationLoader.applicationContext,
                        "Нажми на крупное эмодзи в чате: 💨 💩 🍑 👏 🎉 🔔 💥 😘 🥁", Toast.LENGTH_LONG).show();
                play("\uD83D\uDCA8");
            }
        });
        builder.setNegativeButton("Отмена", null);
        fragment.showDialog(builder.create());
    }

    /** Вызывается при нажатии на крупное эмодзи. */
    public static void onTap(String emoji) {
        if (emoji == null || !isEnabled()) {
            return;
        }
        play(emoji);
    }

    private static String kind(String emoji) {
        String e = emoji.replace("\uFE0F", "");
        switch (e) {
            case "\uD83D\uDCA8": // 💨
            case "\uD83D\uDCA9": // 💩
            case "\uD83C\uDF51": // 🍑
                return "fart";
            case "\uD83D\uDC4F": // 👏
                return "clap";
            case "\uD83C\uDF89": // 🎉
                return "party";
            case "\uD83D\uDD14": // 🔔
                return "bell";
            case "\uD83D\uDCA5": // 💥
                return "boom";
            case "\uD83D\uDE18": // 😘
                return "kiss";
            case "\uD83E\uDD41": // 🥁
                return "drum";
            default:
                return null;
        }
    }

    private static void play(String emoji) {
        final String kind = kind(emoji);
        if (kind == null) {
            return;
        }
        try {
            AudioManager am = (AudioManager) ApplicationLoader.applicationContext.getSystemService(Context.AUDIO_SERVICE);
            if (am != null && am.getRingerMode() != AudioManager.RINGER_MODE_NORMAL) {
                return;
            }
        } catch (Throwable ignore) {
        }
        POOL.execute(() -> {
            AudioTrack track = null;
            try {
                short[] pcm;
                synchronized (CACHE) {
                    pcm = "fart".equals(kind) ? null : CACHE.get(kind);
                }
                if (pcm == null) {
                    pcm = synth(kind);
                    if (!"fart".equals(kind)) {
                        synchronized (CACHE) {
                            CACHE.put(kind, pcm);
                        }
                    }
                }
                track = new AudioTrack.Builder()
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build())
                        .setAudioFormat(new AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SR)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build())
                        .setBufferSizeInBytes(pcm.length * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build();
                track.write(pcm, 0, pcm.length);
                track.setVolume(0.8f);
                track.play();
                Thread.sleep(pcm.length * 1000L / SR + 80);
            } catch (Throwable ignore) {
            } finally {
                if (track != null) {
                    try {
                        track.release();
                    } catch (Throwable ignore) {
                    }
                }
            }
        });
    }

    // ---------------------------------------------------------------- синтез

    private static short[] synth(String kind) {
        switch (kind) {
            case "fart":
                return fart();
            case "clap":
                return clap();
            case "party":
                return party();
            case "bell":
                return bell();
            case "boom":
                return boom();
            case "kiss":
                return kiss();
            default:
                return drum();
        }
    }

    private static short[] fart() {
        float dur = 0.55f + RND.nextFloat() * 0.45f;
        int n = (int) (dur * SR);
        short[] out = new short[n];
        double phase = 0;
        float lp = 0;
        float amRate = 24f + RND.nextFloat() * 14f;
        float baseF = 70f + RND.nextFloat() * 50f;
        for (int i = 0; i < n; i++) {
            float t = (float) i / SR;
            float k = t / dur;
            float f = baseF * (1.15f - 0.55f * k) + 14f * (float) Math.sin(2 * Math.PI * 9 * t);
            phase += 2 * Math.PI * f / SR;
            float pulse = (float) Math.signum(Math.sin(phase)) * 0.55f + (RND.nextFloat() * 2f - 1f) * 0.3f;
            float am = 0.62f + 0.38f * (float) Math.sin(2 * Math.PI * amRate * t);
            lp += (pulse - lp) * 0.22f;
            float env = (t < 0.025f ? t / 0.025f : 1f) * (1f - k * k);
            out[i] = (short) (lp * am * env * 26000);
        }
        return out;
    }

    private static short[] clap() {
        int n = (int) (0.5f * SR);
        short[] out = new short[n];
        float[] starts = {0f, 0.07f, 0.15f};
        for (int i = 0; i < n; i++) {
            float t = (float) i / SR;
            float v = 0;
            for (float s : starts) {
                float d = t - s;
                if (d >= 0) {
                    v += (RND.nextFloat() * 2f - 1f) * (float) Math.exp(-d * 55f);
                }
            }
            out[i] = (short) (Math.max(-1f, Math.min(1f, v)) * 22000);
        }
        return out;
    }

    private static short[] party() {
        int n = (int) (0.7f * SR);
        short[] out = new short[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            float t = (float) i / SR;
            float f = 420f + 900f * Math.min(1f, t / 0.18f);
            phase += 2 * Math.PI * f / SR;
            float tone = (float) Math.signum(Math.sin(phase)) * 0.35f;
            float noise = (RND.nextFloat() * 2f - 1f) * 0.25f * (float) Math.exp(-t * 6f);
            float env = (t < 0.01f ? t / 0.01f : 1f) * (float) Math.exp(-Math.max(0f, t - 0.2f) * 7f);
            out[i] = (short) ((tone * env + noise) * 20000);
        }
        return out;
    }

    private static short[] bell() {
        int n = (int) (1.2f * SR);
        short[] out = new short[n];
        float[] ratios = {1f, 2.76f, 5.4f};
        float[] amps = {0.6f, 0.3f, 0.15f};
        for (int i = 0; i < n; i++) {
            float t = (float) i / SR;
            float v = 0;
            for (int h = 0; h < 3; h++) {
                v += amps[h] * (float) Math.sin(2 * Math.PI * 880f * ratios[h] * t) * (float) Math.exp(-t * (3f + h * 3f));
            }
            out[i] = (short) (v * 22000);
        }
        return out;
    }

    private static short[] boom() {
        int n = (int) (0.9f * SR);
        short[] out = new short[n];
        double phase = 0;
        float lp = 0;
        for (int i = 0; i < n; i++) {
            float t = (float) i / SR;
            float f = 40f + 120f * (float) Math.exp(-t * 9f);
            phase += 2 * Math.PI * f / SR;
            float noise = (RND.nextFloat() * 2f - 1f);
            lp += (noise - lp) * 0.08f;
            float v = (float) Math.sin(phase) * 0.7f + lp * 0.6f;
            float env = (t < 0.005f ? t / 0.005f : 1f) * (float) Math.exp(-t * 4.5f);
            out[i] = (short) (v * env * 28000);
        }
        return out;
    }

    private static short[] kiss() {
        int n = (int) (0.22f * SR);
        short[] out = new short[n];
        double phase = 0;
        for (int i = 0; i < n; i++) {
            float t = (float) i / SR;
            float f = 500f + 1400f * (float) Math.exp(-t * 28f);
            phase += 2 * Math.PI * f / SR;
            float env = (float) Math.exp(-t * 20f);
            float click = i < 60 ? (RND.nextFloat() * 2f - 1f) * 0.6f : 0f;
            out[i] = (short) (((float) Math.sin(phase) * 0.7f + click) * env * 22000);
        }
        return out;
    }

    private static short[] drum() {
        int n = (int) (0.6f * SR);
        short[] out = new short[n];
        float[] hits = {0f, 0.09f, 0.18f, 0.27f, 0.36f};
        double phase = 0;
        for (int i = 0; i < n; i++) {
            float t = (float) i / SR;
            float v = 0;
            for (float h : hits) {
                float d = t - h;
                if (d >= 0) {
                    float f = 110f + 90f * (float) Math.exp(-d * 30f);
                    v += (float) Math.sin(2 * Math.PI * f * d) * (float) Math.exp(-d * 22f) * 0.6f
                            + (RND.nextFloat() * 2f - 1f) * (float) Math.exp(-d * 70f) * 0.3f;
                }
            }
            out[i] = (short) (Math.max(-1f, Math.min(1f, v)) * 22000);
        }
        return out;
    }
}
