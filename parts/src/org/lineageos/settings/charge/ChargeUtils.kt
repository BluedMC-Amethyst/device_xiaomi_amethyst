/*
 * Copyright (C) 2025 The LineageOS Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.lineageos.settings.charge

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import android.content.Intent
import androidx.preference.PreferenceManager

class ChargeUtils(context: Context) {

    private val context = context.applicationContext
    private val sharedPrefs: SharedPreferences = PreferenceManager.getDefaultSharedPreferences(context)

    fun isBypassChargeEnabled(): Boolean {
        return try {
            sharedPrefs.getBoolean(PREF_BYPASS_CHARGE, false)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read bypass charge status", e)
            false
        }
    }

    fun enableBypassCharge(enable: Boolean) {
        try {
            sharedPrefs.edit().putBoolean(PREF_BYPASS_CHARGE, enable).commit()
            val intent = Intent(context, BypassChargeService::class.java)
            if (enable) {
                ChargeControl.captureBypassTarget(context)
                context.startService(intent)
            } else {
                context.stopService(intent)
                ChargeControl.apply(context)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to write bypass charge status", e)
        }
    }

    fun isBypassChargeSupported(): Boolean = ChargeControl.isSupported()

    companion object {
        private const val TAG = "ChargeUtils"
        const val PREF_BYPASS_CHARGE = "bypass_charge"
    }
}
