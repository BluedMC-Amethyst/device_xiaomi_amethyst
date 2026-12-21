/*
 * SPDX-FileCopyrightText: 2026 BluedMC-Amethyst
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.hypercharge

import android.content.Context
import android.util.Log
import androidx.preference.PreferenceManager
import org.lineageos.settings.Constants
import org.lineageos.settings.utils.FileUtils

/**
 * Caps the battery charging current through the kernel's
 * constant_charge_current_max ceiling. mi_thermald drives
 * constant_charge_current from its thermal tables and puts it back to the
 * full rate when the phone is cool, so writing the limit to that node only
 * lasts until its next write. The kernel keeps the ceiling apart and sends
 * the charger the lower of the two, so thermal limits keep working under it.
 */
object HyperChargeUtils {
    private const val TAG = "HyperCharge"
    private const val NODE_CONSTANT_CHARGE_CURRENT_MAX =
        "/sys/class/power_supply/battery/constant_charge_current_max"

    fun isSupported(): Boolean = FileUtils.isFileWritable(NODE_CONSTANT_CHARGE_CURRENT_MAX)

    /** Writes the ceiling for the current settings; 0 removes it. */
    fun apply(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val enabled = prefs.getBoolean(Constants.KEY_HYPERCHARGE_STATUS, true)
        val limit = prefs.getString(Constants.KEY_HYPERCHARGE_LIMIT, Constants.CHARGE_LIMIT_120W)
            ?: Constants.CHARGE_LIMIT_120W
        val ceiling = if (enabled && limit != Constants.CHARGE_LIMIT_120W) limit else "0"
        if (!FileUtils.writeLine(NODE_CONSTANT_CHARGE_CURRENT_MAX, ceiling)) {
            Log.e(TAG, "Failed to set the charging current ceiling to $ceiling")
        }
    }
}
