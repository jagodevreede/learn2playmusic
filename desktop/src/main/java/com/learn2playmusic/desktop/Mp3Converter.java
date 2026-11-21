package com.learn2playmusic.desktop;

import de.sciss.jump3r.lowlevel.LameEncoder;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Encodes the WAV staged by a recording take into a mono MP3. Uses the pure-Java
 * LAME port from jump3r, so no external ffmpeg binary is required at runtime.
 */
public final class Mp3Converter {

    /** Same format the mic dispatcher produces: 44.1 kHz, 16-bit, mono. */
    public static final AudioFormat PCM_FORMAT = new AudioFormat(44100.0f, 16, 1, true, false);
    private static final int BITRATE_KBPS = 128;

    private Mp3Converter() { }

    public static void encode(Path wav, Path mp3) throws Exception {
        encode(wav, mp3, 0);
    }

    /**
     * @param trimLeadNs nanoseconds of leading audio to drop (removes silence
     *                   before a first-note trigger); clamped to zero
     */
    public static void encode(Path wav, Path mp3, long trimLeadNs) throws Exception {
        LameEncoder encoder = new LameEncoder(PCM_FORMAT, BITRATE_KBPS,
                LameEncoder.CHANNEL_MODE_MONO, LameEncoder.QUALITY_HIGH, false);
        try (AudioInputStream in = AudioSystem.getAudioInputStream(wav.toFile());
             OutputStream out = Files.newOutputStream(mp3)) {
            byte[] pcmBuffer = new byte[encoder.getPCMBufferSize()];
            byte[] mp3Buffer = new byte[encoder.getMP3BufferSize()];

            long bytesToSkip = framesToSkip(in, trimLeadNs) * in.getFormat().getFrameSize();
            while (bytesToSkip > 0) {
                int skipped = in.read(pcmBuffer, 0, (int) Math.min(bytesToSkip, pcmBuffer.length));
                if (skipped < 0) break;
                bytesToSkip -= skipped;
            }

            int read;
            while ((read = in.read(pcmBuffer)) > 0) {
                int written = encoder.encodeBuffer(pcmBuffer, 0, read, mp3Buffer);
                if (written > 0) out.write(mp3Buffer, 0, written);
            }
            int flushed = encoder.encodeFinish(mp3Buffer);
            if (flushed > 0) out.write(mp3Buffer, 0, flushed);
        } finally {
            encoder.close();
        }
    }

    private static long framesToSkip(AudioInputStream in, long trimLeadNs) {
        if (trimLeadNs <= 0) return 0;
        double frameRate = in.getFormat().getFrameRate();
        if (frameRate <= 0) return 0;
        return Math.round(trimLeadNs / 1_000_000_000.0 * frameRate);
    }
}
