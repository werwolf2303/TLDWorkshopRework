package de.werwolf2303.tldwr.http;

import javax.swing.*;
import java.awt.*;
import java.io.InterruptedIOException;

/**
 * Waits for a rate limit to pass while telling the user why nothing happens
 */
class SwingWaiter implements RateLimitInterceptor.Waiter {
    @Override
    public void await(long millis) throws InterruptedIOException {
        if (GraphicsEnvironment.isHeadless()) {
            sleep(millis);
        } else if (SwingUtilities.isEventDispatchThread()) {
            awaitOnEventThread(millis);
        } else {
            JDialog[] dialog = new JDialog[1];
            SwingUtilities.invokeLater(() -> {
                dialog[0] = createDialog(millis, false);
                dialog[0].setVisible(true);
            });
            try {
                sleep(millis);
            } finally {
                SwingUtilities.invokeLater(() -> dialog[0].dispose());
            }
        }
    }

    // Sleeping here would freeze the UI. A modal dialog keeps processing events while this method waits
    private void awaitOnEventThread(long millis) throws InterruptedIOException {
        JDialog dialog = createDialog(millis, true);
        boolean[] elapsed = {false};
        Timer timer = new Timer((int) millis, e -> {
            elapsed[0] = true;
            dialog.dispose();
        });
        timer.setRepeats(false);
        timer.start();
        dialog.setVisible(true);
        timer.stop();

        if (!elapsed[0]) throw new InterruptedIOException("Waiting for the rate limit was cancelled");
    }

    private JDialog createDialog(long millis, boolean modal) {
        JDialog dialog = new JDialog((Frame) null, "Please wait", modal);
        JLabel label = new JLabel("Too many requests. Retrying in " + (millis + 999) / 1000 + " seconds...");
        label.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));
        dialog.add(label);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        return dialog;
    }

    private void sleep(long millis) throws InterruptedIOException {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted while waiting for the rate limit");
        }
    }
}
