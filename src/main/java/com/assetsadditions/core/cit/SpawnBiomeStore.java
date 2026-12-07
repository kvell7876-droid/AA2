package com.assetsadditions.core.cit;

import com.assetsadditions.core.PackFx;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Remembers, on this client only, the biome each mob was first seen in, so a mob keeps its biome-dependent texture after it walks elsewhere, after rejoining the world
 * and after being unloaded. Stored by the mob's UUID in {@code config/assets_additions_biomes.json}. Only mobs that some biome rule applies to are stored,
 * and the oldest entries are dropped past the configured limit so the file can't grow forever
 */
final class SpawnBiomeStore {
	private static final long SAVE_INTERVAL_MS = 30_000L;

	private static final Map<UUID, String> BIOMES = new LinkedHashMap<>(256, 0.75f, true) {
		@Override
		protected boolean removeEldestEntry(Map.Entry<UUID, String> eldest) {
			return size() > com.assetsadditions.core.PackFxConfig.num(com.assetsadditions.core.PackFxConfig.BIOME_LIMIT);
		}
	};
	private static final Object FILE_LOCK = new Object();
	private static boolean loaded;
	private static boolean dirty;
	private static long lastSave = System.currentTimeMillis();

	private SpawnBiomeStore() {}

	private static Path file() {
		return FMLPaths.CONFIGDIR.get().resolve("assets_additions_biomes.json");
	}

	@Nullable
	static synchronized String get(UUID id) {
		load();

		return BIOMES.get(id);
	}

	static synchronized void put(UUID id, String biome) {
		load();

		BIOMES.put(id, biome);
		dirty = true;

		if (System.currentTimeMillis() - lastSave > SAVE_INTERVAL_MS)
			save();
	}

	static synchronized void clear() {
		load();

		BIOMES.clear();
		save();
	}

	private static void load() {
		if (loaded)
			return;

		loaded = true;

		Runtime.getRuntime().addShutdownHook(new Thread(SpawnBiomeStore::saveOnExit, "assets_additions-biome-save"));

		final Path file = file();

		if (!Files.isRegularFile(file))
			return;

		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			final JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();

			for (Map.Entry<String, com.google.gson.JsonElement> entry : json.entrySet()) {
				try {
					BIOMES.put(UUID.fromString(entry.getKey()), entry.getValue().getAsString());
				}
				catch (RuntimeException ignored) {}
			}
		}
		catch (IOException | RuntimeException ex) {
			PackFx.LOGGER.warn("Unable to read {}", file, ex);
		}
	}

	private static void save() {
		dirty = false;
		lastSave = System.currentTimeMillis();

		final JsonObject json = new JsonObject();

		BIOMES.forEach((id, biome) -> json.addProperty(id.toString(), biome));

		// The snapshot is taken here, the disk write happens on a background thread so rendering never waits for it
		final Thread writer = new Thread(() -> write(json), "assets_additions-biome-write");

		writer.setDaemon(true);
		writer.start();
	}

	private static synchronized void saveOnExit() {
		if (!dirty)
			return;

		dirty = false;

		final JsonObject json = new JsonObject();

		BIOMES.forEach((id, biome) -> json.addProperty(id.toString(), biome));
		write(json);
	}

	private static void write(JsonObject json) {
		synchronized (FILE_LOCK) {
			try (Writer writer = Files.newBufferedWriter(file(), StandardCharsets.UTF_8)) {
				new Gson().toJson(json, writer);
			}
			catch (IOException | RuntimeException ex) {
				PackFx.LOGGER.warn("Unable to write {}", file(), ex);
			}
		}
	}
}
