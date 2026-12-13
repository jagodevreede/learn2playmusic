package com.learn2playmusic.desktop;

import de.sciss.jump3r.lowlevel.LameEncoder;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.FilterOutputStream;
import java.io.IOException;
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
             OutputStream out = new AudacityCompatibleMp3Stream(Files.newOutputStream(mp3))) {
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

    /**
     * Clears the channel-mode-extension bits (bits 5-4) of the first MP3 frame
     * header, which jump3r emits as {@code 0b10} even though the channel mode
     * is mono (bits 7-6 = {@code 0b11}). Those bits are meaningless unless the
     * channel mode is joint stereo, so every decoder ignores them -- except
     * Audacity 2.4's MP3 importer, which rejects a first frame whose
     * mode-extension bits are set for a non-joint-stereo mode, rescans, finds
     * the next frame at a nonzero offset and then refuses the file outright
     * ("Audacity did not recognize the type of the file"). ffmpeg and mpg123
     * encoded files always carry {@code 0b00} here, as do all later jump3r
     * frames, so normalising the first header makes takes open everywhere
     * without touching any audio data.
     */
    private static final class AudacityCompatibleMp3Stream extends FilterOutputStream {
        private long written;
        private int firstByte = -1;
        private int secondByte = -1;

        AudacityCompatibleMp3Stream(OutputStream out) {
            super(out);
        }

        @Override
        public void write(int b) throws IOException {
            out.write(patch(b));
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            if (written >= 4) {
                out.write(b, off, len);
                written += len;
                return;
            }
            for (int i = off; i < off + len; i++) {
                out.write(patch(b[i] & 0xFF));
            }
        }

        private int patch(int b) {
            if (written == 0) firstByte = b;
            if (written == 1) secondByte = b;
            // Only touch byte 3 when the stream really starts with an MPEG
            // frame sync, so a future encoder change can't corrupt a header.
            if (written == 3 && firstByte == 0xFF && (secondByte & 0xE0) == 0xE0) {
                b &= 0xCF;  // clear mode-extension bits, keep channel mode etc.
            }
            written++;
            return b;
        }
    }

    private static long framesToSkip(AudioInputStream in, long trimLeadNs) {
        if (trimLeadNs <= 0) return 0;
        double frameRate = in.getFormat().getFrameRate();
        if (frameRate <= 0) return 0;
        return Math.round(trimLeadNs / 1_000_000_000.0 * frameRate);
    }
}
