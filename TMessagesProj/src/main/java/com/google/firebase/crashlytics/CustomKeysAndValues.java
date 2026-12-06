package com.google.firebase.crashlytics;

/** Пустая замена для Builder ключей Crashlytics (см. FirebaseCrashlytics). */
public final class CustomKeysAndValues {
    private CustomKeysAndValues() {
    }

    public static final class Builder {
        public Builder putString(String key, String value) {
            return this;
        }

        public Builder putBoolean(String key, boolean value) {
            return this;
        }

        public Builder putInt(String key, int value) {
            return this;
        }

        public Builder putLong(String key, long value) {
            return this;
        }

        public Builder putFloat(String key, float value) {
            return this;
        }

        public Builder putDouble(String key, double value) {
            return this;
        }

        public CustomKeysAndValues build() {
            return new CustomKeysAndValues();
        }
    }
}
