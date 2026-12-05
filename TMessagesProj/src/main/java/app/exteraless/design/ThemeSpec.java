package app.exteraless.design;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Неизменяемая модель темы формата "exteraless-theme" v1.
 * Разбирает и строго проверяет JSON; только данные, никакого кода, URL и путей.
 * Правила совпадают с tools/validate_theme.py.
 */
public final class ThemeSpec {
    public static final String FORMAT = "exteraless-theme";
    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_BYTES = 256 * 1024;

    private static final Pattern ID = Pattern.compile("^[a-z0-9][a-z0-9._-]{0,63}$");
    private static final Pattern HEX = Pattern.compile("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$");
    private static final Pattern NAME = Pattern.compile("^[a-zA-Z][a-zA-Z0-9]{0,31}$");
    private static final Pattern SHA = Pattern.compile("^[0-9a-f]{64}$");

    private static final Set<String> COMPONENT_NAMES = set("buttons", "panels", "navigation", "dialogs", "switches", "sliders", "avatars", "player");
    private static final Set<String> SHAPES = set("circle", "square", "squircle", "hexagon");
    private static final Set<String> FRAMES = set("none", "neon", "dots", "ring");
    private static final Set<String> VISUALIZERS = set("pixel", "glass", "dotmatrix", "none");
    private static final Set<String> ANIMATIONS = set("standard", "fluid", "stepped", "none");
    private static final Set<String> FONT_SOURCES = set("system", "bundled", "asset");

    /** Параметры одного компонента; отсутствующие значения: числа = NaN, строки = null. */
    public static final class Component {
        public final DesignSystemId system;
        public final float cornerRadius;
        public final float blur;
        public final float opacity;
        public final String shape;
        public final String visualizer;
        public final String frameType;
        public final int frameColor;
        public final float frameIntensity;

        Component(DesignSystemId system, float cornerRadius, float blur, float opacity, String shape,
                  String visualizer, String frameType, int frameColor, float frameIntensity) {
            this.system = system;
            this.cornerRadius = cornerRadius;
            this.blur = blur;
            this.opacity = opacity;
            this.shape = shape;
            this.visualizer = visualizer;
            this.frameType = frameType;
            this.frameColor = frameColor;
            this.frameIntensity = frameIntensity;
        }
    }

    public final String id;
    public final String name;
    public final String author;
    public final DesignSystemId base;
    public final boolean dynamicColor;
    public final int seedColor;
    public final Map<String, Integer> palette;
    public final Map<String, Component> components;
    public final String fontSource;
    public final String fontId;
    public final String animations;
    public final boolean reduceEffects;

    private ThemeSpec(String id, String name, String author, DesignSystemId base, boolean dynamicColor,
                      int seedColor, Map<String, Integer> palette, Map<String, Component> components,
                      String fontSource, String fontId, String animations, boolean reduceEffects) {
        this.id = id;
        this.name = name;
        this.author = author;
        this.base = base;
        this.dynamicColor = dynamicColor;
        this.seedColor = seedColor;
        this.palette = Collections.unmodifiableMap(palette);
        this.components = Collections.unmodifiableMap(components);
        this.fontSource = fontSource;
        this.fontId = fontId;
        this.animations = animations;
        this.reduceEffects = reduceEffects;
    }

    /** Разбирает тему из JSON-текста. Бросает ThemeFormatException при любом нарушении формата. */
    public static ThemeSpec parse(String json) {
        if (json == null || json.length() > MAX_BYTES) {
            throw new ThemeFormatException("theme: missing or too large");
        }
        try {
            return fromJson(new JSONObject(json));
        } catch (JSONException e) {
            throw new ThemeFormatException("theme: invalid JSON: " + e.getMessage());
        }
    }

    private static ThemeSpec fromJson(JSONObject root) throws JSONException {
        onlyKeys(root, "$", "format", "schemaVersion", "meta", "base", "colors", "components", "fonts", "effects", "assets");
        if (!FORMAT.equals(root.optString("format"))) {
            throw new ThemeFormatException("$.format: must be '" + FORMAT + "'");
        }
        if (root.optInt("schemaVersion", -1) != SCHEMA_VERSION) {
            throw new ThemeFormatException("$.schemaVersion: unsupported (expected " + SCHEMA_VERSION + ")");
        }

        JSONObject meta = obj(root, "meta", false);
        String id = "", name = "", author = "";
        if (meta != null) {
            onlyKeys(meta, "meta", "id", "name", "author", "description");
            id = meta.optString("id", "");
            if (!ID.matcher(id).matches()) {
                throw new ThemeFormatException("meta.id: invalid id");
            }
            name = shortString(meta, "name");
            author = shortString(meta, "author");
            shortString(meta, "description");
        } else {
            throw new ThemeFormatException("meta: required");
        }

        DesignSystemId base = DesignSystemId.fromId(root.optString("base"));
        if (base == null) {
            throw new ThemeFormatException("$.base: must be material3, liquidglass or nothing");
        }

        boolean dynamic = false;
        int seed = 0;
        Map<String, Integer> palette = new LinkedHashMap<>();
        JSONObject colors = obj(root, "colors", false);
        if (colors != null) {
            onlyKeys(colors, "colors", "mode", "seed", "palette");
            String mode = colors.optString("mode");
            if (!"dynamic".equals(mode) && !"static".equals(mode)) {
                throw new ThemeFormatException("colors.mode: invalid");
            }
            dynamic = "dynamic".equals(mode);
            if (colors.has("seed")) {
                seed = color(colors.getString("seed"), "colors.seed");
            }
            JSONObject pal = obj(colors, "palette", false);
            if (pal != null) {
                if (pal.length() > 40) {
                    throw new ThemeFormatException("colors.palette: up to 40 entries");
                }
                Iterator<String> it = pal.keys();
                while (it.hasNext()) {
                    String key = it.next();
                    if (!NAME.matcher(key).matches()) {
                        throw new ThemeFormatException("colors.palette." + key + ": bad name");
                    }
                    palette.put(key, color(pal.getString(key), "colors.palette." + key));
                }
            }
        }

        Map<String, Component> components = new LinkedHashMap<>();
        JSONObject comps = obj(root, "components", false);
        if (comps != null) {
            Iterator<String> it = comps.keys();
            while (it.hasNext()) {
                String cn = it.next();
                if (!COMPONENT_NAMES.contains(cn)) {
                    throw new ThemeFormatException("components." + cn + ": unknown component");
                }
                components.put(cn, component(comps.getJSONObject(cn), "components." + cn));
            }
        }

        String fontSource = "system";
        String fontId = null;
        JSONObject fonts = obj(root, "fonts", false);
        if (fonts != null) {
            onlyKeys(fonts, "fonts", "ui");
            JSONObject ui = obj(fonts, "ui", false);
            if (ui != null) {
                onlyKeys(ui, "fonts.ui", "source", "id");
                fontSource = ui.optString("source");
                if (!FONT_SOURCES.contains(fontSource)) {
                    throw new ThemeFormatException("fonts.ui.source: invalid");
                }
                if (!"system".equals(fontSource)) {
                    fontId = ui.optString("id", "");
                    if (!ID.matcher(fontId).matches()) {
                        throw new ThemeFormatException("fonts.ui.id: required id");
                    }
                }
            }
        }

        String animations = "standard";
        boolean reduce = false;
        JSONObject effects = obj(root, "effects", false);
        if (effects != null) {
            onlyKeys(effects, "effects", "animations", "reduceEffects");
            if (effects.has("animations")) {
                animations = effects.optString("animations");
                if (!ANIMATIONS.contains(animations)) {
                    throw new ThemeFormatException("effects.animations: invalid");
                }
            }
            if (effects.has("reduceEffects")) {
                Object v = effects.get("reduceEffects");
                if (!(v instanceof Boolean)) {
                    throw new ThemeFormatException("effects.reduceEffects: boolean");
                }
                reduce = (Boolean) v;
            }
        }

        JSONArray assets = root.optJSONArray("assets");
        if (assets != null) {
            for (int i = 0; i < assets.length(); i++) {
                JSONObject a = assets.getJSONObject(i);
                String p = "assets[" + i + "]";
                onlyKeys(a, p, "id", "type", "sha256", "size");
                if (!ID.matcher(a.optString("id", "")).matches()) {
                    throw new ThemeFormatException(p + ".id: invalid");
                }
                String type = a.optString("type");
                if (!"font".equals(type) && !"image".equals(type)) {
                    throw new ThemeFormatException(p + ".type: font|image");
                }
                if (!SHA.matcher(a.optString("sha256", "")).matches()) {
                    throw new ThemeFormatException(p + ".sha256: 64 hex");
                }
                long size = a.optLong("size", -1);
                if (size <= 0 || size > 8L * 1024 * 1024) {
                    throw new ThemeFormatException(p + ".size: 1..8MB");
                }
            }
        }

        return new ThemeSpec(id, name, author, base, dynamic, seed, palette, components,
                fontSource, fontId, animations, reduce);
    }

    private static Component component(JSONObject c, String path) throws JSONException {
        onlyKeys(c, path, "system", "cornerRadius", "blur", "opacity", "shape", "frame", "visualizer");
        DesignSystemId system = DesignSystemId.fromId(c.optString("system"));
        if (system == null) {
            throw new ThemeFormatException(path + ".system: invalid");
        }
        float radius = range(c, "cornerRadius", 0f, 64f, path);
        float blur = range(c, "blur", 0f, 50f, path);
        float opacity = range(c, "opacity", 0f, 1f, path);
        String shape = enumValue(c, "shape", SHAPES, path);
        String visualizer = enumValue(c, "visualizer", VISUALIZERS, path);
        String frameType = null;
        int frameColor = 0;
        float frameIntensity = Float.NaN;
        JSONObject frame = obj(c, "frame", false);
        if (frame != null) {
            onlyKeys(frame, path + ".frame", "type", "color", "intensity");
            frameType = enumValue(frame, "type", FRAMES, path + ".frame");
            if (frameType == null) {
                throw new ThemeFormatException(path + ".frame.type: required");
            }
            if (frame.has("color")) {
                frameColor = color(frame.getString("color"), path + ".frame.color");
            }
            frameIntensity = range(frame, "intensity", 0f, 1f, path + ".frame");
        }
        return new Component(system, radius, blur, opacity, shape, visualizer, frameType, frameColor, frameIntensity);
    }

    private static JSONObject obj(JSONObject parent, String key, boolean required) {
        if (!parent.has(key)) {
            if (required) {
                throw new ThemeFormatException(key + ": required");
            }
            return null;
        }
        JSONObject o = parent.optJSONObject(key);
        if (o == null) {
            throw new ThemeFormatException(key + ": must be object");
        }
        return o;
    }

    private static void onlyKeys(JSONObject o, String path, String... allowed) {
        Set<String> ok = new HashSet<>(Arrays.asList(allowed));
        Iterator<String> it = o.keys();
        while (it.hasNext()) {
            String k = it.next();
            if (!ok.contains(k)) {
                throw new ThemeFormatException(path + "." + k + ": unknown key");
            }
        }
    }

    private static String shortString(JSONObject o, String key) {
        if (!o.has(key)) {
            return "";
        }
        Object v = o.opt(key);
        if (!(v instanceof String) || ((String) v).length() > 200) {
            throw new ThemeFormatException("meta." + key + ": string up to 200 chars");
        }
        return (String) v;
    }

    private static float range(JSONObject o, String key, float lo, float hi, String path) throws JSONException {
        if (!o.has(key)) {
            return Float.NaN;
        }
        Object v = o.get(key);
        if (!(v instanceof Number)) {
            throw new ThemeFormatException(path + "." + key + ": must be number");
        }
        double d = ((Number) v).doubleValue();
        if (d < lo || d > hi) {
            throw new ThemeFormatException(path + "." + key + ": out of range [" + lo + "," + hi + "]");
        }
        return (float) d;
    }

    private static String enumValue(JSONObject o, String key, Set<String> allowed, String path) {
        if (!o.has(key)) {
            return null;
        }
        String v = o.optString(key);
        if (!allowed.contains(v)) {
            throw new ThemeFormatException(path + "." + key + ": invalid");
        }
        return v;
    }

    /** "#RRGGBB" или "#RRGGBBAA" -> ARGB int. */
    static int color(String s, String path) {
        if (s == null || !HEX.matcher(s).matches()) {
            throw new ThemeFormatException(path + ": color must be #RRGGBB or #RRGGBBAA");
        }
        int rgb = (int) Long.parseLong(s.substring(1, 7), 16);
        int alpha = s.length() == 9 ? Integer.parseInt(s.substring(7, 9), 16) : 255;
        return (alpha << 24) | rgb;
    }

    private static Set<String> set(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }
}
