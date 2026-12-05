package app.exteraless.design;

/** Тема не прошла проверку формата. Сообщение содержит путь к ошибочному полю. */
public final class ThemeFormatException extends RuntimeException {
    public ThemeFormatException(String message) {
        super(message);
    }
}
