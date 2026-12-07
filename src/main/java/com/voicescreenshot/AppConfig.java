package com.voicescreenshot;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;

public final class AppConfig {

    public enum CaptureMode {
        ACTIVE_WINDOW,
        FULL_SCREEN;

        public static CaptureMode fromString(String value) {
            if (value == null) {
                return ACTIVE_WINDOW;
            }
            try {
                return CaptureMode.valueOf(value.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                return ACTIVE_WINDOW;
            }
        }
    }

    private static final String KEY_KEYWORDS = "keywords";
    private static final String KEY_CAPTURE_MODE = "captureMode";
    private static final String KEY_COOLDOWN_SECONDS = "cooldownSeconds";

    private static final String DEFAULT_KEYWORDS = "いま,今";
    private static final CaptureMode DEFAULT_CAPTURE_MODE = CaptureMode.ACTIVE_WINDOW;
    private static final double DEFAULT_COOLDOWN_SECONDS = 2.0;

    private final Path configPath;
    private volatile String keywordsRaw;
    private volatile List<String> keywords;
    private volatile CaptureMode captureMode;
    private volatile double cooldownSeconds;

    public AppConfig(Path configPath) {
        this.configPath = configPath;
        this.keywordsRaw = DEFAULT_KEYWORDS;
        this.keywords = parseKeywords(DEFAULT_KEYWORDS);
        this.captureMode = DEFAULT_CAPTURE_MODE;
        this.cooldownSeconds = DEFAULT_COOLDOWN_SECONDS;
    }

    public static AppConfig loadOrCreate() throws IOException {
        Path path = AppPaths.getConfigFilePath();
        AppConfig config = new AppConfig(path);
        if (Files.exists(path)) {
            config.load();
        } else {
            config.save();
        }
        return config;
    }

    public synchronized void load() throws IOException {
        Properties props = new Properties();
        try (InputStreamReader reader = new InputStreamReader(Files.newInputStream(configPath), StandardCharsets.UTF_8)) {
            props.load(reader);
        }

        String loadedKeywords = props.getProperty(KEY_KEYWORDS, DEFAULT_KEYWORDS);
        this.keywordsRaw = loadedKeywords;
        this.keywords = parseKeywords(loadedKeywords);
        this.captureMode = CaptureMode.fromString(props.getProperty(KEY_CAPTURE_MODE));

        String cooldownStr = props.getProperty(KEY_COOLDOWN_SECONDS, String.valueOf(DEFAULT_COOLDOWN_SECONDS));
        try {
            double parsed = Double.parseDouble(cooldownStr.trim());
            this.cooldownSeconds = parsed >= 0 ? parsed : DEFAULT_COOLDOWN_SECONDS;
        } catch (NumberFormatException e) {
            this.cooldownSeconds = DEFAULT_COOLDOWN_SECONDS;
        }
    }

    public synchronized void save() throws IOException {
        if (configPath.getParent() != null) {
            Files.createDirectories(configPath.getParent());
        }
        Properties props = new Properties();
        props.setProperty(KEY_KEYWORDS, keywordsRaw);
        props.setProperty(KEY_CAPTURE_MODE, captureMode.name());
        props.setProperty(KEY_COOLDOWN_SECONDS, formatCooldown(cooldownSeconds));

        try (OutputStreamWriter writer = new OutputStreamWriter(Files.newOutputStream(configPath), StandardCharsets.UTF_8)) {
            props.store(writer, "VoiceScreenshot Configuration");
        }
    }

    public String getKeywordsRaw() {
        return keywordsRaw;
    }

    public List<String> getKeywords() {
        return keywords;
    }

    public synchronized void setKeywords(String rawKeywords) throws IOException {
        String sanitized = rawKeywords == null ? "" : rawKeywords.trim();
        this.keywordsRaw = sanitized;
        this.keywords = parseKeywords(sanitized);
        save();
    }

    public CaptureMode getCaptureMode() {
        return captureMode;
    }

    public synchronized void setCaptureMode(CaptureMode mode) throws IOException {
        this.captureMode = mode != null ? mode : DEFAULT_CAPTURE_MODE;
        save();
    }

    public double getCooldownSeconds() {
        return cooldownSeconds;
    }

    public long getCooldownMillis() {
        return Math.round(cooldownSeconds * 1000.0);
    }

    public Path getConfigPath() {
        return configPath;
    }

    private static List<String> parseKeywords(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split("[,、]"))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static String formatCooldown(double value) {
        if (value == Math.rint(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }
}
