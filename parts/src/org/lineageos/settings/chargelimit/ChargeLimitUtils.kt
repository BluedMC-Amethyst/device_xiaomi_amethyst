/*
 * Copyright (C) 2026 The LineageOS Project
 *
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lineageos.settings.chargelimit

import org.lineageos.settings.charge.ChargeControl

object ChargeLimitUtils {
    const val PREF_ENABLED = "charge_limit_enabled"
    const val PREF_LIMIT = "charge_limit_percent"
    const val DEFAULT_LIMIT = 80

    /** Charging resumes once the battery falls this far below the limit. */
    const val HYSTERESIS = 2

    fun isSupported(): Boolean = ChargeControl.isSupported()
}
