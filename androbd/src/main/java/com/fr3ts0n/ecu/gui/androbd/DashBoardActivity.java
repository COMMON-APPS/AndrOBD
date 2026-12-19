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
		int columns = Math.max(1, (int) (metrics.widthPixels / (metrics.density * 168)));
		gridLayoutManager.setSpanCount(Math.max(1, Math.min(positions.length, columns)));

		adapter.clear();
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
		adapter.setOnItemLongClickListener(this);

		/* get PIDs to be shown */
		positions = getIntent().getIntArrayExtra(POSITIONS);
	}

	/**
	 * Handle destroy of the Activity
	 */
	@Override
	protected void onDestroy()
	{
		// reset PID limiting
		ObdProt.resetFixedPid();
		adapter.clear();
		// allow sleeping again
		wakeLock.release();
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
		adapter.clear();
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
