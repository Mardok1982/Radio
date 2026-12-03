package it.mardok.radiofm;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Preferiti e ultima radio ascoltata, salvati sul telefono. */
public final class Favorites {
    private static final String PREFS = "radio";
    private static final String KEY_FAV = "favorites";
    private static final String KEY_LAST = "last";

    private final SharedPreferences prefs;
    private final List<Station> list = new ArrayList<>();

    public Favorites(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_FAV, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                list.add(Station.fromJson(arr.getJSONObject(i)));
            }
        } catch (Exception ignored) {
        }
    }

    public List<Station> all() {
        return new ArrayList<>(list);
    }

    public boolean contains(Station s) {
        return indexOf(s) >= 0;
    }

    /** Aggiunge o toglie; restituisce true se ora è tra i preferiti. */
    public boolean toggle(Station s) {
        int i = indexOf(s);
        boolean added;
        if (i >= 0) {
            list.remove(i);
            added = false;
        } else {
            list.add(s);
            added = true;
        }
        save();
        return added;
    }

    private int indexOf(Station s) {
        for (int i = 0; i < list.size(); i++) {
            Station f = list.get(i);
            if (f.id.equals(s.id) || f.url.equals(s.url)) return i;
        }
        return -1;
    }

    private void save() {
        JSONArray arr = new JSONArray();
        for (Station s : list) arr.put(s.toJson());
        prefs.edit().putString(KEY_FAV, arr.toString()).apply();
    }

    public void setLast(Station s) {
        prefs.edit().putString(KEY_LAST, s.toJson().toString()).apply();
    }

    public Station getLast() {
        String raw = prefs.getString(KEY_LAST, null);
        if (raw == null) return null;
        try {
            return Station.fromJson(new JSONObject(raw));
        } catch (Exception e) {
            return null;
        }
    }
}
