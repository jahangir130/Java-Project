package com.morsestudio.playback;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.awt.Toolkit;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Plays signals away from Swing's event thread and reuses one audio line per message. */
public final class MorsePlayer implements AutoCloseable {
    public interface Listener {
        void onLight(boolean enabled);
        void onStatus(String message);
    }

    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "morse-playback");
        thread.setDaemon(true);
        return thread;
    });
    private Future<?> current;

    public synchronized void play(String signal, PlaybackSettings settings, Listener listener) {
        stop();
        current = worker.submit(() -> playNow(signal, settings, listener));
    }

    public synchronized void stop() {
        if (current != null) {
            current.cancel(true);
            current = null;
        }
    }

    private void playNow(String signal, PlaybackSettings settings, Listener listener) {
        listener.onStatus("Playing signal…");
        SourceDataLine line = null;
        boolean complete = false;
        try {
            if (settings.soundEnabled()) {
                try {
                    line = openAudioLine();
                } catch (Exception unavailable) {
                    listener.onStatus("Using the system beep for playback");
                }
            }
            int unit = settings.dotDurationMillis();
            for (int i = 0; i < signal.length(); i++) {
                if (Thread.currentThread().isInterrupted()) return;
                char currentSymbol = signal.charAt(i);
                if (currentSymbol == '.' || currentSymbol == '-') {
                    int duration = currentSymbol == '.' ? unit : unit * 3;
                    listener.onLight(settings.lightEnabled());
                    if (settings.soundEnabled()) playTone(line, duration);
                    else Thread.sleep(duration);
                    listener.onLight(false);
                    Thread.sleep(unit);
                } else if (currentSymbol == '/') {
                    Thread.sleep(unit * 6L);
                } else if (currentSymbol == ' ' && nextNonSpace(signal, i) != '/') {
                    if (previousNonSpace(signal, i) != '/') Thread.sleep(unit * 2L);
                }
            }
            complete = true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception unavailable) {
            listener.onStatus("Sound device unavailable; signal playback stopped");
        } finally {
            if (line != null) line.close();
            listener.onLight(false);
            if (complete) listener.onStatus("Playback complete");
            else if (!Thread.currentThread().isInterrupted()) listener.onStatus("Playback stopped");
        }
    }

    private SourceDataLine openAudioLine() throws Exception {
        AudioFormat format = new AudioFormat(8000f, 8, 1, true, false);
        SourceDataLine line = AudioSystem.getSourceDataLine(format);
        line.open(format, 2048);
        line.start();
        return line;
    }

    private void playTone(SourceDataLine line, int durationMillis) throws InterruptedException {
        if (line == null) {
            Toolkit.getDefaultToolkit().beep();
            Thread.sleep(durationMillis);
            return;
        }
        float sampleRate = 8000f;
        byte[] samples = new byte[Math.max(1, (int) (sampleRate * durationMillis / 1000))];
        for (int i = 0; i < samples.length; i++) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            samples[i] = (byte) (Math.sin(2 * Math.PI * 660 * i / sampleRate) * 72);
        }
        line.write(samples, 0, samples.length);
        line.drain();
    }

    private char nextNonSpace(String signal, int index) {
        for (int i = index + 1; i < signal.length(); i++) {
            if (!Character.isWhitespace(signal.charAt(i))) return signal.charAt(i);
        }
        return '\0';
    }

    private char previousNonSpace(String signal, int index) {
        for (int i = index - 1; i >= 0; i--) {
            if (!Character.isWhitespace(signal.charAt(i))) return signal.charAt(i);
        }
        return '\0';
    }

    @Override public void close() {
        stop();
        worker.shutdownNow();
    }
}
