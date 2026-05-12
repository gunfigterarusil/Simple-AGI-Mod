package com.rayman.perception;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Models limited attention capacity for the bot.
 * Only a small number of high-urgency focuses can be tracked at once.
 */
public class AttentionFocus {

    public static final int MAX_SLOTS = 4;

    public enum FocusType {
        THREAT, FOOD, MOVEMENT, OBJECT, SOUND
    }

    public static class FocusEntry {
        public final FocusType type;
        public final Vec3 pos;
        public final float urgency;
        public final Object target;
        public final long tick;

        public FocusEntry(FocusType type, Vec3 pos, float urgency, Object target, long tick) {
            this.type = type;
            this.pos = pos;
            this.urgency = urgency;
            this.target = target;
            this.tick = tick;
        }
    }

    private final List<FocusEntry> slots;

    public AttentionFocus() {
        this.slots = new ArrayList<>();
    }

    /**
     * Adds a focus to the attention system. If slots are full, the least urgent
     * focus may be displaced.
     *
     * @param type    the kind of focus (threat, food, etc.)
     * @param pos     world position of the focus
     * @param urgency urgency score (higher = more important)
     * @param target  the actual object (entity, block, etc.)
     */
    public void addFocus(FocusType type, Vec3 pos, float urgency, Object target) {
        long currentTick = System.currentTimeMillis(); // placeholder; actual tick should be passed in
        FocusEntry entry = new FocusEntry(type, pos, urgency, target, currentTick);
        if (slots.size() < MAX_SLOTS) {
            slots.add(entry);
        } else {
            // Replace the least urgent focus
            int minIdx = -1;
            float minUrgency = Float.MAX_VALUE;
            for (int i = 0; i < slots.size(); i++) {
                if (slots.get(i).urgency < minUrgency) {
                    minUrgency = slots.get(i).urgency;
                    minIdx = i;
                }
            }
            if (minIdx >= 0 && urgency > minUrgency) {
                slots.set(minIdx, entry);
            }
        }
        // Sort by urgency descending (most urgent first)
        slots.sort((a, b) -> Float.compare(b.urgency, a.urgency));
    }

    /**
     * Returns the top N most urgent focuses.
     *
     * @param count number of focuses to return
     * @return list of focuses sorted by urgency
     */
    public List<FocusEntry> getTop(int count) {
        int limit = Math.min(count, slots.size());
        return new ArrayList<>(slots.subList(0, limit));
    }

    /**
     * Checks if there is still capacity for new focuses.
     *
     * @return true if slots are not yet full
     */
    public boolean hasCapacity() {
        return slots.size() < MAX_SLOTS;
    }

    public List<FocusEntry> getAll() {
        return new ArrayList<>(slots);
    }

    public void clear() {
        slots.clear();
    }
}
