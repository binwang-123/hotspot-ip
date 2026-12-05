package com.example.hotspotip

import java.io.BufferedReader
import java.io.InputStreamReader

data class ShellResult(val success: Boolean, val output: String)

/**
 * 极简 Root Shell 封装。
 * 只用 su -c 执行单条命令，不依赖任何第三方库。
 */
object RootShell {

    /** 是否可用 Root。懒加载 + 缓存，避免反复弹授权。 */
    val isRootAvailable: Boolean by lazy {
        try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
            val out = process.inputStream.bufferedReader().use { it.readText() }
            process.waitFor()
            out.contains("uid=0")
        } catch (e: Throwable) {
            false
        }
    }

    /** 以 Root 执行一条命令。command 作为整体参数传入，不需要调用方转义。 */
    fun run(command: String): ShellResult {
        if (!isRootAvailable) return ShellResult(false, "未获得 Root 权限")
        return try {
            val process = Runtime.getRuntime().exec(arrayOf("su", "-c", command))
            val stdout = process.inputStream.bufferedReader().use(BufferedReader::readText)
            val stderr = process.errorStream.bufferedReader().use(BufferedReader::readText)
            val exit = process.waitFor()
            if (exit == 0) {
                ShellResult(true, stdout.trim().ifEmpty { "命令执行成功（无输出）" })
            } else {
                ShellResult(false, stderr.trim().ifEmpty { stdout.trim().ifEmpty { "退出码 $exit" } })
            }
        } catch (e: Throwable) {
            ShellResult(false, e.message ?: "执行失败")
        }
    }
}
