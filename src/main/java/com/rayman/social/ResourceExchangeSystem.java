package com.rayman.social;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Manages item-based resource exchange between AGI-controlled mobs.
 *
 * Flow:
 *   1. Offerer executes OFFER_ITEM — calls {@link #offer} which drops a real
 *      ItemEntity in the world and registers an OfferRecord.
 *   2. Any receiver within radius whose UUID matches (or offer is open) can
 *      call {@link #findAcceptableOffer} and execute ACCEPT_ITEM.
 *   3. When the receiver picks up the item, {@link #confirmPickup} removes the record.
 *   4. Records expire after {@link #OFFER_EXPIRY_TICKS} ticks so unclaimed items
 *      become freely collectible.
 *
 * The OfferRecord is checked before normal item collection in AttachedMobController
 * so that the offering mob does not immediately recollect its own dropped item.
 *
 * Eligibility checks (trust, hunger, tier) are the caller's responsibility.
 * This class only manages offer lifecycle.
 */
public class ResourceExchangeSystem {

    private static final int   OFFER_EXPIRY_TICKS = 200; // ~10 s at 20 TPS
    private static final int   PICKUP_DELAY_TICKS  = 40;  // prevent re-collection by offerer

    // ── Offer record ───────────────────────────────────────────────────────

    public static class OfferRecord {
        public final UUID      offererId;
        public final UUID      itemEntityId;
        public final Vec3      position;
        public final ItemStack itemSnapshot;  // read-only copy at offer time
        public       int       ticksRemaining;
        public final UUID      targetId;      // null = open to any receiver

        OfferRecord(UUID offererId, UUID itemEntityId, Vec3 position,
                    ItemStack itemSnapshot, UUID targetId) {
            this.offererId      = offererId;
            this.itemEntityId   = itemEntityId;
            this.position       = position;
            this.itemSnapshot   = itemSnapshot.copy();
            this.ticksRemaining = OFFER_EXPIRY_TICKS;
            this.targetId       = targetId;
        }

        public boolean isExpired() { return ticksRemaining <= 0; }
    }

    // keyed by itemEntityId for O(1) lookup when an item is picked up
    private final Map<UUID, OfferRecord> activeOffers = new HashMap<>();

    // ── Offer creation ─────────────────────────────────────────────────────

    /**
     * Drop one unit of {@code stack} from the offerer's position as a gift/trade.
     * Shrinks the original stack by 1. Returns the OfferRecord, or null if the
     * stack was empty or the item entity could not be spawned.
     *
     * @param offerer  the mob making the offer
     * @param stack    the item to offer (modified in place: count -1)
     * @param targetId intended receiver UUID, or null for an open offer
     */
    public OfferRecord offer(Mob offerer, ItemStack stack, UUID targetId) {
        if (stack == null || stack.isEmpty()) return null;

        ItemStack drop = stack.copyWithCount(1);
        stack.shrink(1);

        Vec3 dropPos = offerer.position()
                .add(offerer.getLookAngle().multiply(1.2, 0, 1.2));
        ItemEntity itemEntity = new ItemEntity(
                offerer.level(), dropPos.x, dropPos.y + 0.5, dropPos.z, drop);
        itemEntity.setPickUpDelay(PICKUP_DELAY_TICKS);
        offerer.level().addFreshEntity(itemEntity);

        OfferRecord record = new OfferRecord(
                offerer.getUUID(), itemEntity.getUUID(), dropPos, drop, targetId);
        activeOffers.put(itemEntity.getUUID(), record);
        return record;
    }

    // ── Tick ───────────────────────────────────────────────────────────────

    /**
     * Decay all active offer records. Once a record expires the world item
     * becomes freely collectible (no special logic needed — it just stays there).
     */
    public void tick() {
        activeOffers.entrySet().removeIf(e -> {
            e.getValue().ticksRemaining--;
            return e.getValue().isExpired();
        });
    }

    // ── Queries ────────────────────────────────────────────────────────────

    /**
     * Find an offer within {@code radius} that the given receiver is eligible to accept.
     * Eligible = (targetId is null) OR (targetId equals receiver's UUID).
     */
    public OfferRecord findAcceptableOffer(Mob receiver, float radius) {
        Vec3 pos      = receiver.position();
        double radSq  = (double) radius * radius;
        UUID  recvId  = receiver.getUUID();

        for (OfferRecord record : activeOffers.values()) {
            if (record.isExpired()) continue;
            if (record.offererId.equals(recvId)) continue; // don't accept your own offer
            if (record.targetId != null && !record.targetId.equals(recvId)) continue;
            if (record.position.distanceToSqr(pos) <= radSq) return record;
        }
        return null;
    }

    /**
     * Call when the receiver has physically picked up the item.
     * Removes the record so future mobs can collect freely.
     */
    public void confirmPickup(UUID itemEntityId) {
        activeOffers.remove(itemEntityId);
    }

    /**
     * Returns true if the given item entity UUID is an active (non-expired) offer.
     * Used by AttachedMobController to suppress normal item-vacuum collection.
     */
    public boolean isActiveOffer(UUID itemEntityId) {
        OfferRecord r = activeOffers.get(itemEntityId);
        return r != null && !r.isExpired();
    }

    public Collection<OfferRecord> activeOffers() {
        return Collections.unmodifiableCollection(activeOffers.values());
    }

    public int activeOfferCount() { return activeOffers.size(); }
}
