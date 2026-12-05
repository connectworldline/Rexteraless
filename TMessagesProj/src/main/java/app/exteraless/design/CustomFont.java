package app.exteraless.design;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MediaController;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/**
 * Свой шрифт интерфейса из файла на устройстве (.ttf/.otf).
 * Файл копируется в приватный каталог приложения; подмена идёт в AndroidUtilities.getTypeface.
 * Моноширинный шрифт, Merriweather и шрифт инициалов не заменяются.
 */
public final class CustomFont {
    public static final int REQUEST_CODE = 7311;
    private static final long MAX_BYTES = 20L * 1024 * 1024;
    private static final String PREFS = "ultimate_design";
    private static final String KEY_NAME = "custom_font_name";

    private static final Object LOCK = new Object();
    private static Typeface base;
    private static boolean loaded;

    private CustomFont() {
    }

    private static File fontFile() {
        return new File(ApplicationLoader.applicationContext.getFilesDir(), "custom_font.bin");
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled() {
        try {
            return fontFile().isFile() && prefs().getString(KEY_NAME, null) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    public static String describe() {
        if (!isEnabled()) {
            return "Выключен: используется шрифт Telegram";
        }
        return prefs().getString(KEY_NAME, "");
    }

    private static Typeface loadBase() {
        synchronized (LOCK) {
            if (!loaded) {
                loaded = true;
                base = null;
                try {
                    if (isEnabled()) {
                        base = Typeface.createFromFile(fontFile());
                    }
                } catch (Throwable t) {
                    FileLog.e(t);
                    base = null;
                }
            }
            return base;
        }
    }

    /** Подмена для AndroidUtilities.getTypeface(assetPath). null = использовать стандартный шрифт. */
    public static Typeface forAsset(String assetPath) {
        if (assetPath == null) {
            return null;
        }
        Typeface font = loadBase();
        if (font == null) {
            return null;
        }
        String p = assetPath.toLowerCase(Locale.ROOT);
        if (p.contains("mono") || p.contains("mw_bold") || p.contains("nunito")) {
            return null;
        }
        boolean bold = p.contains("medium") || p.contains("bold");
        boolean italic = p.contains("italic");
        int style = (bold ? Typeface.BOLD : 0) | (italic ? Typeface.ITALIC : 0);
        try {
            return Typeface.create(font, style);
        } catch (Throwable t) {
            FileLog.e(t);
            return null;
        }
    }

    /** Нажатие на пункт настроек. */
    public static void showDialog(final BaseFragment fragment) {
        Activity activity = fragment.getParentActivity();
        if (activity == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setTitle("Свой шрифт");
        builder.setMessage("Выбери файл шрифта .ttf или .otf. Он применится к тексту интерфейса. "
                + "Чтобы шрифт применился везде, потом перезапусти приложение.\n\nСейчас: " + describe());
        builder.setPositiveButton("Выбрать файл", (dialog, which) -> {
            Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
            intent.setType("*/*");
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                fragment.startActivityForResult(intent, REQUEST_CODE);
            } catch (Exception e) {
                FileLog.e(e);
                toast("Не удалось открыть выбор файла");
            }
        });
        if (isEnabled()) {
            builder.setNegativeButton("Сбросить", (dialog, which) -> reset());
        } else {
            builder.setNegativeButton("Отмена", null);
        }
        fragment.showDialog(builder.create());
    }

    /** Вызывать из onActivityResultFragment. true = результат обработан. */
    public static boolean handleResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != REQUEST_CODE) {
            return false;
        }
        if (resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
            return true;
        }
        Uri uri = data.getData();
        File tmp = new File(ApplicationLoader.applicationContext.getFilesDir(), "custom_font.tmp");
        try (InputStream in = ApplicationLoader.applicationContext.getContentResolver().openInputStream(uri)) {
            if (in == null) {
                toast("Не удалось прочитать файл");
                return true;
            }
            long total = 0;
            byte[] buf = new byte[16 * 1024];
            try (OutputStream out = new FileOutputStream(tmp)) {
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_BYTES) {
                        out.close();
                        tmp.delete();
                        toast("Файл слишком большой (максимум 20 МБ)");
                        return true;
                    }
                    out.write(buf, 0, n);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
            tmp.delete();
            toast("Ошибка чтения файла");
            return true;
        }
        if (!looksLikeFont(tmp)) {
            tmp.delete();
            toast("Это не файл шрифта (нужен .ttf или .otf)");
            return true;
        }
        File dest = fontFile();
        if (dest.exists()) {
            dest.delete();
        }
        if (!tmp.renameTo(dest)) {
            tmp.delete();
            toast("Не удалось сохранить шрифт");
            return true;
        }
        String name = null;
        try {
            name = MediaController.getFileName(uri);
        } catch (Throwable ignore) {
        }
        if (name == null || name.isEmpty()) {
            name = "Свой шрифт";
        }
        prefs().edit().putString(KEY_NAME, name).apply();
        refresh();
        toast("Шрифт применён. Перезапусти приложение для полного эффекта");
        return true;
    }

    private static void reset() {
        fontFile().delete();
        prefs().edit().remove(KEY_NAME).apply();
        refresh();
        toast("Шрифт сброшен. Перезапусти приложение");
    }

    private static void refresh() {
        synchronized (LOCK) {
            loaded = false;
            base = null;
        }
        AndroidUtilities.clearTypefaceCache();
    }

    /** Проверка сигнатуры: TrueType, OpenType (OTTO) или коллекция (ttcf). */
    private static boolean looksLikeFont(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] h = new byte[4];
            if (in.read(h) != 4) {
                return false;
            }
            boolean ttf = h[0] == 0 && h[1] == 1 && h[2] == 0 && h[3] == 0;
            boolean otto = h[0] == 'O' && h[1] == 'T' && h[2] == 'T' && h[3] == 'O';
            boolean ttcf = h[0] == 't' && h[1] == 't' && h[2] == 'c' && h[3] == 'f';
            boolean trueTag = h[0] == 't' && h[1] == 'r' && h[2] == 'u' && h[3] == 'e';
            return ttf || otto || ttcf || trueTag;
        } catch (Exception e) {
            return false;
        }
    }

    private static void toast(String text) {
        AndroidUtilities.runOnUIThread(() ->
                Toast.makeText(ApplicationLoader.applicationContext, text, Toast.LENGTH_LONG).show());
    }
}
