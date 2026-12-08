package org.example.ascendrix.core.profile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class ScoreManager {
    private static final int MAX_SCORES = 10;

    private final Map<String, List<ScoreRecord>> allScores = new HashMap<>();

    public ScoreManager() {
    }

    public void replaceAll(Map<String, List<ScoreRecord>> loadedScores) {
        allScores.clear();
        if (loadedScores != null) {
            loadedScores.forEach((mode, records) -> {
                if (records != null) {
                    List<ScoreRecord> copy = new ArrayList<>(records);
                    copy.sort(comparatorFor(mode));
                    if (copy.size() > MAX_SCORES) {
                        copy.subList(MAX_SCORES, copy.size()).clear();
                    }
                    allScores.put(mode, copy);
                }
            });
        }
    }

    public void addScore(String modeStr, ScoreRecord record) {
        if (modeStr == null || record == null) {
            return;
        }
        List<ScoreRecord> modeScores = allScores.computeIfAbsent(modeStr, k -> new ArrayList<>());
        modeScores.add(record);
        modeScores.sort(comparatorFor(modeStr));

        if (modeScores.size() > MAX_SCORES) {
            modeScores.subList(MAX_SCORES, modeScores.size()).clear();
        }
    }

    private Comparator<ScoreRecord> comparatorFor(String modeStr) {
        if ("SPRINT".equalsIgnoreCase(modeStr)) {
            // SPRINT: lowest elapsedMs is best, tie-broken by highest PPS
            return Comparator.comparingLong(ScoreRecord::elapsedMs)
                    .thenComparing(Comparator.comparingDouble(ScoreRecord::pps).reversed());
        }
        // MARATHON & ULTRA: highest score is best, tie-broken by lowest elapsedMs
        // MASTER, MASTER_11 & OVERDRIVE: highest gradeRank is best, tie-broken by lowest elapsedMs
        return Comparator.comparingLong(ScoreRecord::sortValue).reversed()
                .thenComparingLong(ScoreRecord::elapsedMs);
    }

    public List<ScoreRecord> getTopScores(String modeStr) {
        List<ScoreRecord> scores = allScores.get(modeStr);
        return (scores == null) ? Collections.emptyList() : Collections.unmodifiableList(scores);
    }

    public Optional<ScoreRecord> getBestScore(String modeStr) {
        List<ScoreRecord> scores = allScores.get(modeStr);
        if (scores == null || scores.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(scores.getFirst());
    }

    public Map<String, List<ScoreRecord>> getAllScoresSnapshot() {
        Map<String, List<ScoreRecord>> snapshot = new HashMap<>();
        allScores.forEach((mode, records) -> snapshot.put(mode, new ArrayList<>(records)));
        return Collections.unmodifiableMap(snapshot);
    }
}