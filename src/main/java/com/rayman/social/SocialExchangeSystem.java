package com.rayman.social;

import com.rayman.language.LexiconEntry;
import com.rayman.language.LanguageSystem;
import com.rayman.personality.FeelingsSystem;

import java.util.UUID;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class SocialExchangeSystem {
    
    public static class MemoryPacket {
        public final String type;       // danger, food, safe, etc.
        public final Vec3   location;
        public final float  emotion;
        public final float  intensity;
        /** Game-tick timestamp set by the caller. Previously used System.currentTimeMillis()
         *  (wall-clock ms) which was incompatible with MemorySystem's game-tick timestamps.
         *  BUG-FIX #14: caller now provides the game tick so units are consistent. */
        public final long   gameTick;

        public MemoryPacket(String type, Vec3 location, float emotion, float intensity, long gameTick) {
            this.type      = type;
            this.location  = location;
            this.emotion   = emotion;
            this.intensity = intensity;
            this.gameTick  = gameTick;
        }
    }
    
    public static class SocialExchange {
        public final LivingEntity sender;
        public final LivingEntity receiver;
        public final List<MemoryPacket> sharedMemories = new ArrayList<>();
        public final float trustLevel;
        
        public SocialExchange(LivingEntity sender, LivingEntity receiver, float trustLevel) {
            this.sender = sender;
            this.receiver = receiver;
            this.trustLevel = trustLevel;
        }
    }
    
    // When two entities meet within range
    public static SocialExchange exchange(LivingEntity a, LivingEntity b, FeelingsSystem aFeelings, FeelingsSystem bFeelings) {
        float trust = calculateTrust(a, b);
        SocialExchange exchange = new SocialExchange(a, b, trust);
        
        // Exchange fear memories (if trust is high enough)
        // BUG-FIX #14: pass game-tick (0 = unknown caller) instead of wall-clock ms
        long tick = a.level().getGameTime();
        if (trust > 0.3f) {
            if (aFeelings.getFear() > 0.5f) {
                exchange.sharedMemories.add(new MemoryPacket("danger", a.position(), aFeelings.getFear(), 0.8f, tick));
                bFeelings.feel("fear", aFeelings.getFear() * trust * 0.5f);
            }
            if (bFeelings.getFear() > 0.5f) {
                exchange.sharedMemories.add(new MemoryPacket("danger", b.position(), bFeelings.getFear(), 0.8f, tick));
                aFeelings.feel("fear", bFeelings.getFear() * trust * 0.5f);
            }
        }
        
        // Comfort contagion
        if (trust > 0.5f) {
            if (aFeelings.getPeacefulness() > 0.7f && bFeelings.getFear() > 0.3f) {
                bFeelings.feel("calm", 0.1f);
            }
            if (bFeelings.getPeacefulness() > 0.7f && aFeelings.getFear() > 0.3f) {
                aFeelings.feel("calm", 0.1f);
            }
        }
        
        return exchange;
    }
    
    /** Package-accessible so AttachedMobController can use it for language exchange gating. */
    public static float calculateTrust(LivingEntity a, LivingEntity b) {
        // Same species = more default trust
        if (a.getType().equals(b.getType())) return 0.5f;
        return 0.2f;
    }

    /**
     * FIX C4: Trust calculation that incorporates emotional attachment bonds.
     * A mob that has spent significant time with an ally will have a stronger
     * bond → higher effective trust beyond species-based default.
     *
     * @param a          first entity
     * @param b          second entity
     * @param attachment AttachmentSystem of mob A (holds the bond records for A)
     */
    public static float calculateTrust(LivingEntity a, LivingEntity b, AttachmentSystem attachment) {
        float base = calculateTrust(a, b);
        // M-9: guard null attachment — mob may not have an AttachmentSystem wired yet
        if (attachment == null) return base;
        float bondStrength = attachment.getBond(b.getUUID()); // 0–1 float, not a Bond object
        return Math.min(1f, base + bondStrength * 0.20f);
    }

    /**
     * Exchange learned vocabulary between two mobs during a social encounter.
     *
     * <p>Each mob shares its top {@link CognitiveTier#shareableWords} entries.
     * INTELLIGENT+ mobs supply semantic slot hints (teaching).  Weaker tier mobs
     * only receive without supplying hints.
     *
     * <p>Trust threshold: 0.35 — loose acquaintances can still share basic words.
     *
     * @param aLang  Language system of mob A (may be null for PRIMITIVE tier).
     * @param bLang  Language system of mob B (may be null for PRIMITIVE tier).
     * @param trust  Trust level between the two mobs (0–1).
     */
    public static void exchangeLanguage(LanguageSystem aLang, LanguageSystem bLang, float trust) {
        // M-8: also guard getTier() — a LanguageSystem with a null tier would NPE on shareableWords
        if (trust < 0.35f || aLang == null || bLang == null
                || aLang.getTier() == null || bLang.getTier() == null) return;

        // A → B
        List<LexiconEntry> aEntries = aLang.getShareableEntries(aLang.getTier().shareableWords);
        if (!aEntries.isEmpty()) {
            bLang.receiveShared(aEntries, trust);
        }

        // B → A
        List<LexiconEntry> bEntries = bLang.getShareableEntries(bLang.getTier().shareableWords);
        if (!bEntries.isEmpty()) {
            aLang.receiveShared(bEntries, trust);
        }
    }
}
