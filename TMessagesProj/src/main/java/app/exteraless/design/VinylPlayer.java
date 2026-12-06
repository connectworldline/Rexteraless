package app.exteraless.design;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.view.View;
import android.widget.Toast;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.ImageReceiver;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.util.WeakHashMap;

/**
 * Виниловая пластинка вместо обычной обложки в плеере: чёрный диск с канавками, дорожками, бликом и
 * наклейкой в центре, где показывается обложка трека. Подключается через стиль «диск» плеера Exteraless
 * (рисуется, когда в плеере выбрана обложка «диск» и винил включён). Вращение уже есть в плеере (updateSpin).
 */
public final class VinylPlayer {
    private static final String PREFS = "ultimate_design";
    private static final String KEY = "vinyl_enabled";
    private static final float LABEL_FRACTION = 0.36f;

    private static volatile int enabled = -1;
    private static final WeakHashMap<View, Renderer> RENDERERS = new WeakHashMap<>();

    private VinylPlayer() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled() {
        int v = enabled;
        if (v < 0) {
            try {
                v = prefs().getBoolean(KEY, true) ? 1 : 0;
            } catch (Throwable t) {
                v = 0;
            }
            enabled = v;
        }
        return v == 1;
    }

    public static String describe() {
        return isEnabled() ? "Включён" : "Выключен";
    }

    public static void showDialog(final BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Винил для стиля «диск»");
        builder.setItems(new CharSequence[]{"Выключить", "Включить"}, (dialog, which) -> {
            enabled = which;
            try {
                prefs().edit().putBoolean(KEY, which == 1).apply();
            } catch (Throwable ignore) {
            }
            RENDERERS.clear();
            Toast.makeText(ApplicationLoader.applicationContext,
                    which == 1 ? "Винил включён. В настройках плеера выбери вид обложки «диск»" : "Винил выключен: диск как раньше",
                    Toast.LENGTH_LONG).show();
        });
        builder.setNegativeButton("Отмена", null);
        fragment.showDialog(builder.create());
    }

    /** Рисует винил вместо обычной обложки (вызывается из CoverImage.onDraw). */
    public static void draw(View view, Canvas canvas, ImageReceiver image) {
        Renderer r = RENDERERS.get(view);
        if (r == null) {
            r = new Renderer();
            RENDERERS.put(view, r);
        }
        r.draw(view, canvas, image);
    }

    private static final class Renderer {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint shape = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Bitmap body;
        private int bodySize;
        private Shader sheen;
        private int sheenSize;
        private int labelRadiusApplied = -1;

        void draw(View v, Canvas c, ImageReceiver image) {
            int w = v.getWidth();
            int h = v.getHeight();
            int size = Math.min(w, h);
            if (size <= 8) {
                return;
            }
            float cx = w / 2f;
            float cy = h / 2f;
            float radius = size / 2f;
            float labelR = radius * LABEL_FRACTION;
            ensureBody(size);
            if (body != null) {
                c.drawBitmap(body, (w - bodySize) / 2f, (h - bodySize) / 2f, paint);
            }

            // Блик на пластинке (статичный рисунок, вращается вместе с диском)
            if (sheen == null || sheenSize != size) {
                sheen = new SweepGradient(cx, cy,
                        new int[]{0x00FFFFFF, 0x2EFFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x2EFFFFFF, 0x00FFFFFF, 0x00FFFFFF},
                        new float[]{0f, 0.08f, 0.18f, 0.5f, 0.58f, 0.68f, 1f});
                sheenSize = size;
            }
            shape.setStyle(Paint.Style.FILL);
            shape.setShader(sheen);
            c.drawCircle(cx, cy, radius * 0.97f, shape);
            shape.setShader(null);

            // Наклейка: обложка трека, обрезанная кругом
            image.setImageCoords(cx - labelR, cy - labelR, labelR * 2f, labelR * 2f);
            int lr = (int) labelR;
            if (labelRadiusApplied != lr) {
                image.setRoundRadius(lr);
                labelRadiusApplied = lr;
            }
            if (image.hasBitmapImage()) {
                image.draw(c);
            } else {
                shape.setColor(0xFF3A3A3F);
                c.drawCircle(cx, cy, labelR, shape);
            }
            // Объём наклейки: затемнение к краю и тонкий контур
            shape.setShader(new RadialGradient(cx, cy, labelR,
                    new int[]{0x00000000, 0x00000000, 0x40000000}, new float[]{0f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, labelR, shape);
            shape.setShader(null);
            shape.setStyle(Paint.Style.STROKE);
            shape.setStrokeWidth(Math.max(1f, radius * 0.008f));
            shape.setColor(0x55000000);
            c.drawCircle(cx, cy, labelR, shape);

            // Отверстие под ось
            float hole = radius * 0.03f;
            shape.setStyle(Paint.Style.FILL);
            shape.setColor(0xFF0A0A0A);
            c.drawCircle(cx, cy, hole, shape);
            shape.setStyle(Paint.Style.STROKE);
            shape.setStrokeWidth(Math.max(1f, radius * 0.01f));
            shape.setColor(0xFFB8B8BD);
            c.drawCircle(cx, cy, hole * 1.35f, shape);
            shape.setStyle(Paint.Style.FILL);
        }

        private void ensureBody(int size) {
            if (body != null && bodySize == size) {
                return;
            }
            int s = Math.min(size, 1024);
            try {
                Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
                Canvas g = new Canvas(b);
                float r = s / 2f;
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setStyle(Paint.Style.FILL);
                p.setShader(new RadialGradient(r, r, r,
                        new int[]{0xFF1A1A1C, 0xFF0C0C0D, 0xFF151517, 0xFF050506},
                        new float[]{0f, 0.5f, 0.9f, 1f}, Shader.TileMode.CLAMP));
                g.drawCircle(r, r, r, p);
                p.setShader(null);
                p.setStyle(Paint.Style.STROKE);

                float inner = r * LABEL_FRACTION * 1.08f;
                float outer = r * 0.965f;
                float step = Math.max(1f, r * 0.0065f);
                int i = 0;
                for (float rr = inner; rr < outer; rr += step, i++) {
                    float n = (float) Math.sin(i * 1.7f) * 0.5f + 0.5f;
                    int a = (int) (10 + 22 * n);
                    p.setStrokeWidth(Math.max(0.6f, step * 0.45f));
                    p.setColor(i % 2 == 0 ? ((a << 24) | 0xFFFFFF) : 0x55000000);
                    g.drawCircle(r, r, rr, p);
                }
                float[] gaps = {0.35f, 0.62f, 0.8f};
                for (float k : gaps) {
                    p.setStrokeWidth(step * 2.2f);
                    p.setColor(0xCC000000);
                    g.drawCircle(r, r, inner + (outer - inner) * k, p);
                }
                p.setStrokeWidth(r * 0.03f);
                p.setColor(0xFF0A0A0B);
                g.drawCircle(r, r, r * 0.975f, p);
                p.setStrokeWidth(Math.max(1f, r * 0.012f));
                p.setColor(0x44FFFFFF);
                g.drawCircle(r, r, r * 0.99f, p);
                p.setStrokeWidth(Math.max(1f, r * 0.008f));
                p.setColor(0x22FFFFFF);
                g.drawCircle(r, r, inner, p);

                if (body != null) {
                    body.recycle();
                }
                body = b;
                bodySize = s;
            } catch (Throwable t) {
                body = null;
                bodySize = size;
            }
        }
    }
}
