package com.voicescreenshot;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;
import com.sun.jna.platform.win32.WinDef.RECT;
import com.sun.jna.win32.StdCallLibrary;

import javax.imageio.ImageIO;
import java.awt.AWTException;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

public final class ScreenshotService {

    private static final DateTimeFormatter FILE_NAME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final int DWMWA_EXTENDED_FRAME_BOUNDS = 9;

    private interface Dwmapi extends StdCallLibrary {
        Dwmapi INSTANCE = Native.load("dwmapi", Dwmapi.class);

        int DwmGetWindowAttribute(HWND hwnd, int dwAttribute, RECT pvAttribute, int cbAttribute);
    }

    private final Robot robot;

    public ScreenshotService() throws AWTException {
        this.robot = new Robot();
    }

    public Path capture(AppConfig.CaptureMode mode) throws IOException {
        Rectangle captureRect = switch (mode) {
            case ACTIVE_WINDOW -> resolveActiveWindowBounds().orElseGet(this::resolveFullScreenBounds);
            case FULL_SCREEN -> resolveFullScreenBounds();
        };

        BufferedImage image = robot.createScreenCapture(captureRect);
        Path outputDir = AppPaths.getScreenshotsDirectory();
        String baseName = LocalDateTime.now().format(FILE_NAME_FORMAT);
        Path outputFile = resolveUniqueFile(outputDir, baseName);

        ImageIO.write(image, "png", outputFile.toFile());
        return outputFile;
    }

    private java.util.Optional<Rectangle> resolveActiveWindowBounds() {
        HWND hwnd = User32.INSTANCE.GetForegroundWindow();
        if (hwnd == null || Pointer.nativeValue(hwnd.getPointer()) == 0) {
            return java.util.Optional.empty();
        }

        RECT rect = new RECT();
        int hr = Dwmapi.INSTANCE.DwmGetWindowAttribute(hwnd, DWMWA_EXTENDED_FRAME_BOUNDS, rect, rect.size());
        if (hr != 0) {
            boolean ok = User32.INSTANCE.GetWindowRect(hwnd, rect);
            if (!ok) {
                return java.util.Optional.empty();
            }
        }

        int physWidth = rect.right - rect.left;
        int physHeight = rect.bottom - rect.top;
        if (physWidth <= 0 || physHeight <= 0) {
            return java.util.Optional.empty();
        }

        double[] scale = getScaleForPoint(rect.left + physWidth / 2, rect.top + physHeight / 2);
        int x = (int) Math.round(rect.left / scale[0]);
        int y = (int) Math.round(rect.top / scale[1]);
        int w = Math.max(1, (int) Math.round(physWidth / scale[0]));
        int h = Math.max(1, (int) Math.round(physHeight / scale[1]));

        return java.util.Optional.of(new Rectangle(x, y, w, h));
    }

    private Rectangle resolveFullScreenBounds() {
        Rectangle union = new Rectangle();
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        for (GraphicsDevice gd : ge.getScreenDevices()) {
            GraphicsConfiguration gc = gd.getDefaultConfiguration();
            union = union.union(gc.getBounds());
        }
        return union;
    }

    private double[] getScaleForPoint(int physicalCenterX, int physicalCenterY) {
        GraphicsEnvironment ge = GraphicsEnvironment.getLocalGraphicsEnvironment();
        for (GraphicsDevice gd : ge.getScreenDevices()) {
            GraphicsConfiguration gc = gd.getDefaultConfiguration();
            AffineTransform tx = gc.getDefaultTransform();
            double sx = tx.getScaleX();
            double sy = tx.getScaleY();
            Rectangle logicalBounds = gc.getBounds();
            Rectangle physBounds = new Rectangle(
                    (int) Math.round(logicalBounds.x * sx),
                    (int) Math.round(logicalBounds.y * sy),
                    (int) Math.round(logicalBounds.width * sx),
                    (int) Math.round(logicalBounds.height * sy)
            );
            if (physBounds.contains(physicalCenterX, physicalCenterY)) {
                return new double[]{sx, sy};
            }
        }
        AffineTransform defaultTx = ge.getDefaultScreenDevice().getDefaultConfiguration().getDefaultTransform();
        return new double[]{defaultTx.getScaleX(), defaultTx.getScaleY()};
    }

    private Path resolveUniqueFile(Path dir, String baseName) {
        Path candidate = dir.resolve(baseName + ".png");
        int counter = 1;
        while (java.nio.file.Files.exists(candidate)) {
            candidate = dir.resolve(baseName + "_" + counter + ".png");
            counter++;
        }
        return candidate;
    }
}
