package com.fr3ts0n.ecu.gui.androbd;

import android.content.SharedPreferences;
import android.widget.ListAdapter;
import com.fr3ts0n.ecu.EcuDataPv;
import java.util.ArrayList;
import java.util.Arrays;
import org.json.JSONArray;

/** Persist the identity and order of readings independently of the current list order. */
final class DashboardSelection {
    static int[] restore(ListAdapter source, SharedPreferences prefs) {
        ArrayList<Integer> available = new ArrayList<>();
        for (int i = 0; i < source.getCount(); i++)
            if (source.getItem(i) instanceof EcuDataPv pv && pv.get(EcuDataPv.FID_VALUE) instanceof Number)
                available.add(i);
        ArrayList<Integer> chosen = new ArrayList<>();
        try {
            JSONArray keys = new JSONArray(prefs.getString("dash_keys", "[]"));
            for (int k = 0; k < keys.length(); k++)
                for (int pos : available)
                    if (keys.optString(k).equals(SessionDisplay.key((EcuDataPv) source.getItem(pos)))) {
                        chosen.add(pos);
                        break;
                    }
        } catch (org.json.JSONException ignored) { /* Fall back to the supported instruments. */ }
        if (chosen.isEmpty()) {
            for (int pid : new int[]{12, 13, 5, 17, 66}) {
                for (int pos : available) {
                    if (((EcuDataPv) source.getItem(pos)).getAsInt(EcuDataPv.FID_PID) == pid) {
                        chosen.add(pos);
                        break;
                    }
                }
            }
        }
        if (chosen.isEmpty()) chosen.addAll(available.subList(0, Math.min(4, available.size())));
        int[] positions = new int[chosen.size()];
        for (int i = 0; i < positions.length; i++) positions[i] = chosen.get(i);
        return positions;
    }

    static void save(ListAdapter source, int[] positions, SharedPreferences prefs) {
        JSONArray keys = new JSONArray();
        for (int pos : positions) keys.put(SessionDisplay.key((EcuDataPv)source.getItem(pos)));
        prefs.edit().putString("dash_keys", keys.toString()).apply();
    }

    static int[] move(int[] positions, int from, int to) {
        int[] copy = Arrays.copyOf(positions, positions.length);
        if (from < to) System.arraycopy(positions, from + 1, copy, from, to - from);
        if (from > to) System.arraycopy(positions, to, copy, to + 1, from - to);
        copy[to] = positions[from];
        return copy;
    }
}
