package com.rayman.memory;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.TypeAdapter;
import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import com.mojang.logging.LogUtils;
import com.rayman.language.SpeciesLexicon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PersistentMemoryManager {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final LevelResource COGNITIVE_DATA = new LevelResource("cognitive_data");

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .registerTypeAdapter(Vec3.class, new TypeAdapter<Vec3>() {
                @Override
                public void write(JsonWriter out, Vec3 v) throws IOException {
                    if (v == null) { out.nullValue(); return; }
                    out.beginObject();
                    out.name("x").value(v.x);
                    out.name("y").value(v.y);
                    out.name("z").value(v.z);
                    out.endObject();
                }
                @Override
                public Vec3 read(JsonReader in) throws IOException {
                    if (in.peek() == com.google.gson.stream.JsonToken.NULL) { in.nextNull(); return Vec3.ZERO; }
                    double x = 0, y = 0, z = 0;
                    in.beginObject();
                    while (in.hasNext()) {
                        switch (in.nextName()) {
                            case "x" -> x = in.nextDouble();
                            case "y" -> y = in.nextDouble();
                            case "z" -> z = in.nextDouble();
                            default -> in.skipValue();
                        }
                    }
                    in.endObject();
                    return new Vec3(x, y, z);
                }
            })
            .registerTypeAdapter(UUID.class, new TypeAdapter<UUID>() {
                @Override
                public void write(JsonWriter out, UUID v) throws IOException {
                    out.value(v != null ? v.toString() : null);
                }
                @Override
                public UUID read(JsonReader in) throws IOException {
                    if (in.peek() == com.google.gson.stream.JsonToken.NULL) { in.nextNull(); return null; }
                    String s = in.nextString();
                    try { return s != null ? UUID.fromString(s) : null; } catch (IllegalArgumentException e) { return null; }
                }
            })
            .create();

    // --- Singleton ---
    // C-4: volatile + synchronized to prevent double-creation on parallel threads
    private static volatile PersistentMemoryManager INSTANCE;

    public static synchronized PersistentMemoryManager getOrCreate(MinecraftServer server) {
        if (INSTANCE == null) {
            INSTANCE = new PersistentMemoryManager(server);
        }
        return INSTANCE;
    }

    public static PersistentMemoryManager getInstance() {
        return INSTANCE;
    }

    public static synchronized void reset() {
        INSTANCE = null;
    }

    // --- Instance ---
    private final Path memoryFolder;
    private final Map<UUID, MemorySystem> registeredSystems = new ConcurrentHashMap<>();

    public PersistentMemoryManager(MinecraftServer server) {
        this.memoryFolder = server.getWorldPath(COGNITIVE_DATA);
        try {
            Files.createDirectories(memoryFolder.resolve("entity"));
            Files.createDirectories(memoryFolder.resolve("species"));
            Files.createDirectories(memoryFolder.resolve("world"));
            Files.createDirectories(memoryFolder.resolve("language"));
        } catch (IOException e) {
            LOGGER.error("Failed to create memory directories", e);
        }
    }

    // --- MemorySystem registration for bulk flush ---

    public void register(UUID id, MemorySystem ms) {
        registeredSystems.put(id, ms);
    }

    public void unregister(UUID id) {
        registeredSystems.remove(id);
    }

    /** Save all registered MemorySystem instances to disk. */
    public void flushAll() {
        registeredSystems.forEach((uuid, ms) ->
                saveEntityMemory(uuid, new ArrayList<>(ms.getEvents())));
        LOGGER.info("PersistentMemoryManager: flushed {} entity memories", registeredSystems.size());
    }

    // --- Entity memory ---

    public void saveEntityMemory(UUID entityId, List<MemorySystem.MemoryEvent> events) {
        Path file = memoryFolder.resolve("entity").resolve(entityId + ".json");
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(events, new TypeToken<List<MemorySystem.MemoryEvent>>() {}.getType(), writer);
        } catch (IOException e) {
            LOGGER.error("Failed to save entity memory for {}", entityId, e);
        }
    }

    public List<MemorySystem.MemoryEvent> loadEntityMemory(UUID entityId) {
        Path file = memoryFolder.resolve("entity").resolve(entityId + ".json");
        if (!Files.exists(file)) return new ArrayList<>();
        try (Reader reader = Files.newBufferedReader(file)) {
            List<MemorySystem.MemoryEvent> list = GSON.fromJson(reader,
                    new TypeToken<List<MemorySystem.MemoryEvent>>() {}.getType());
            return list != null ? list : new ArrayList<>();
        } catch (IOException e) {
            LOGGER.error("Failed to load entity memory for {}", entityId, e);
            return new ArrayList<>();
        }
    }

    // --- Species memory ---

    public void saveSpeciesMemory(String speciesType, SpeciesKnowledge knowledge) {
        Path file = memoryFolder.resolve("species").resolve(sanitize(speciesType) + ".json");
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(knowledge, writer);
        } catch (IOException e) {
            LOGGER.error("Failed to save species memory for {}", speciesType, e);
        }
    }

    public SpeciesKnowledge loadSpeciesMemory(String speciesType) {
        Path file = memoryFolder.resolve("species").resolve(sanitize(speciesType) + ".json");
        if (!Files.exists(file)) return new SpeciesKnowledge(speciesType);
        try (Reader reader = Files.newBufferedReader(file)) {
            SpeciesKnowledge sk = GSON.fromJson(reader, SpeciesKnowledge.class);
            return sk != null ? sk : new SpeciesKnowledge(speciesType);
        } catch (IOException e) {
            LOGGER.error("Failed to load species memory for {}", speciesType, e);
            return new SpeciesKnowledge(speciesType);
        }
    }

    // --- Species lexicon (emergent language) ---

    /**
     * Persist a species lexicon to {@code cognitive_data/language/<speciesKey>.json}.
     * Called on mob death when inheritable words exist.
     */
    public void saveSpeciesLexicon(String speciesKey, SpeciesLexicon lexicon) {
        if (lexicon == null) return;
        Path file = memoryFolder.resolve("language").resolve(sanitize(speciesKey) + ".json");
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(lexicon.toSerialForm(),
                    new TypeToken<java.util.List<SpeciesLexicon.SerialEntry>>() {}.getType(), writer);
        } catch (IOException e) {
            LOGGER.error("Failed to save species lexicon for {}", speciesKey, e);
        }
    }

    /**
     * Load a species lexicon from disk, or return an empty one if not found.
     */
    public SpeciesLexicon loadSpeciesLexicon(String speciesKey) {
        Path file = memoryFolder.resolve("language").resolve(sanitize(speciesKey) + ".json");
        if (!Files.exists(file)) return new SpeciesLexicon();
        try (Reader reader = Files.newBufferedReader(file)) {
            java.util.List<SpeciesLexicon.SerialEntry> serial = GSON.fromJson(reader,
                    new TypeToken<java.util.List<SpeciesLexicon.SerialEntry>>() {}.getType());
            return SpeciesLexicon.fromSerialForm(serial);
        } catch (IOException e) {
            LOGGER.error("Failed to load species lexicon for {}", speciesKey, e);
            return new SpeciesLexicon();
        }
    }

    // --- World zones ---

    public void saveWorldZone(String zoneType, BlockPos pos, float importance) {
        List<ZoneEntry> entries = loadZones(zoneType);
        // Merge: if already close to an existing entry, update it
        boolean merged = false;
        for (ZoneEntry e : entries) {
            if (Math.abs(e.x - pos.getX()) < 8 && Math.abs(e.z - pos.getZ()) < 8) {
                e.importance = Math.min(1.0f, e.importance * 0.8f + importance * 0.2f);
                merged = true;
                break;
            }
        }
        if (!merged) entries.add(new ZoneEntry(pos.getX(), pos.getY(), pos.getZ(), importance));
        // Cap
        if (entries.size() > 200) entries.subList(0, entries.size() - 200).clear();

        Path file = memoryFolder.resolve("world").resolve(sanitize(zoneType) + ".json");
        try (Writer writer = Files.newBufferedWriter(file)) {
            GSON.toJson(entries, writer);
        } catch (IOException e) {
            LOGGER.error("Failed to save world zone {}", zoneType, e);
        }
    }

    public List<ZoneEntry> loadZones(String zoneType) {
        Path file = memoryFolder.resolve("world").resolve(sanitize(zoneType) + ".json");
        if (!Files.exists(file)) return new ArrayList<>();
        try (Reader reader = Files.newBufferedReader(file)) {
            List<ZoneEntry> list = GSON.fromJson(reader, new TypeToken<List<ZoneEntry>>() {}.getType());
            return list != null ? list : new ArrayList<>();
        } catch (IOException e) {
            LOGGER.error("Failed to load world zone {}", zoneType, e);
            return new ArrayList<>();
        }
    }

    // H-11: encode ':' as '__' before replacing other chars, so minecraft:zombie and
    // minecraft_zombie produce distinct filenames (minecraft__zombie vs minecraft_zombie).
    private static String sanitize(String name) {
        return name.replace(":", "__").replaceAll("[^a-zA-Z0-9_\\-]", "_");
    }

    // --- Inner types ---

    public static class SpeciesKnowledge {
        public String speciesType;
        public List<MemorySystem.MemoryEvent> speciesMemory = new ArrayList<>();
        public Map<String, Float> inheritedFears = new HashMap<>();
        public Map<String, Float> inheritedPreferences = new HashMap<>();
        public long generations = 0;

        public SpeciesKnowledge(String speciesType) {
            this.speciesType = speciesType;
        }

        /**
         * Blends high-importance episodic memories into species knowledge with mutation.
         * Called on entity death so survival knowledge propagates to offspring.
         */
        public void inheritFrom(MemorySystem memorySystem, long worldTime) {
            generations++;
            Random rng = new Random();
            for (MemorySystem.MemoryEvent event : memorySystem.getEvents()) {
                if (event.importance < 0.35f) continue;

                // Memory mutation: importance degrades 20–40% during transmission
                float mutated = event.importance * (0.6f + rng.nextFloat() * 0.3f);

                String key = event.description != null && event.description.length() > 40
                        ? event.description.substring(0, 40)
                        : event.description;

                String type = event.type != null ? event.type : "";
                if (type.equals(MemorySystem.MemoryEvent.Type.DANGER.name())
                        || type.equals(MemorySystem.MemoryEvent.Type.ATTACKED.name())
                        || type.equals(MemorySystem.MemoryEvent.Type.DEATH.name())) {
                    inheritedFears.merge(key, mutated * 0.5f, (a, b) -> Math.min(1.0f, a + b));
                } else if (type.equals(MemorySystem.MemoryEvent.Type.FOOD_FOUND.name())) {
                    inheritedPreferences.merge(key, mutated * 0.5f, (a, b) -> Math.min(1.0f, a + b));
                }

                // Carry episodic record into species memory with lower importance
                speciesMemory.add(new MemorySystem.MemoryEvent(
                        event.type,
                        event.position,
                        mutated * 0.6f,
                        worldTime,
                        "[gen" + generations + "] " + event.description,
                        null
                ));
            }
            // Keep species memory bounded
            if (speciesMemory.size() > 60) speciesMemory.subList(0, speciesMemory.size() - 60).clear();
            // Decay old fear/preference entries
            inheritedFears.replaceAll((k, v) -> v * 0.95f);
            inheritedPreferences.replaceAll((k, v) -> v * 0.95f);
            inheritedFears.entrySet().removeIf(e -> e.getValue() < 0.02f);
            inheritedPreferences.entrySet().removeIf(e -> e.getValue() < 0.02f);
        }
    }

    public static class ZoneEntry {
        public int x, y, z;
        public float importance;

        public ZoneEntry(int x, int y, int z, float importance) {
            this.x = x; this.y = y; this.z = z; this.importance = importance;
        }
    }
}
