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

import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.fr3ts0n.androbd.plugin.mgr.PluginManager;
import com.fr3ts0n.ecu.Conversion;
import com.fr3ts0n.ecu.EcuDataItem;
import com.fr3ts0n.ecu.EcuDataPv;
import com.fr3ts0n.pvs.IndexedProcessVar;
import com.fr3ts0n.pvs.PvChangeEvent;
import com.fr3ts0n.pvs.PvChangeListener;
import com.fr3ts0n.pvs.PvList;

import org.achartengine.model.XYSeries;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

/**
 * Adapter for OBD data items (PVs)
 *
 * @author erwin
 */
class ObdItemAdapter extends ArrayAdapter<Object>
        implements PvChangeListener
{
    /**
     * ViewHolder class for efficient view recycling
     * Improves ListView performance significantly
     */
    private static class ViewHolder {
        TextView tvDescr;
        TextView tvValue;
        TextView tvUnits;
        TextView flags;
        ProgressBar progressBar;
        
        ViewHolder(View convertView) {
            tvDescr = convertView.findViewById(R.id.obd_label);
            tvValue = convertView.findViewById(R.id.obd_value);
            flags = convertView.findViewById(R.id.status_lines);
            tvUnits = convertView.findViewById(R.id.obd_units);
            progressBar = convertView.findViewById(R.id.bar);
        }
    }
    
    SensorBrowser browser;
    private final java.util.Map<IndexedProcessVar, Long> updates =
            java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    long lastUpdate(EcuDataPv pv) {
        Long time = updates.get(pv);
        return time == null ? 0 : time;
    }

    void resetTimes() { updates.clear(); }

    void replaceVisible(Collection<EcuDataPv> rows) {
        setNotifyOnChange(false);
        super.clear();
        super.addAll(rows);
        notifyDataSetChanged();
    }

    static String formatValue(EcuDataPv pv) {
        Object value = pv.get(EcuDataPv.FID_VALUE);
        if (value == null) return "—";
        Object conversions = pv.get(EcuDataPv.FID_CNVID);
        if (value instanceof Number n && conversions instanceof Conversion[] table
                && table.length > EcuDataItem.cnvSystem && table[EcuDataItem.cnvSystem] != null) {
            try {
                return table[EcuDataItem.cnvSystem].physToPhysFmtString(n, (String) pv.get(EcuDataPv.FID_FORMAT));
            } catch (RuntimeException ignored) {
                // Custom conversion tables may omit a format.
            }
        }
        return value.toString();
    }

    void refreshVisible(android.widget.ListView list) {
        for (int i = 0; i < list.getChildCount(); i++) {
            int position = list.getFirstVisiblePosition() + i;
            if (position < 0 || position >= getCount()) continue;
            if (list.getChildAt(i).getTag() instanceof ViewHolder holder && getItem(position) instanceof EcuDataPv pv)
                updateReading(holder, pv);
        }
    }

    private void updateReading(ViewHolder holder, EcuDataPv pv) {
        Object value = pv.get(EcuDataPv.FID_VALUE);
        String formatted = formatValue(pv);
        String units = pv.getUnits();
        boolean multiline = SensorStatus.isBitmap(formatted);
        if (holder.flags != null) {
            holder.flags.setVisibility(multiline ? View.VISIBLE : View.GONE);
            holder.tvValue.setVisibility(multiline ? View.GONE : View.VISIBLE);
            if (multiline && !formatted.equals(holder.flags.getTag())) {
                holder.flags.setTag(formatted);
                holder.flags.setText(SensorStatus.describe(formatted, getContext()));
            }
        } else if (multiline) {
            formatted = SensorStatus.describe(formatted, getContext());
        }
        long timestamp = lastUpdate(pv);
        boolean stale = allowDataUpdates && timestamp > 0 && System.currentTimeMillis() - timestamp > 15000;
        if (stale) units = getContext().getString(R.string.stale_reading) + " · " + units;
        if (!android.text.TextUtils.equals(holder.tvValue.getText(), formatted)) holder.tvValue.setText(formatted);
        if (!android.text.TextUtils.equals(holder.tvUnits.getText(), units)) holder.tvUnits.setText(units);
        holder.tvUnits.setVisibility(android.text.TextUtils.isEmpty(units) ? View.GONE : View.VISIBLE);
        int color = getContext().getColor(stale || value == null ? R.color.muted : R.color.ink);
        if (holder.tvValue.getCurrentTextColor() != color) holder.tvValue.setTextColor(color);
        if (pv.get(EcuDataPv.FID_MIN) instanceof Number min && pv.get(EcuDataPv.FID_MAX) instanceof Number max
                && max.doubleValue() > min.doubleValue() && value instanceof Number number
                && !android.text.TextUtils.isEmpty(pv.getUnits()) && !stale && !multiline) {
            holder.progressBar.setVisibility(View.VISIBLE);
            int tint = pv.get(EcuDataPv.FID_COLOR) == null ? getContext().getColor(R.color.signal)
                    : ColorAdapter.visibleColor(getContext(), pv);
            if (holder.progressBar.getProgressTintList() == null || holder.progressBar.getProgressTintList().getDefaultColor() != tint)
                holder.progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(tint));
            holder.progressBar.setProgress((int)(100 * (number.doubleValue() - min.doubleValue()) /
                    (max.doubleValue() - min.doubleValue())));
        } else holder.progressBar.setVisibility(View.GONE);
    }

    transient PvList pvs;
    final transient LayoutInflater mInflater;
    transient static final String FID_DATA_SERIES = "SERIES";
    /**
     * allow data updates to be handled
     */
    static boolean allowDataUpdates = true;
    private final transient SharedPreferences prefs;


    public ObdItemAdapter(Context context, int resource, PvList pvs)
    {
        super(context, resource);
        prefs = PreferenceManager.getDefaultSharedPreferences(context);
        mInflater = (LayoutInflater) context
                .getSystemService(Context.LAYOUT_INFLATER_SERVICE);
        setPvList(pvs);
    }

    /**
     * set / update PV list
     *
     * @param pvs process variable list
     */
    @SuppressWarnings("unchecked")
    public synchronized void setPvList(PvList pvs)
    {
        this.pvs = pvs;
        // get set to be displayed (filtered with preferences */
        Collection<Object> filtered = getPreferredItems(pvs);
        // make it a sorted array
        Object[] pidPvs = filtered.toArray();
        Arrays.sort(pidPvs, pidSorter);

        clear();
        // add all elements
        addAll(pidPvs);
    }

    @SuppressWarnings("rawtypes")
    static final Comparator pidSorter = new Comparator()
    {
        public int compare(Object lhs, Object rhs)
        {
            // criteria 1: ID string
            int result = lhs.toString().compareTo(rhs.toString());

            // criteria 2: description
            if (result == 0)
            {
                result = String.valueOf(((IndexedProcessVar) lhs).get(EcuDataPv.FID_DESCRIPT))
                        .compareTo(String.valueOf(((IndexedProcessVar) rhs).get(EcuDataPv.FID_DESCRIPT)));
            }
            // return compare result
            return result;
        }
    };

    /**
     * get set of data items filtered with set of preferred items to be displayed
     *
     * @param pvs list of PVs to be handled
     * @return Set of filtered data items
     */
    Collection getPreferredItems(PvList pvs)
    {
        // filter PVs with preference selections
        Set<String> pidsToShow = prefs.getStringSet(SettingsActivity.KEY_DATA_ITEMS,
                                                    (Set<String>) pvs.keySet());
        return getMatchingItems(pvs, pidsToShow);
    }

    /**
     * get set of data items filtered with set of preferred items to be displayed
     *
     * @param pvs        list of PVs to be handled
     * @param pidsToShow Set of keys to be used as filter
     * @return Set of filtered data items
     */
    private Collection<Object> getMatchingItems(PvList pvs, Set<String> pidsToShow)
    {
        HashSet<Object> filtered = new HashSet<>();
        for (String key : pidsToShow)
        {
            IndexedProcessVar pv = (IndexedProcessVar) pvs.get(key);
            if (pv != null)
                filtered.add(pv);
        }
        return (filtered);
    }

    void filterPositions(int[] positions)
    {
        ArrayList<EcuDataPv> filtered = new ArrayList<>();
        for(int pos : positions)
        {
            filtered.add((EcuDataPv)getItem(pos));
        }
        clear();
        addAll(filtered);
    }

    /*
     * (non-Javadoc)
     *
     * @see android.widget.ArrayAdapter#getView(int, android.view.View,
     * android.view.ViewGroup)
     */
    @Override
    public View getView(int position, View convertView, ViewGroup parent)
    {
        ViewHolder holder;
        
        // get data PV
        EcuDataPv currPv = (EcuDataPv) getItem(position);

        if (convertView == null)
        {
            convertView = mInflater.inflate(browser == null ? R.layout.obd_item : R.layout.sensor, parent, false);
            holder = new ViewHolder(convertView);
            convertView.setTag(holder);
        } else {
            holder = (ViewHolder) convertView.getTag();
        }

        // fill view fields with data
        
        // description text
        holder.tvDescr.setText(String.valueOf(currPv.get(EcuDataPv.FID_DESCRIPT)));
        
        if (browser != null) browser.bind(convertView, position, currPv);
        updateReading(holder, currPv);
        return convertView;
    }

    /**
     * Handler for data item changes
     */
    PvChangeListener dataChangeHandler = new PvChangeListener()
    {
        @Override
        public void pvChanged(PvChangeEvent event)
        {
            // handle data item updates
            if (allowDataUpdates)
            {
                IndexedProcessVar pv = (IndexedProcessVar) event.getSource();
                updates.put(pv, System.currentTimeMillis());
                XYSeries series = (XYSeries) pv.get(FID_DATA_SERIES);
                if (series != null)
                {
                    if (event.getValue() instanceof Number)
                    {
                        series.add(event.getTime(),
                                   ((Number) event.getValue()).doubleValue());

                    }
                }

                // send update to plugin handler
                if (PluginManager.pluginHandler != null)
                {
                    PluginManager.pluginHandler.sendDataUpdate(
                            pv.get(EcuDataPv.FID_MNEMONIC).toString(),
                            event.getValue().toString());
                }
            }
        }
    };

    /**
     * Add data series to all process variables
     */
    protected synchronized void addAllDataSeries()
    {
        StringBuilder pluginStr = new StringBuilder();
        for (int pos = 0; pos < getCount(); pos++)
        {
            IndexedProcessVar pv = (IndexedProcessVar)getItem(pos);
            XYSeries series = (XYSeries) pv.get(FID_DATA_SERIES);
            if (series == null)
            {
                series = new XYSeries(String.valueOf(pv.get(EcuDataPv.FID_DESCRIPT)));
                pv.put(FID_DATA_SERIES, series);
                pv.addPvChangeListener(dataChangeHandler, PvChangeEvent.PV_MODIFIED);
            }

            // assemble data items for plugin notification
            pluginStr.append(String.format("%s;%s;%s;%s\n",
                                           pv.get(EcuDataPv.FID_MNEMONIC),
                                           pv.get(EcuDataPv.FID_DESCRIPT),
                                           String.valueOf(pv.get(EcuDataPv.FID_VALUE)),
                                           pv.get(EcuDataPv.FID_UNITS)
            ));
        }

        // notify plugins
        if (PluginManager.pluginHandler != null)
        {
            PluginManager.pluginHandler.sendDataList(pluginStr.toString());
        }
    }

    @Override
    public void addAll(Collection<?> collection)
    {
        super.addAll(collection);
        // get array sorted
        sort(pidSorter);

        if (this.getClass() == ObdItemAdapter.class)
            addAllDataSeries();

    }

    @Override
    public void pvChanged(PvChangeEvent event)
    {
        // handle data list updates
        switch (event.getType())
        {
            case PvChangeEvent.PV_ADDED:
                PvList pvList = (PvList)event.getSource();
                clear();
                addAll(pvList.values());
                break;

            case PvChangeEvent.PV_DELETED:
                remove(event.getValue());
                break;

            case PvChangeEvent.PV_CLEARED:
                clear();
                break;
        }
    }
}
