package org.example.ascendrix.core.state;

public record GameResult(String displayText, Object rawValue, long elapsedMs) {
    public GameResult(String displayText, Object rawValue) {
        this(displayText, rawValue, 0L);
    }

    public long asSortValue() {
        return (rawValue instanceof Number n) ? n.longValue() : 0L;
    }
}