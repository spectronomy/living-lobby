package dev.spectronomy.livinglobby.client;

import dev.spectronomy.livinglobby.client.mp3.Sound;
import net.minecraft.client.sounds.AudioStream;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/**
 * an mp3 as the sound engine reads a stream: 16-bit pcm in the size it asks for, decoded as it goes (client/mp3, a
 * copy of JavaMP3). an id3 tag in front is skipped (a cover's bytes would pass for frames). a file that ends inside a
 * frame, or in a tag or junk that doesn't decode, ends the track there, quietly
 */
final class Mp3Stream implements AudioStream {
    private final Sound sound;
    private final AudioFormat format;
    private byte[] chunk = new byte[0];
    private boolean ended;

    Mp3Stream(InputStream in) throws IOException {
        InputStream buffered = new BufferedInputStream(in, 1 << 16); // the decoder reads a byte at a time
        try {
            skipTag(buffered);
            sound = new Sound(buffered);
        } catch (RuntimeException e) {
            throw new IOException("not an mp3: " + e, e);
        }
        format = sound.getAudioFormat();
    }

    private static void skipTag(InputStream in) throws IOException {
        in.mark(10);
        byte[] h = in.readNBytes(10);
        if (h.length < 10 || h[0] != 'I' || h[1] != 'D' || h[2] != '3') {
            in.reset();
            return;
        }
        long size = (h[6] & 0x7f) << 21 | (h[7] & 0x7f) << 14 | (h[8] & 0x7f) << 7 | h[9] & 0x7f; // 7 bits a byte
        if ((h[5] & 0x10) != 0) size += 10; // a footer too
        in.skipNBytes(size);
    }

    @Override
    public AudioFormat getFormat() { return format; }

    @Override
    public ByteBuffer read(int size) throws IOException {
        if (chunk.length < size) chunk = new byte[size];
        int n = 0;
        try {
            while (n < size && !ended) {
                int r = sound.read(chunk, n, Math.min(4608, size - n)); // a frame at a time: an error loses only the frame it's in
                if (r < 0) ended = true;
                else n += r;
            }
        } catch (IOException | RuntimeException e) { // an id3v1 or ape tag at the end, a file cut short: what came before still plays
            ended = true;
        }
        n -= n % format.getFrameSize(); // whole samples only
        ByteBuffer out = BufferUtils.createByteBuffer(n);
        out.put(chunk, 0, n).flip();
        return out;
    }

    @Override
    public void close() throws IOException { sound.close(); }
}
