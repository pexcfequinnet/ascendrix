package org.example.ascendrix.model.progression;

import org.example.ascendrix.model.input.KeyBindingConfig;
import org.example.ascendrix.model.mechanics.HandlingConfig;
import org.example.ascendrix.model.mode.GameMode;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public class PlayerProfile {
    // Unlock thresholds
    public static final long OVERDRIVE_SPRINT_MAX_MS = 30_000L;         // <= 0:30.00
    public static final long OVERDRIVE_MARATHON_MIN_SCORE = 400_000L;   // Clear with >= 400,000
    public static final long OVERDRIVE_ULTRA_MIN_SCORE = 500_000L;      // Clear with >= 500,000
    private final ScoreManager scoreManager = new ScoreManager();
    private final KeyBindingConfig keyBindingConfig = new KeyBindingConfig();
    private HandlingConfig handlingConfig = HandlingConfig.defaultConfig();
    private long bestSprintTimeMs = Long.MAX_VALUE;
    private long bestMarathonScore = 0L;
    private long bestUltraScore = 0L;
    private boolean master10GM = false;
    private boolean master11GM = false;

    // Volume
    public static final double DEFAULT_MASTER_VOLUME = 1.0;
    public static final double DEFAULT_BGM_VOLUME = 0.50;
    public static final double DEFAULT_SE_VOLUME = 0.50;

    private double masterVolume = DEFAULT_MASTER_VOLUME;
    private double bgmVolume = DEFAULT_BGM_VOLUME;
    private double seVolume = DEFAULT_SE_VOLUME;
    private boolean muted = false;
    // Graphic
    private GraphicsBackend graphicsBackend = GraphicsBackend.WAYLAND;
    private boolean vsyncEnabled = true;

    public GraphicsBackend getGraphicsBackend() {
        return (graphicsBackend != null) ? graphicsBackend : GraphicsBackend.X11;
    }

    public void setGraphicsBackend(GraphicsBackend graphicsBackend) {
        this.graphicsBackend = (graphicsBackend != null) ? graphicsBackend : GraphicsBackend.X11;
    }
    public boolean isVsyncEnabled() {
        return vsyncEnabled;
    }

    public void setVsyncEnabled(boolean vsyncEnabled) {
        this.vsyncEnabled = vsyncEnabled;
    }

    // Sticky unlock flags: once unlocked, modes stay unlocked permanently
    private boolean master11Unlocked = false;
    private boolean overdriveUnlocked = false;

    public PlayerProfile() {}

    public PlayerProfile(
            Map<String, List<ScoreRecord>> loadedScores,
            Map<String, String> loadedKeybinds,
            HandlingConfig loadedHandling,
            long bestSprintTimeMs,
            long bestMarathonScore,
            long bestUltraScore,
            boolean master10GM,
            boolean master11GM,
            boolean master11Unlocked,
            boolean overdriveUnlocked
    ) {
        if (loadedScores != null) {
            this.scoreManager.replaceAll(loadedScores);
        }
        if (loadedKeybinds != null && !loadedKeybinds.isEmpty()) {
            this.keyBindingConfig.replaceAll(loadedKeybinds);
        }
        if (loadedHandling != null) {
            this.handlingConfig = loadedHandling.copy();
        }
        this.bestSprintTimeMs = bestSprintTimeMs;
        this.bestMarathonScore = bestMarathonScore;
        this.bestUltraScore = bestUltraScore;
        this.master10GM = master10GM;
        this.master11GM = master11GM;
        this.master11Unlocked = master11Unlocked;
        this.overdriveUnlocked = overdriveUnlocked;

        recalculateUnlocks();
    }

    /**
     * Records a completed run into both the leaderboard and progression milestones.
     *
     * @return true if a new game mode was unlocked during this run.
     */
    public boolean recordRun(
            GameMode mode,
            String playerName,
            long sortValue,
            String displayValue,
            long elapsedMs,
            boolean isClear,
            boolean achievedGM
    ) {
        boolean wasM11Unlocked = isMaster11Unlocked();
        boolean wasOdUnlocked = isOverdriveUnlocked();

        String modeKey = mode.name();
        long resolvedElapsedMs = (elapsedMs <= 0L && mode == GameMode.SPRINT && sortValue > 0L)
                ? sortValue
                : Math.max(0L, elapsedMs);

        // 1. Update Top-10 Leaderboard (skip incomplete/0ms Sprint runs)
        if (!(mode == GameMode.SPRINT && (sortValue <= 0L || resolvedElapsedMs <= 0L))) {
            scoreManager.addScore(modeKey, playerName, sortValue, displayValue, resolvedElapsedMs);
        }

        // 2. Update Progression Milestones (only cleared runs count toward unlock milestones)
        switch (mode) {
            case SPRINT -> {
                if (isClear && resolvedElapsedMs > 0L && resolvedElapsedMs < bestSprintTimeMs) {
                    bestSprintTimeMs = resolvedElapsedMs;
                }
            }
            case MARATHON -> {
                if (isClear && sortValue > bestMarathonScore) {
                    bestMarathonScore = sortValue;
                }
            }
            case ULTRA -> {
                if (isClear && sortValue > bestUltraScore) {
                    bestUltraScore = sortValue;
                }
            }
            case MASTER -> {
                if (achievedGM) {
                    master10GM = true;
                }
            }
            case MASTER_11 -> {
                if (achievedGM) {
                    master11GM = true;
                }
            }
            default -> {}
        }

        recalculateUnlocks();
        return (!wasM11Unlocked && isMaster11Unlocked()) || (!wasOdUnlocked && isOverdriveUnlocked());
    }

    public void recalculateUnlocks() {
        if (master10GM) {
            master11Unlocked = true;
        }
        if (bestSprintTimeMs <= OVERDRIVE_SPRINT_MAX_MS
                && bestMarathonScore >= OVERDRIVE_MARATHON_MIN_SCORE
                && bestUltraScore >= OVERDRIVE_ULTRA_MIN_SCORE
                && master10GM
                && master11GM) {
            overdriveUnlocked = true;
        }
    }

    public boolean unlockAll() {
        boolean changed = !master11Unlocked || !overdriveUnlocked;
        this.master11Unlocked = true;
        this.overdriveUnlocked = true;
        return changed;
    }

    public boolean isModeUnlocked(GameMode mode) {
        return switch (mode) {
            case MASTER_11 -> isMaster11Unlocked();
            case OVERDRIVE -> isOverdriveUnlocked();
            default -> true;
        };
    }

    public boolean isMaster11Unlocked() {
        return master11Unlocked || master10GM;
    }

    public boolean isOverdriveUnlocked() {
        return overdriveUnlocked || (
                bestSprintTimeMs <= OVERDRIVE_SPRINT_MAX_MS
                        && bestMarathonScore >= OVERDRIVE_MARATHON_MIN_SCORE
                        && bestUltraScore >= OVERDRIVE_ULTRA_MIN_SCORE
                        && master10GM
                        && master11GM
        );
    }
    // Volume config
    public double getMasterVolume() { return masterVolume; }
    public void setMasterVolume(double masterVolume) {
        this.masterVolume = clampVolume(masterVolume);
    }

    public double getBgmVolume() { return bgmVolume; }
    public void setBgmVolume(double bgmVolume) {
        this.bgmVolume = clampVolume(bgmVolume);
    }

    public double getSeVolume() { return seVolume; }
    public void setSeVolume(double seVolume) {
        this.seVolume = clampVolume(seVolume);
    }

    public boolean isMuted() { return muted; }
    public void setMuted(boolean muted) {
        this.muted = muted;
    }

    private static double clampVolume(double v) {
        if (Double.isNaN(v)) return 1.0;
        return Math.max(0.0, Math.min(1.0, v));
    }

    // Sub-config & leaderboard accessors
    public ScoreManager getScoreManager() {
        return scoreManager;
    }

    public KeyBindingConfig getKeyBindingConfig() {
        return keyBindingConfig;
    }

    public HandlingConfig getHandlingConfig() {
        if (handlingConfig == null) {
            handlingConfig = HandlingConfig.defaultConfig();
        }
        return handlingConfig;
    }

    public void setHandlingConfig(HandlingConfig config) {
        this.handlingConfig = (config != null)
                ? config.copy()
                : HandlingConfig.defaultConfig();
    }

    public List<ScoreRecord> getTopScores(String modeStr) {
        return scoreManager.getTopScores(modeStr);
    }

    public Optional<ScoreRecord> getBestScore(String modeStr) {
        return scoreManager.getBestScore(modeStr);
    }

    // Milestone getters
    public long getBestSprintTimeMs()   { return bestSprintTimeMs; }
    public long getBestMarathonScore()  { return bestMarathonScore; }
    public long getBestUltraScore()     { return bestUltraScore; }
    public boolean isMaster10GM()       { return master10GM; }
    public boolean isMaster11GM()       { return master11GM; }
}