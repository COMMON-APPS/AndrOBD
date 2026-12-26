package com.fr3ts0n.ecu.gui.androbd;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.view.View;

import androidx.appcompat.app.ActionBar;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.GrantPermissionRule;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Smoke-test the main Activity using the same simulated OBD connection available
 * to users. No Bluetooth, USB or physical vehicle hardware is required.
 */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 33)
public class DemoModeInstrumentedTest
{
    @Rule
    public GrantPermissionRule notificationPermission =
            GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS);

    @Test
    public void demoModeCanLaunchAndDisconnect()
    {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String previousMedium = prefs.getString(SettingsActivity.KEY_COMM_MEDIUM, null);
        assertTrue(prefs.edit().putString(SettingsActivity.KEY_COMM_MEDIUM,
                String.valueOf(CommService.MEDIUM.DEMO.ordinal())).commit());

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class))
        {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            scenario.onActivity(activity -> {
                ActionBar actionBar = activity.getSupportActionBar();
                assertNotNull("Main screen has an action bar", actionBar);
                assertEquals(MainActivity.MODE.DEMO.toString(), String.valueOf(actionBar.getSubtitle()));
                assertNotNull("Main screen contains the data list",
                        activity.findViewById(android.R.id.list));

                View disconnect = activity.findViewById(R.id.disconnect);
                assertNotNull("DEMO exposes the disconnect action", disconnect);
                assertTrue("Disconnect action handled the click", disconnect.performClick());
                assertEquals(MainActivity.MODE.OFFLINE.toString(), String.valueOf(actionBar.getSubtitle()));
            });
        }
        finally
        {
            SharedPreferences.Editor editor = prefs.edit();
            if (previousMedium == null)
            {
                editor.remove(SettingsActivity.KEY_COMM_MEDIUM);
            }
            else
            {
                editor.putString(SettingsActivity.KEY_COMM_MEDIUM, previousMedium);
            }
            assertTrue(editor.commit());
        }
    }
}
