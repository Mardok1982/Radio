package it.mardok.radiofm;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Lista delle stazioni con logo, nome, info e stellina preferito. */
public class StationAdapter extends BaseAdapter {

    public interface Listener {
        void onStarClicked(Station s);

        void onStationClicked(Station s);
    }

    private final Favorites favorites;
    private final Listener listener;
    private List<Station> items = new ArrayList<>();
    private String playingId;

    public StationAdapter(Favorites favorites, Listener listener) {
        this.favorites = favorites;
        this.listener = listener;
    }

    public void setItems(List<Station> list) {
        items = list;
        notifyDataSetChanged();
    }

    public void setPlayingId(String id) {
        playingId = id;
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public Station getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View v = convertView;
        Holder h;
        if (v == null) {
            v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_station, parent, false);
            h = new Holder();
            h.logo = v.findViewById(R.id.logo);
            h.name = v.findViewById(R.id.name);
            h.info = v.findViewById(R.id.info);
            h.star = v.findViewById(R.id.star);
            v.setTag(h);
        } else {
            h = (Holder) v.getTag();
        }
        Station s = items.get(position);
        h.name.setText(s.name);
        String sub = s.subtitle();
        h.info.setText(sub.isEmpty() ? "Radio" : sub);
        h.star.setImageResource(favorites.contains(s) ? R.drawable.ic_star : R.drawable.ic_star_border);
        h.star.setOnClickListener(x -> listener.onStarClicked(s));
        // Tocco su tutta la riga = ascolta la radio.
        v.setOnClickListener(x -> listener.onStationClicked(s));
        if (s.id.equals(playingId)) {
            v.setBackgroundResource(R.drawable.bg_item_playing);
        } else {
            android.util.TypedValue tv = new android.util.TypedValue();
            parent.getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
            v.setBackgroundResource(tv.resourceId);
        }
        ImageLoader.load(s.favicon, h.logo);
        return v;
    }

    private static class Holder {
        ImageView logo;
        TextView name;
        TextView info;
        ImageButton star;
    }
}
