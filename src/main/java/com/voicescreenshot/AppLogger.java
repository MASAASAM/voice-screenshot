package com.voicescreenshot;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public final class AppLogger {

    private static final DateTimeFormatter TS_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static final long MAX_LOG_BYTES = 512 * 1024;
    private static final String UTF8_BOM = "\uFEFF";
    private static final Object LOCK = new Object();

    private AppLogger() {
    }

    public static Path getLogFile() {
        return AppPaths.getLogFilePath();
    }

    public static void ensureFileExists() {
        synchronized (LOCK) {
            Path logFile = getLogFile();
            try {
                if (logFile.getParent() != null) {
                    Files.createDirectories(logFile.getParent());
                }
                if (!Files.exists(logFile) || Files.size(logFile) == 0) {
                    Files.writeString(logFile, UTF8_BOM, StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                }
            } catch (IOException ignored) {
            }
        }
    }

    public static void info(String message) {
        write("INFO", message);
    }

    public static void error(String message) {
        write("ERROR", message);
    }

    private static void write(String level, String message) {
        String line = LocalDateTime.now().format(TS_FORMAT) + " [" + level + "] " + message + System.lineSeparator();
        synchronized (LOCK) {
            Path logFile = getLogFile();
            try {
                if (logFile.getParent() != null) {
                    Files.createDirectories(logFile.getParent());
                }
                if (!Files.exists(logFile) || Files.size(logFile) > MAX_LOG_BYTES || Files.size(logFile) == 0) {
                    Files.writeString(logFile, UTF8_BOM, StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
                }
                Files.writeString(
                        logFile,
                        line,
                        StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND
                );
            } catch (IOException ignored) {
            }
        }
    }
}
