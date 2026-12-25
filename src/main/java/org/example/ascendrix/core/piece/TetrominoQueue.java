package org.example.ascendrix.core.piece;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.Random;

public class TetrominoQueue {

    public static final int PREVIEW_SIZE = 4;

    private static final List<TetrominoType> BAG_PIECES = List.of(TetrominoType.values());

    private final Queue<TetrominoType> bag = new ArrayDeque<>();
    private final Queue<TetrominoType> preview = new ArrayDeque<>();
    private final Random random;

    public TetrominoQueue() {
        this(new Random());
    }

    public TetrominoQueue(Random random) {
        this.random = Objects.requireNonNull(random, "Random cannot be null");
        reset();
    }

    public TetrominoType next() {
        if (preview.isEmpty()) {
            fillPreview();
        }
        TetrominoType next = preview.poll();
        fillPreview();
        return next;
    }

    public TetrominoType peek() {
        if (preview.isEmpty()) {
            fillPreview();
        }
        return preview.peek();
    }

    public List<TetrominoType> getPreview() {
        return List.copyOf(preview);
    }

    public void reset() {
        bag.clear();
        preview.clear();
        refillBag();
        fillPreview();
    }

    private void refillBag() {
        List<TetrominoType> list = new ArrayList<>(BAG_PIECES);
        Collections.shuffle(list, random); // Must pass `random` here
        bag.addAll(list);
    }

    private TetrominoType getNextFromBag() {
        if (bag.isEmpty()) {
            refillBag();
        }
        return bag.poll();
    }

    private void fillPreview() {
        while (preview.size() < PREVIEW_SIZE) {
            preview.add(getNextFromBag());
        }
    }
    public void loadSequence(String sequence) {
        bag.clear();
        preview.clear();
        if (sequence != null && !sequence.isBlank()) {
            for (char c : sequence.toUpperCase().toCharArray()) {
                try {
                    bag.add(TetrominoType.valueOf(String.valueOf(c)));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        fillPreview();
    }
    public enum DropType {
        SOFT,
        HARD,
        NONE
    }
}