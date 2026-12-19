package com.fr3ts0n.ecu.gui.androbd;

import android.content.SharedPreferences;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;
import androidx.appcompat.widget.SearchView;
import com.fr3ts0n.ecu.EcuDataPv;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.*;

final class SensorBrowser {
    private final ObdItemAdapter adapter;
    private final SharedPreferences prefs;
    private final ListView list;
    private final TextView empty;
    private final Set<String> favorites;
    private final Set<Integer> collapsed = new HashSet<>();
    private final ArrayList<EcuDataPv> source = new ArrayList<>();
    private final int[] groups = {R.string.engine_group, R.string.fuel_group, R.string.monitor_group, R.string.other_group};
    private String query = "";
    private boolean pinned;
    private boolean selecting;
    private boolean filtering;
    private boolean active;

    SensorBrowser(View root, ObdItemAdapter adapter, SharedPreferences prefs) {
        this.adapter = adapter;
        this.prefs = prefs;
        favorites = SessionDisplay.favorites(prefs);
        list = root.findViewById(android.R.id.list);
        empty = root.findViewById(R.id.empty_readings);
        SearchView search = root.findViewById(R.id.find_sensor);
        search.setIconifiedByDefault(false);
        search.setQueryHint(root.getContext().getString(R.string.sensor_search));
        search.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            public boolean onQueryTextSubmit(String q) { search.clearFocus(); return true; }
            public boolean onQueryTextChange(String q) {
                query = q.trim().toLowerCase(Locale.ROOT);
                refresh();
                return true;
            }
        });
        ImageButton filter = root.findViewById(R.id.sensor_filter);
        filter.setOnClickListener(v -> {
            pinned = !pinned;
            filter.setImageResource(pinned ? R.drawable.star_on : R.drawable.star_off);
            filter.setSelected(pinned);
            filter.setContentDescription(v.getContext().getString(pinned ? R.string.all_sensors : R.string.favorites));
            refresh();
        });
        root.findViewById(R.id.select_sensors).setOnClickListener(v -> {
            if (adapter.isEmpty()) return;
            String[] labels = new String[adapter.getCount()];
            boolean[] checked = new boolean[labels.length];
            for (int i = 0; i < labels.length; i++) {
                EcuDataPv pv = item(i);
                labels[i] = String.valueOf(pv.get(EcuDataPv.FID_DESCRIPT));
                checked[i] = list.isItemChecked(i);
            }
            new MaterialAlertDialogBuilder(v.getContext()).setTitle(R.string.choose)
                .setMultiChoiceItems(labels, checked, (d,i,on) -> checked[i] = on)
                .setPositiveButton(android.R.string.ok, (d,i) -> {
                    for (int j = 0; j < Math.min(adapter.getCount(), checked.length); j++)
                        if (checked[j]) list.setItemChecked(j, true);
                }).setNegativeButton(android.R.string.cancel, null).show();
        });
    }

    void activate(boolean enabled) {
        active = enabled;
        selecting = false;
        if (!enabled) source.clear();
    }

    void showAll() {
        if (selecting) return;
        pinned = false;
        collapsed.clear();
        View screen = (View) list.getParent();
        ImageButton filter = screen.findViewById(R.id.sensor_filter);
        filter.setImageResource(R.drawable.star_off);
        filter.setSelected(false);
        filter.setContentDescription(screen.getContext().getString(R.string.favorites));
        ((SearchView) screen.findViewById(R.id.find_sensor)).setQuery("", false);
        refresh();
    }

    void selectedOnly() { selecting = true; }

    void changed() {
        if (!active || filtering || selecting) return;
        source.clear();
        for (int i = 0; i < adapter.getCount(); i++) source.add(item(i));
        refresh();
    }

    private EcuDataPv item(int pos) { return (EcuDataPv) adapter.getItem(pos); }

    private int group(EcuDataPv pv) {
        int pid = pv.getAsInt(EcuDataPv.FID_PID);
        if (pid == 1 || pid == 65) return groups[2];
        if (pid >= 6 && pid <= 11 || pid == 16 || pid >= 20 && pid <= 27) return groups[1];
        if (pid >= 4 && pid <= 19 || pid == 31 || pid == 92) return groups[0];
        return groups[3];
    }

    private void refresh() {
        if (!active || selecting || list.getCheckedItemCount() > 0) return;
        ArrayList<EcuDataPv> results = new ArrayList<>();
        for (int group : groups) {
            for (EcuDataPv pv : source) {
                if (group(pv) != group || pinned && !favorites.contains(SessionDisplay.key(pv))) continue;
                if (!String.valueOf(pv.get(EcuDataPv.FID_DESCRIPT)).toLowerCase(Locale.ROOT).contains(query)) continue;
                results.add(pv);
                if (collapsed.contains(group) && query.isEmpty()) break;
            }
        }
        empty.setText(pinned ? R.string.empty_favorites : query.isEmpty() ? R.string.empty_readings : R.string.empty_filter);
        filtering = true;
        try { adapter.replaceVisible(results); } finally { filtering = false; }
    }

    void bind(View row, int pos, EcuDataPv pv) {
        int group = group(pv);
        boolean folded = collapsed.contains(group) && query.isEmpty() && !selecting;
        TextView title = row.findViewById(R.id.group_title);
        title.setVisibility(!selecting && (pos == 0 || group(item(pos - 1)) != group) ? View.VISIBLE : View.GONE);
        title.setText(group);
        title.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, folded ? R.drawable.chevron_down : R.drawable.chevron_up, 0);
        title.setOnClickListener(v -> {
            if (!collapsed.remove(group)) collapsed.add(group);
            refresh();
        });
        View body = row.findViewById(R.id.sensor_body);
        body.setVisibility(folded ? View.GONE : View.VISIBLE);
        int inset = Math.round((prefs.getBoolean("compact", false) ? 2 : 10) * row.getResources().getDisplayMetrics().density);
        body.setPaddingRelative(body.getPaddingStart(), inset, body.getPaddingEnd(), inset);
        ImageButton star = row.findViewById(R.id.favorite);
        String key = SessionDisplay.key(pv);
        boolean on = favorites.contains(key);
        star.setImageResource(on ? R.drawable.star_on : R.drawable.star_off);
        star.setSelected(on);
        star.setContentDescription(row.getContext().getString(on ? R.string.unpin_sensor : R.string.pin_sensor, pv.get(EcuDataPv.FID_DESCRIPT)));
        star.setOnClickListener(v -> {
            if (!favorites.remove(key)) favorites.add(key);
            prefs.edit().putStringSet("favorites", new HashSet<>(favorites)).apply();
            if (pinned) refresh(); else adapter.notifyDataSetChanged();
        });
    }
}
