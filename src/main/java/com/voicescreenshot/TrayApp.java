package com.voicescreenshot;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.AWTException;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CheckboxMenuItem;
import java.awt.Color;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.awt.Graphics2D;
import java.awt.Menu;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.RenderingHints;
import java.awt.SystemTray;
import java.awt.Toolkit;
import java.awt.TrayIcon;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

public final class TrayApp {

    private final AppConfig config;
    private final ScreenshotService screenshotService;
    private TrayIcon trayIcon;
    private VoiceTriggerService voiceService;

    private CheckboxMenuItem activeWindowItem;
    private CheckboxMenuItem fullScreenItem;

    public TrayApp(AppConfig config, ScreenshotService screenshotService) {
        this.config = config;
        this.screenshotService = screenshotService;
    }

    public void start(Path modelPath) throws AWTException {
        if (!SystemTray.isSupported()) {
            throw new UnsupportedOperationException("この環境では SystemTray がサポートされていません。");
        }

        SystemTray tray = SystemTray.getSystemTray();
        PopupMenu popup = buildPopupMenu();
        trayIcon = new TrayIcon(createTrayIconImage(), "VoiceScreenshot - 音声待機中", popup);
        trayIcon.setImageAutoSize(true);
        tray.add(trayIcon);

        AppLogger.ensureFileExists();
        AppLogger.info("Application starting. keywords=" + config.getKeywords()
                + ", captureMode=" + config.getCaptureMode()
                + ", configPath=" + config.getConfigPath());

        voiceService = new VoiceTriggerService(
                config,
                modelPath,
                this::handleKeywordTriggered,
                this::handleRecognizedText,
                this::handleVoiceError
        );
        voiceService.start();

        trayIcon.displayMessage(
                "VoiceScreenshot",
                "音声待機を開始しました（キーワード: " + String.join(", ", config.getKeywords()) + "）",
                TrayIcon.MessageType.INFO
        );
    }

    private PopupMenu buildPopupMenu() {
        PopupMenu popup = new PopupMenu();

        MenuItem captureActiveItem = new MenuItem("アクティブウインドウを撮影");
        captureActiveItem.addActionListener(e ->
                captureFromMenu(AppConfig.CaptureMode.ACTIVE_WINDOW, "手動: アクティブウインドウ"));

        MenuItem captureFullItem = new MenuItem("画面全体を撮影");
        captureFullItem.addActionListener(e ->
                captureFromMenu(AppConfig.CaptureMode.FULL_SCREEN, "手動: 画面全体"));

        Menu targetMenu = new Menu("撮影対象");
        activeWindowItem = new CheckboxMenuItem("アクティブウィンドウ");
        fullScreenItem = new CheckboxMenuItem("画面全体");
        syncCaptureModeChecks();

        activeWindowItem.addItemListener(e -> updateCaptureMode(AppConfig.CaptureMode.ACTIVE_WINDOW));
        fullScreenItem.addItemListener(e -> updateCaptureMode(AppConfig.CaptureMode.FULL_SCREEN));

        targetMenu.add(activeWindowItem);
        targetMenu.add(fullScreenItem);

        MenuItem editKeywordsItem = new MenuItem("キーワード設定を変更");
        editKeywordsItem.addActionListener(e -> SwingUtilities.invokeLater(this::showKeywordDialog));

        MenuItem openFolderItem = new MenuItem("保存先フォルダを開く");
        openFolderItem.addActionListener(e -> openScreenshotsFolder());

        MenuItem openLogItem = new MenuItem("認識ログを開く");
        openLogItem.addActionListener(e -> openLogFile());

        MenuItem exitItem = new MenuItem("終了");
        exitItem.addActionListener(e -> shutdown());

        popup.add(captureActiveItem);
        popup.add(captureFullItem);
        popup.addSeparator();
        popup.add(targetMenu);
        popup.add(editKeywordsItem);
        popup.add(openFolderItem);
        popup.add(openLogItem);
        popup.addSeparator();
        popup.add(exitItem);

        return popup;
    }

    private void syncCaptureModeChecks() {
        AppConfig.CaptureMode mode = config.getCaptureMode();
        activeWindowItem.setState(mode == AppConfig.CaptureMode.ACTIVE_WINDOW);
        fullScreenItem.setState(mode == AppConfig.CaptureMode.FULL_SCREEN);
    }

    private void updateCaptureMode(AppConfig.CaptureMode mode) {
        try {
            config.setCaptureMode(mode);
        } catch (IOException ex) {
            showError("設定の保存に失敗しました: " + ex.getMessage());
        } finally {
            syncCaptureModeChecks();
        }
    }

    private void handleKeywordTriggered(String matchedKeyword) {
        captureAndNotify(config.getCaptureMode(), matchedKeyword);
    }

    private void captureFromMenu(AppConfig.CaptureMode mode, String sourceLabel) {
        Thread.ofPlatform().daemon(true).name("manual-capture").start(() -> {
            try {
                // Allow the tray popup menu to close before capturing
                Thread.sleep(200);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            captureAndNotify(mode, sourceLabel);
        });
    }

    private void captureAndNotify(AppConfig.CaptureMode mode, String sourceLabel) {
        try {
            Path savedFile = screenshotService.capture(mode);
            AppLogger.info("Screenshot saved (" + sourceLabel + "): " + savedFile);
            Toolkit.getDefaultToolkit().beep();
            if (trayIcon != null) {
                trayIcon.displayMessage(
                        "VoiceScreenshot",
                        "撮影しました（「" + sourceLabel + "」）: " + savedFile.getFileName(),
                        TrayIcon.MessageType.INFO
                );
            }
        } catch (Exception ex) {
            AppLogger.error("Screenshot capture failed: " + ex.getMessage());
            showError("スクリーンショットの撮影に失敗しました: " + ex.getMessage());
        }
    }

    private void handleRecognizedText(String recognizedText) {
        if (trayIcon == null || recognizedText == null || recognizedText.isBlank()) {
            return;
        }
        String preview = recognizedText.replaceAll("\\s+", " ").trim();
        if (preview.length() > 40) {
            preview = preview.substring(0, 40) + "...";
        }
        String tooltip = "VoiceScreenshot - 待機中\n最新認識: " + preview;
        SwingUtilities.invokeLater(() -> {
            if (trayIcon != null) {
                trayIcon.setToolTip(tooltip);
            }
        });
    }

    private void handleVoiceError(String message) {
        showError(message);
    }

    private void showKeywordDialog() {
        JDialog dialog = new JDialog();
        dialog.setTitle("キーワード設定を変更");
        dialog.setModal(true);
        dialog.setAlwaysOnTop(true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBorder(BorderFactory.createEmptyBorder(14, 16, 14, 16));

        JLabel label = new JLabel(
                "<html>トリガーにするキーワードをカンマ（,）区切りで入力してください。<br>"
                        + "<small>例: いま,今,スクショ,とって</small></html>"
        );
        JTextField inputField = new JTextField(config.getKeywordsRaw(), 28);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton saveBtn = new JButton("保存");
        JButton cancelBtn = new JButton("キャンセル");

        saveBtn.addActionListener(ev -> {
            String value = inputField.getText();
            if (value == null || value.isBlank()) {
                JOptionPane.showMessageDialog(dialog, "1つ以上のキーワードを入力してください。", "入力エラー", JOptionPane.WARNING_MESSAGE);
                return;
            }
            try {
                config.setKeywords(value);
                if (trayIcon != null) {
                    trayIcon.displayMessage(
                            "VoiceScreenshot",
                            "キーワードを更新しました: " + String.join(", ", config.getKeywords()),
                            TrayIcon.MessageType.INFO
                    );
                }
                dialog.dispose();
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(dialog, "設定の保存に失敗しました: " + ex.getMessage(), "エラー", JOptionPane.ERROR_MESSAGE);
            }
        });

        cancelBtn.addActionListener(ev -> dialog.dispose());

        buttonPanel.add(saveBtn);
        buttonPanel.add(cancelBtn);

        content.add(label, BorderLayout.NORTH);
        content.add(inputField, BorderLayout.CENTER);
        content.add(buttonPanel, BorderLayout.SOUTH);

        dialog.getRootPane().setDefaultButton(saveBtn);
        dialog.setContentPane(content);
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);
    }

    private void openScreenshotsFolder() {
        try {
            Path dir = AppPaths.getScreenshotsDirectory();
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(dir.toFile());
            } else {
                showError("フォルダを開けませんでした: " + dir);
            }
        } catch (IOException ex) {
            showError("保存先フォルダの作成または表示に失敗しました: " + ex.getMessage());
        }
    }

    private void openLogFile() {
        try {
            AppLogger.ensureFileExists();
            Path logFile = AppLogger.getLogFile();
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(logFile.toFile());
            } else {
                showError("ログファイルを開けませんでした: " + logFile);
            }
        } catch (IOException ex) {
            showError("ログファイルの表示に失敗しました: " + ex.getMessage());
        }
    }

    private void shutdown() {
        AppLogger.info("Application shutting down.");
        if (voiceService != null) {
            voiceService.stop();
        }
        if (trayIcon != null && SystemTray.isSupported()) {
            SystemTray.getSystemTray().remove(trayIcon);
        }
        System.exit(0);
    }

    private void showError(String message) {
        AppLogger.error(message);
        if (trayIcon != null) {
            trayIcon.displayMessage("VoiceScreenshot エラー", message, TrayIcon.MessageType.ERROR);
        }
    }

    private static BufferedImage createTrayIconImage() {
        int size = 32;
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // Background rounded badge
        g.setColor(new Color(30, 110, 220));
        g.fillRoundRect(1, 1, size - 2, size - 2, 8, 8);

        // Camera frame
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke(2.0f));
        g.drawRoundRect(5, 9, 22, 16, 4, 4);

        // Camera top bump
        g.fillRoundRect(11, 6, 10, 4, 2, 2);

        // Lens circle
        g.drawOval(12, 13, 8, 8);
        g.setColor(new Color(120, 220, 255));
        g.fillOval(14, 15, 4, 4);

        g.dispose();
        return img;
    }
}
