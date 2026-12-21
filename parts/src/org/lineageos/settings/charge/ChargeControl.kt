/*
 * SPDX-FileCopyrightText: 2026 BluedMC-Amethyst
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.charge

import android.content.Context
import android.util.Log
import androidx.preference.PreferenceManager
import org.lineageos.settings.chargelimit.ChargeLimitUtils
import org.lineageos.settings.utils.FileUtils

/**
 * Holds the battery at a level through the charger firmware's charge
 * control (qti_battery_charger BC_CHG_CTRL_LIMIT_EN). charge_control_en
 * only arms it; the firmware stops charging once the battery reaches
 * charge_control_end_threshold and keeps powering the phone from USB, then
 * resumes below charge_control_start_threshold.
 *
 * Bypass charging holds the level the battery had when it was turned on or
 * the charger was plugged in; the charge limit holds its configured level.
 * When both are on, the lower one wins.
 */
object ChargeControl {
    private const val TAG = "ChargeControl"

    const val INPUT_SUSPEND_NODE = "/sys/class/qcom-battery/input_suspend"
    const val CONTROL_EN_NODE = "/sys/class/qcom-battery/charge_control_en"
    const val START_NODE = "/sys/class/power_supply/battery/charge_control_start_threshold"
    const val END_NODE = "/sys/class/power_supply/battery/charge_control_end_threshold"
    private const val CAPACITY_NODE = "/sys/class/power_supply/battery/capacity"

    // Limits enforced by qti_battery_charger.
    const val END_MIN = 55
    private const val END_MAX = 100
    private const val START_MIN = 50
    private const val START_MAX = 95

    private const val PREF_BYPASS_TARGET = "bypass_charge_target"

    fun isSupported(): Boolean =
        FileUtils.isFileWritable(CONTROL_EN_NODE) &&
            FileUtils.isFileWritable(START_NODE) &&
            FileUtils.isFileWritable(END_NODE)

    /** Remembers the current battery level as the level bypass charging holds. */
    fun captureBypassTarget(context: Context) {
        val capacity = FileUtils.readOneLine(CAPACITY_NODE)?.trim()?.toIntOrNull() ?: return
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putInt(PREF_BYPASS_TARGET, capacity.coerceIn(END_MIN, END_MAX))
            .apply()
    }

    /** Applies the bypass and charge limit settings to the charger. */
    fun apply(context: Context) {
        // Older builds paused charging by cutting USB input; undo that.
        if (FileUtils.readOneLine(INPUT_SUSPEND_NODE)?.trim() == "1") {
            FileUtils.writeLine(INPUT_SUSPEND_NODE, "0")
        }

        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val bypass = prefs.getBoolean(ChargeUtils.PREF_BYPASS_CHARGE, false)
        val limitEnabled = prefs.getBoolean(ChargeLimitUtils.PREF_ENABLED, false)

        var end = END_MAX
        var hysteresis = ChargeLimitUtils.HYSTERESIS
        if (limitEnabled) {
            end = prefs.getInt(ChargeLimitUtils.PREF_LIMIT, ChargeLimitUtils.DEFAULT_LIMIT)
        }
        if (bypass) {
            val target = prefs.getInt(PREF_BYPASS_TARGET, END_MAX)
            if (target <= end) {
                end = target
                hysteresis = 1
            }
        }
        end = end.coerceIn(END_MIN, END_MAX)

        if (end >= END_MAX) {
            release()
            return
        }

        // The driver ignores thresholds until charge control is enabled, and
        // derives the resume level from the end threshold, so write in order.
        val ok = FileUtils.writeLine(CONTROL_EN_NODE, "1") &&
            FileUtils.writeLine(END_NODE, end.toString()) &&
            FileUtils.writeLine(START_NODE, (end - hysteresis).coerceIn(START_MIN, START_MAX).toString())
        if (!ok) Log.e(TAG, "Failed to hold the battery at $end%")
    }

    private fun release() {
        if (FileUtils.readOneLine(CONTROL_EN_NODE)?.trim() != "1") return
        // Reset the thresholds while charge control is still enabled, since
        // the driver drops threshold writes once it is off.
        FileUtils.writeLine(END_NODE, END_MAX.toString())
        FileUtils.writeLine(START_NODE, START_MAX.toString())
        FileUtils.writeLine(CONTROL_EN_NODE, "0")
    }
}
