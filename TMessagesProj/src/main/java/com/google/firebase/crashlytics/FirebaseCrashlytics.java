package com.google.firebase.crashlytics;

/**
 * Пустая замена FirebaseCrashlytics: библиотека удалена из сборки (телеметрии нет),
 * а вызовы в коде Exteraless остаются безопасными и ничего не отправляют и не сохраняют.
 */
public final class FirebaseCrashlytics {
    private static final FirebaseCrashlytics INSTANCE = new FirebaseCrashlytics();

    private FirebaseCrashlytics() {
    }

    public static FirebaseCrashlytics getInstance() {
        return INSTANCE;
    }

    public void setCrashlyticsCollectionEnabled(boolean enabled) {
    }

    public void recordException(Throwable throwable) {
    }

    public void recordException(Throwable throwable, CustomKeysAndValues keysAndValues) {
    }

    public void log(String message) {
    }

    public void setUserId(String id) {
    }

    public void setCustomKey(String key, boolean value) {
    }

    public void setCustomKey(String key, int value) {
    }

    public void setCustomKey(String key, long value) {
    }

    public void setCustomKey(String key, float value) {
    }

    public void setCustomKey(String key, double value) {
    }

    public void setCustomKey(String key, String value) {
    }
}
