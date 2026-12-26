package com.fr3ts0n.ecu.gui.androbd;

import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

/**
 * Presentation-only binding for the landing screen. The Activity owns the
 * existing session and OBD routes; this screen never starts a transport itself.
 */
final class HomeScreen
{
    interface Actions
    {
        void connect();
        void settings();
        void demo();
        void disconnect();
        void recordings();
        void liveData();
        void faultCodes();
        void vehicleInfo();
    }

    private final View root;
    private final Actions actions;

    HomeScreen(View root, Actions actions)
    {
        this.root = root;
        this.actions = actions;
        root.findViewById(R.id.home_settings).setOnClickListener(v -> actions.settings());
        root.findViewById(R.id.home_demo_start).setOnClickListener(v -> actions.demo());
        root.findViewById(R.id.home_recording_open).setOnClickListener(v -> actions.recordings());
        root.findViewById(R.id.home_live_data).setOnClickListener(v -> actions.liveData());
        root.findViewById(R.id.home_fault_codes).setOnClickListener(v -> actions.faultCodes());
        root.findViewById(R.id.home_vehicle_info).setOnClickListener(v -> actions.vehicleInfo());
    }

    void render(MainActivity.MODE mode, boolean configuredAdapter, boolean ready)
    {
        boolean offline = mode == MainActivity.MODE.OFFLINE;
        boolean demo = mode == MainActivity.MODE.DEMO;
        boolean vehicle = mode == MainActivity.MODE.ONLINE;
        boolean session = demo || vehicle;
        int status = offline ? R.string.ux_status_offline
                : demo ? R.string.ux_status_demo
                : vehicle ? (ready ? R.string.ux_status_ready : R.string.ux_status_connecting)
                : R.string.ux_status_recording;
        int title = offline ? R.string.ux_connect_title
                : demo ? R.string.ux_demo_session
                : vehicle ? R.string.ux_vehicle_session : R.string.ux_recording_title;
        int detail = offline ? R.string.ux_connect_detail
                : demo ? R.string.ux_demo_notice
                : vehicle ? (ready ? R.string.ux_vehicle_ready : R.string.ux_vehicle_waiting)
                : R.string.ux_recording_mode;

        TextView badge = root.findViewById(R.id.home_status);
        badge.setText(status);
        badge.setTextColor(ContextCompat.getColor(root.getContext(),
                demo ? R.color.ux_demo_foreground : R.color.ux_muted));
        GradientDrawable pill = new GradientDrawable();
        pill.setCornerRadius(24 * root.getResources().getDisplayMetrics().density);
        pill.setColor(ContextCompat.getColor(root.getContext(),
                demo ? R.color.ux_demo_background : R.color.ux_status_background));
        badge.setBackground(pill);

        setText(R.id.home_session_title, title);
        setText(R.id.home_session_detail, detail);
        TextView primary = root.findViewById(R.id.home_primary);
        primary.setText(offline ? (configuredAdapter ? R.string.ux_connect_configured : R.string.ux_connect_setup)
                : session ? R.string.disconnect : R.string.ux_recording_open);
        primary.setOnClickListener(v -> {
            if (offline)
            {
                if (configuredAdapter) actions.connect();
                else actions.settings();
            }
            else if (session) actions.disconnect();
            else actions.recordings();
        });
        visible(R.id.home_settings, offline && configuredAdapter);
        visible(R.id.home_adapter_options, offline);
        visible(R.id.home_demo_card, offline);
        visible(R.id.home_recording_card, offline);
        visible(R.id.home_diagnostics_card, session);
        visible(R.id.home_diagnostics_waiting, session && !ready);
        visible(R.id.home_diagnostics_actions, session && ready);
    }

    private void setText(int id, int resource)
    {
        ((TextView) root.findViewById(id)).setText(resource);
    }

    private void visible(int id, boolean visible)
    {
        root.findViewById(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }
}
