package dev.tim1337.lumio.skyblock.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * The item repository archive is read with limits: a file in it that unpacks to far more than any real one is left out (the others are read), an
 * archive that unpacks to more than the whole repository ever could stops the load without filling the memory, and an item with a strange line
 * is read without it instead of failing the list.
 */
class ItemRepoLimitsTest {
	@TempDir
	Path folder;

	private static void item(ZipOutputStream zip, String id, String lore) throws IOException {
		zip.putNextEntry(new ZipEntry("repo/items/" + id + ".json"));
		zip.write(("{\"internalname\":\"" + id + "\",\"displayname\":\"" + id + "\",\"itemid\":\"minecraft:stone\",\"lore\":" + lore + "}")
			.getBytes(StandardCharsets.UTF_8));
		zip.closeEntry();
	}

	/** An entry of JSON whose one text is {@code bytes} long, written in pieces (it packs to almost nothing). */
	private static void hugeItem(ZipOutputStream zip, String id, long bytes) throws IOException {
		zip.putNextEntry(new ZipEntry("repo/items/" + id + ".json"));
		zip.write(("{\"internalname\":\"" + id + "\",\"lore\":[\"").getBytes(StandardCharsets.UTF_8));
		byte[] run = new byte[1 << 20];
		java.util.Arrays.fill(run, (byte) 'a');
		for (long written = 0; written < bytes; written += run.length) {
			zip.write(run);
		}
		zip.write("\"]}".getBytes(StandardCharsets.UTF_8));
		zip.closeEntry();
	}

	@Test
	void anOversizedFileIsLeftOutAndTheRestIsRead() throws Exception {
		Path file = folder.resolve("item-repo.zip");
		try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
			item(zip, "FIRST", "[\"§7a line\"]");
			hugeItem(zip, "HUGE", ItemRepo.MOST_ENTRY_BYTES + 1);
			item(zip, "ODD", "[{\"no\":\"text\"},\"§7kept\"]");
			item(zip, "LAST", "[]");
		}
		ItemRepo.read(file);
		assertNotNull(ItemRepo.get("FIRST"));
		assertNull(ItemRepo.get("HUGE"));
		assertEquals(1, ItemRepo.get("ODD").lore.size(), "the line that is no text is left out, the item stays");
		assertNotNull(ItemRepo.get("LAST"));
	}

	@Test
	void anArchiveThatUnpacksToTooMuchStopsTheLoad() throws IOException {
		Path file = folder.resolve("item-repo.zip");
		long each = ItemRepo.MOST_ENTRY_BYTES / 2;
		try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(file))) {
			for (int i = 0; i <= ItemRepo.MOST_UNPACKED_BYTES / each; i++) {
				hugeItem(zip, "PART_" + i, each);
			}
		}
		assertThrows(IOException.class, () -> ItemRepo.read(file));
	}
}
