package com.voicescreenshot;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.vosk.LibVosk;
import org.vosk.LogLevel;
import org.vosk.Model;
import org.vosk.Recognizer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

public final class VoiceTriggerService {

    private static final float SAMPLE_RATE = 16000.0f;
    private static final int BUFFER_SIZE = 4096;

    private final AppConfig config;
    private final Path modelPath;
    private final Consumer<String> onKeywordTriggered;
    private final Consumer<String> onRecognizedText;
    private final Consumer<String> onError;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private Thread workerThread;
    private volatile TargetDataLine microphone;

    public VoiceTriggerService(
            AppConfig config,
            Path modelPath,
            Consumer<String> onKeywordTriggered,
            Consumer<String> onRecognizedText,
            Consumer<String> onError
    ) {
        this.config = config;
        this.modelPath = modelPath;
        this.onKeywordTriggered = onKeywordTriggered;
        this.onRecognizedText = onRecognizedText;
        this.onError = onError;
    }

    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        workerThread = Thread.ofPlatform()
                .name("voice-trigger-listener")
                .daemon(true)
                .start(this::listenLoop);
    }

    public void stop() {
        running.set(false);
        TargetDataLine line = this.microphone;
        if (line != null) {
            line.stop();
            line.close();
        }
        if (workerThread != null) {
            workerThread.interrupt();
        }
    }

    private void listenLoop() {
        LibVosk.setLogLevel(LogLevel.WARNINGS);

        AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
        DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);

        if (!AudioSystem.isLineSupported(info)) {
            String msg = "マイク入力（16kHz / 16bit / モノラル）が利用できません。";
            AppLogger.error(msg);
            onError.accept(msg);
            running.set(false);
            return;
        }

        try (Model model = new Model(modelPath.toString());
             Recognizer recognizer = new Recognizer(model, SAMPLE_RATE);
             TargetDataLine line = (TargetDataLine) AudioSystem.getLine(info)) {

            this.microphone = line;
            line.open(format, BUFFER_SIZE * 2);
            line.start();
            AppLogger.info("Voice listener started. model=" + modelPath + ", line=" + line.getLineInfo());

            byte[] buffer = new byte[BUFFER_SIZE];
            long lastTriggerTimeMs = 0L;
            String lastLoggedRecognized = "";

            while (running.get()) {
                int bytesRead = line.read(buffer, 0, buffer.length);
                if (bytesRead <= 0) {
                    continue;
                }

                boolean isFinal = recognizer.acceptWaveForm(buffer, bytesRead);
                String json = isFinal ? recognizer.getResult() : recognizer.getPartialResult();
                String field = isFinal ? "text" : "partial";
                String recognized = extractText(json, field);
                if (recognized.isEmpty()) {
                    continue;
                }

                if (isFinal || !recognized.equals(lastLoggedRecognized)) {
                    lastLoggedRecognized = recognized;
                    AppLogger.info("[" + field + "] " + recognized);
                    if (onRecognizedText != null) {
                        onRecognizedText.accept(recognized);
                    }
                }

                long now = System.currentTimeMillis();
                if (now - lastTriggerTimeMs < config.getCooldownMillis()) {
                    continue;
                }

                String matched = findMatchedKeyword(recognized, config.getKeywords());
                if (matched != null) {
                    lastTriggerTimeMs = now;
                    lastLoggedRecognized = "";
                    AppLogger.info("Keyword matched: \"" + matched + "\" in \"" + recognized + "\"");
                    recognizer.reset();
                    onKeywordTriggered.accept(matched);
                }
            }
        } catch (LineUnavailableException e) {
            if (running.get()) {
                String msg = "マイクのオープンに失敗しました: " + e.getMessage();
                AppLogger.error(msg);
                onError.accept(msg);
            }
        } catch (IOException e) {
            if (running.get()) {
                String msg = "音声認識モデルの読み込みに失敗しました: " + e.getMessage();
                AppLogger.error(msg);
                onError.accept(msg);
            }
        } catch (Exception e) {
            if (running.get()) {
                String msg = "音声認識中にエラーが発生しました: " + e.getMessage();
                AppLogger.error(msg);
                onError.accept(msg);
            }
        } finally {
            running.set(false);
            this.microphone = null;
        }
    }

    private static String extractText(String json, String field) {
        if (json == null || json.isBlank()) {
            return "";
        }
        try {
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            if (obj.has(field) && !obj.get(field).isJsonNull()) {
                return obj.get(field).getAsString();
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    private static String findMatchedKeyword(String recognizedText, List<String> keywords) {
        if (keywords == null || keywords.isEmpty()) {
            return null;
        }
        String normalized = recognizedText.replaceAll("\\s+", "");
        if (normalized.isEmpty()) {
            return null;
        }
        for (String kw : keywords) {
            String normalizedKw = kw.replaceAll("\\s+", "");
            if (!normalizedKw.isEmpty() && normalized.contains(normalizedKw)) {
                return kw;
            }
        }
        return null;
    }
}
