package com.example.hotspotip

import android.content.Context
import android.net.ConnectivityManager
import android.net.TetheringManager
import android.net.wifi.WifiManager
import android.os.Build
import java.util.concurrent.Executor

data class OpResult(val success: Boolean, val message: String)

/**
 * 热点开关封装：
 * - Android 12+ 走公开的 TetheringManager（第三方应用可用，系统会弹确认框）
 * - 更早版本走 WifiManager 隐藏 API 反射（多数机型可用，部分被系统限制）
 */
object HotspotManager {

    fun isActive(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val cm = context.getSystemService(ConnectivityManager::class.java)
                val tm = cm.createTetheringManager()
                if (tm.tetheredIfaces.isNotEmpty()) return true
            } catch (_: Throwable) {
            }
        }
        return try {
            val wm = context.getSystemService(WifiManager::class.java)
            (WifiManager::class.java.getMethod("isWifiApEnabled").invoke(wm) as? Boolean) == true
        } catch (_: Throwable) {
            false
        }
    }

    fun start(
        context: Context,
        ssid: String,
        password: String,
        executor: Executor,
        callback: (OpResult) -> Unit
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            startModern(context, executor, callback)
        } else {
            startLegacy(context, ssid, password, callback)
        }
    }

    private fun startModern(
        context: Context,
        executor: Executor,
        callback: (OpResult) -> Unit
    ) {
        try {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val tm = cm.createTetheringManager()
            tm.startTethering(
                TetheringManager.TETHERING_WIFI,
                executor,
                object : TetheringManager.StartTetheringCallback {
                    override fun onTetheringStarted() {
                        callback(OpResult(true, "热点已开启（系统服务）"))
                    }

                    override fun onTetheringFailed(result: Int) {
                        callback(
                            OpResult(
                                false,
                                "系统拒绝开启热点（错误码 $result）。请确认已授予定位权限、未开启 VPN，且系统热点设置中无冲突。"
                            )
                        )
                    }
                }
            )
        } catch (e: Throwable) {
            callback(OpResult(false, "startTethering 调用失败：${e.message}"))
        }
    }

    private fun startLegacy(
        context: Context,
        ssid: String,
        password: String,
        callback: (OpResult) -> Unit
    ) {
        try {
            val wm = context.getSystemService(WifiManager::class.java)
            val configClass = Class.forName("android.net.wifi.WifiConfiguration")
            val config = configClass.newInstance()

            if (ssid.isNotBlank()) {
                configClass.getField("SSID").set(config, "\"$ssid\"")
            }

            val keyMgmtClass = Class.forName("android.net.wifi.WifiConfiguration\$KeyMgmt")
            val keyMgmt = configClass.getField("allowedKeyManagement").get(config) as java.util.BitSet
            keyMgmt.clear()
            if (password.length >= 8) {
                configClass.getField("preSharedKey").set(config, "\"$password\"")
                val wpaPsk = keyMgmtClass.getField("WPA_PSK").get(null) as Int
                keyMgmt.set(wpaPsk)
            } else {
                val none = keyMgmtClass.getField("NONE").get(null) as Int
                keyMgmt.set(none)
            }

            val method = WifiManager::class.java.getMethod(
                "setWifiApEnabled", configClass, java.lang.Boolean.TYPE
            )
            val enabled = method.invoke(wm, config, true) as Boolean
            callback(
                OpResult(
                    enabled,
                    if (enabled) "热点已开启（兼容模式）" else "开启失败，请检查系统热点设置"
                )
            )
        } catch (e: Throwable) {
            callback(
                OpResult(
                    false,
                    "兼容模式开启失败：${e.javaClass.simpleName} ${e.message ?: ""}"
                )
            )
        }
    }

    fun stop(context: Context, callback: (OpResult) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                val cm = context.getSystemService(ConnectivityManager::class.java)
                val tm = cm.createTetheringManager()
                tm.stopTethering(TetheringManager.TETHERING_WIFI)
                callback(OpResult(true, "已发送关闭热点指令"))
            } catch (e: Throwable) {
                callback(OpResult(false, "关闭失败：${e.message}"))
            }
        } else {
            try {
                val wm = context.getSystemService(WifiManager::class.java)
                val configClass = Class.forName("android.net.wifi.WifiConfiguration")
                val method = WifiManager::class.java.getMethod(
                    "setWifiApEnabled", configClass, java.lang.Boolean.TYPE
                )
                method.invoke(wm, null, false)
                callback(OpResult(true, "已关闭热点（兼容模式）"))
            } catch (e: Throwable) {
                callback(OpResult(false, "关闭失败：${e.message}"))
            }
        }
    }
}
