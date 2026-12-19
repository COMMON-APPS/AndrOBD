package com.fr3ts0n.ecu.gui.androbd;

import android.content.Intent;
import android.net.Uri;
import android.text.format.Formatter;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.SearchView;
import androidx.core.content.FileProvider;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.fr3ts0n.ecu.EcuDataPv;
import com.fr3ts0n.pvs.PvList;
import org.achartengine.model.XYMultipleSeriesDataset;
import org.achartengine.model.XYSeries;

import java.io.File;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.Executor;

final class RecordingLibrary {
    private final MainActivity host;
    private final Executor executor;
    private final ArrayList<File> files = new ArrayList<>();
    private final ArrayList<File> visible = new ArrayList<>();
    private final ArrayAdapter<String> rows;
    private String query = "";
    private boolean byName;
    private AlertDialog dialog;
    private TextView empty;
    private boolean readable;

    RecordingLibrary(MainActivity host, Executor executor) {
        this.host = host;
        this.executor = executor;
        rows = new ArrayAdapter<>(host, R.layout.recording_entry, R.id.recording_name) {
            @Override public View getView(int pos, View recycled, ViewGroup parent) {
                View row = super.getView(pos, recycled, parent);
                File f = visible.get(pos);
                TextView subtitle = row.findViewById(R.id.recording_meta);
                TextView title = row.findViewById(R.id.recording_name);
                String name = f.getName();
                if (name.matches("[0-9]{4}([.][0-9]{2}){2}-[0-9]{2}([.][0-9]{2}){2}[.]obd"))
                    title.setText(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM).format(new Date(f.lastModified())));
                String extra = host.getSharedPreferences("measurements", 0).getString(f.getName(), "");
                // Earlier versions stored an English plural even for a single sensor.
                if (extra.startsWith("1 sensors · "))
                    extra = host.getResources().getQuantityString(R.plurals.saved_meta, 1, 1, extra.substring("1 sensors · ".length()));
                subtitle.setText((extra.isEmpty() ? "" : extra + " · ") + Formatter.formatShortFileSize(host, f.length()));
                return row;
            }
        };
    }

    static void describe(android.content.Context context, File file, PvList readings) {
        long start = Long.MAX_VALUE, end = 0;
        int count = 0;
        for (Object value : readings.values()) {
            if (!(value instanceof EcuDataPv pv)) continue;
            if (pv.get(ObdItemAdapter.FID_DATA_SERIES) instanceof XYSeries series && series.getItemCount() > 0) {
                count++;
                start = Math.min(start, (long) series.getMinX());
                end = Math.max(end, (long) series.getMaxX());
            }
        }
        String duration = end > start ? android.text.format.DateUtils.formatElapsedTime((end - start) / 1000) : "—";
        context.getSharedPreferences("measurements", 0).edit().putString(file.getName(),
                context.getResources().getQuantityString(R.plurals.saved_meta, count, count, duration)).apply();
    }

    void show() {
        LinearLayout content = new LinearLayout(host);
        content.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(16 * host.getResources().getDisplayMetrics().density);
        content.setPadding(inset, inset, inset, 0);
        SearchView search = new SearchView(host);
        search.setIconifiedByDefault(false);
        search.setBackgroundResource(R.drawable.panel);
        search.findViewById(androidx.appcompat.R.id.search_plate).setBackground(null);
        search.setQueryHint(host.getString(R.string.recording_search));
        search.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
            public boolean onQueryTextSubmit(String q) { search.clearFocus(); return true; }
            public boolean onQueryTextChange(String q) { query = q.toLowerCase(Locale.ROOT); refresh(); return true; }
        });
        content.addView(search);
        empty = new TextView(host);
        empty.setPadding(inset, inset, inset, inset);
        empty.setText(R.string.loading_data);
        content.addView(empty);
        ListView list = new ListView(host);
        list.setAdapter(rows);
        list.setDivider(null);
        list.setEmptyView(empty);
        list.setOnItemClickListener((parent, view, index, id) -> actions(visible.get(index)));
        content.addView(list);
        list.setPadding(0, inset / 2, 0, 0);
        dialog = new MaterialAlertDialogBuilder(host).setTitle(R.string.library_title).setView(content)
                .setNeutralButton(R.string.sort_recordings, null).setNegativeButton(android.R.string.cancel, null).show();
        dialog.getButton(-3).setOnClickListener(v -> {
            byName = !byName;
            dialog.getButton(-3).setText(byName ? R.string.sort_date : R.string.sort_recordings);
            refresh();
        });
        executor.execute(() -> {
            File dir = host.getExternalFilesDir(null);
            File[] saved = dir == null ? null : dir.listFiles(f -> f.isFile() && f.getName().toLowerCase(Locale.ROOT).endsWith(".obd"));
            host.runOnUiThread(() -> {
                if (!dialog.isShowing()) return;
                readable = saved != null;
                if (readable) Collections.addAll(files, saved);
                empty.setText(saved == null ? R.string.file_error : R.string.no_obd_files_found);
                refresh();
            });
        });
    }

    private void refresh() {
        Collections.sort(files, (a,b) -> byName ? a.getName().compareToIgnoreCase(b.getName()) : Long.compare(b.lastModified(), a.lastModified()));
        visible.clear();
        rows.setNotifyOnChange(false);
        rows.clear();
        for (File file : files) if (file.getName().toLowerCase(Locale.ROOT).contains(query)
                || DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM)
                    .format(new Date(file.lastModified())).toLowerCase(Locale.ROOT).contains(query)) {
            visible.add(file);
            rows.add(file.getName());
        }
        if (readable) empty.setText(files.isEmpty() ? R.string.no_obd_files_found : R.string.no_recording_matches);
        rows.notifyDataSetChanged();
    }

    private void actions(File file) {
        String[] options = {host.getString(R.string.load), host.getString(R.string.export_csv),
                host.getString(R.string.share), host.getString(R.string.remove_recording)};
        new MaterialAlertDialogBuilder(host).setTitle(file.getName()).setItems(options, (d,i) -> {
            Uri uri = FileProvider.getUriForFile(host, host.getPackageName() + ".provider", file);
            if (i == 0) {
                dialog.dismiss();
                host.openRecording(uri);
            } else if (i == 1) export(file);
            else if (i == 2) {
                Intent share = new Intent(Intent.ACTION_SEND).setType("application/octet-stream")
                        .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                host.startActivity(Intent.createChooser(share, host.getString(R.string.share)));
            } else new MaterialAlertDialogBuilder(host).setTitle(R.string.delete_recording).setMessage(file.getName())
                    .setPositiveButton(R.string.remove_recording, (confirm, which) -> {
                        if (file.delete()) {
                            files.remove(file);
                            host.getSharedPreferences("measurements", 0).edit().remove(file.getName()).apply();
                            refresh();
                        } else error();
                    }).setNegativeButton(android.R.string.cancel, null).show();
        }).show();
    }

    private void error() { Toast.makeText(host, R.string.file_error, Toast.LENGTH_SHORT).show(); }

    private void export(File file) {
        executor.execute(() -> {
            XYMultipleSeriesDataset data = new XYMultipleSeriesDataset();
            try (var input = new java.io.ObjectInputStream(new java.io.BufferedInputStream(new java.io.FileInputStream(file)))) {
                input.readInt();
                PvList readings = (PvList) input.readObject();
                for (Object obj : readings.values()) {
                    if (obj instanceof EcuDataPv pv && pv.get(ObdItemAdapter.FID_DATA_SERIES) instanceof XYSeries series
                            && series.getItemCount() > 0) data.addSeries(series);
                }
                describe(host, file, readings);
            } catch (Exception ex) { host.runOnUiThread(this::error); return; }
            host.runOnUiThread(() -> {
                if (host.isFinishing() || host.isDestroyed()) return;
                if (data.getSeriesCount() > 0) new ExportTask(host).execute(data);
                else Toast.makeText(host, R.string.empty_readings, Toast.LENGTH_SHORT).show();
            });
        });
    }
}
