package app.exteraless.design;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Surface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;

/**
 * Режим «В поездке»: точки по краям экрана смещаются против ускорения (как Vehicle Motion Cues в iOS 26),
 * чтобы уменьшить укачивание. Датчик линейного ускорения не требует разрешений и работает,
 * только пока оверлей виден на экране.
 */
public final class MotionCues {
    private static final String PREFS = "ultimate_design";
    private static final String KEY_MODE = "motion_mode"; // 0 выкл, 1 слабый, 2 обычный, 3 заметный
    private static final String OVERLAY_TAG = "fork_motion_cues";
    private static final String[] MODE_NAMES = {"Выключен", "Слабый", "Обычный", "Заметный"};

    private static volatile int mode = -1;

    private MotionCues() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static int mode() {
        int m = mode;
        if (m < 0) {
            try {
                m = Math.max(0, Math.min(3, prefs().getInt(KEY_MODE, 0)));
            } catch (Throwable t) {
                m = 0;
            }
            mode = m;
        }
        return m;
    }

    public static String describe() {
        return MODE_NAMES[mode()];
    }

    /** Вызывается из LaunchActivity.onResume: добавляет или убирает оверлей. */
    public static void install(Activity activity) {
        try {
            ViewGroup content = activity.findViewById(android.R.id.content);
            if (content == null) {
                return;
            }
            View existing = content.findViewWithTag(OVERLAY_TAG);
            if (mode() == 0) {
                if (existing != null) {
                    content.removeView(existing);
                }
                return;
            }
            if (existing == null) {
                CuesView view = new CuesView(activity);
                view.setTag(OVERLAY_TAG);
                content.addView(view, new FrameLayout.LayoutParams(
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
        builder.setTitle("Режим «В поездке»");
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
                    which == 0 ? "Выключено" : "Точки по краям экрана реагируют на движение", Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton("Отмена", null);
        fragment.showDialog(builder.create());
    }

    /** Прозрачный оверлей, не перехватывающий касания. */
    private static final class CuesView extends View implements SensorEventListener {
        private static final int DOTS = 9;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint outline = new Paint(Paint.ANTI_ALIAS_FLAG);
        private SensorManager sensors;
        private float ax, ay; // сглаженное ускорение в системе экрана
        private float sx, sy; // текущее смещение, px
        private long lastDraw;

        CuesView(Context context) {
            super(context);
            setClickable(false);
            setFocusable(false);
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(0xCCFFFFFF);
            outline.setStyle(Paint.Style.STROKE);
            outline.setColor(0x66000000);
            outline.setStrokeWidth(AndroidUtilities.dp(1));
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            sensors = (SensorManager) getContext().getSystemService(Context.SENSOR_SERVICE);
            if (sensors != null) {
                Sensor s = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION);
                if (s != null) {
                    sensors.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME);
                }
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            if (sensors != null) {
                sensors.unregisterListener(this);
            }
        }

        @Override
        protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
        }

        @Override
        public void onSensorChanged(SensorEvent e) {
            float x = e.values[0], y = e.values[1];
            float screenX, screenY;
            int rotation = Surface.ROTATION_0;
            try {
                rotation = getDisplay() != null ? getDisplay().getRotation() : Surface.ROTATION_0;
            } catch (Throwable ignore) {
            }
            switch (rotation) {
                case Surface.ROTATION_90:
                    screenX = y;
                    screenY = -x;
                    break;
                case Surface.ROTATION_180:
                    screenX = -x;
                    screenY = -y;
                    break;
                case Surface.ROTATION_270:
                    screenX = -y;
                    screenY = x;
                    break;
                default:
                    screenX = x;
                    screenY = y;
            }
            ax += (screenX - ax) * 0.25f;
            ay += (screenY - ay) * 0.25f;
            long now = System.nanoTime();
            if (now - lastDraw > 16_000_000L) {
                lastDraw = now;
                postInvalidateOnAnimation();
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int m = mode();
            if (m == 0) {
                return;
            }
            float gain = AndroidUtilities.dp(m == 1 ? 5 : (m == 2 ? 9 : 14));
            float max = AndroidUtilities.dp(m == 1 ? 14 : (m == 2 ? 26 : 38));
            float targetX = clamp(-ax * gain, max);
            float targetY = clamp(ay * gain, max);
            sx += (targetX - sx) * 0.35f;
            sy += (targetY - sy) * 0.35f;
            float r = AndroidUtilities.dp(m == 1 ? 3 : (m == 2 ? 4 : 5));
            int w = getWidth(), h = getHeight();
            float edge = AndroidUtilities.dp(10);
            for (int i = 0; i < DOTS; i++) {
                float t = (i + 0.5f) / DOTS;
                float y = h * t + sy;
                dot(canvas, edge + sx, y, r);
                dot(canvas, w - edge + sx, y, r);
            }
            for (int i = 1; i < 5; i++) {
                float x = w * i / 5f + sx;
                dot(canvas, x, edge + sy, r);
                dot(canvas, x, h - edge + sy, r);
            }
        }

        private void dot(Canvas c, float x, float y, float r) {
            c.drawCircle(x, y, r, fill);
            c.drawCircle(x, y, r, outline);
        }

        private static float clamp(float v, float max) {
            return Math.max(-max, Math.min(max, v));
        }
    }
}
