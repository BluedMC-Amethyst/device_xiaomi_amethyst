/*
 * Copyright (C) 2022 CannedShroud
 *           (C) 2026 BluedMC-Amethyst
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.kprofiles

import android.content.Context
import android.content.Intent
import android.os.UserHandle
import androidx.preference.PreferenceManager
import org.lineageos.settings.R
import org.lineageos.settings.utils.FileUtils

object KProfiles {
    const val INTENT_ACTION = "org.lineageos.settings.kprofiles.KPROFILE_CHANGED"
    const val KPROFILES_MODES_NODE = "/sys/kernel/kprofiles/kp_mode"
    const val KPROFILES_AUTO_KEY = "kprofiles_auto"
    const val KPROFILES_AUTO_NODE = "/sys/module/kprofiles/parameters/auto_kp"
    const val KPROFILES_MODES_KEY = "kprofiles_modes"
    const val ON = "Y"
    const val OFF = "N"

    @JvmField val IS_SUPPORTED = FileUtils.fileExists(KPROFILES_MODES_NODE)
    val AUTO_SUPPORTED: Boolean get() = FileUtils.fileExists(KPROFILES_AUTO_NODE)

    val MODES = listOf(
        "0" to R.string.kprofiles_modes_none,
        "1" to R.string.kprofiles_modes_battery,
        "2" to R.string.kprofiles_modes_balanced,
        "3" to R.string.kprofiles_modes_performance,
    )

    fun mode(): String = FileUtils.readOneLine(KPROFILES_MODES_NODE)?.trim() ?: "0"

    fun isAuto(): Boolean = FileUtils.readOneLine(KPROFILES_AUTO_NODE) == ON

    fun description(mode: String): Int = when (mode) {
        "1" -> R.string.kprofiles_modes_battery_description
        "2" -> R.string.kprofiles_modes_balanced_description
        "3" -> R.string.kprofiles_modes_performance_description
        else -> R.string.kprofiles_modes_none_description
    }

    fun setMode(context: Context, mode: String) {
        FileUtils.writeLine(KPROFILES_MODES_NODE, mode)
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putString(KPROFILES_MODES_KEY, mode).apply()
        context.sendBroadcastAsUser(
            Intent(INTENT_ACTION).setFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY), UserHandle.CURRENT
        )
    }

    fun setAuto(context: Context, enabled: Boolean) {
        FileUtils.writeLine(KPROFILES_AUTO_NODE, if (enabled) ON else OFF)
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(KPROFILES_AUTO_KEY, enabled).apply()
    }
}
