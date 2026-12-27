package ru.don4ara.voicewheel;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Persistent appearance settings for the player-volume indicator. */
public final class VoiceWheelConfig {
    private static final Logger LOGGER = LoggerFactory.getLogger("voicewheel");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("voicewheel.json");

    private static volatile Data data = new Data();

    private VoiceWheelConfig() {
    }

    public static void load() {
        data = new Data();
        if (Files.isRegularFile(FILE)) {
            try {
                Data loaded = GSON.fromJson(Files.readString(FILE, StandardCharsets.UTF_8), Data.class);
                if (loaded != null) {
                    data = loaded;
                }
            } catch (Exception exception) {
                LOGGER.warn("Could not load VoiceWheel settings; using defaults.", exception);
            }
        }
        sanitise();
        save();
    }

    public static void save() {
        try {
            sanitise();
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(data), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            LOGGER.error("Could not save VoiceWheel settings to {}", FILE, exception);
        }
    }

    private static void sanitise() {
        data.textSize = clamp(data.textSize, 0, 100);
        data.textOpacity = clamp(data.textOpacity, 0, 100);
        data.backgroundOpacity = clamp(data.backgroundOpacity, 0, 100);
        if (data.textColor == null) data.textColor = TextColor.WHITE;
        if (data.backgroundColor == null) data.backgroundColor = BackgroundColor.BLUE;

        data.autoTargetLevel = clamp(data.autoTargetLevel, 0, 100);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** Slider 0 = half size, 20 = current size, 100 = three times current size. */
    public static float getTextScale() {
        return 0.5f + (clamp(data.textSize, 0, 100) / 100.0f) * 2.5f;
    }

    public static int getTextSize() { return data.textSize; }
    public static void setTextSize(int value) { data.textSize = clamp(value, 0, 100); }
    public static int getTextOpacity() { return data.textOpacity; }
    public static void setTextOpacity(int value) { data.textOpacity = clamp(value, 0, 100); }
    public static boolean isBackgroundEnabled() { return data.backgroundEnabled; }
    public static void setBackgroundEnabled(boolean value) { data.backgroundEnabled = value; }
    public static int getBackgroundOpacity() { return data.backgroundOpacity; }
    public static void setBackgroundOpacity(int value) { data.backgroundOpacity = clamp(value, 0, 100); }
    public static TextColor getTextColor() { return data.textColor; }
    public static void setTextColor(TextColor value) { data.textColor = value == null ? TextColor.WHITE : value; }
    public static BackgroundColor getBackgroundColor() { return data.backgroundColor; }
    public static void setBackgroundColor(BackgroundColor value) { data.backgroundColor = value == null ? BackgroundColor.BLUE : value; }

    public static boolean isAutoLevelEnabled() { return data.autoLevelEnabled; }
    public static void setAutoLevelEnabled(boolean value) {
        boolean wasEnabled = data.autoLevelEnabled;
        data.autoLevelEnabled = value;
        if (wasEnabled && !value) {
            VoiceWheelAutoLevel.resetAll(true);
        }
    }
    /** User-facing 0..100 scale mapped to a digital target from -60 to 0 dBFS. */
    public static int getAutoTargetLevel() { return data.autoTargetLevel; }
    public static void setAutoTargetLevel(int value) { data.autoTargetLevel = clamp(value, 0, 100); }
    public static int getAutoTargetDbfs() { return -60 + Math.round(getAutoTargetLevel() * 0.6f); }
    public static boolean isShowAutoVolumeIndicator() { return data.showAutoVolumeIndicator; }
    public static void setShowAutoVolumeIndicator(boolean value) { data.showAutoVolumeIndicator = value; }

    public static int getTextArgb(float fadeOpacity) {
        int alpha = Math.round(255.0f * (getTextOpacity() / 100.0f) * clampFade(fadeOpacity));
        return (alpha << 24) | (data.textColor.rgb & 0x00FFFFFF);
    }

    public static int getBackgroundArgb(float fadeOpacity) {
        if (!isBackgroundEnabled()) return 0;
        int alpha = Math.round(255.0f * (getBackgroundOpacity() / 100.0f) * clampFade(fadeOpacity));
        return (alpha << 24) | (data.backgroundColor.rgb & 0x00FFFFFF);
    }

    private static float clampFade(float fade) {
        return Math.max(0.0f, Math.min(1.0f, fade));
    }

    public enum TextColor {
        WHITE(0xFFFFFF, "config.voicewheel.color.white"),
        YELLOW(0xFFFF55, "config.voicewheel.color.yellow"),
        GREEN(0x55FF55, "config.voicewheel.color.green"),
        CYAN(0x55FFFF, "config.voicewheel.color.cyan"),
        RED(0xFF5555, "config.voicewheel.color.red");

        private final int rgb;
        private final String translationKey;
        TextColor(int rgb, String translationKey) { this.rgb = rgb; this.translationKey = translationKey; }
        public int rgb() { return rgb; }
        public Component displayName() { return Component.translatable(translationKey); }
    }

    public enum BackgroundColor {
        BLUE(0x3366CC, "config.voicewheel.color.blue"),
        DARK(0x20232A, "config.voicewheel.color.dark"),
        PURPLE(0x7137A8, "config.voicewheel.color.purple"),
        GREEN(0x16803C, "config.voicewheel.color.green"),
        RED(0xA82020, "config.voicewheel.color.red");

        private final int rgb;
        private final String translationKey;
        BackgroundColor(int rgb, String translationKey) { this.rgb = rgb; this.translationKey = translationKey; }
        public int rgb() { return rgb; }
        public Component displayName() { return Component.translatable(translationKey); }
    }

    private static final class Data {
        volatile int textSize = 20;
        volatile int textOpacity = 100;
        volatile TextColor textColor = TextColor.WHITE;
        volatile boolean backgroundEnabled = false;
        volatile BackgroundColor backgroundColor = BackgroundColor.BLUE;
        volatile int backgroundOpacity = 35;
        volatile boolean autoLevelEnabled = false;
        // 0 = hard mute; 50 = balanced default (-30 dBFS); 100 = full-scale target (0 dBFS).
        volatile int autoTargetLevel = 50;
        volatile boolean showAutoVolumeIndicator = true;
    }
}
