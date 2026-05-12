package com.rayman.core;

import com.rayman.action.ActionField;
import com.rayman.action.ActionIntent;

/**
 * Pluggable cognitive processing interface.
 *
 * DecisionEngine is the default implementation.
 * Phase 8: NeuralCognitiveLayer will also implement this interface,
 * allowing hot-swap or chaining without rewriting the decision pipeline.
 */
public interface CognitiveLayer {

    /**
     * Given the full subjective mind context, populate the action probability field.
     * The caller samples the field to get the actual chosen intent.
     */
    void process(MindContext ctx, ActionField field);

    /**
     * Notify this layer about the outcome of the last chosen action.
     * Used by learning systems (Phase 8) to update policy.
     * Default implementation is a no-op for rule-based layers.
     */
    default void recordOutcome(ActionIntent intent, boolean success, float reward) {}
}
