package app.exteraless.design;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.util.HashMap;

/**
 * Стили «пузырей» для настоящих коллекционных подарков вокруг аватарки в профиле (ProfileGiftsView).
 * Подарки и их положение берёт сам Telegram; здесь только оформление пузыря под эмодзи подарка
 * и размер. Стили: 0 стандартный (Telegram), 1 стекло, 2 Material 3, 3 Nothing.
 */
public final class GiftBubbles {
    private static final String PREFS = "ultimate_design";
    private static final String KEY_STYLE = "gift_bubble_style";
    private static final String KEY_SIZE = "gift_bubble_size";
    private static final String[] STYLE_NAMES = {"Стандартные (Telegram)", "Стекло (Liquid Glass)", "Material 3", "Nothing"};
    private static final String[] SIZE_NAMES = {"Маленькие", "Обычные", "Большие"};
    private static final float[] SIZE_SCALE = {0.85f, 1f, 1.25f};

    private static volatile int style = -1;
    private static volatile int size = -1;

    private static final Paint FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint STROKE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF RECT = new RectF();
    private static final HashMap<Integer, Shader> GLASS = new HashMap<>();

    private GiftBubbles() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void load() {
        if (style >= 0 && size >= 0) {
            return;
        }
        try {
            SharedPreferences p = prefs();
            style = Math.max(0, Math.min(3, p.getInt(KEY_STYLE, 0)));
            size = Math.max(0, Math.min(2, p.getInt(KEY_SIZE, 1)));
        } catch (Throwable t) {
            style = 0;
            size = 1;
        }
    }

    public static String describe() {
        load();
        return style == 0 ? STYLE_NAMES[0] : STYLE_NAMES[style] + ", " + SIZE_NAMES[size].toLowerCase();
    }

    /** Множитель размера подарка (вызывается из Gift.draw). */
    public static float scale() {
        load();
        return style == 0 ? 1f : SIZE_SCALE[size];
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (Math.max(0, Math.min(255, alpha)) << 24);
    }

    /** Рисует пузырь под эмодзи подарка. Холст уже сдвинут в центр подарка. */
    public static void draw(Canvas canvas, int color, float alpha) {
        load();
        int st = style;
        if (st == 0 || alpha <= 0f) {
            return;
        }
        final float r = AndroidUtilities.dp(19);
        final int a255 = (int) (255 * Math.min(1f, alpha));
        if (st == 1) {
            Shader shader = GLASS.get(color);
            if (shader == null) {
                if (GLASS.size() > 24) {
                    GLASS.clear();
                }
                shader = new RadialGradient(-r * 0.35f, -r * 0.4f, r * 1.35f,
                        new int[]{0x66FFFFFF, withAlpha(color, 0x30), withAlpha(color, 0x70)},
                        new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
                GLASS.put(color, shader);
            }
            FILL.setStyle(Paint.Style.FILL);
            FILL.setShader(shader);
            FILL.setAlpha(a255);
            canvas.drawCircle(0, 0, r, FILL);
            FILL.setShader(null);
            STROKE.setStyle(Paint.Style.STROKE);
            STROKE.setStrokeWidth(AndroidUtilities.dp(1.2f));
            STROKE.setColor(withAlpha(0xFFFFFFFF, (int) (0x90 * alpha)));
            canvas.drawCircle(0, 0, r, STROKE);
            // блик сверху слева
            FILL.setStyle(Paint.Style.FILL);
            FILL.setColor(withAlpha(0xFFFFFFFF, (int) (0x78 * alpha)));
            RECT.set(-r * 0.62f, -r * 0.86f, -r * 0.02f, -r * 0.42f);
            canvas.save();
            canvas.rotate(-30f);
            canvas.drawOval(RECT, FILL);
            canvas.restore();
            // световая дуга снизу справа
            STROKE.setStrokeWidth(AndroidUtilities.dp(1.6f));
            STROKE.setColor(withAlpha(0xFFFFFFFF, (int) (0x55 * alpha)));
            RECT.set(-r * 0.82f, -r * 0.82f, r * 0.82f, r * 0.82f);
            canvas.drawArc(RECT, 20f, 70f, false, STROKE);
        } else if (st == 2) {
            FILL.setStyle(Paint.Style.FILL);
            FILL.setColor(withAlpha(color, (int) (0x44 * alpha)));
            canvas.drawCircle(0, 0, r, FILL);
            STROKE.setStyle(Paint.Style.STROKE);
            STROKE.setStrokeWidth(AndroidUtilities.dp(2f));
            STROKE.setColor(withAlpha(color, (int) (0xE6 * alpha)));
            canvas.drawCircle(0, 0, r - AndroidUtilities.dp(1f), STROKE);
        } else {
            FILL.setStyle(Paint.Style.FILL);
            FILL.setColor(withAlpha(0xFF000000, (int) (0xE6 * alpha)));
            canvas.drawCircle(0, 0, r, FILL);
            FILL.setColor(withAlpha(0xFFFFFFFF, (int) (0xCC * alpha)));
            final float dot = AndroidUtilities.dp(0.9f);
            final float ring = r * 0.84f;
            for (int i = 0; i < 20; i++) {
                double ang = Math.PI * 2 * i / 20;
                canvas.drawCircle((float) (Math.cos(ang) * ring), (float) (Math.sin(ang) * ring), dot, FILL);
            }
            FILL.setColor(withAlpha(0xFFD71921, a255));
            canvas.drawCircle(0, -r, AndroidUtilities.dp(2.2f), FILL);
        }
    }

    public static void showDialog(final BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Пузыри подарков в профиле");
        builder.setItems(STYLE_NAMES, (dialog, which) -> {
            style = which;
            savePrefs();
            if (which == 0) {
                Toast.makeText(ApplicationLoader.applicationContext, "Стандартный вид Telegram", Toast.LENGTH_SHORT).show();
            } else {
                showSizeDialog(fragment);
            }
        });
        builder.setNegativeButton("Отмена", null);
        fragment.showDialog(builder.create());
    }

    private static void showSizeDialog(final BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Размер пузырей");
        builder.setItems(SIZE_NAMES, (dialog, which) -> {
            size = which;
            savePrefs();
            Toast.makeText(ApplicationLoader.applicationContext,
                    "Откройте профиль с закреплёнными подарками, чтобы увидеть", Toast.LENGTH_LONG).show();
        });
        builder.setNegativeButton("Отмена", null);
        fragment.showDialog(builder.create());
    }

    private static void savePrefs() {
        try {
            prefs().edit().putInt(KEY_STYLE, Math.max(0, style)).putInt(KEY_SIZE, Math.max(0, size)).apply();
        } catch (Throwable ignore) {
        }
    }
}
