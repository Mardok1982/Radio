package it.mardok.radiofm;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity implements StationAdapter.Listener {

    private static final int TAB_FAV = 0, TAB_ITALY = 1, TAB_SEARCH = 2;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    private Favorites favorites;
    private StationAdapter adapter;

    private TextView tabFav, tabItaly, tabSearch;
    private View searchBox, emptyBox, retryButton;
    private EditText searchInput;
    private CheckBox onlyItaly;
    private TextView emptyText;
    private ProgressBar progress;

    private ImageView playerLogo;
    private TextView playerName, playerStatus;
    private ImageButton playerStar, playerPlay;

    private int tab = TAB_ITALY;
    private int requestId = 0;
    private List<Station> italyCache;
    private List<Station> searchResults;

    private ListenableFuture<MediaController> controllerFuture;
    private MediaController controller;
    private Station current;          // radio mostrata nel player in basso
    private Station pending;          // radio scelta prima che il player fosse pronto

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        favorites = new Favorites(this);

        tabFav = findViewById(R.id.tabFav);
        tabItaly = findViewById(R.id.tabItaly);
        tabSearch = findViewById(R.id.tabSearch);
        searchBox = findViewById(R.id.searchBox);
        searchInput = findViewById(R.id.searchInput);
        onlyItaly = findViewById(R.id.onlyItaly);
        emptyBox = findViewById(R.id.emptyBox);
        emptyText = findViewById(R.id.emptyText);
        retryButton = findViewById(R.id.retryButton);
        progress = findViewById(R.id.progress);
        playerLogo = findViewById(R.id.playerLogo);
        playerName = findViewById(R.id.playerName);
        playerStatus = findViewById(R.id.playerStatus);
        playerStar = findViewById(R.id.playerStar);
        playerPlay = findViewById(R.id.playerPlay);

        ListView list = findViewById(R.id.list);
        adapter = new StationAdapter(favorites, this);
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, view, position, id) -> play(adapter.getItem(position)));

        tabFav.setOnClickListener(v -> showTab(TAB_FAV));
        tabItaly.setOnClickListener(v -> showTab(TAB_ITALY));
        tabSearch.setOnClickListener(v -> showTab(TAB_SEARCH));
        retryButton.setOnClickListener(v -> {
            if (tab == TAB_SEARCH) doSearch();
            else showTab(tab);
        });

        findViewById(R.id.searchButton).setOnClickListener(v -> doSearch());
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                doSearch();
                return true;
            }
            return false;
        });
        onlyItaly.setOnCheckedChangeListener((b, checked) -> {
            if (!TextUtils.isEmpty(searchInput.getText().toString().trim())) doSearch();
        });

        playerPlay.setOnClickListener(v -> togglePlay());
        playerStar.setOnClickListener(v -> {
            if (current != null) onStarClicked(current);
        });

        current = favorites.getLast();
        updatePlayerBar();

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }

        showTab(favorites.all().isEmpty() ? TAB_ITALY : TAB_FAV);
    }

    // ---------------------------------------------------------------- schede

    private void showTab(int t) {
        tab = t;
        requestId++;
        styleTab(tabFav, t == TAB_FAV);
        styleTab(tabItaly, t == TAB_ITALY);
        styleTab(tabSearch, t == TAB_SEARCH);
        searchBox.setVisibility(t == TAB_SEARCH ? View.VISIBLE : View.GONE);
        if (t != TAB_SEARCH) hideKeyboard();

        if (t == TAB_FAV) {
            showList(favorites.all(), getString(R.string.empty_favorites), false);
        } else if (t == TAB_ITALY) {
            if (italyCache != null) {
                showList(italyCache, getString(R.string.no_results), false);
            } else {
                load(RadioApi::topItaly, res -> italyCache = res);
            }
        } else {
            if (searchResults != null) {
                showList(searchResults, getString(R.string.no_results), false);
            } else {
                showList(new ArrayList<>(), getString(R.string.empty_search), false);
                searchInput.requestFocus();
            }
        }
    }

    private void styleTab(TextView v, boolean on) {
        v.setBackgroundResource(on ? R.drawable.bg_tab_on : R.drawable.bg_tab_off);
        v.setTextColor(getColor(on ? R.color.bg : R.color.text));
    }

    private void doSearch() {
        String q = searchInput.getText().toString().trim();
        if (q.isEmpty()) return;
        hideKeyboard();
        boolean it = onlyItaly.isChecked();
        load(() -> RadioApi.search(q, it), res -> searchResults = res);
    }

    private interface Loader {
        List<Station> run() throws Exception;
    }

    private interface Saver {
        void save(List<Station> res);
    }

    private void load(Loader loader, Saver saver) {
        int myId = ++requestId;
        int myTab = tab;
        adapter.setItems(new ArrayList<>());
        emptyBox.setVisibility(View.GONE);
        progress.setVisibility(View.VISIBLE);
        io.execute(() -> {
            List<Station> res = null;
            try {
                res = loader.run();
            } catch (Exception ignored) {
            }
            List<Station> finalRes = res;
            main.post(() -> {
                if (isDestroyed() || myId != requestId || myTab != tab) return;
                progress.setVisibility(View.GONE);
                if (finalRes == null) {
                    showList(new ArrayList<>(), getString(R.string.network_error), true);
                } else {
                    saver.save(finalRes);
                    showList(finalRes, getString(R.string.no_results), false);
                }
            });
        });
    }

    private void showList(List<Station> items, String emptyMsg, boolean showRetry) {
        progress.setVisibility(View.GONE);
        adapter.setItems(items);
        emptyBox.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        emptyText.setText(emptyMsg);
        retryButton.setVisibility(showRetry ? View.VISIBLE : View.GONE);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
    }

    @Override
    public void onStationClicked(Station s) {
        play(s);
    }

    @Override
    public void onStarClicked(Station s) {
        boolean added = favorites.toggle(s);
        Toast.makeText(this, added ? "Aggiunta ai preferiti" : "Tolta dai preferiti",
                Toast.LENGTH_SHORT).show();
        if (tab == TAB_FAV) {
            showList(favorites.all(), getString(R.string.empty_favorites), false);
        } else {
            adapter.notifyDataSetChanged();
        }
        updatePlayerBar();
    }

    // ---------------------------------------------------------------- player

    @Override
    protected void onStart() {
        super.onStart();
        SessionToken token = new SessionToken(this, new ComponentName(this, PlaybackService.class));
        controllerFuture = new MediaController.Builder(this, token).buildAsync();
        controllerFuture.addListener(() -> {
            try {
                controller = controllerFuture.get();
            } catch (Exception e) {
                return;
            }
            controller.addListener(playerListener);
            MediaItem item = controller.getCurrentMediaItem();
            if (item != null && current != null && !item.mediaId.equals(current.id)) {
                // Il servizio sta suonando un'altra radio: allineo la barra.
                Station last = favorites.getLast();
                if (last != null) current = last;
            }
            if (pending != null) {
                Station p = pending;
                pending = null;
                play(p);
            }
            updatePlayerBar();
        }, ContextCompat.getMainExecutor(this));
    }

    @Override
    protected void onStop() {
        if (controller != null) controller.removeListener(playerListener);
        if (controllerFuture != null) MediaController.releaseFuture(controllerFuture);
        controller = null;
        super.onStop();
    }

    @Override
    protected void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    private void play(Station s) {
        current = s;
        favorites.setLast(s);
        updatePlayerBar();
        if (controller == null) {
            pending = s;
            return;
        }
        MediaMetadata.Builder meta = new MediaMetadata.Builder()
                .setTitle(s.name)
                .setStation(s.name)
                .setArtist(s.subtitle())
                .setIsPlayable(true)
                .setIsBrowsable(false);
        if (s.favicon != null && !s.favicon.isEmpty()) {
            meta.setArtworkUri(Uri.parse(s.favicon));
        }
        MediaItem item = new MediaItem.Builder()
                .setMediaId(s.id)
                .setUri(s.url)
                .setMediaMetadata(meta.build())
                .build();
        controller.setMediaItem(item);
        controller.prepare();
        controller.play();
    }

    private void togglePlay() {
        if (current == null) {
            // Nessuna radio scelta: parto con la prima della lista.
            if (adapter.getCount() > 0) {
                play(adapter.getItem(0));
            } else {
                Toast.makeText(this, R.string.nothing_playing, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (controller == null) {
            pending = current;
            return;
        }
        MediaItem item = controller.getCurrentMediaItem();
        boolean sameStation = item != null && item.mediaId.equals(current.id);
        if (sameStation && controller.getPlayWhenReady()) {
            controller.pause();
        } else if (sameStation && controller.getPlaybackState() != Player.STATE_IDLE
                && controller.getPlaybackState() != Player.STATE_ENDED) {
            // Radio in diretta: dopo una pausa riparto dal "live", non da dove mi ero fermato.
            controller.seekToDefaultPosition();
            controller.play();
        } else {
            play(current);
        }
    }

    private final Player.Listener playerListener = new Player.Listener() {
        @Override
        public void onEvents(Player player, Player.Events events) {
            updatePlayerBar();
        }

        @Override
        public void onPlayerError(PlaybackException error) {
            Toast.makeText(MainActivity.this, R.string.station_error, Toast.LENGTH_LONG).show();
        }
    };

    private void updatePlayerBar() {
        if (current == null) {
            playerName.setText(R.string.nothing_playing);
            playerStatus.setText("");
            playerLogo.setImageResource(R.drawable.ic_radio);
            playerStar.setVisibility(View.INVISIBLE);
            playerPlay.setImageResource(R.drawable.ic_play);
            adapter.setPlayingId(null);
            return;
        }
        playerName.setText(current.name);
        if (!current.favicon.equals(playerLogo.getTag())) {
            ImageLoader.load(current.favicon, playerLogo);
        }
        playerStar.setVisibility(View.VISIBLE);
        playerStar.setImageResource(favorites.contains(current) ? R.drawable.ic_star : R.drawable.ic_star_border);

        boolean active = false;
        String status = getString(R.string.status_paused);
        if (controller != null) {
            MediaItem item = controller.getCurrentMediaItem();
            if (item != null && item.mediaId.equals(current.id)) {
                boolean wantsPlay = controller.getPlayWhenReady();
                int state = controller.getPlaybackState();
                if (controller.getPlayerError() != null) {
                    status = getString(R.string.station_error);
                } else if (wantsPlay && state == Player.STATE_BUFFERING) {
                    status = getString(R.string.status_loading);
                    active = true;
                } else if (wantsPlay && state == Player.STATE_READY) {
                    active = true;
                    // Titolo del brano trasmesso dalla radio (se lo manda).
                    CharSequence title = controller.getMediaMetadata().title;
                    if (title != null && title.length() > 0
                            && !title.toString().equals(current.name)) {
                        status = "♪ " + title;
                    } else {
                        status = getString(R.string.status_live);
                    }
                }
            }
        }
        playerStatus.setText(status);
        playerStatus.setSelected(true); // fa scorrere i titoli lunghi
        playerPlay.setImageResource(active ? R.drawable.ic_pause : R.drawable.ic_play);
        adapter.setPlayingId(active ? current.id : null);
    }
}
