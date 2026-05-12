package com.rayman.build;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Tracks build progress with retry logic and state persistence.
 */
public class BuildProgress {
    private final int totalSteps;
    private int completedSteps = 0;
    private int failures = 0;
    private final long startTime;
    private final Map<BlockPos, Integer> retryCounts = new HashMap<>();
    private final List<BlockPos> failedPositions = new ArrayList<>();
    private boolean paused = false;

    public BuildProgress(int totalSteps) {
        this.totalSteps = totalSteps;
        this.startTime = System.currentTimeMillis();
    }

    public void succeed() { completedSteps++; }
    
    public void fail(BlockPos pos) {
        failures++;
        failedPositions.add(pos);
        retryCounts.merge(pos, 1, Integer::sum);
    }
    
    public boolean shouldRetry(BlockPos pos) {
        int retries = retryCounts.getOrDefault(pos, 0);
        return retries < 3; // Max 3 retries per block
    }
    
    public boolean hasFailedRepeatedly() { return failures > 5; }
    public float completionPercent() { return totalSteps > 0 ? (float) completedSteps / totalSteps : 0; }
    public boolean isComplete() { return completedSteps >= totalSteps; }
    public int getFailures() { return failures; }
    public long buildTime() { return System.currentTimeMillis() - startTime; }
    public boolean isPaused() { return paused; }
    public void pause() { this.paused = true; }
    public void resume() { this.paused = false; }
}
