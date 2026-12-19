package com.fr3ts0n.ecu.gui.androbd;

import android.content.Context;

/** Keep the protocol and exported values intact while making bit flags readable. */
final class SensorStatus {
    static boolean isBitmap(String value) {
        return value.startsWith("(*)") || value.startsWith("(  )");
    }

    static String describe(String value, Context context) {
        if (!isBitmap(value)) return value;
        StringBuilder text = new StringBuilder();
        for (String line : value.split("\n")) {
            if (text.length() > 0) text.append('\n');
            if (isBitmap(line)) {
                boolean set = line.startsWith("(*)");
                text.append(context.getString(R.string.flag_state, line.substring(set ? 3 : 4).trim(),
                        context.getString(set ? R.string.flag_set : R.string.flag_clear)));
            } else text.append(line);
        }
        return text.toString();
    }
}
