package com.example.autoclickmacro;

import org.json.JSONException;
import org.json.JSONObject;

final class MacroStep {
    static final String TAP = "tap";
    static final String HOLD = "hold";
    static final String SWIPE = "swipe";
    static final String WAIT = "wait";

    final String type;
    final float x;
    final float y;
    final float endX;
    final float endY;
    final long durationMs;

    private MacroStep(String type, float x, float y, float endX, float endY, long durationMs) {
        this.type = type;
        this.x = clamp(x);
        this.y = clamp(y);
        this.endX = clamp(endX);
        this.endY = clamp(endY);
        this.durationMs = Math.max(1L, Math.min(durationMs, 600_000L));
    }

    static MacroStep tap(float x, float y) {
        return new MacroStep(TAP, x, y, x, y, 80);
    }

    static MacroStep hold(float x, float y, long durationMs) {
        return new MacroStep(HOLD, x, y, x, y, durationMs);
    }

    static MacroStep swipe(float x, float y, float endX, float endY, long durationMs) {
        return new MacroStep(SWIPE, x, y, endX, endY, durationMs);
    }

    static MacroStep waitFor(long durationMs) {
        return new MacroStep(WAIT, 0, 0, 0, 0, durationMs);
    }

    JSONObject toJson() throws JSONException {
        JSONObject json = new JSONObject();
        json.put("type", type);
        json.put("x", x);
        json.put("y", y);
        json.put("endX", endX);
        json.put("endY", endY);
        json.put("durationMs", durationMs);
        return json;
    }

    static MacroStep fromJson(JSONObject json) throws JSONException {
        String type = json.getString("type");
        float x = (float) json.optDouble("x", 0.5);
        float y = (float) json.optDouble("y", 0.5);
        float endX = (float) json.optDouble("endX", x);
        float endY = (float) json.optDouble("endY", y);
        long duration = json.optLong("durationMs", 80);
        try {
            switch (type) {
                case TAP:
                    return tap(x, y);
                case HOLD:
                    return hold(x, y, duration);
                case SWIPE:
                    return swipe(x, y, endX, endY, duration);
                case WAIT:
                    return waitFor(duration);
                default:
                    throw new JSONException("Unsupported macro step: " + type);
            }
        } catch (IllegalArgumentException exception) {
            throw new JSONException(exception.getMessage());
        }
    }

    String describe(int screenWidth, int screenHeight) {
        switch (type) {
            case TAP:
                return String.format("Tap at %d%%, %d%%",
                        Math.round(x * 100), Math.round(y * 100));
            case HOLD:
                return String.format("Hold at %d%%, %d%% for %d ms",
                        Math.round(x * 100), Math.round(y * 100), durationMs);
            case SWIPE:
                return String.format("Swipe %d%%,%d%% → %d%%,%d%% (%d ms)",
                        Math.round(x * 100), Math.round(y * 100),
                        Math.round(endX * 100), Math.round(endY * 100), durationMs);
            case WAIT:
                return "Wait " + durationMs + " ms";
            default:
                return type;
        }
    }

    private static float clamp(float value) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            throw new IllegalArgumentException("Coordinates must be finite numbers");
        }
        return Math.max(0f, Math.min(1f, value));
    }
}
