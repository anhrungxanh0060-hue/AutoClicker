package com.example.autoclickmacro;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class MacroStore {
    private static final String PREFS = "macro_store";
    private static final String KEY_MACRO = "macro_json";

    static final class Macro {
        final String name;
        final int loops;
        final List<MacroStep> steps;

        Macro(String name, int loops, List<MacroStep> steps) {
            this.name = name;
            this.loops = Math.max(1, Math.min(loops, 1000));
            this.steps = new ArrayList<>(steps);
        }

        JSONObject toJson() throws JSONException {
            JSONObject json = new JSONObject();
            json.put("formatVersion", 1);
            json.put("name", name);
            json.put("loops", loops);
            JSONArray array = new JSONArray();
            for (MacroStep step : steps) {
                array.put(step.toJson());
            }
            json.put("steps", array);
            return json;
        }

        static Macro fromJson(JSONObject json) throws JSONException {
            if (json.optInt("formatVersion", 1) != 1) {
                throw new JSONException("Unsupported macro format version");
            }
            JSONArray array = json.getJSONArray("steps");
            if (array.length() > 500) {
                throw new JSONException("A macro can contain at most 500 steps");
            }
            List<MacroStep> steps = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                steps.add(MacroStep.fromJson(array.getJSONObject(i)));
            }
            return new Macro(json.optString("name", "My macro"),
                    json.optInt("loops", 1), steps);
        }
    }

    private MacroStore() {}

    static void save(Context context, Macro macro) throws JSONException {
        preferences(context).edit().putString(KEY_MACRO, macro.toJson().toString()).apply();
    }

    static Macro load(Context context) throws JSONException {
        String json = preferences(context).getString(KEY_MACRO, null);
        return json == null ? new Macro("My macro", 1, new ArrayList<>())
                : Macro.fromJson(new JSONObject(json));
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
