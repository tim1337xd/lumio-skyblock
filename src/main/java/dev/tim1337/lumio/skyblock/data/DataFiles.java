package dev.tim1337.lumio.skyblock.data;

import dev.tim1337.lumio.api.experimental.util.Logs;
import dev.tim1337.lumio.api.experimental.util.ModFiles;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reading and writing the data files (what the player made or the mod learned, apart from the settings), so that a save never loses what could not be
 * read:
 * <ul>
 *   <li>a file whose content is broken is copied beside itself ({@code storage.unreadable.bak}, the next one {@code storage.unreadable-2.bak}) before
 *   anything is written over it;</li>
 *   <li>a file that is there but cannot be opened (locked by another program, no permission) may be whole: it is tried a few times, and then left
 *   alone, never written over, until a read of it succeeds.</li>
 * </ul>
 */
public final class DataFiles {
	private static final int READ_TRIES = 3;
	private static final long RETRY_MILLIS = 50L;
	private static final int MOST_REASON_CHARS = 160;
	/** The files that are there but could not be read or copied: not written over. */
	private static final Set<Path> HELD = ConcurrentHashMap.newKeySet();

	/** Makes a file's text into what it holds; throws when it is not what the file should hold. */
	public interface Parser<T> {
		T parse(String text);
	}

	private DataFiles() {
	}

	/** Larger than any data file of the add-on ever is (the largest, a profile's storage, is a few megabytes): such a file is not read into memory. */
	public static final long MOST_FILE_BYTES = 64L * 1024 * 1024;

	/** Reads a file of at most {@link #MOST_FILE_BYTES}, see {@link #read(Path, long, Parser)}. */
	public static <T> T read(Path file, Parser<T> parser) {
		return read(file, MOST_FILE_BYTES, parser);
	}

	/**
	 * Reads a file, on the thread that also writes it.
	 *
	 * @param mostBytes a larger file counts as broken
	 * @return what the file holds, or null without one, with a broken one (then kept beside itself) or with one that cannot be opened now
	 */
	public static <T> T read(Path file, long mostBytes, Parser<T> parser) {
		byte[] bytes;
		try {
			if (Files.notExists(file)) {
				HELD.remove(file);
				return null;
			}
			if (Files.size(file) > mostBytes) {
				moveAside(file, mostBytes);
				return null;
			}
			bytes = bytesOf(file);
		} catch (NoSuchFileException e) {
			HELD.remove(file);
			return null;
		} catch (IOException | RuntimeException e) {
			HELD.add(file);
			Logs.warn("Could not open {}; it is left as it is, and changes are not saved to it for now", file.getFileName(), e);
			return null;
		}
		HELD.remove(file);
		try {
			return parser.parse(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString());
		} catch (IOException | RuntimeException e) {
			setAside(file, e.toString());
			return null;
		}
	}

	private static byte[] bytesOf(Path file) throws IOException {
		for (int attempt = 1; ; attempt++) {
			try {
				return Files.readAllBytes(file);
			} catch (NoSuchFileException e) {
				throw e;
			} catch (IOException e) {
				if (attempt >= READ_TRIES) {
					throw e;
				}
				try {
					Thread.sleep(RETRY_MILLIS);
				} catch (InterruptedException interrupted) {
					Thread.currentThread().interrupt();
					throw e;
				}
			}
		}
	}

	/** Copies a file whose content is broken beside itself; an earlier copy of other content stays. Without a copy the file is not written over. */
	public static synchronized void setAside(Path file, String why) {
		try {
			Path copy = sibling(file, ".unreadable.bak");
			for (int number = 2; Files.exists(copy) && Files.mismatch(file, copy) != -1; number++) {
				copy = sibling(file, ".unreadable-" + number + ".bak");
			}
			if (!Files.exists(copy)) {
				Files.copy(file, copy);
			}
			HELD.remove(file);
			Logs.warn("Could not read {}, kept it as {}: {}", file.getFileName(), copy.getFileName(), shortened(why));
		} catch (NoSuchFileException e) {
			HELD.remove(file);
		} catch (IOException | RuntimeException e) {
			HELD.add(file);
			Logs.warn("Could not read {} ({}) nor keep a copy of it; changes are not saved to it for now", file.getFileName(), shortened(why), e);
		}
	}

	/**
	 * Moves a file larger than it may be beside itself, unread and uncopied (a copy of a huge file could fill the disk), under the name a broken file's
	 * copy gets ({@code storage.unreadable.bak}, then {@code storage.unreadable-2.bak}, as the main mod does); left alone, and not written over, when it
	 * cannot be moved.
	 */
	private static synchronized void moveAside(Path file, long mostBytes) {
		try {
			Path aside = sibling(file, ".unreadable.bak");
			for (int number = 2; Files.exists(aside); number++) {
				aside = sibling(file, ".unreadable-" + number + ".bak");
			}
			Files.move(file, aside);
			HELD.remove(file);
			Logs.warn("{} is larger than {} bytes and was not read; it is kept as {}", file.getFileName(), mostBytes, aside.getFileName());
		} catch (IOException | RuntimeException e) {
			HELD.add(file);
			Logs.warn("{} is larger than {} bytes and was not read; changes are not saved to it for now", file.getFileName(), mostBytes, e);
		}
	}

	/** @return the first line of a reason, cut: a parser's message can hold the whole file */
	static String shortened(String why) {
		String line = why.lines().findFirst().orElse("");
		return line.length() > MOST_REASON_CHARS ? line.substring(0, MOST_REASON_CHARS) + "…" : line;
	}

	/** @return whether a file is there that could not be opened or copied, so it must not be written over or removed */
	public static boolean held(Path file) {
		if (HELD.contains(file) && Files.notExists(file)) {
			HELD.remove(file);
		}
		return HELD.contains(file);
	}

	/**
	 * Writes a file through a temporary one that then takes its place.
	 *
	 * @return false when the file is {@link #held} and was left as it is
	 */
	public static boolean write(Path file, String text) throws IOException {
		if (held(file)) {
			return false;
		}
		ModFiles.writeAtomically(file, text);
		return true;
	}

	/** @return storage.json → storage.unreadable.bak (with ".unreadable.bak") beside it, named as the settings files' copies are */
	private static Path sibling(Path file, String suffix) {
		String name = file.getFileName().toString();
		int dot = name.lastIndexOf('.');
		return file.resolveSibling((dot > 0 ? name.substring(0, dot) : name) + suffix);
	}
}
