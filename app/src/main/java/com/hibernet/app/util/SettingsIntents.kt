package com.hibernet.app.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Kumpulan intent menuju halaman Settings Android yang relevan.
 * Semua memakai API publik dan selalu punya fallback agar tidak crash di berbagai firmware
 * (termasuk One UI Samsung yang kadang menata ulang nama activity Settings).
 */
object SettingsIntents {

    private const val FLAG = Intent.FLAG_ACTIVITY_NEW_TASK

    /** Buka halaman tethering/hotspot. Coba TetherSettings langsung, lalu Wireless Settings, lalu panel internet. */
    fun openTetherSettings(context: Context): Boolean {
        val candidates = mutableListOf<Intent>()
        try {
            candidates.add(Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"))
        } catch (t: Throwable) {
            // component name tidak valid di beberapa firmware - lewati
        }
        candidates.add(Intent(Settings.ACTION_WIRELESS_SETTINGS))
        for (base in candidates) {
            try {
                context.startActivity(Intent(base).addFlags(FLAG))
                return true
            } catch (t: Throwable) {
                // coba kandidat berikutnya
            }
        }
        return openInternetPanel(context)
    }

    /** Panel internet Android 10 (Settings.Panel) - berisi toggler Wi-Fi / data. */
    fun openInternetPanel(context: Context): Boolean {
        return try {
            context.startActivity(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY).addFlags(FLAG))
            true
        } catch (t: Throwable) {
            false
        }
    }

    /** Halaman pengaturan mobile network (untuk menyalakan mobile data secara manual). */
    fun openMobileDataSettings(context: Context): Boolean {
        return try {
            context.startActivity(Intent(Settings.ACTION_NETWORK_OPERATOR_SETTINGS).addFlags(FLAG))
            true
        } catch (t: Throwable) {
            openInternetPanel(context)
        }
    }

    /** Halaman Battery Saver resmi (panel khusus Settings.Panel.ACTION_BATTERY_SAVER tidak ada di API publik). */
    fun openBatterySaverPanel(context: Context): Boolean {
        return try {
            context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(FLAG))
            true
        } catch (t: Throwable) {
            false
        }
    }

    fun openBluetoothSettings(context: Context): Boolean {
        return try {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(FLAG))
            true
        } catch (t: Throwable) {
            false
        }
    }

    fun openAppNotificationSettings(context: Context): Boolean {
        return try {
            val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .addFlags(FLAG)
            context.startActivity(i)
            true
        } catch (t: Throwable) {
            openAppDetails(context)
        }
    }

    fun openAppDetails(context: Context): Boolean {
        return try {
            context.startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(FLAG)
            )
            true
        } catch (t: Throwable) {
            false
        }
    }

    /** Minta pengecualian battery optimization (hanya boleh dari Activity, diinisiasi pengguna). */
    fun requestIgnoreBatteryOptimizations(activity: Activity): Boolean {
        return try {
            val i = Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:${activity.packageName}")
            )
            activity.startActivity(i)
            true
        } catch (t: Throwable) {
            false
        }
    }
}
