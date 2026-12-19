package com.fr3ts0n.ecu.gui.androbd;

import android.content.Context;
import android.content.res.Configuration;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ListView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.navigation.NavigationBarView;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class CockpitLayoutTest {
    @Test public void bitmapStatesKeepBothActiveAndInactiveFlags() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String expected = context.getString(R.string.flag_state, "A", context.getString(R.string.flag_set))
                + "\n" + context.getString(R.string.flag_state, "B", context.getString(R.string.flag_clear));
        assertEquals(expected, SensorStatus.describe("(*)  A\n(  )  B", context));
        assertEquals("35.4", SensorStatus.describe("35.4", context));
    }

    @Test public void screensInflateInBothThemes() {
        var instrumentation = InstrumentationRegistry.getInstrumentation();
        instrumentation.runOnMainSync(() -> {
            Context target = instrumentation.getTargetContext();
            for (int width : new int[]{360, 700})
            for (int night : new int[]{Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_YES}) {
                Configuration config = new Configuration(target.getResources().getConfiguration());
                config.screenWidthDp = width;
                config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK) | night;
                Context themed = new ContextThemeWrapper(target.createConfigurationContext(config), R.style.AppTheme);
                if (width == 700) themed.getTheme().applyStyle(R.style.StrongContrast, true);
                if (night == Configuration.UI_MODE_NIGHT_YES && width == 700) themed.getTheme().applyStyle(R.style.BlackSurface, true);
                LayoutInflater inflater = LayoutInflater.from(themed);
                View shell = inflater.inflate(R.layout.cockpit, new FrameLayout(themed), false);
                NavigationBarView navigation = shell.findViewById(R.id.navigation);
                assertEquals(5, navigation.getMenu().size());
                for (int screen : new int[]{R.layout.startup_layout, R.layout.obd_list, R.layout.content_main}) {
                    View page = inflater.inflate(screen, new FrameLayout(themed), false);
                    assertTrue(page.findViewById(android.R.id.list) instanceof ListView);
                }
                for (int layout : new int[]{R.layout.dashboard, R.layout.head_up, R.layout.obd_gauge,
                        R.layout.fault_entry, R.layout.tool_action, R.layout.snapshot_reading, R.layout.recording_entry,
                        R.layout.sensor, R.layout.tools_page, R.layout.summary, R.layout.obd_item, R.layout.device_list, R.layout.device_name, R.layout.usb_list,
                        R.layout.plugininfo, R.layout.pid_customization, R.layout.modern_progress_dialog}) {
                    FrameLayout parent = new FrameLayout(themed);
                    inflater.inflate(layout, parent, true);
                    assertNotNull(parent.getChildAt(0));
                }
            }
        });
    }
}
