/*
 * (C) Copyright 2015 by fr3ts0n <erwin.scheuch-heilig@gmx.at>
 *
 * This program is free software; you can redistribute it and/or
 * modify it under the terms of the GNU General Public License as
 * published by the Free Software Foundation; either version 2 of
 * the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 * You should have received a copy of the GNU General Public License
 * along with this program; if not, write to the Free Software
 * Foundation, Inc., 59 Temple Place, Suite 330, Boston,
 * MA 02111-1307 USA
 */

package com.fr3ts0n.ecu.gui.androbd;

import android.content.Intent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import androidx.recyclerview.widget.ItemTouchHelper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.ArrayList;
import java.util.Arrays;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Message;
import android.os.PowerManager;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.widget.ListAdapter;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.fr3ts0n.ecu.EcuDataItem;
import com.fr3ts0n.ecu.EcuDataItems;
import com.fr3ts0n.ecu.EcuDataPv;
import com.fr3ts0n.ecu.prot.obd.ObdProt;
import com.fr3ts0n.pvs.PvChangeEvent;
import com.fr3ts0n.pvs.PvChangeListener;


import java.util.HashSet;
import java.util.Objects;


/**
 * Display selected data items as dashboard
 */
public class DashBoardActivity extends AppCompatActivity
		implements PvChangeListener, ObdGaugeAdapter.OnItemLongClickListener
{
	/**
	 * For passing the index number of the <code>Sensor</code> in its
	 * <code>SensorManager</code>
	 */
	public static final String POSITIONS = "POSITIONS";
	/**
	 * For passing the resource id of the <code>dashboard display</code>
	 */
	public static final String RES_ID = "RES_ID";

	/**
	 * the wake lock to keep app communication alive
	 */
	private PowerManager.WakeLock wakeLock;
	private transient ObdGaugeAdapter adapter;
	private transient RecyclerView grid;
	private transient GridLayoutManager gridLayoutManager;

	/** Map to uniquely collect PID numbers */
	private final HashSet<Integer> pidNumbers = new HashSet<>();

	protected static final int MESSAGE_UPDATE_VIEW = 1;

	private static ListAdapter mAdapter = null;
	/** display metrics */
	private static final DisplayMetrics metrics = new DisplayMetrics();

	/** record positions to be charted */
	private transient int[] positions;

	/** data adapter as source of display data */
	public static ListAdapter getAdapter()
	{
		return mAdapter;
	}

	/**
	 * Set list adapter as data source of display
	 * @param Adapter List adapter
	 */
	public static void setAdapter(ListAdapter Adapter)
	{
		mAdapter = Adapter;
	}

	/**
	 * Handle message requests using modern Handler implementation
	 */
	protected transient final Handler mHandler = new Handler(android.os.Looper.getMainLooper())
	{
		@Override
		public void handleMessage(Message msg)
		{

			switch (msg.what)
			{
				case MESSAGE_UPDATE_VIEW:
					EcuDataPv currPv = (EcuDataPv)msg.obj;
					RecyclerView.ViewHolder holder = grid.findViewHolderForAdapterPosition(msg.arg1);
					if(holder instanceof ObdGaugeAdapter.GaugeViewHolder)
					{
						InstrumentView gauge = ((ObdGaugeAdapter.GaugeViewHolder)holder).gauge;
						if(gauge != null)
						{
							Number val = (Number)currPv.get(EcuDataPv.FID_VALUE);
							gauge.update(val, true);
						}
					}
					break;
			}
		}
	};

	/**
	 * Update scaling of dashboard items
	 *
	 * Used for:
	 * - start/resume activity
	 * - screen size / orientation change
	 */
	void updateDashboardScaling()
	{
		getWindowManager().getDefaultDisplay().getMetrics(metrics);
		adapter.layout = MainActivity.prefs.getString("instrument_layout", "mixed");
		int columns = Math.max(1, (int) (metrics.widthPixels / (metrics.density * 165)));
		gridLayoutManager.setSpanCount(Math.max(1, Math.min(positions.length, columns)));
        gridLayoutManager.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override public int getSpanSize(int position) {
                return position == 0 && !adapter.hud && !adapter.focus && "mixed".equals(adapter.layout)
                        && metrics.widthPixels < metrics.heightPixels ? gridLayoutManager.getSpanCount() : 1;
            }
        });

		detachReadings();
		pidNumbers.clear();
		for (int position : positions)
		{
			// get corresponding Process variable
			EcuDataPv currPv = (EcuDataPv) mAdapter.getItem(position);
			if (currPv != null)
			{
				pidNumbers.add(currPv.getAsInt(EcuDataPv.FID_PID));
				adapter.add(currPv);
				currPv.addPvChangeListener(this, PvChangeEvent.PV_MODIFIED);
			}
		}
		grid.setAdapter(adapter);
	}

	@Override
	public void onCreate(Bundle savedInstanceState)
	{
		// Apply locale before anything else
		SettingsActivity.applyLocale(this);

		super.onCreate(savedInstanceState);
        ModernUiUtils.theme(this);
        if (mAdapter == null || MainActivity.prefs == null || !getIntent().hasExtra(POSITIONS)) {
            finish();
            return;
        }
		// set to full screen
		getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

		// keep main display on?
		if(MainActivity.prefs.getBoolean("keep_screen_on", false))
		{
			getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		}
		// hide the action bar
		ActionBar actionBar = getSupportActionBar();
		if (actionBar != null) actionBar.hide();

		// prevent activity from falling asleep
		PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
		wakeLock = Objects.requireNonNull(powerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
			getString(R.string.app_name));
		wakeLock.acquire();

		// set the desired content screen
		int resId = getIntent().getIntExtra(RES_ID, R.layout.dashboard);
		if (resId == R.layout.head_up) {
			getDelegate().setLocalNightMode(androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES);
		}
		setContentView(resId);
		ModernUiUtils.fitContent(this);
		if (resId == R.layout.dashboard) {
			findViewById(R.id.show_hud).setOnClickListener(v -> startActivity(
					new Intent(this, DashBoardActivity.class)
							.putExtra(POSITIONS, positions).putExtra(RES_ID, R.layout.head_up)));
			findViewById(R.id.dashboard_back).setOnClickListener(v -> finish());
		}
		grid = findViewById(R.id.dashboardGrid);
		gridLayoutManager = new GridLayoutManager(this, 1);
		grid.setLayoutManager(gridLayoutManager);

		// create data adapter
		adapter = new ObdGaugeAdapter( this,
									   R.layout.obd_gauge);
		adapter.hud = resId == R.layout.head_up;
        if (adapter.hud) {
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.screenBrightness = Math.max(0.06f, MainActivity.prefs.getInt("hud_brightness", 55) / 100f);
            getWindow().setAttributes(params);
        } else {
            findViewById(R.id.edit_dashboard).setOnClickListener(v -> edit());
            findViewById(R.id.layout_mode).setOnClickListener(v -> chooseLayout());
            findViewById(R.id.focus).setOnClickListener(v -> focus(true));
            findViewById(R.id.open_chart).setOnClickListener(v -> chart());
            configureDrag();
        }
        adapter.setOnItemLongClickListener(this);

		/* get PIDs to be shown */
		positions = getIntent().getIntArrayExtra(POSITIONS);
        if (mAdapter == null || positions == null) { positions = new int[0]; finish(); }
	}

	/**
	 * Handle destroy of the Activity
	 */
	@Override
	protected void onDestroy()
	{
		// reset PID limiting
		ObdProt.resetFixedPid();
		detachReadings();
		// allow sleeping again
		if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
		super.onDestroy();
	}

	/* (non-Javadoc)
	 * @see android.app.Activity#onResume()
	 */
	@Override
	protected void onResume()
	{
		super.onResume();
		// set scaling of dashboard items
		updateDashboardScaling();
		// limit selected PIDs to selection
		MainActivity.setFixedPids(pidNumbers);
	}

	@Override
	public void onConfigurationChanged(Configuration newConfig)
	{
		super.onConfigurationChanged(newConfig);
		updateDashboardScaling();
	}

	/* (non-Javadoc)
	 * @see android.app.Activity#onPause()
	 */
	@Override
	protected void onPause()
	{
		detachReadings();
		super.onPause();
	}

	@Override
	public void pvChanged(PvChangeEvent event)
	{
		if(event.getKey().equals(EcuDataPv.FIELDS[EcuDataPv.FID_VALUE])
				&& event.getValue() instanceof Number)
		{
			int pos = adapter.getPosition((EcuDataPv)event.getSource());
			Message msg = mHandler.obtainMessage(MESSAGE_UPDATE_VIEW, pos,0, event.getSource());
			mHandler.sendMessage(msg);
		}
	}

    private void detachReadings() {
        if (adapter == null) return;
        for (int i = 0; i < adapter.getItemCount(); i++)
            adapter.getItem(i).removePvChangeListener(this);
        adapter.clear();
    }

    private void persist() {
        getIntent().putExtra(POSITIONS, positions);
        DashboardSelection.save(mAdapter, positions, MainActivity.prefs);
        updateDashboardScaling();
        MainActivity.setFixedPids(pidNumbers);
    }

    private boolean arranging;
    private ItemTouchHelper drag;
    private void configureDrag() {
        drag = new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(
                ItemTouchHelper.UP | ItemTouchHelper.DOWN | ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT, 0) {
            @Override public boolean isLongPressDragEnabled() { return arranging; }
            @Override public boolean onMove(RecyclerView parent, RecyclerView.ViewHolder a, RecyclerView.ViewHolder b) {
                int from = a.getBindingAdapterPosition(), to = b.getBindingAdapterPosition();
                if (from < 0 || to < 0) return false;
                positions = DashboardSelection.move(positions, from, to);
                adapter.move(from, to);
                return true;
            }
            @Override public void onSwiped(RecyclerView.ViewHolder holder, int direction) {}
            @Override public void clearView(RecyclerView parent, RecyclerView.ViewHolder holder) {
                super.clearView(parent, holder);
                DashboardSelection.save(mAdapter, positions, MainActivity.prefs);
                getIntent().putExtra(POSITIONS, positions);
                parent.post(() -> adapter.notifyDataSetChanged());
            }
        });
        drag.attachToRecyclerView(grid);
    }

    private void edit() {
        if (arranging) { arrange(false); return; }
        new MaterialAlertDialogBuilder(this).setTitle(R.string.edit_dashboard)
                .setItems(new String[]{getString(R.string.select_numeric), getString(R.string.reorder)},
                        (d,i) -> { if (i == 0) selectReadings(); else arrange(true); }).show();
    }

    private void arrange(boolean on) {
        arranging = on;
        findViewById(R.id.dashboard_hint).setVisibility(on ? View.VISIBLE : View.GONE);
        ((android.widget.TextView)findViewById(R.id.dashboard_hint)).setText(on ? R.string.arrange : R.string.gauge_actions);
        ((android.widget.TextView)findViewById(R.id.edit_dashboard)).setText(on ? android.R.string.ok : R.string.edit_short);
        adapter.setOnItemLongClickListener(on ? null : this);
    }

    private void selectReadings() {
        ArrayList<Integer> available = new ArrayList<>();
        ArrayList<String> names = new ArrayList<>();
        for (int i = 0; i < mAdapter.getCount(); i++) {
            EcuDataPv pv = (EcuDataPv) mAdapter.getItem(i);
            if (pv.get(EcuDataPv.FID_VALUE) instanceof Number) {
                available.add(i);
                names.add(String.valueOf(pv.get(EcuDataPv.FID_DESCRIPT)));
            }
        }
        boolean[] checked = new boolean[available.size()];
        for (int pos : positions) if (available.contains(pos)) checked[available.indexOf(pos)] = true;
        new MaterialAlertDialogBuilder(this).setTitle(R.string.select_numeric)
                .setMultiChoiceItems(names.toArray(new String[0]), checked, (d,i,on) -> checked[i] = on)
                .setPositiveButton(android.R.string.ok, (d,i) -> {
                    ArrayList<Integer> selected = new ArrayList<>();
                    for (int pos : positions)
                        if (available.contains(pos) && checked[available.indexOf(pos)]) selected.add(pos);
                    for (int j = 0; j < checked.length; j++)
                        if (checked[j] && !selected.contains(available.get(j))) selected.add(available.get(j));
                    if (selected.isEmpty()) return;
                    positions = new int[selected.size()];
                    for (int j = 0; j < positions.length; j++) positions[j] = selected.get(j);
                    persist();
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void chooseLayout() {
        new MaterialAlertDialogBuilder(this).setTitle(R.string.dashboard_mode)
                .setItems(R.array.layouts, (d,i) -> {
                    MainActivity.prefs.edit().putString("instrument_layout", getResources().getStringArray(R.array.layout_keys)[i]).apply();
                    updateDashboardScaling();
                }).show();
    }

    private void focus(boolean enabled) {
        adapter.focus = enabled;
        findViewById(R.id.dashboard_controls).setVisibility(enabled ? View.GONE : View.VISIBLE);
        findViewById(R.id.exit_focus).setVisibility(enabled ? View.VISIBLE : View.GONE);
        findViewById(R.id.exit_focus).setOnClickListener(v -> focus(false));
        updateDashboardScaling();
    }

    private void chart() {
        ChartActivity.chooseSeries(this, mAdapter, positions, this::openChart);
    }

    private void openChart(int[] selection) {
        ChartActivity.setAdapter(mAdapter);
        startActivity(new Intent(this, ChartActivity.class).putExtra(ChartActivity.POSITIONS, selection)
                .putExtra(ChartActivity.LIVE_UPDATE, ObdItemAdapter.allowDataUpdates));
    }

    void instrumentOptions(int index) {
        if (index < 0 || arranging || adapter.focus) return;
        new MaterialAlertDialogBuilder(this).setTitle(adapter.getItem(index).get(EcuDataPv.FID_DESCRIPT).toString())
                .setItems(new String[]{getString(R.string.make_primary), getString(R.string.customize_display),
                        getString(R.string.thresholds)}, (d,i) -> {
                    if (i == 0) { positions = DashboardSelection.move(positions, index, 0); persist(); }
                    else if (i == 1) onItemLongClick(index);
                    else limits(adapter.getItem(index));
                }).show();
    }

    private void limits(EcuDataPv pv) {
        String key = SessionDisplay.key(pv) + ":" + pv.getUnits();
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int space = Math.round(24 * getResources().getDisplayMetrics().density);
        form.setPadding(space, 0, space, 0);
        EditText low = field(form, R.string.low_limit, "low:" + key);
        EditText high = field(form, R.string.high_limit, "high:" + key);
        var dialog = new MaterialAlertDialogBuilder(this).setTitle(getString(R.string.thresholds) + " · " + pv.getUnits())
                .setView(form).setPositiveButton(android.R.string.ok, null).setNegativeButton(android.R.string.cancel, null).show();
        dialog.getButton(-1).setOnClickListener(v -> {
            try {
                float a = parseLimit(low, Float.NEGATIVE_INFINITY), b = parseLimit(high, Float.POSITIVE_INFINITY);
                if (a >= b) throw new NumberFormatException();
                var editor = MainActivity.prefs.edit().remove("low:" + key).remove("high:" + key);
                if (!Float.isInfinite(a)) editor.putFloat("low:" + key, a);
                if (!Float.isInfinite(b)) editor.putFloat("high:" + key, b);
                editor.apply();
                adapter.notifyDataSetChanged();
                dialog.dismiss();
            } catch (NumberFormatException e) { high.setError(getString(R.string.invalid_limit)); }
        });
    }

    private float parseLimit(EditText field, float fallback) {
        String text = field.getText().toString().trim();
        if (text.isEmpty()) return fallback;
        float value = Float.parseFloat(text.replace(',', '.'));
        if (Float.isNaN(value) || Float.isInfinite(value)) throw new NumberFormatException();
        return value;
    }

    private EditText field(LinearLayout parent, int hint, String key) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        if (MainActivity.prefs.contains(key)) field.setText(Float.toString(MainActivity.prefs.getFloat(key, 0)));
        parent.addView(field);
        return field;
    }

	@Override
	public boolean onItemLongClick(int position)
	{
		// Set data item to be customized
		EcuDataPv pv = adapter.getItem(position);
		if (pv == null) return false;
		EcuDataItem item = EcuDataItems.byMnemonic.get(pv.get(EcuDataPv.FID_MNEMONIC));
		if (item == null) return false;
		PidCustomization.item = item;

		// start customization ...
		Intent intent = new Intent(this, PidCustomization.class);
		startActivity(intent);

		return true;
	}
}
