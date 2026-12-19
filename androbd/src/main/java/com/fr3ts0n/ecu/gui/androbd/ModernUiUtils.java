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

import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import android.view.ViewGroup;
import android.widget.ListView;

/**
 * Utility class for resource optimization and modern UI practices
 * Compatible with Android 4.1+
 */
public class ModernUiUtils {
    static void theme(AppCompatActivity activity) {
        var preferences = androidx.preference.PreferenceManager.getDefaultSharedPreferences(activity);
        if ("oled".equals(preferences.getString("theme_mode", "system")))
            activity.getTheme().applyStyle(R.style.BlackSurface, true);
        if (preferences.getBoolean("contrast", false))
            activity.getTheme().applyStyle(R.style.StrongContrast, true);
    }

    /** AppCompat may lay out content beneath the bar on edge-to-edge windows. */
    static void fitContent(AppCompatActivity activity) {
        View content = activity.findViewById(android.R.id.content);
        View decor = activity.getWindow().getDecorView();
        if ("oled".equals(androidx.preference.PreferenceManager.getDefaultSharedPreferences(activity)
                .getString("theme_mode", "system"))) content.setBackgroundColor(android.graphics.Color.BLACK);
        boolean light = activity.getResources().getBoolean(R.bool.light_system_bars);
        var controller = androidx.core.view.WindowCompat.getInsetsController(activity.getWindow(), decor);
        controller.setAppearanceLightStatusBars(light);
        controller.setAppearanceLightNavigationBars(light);
        View bar = activity.findViewById(androidx.appcompat.R.id.action_bar_container);
        int[] location = new int[2];
        content.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(content);
            if (insets == null) return;
            var safe = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            int top = safe.top;
            if (bar != null && bar.isShown()) {
                bar.getLocationInWindow(location);
                top = Math.max(top, location[1] + bar.getHeight());
            }
            content.getLocationInWindow(location);
            int above = Math.max(0, top - location[1]);
            int below = Math.max(0, location[1] + content.getHeight() - decor.getHeight() + safe.bottom);
            int left = Math.max(0, safe.left - location[0]);
            int right = Math.max(0, location[0] + content.getWidth() - decor.getWidth() + safe.right);
            if (content.getPaddingTop() != above || content.getPaddingBottom() != below
                    || content.getPaddingLeft() != left || content.getPaddingRight() != right) {
                content.setPadding(left, above, right, below);
            }
        });
    }


    /**
     * Optimize ListView performance with modern techniques
     * @param listView ListView to optimize
     */
    public static void optimizeListView(ListView listView) {
        if (listView == null) return;
        
        // Enable smooth scrolling
        listView.setSmoothScrollbarEnabled(true);
        
        // Optimize scrolling performance  
        listView.setScrollingCacheEnabled(true);
        
        // Enable fast scroll for large lists
        listView.setFastScrollEnabled(true);
        
        // Optimize drawing cache
        listView.setDrawingCacheEnabled(true);
        
        // Set optimal scrollbar properties
        listView.setScrollbarFadingEnabled(true);
    }

    /**
     * Recursively cleanup view hierarchy to prevent memory leaks
     * @param view Root view to cleanup
     */
    public static void cleanupViewHierarchy(View view) {
        if (view == null) return;
        try {
            if (view instanceof ViewGroup viewGroup) {
                for (int i = 0; i < viewGroup.getChildCount(); i++) {
                    cleanupViewHierarchy(viewGroup.getChildAt(i));
                }
            }

            // Clear any background drawables to prevent memory leaks
            view.setBackground(null);

            // Clear any click listeners
            view.setOnClickListener(null);
            view.setOnTouchListener(null);
        } catch (Exception e) {
            // Ignore any errors
        }
    }

}