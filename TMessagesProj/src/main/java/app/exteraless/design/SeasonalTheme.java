package app.exteraless.design;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.util.Calendar;
import java.util.Random;
import java.util.TimeZone;

/**
 * Сезонное оформление: время года определяется по дате автоматически (метеорологические сезоны,
 * северное или южное полушарие), поверх интерфейса рисуется лёгкий слой частиц:
 * зима: снег, весна: лепестки, лето: тёплые блики, осень: листья.
 * Слой не перехватывает касания, ограничен ~30 кадрами в секунду, останавливается, когда окно
 * не на экране, в режиме энергосбережения и когда анимации отключены в системе.
 */
public final class SeasonalTheme {
    public static final int WINTER = 0, SPRING = 1, SUMMER = 2, AUTUMN = 3;

    private static final String PREFS = "ultimate_design";
    private static final String KEY_MODE = "season_mode";
    private static final String TAG = "fork_season_overlay";
    // 0 авто, 1 авто (юг), 2..5 вручную зима..осень, 6 выключено
    private static final String[] MODE_NAMES = {"Авто по дате", "Авто (южное полушарие)", "Зима", "Весна", "Лето", "Осень", "Выключено"};
    private static final String[] SEASON_NAMES = {"зима", "весна", "лето", "осень"};

    private static volatile int mode = -1;

    private SeasonalTheme() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static int mode() {
        int m = mode;
        if (m < 0) {
            try {
                m = Math.max(0, Math.min(6, prefs().getInt(KEY_MODE, 0)));
            } catch (Throwable t) {
                m = 0;
            }
            mode = m;
        }
        return m;
    }

    /** Сезон на заданную дату. southern: южное полушарие. Метеорологические сезоны по месяцам. */
    public static int seasonFor(int month /* 0..11 */, boolean southern) {
        int s;
        if (month == 11 || month <= 1) {
            s = WINTER;
        } else if (month <= 4) {
            s = SPRING;
        } else if (month <= 7) {
            s = SUMMER;
        } else {
            s = AUTUMN;
        }
        return southern ? (s + 2) % 4 : s;
    }

    private static boolean looksSouthern() {
        String id = TimeZone.getDefault().getID();
        return id.startsWith("Australia/") || id.startsWith("Pacific/Auckland") || id.startsWith("Antarctica/")
                || id.startsWith("America/Argentina") || id.equals("America/Sao_Paulo") || id.equals("America/Santiago")
                || id.equals("America/Lima") || id.equals("America/Montevideo") || id.equals("America/La_Paz")
                || id.equals("Africa/Johannesburg") || id.equals("Africa/Windhoek") || id.equals("Africa/Maputo")
                || id.equals("Africa/Lusaka") || id.equals("Africa/Harare") || id.equals("Indian/Mauritius");
    }

    /** Текущий сезон или -1, если оформление выключено. */
    public static int currentSeason() {
        int m = mode();
        if (m == 6) {
            return -1;
        }
        if (m >= 2) {
            return m - 2;
        }
        boolean south = m == 1 || (m == 0 && looksSouthern());
        return seasonFor(Calendar.getInstance().get(Calendar.MONTH), south);
    }

    public static String describe() {
        int s = currentSeason();
        return mode() == 6 ? MODE_NAMES[6] : MODE_NAMES[mode()] + (mode() < 2 ? " (сейчас: " + SEASON_NAMES[s] + ")" : "");
    }

    /** Вызывается из LaunchActivity.onResume: создаёт, обновляет или убирает слой. */
    public static void install(Activity activity) {
        try {
            ViewGroup content = activity.findViewById(android.R.id.content);
            if (content == null) {
                return;
            }
            View existing = content.findViewWithTag(TAG);
            int season = currentSeason();
            if (season < 0) {
                if (existing != null) {
                    content.removeView(existing);
                }
                return;
            }
            if (existing instanceof SeasonView) {
                ((SeasonView) existing).setSeason(season);
            } else {
                SeasonView v = new SeasonView(activity, season);
                v.setTag(TAG);
                content.addView(v, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            }
        } catch (Throwable ignore) {
        }
    }

    public static void showDialog(final BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Сезонное оформление");
        builder.setItems(MODE_NAMES, (dialog, which) -> {
            mode = which;
            try {
                prefs().edit().putInt(KEY_MODE, which).apply();
            } catch (Throwable ignore) {
            }
            Activity a = fragment.getParentActivity();
            if (a != null) {
                install(a);
            }
            Toast.makeText(ApplicationLoader.applicationContext,
                    which == 6 ? "Выключено" : "Сейчас: " + SEASON_NAMES[currentSeason()], Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton("Отмена", null);
        fragment.showDialog(builder.create());
    }

    // ------------------------------------------------------------------ слой частиц

    private static final class SeasonView extends View {
        private static final long FRAME_MS = 33;
        private final Random rnd = new Random();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private final Path leaf = new Path();
        private int season;
        private int count;
        private float[] x, y, size, speed, phase, sway, rot, rotSpeed;
        private int[] color;
        private long last;
        private long powerCheck;
        private boolean saver;
        private boolean noAnimations;

        SeasonView(Context context, int season) {
            super(context);
            setClickable(false);
            setFocusable(false);
            leaf.moveTo(0, -1f);
            leaf.cubicTo(0.9f, -0.5f, 0.9f, 0.5f, 0, 1f);
            leaf.cubicTo(-0.9f, 0.5f, -0.9f, -0.5f, 0, -1f);
            leaf.close();
            this.season = season;
            try {
                noAnimations = Settings.Global.getFloat(context.getContentResolver(),
                        Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
            } catch (Throwable ignore) {
            }
        }

        void setSeason(int s) {
            if (s != season) {
                season = s;
                initParticles();
                invalidate();
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            initParticles();
        }

        private void initParticles() {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            float area = (w / (float) AndroidUtilities.density) * (h / (float) AndroidUtilities.density);
            int base = season == WINTER ? 42 : 24;
            count = Math.max(12, Math.min(base, (int) (area / 9000f * base / 3f)));
            count = Math.max(12, Math.min(base, count));
            x = new float[count];
            y = new float[count];
            size = new float[count];
            speed = new float[count];
            phase = new float[count];
            sway = new float[count];
            rot = new float[count];
            rotSpeed = new float[count];
            color = new int[count];
            for (int i = 0; i < count; i++) {
                spawn(i, true);
            }
        }

        private void spawn(int i, boolean anywhere) {
            int w = getWidth(), h = getHeight();
            float dp = AndroidUtilities.density;
            x[i] = rnd.nextFloat() * w;
            phase[i] = rnd.nextFloat() * 6.28f;
            rot[i] = rnd.nextFloat() * 360f;
            rotSpeed[i] = (rnd.nextFloat() - 0.5f) * 90f;
            switch (season) {
                case WINTER:
                    size[i] = dp * (1.4f + rnd.nextFloat() * 2.6f);
                    speed[i] = dp * (22f + rnd.nextFloat() * 38f);
                    sway[i] = dp * (6f + rnd.nextFloat() * 10f);
                    color[i] = 0xFFFFFFFF;
                    break;
                case SPRING:
                    size[i] = dp * (4f + rnd.nextFloat() * 4f);
                    speed[i] = dp * (16f + rnd.nextFloat() * 22f);
                    sway[i] = dp * (14f + rnd.nextFloat() * 18f);
                    color[i] = new int[]{0xFFFFC1D9, 0xFFFFA6C4, 0xFFFFE3EC}[rnd.nextInt(3)];
                    break;
                case SUMMER:
                    size[i] = dp * (2f + rnd.nextFloat() * 3f);
                    speed[i] = -dp * (6f + rnd.nextFloat() * 10f); // поднимаются вверх
                    sway[i] = dp * (5f + rnd.nextFloat() * 8f);
                    color[i] = new int[]{0xFFFFE08A, 0xFFFFF3C4, 0xFFFFD166}[rnd.nextInt(3)];
                    break;
                default:
                    size[i] = dp * (5f + rnd.nextFloat() * 5f);
                    speed[i] = dp * (26f + rnd.nextFloat() * 30f);
                    sway[i] = dp * (16f + rnd.nextFloat() * 22f);
                    color[i] = new int[]{0xFFE8731A, 0xFFC8321E, 0xFFD9A21B, 0xFF8C4A1F}[rnd.nextInt(4)];
            }
            if (anywhere) {
                y[i] = rnd.nextFloat() * h;
            } else {
                y[i] = speed[i] >= 0 ? -size[i] * 2f : h + size[i] * 2f;
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            last = 0;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            long now = System.nanoTime() / 1_000_000L;
            if (now - powerCheck > 3000) {
                powerCheck = now;
                try {
                    PowerManager pm = (PowerManager) getContext().getSystemService(Context.POWER_SERVICE);
                    saver = pm != null && pm.isPowerSaveMode();
                } catch (Throwable ignore) {
                }
            }
            if (saver || noAnimations || count == 0 || !hasWindowFocus()) {
                // Ничего не рисуем и не перерисовываем; проверим снова чуть позже.
                postInvalidateDelayed(1000);
                return;
            }
            float dt = last == 0 ? 0f : Math.min(0.1f, (now - last) / 1000f);
            last = now;
            int w = getWidth(), h = getHeight();
            paint.setStyle(Paint.Style.FILL);
            for (int i = 0; i < count; i++) {
                float t = now / 1000f;
                y[i] += speed[i] * dt;
                float px = x[i] + (float) Math.sin(t * 0.9f + phase[i]) * sway[i];
                rot[i] += rotSpeed[i] * dt;
                if ((speed[i] >= 0 && y[i] > h + size[i] * 2f) || (speed[i] < 0 && y[i] < -size[i] * 2f)) {
                    spawn(i, false);
                }
                float py = y[i];
                switch (season) {
                    case WINTER:
                        paint.setColor(color[i]);
                        paint.setAlpha(i % 7 == 0 ? 235 : 170);
                        if (i % 7 == 0) {
                            drawFlake(canvas, px, py, size[i] * 1.8f, rot[i]);
                        } else {
                            canvas.drawCircle(px, py, size[i], paint);
                        }
                        break;
                    case SPRING:
                        paint.setColor(color[i]);
                        paint.setAlpha(215);
                        canvas.save();
                        canvas.translate(px, py);
                        canvas.rotate(rot[i]);
                        oval.set(-size[i], -size[i] * 0.55f, size[i], size[i] * 0.55f);
                        canvas.drawOval(oval, paint);
                        canvas.restore();
                        break;
                    case SUMMER:
                        float tw = 0.5f + 0.5f * (float) Math.sin(t * 1.6f + phase[i]);
                        paint.setColor(color[i]);
                        paint.setAlpha((int) (70 + 150 * tw));
                        canvas.drawCircle(px, py, size[i], paint);
                        paint.setAlpha((int) (30 + 50 * tw));
                        canvas.drawCircle(px, py, size[i] * 2.2f, paint);
                        break;
                    default:
                        paint.setColor(color[i]);
                        paint.setAlpha(225);
                        canvas.save();
                        canvas.translate(px, py);
                        canvas.rotate(rot[i]);
                        canvas.scale(size[i] * 0.7f, size[i]);
                        canvas.drawPath(leaf, paint);
                        canvas.restore();
                }
            }
            postInvalidateDelayed(FRAME_MS);
        }

        private void drawFlake(Canvas canvas, float cx, float cy, float r, float angle) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, AndroidUtilities.density * 0.9f));
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(angle);
            for (int k = 0; k < 3; k++) {
                canvas.drawLine(-r, 0, r, 0, paint);
                canvas.rotate(60f);
            }
            canvas.restore();
            paint.setStyle(Paint.Style.FILL);
        }
    }
}
