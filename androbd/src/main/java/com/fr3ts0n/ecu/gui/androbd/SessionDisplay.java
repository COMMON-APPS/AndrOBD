package com.fr3ts0n.ecu.gui.androbd;

import android.content.Context;
import android.content.SharedPreferences;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.fr3ts0n.ecu.EcuDataPv;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;

final class SessionDisplay {
    private final ArrayList<String> readings = new ArrayList<>();
    private int codes = -1;
    private long sampledAt;

    void reset() {
        readings.clear();
        sampledAt = 0;
        codes = -1;
    }

    void report(int status) { codes = status & 255; }
    boolean lampOn() { return codes >= 0 && (codes & 128) != 0; }
    int count() { return codes < 0 ? -1 : codes & 127; }

    static String key(EcuDataPv pv) {
        return pv.get(EcuDataPv.FID_MNEMONIC) + ":" + pv;
    }

    static Set<String> favorites(SharedPreferences prefs) {
        return new HashSet<>(prefs.getStringSet("favorites", java.util.Collections.emptySet()));
    }

    void capture(ObdItemAdapter adapter, SharedPreferences prefs) {
        Set<String> pinned = favorites(prefs);
        readings.clear();
        sampledAt = 0;
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < adapter.getCount() && readings.size() < 3; i++) {
                EcuDataPv pv = (EcuDataPv) adapter.getItem(i);
                int pid = pv.getAsInt(EcuDataPv.FID_PID);
                int priority = pinned.contains(key(pv)) ? 0 : pid == 12 || pid == 5 || pid == 13 ? 1 : 2;
                if (priority != pass || pv.get(EcuDataPv.FID_VALUE) == null) continue;
                long time = adapter.lastUpdate(pv);
                if (time == 0) continue;
                sampledAt = sampledAt == 0 ? time : Math.min(sampledAt, time);
                readings.add(pv.get(EcuDataPv.FID_DESCRIPT) + "   " + ObdItemAdapter.formatValue(pv) + " " + pv.getUnits());
            }
        }
    }

    void render(MainActivity host) {
        TextView total = host.findViewById(R.id.fault_total);
        if (total == null) return;
        TextView lamp = host.findViewById(R.id.lamp_state);
        total.setText(codes < 0 ? host.getString(R.string.unknown_value) : Integer.toString(count()));
        lamp.setText(codes < 0 ? R.string.unknown_value : lampOn() ? R.string.lamp_on : R.string.lamp_off);
        total.setTextColor(host.getColor(count() > 0 ? R.color.caution : R.color.ink));
        lamp.setTextColor(host.getColor(lampOn() ? R.color.caution : R.color.ink));
        LinearLayout rows = host.findViewById(R.id.recent_values);
        if (rows == null || rows.getChildCount() != 0) return;
        if (readings.isEmpty()) addLine(rows, host.getString(R.string.no_samples), true);
        else {
            for (String line : readings) addLine(rows, line, false);
            addLine(rows, host.getString(R.string.recent_sample, host.getString(R.string.last_sample),
                    DateFormat.getTimeInstance().format(new Date(sampledAt))), true);
        }
    }

    private void addLine(LinearLayout rows, String line, boolean small) {
        Context context = rows.getContext();
        TextView text = new TextView(context);
        text.setText(line);
        text.setTextSize(small ? 14 : 16);
        text.setTextColor(context.getColor(small ? R.color.muted : R.color.ink));
        text.setPadding(0, 10, 0, 10);
        rows.addView(text);
    }
}
