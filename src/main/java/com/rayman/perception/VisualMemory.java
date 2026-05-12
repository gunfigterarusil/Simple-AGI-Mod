package com.rayman.perception;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Stores a buffer of recently seen entities and blocks that are no longer in view.
 * Memories decay over time based on tick count.
 */
public class VisualMemory {

    public static class MemoryEntry {
        public final String type;
        public Vec3 pos;
        public final float importance;
        public long lastSeenTick;
        public final Object reference;

        public MemoryEntry(String type, Vec3 pos, float importance, long lastSeenTick, Object reference) {
            this.type = type;
            this.pos = pos;
            this.importance = importance;
            this.lastSeenTick = lastSeenTick;
            this.reference = reference;
        }
    }

    // How many ticks before a memory fully decays (for importance = 1.0)
    private static final long TICKS_TO_DECAY = 1200; // ~60 seconds at 20 tps
    private static final float DECAY_PER_TICK = 1.0f / TICKS_TO_DECAY;

    private final List<MemoryEntry> memories = new ArrayList<>();

    /**
     * Record or refresh a memory of an entity or block.
     *
     * @param entity    the entity seen (or null for blocks)
     * @param importance initial importance (0.0 - 1.0)
     * @param tick      current server tick
     */
    public void remember(Entity entity, float importance, long tick) {
        if (entity == null || entity.isRemoved()) return;
        Vec3 pos = entity.position();
        String type = entity.getType().getDescriptionId();
        // Check if already remembered
        for (MemoryEntry m : memories) {
            if (m.reference == entity) {
                m.pos = pos;
                m.lastSeenTick = tick;
                return;
            }
        }
        memories.add(new MemoryEntry(type, pos, importance, tick, entity));
    }

    /**
     * Record or refresh a memory of a block position.
     *
     * @param type      block type description
     * @param pos       block position
     * @param importance initial importance (0.0 - 1.0)
     * @param tick      current server tick
     * @param reference the block object or identifier
     */
    public void rememberBlock(String type, Vec3 pos, float importance, long tick, Object reference) {
        for (MemoryEntry m : memories) {
            if (m.reference == reference) {
                m.pos = pos;
                m.lastSeenTick = tick;
                return;
            }
        }
        memories.add(new MemoryEntry(type, pos, importance, tick, reference));
    }

    /**
     * Returns remembered entries within a radius of the given position.
     */
    public List<MemoryEntry> recallNearby(Vec3 pos, double radius) {
        List<MemoryEntry> nearby = new ArrayList<>();
        double radiusSq = radius * radius;
        for (MemoryEntry m : memories) {
            if (m.pos.distanceToSqr(pos) <= radiusSq) {
                nearby.add(m);
            }
        }
        return nearby;
    }

    /**
     * Decay all memories. Removes memories whose importance has dropped to zero.
     *
     * @param currentTick the current tick count
     */
    public void decay(long currentTick) {
        Iterator<MemoryEntry> it = memories.iterator();
        while (it.hasNext()) {
            MemoryEntry m = it.next();
            long ticksElapsed = currentTick - m.lastSeenTick;
            float decay = ticksElapsed * DECAY_PER_TICK;
            if (m.importance - decay <= 0) {
                it.remove();
            }
        }
    }

    public List<MemoryEntry> getAll() {
        return new ArrayList<>(memories);
    }

    public void clear() {
        memories.clear();
    }
}
