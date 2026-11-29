package com.quorix.passwordmanager.services;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.util.Duration;

/**
 * Copies credentials to the system clipboard and automatically clears sensitive secrets after timeout.
 */
public class ClipboardService {

    private PauseTransition activeTimer;
    private String lastCopiedSecret;

    public void copyText(String text, boolean isSecret, int clearDelaySeconds) {
        if (text == null) {
            return;
        }
        Runnable task = () -> {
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

        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            Platform.runLater(task);
        }
    }

    public void clearIfMatching() {
        if (lastCopiedSecret == null) {
            return;
        }
        Runnable task = () -> {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            if (clipboard.hasString() && lastCopiedSecret.equals(clipboard.getString())) {
                clipboard.clear();
            }
            lastCopiedSecret = null;
        };
        if (Platform.isFxApplicationThread()) {
            task.run();
        } else {
            Platform.runLater(task);
        }
    }

    public void clearImmediately() {
        if (activeTimer != null) {
            activeTimer.stop();
            activeTimer = null;
        }
        clearIfMatching();
    }
}
