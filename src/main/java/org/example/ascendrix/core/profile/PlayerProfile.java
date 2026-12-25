package org.example.ascendrix.core.profile;

import org.example.ascendrix.shell.input.KeyBindingConfig;
import org.example.ascendrix.core.mechanics.HandlingConfig;
import org.example.ascendrix.core.mode.GameMode;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public class PlayerProfile {
    // First-time flag
    private boolean tutorialCompleted = false;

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
    private boolean masterGM = false;
    private boolean masterExtraGM = false;

    // Volume
    public static final double DEFAULT_MASTER_VOLUME = 1.0;
    public static final double DEFAULT_BGM_VOLUME = 0.50;
    public static final double DEFAULT_SE_VOLUME = 0.50;

    private double masterVolume = DEFAULT_MASTER_VOLUME;
    private double bgmVolume = DEFAULT_BGM_VOLUME;
    private double seVolume = DEFAULT_SE_VOLUME;
    private boolean muted = false;

    // Graphics
    private boolean vsyncEnabled = true;

    // Sticky unlock flags: once unlocked, modes stay unlocked permanently
    private boolean masterExtraUnlocked = false;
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
            boolean overdriveUnlocked,
            boolean tutorialCompleted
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
        this.masterGM = master10GM;
        this.masterExtraGM = master11GM;
        this.masterExtraUnlocked = master11Unlocked;
        this.overdriveUnlocked = overdriveUnlocked;
        this.tutorialCompleted = tutorialCompleted; // <-- Add this line

        recalculateUnlocks();
    }
    // Tutorial flag for fresh profile
    public boolean isFirstTime() {
        return !tutorialCompleted;
    }

    public boolean isTutorialCompleted() {
        return tutorialCompleted;
    }

    public boolean markTutorialCompleted() {
        if (this.tutorialCompleted) {
            return false;
        }
        this.tutorialCompleted = true;
        return true;
    }

    /**
     * Records a completed run into both the leaderboard and progression milestones.
     *
     * @return true if a new game mode was unlocked during this run.
     */
//    if (mode == GameMode.TUTORIAL) {
//        return false;
//    }
    public boolean recordRun(
            GameMode mode,
            ScoreRecord record,
            boolean isClear,
            boolean achievedGM
    ) {
        if (mode == null || record == null || mode == GameMode.TUTORIAL) {
            return false;
        }

        boolean wasM11Unlocked = isMasterExtraUnlocked();
        boolean wasOdUnlocked = isOverdriveUnlocked();

        long elapsedMs = record.elapsedMs();

        // 1. Update Top-10 Leaderboard (skip incomplete/0ms Sprint runs)
        if (!(mode == GameMode.SPRINT && elapsedMs <= 0L)) {
            scoreManager.addScore(mode.name(), record);
        }

        // 2. Update Progression Milestones (only cleared runs count toward unlock milestones)
        switch (mode) {
            case SPRINT -> {
                if (isClear && elapsedMs > 0L && elapsedMs < bestSprintTimeMs) {
                    bestSprintTimeMs = elapsedMs;
                }
            }
            case MARATHON -> {
                if (isClear && record.score() > bestMarathonScore) {
                    bestMarathonScore = record.score();
                }
            }
            case ULTRA -> {
                if (isClear && record.score() > bestUltraScore) {
                    bestUltraScore = record.score();
                }
            }
            case MASTER -> {
                if (achievedGM || "GM".equalsIgnoreCase(record.grade())) {
                    masterGM = true;
                }
            }
            case MASTER_EXTRA -> {
                if (achievedGM || "GM".equalsIgnoreCase(record.grade())) {
                    masterExtraGM = true;
                }
            }
            default -> {}
        }

        recalculateUnlocks();
        return (!wasM11Unlocked && isMasterExtraUnlocked()) || (!wasOdUnlocked && isOverdriveUnlocked());
    }

    public void recalculateUnlocks() {
        if (masterGM) {
            masterExtraUnlocked = true;
        }
        if (bestSprintTimeMs <= OVERDRIVE_SPRINT_MAX_MS
                && bestMarathonScore >= OVERDRIVE_MARATHON_MIN_SCORE
                && bestUltraScore >= OVERDRIVE_ULTRA_MIN_SCORE
                && masterGM
                && masterExtraGM) {
            overdriveUnlocked = true;
        }
    }

    public boolean unlockAll() {
        boolean changed = !masterExtraUnlocked || !overdriveUnlocked;
        this.masterExtraUnlocked = true;
        this.overdriveUnlocked = true;
        return changed;
    }

    public boolean isModeUnlocked(GameMode mode) {
        return switch (mode) {
            case MASTER_EXTRA -> isMasterExtraUnlocked();
            case OVERDRIVE -> isOverdriveUnlocked();
            default -> true;
        };
    }

    public boolean isMasterExtraUnlocked() {
        return masterExtraUnlocked || masterGM;
    }

    public boolean isOverdriveUnlocked() {
        return overdriveUnlocked || (
                bestSprintTimeMs <= OVERDRIVE_SPRINT_MAX_MS
                        && bestMarathonScore >= OVERDRIVE_MARATHON_MIN_SCORE
                        && bestUltraScore >= OVERDRIVE_ULTRA_MIN_SCORE
                        && masterGM
                        && masterExtraGM
        );
    }

    public boolean isVsyncEnabled() {
        return vsyncEnabled;
    }

    public void setVsyncEnabled(boolean vsyncEnabled) {
        this.vsyncEnabled = vsyncEnabled;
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
        return Math.clamp(v, 0.0, 1.0);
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
    public boolean isMasterGM()       { return masterGM; }
    public boolean isMasterExtraGM()       { return masterExtraGM; }
}