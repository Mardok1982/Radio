package it.mardok.radiofm;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Scarica i loghi delle radio, con una piccola cache in memoria. */
public final class ImageLoader {
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value.getByteCount();
        }
    };
    private static final Set<String> FAILED = new HashSet<>();

    private ImageLoader() {
    }

    public static void load(String url, ImageView view) {
        view.setTag(url);
        view.setImageResource(R.drawable.ic_radio);
        if (url == null || url.isEmpty()) return;
        Bitmap cached = CACHE.get(url);
        if (cached != null) {
            view.setImageBitmap(cached);
            return;
        }
        synchronized (FAILED) {
            if (FAILED.contains(url)) return;
        }
        POOL.execute(() -> {
            Bitmap bmp = download(url);
            if (bmp == null) {
                synchronized (FAILED) {
                    FAILED.add(url);
                }
                return;
            }
            CACHE.put(url, bmp);
            MAIN.post(() -> {
                if (url.equals(view.getTag())) view.setImageBitmap(bmp);
            });
        });
    }

    private static Bitmap download(String address) {
        HttpURLConnection c = null;
        try {
            URL url = new URL(address);
            for (int redirects = 0; redirects < 4; redirects++) {
                c = (HttpURLConnection) url.openConnection();
                c.setConnectTimeout(6000);
                c.setReadTimeout(8000);
                c.setInstanceFollowRedirects(false);
                c.setRequestProperty("User-Agent", "RadioFM-Android/1.0");
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) {
                    String loc = c.getHeaderField("Location");
                    c.disconnect();
                    if (loc == null) return null;
                    url = new URL(url, loc); // segue anche i passaggi http <-> https
                    continue;
                }
                if (code != 200) return null;
                byte[] data = readAll(c.getInputStream());
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(data, 0, data.length, o);
                int sample = 1;
                while (o.outWidth / (sample * 2) >= 160 && o.outHeight / (sample * 2) >= 160) {
                    sample *= 2;
                }
                o = new BitmapFactory.Options();
                o.inSampleSize = sample;
                return BitmapFactory.decodeByteArray(data, 0, data.length, o);
            }
            return null;
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        try (InputStream is = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            int total = 0;
            while ((n = is.read(buf)) != -1) {
                out.write(buf, 0, n);
                total += n;
                if (total > 2 * 1024 * 1024) throw new Exception("Immagine troppo grande");
            }
            return out.toByteArray();
        }
    }
}
