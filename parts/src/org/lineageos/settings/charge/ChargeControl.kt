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
 * Holds the battery at a level through Xiaomi's smart_chg command, the way
 * the stock Security app's battery protection does. The command is sent once
 * with the level in the upper 16 bits; the charger firmware does the stopping
 * and resuming.
 *
 * Bypass charging holds the level the battery had when it was turned on or
 * the charger was plugged in; the charge limit holds its configured level.
 * When both are on, the lower one wins.
 */
object ChargeControl {
    private const val TAG = "ChargeControl"

    private const val SMART_CHG_NODE = "/sys/class/qcom-battery/smart_chg"
    private const val CONTROL_EN_NODE = "/sys/class/qcom-battery/charge_control_en"
    private const val INPUT_SUSPEND_NODE = "/sys/class/qcom-battery/input_suspend"
    private const val CAPACITY_NODE = "/sys/class/power_supply/battery/capacity"

    // smart_chg commands used by the stock Security app.
    private const val PROTECT_ON = 0x11
    private const val PROTECT_OFF = 0x10
    private const val NAVIGATION_OFF = 0x2

    private const val LEVEL_MIN = 50
    private const val LEVEL_MAX = 100

    private const val PREF_BYPASS_TARGET = "bypass_charge_target"

    fun isSupported(): Boolean = FileUtils.isFileWritable(SMART_CHG_NODE)

    /** Remembers the current battery level as the level bypass charging holds. */
    fun captureBypassTarget(context: Context) {
        val capacity = FileUtils.readOneLine(CAPACITY_NODE)?.trim()?.toIntOrNull() ?: return
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putInt(PREF_BYPASS_TARGET, capacity.coerceIn(LEVEL_MIN, LEVEL_MAX))
            .apply()
    }

    /**
     * Clears charging holds that can survive a warm reboot, including the
     * ones older builds set through input_suspend and charge_control_en.
     */
    fun reset() {
        for (node in arrayOf(INPUT_SUSPEND_NODE, CONTROL_EN_NODE)) {
            if (FileUtils.readOneLine(node)?.trim() == "1") FileUtils.writeLine(node, "0")
        }
        send(NAVIGATION_OFF)
        send(PROTECT_OFF)
    }

    /** Applies the bypass and charge limit settings to the charger. */
    fun apply(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        var level = LEVEL_MAX
        if (prefs.getBoolean(ChargeLimitUtils.PREF_ENABLED, false)) {
            level = prefs.getInt(ChargeLimitUtils.PREF_LIMIT, ChargeLimitUtils.DEFAULT_LIMIT)
        }
        if (prefs.getBoolean(ChargeUtils.PREF_BYPASS_CHARGE, false)) {
            level = minOf(level, prefs.getInt(PREF_BYPASS_TARGET, LEVEL_MAX))
        }
        level = level.coerceIn(LEVEL_MIN, LEVEL_MAX)

        send(if (level < LEVEL_MAX) (level shl 16) or PROTECT_ON else PROTECT_OFF)
    }

    private fun send(command: Int) {
        val value = "0x" + Integer.toHexString(command)
        if (FileUtils.writeLine(SMART_CHG_NODE, value)) {
            Log.i(TAG, "smart_chg: sent $value, reads ${FileUtils.readOneLine(SMART_CHG_NODE)}")
        } else {
            Log.e(TAG, "smart_chg: failed to send $value")
        }
    }
}
