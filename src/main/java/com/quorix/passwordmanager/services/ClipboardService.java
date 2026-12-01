package com.quorix.passwordmanager.services;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.util.Duration;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Copies credentials to the system clipboard and automatically clears sensitive secrets after timeout.
 */
public class ClipboardService {

    private final AtomicLong generation = new AtomicLong(0);
    private PauseTransition activeTimer;
    private String lastCopiedSecret;

    public void copyText(String text, boolean isSecret, int clearDelaySeconds) {
        if (text == null) {
            return;
        }
        final long opGen = generation.incrementAndGet();
        Runnable task = () -> {
            if (generation.get() != opGen) {
                return;
            }
            Clipboard clipboard = Clipboard.getSystemClipboard();
            ClipboardContent content = new ClipboardContent();
            content.putString(text);
            clipboard.setContent(content);

            if (activeTimer != null) {
                activeTimer.stop();
                activeTimer = null;
            }

            if (isSecret && clearDelaySeconds > 0) {
                lastCopiedSecret = text;
                activeTimer = new PauseTransition(Duration.seconds(clearDelaySeconds));
                activeTimer.setOnFinished(e -> clearIfMatching());
                activeTimer.play();
            } else {
                lastCopiedSecret = null;
            }
        };

        runOnFxThread(task);
    }

    public void clearIfMatching() {
        runOnFxThread(this::clearIfMatchingOnFxThread);
    }

    public void clearImmediately() {
        generation.incrementAndGet();
        runOnFxThread(() -> {
            if (activeTimer != null) {
                activeTimer.stop();
                activeTimer = null;
            }
            clearIfMatchingOnFxThread();
        });
    }

    private void clearIfMatchingOnFxThread() {
        if (lastCopiedSecret == null) {
            activeTimer = null;
            return;
        }
        Clipboard clipboard = Clipboard.getSystemClipboard();
        if (clipboard.hasString() && lastCopiedSecret.equals(clipboard.getString())) {
            clipboard.clear();
        }
        lastCopiedSecret = null;
        activeTimer = null;
    }

    private static void runOnFxThread(Runnable task) {
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            Platform.runLater(task);
        }
    }
}
