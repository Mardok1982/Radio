package it.mardok.radiofm;

import org.json.JSONException;
import org.json.JSONObject;

/** Una stazione radio. */
public class Station {
    public final String id;
    public final String name;
    public final String url;
    public final String favicon;
    public final String tags;
    public final String country;
    public final int bitrate;

    public Station(String id, String name, String url, String favicon,
                   String tags, String country, int bitrate) {
        this.id = id;
        this.name = name;
        this.url = url;
        this.favicon = favicon;
        this.tags = tags;
        this.country = country;
        this.bitrate = bitrate;
    }

    /** Riga descrittiva: generi · bitrate · paese. */
    public String subtitle() {
        StringBuilder sb = new StringBuilder();
        if (tags != null && !tags.isEmpty()) {
            String[] parts = tags.split(",");
            int n = 0;
            for (String p : parts) {
                String t = p.trim();
                if (t.isEmpty()) continue;
                if (n > 0) sb.append(", ");
                sb.append(t);
                if (++n == 3) break;
            }
        }
        if (bitrate > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(bitrate).append(" kbps");
        }
        if (country != null && !country.isEmpty()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(country);
        }
        return sb.toString();
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name);
            o.put("url", url);
            o.put("favicon", favicon);
            o.put("tags", tags);
            o.put("country", country);
            o.put("bitrate", bitrate);
        } catch (JSONException ignored) {
        }
        return o;
    }

    public static Station fromJson(JSONObject o) {
        return new Station(
                o.optString("id"),
                o.optString("name"),
                o.optString("url"),
                o.optString("favicon"),
                o.optString("tags"),
                o.optString("country"),
                o.optInt("bitrate"));
    }

    /** Converte una voce della API radio-browser.info. */
    public static Station fromApi(JSONObject o) {
        String url = o.optString("url_resolved");
        if (url.isEmpty()) url = o.optString("url");
        return new Station(
                o.optString("stationuuid"),
                o.optString("name").trim(),
                url,
                o.optString("favicon"),
                o.optString("tags"),
                o.optString("country"),
                o.optInt("bitrate"));
    }
}
