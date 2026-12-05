package com.example.hotspotip

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Build
import java.util.concurrent.Executor

data class OpResult(val success: Boolean, val message: String)

object HotspotManager {

    fun isActive(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                val cm = context.getSystemService(ConnectivityManager::class.java)
                val tm = cm.javaClass.getMethod("createTetheringManager").invoke(cm)
                val ifaces = tm.javaClass.getMethod("getTetheredIfaces").invoke(tm) as? Array<*>
                if (!ifaces.isNullOrEmpty()) return true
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

    fun start(context: Context, ssid: String, password: String, executor: Executor, callback: (OpResult) -> Unit) {
        if (Build.VERSION.SDK_INT >= 31 && startModern(context, executor, callback)) return
        startLegacy(context, ssid, password, callback)
    }

    private fun startModern(context: Context, executor: Executor, callback: (OpResult) -> Unit): Boolean {
        return try {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            val tm = cm.javaClass.getMethod("createTetheringManager").invoke(cm)
            val cbClass = Class.forName("android.net.TetheringManager\$StartTetheringCallback")
            val proxy = java.lang.reflect.Proxy.newProxyInstance(cbClass.classLoader, arrayOf(cbClass)) { _, method, _ ->
                when (method.name) {
                    "onTetheringStarted" -> callback(OpResult(true, "热点已开启"))
                    "onTetheringFailed" -> callback(OpResult(false, "系统拒绝开启热点，请检查定位权限与 VPN"))
                }
                null
            }
            val start = tm.javaClass.getMethod(
                "startTethering",
                Int::class.javaPrimitiveType, Executor::class.java, cbClass
            )
            start.invoke(tm, 1, executor, proxy)
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun startLegacy(context: Context, ssid: String, password: String, callback: (OpResult) -> Unit) {
        try {
            val wm = context.getSystemService(WifiManager::class.java)
            val configClass = Class.forName("android.net.wifi.WifiConfiguration")
            val config = configClass.newInstance()
            if (ssid.isNotBlank()) configClass.getField("SSID").set(config, "\"$ssid\"")
            val keyMgmtClass = Class.forName("android.net.wifi.WifiConfiguration\$KeyMgmt")
            val keyMgmt = configClass.getField("allowedKeyManagement").get(config) as java.util.BitSet
            keyMgmt.clear()
            if (password.length >= 8) {
                configClass.getField("preSharedKey").set(config, "\"$password\"")
                keyMgmt.set(keyMgmtClass.getField("WPA_PSK").get(null) as Int)
            } else {
                keyMgmt.set(keyMgmtClass.getField("NONE").get(null) as Int)
            }
            val method = WifiManager::class.java.getMethod(
                "setWifiApEnabled", configClass, java.lang.Boolean.TYPE
            )
            val enabled = method.invoke(wm, config, true) as Boolean
            callback(OpResult(enabled, if (enabled) "热点已开启（兼容模式）" else "开启失败"))
        } catch (e: Throwable) {
            callback(OpResult(false, "兼容模式开启失败：${e.javaClass.simpleName}"))
        }
    }

    fun stop(context: Context, callback: (OpResult) -> Unit) {
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                val cm = context.getSystemService(ConnectivityManager::class.java)
                val tm = cm.javaClass.getMethod("createTetheringManager").invoke(cm)
                tm.javaClass.getMethod("stopTethering", Int::class.javaPrimitiveType).invoke(tm, 1)
                callback(OpResult(true, "已发送关闭热点指令"))
                return
            } catch (_: Throwable) {
            }
        }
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
