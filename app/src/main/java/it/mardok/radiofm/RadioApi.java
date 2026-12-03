package it.mardok.radiofm;

import org.json.JSONArray;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Elenco stazioni dal catalogo gratuito e aperto radio-browser.info
 * (oltre 50.000 radio, comprese quasi tutte le FM italiane in streaming).
 * Da chiamare fuori dal thread principale.
 */
public final class RadioApi {

    private static final String[] SERVERS = {
            "https://de1.api.radio-browser.info",
            "https://de2.api.radio-browser.info",
            "https://fi1.api.radio-browser.info",
            "https://nl1.api.radio-browser.info",
            "https://all.api.radio-browser.info",
    };

    private RadioApi() {
    }

    /** Le radio italiane più ascoltate. */
    public static List<Station> topItaly() throws Exception {
        return fetch("/json/stations/search?countrycode=IT&hidebroken=true"
                + "&order=clickcount&reverse=true&limit=200");
    }

    /** Cerca per nome (e, se non trova nulla, per genere). */
    public static List<Station> search(String query, boolean onlyItaly) throws Exception {
        String q = URLEncoder.encode(query.trim(), "UTF-8");
        String filter = "&hidebroken=true&order=clickcount&reverse=true&limit=150"
                + (onlyItaly ? "&countrycode=IT" : "");
        List<Station> res = fetch("/json/stations/search?name=" + q + filter);
        if (res.isEmpty()) {
            res = fetch("/json/stations/search?tag=" + q + filter);
        }
        return res;
    }

    private static List<Station> fetch(String path) throws Exception {
        Exception last = null;
        for (String server : SERVERS) {
            try {
                return parse(get(server + path));
            } catch (Exception e) {
                last = e;
            }
        }
        throw last != null ? last : new Exception("Nessun server");
    }

    private static String get(String address) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(address).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(12000);
        c.setRequestProperty("User-Agent", "RadioFM-Android/1.0");
        try {
            if (c.getResponseCode() != 200) {
                throw new Exception("HTTP " + c.getResponseCode());
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(
                    new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            }
            return sb.toString();
        } finally {
            c.disconnect();
        }
    }

    private static List<Station> parse(String json) throws Exception {
        JSONArray arr = new JSONArray(json);
        List<Station> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < arr.length(); i++) {
            Station s = Station.fromApi(arr.getJSONObject(i));
            if (s.url.isEmpty() || s.name.isEmpty()) continue;
            // Il catalogo ha spesso doppioni della stessa radio: tengo il più ascoltato.
            String key = s.name.toLowerCase().replaceAll("[^a-z0-9]", "");
            if (!seen.add(key)) continue;
            out.add(s);
        }
        return out;
    }
}
