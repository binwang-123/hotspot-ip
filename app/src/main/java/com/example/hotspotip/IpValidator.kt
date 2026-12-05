package com.example.hotspotip

/** 校验通过后的完整网络参数 */
data class NetworkConfig(
    val gateway: String,
    val prefix: Int,
    val mask: String,
    val network: String,
    val broadcast: String,
    val dhcpStart: String,
    val dhcpEnd: String
)

data class ValidationResult(
    val ok: Boolean,
    val message: String,
    val config: NetworkConfig? = null
)

/** 纯 JVM 实现，不依赖 android.net 的隐藏类 */
object IpValidator {

    fun validate(gateway: String, prefixText: String): ValidationResult {
        val gw = gateway.trim()
        if (gw.isEmpty()) return ValidationResult(false, "网关 IP 不能为空")

        val prefix = prefixText.trim().toIntOrNull()
            ?: return ValidationResult(false, "前缀长度必须是数字")
        if (prefix !in 8..29) return ValidationResult(false, "前缀长度需在 8~29 之间（热点常用 24）")

        if (!isIpv4(gw)) return ValidationResult(false, "网关 IP 格式不正确，应形如 192.168.100.1")

        val parts = gw.split(".").map { it.toInt() }
        if (parts[0] == 0 || parts[0] >= 224) {
            return ValidationResult(false, "网关 IP 首段需在 1~223 之间")
        }

        var maskValue = 0
        for (i in 0 until prefix) {
            maskValue = maskValue or (1 shl (31 - i))
        }
        val gwValue = ipToInt(gw)
        val netValue = gwValue and maskValue
        val broadcastValue = netValue or maskValue.inv()

        if (gwValue == netValue || gwValue == broadcastValue) {
            return ValidationResult(false, "网关 IP 不能是网络地址或广播地址")
        }

        val dhcpStart = intToIp(gwValue + 1)
        val dhcpEnd = intToIp(broadcastValue - 1)
        if (ipToInt(dhcpStart) > ipToInt(dhcpEnd)) {
            return ValidationResult(false, "当前网段太小，无法分配 DHCP 地址，请减小前缀长度")
        }

        return ValidationResult(
            ok = true,
            message = "校验通过",
            config = NetworkConfig(
                gateway = gw,
                prefix = prefix,
                mask = intToIp(maskValue),
                network = intToIp(netValue),
                broadcast = intToIp(broadcastValue),
                dhcpStart = dhcpStart,
                dhcpEnd = dhcpEnd
            )
        )
    }

    private fun isIpv4(ip: String): Boolean {
        val seg = ip.split(".")
        if (seg.size != 4) return false
        return seg.all { part ->
            part.isNotEmpty() && part.all { it.isDigit() } &&
                part.toIntOrNull()?.let { it in 0..255 } == true
        }
    }

    private fun ipToInt(ip: String): Int {
        val p = ip.split(".").map { it.toInt() }
        return (p[0] shl 24) or (p[1] shl 16) or (p[2] shl 8) or p[3]
    }

    private fun intToIp(value: Int): String {
        return "${(value shr 24) and 0xFF}." +
            "${(value shr 16) and 0xFF}." +
            "${(value shr 8) and 0xFF}." +
            "${value and 0xFF}"
    }
}
