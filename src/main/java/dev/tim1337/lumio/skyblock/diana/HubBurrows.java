package dev.tim1337.lumio.skyblock.diana;

import dev.tim1337.lumio.api.experimental.util.HttpLimits;
import dev.tim1337.lumio.api.experimental.util.Logs;
import dev.tim1337.lumio.api.experimental.util.ModFiles;
import dev.tim1337.lumio.api.experimental.util.Threads;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Where the Hub's burrows can lie, also in terrain the client has not loaded (2026-11-28): our own list, collected by flying around the Hub with
 * a recorder of our own and shipped with the add-on. The world wins wherever it is loaded: a chunk that loads is read again, and what
 * differs updates a local copy in the config folder, which is used from then on. The file: gzip of a mark, the network and date, the chunks read
 * (a missing block in a read chunk means none), then the blocks in rows of the same x, each with its step in z as a short number and its height as
 * a byte; the recorder writes the same. Without a list nothing is known and the guess stays as before.
 */
final class HubBurrows {
	static final int MAGIC = 0x4C484231;
	/** Limits of a file, far above the Hub's (about 800 chunks and a few hundred thousand blocks): a broken or strange file stops the reading early. */
	static final int MOST_FILE_BYTES = 8 * 1024 * 1024;
	static final long MOST_UNPACKED_BYTES = 32L * 1024 * 1024;
	static final int MOST_CHUNKS = 4096;
	static final long MOST_BLOCKS = 4_000_000L;
	private static final int CHUNK_COLUMNS = 16;
	private static final int ORIGIN = 1024;
	private static final String SHIPPED = "/assets/lumio-skyblock/skyblock/diana/hub_burrows.bin";
	private static final String LOCAL = "hub_burrows_local.bin";
	private static final ExecutorService WRITER = Threads.daemonExecutor("Lumio Hub burrows");

	/** A block's place, for the chunk read again: which blocks of it can hold a burrow. */
	interface Reader {
		boolean burrowable(int x, int y, int z);
	}

	private final Map<Long, Set<Long>> byChunk = new HashMap<>();
	private String network = "";
	private String date = "";
	private boolean dirty;

	/** Reads the list in the background and hands it to the game's thread. */
	static void loadLater(java.util.function.Consumer<HubBurrows> done) {
		WRITER.execute(() -> {
			HubBurrows hub = load();
			net.minecraft.client.Minecraft.getInstance().execute(() -> done.accept(hub));
		});
	}

	/** @return the list the add-on ships, the local copy where it is newer, or an empty one */
	static HubBurrows load() {
		HubBurrows shipped = new HubBurrows();
		try (InputStream in = HubBurrows.class.getResourceAsStream(SHIPPED)) {
			if (in != null) {
				shipped = read(in.readAllBytes());
			}
		} catch (IOException e) {
			Logs.warn("The Hub's burrow list could not be read", e);
		}
		Path local = ModFiles.file(LOCAL);
		if (Files.exists(local)) {
			try {
				if (Files.size(local) > MOST_FILE_BYTES) {
					throw new IOException("larger than a Hub burrows file is");
				}
				HubBurrows copy = read(Files.readAllBytes(local));
				// the local copy grew out of a shipped list; a newer shipped list starts it again
				if (copy.date.compareTo(shipped.date) >= 0) {
					return copy;
				}
			} catch (IOException e) {
				Logs.warn("The local copy of the Hub's burrow list could not be read", e);
			}
		}
		return shipped;
	}

	/** @return whether the list knows a column's chunk */
	boolean covers(int x, int z) {
		return byChunk.containsKey(chunkKey(x >> 4, z >> 4));
	}

	/** @return whether the list holds a burrow block there */
	boolean has(int x, int y, int z) {
		Set<Long> blocks = byChunk.get(chunkKey(x >> 4, z >> 4));
		return blocks != null && blocks.contains(blockKey(x, y, z));
	}

	/** @return whether the list holds anything */
	boolean known() {
		return !byChunk.isEmpty();
	}

	/**
	 * A chunk the client loaded: read again; where it differs from the list, the list takes the world's blocks.
	 *
	 * @return whether it differed
	 */
	boolean update(int chunkX, int chunkZ, int lowest, int highest, Reader world) {
		Set<Long> now = new HashSet<>();
		for (int x = chunkX << 4; x < (chunkX << 4) + 16; x++) {
			for (int z = chunkZ << 4; z < (chunkZ << 4) + 16; z++) {
				for (int y = lowest; y <= highest; y++) {
					if (world.burrowable(x, y, z)) {
						now.add(blockKey(x, y, z));
					}
				}
			}
		}
		Set<Long> before = byChunk.put(chunkKey(chunkX, chunkZ), now);
		boolean differs = !now.equals(before);
		dirty |= differs;
		return differs;
	}

	/** Writes the local copy in the background, when anything changed since the last write. */
	void saveIfChanged() {
		if (!dirty) {
			return;
		}
		dirty = false;
		byte[] bytes = write();
		WRITER.execute(() -> {
			try {
				Path file = ModFiles.file(LOCAL);
				Path temporary = Files.createTempFile(file.getParent(), LOCAL + ".", ".tmp");
				Files.write(temporary, bytes);
				try {
					Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
				} catch (AtomicMoveNotSupportedException e) {
					Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
				}
			} catch (IOException e) {
				Logs.warn("The local copy of the Hub's burrow list could not be written", e);
			}
		});
	}

	static long chunkKey(int chunkX, int chunkZ) {
		return (long) (chunkX + ORIGIN) << 16 | (chunkZ + ORIGIN);
	}

	static int chunkX(long chunkKey) {
		return (int) (chunkKey >>> 16) - ORIGIN;
	}

	static int chunkZ(long chunkKey) {
		return (int) (chunkKey & 0xFFFF) - ORIGIN;
	}

	static long blockKey(int x, int y, int z) {
		return (long) (x + ORIGIN) << 32 | (long) (z + ORIGIN) << 16 | y & 0xFFFF;
	}

	private static int x(long key) {
		return (int) (key >>> 32) - ORIGIN;
	}

	private static int z(long key) {
		return (int) (key >>> 16 & 0xFFFF) - ORIGIN;
	}

	private static int y(long key) {
		return (int) (key & 0xFFFF);
	}

	static HubBurrows read(byte[] file) throws IOException {
		if (file.length > MOST_FILE_BYTES) {
			throw new IOException("larger than a Hub burrows file is");
		}
		HubBurrows hub = new HubBurrows();
		long blocks = 0;
		try (DataInputStream in = new DataInputStream(HttpLimits.limited(new GZIPInputStream(new ByteArrayInputStream(file)), MOST_UNPACKED_BYTES))) {
			if (in.readInt() != MAGIC) {
				throw new IOException("not a Hub burrows file");
			}
			hub.network = in.readUTF();
			hub.date = in.readUTF();
			int chunks = in.readInt();
			if (chunks > MOST_CHUNKS) {
				throw new IOException("more chunks than the Hub has");
			}
			for (int i = 0; i < chunks; i++) {
				hub.byChunk.put(chunkKey(in.readShort(), in.readShort()), new HashSet<>());
			}
			int rows = in.readInt();
			for (int r = 0; r < rows; r++) {
				int x = in.readShort();
				int count = readNumber(in);
				blocks += Math.max(0, count);
				if (r >= MOST_CHUNKS * CHUNK_COLUMNS || blocks > MOST_BLOCKS) {
					throw new IOException("more blocks than the Hub has");
				}
				int z = -ORIGIN;
				for (int i = 0; i < count; i++) {
					z += readNumber(in);
					int y = in.readUnsignedByte();
					hub.byChunk.computeIfAbsent(chunkKey(x >> 4, z >> 4), chunk -> new HashSet<>()).add(blockKey(x, y, z));
				}
			}
		}
		return hub;
	}

	byte[] write() {
		TreeSet<Long> blocks = new TreeSet<>();
		for (Set<Long> chunk : byChunk.values()) {
			blocks.addAll(chunk);
		}
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
			out.writeInt(MAGIC);
			out.writeUTF(network);
			out.writeUTF(date);
			out.writeInt(byChunk.size());
			for (long chunk : byChunk.keySet()) {
				out.writeShort(chunkX(chunk));
				out.writeShort(chunkZ(chunk));
			}
			List<List<Long>> rows = new ArrayList<>();
			int rowX = Integer.MIN_VALUE;
			for (long block : blocks) {
				if (x(block) != rowX) {
					rowX = x(block);
					rows.add(new ArrayList<>());
				}
				rows.getLast().add(block);
			}
			out.writeInt(rows.size());
			for (List<Long> row : rows) {
				out.writeShort(x(row.getFirst()));
				writeNumber(out, row.size());
				int before = -ORIGIN;
				for (long block : row) {
					writeNumber(out, z(block) - before);
					before = z(block);
					out.writeByte(y(block));
				}
			}
		} catch (IOException e) {
			throw new IllegalStateException("Writing to memory failed", e);
		}
		return bytes.toByteArray();
	}

	private static void writeNumber(DataOutputStream out, int value) throws IOException {
		int left = value;
		while ((left & ~0x7F) != 0) {
			out.writeByte(left & 0x7F | 0x80);
			left >>>= 7;
		}
		out.writeByte(left);
	}

	private static int readNumber(DataInputStream in) throws IOException {
		int value = 0;
		for (int shift = 0; shift < 32; shift += 7) {
			int part = in.readUnsignedByte();
			value |= (part & 0x7F) << shift;
			if ((part & 0x80) == 0) {
				return value;
			}
		}
		throw new IOException("number too long");
	}
}
