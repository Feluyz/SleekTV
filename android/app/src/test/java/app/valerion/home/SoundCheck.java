package app.valerion.home;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.junit.Test;

/** Writes the native interface sounds as WAV files (build/native-cmp/sound-NAME.wav) to compare with the web's. */
public class SoundCheck {
    @Test public void write() throws Exception {
        for (String n : new String[] { "move", "select", "back", "edge", "open" }) {
            short[] s = NSound.render(n);
            org.junit.Assert.assertTrue(n + " is silent", s.length > 1000);
            ByteBuffer b = ByteBuffer.allocate(44 + s.length * 2).order(ByteOrder.LITTLE_ENDIAN);
            b.put("RIFF".getBytes()).putInt(36 + s.length * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1)
                .putShort((short) 1).putInt(44100).putInt(88200).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes()).putInt(s.length * 2);
            for (short v : s) b.putShort(v);
            Shots.OUT.mkdirs();
            try (FileOutputStream o = new FileOutputStream(new File(Shots.OUT, "sound-" + n + ".wav"))) { o.write(b.array()); }
        }
    }
}
