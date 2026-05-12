package com.rayman.memory;

import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import com.mojang.logging.LogUtils;

import java.util.*;

public class MemorySystem {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Default capacity when no tier is specified. */
    private static final int DEFAULT_MAX_EVENTS = 100;
    private static final long EVENT_AGE_THRESHOLD = 6000L; // FIX B7: was 24000 (~20 min) — 5 min is enough for relevance

    /**
     * Minimum gap (in internal ticks) between automatic persistence flushes.
     * Prevents O(N) disk writes per server tick when many agents are in danger.
     * DEATH events always flush immediately regardless of this cooldown.
     */
    private static final long AUTO_FLUSH_COOLDOWN = 200L; // ~10 s at 20 TPS

    private final int maxEvents;
    private final List<MemoryEvent> events = new ArrayList<>();
    private long currentTick = 0;
    private long lastAutoFlushTick = Long.MIN_VALUE;  // tracks rate-limited flushes

    // Persistence
    private UUID ownerEntityId;
    private PersistentMemoryManager storage;

    /** No-arg constructor — uses default capacity (100 events). */
    public MemorySystem() {
        this.maxEvents = DEFAULT_MAX_EVENTS;
    }

    /** Tier-aware constructor — sets capacity from {@link com.rayman.social.CognitiveTier}. */
    public MemorySystem(int maxEvents) {
        this.maxEvents = maxEvents > 0 ? maxEvents : DEFAULT_MAX_EVENTS;
    }

    // --- Persistence wiring ---

    public void attachStorage(PersistentMemoryManager manager, UUID entityId) {
        this.storage = manager;
        this.ownerEntityId = entityId;
        manager.register(entityId, this);
    }

    public void detachStorage() {
        if (storage != null && ownerEntityId != null) {
            storage.unregister(ownerEntityId);
        }
        storage = null;
        ownerEntityId = null;
    }

    public void loadFromPersistent(PersistentMemoryManager manager, UUID entityId) {
        List<MemoryEvent> loaded = manager.loadEntityMemory(entityId);
        if (!loaded.isEmpty()) {
            events.addAll(loaded);
            cullOldEvents();
            LOGGER.debug("Loaded {} memory events for entity {}", loaded.size(), entityId);
        }
    }

    public void flushToPersistent() {
        if (storage != null && ownerEntityId != null) {
            storage.saveEntityMemory(ownerEntityId, new ArrayList<>(events));
        }
    }

    // --- Core logging ---

    public void logEvent(MemoryEvent event) {
        if (event == null) return;
        events.add(event);
        cullOldEvents();

        // Auto-flush critical survival memories so they survive crashes.
        // DEATH always flushes immediately. DANGER/ATTACKED are rate-limited to
        // prevent O(N) disk writes per tick when many mobs are under threat.
        if (storage != null) {
            String t = event.type != null ? event.type : "";
            boolean isDeath = t.equals(MemoryEvent.Type.DEATH.name());
            boolean isDanger = t.equals(MemoryEvent.Type.DANGER.name())
                    || t.equals(MemoryEvent.Type.ATTACKED.name());
            if (isDeath) {
                flushToPersistent();
                lastAutoFlushTick = currentTick;
            } else if (isDanger && (currentTick - lastAutoFlushTick) >= AUTO_FLUSH_COOLDOWN) {
                flushToPersistent();
                lastAutoFlushTick = currentTick;
            }
        }
    }

    public void logEvent(String type, Vec3 position, float importance, String description) {
        logEvent(new MemoryEvent(type, position, importance, currentTick, description, null));
    }

    public void logEvent(String type, Vec3 position, float importance, String description, UUID involvedEntityId) {
        logEvent(new MemoryEvent(type, position, importance, currentTick, description, involvedEntityId));
    }

    /**
     * Emotion-weighted variant: importance is scaled by current emotional arousal.
     * High fear/stress burns the event deeper into memory.
     *
     * @param emotionalWeight 0 = neutral, 1 = peak arousal (doubles importance)
     */
    public void logEventEmotional(String type, Vec3 position, float baseImportance,
                                  String description, UUID involvedEntityId, float emotionalWeight) {
        float importance = Math.max(0f, Math.min(1f, baseImportance * (1f + emotionalWeight)));
        logEvent(new MemoryEvent(type, position, importance, currentTick, description, involvedEntityId));
    }

    // --- Queries ---

    public void incrementTick() {
        currentTick++;
    }

    public List<MemoryEvent> getEvents() {
        return Collections.unmodifiableList(events);
    }

    public List<MemoryEvent> getEventsNear(Vec3 pos, float radius) {
        List<MemoryEvent> result = new ArrayList<>();
        double radiusSq = radius * radius;
        for (MemoryEvent event : events) {
            if (event.position != null && event.position.distanceToSqr(pos) <= radiusSq) {
                result.add(event);
            }
        }
        return result;
    }

    public boolean wasDangerHere(Vec3 pos, float radius) {
        for (MemoryEvent event : events) {
            if (!MemoryEvent.Type.DANGER.name().equals(event.type)) continue;
            if (event.position != null && event.position.distanceToSqr(pos) <= radius * radius) return true;
        }
        return false;
    }

    public List<MemoryEvent> getRecentEvents(int count) {
        if (count <= 0) return Collections.emptyList();
        int start = Math.max(0, events.size() - count);
        return new ArrayList<>(events.subList(start, events.size()));
    }

    public void decayImportance() {
        Iterator<MemoryEvent> it = events.iterator();
        while (it.hasNext()) {
            MemoryEvent event = it.next();
            long age = currentTick - event.timestamp;
            if (age > EVENT_AGE_THRESHOLD) {
                it.remove();
                continue;
            }
            event.importance = Math.max(0.0f, event.importance - 0.0005f);  // FIX B7: was 0.0001f — 5× faster fade
        }
    }

    public float computeDangerScore(Vec3 pos) {
        float score = 0.0f;
        for (MemoryEvent event : events) {
            if (!MemoryEvent.Type.DANGER.name().equals(event.type)) continue;
            if (event.position == null) continue;
            float dist = (float) event.position.distanceTo(pos);
            float recency = Math.max(0.0f, 1.0f - ((currentTick - event.timestamp) / (float) EVENT_AGE_THRESHOLD));
            score += event.importance * recency / Math.max(1.0f, dist);
        }
        return score;
    }

    public int getEventCount() {
        return events.size();
    }

    private void cullOldEvents() {
        if (events.size() > maxEvents) {
            events.subList(0, events.size() - maxEvents).clear();
        }
        long cutoff = currentTick - EVENT_AGE_THRESHOLD;
        events.removeIf(e -> e.timestamp < cutoff);
    }

    // --- Entity Continuity (Phase 8) ─────────────────────────────────────

    /** Known entities by UUID — survives across encounters. */
    private final Map<UUID, EntityRecord> knownEntities = new HashMap<>();

    /**
     * Remember or update a known entity's record.
     *
     * @param threatLevel -1 = trusted ally, 0 = neutral, 1 = enemy
     */
    public void rememberEntity(UUID id, String typeName, float threatLevel, Vec3 pos) {
        EntityRecord rec = knownEntities.computeIfAbsent(id, k -> new EntityRecord(id, typeName));
        rec.threatLevel  = threatLevel;
        rec.lastPosition = pos;
        rec.lastSeenTick = currentTick;
        rec.familiarity  = Math.min(1f, rec.familiarity + 0.015f);
    }

    public EntityRecord getKnownEntity(UUID id) {
        return knownEntities.get(id);
    }

    public boolean isKnownThreat(UUID id) {
        EntityRecord rec = knownEntities.get(id);
        return rec != null && rec.threatLevel > 0.30f && rec.familiarity > 0.05f;
    }

    public boolean isKnownAlly(UUID id) {
        EntityRecord rec = knownEntities.get(id);
        return rec != null && rec.threatLevel < -0.20f;
    }

    /** Decay familiarity of unseen entities so old records fade. */
    public void decayEntityRecords() {
        knownEntities.values().removeIf(r -> {
            r.familiarity -= 0.0003f;
            return r.familiarity <= 0f;
        });
    }

    // --- Semantic Memory (Phase 3/9) ─────────────────────────────────────

    /**
     * Compute a food score for a position based on past FOOD_FOUND events.
     * Similar to computeDangerScore but for food.
     */
    public float computeFoodScore(Vec3 pos) {
        float score = 0f;
        for (MemoryEvent event : events) {
            if (!MemoryEvent.Type.FOOD_FOUND.name().equals(event.type)) continue;
            if (event.position == null) continue;
            float dist    = (float) event.position.distanceTo(pos);
            float recency = Math.max(0f, 1f - ((currentTick - event.timestamp) / (float) EVENT_AGE_THRESHOLD));
            score += event.importance * recency / Math.max(1f, dist);
        }
        // FIX D4: raw score can exceed 1.0 when many events stack → unbalances softmax.
        // Scale and clamp so the max contribution to ActionField is bounded.
        return Math.min(1f, score * 0.3f);
    }

    /**
     * Derive a simple semantic belief: "how dangerous is being in a cave/dark area?"
     * Returns 0–1 based on proportion of DANGER events that occurred in low-light conditions.
     * The caller stores the light level at danger time via description prefix "cave:".
     */
    public float semanticCaveDanger() {
        int total = 0, caveDanger = 0;
        for (MemoryEvent e : events) {
            if (!MemoryEvent.Type.DANGER.name().equals(e.type)) continue;
            total++;
            if (e.description != null && e.description.startsWith("cave:")) caveDanger++;
        }
        return total == 0 ? 0f : Math.min(1f, (float) caveDanger / total);
    }

    // --- MemoryEvent ---

    public static class MemoryEvent {
        public String type;
        public Vec3 position;
        public float importance;
        public long timestamp;
        public String description;
        public UUID involvedEntityId; // "з ким" — entity involved in this event

        public MemoryEvent(String type, Vec3 position, float importance, long timestamp,
                           String description, UUID involvedEntityId) {
            this.type = type;
            this.position = position;
            this.importance = importance;
            this.timestamp = timestamp;
            this.description = description;
            this.involvedEntityId = involvedEntityId;
        }

        public enum Type {
            DANGER,
            DEATH,
            FOOD_FOUND,
            ATTACKED,
            ITEM_LOST,
            DECISION,
            EXPLORATION
        }
    }

    // --- EntityRecord (Phase 8: Entity Continuity) ───────────────────────

    public static class EntityRecord {
        public final UUID   entityId;
        public final String typeName;
        public float        threatLevel;   // -1 (trusted) → 0 (neutral) → 1 (enemy)
        public float        familiarity;   // 0 (stranger) → 1 (well known)
        public long         lastSeenTick;
        public Vec3         lastPosition;

        EntityRecord(UUID entityId, String typeName) {
            this.entityId  = entityId;
            this.typeName  = typeName;
            this.familiarity = 0f;
        }
    }
}
