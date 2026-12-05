package app.exteraless.design;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

/**
 * Неоновая рамка вокруг аватарок. Рисуется из ImageReceiver.draw для аватарок (флаг oeIsAvatar),
 * поэтому работает везде, где Telegram рисует аватарки через ImageReceiver.
 * Без размытия и анимаций: несколько обводок с убывающей прозрачностью, дёшево для GPU.
 * Рамка рисуется под изображением, видна внешняя половина обводки; если родитель обрезает
 * дочерние области, внешнее свечение может быть частично срезано.
 */
public final class NeonFrame {
    private static final String PREFS = "ultimate_design";
    private static final String KEY_COLOR = "neon_color";
    private static final String KEY_LEVEL = "neon_level";

    private static final String[] COLOR_NAMES = {"Голубой", "Розовый", "Зелёный", "Фиолетовый", "Оранжевый", "Красный", "Белый"};
    private static final int[] COLORS = {0xFF00E5FF, 0xFFFF2D95, 0xFF39FF14, 0xFFB026FF, 0xFFFF8A00, 0xFFFF1E1E, 0xFFFFFFFF};
    private static final String[] LEVEL_NAMES = {"Слабая", "Средняя", "Сильная"};

    private static volatile boolean loaded;
    private static volatile int color;
    private static volatile int level = 1;

    private static final Paint PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF RECT = new RectF();

    private NeonFrame() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        try {
            SharedPreferences p = prefs();
            color = p.getInt(KEY_COLOR, 0);
            level = Math.max(0, Math.min(2, p.getInt(KEY_LEVEL, 1)));
        } catch (Throwable t) {
            color = 0;
        }
        loaded = true;
    }

    public static boolean isEnabled() {
        ensureLoaded();
        return color != 0;
    }

    public static String describe() {
        ensureLoaded();
        if (color == 0) {
            return "Выключена";
        }
        String name = "Свой цвет";
        for (int i = 0; i < COLORS.length; i++) {
            if (COLORS[i] == color) {
                name = COLOR_NAMES[i];
            }
        }
        return name + ", сила: " + LEVEL_NAMES[level].toLowerCase();
    }

    /** Вызывается из ImageReceiver.draw перед отрисовкой аватарки (только основной поток). */
    public static void draw(Canvas canvas, float x, float y, float w, float h, int radius) {
        ensureLoaded();
        int c = color;
        if (c == 0 || canvas == null || w < AndroidUtilities.dp(18) || h < AndroidUtilities.dp(18)) {
            return;
        }
        int lv = level;
        int layers = lv == 0 ? 2 : (lv == 1 ? 3 : 4);
        float strength = lv == 0 ? 0.45f : (lv == 1 ? 0.7f : 1f);
        float base = Math.max(AndroidUtilities.dp(1.25f), Math.min(w, h) * 0.03f);
        float step = Math.max(AndroidUtilities.dp(1.5f), Math.min(w, h) * 0.045f) * (0.8f + 0.2f * lv);
        float r = Math.max(0, Math.min(radius, Math.min(w, h) / 2f));
        RECT.set(x, y, x + w, y + h);
        PAINT.setStyle(Paint.Style.STROKE);
        for (int i = layers; i >= 0; i--) {
            float width = base * 2f + i * step;
            float fade = i == 0 ? 1f : (0.55f / (1f + i * 0.9f)) * strength;
            int alpha = Math.max(0, Math.min(255, (int) (255 * fade)));
            PAINT.setStrokeWidth(width);
            PAINT.setColor((c & 0x00FFFFFF) | (alpha << 24));
            canvas.drawRoundRect(RECT, r, r, PAINT);
        }
    }

    public static void showDialog(final BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        final CharSequence[] items = new CharSequence[COLOR_NAMES.length + 1];
        items[0] = "Выключить";
        for (int i = 0; i < COLOR_NAMES.length; i++) {
            items[i + 1] = COLOR_NAMES[i];
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Неоновая рамка аватарок");
        builder.setItems(items, (dialog, which) -> {
            if (which == 0) {
                save(0, level);
                toast("Рамка выключена. Применится при обновлении списка или перезапуске");
            } else {
                final int picked = COLORS[which - 1];
                showLevelDialog(fragment, picked);
            }
        });
        builder.setNegativeButton("Отмена", null);
        fragment.showDialog(builder.create());
    }

    private static void showLevelDialog(final BaseFragment fragment, final int pickedColor) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Сила свечения");
        builder.setItems(new CharSequence[]{LEVEL_NAMES[0], LEVEL_NAMES[1], LEVEL_NAMES[2]}, (dialog, which) -> {
            save(pickedColor, which);
            toast("Применится при обновлении списка или перезапуске");
        });
        builder.setNegativeButton("Отмена", null);
        fragment.showDialog(builder.create());
    }

    private static void save(int newColor, int newLevel) {
        color = newColor;
        level = newLevel;
        loaded = true;
        try {
            prefs().edit().putInt(KEY_COLOR, newColor).putInt(KEY_LEVEL, newLevel).apply();
        } catch (Throwable ignore) {
        }
    }

    private static void toast(String text) {
        AndroidUtilities.runOnUIThread(() ->
                Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_LONG).show());
    }
}
