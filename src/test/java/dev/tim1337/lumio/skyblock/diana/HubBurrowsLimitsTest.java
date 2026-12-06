package dev.tim1337.lumio.skyblock.diana;

import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.GZIPOutputStream;

/** A Hub burrows file that says it holds more than the Hub has, or is far larger than a real one, is refused instead of filling the memory. */
class HubBurrowsLimitsTest {
	private interface Body {
		void write(DataOutputStream out) throws IOException;
	}

	private static byte[] file(Body body) throws IOException {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
			out.writeInt(HubBurrows.MAGIC);
			out.writeUTF("net");
			out.writeUTF("2026-12-05");
			body.write(out);
		}
		return bytes.toByteArray();
	}

	@Test
	void tooManyChunksAreRefused() throws IOException {
		byte[] file = file(out -> {
			out.writeInt(HubBurrows.MOST_CHUNKS + 1);
			for (int i = 0; i <= HubBurrows.MOST_CHUNKS; i++) {
				out.writeShort(i % 100);
				out.writeShort(i / 100);
			}
			out.writeInt(0);
		});
		assertThrows(IOException.class, () -> HubBurrows.read(file));
	}

	@Test
	void tooManyBlocksAreRefused() throws IOException {
		byte[] file = file(out -> {
			out.writeInt(0);
			out.writeInt(1);
			out.writeShort(0);
			// a row that says it holds more blocks than the limit, in the file's short number form
			long count = HubBurrows.MOST_BLOCKS + 1;
			while (count >= 0x80) {
				out.writeByte((int) (count & 0x7F) | 0x80);
				count >>>= 7;
			}
			out.writeByte((int) count);
			// and the blocks themselves: each a step of 0 and a height
			byte[] blocks = new byte[(int) (2 * (HubBurrows.MOST_BLOCKS + 1))];
			out.write(blocks);
		});
		assertThrows(IOException.class, () -> HubBurrows.read(file));
	}

	@Test
	void aFileLargerThanAnyRealOneIsRefused() {
		assertThrows(IOException.class, () -> HubBurrows.read(new byte[HubBurrows.MOST_FILE_BYTES + 1]));
	}
}
