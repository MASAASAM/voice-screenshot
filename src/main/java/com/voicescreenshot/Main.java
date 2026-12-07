package com.voicescreenshot;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.nio.file.Path;
import java.util.Optional;

public final class Main {

    public static void main(String[] args) {
        if (System.getProperty("jna.encoding") == null) {
            System.setProperty("jna.encoding", "UTF-8");
        }
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch (Exception ignored) {
        }

        try {
            AppConfig config = AppConfig.loadOrCreate();
            Optional<Path> modelOpt = AppPaths.findVoskModelDirectory();
            if (modelOpt.isEmpty()) {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                        null,
                        "Vosk 日本語モデル（model フォルダ）が見つかりませんでした。\n"
                                + "アプリと同じフォルダ、または " + AppPaths.getUserDataDirectory().resolve("model")
                                + " に配置してください。",
                        "VoiceScreenshot - モデル未検出",
                        JOptionPane.ERROR_MESSAGE
                ));
                return;
            }

            // Ensure screenshot folder exists at startup
            AppPaths.getScreenshotsDirectory();

            ScreenshotService screenshotService = new ScreenshotService();
            TrayApp trayApp = new TrayApp(config, screenshotService);
            SwingUtilities.invokeLater(() -> {
                try {
                    trayApp.start(modelOpt.get());
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(
                            null,
                            "常駐トレイの起動に失敗しました: " + ex.getMessage(),
                            "VoiceScreenshot エラー",
                            JOptionPane.ERROR_MESSAGE
                    );
                    System.exit(1);
                }
            });
        } catch (Exception ex) {
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(
                    null,
                    "起動エラー: " + ex.getMessage(),
                    "VoiceScreenshot エラー",
                    JOptionPane.ERROR_MESSAGE
            ));
        }
    }
}
