package com.voicescreenshot;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;

public final class AppPaths {

    private AppPaths() {
    }

    public static Path getAppDirectory() {
        try {
            Path codeSource = Paths.get(
                    AppPaths.class.getProtectionDomain().getCodeSource().getLocation().toURI()
            );
            Path dir = Files.isDirectory(codeSource) ? codeSource : codeSource.getParent();
            if (dir != null) {
                return dir;
            }
        } catch (URISyntaxException | SecurityException ignored) {
        }
        return Paths.get("").toAbsolutePath();
    }

    public static Path getUserDataDirectory() {
        return Paths.get(System.getProperty("user.home"), ".voice-screenshot");
    }

    public static Path getConfigFilePath() {
        return resolveWritableDataDirectory().resolve("config.properties");
    }

    public static Path getLogFilePath() {
        return resolveWritableDataDirectory().resolve("voice-screenshot.log");
    }

    private static Path resolveWritableDataDirectory() {
        Path appDir = getAppDirectory();
        // jpackage app-image places jars inside <root>/app; prefer <root> if writable, else appDir, else user home
        Path parentDir = appDir.getFileName() != null && appDir.getFileName().toString().equals("app")
                && appDir.getParent() != null ? appDir.getParent() : appDir;

        if (isDirectoryWritable(parentDir)) {
            return parentDir;
        }
        if (isDirectoryWritable(appDir)) {
            return appDir;
        }
        Path userDir = getUserDataDirectory();
        try {
            Files.createDirectories(userDir);
        } catch (IOException ignored) {
        }
        return userDir;
    }

    public static Path getScreenshotsDirectory() throws IOException {
        Path dir = Paths.get(System.getProperty("user.home"), "Pictures", "VoiceScreenshots");
        Files.createDirectories(dir);
        return dir;
    }

    public static Optional<Path> findVoskModelDirectory() {
        Path appDir = getAppDirectory();
        Path parentDir = appDir.getParent();
        Path cwd = Paths.get("").toAbsolutePath();

        Path[] candidates = new Path[]{
                appDir.resolve("model"),
                parentDir != null ? parentDir.resolve("model") : appDir.resolve("model"),
                cwd.resolve("model"),
                cwd.resolve("app-resources").resolve("model"),
                getUserDataDirectory().resolve("model")
        };

        for (Path candidate : candidates) {
            if (Files.isDirectory(candidate) && Files.exists(candidate.resolve("conf"))) {
                return Optional.of(candidate);
            }
        }
        return Optional.empty();
    }

    private static boolean isDirectoryWritable(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) {
            return false;
        }
        try {
            Path testFile = Files.createTempFile(dir, ".write-test-", ".tmp");
            Files.deleteIfExists(testFile);
            return true;
        } catch (IOException e) {
            return false;
        }
    }
}
