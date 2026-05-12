package com.rayman.personality;

/**
 * Public-facing class for bot personality configuration.
 * Wraps SelfModel for easy access and potential future expansion.
 */
public class Personality {
    private final SelfModel selfModel;

    public Personality() {
        this.selfModel = new SelfModel();
    }

    public Personality(float aggressiveness, float curiosity, float risk, float diligence, float social) {
        this.selfModel = new SelfModel(aggressiveness, curiosity, risk, diligence, social);
    }

    public SelfModel getSelfModel() {
        return selfModel;
    }

    public void initialize(float aggressiveness, float curiosity, float risk, float diligence, float social) {
        selfModel.initialize(aggressiveness, curiosity, risk, diligence, social);
    }
}
