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

import android.annotation.SuppressLint;
import android.graphics.Paint.Align;
import android.os.Bundle;
import android.os.Handler;
import android.os.Message;
import android.os.PowerManager;
import android.os.PowerManager.WakeLock;
import android.view.Menu;
import android.view.MenuItem;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ListAdapter;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;

import com.fr3ts0n.ecu.EcuDataPv;
import com.fr3ts0n.ecu.prot.obd.ObdProt;

import org.achartengine.ChartFactory;
import org.achartengine.GraphicalView;
import org.achartengine.model.XYMultipleSeriesDataset;
import org.achartengine.model.XYSeries;
import org.achartengine.renderer.BasicStroke;
import org.achartengine.renderer.XYMultipleSeriesRenderer;
import org.achartengine.renderer.XYSeriesRenderer;

import java.util.Objects;
import java.util.TreeSet;

/**
 * <code>Activity</code> that displays the readout of one <code>Sensor</code>.
 * This <code>Activity</code> must be started with an <code>Intent</code> that
 * passes in the number of the <code>Sensor</code>(s) to display. If none is
 * passed, the first available <code>Sensor</code> is used.
 */
public class ChartActivity extends AppCompatActivity
{

	/**
	 * For passing the index number of the <code>Sensor</code> in its
	 * <code>SensorManager</code>
	 */
	public static final String POSITIONS = "POSITIONS";

	/**
	 * For passing if to do live data updates
	 */
	public static final String LIVE_UPDATE = "LIVE_UPDATE";

    /** Map to uniquely collect PID numbers */
	private final TreeSet<Integer> pidNumbers = new TreeSet<>();

	/**
	 * list of colors to be used for series
	 */
	private static final BasicStroke[] stroke =
		{
			BasicStroke.SOLID,
			BasicStroke.DASHED,
			BasicStroke.DOTTED,
		};

	/**
	 * The displaying component
	 */
	private GraphicalView chartView;

	/**
	 * Dataset of the graphing component
	 */
	private XYMultipleSeriesDataset sensorData;

	/**
	 * Renderer for actually drawing the graph
	 */
	private XYMultipleSeriesRenderer renderer;
	/** automatic hiding toolbar */
	private AutoHider toolBarHider;

	/**
	 * the wake lock to keep app communication alive
	 */
	private WakeLock wakeLock;

	/** do live updates? */
	private boolean doLiveUpdates = false;
    private XYSeries[] liveSeries;

    interface SeriesSelection { void accept(int[] positions); }

    static void chooseSeries(AppCompatActivity host, ListAdapter source, int[] positions, SeriesSelection open) {
        if (positions.length <= 2) {
            if (positions.length > 0) open.accept(positions);
            return;
        }
        String[] labels = new String[positions.length];
        boolean[] checked = new boolean[positions.length];
        checked[0] = checked[1] = true;
        for (int i = 0; i < positions.length; i++) {
            EcuDataPv pv = (EcuDataPv) source.getItem(positions[i]);
            labels[i] = String.valueOf(pv.get(EcuDataPv.FID_DESCRIPT));
        }
        var dialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(host)
                .setTitle(R.string.compare_sensors)
                .setMultiChoiceItems(labels, checked, (d, index, enabled) -> {
                    checked[index] = enabled;
                    int count = 0;
                    for (boolean selected : checked) if (selected) count++;
                    ((androidx.appcompat.app.AlertDialog)d).getButton(-1).setEnabled(count > 0 && count <= 2);
                }).setPositiveButton(R.string.chart, (d, which) -> {
                    int[] selection = new int[2];
                    int count = 0;
                    for (int i = 0; i < positions.length; i++) if (checked[i]) selection[count++] = positions[i];
                    open.accept(java.util.Arrays.copyOf(selection, count));
                }).setNegativeButton(android.R.string.cancel, null).create();
        dialog.show();
    }

    private void togglePause() {
        if (liveSeries == null) {
            liveSeries = sensorData.getSeries();
            sensorData.clear();
            for (XYSeries source : liveSeries) {
                XYSeries snapshot = new XYSeries(source.getTitle(), source.getScaleNumber());
                synchronized (source) {
                    for (int i = 0; i < source.getItemCount(); i++)
                        snapshot.add(source.getX(i), source.getY(i));
                }
                sensorData.addSeries(snapshot);
            }
        } else {
            sensorData.clear();
            for (XYSeries source : liveSeries) sensorData.addSeries(source);
            liveSeries = null;
        }
        chartView.invalidate();
    }

	private static ListAdapter mAdapter = null;

	/** data adapter as source of display data */
	public static ListAdapter getAdapter()
	{
		return mAdapter;
	}

	public static void setAdapter(ListAdapter mAdapter)
	{
		ChartActivity.mAdapter = mAdapter;
	}

	/**
	 * get stroke for an ID number preferrably unique pid number
	 * this is to get persistent coloring/lining for each id
	 * @param id id to get color for
	 * @return color for given ID
	 */
	private static BasicStroke getStroke(int id)
	{
		return stroke[(id / ColorAdapter.colors.length) % stroke.length];
	}

	@Override
	public boolean onCreateOptionsMenu(Menu menu)
	{
		getMenuInflater().inflate(R.menu.chart, menu);
        menu.findItem(R.id.pause_plot).setVisible(doLiveUpdates);
		return true;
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
		getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
		                     WindowManager.LayoutParams.FLAG_FULLSCREEN);

		// keep main display on?
		if(MainActivity.prefs.getBoolean("keep_screen_on", false))
		{
			getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
		}

		// prevent activity from falling asleep
		PowerManager powerManager = (PowerManager) getSystemService(POWER_SERVICE);
		wakeLock = Objects.requireNonNull(powerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,
			getString(R.string.app_name));
		wakeLock.acquire();

		// set up action bar
		ActionBar actionBar = getSupportActionBar();
		if (actionBar != null)
		{
			actionBar.setDisplayShowTitleEnabled(true);
		}

		setTitle(R.string.chart);

		/*
		 * get intent parameters
		 */
		doLiveUpdates = getIntent().getBooleanExtra(LIVE_UPDATE,false);
		/* get PIDs to be shown */
		int[] positions = getIntent().getIntArrayExtra(POSITIONS);

		// set up overall chart properties
		sensorData = new XYMultipleSeriesDataset();
		renderer = new XYMultipleSeriesRenderer(positions.length);
		chartView = ChartFactory.getTimeChartView(this, sensorData, renderer, "H:mm:ss");
		// set up global renderer
		float textSize = new EditText(this).getTextSize();
		renderer.setLabelsTextSize(textSize * 0.72f);
		renderer.setLegendTextSize(textSize * 0.8f);
		renderer.setAxisTitleTextSize(textSize * 0.72f);
		renderer.setApplyBackgroundColor(true);
		renderer.setBackgroundColor(getColor(R.color.panel));
		renderer.setMarginsColor(getColor(R.color.canvas));
		renderer.setAxesColor(getColor(R.color.muted));
		renderer.setLabelsColor(getColor(R.color.ink));
		renderer.setXLabelsColor(getColor(R.color.muted));
		int gutter = (int) (textSize * 1.6f);
		renderer.setMargins(new int[]{gutter, gutter, gutter * 2, gutter});
		renderer.setXTitle(getString(R.string.time));
		renderer.setXLabels(5);
		renderer.setYLabels(5);
		renderer.setGridColor(getColor(R.color.stroke));
		renderer.setShowGrid(true);
		renderer.setFitLegend(true);
		renderer.setClickEnabled(true);
        renderer.setPanEnabled(true, true);
        renderer.setZoomEnabled(true, true);
        renderer.setSelectableBuffer((int) (24 * getResources().getDisplayMetrics().density));
        chartView.setContentDescription(getString(R.string.inspect));
        chartView.setOnClickListener(v -> {
            var point = chartView.getCurrentSeriesAndPoint();
            if (point == null) return;
            var series = sensorData.getSeriesAt(point.getSeriesIndex());
            String time = java.text.DateFormat.getTimeInstance().format(new java.util.Date((long)point.getXValue()));
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                    .setTitle(series.getTitle()).setMessage(time + "   " + point.getValue() + " " + renderer.getYTitle(point.getSeriesIndex()))
                    .setPositiveButton(android.R.string.ok, null).show();
        });
		// set up chart data
		setUpChartData(positions);
		// make chart visible
		setContentView(chartView);
		ModernUiUtils.fitContent(this);
		// limit selected PIDs to selection
		MainActivity.setFixedPids(pidNumbers);
		// if auto hiding selected ...
		if(MainActivity.prefs.getBoolean(MainActivity.PREF_AUTOHIDE,false))
		{
			// get autohide timeout [s]
			int timeout = Integer.parseInt(
				MainActivity.prefs.getString(MainActivity.PREF_AUTOHIDE_DELAY,"15") );
			// auto hide toolbar
			toolBarHider = new AutoHider( this,
			                              mHandler,
			                              timeout * 1000L);
			toolBarHider.start(1000);
			// wake up on touch
			chartView.setOnTouchListener(toolBarHider);
		}
	}

	/**
	 * Handle message requests
	 */
	@SuppressLint("HandlerLeak")
    private transient final Handler mHandler = new Handler()
	{
		@Override
		public void handleMessage(Message msg)
		{

			if (msg.what == MainActivity.MESSAGE_UPDATE_VIEW) {
                if (liveSeries == null) chartView.invalidate();
                sendEmptyMessageDelayed(MainActivity.MESSAGE_UPDATE_VIEW, 1000);
            } else if (msg.what == MainActivity.MESSAGE_TOOLBAR_VISIBLE) {
				Boolean visible = (Boolean) msg.obj;
				// set action bar visibility
				ActionBar ab = getSupportActionBar();
				if (ab != null) {
					if (visible) {
						ab.show();
					} else {
						ab.hide();
					}
				}
			}
		}
	};

	/**
	 * Handle menu selections
	 *
	 * @param item selected menu item
	 * @return result of super call
	 */
	@Override
	public boolean onOptionsItemSelected(MenuItem item)
	{
		int itemId = item.getItemId();
		if (itemId == R.id.pause_plot) {
            togglePause();
            item.setTitle(liveSeries != null ? R.string.resume_chart : R.string.pause_chart);
            return true;
        }
        if (itemId == R.id.full_chart) {
			ActionBar bar = getSupportActionBar();
			if (bar != null) bar.hide();
			chartView.setOnTouchListener((v, event) -> {
				if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
					if (bar != null) bar.show();
					v.setOnTouchListener(toolBarHider);
				}
				return false;
			});
			return true;
		}
		if (itemId == R.id.share) {
			new ExportTask(this).execute(sensorData);
            return true;
		}
		return super.onOptionsItemSelected(item);
	}

	/**
	 * Handle destroy of the Activity
	 */
	@Override
	protected void onDestroy()
	{
		if(toolBarHider != null)
		{
			// cancel hiding thread
			toolBarHider.cancel();
			// forget about it
			toolBarHider = null;
		}
		ObdProt.resetFixedPid();
		// allow sleeping again
		if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
		super.onDestroy();
	}

    @Override protected void onStart() {
        super.onStart();
        if (doLiveUpdates) mHandler.sendEmptyMessage(MainActivity.MESSAGE_UPDATE_VIEW);
    }

    @Override protected void onStop() {
        mHandler.removeMessages(MainActivity.MESSAGE_UPDATE_VIEW);
        super.onStop();
    }

	/**
	 * Set up all the charting data series
	 *
	 * @param positions Positions of PIDs withn adapter
	 */
	private void setUpChartData(int[] positions)
	{
		long startTime = System.currentTimeMillis();
		int i = 0;
		EcuDataPv currPv;
		XYSeries currSeries;

		pidNumbers.clear();

		// loop through all PIDs
		for (int position : positions)
		{
			// get corresponding Process variable
			currPv = (EcuDataPv) mAdapter.getItem(position);
			if (currPv == null) continue;
			int pid = currPv.getAsInt(EcuDataPv.FID_PID);
			// add PID to unique list of PIDs
			pidNumbers.add(pid);

			// Get display color ...
			int pidColor = currPv.get(EcuDataPv.FID_COLOR) == null && i < 2
                    ? getColor(i == 0 ? R.color.signal : R.color.blue) : ColorAdapter.visibleColor(this, currPv);

			// get contained data series
			currSeries = (XYSeries) currPv.get(ObdItemAdapter.FID_DATA_SERIES);
			if (currSeries == null) continue;
			// add initial measurement to series data to ensure
			// at least one measurement is available
			if (currSeries.getItemCount() < 1)
				currSeries.add(startTime, Float.parseFloat(currPv.get(EcuDataPv.FID_VALUE).toString()));

			// set scale to display series
			currSeries.setScaleNumber(i);
			// register series to graph
			sensorData.addSeries(i, currSeries);
			/* set up series visual parameters */
			renderer.setYTitle(String.valueOf(currPv.get(EcuDataPv.FID_UNITS)), i);
			renderer.setYAxisAlign(((i % 2) == 0) ? Align.LEFT : Align.RIGHT, i);
			renderer.setYLabelsAlign(((i % 2) == 0) ? Align.LEFT : Align.RIGHT, i);
			renderer.setYLabelsColor(i, pidColor);
			/* set up new line renderer */
			XYSeriesRenderer r = new XYSeriesRenderer();
			r.setColor(pidColor);
			r.setLineWidth(2 * getResources().getDisplayMetrics().density);
			r.setStroke(getStroke(i * ColorAdapter.colors.length));
			// register line renderer
			renderer.addSeriesRenderer(i, r);
			i++;
		}
	}
}
