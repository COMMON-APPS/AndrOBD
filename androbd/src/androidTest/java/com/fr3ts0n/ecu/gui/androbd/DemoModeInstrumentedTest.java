package com.fr3ts0n.ecu.gui.androbd;

import android.Manifest;
import android.app.UiAutomation;
import android.content.Context;
import android.content.SharedPreferences;
import android.preference.PreferenceManager;
import android.os.SystemClock;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;

import androidx.appcompat.app.ActionBar;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.rule.GrantPermissionRule;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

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

    @Test
    public void demoPickerShowsContextAndSelectsOriginalEcuAddress()
    {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String previousMedium = prefs.getString(SettingsActivity.KEY_COMM_MEDIUM, null);
        String addressKey = "LAST_ECU_ADDRESS";
        String restoreKey = "USE_LAST_SETTINGS";
        boolean hadAddress = prefs.contains(addressKey);
        int previousAddress = prefs.getInt(addressKey, 0);
        Set<String> savedRestore = prefs.getStringSet(restoreKey, null);
        Set<String> previousRestore = savedRestore == null ? null : new HashSet<>(savedRestore);
        assertTrue(prefs.edit().putString(SettingsActivity.KEY_COMM_MEDIUM,
                String.valueOf(CommService.MEDIUM.DEMO.ordinal()))
                .putStringSet(restoreKey, Collections.emptySet()).remove(addressKey).commit());

        UiAutomation automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class))
        {
            assertNotNull("Picker has a clear title",
                    waitForText(automation, context.getString(R.string.select_ecu_addr)));
            assertNotNull("Demo picker explicitly explains the simulated connection",
                    waitForText(automation, context.getString(R.string.ecu_picker_demo_notice)));
            String detail = context.getString(R.string.ecu_picker_detail, "0x7E8",
                    context.getString(R.string.ecu_picker_protocol_can11));
            AccessibilityNodeInfo row = waitForText(automation, detail);
            assertNotNull("Exact ECM address and protocol are visible", row);
            assertNotNull("Friendly ECM name is visible",
                    waitForText(automation, context.getString(R.string.ecu_picker_engine)));

            boolean clicked = false;
            for (AccessibilityNodeInfo node = row; node != null; node = node.getParent())
            {
                if (node.isClickable() && node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                {
                    clicked = true;
                    break;
                }
            }
            assertTrue("Control-unit row is accessible and selectable", clicked);
            long deadline = SystemClock.uptimeMillis() + 5000;
            while (prefs.getInt(addressKey, -1) != 0x7E8 && SystemClock.uptimeMillis() < deadline)
            {
                SystemClock.sleep(100);
            }
            assertEquals("Selection preserves the original numerical ECU address",
                    0x7E8, prefs.getInt(addressKey, -1));

            scenario.onActivity(activity -> {
                View disconnect = activity.findViewById(R.id.disconnect);
                assertNotNull(disconnect);
                assertTrue(disconnect.performClick());
            });
        }
        finally
        {
            SharedPreferences.Editor editor = prefs.edit();
            if (previousMedium == null) editor.remove(SettingsActivity.KEY_COMM_MEDIUM);
            else editor.putString(SettingsActivity.KEY_COMM_MEDIUM, previousMedium);
            if (hadAddress) editor.putInt(addressKey, previousAddress);
            else editor.remove(addressKey);
            if (previousRestore == null) editor.remove(restoreKey);
            else editor.putStringSet(restoreKey, previousRestore);
            assertTrue(editor.commit());
        }
    }

    @Test
    public void freshHomeStartsOfflineAndOpensExplicitDemo()
    {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        String mediumKey = SettingsActivity.KEY_COMM_MEDIUM;
        String previousMedium = prefs.getString(mediumKey, null);
        String addressKey = "LAST_ECU_ADDRESS";
        String restoreKey = "USE_LAST_SETTINGS";
        boolean hadAddress = prefs.contains(addressKey);
        int previousAddress = prefs.getInt(addressKey, 0);
        Set<String> savedRestore = prefs.getStringSet(restoreKey, null);
        Set<String> previousRestore = savedRestore == null ? null : new HashSet<>(savedRestore);
        assertTrue(prefs.edit().remove(mediumKey).remove(addressKey)
                .putStringSet(restoreKey, Collections.emptySet()).commit());

        UiAutomation automation = InstrumentationRegistry.getInstrumentation().getUiAutomation();
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class))
        {
            assertNotNull("Fresh launch shows offline home",
                    waitForText(automation, context.getString(R.string.ux_status_offline)));
            scenario.onActivity(activity -> {
                assertTrue("No diagnostics before a connection",
                        !activity.findViewById(R.id.home_diagnostics_card).isShown());
                assertTrue("Explicit demo button opens the existing demo",
                        activity.findViewById(R.id.home_demo_start).performClick());
            });
            assertNotNull("Demo picker is shown",
                    waitForText(automation, context.getString(R.string.ecu_picker_demo_notice)));
            String detail = context.getString(R.string.ecu_picker_detail, "0x7E8",
                    context.getString(R.string.ecu_picker_protocol_can11));
            AccessibilityNodeInfo row = waitForText(automation, detail);
            assertNotNull(row);
            boolean clicked = false;
            for (AccessibilityNodeInfo node = row; node != null; node = node.getParent())
            {
                if (node.isClickable() && node.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                {
                    clicked = true;
                    break;
                }
            }
            assertTrue("Select demo control unit", clicked);
            assertNotNull("Demo session is labeled",
                    waitForText(automation, context.getString(R.string.ux_demo_notice)));
            assertNotNull("Read-only shortcuts available after detection",
                    waitForText(automation, context.getString(R.string.ux_live_data)));
            assertTrue("Starting demo did not overwrite adapter configuration", !prefs.contains(mediumKey));

            scenario.onActivity(activity -> {
                assertTrue(activity.findViewById(R.id.home_live_data).performClick());
                assertEquals(context.getString(R.string.obd_data),
                        String.valueOf(activity.getSupportActionBar().getTitle()));
                activity.onBackPressed();
            });
            assertNotNull("Back returns to home", waitForText(automation, context.getString(R.string.ux_demo_session)));
            scenario.onActivity(activity -> {
                assertTrue(activity.findViewById(R.id.home_primary).performClick());
            });
            assertNotNull("Disconnect returns to offline home",
                    waitForText(automation, context.getString(R.string.ux_status_offline)));
        }
        finally
        {
            SharedPreferences.Editor editor = prefs.edit();
            if (previousMedium == null) editor.remove(mediumKey);
            else editor.putString(mediumKey, previousMedium);
            if (hadAddress) editor.putInt(addressKey, previousAddress);
            else editor.remove(addressKey);
            if (previousRestore == null) editor.remove(restoreKey);
            else editor.putStringSet(restoreKey, previousRestore);
            assertTrue(editor.commit());
        }
    }

    private AccessibilityNodeInfo waitForText(UiAutomation automation, String text)
    {
        long deadline = SystemClock.uptimeMillis() + 10000;
        while (SystemClock.uptimeMillis() < deadline)
        {
            AccessibilityNodeInfo root = automation.getRootInActiveWindow();
            if (root != null)
            {
                String firstLine = text.split("\n", 2)[0];
                for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByText(firstLine))
                {
                    String actual = node.getText() == null ? "" : node.getText().toString();
                    if (node.isVisibleToUser() && normalizeText(text).equals(normalizeText(actual)))
                    {
                        return node;
                    }
                }
            }
            SystemClock.sleep(200);
        }
        return null;
    }

    private String normalizeText(String text)
    {
        return text.trim().replaceAll("\\s+", " ");
    }

}
