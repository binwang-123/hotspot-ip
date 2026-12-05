package com.example.hotspotip

/**
 * Root 环境下的热点 IP 改写。
 *
 * 原理：系统开启热点后会创建 ap0/wlan1 等虚拟接口，并启动 dnsmasq 分配 192.168.43.x。
 * 这里在热点开启后接管该接口：清掉系统分配的 IP、绑定用户指定网关、重启 dnsmasq，
 * 并同步修正 NAT 规则，使连接热点的设备落在用户定义的网段。
 *
 * 未 Root 时这些命令无法执行，App 会明确告知用户，不会假装成功。
 */
object IpConfigurator {

    /** 应用自定义 IP 段，需在热点已经开启之后调用 */
    fun apply(config: NetworkConfig): ShellResult {
        return RootShell.run(buildCommand(config))
    }

    /** 只读诊断：查看当前热点接口与 IP，不修改任何东西 */
    fun diagnose(): ShellResult {
        val cmd = """
            echo '=== 网络接口 ==='
            ip -o -4 addr show scope global
            echo '=== dnsmasq 进程 ==='
            ps -A | grep dnsmasq || echo '无 dnsmasq 进程'
            echo '=== NAT 规则 ==='
            iptables -t nat -S POSTROUTING 2>/dev/null | grep MASQUERADE || echo '无 MASQUERADE 规则'
        """.trimIndent()
        return RootShell.run(cmd)
    }

    private fun buildCommand(c: NetworkConfig): String {
        // 注意：Kotlin 三引号字符串中 $ 需写成 ${'$'}，否则会被当作字符串模板
        return """
set -e
IFACE=${'$'}(ip -o -4 addr show scope global | awk '{print ${'$'}2}' | grep -v '^wlan0${'$'}' | head -1)
[ -z "${'$'}IFACE" ] && IFACE=ap0

# 停掉系统 dnsmasq，避免它继续按默认网段分配地址
pkill -f dnsmasq 2>/dev/null || true
sleep 1

# 重新绑定接口 IP
ip -4 addr flush dev ${'$'}IFACE 2>/dev/null || true
ip -4 addr add ${c.gateway}/${c.prefix} dev ${'$'}IFACE
ip link set ${'$'}IFACE up

# 修正 NAT：去掉系统默认网段的规则，加入新网段
iptables -t nat -D POSTROUTING -s 192.168.43.0/24 -j MASQUERADE 2>/dev/null || true
iptables -t nat -C POSTROUTING -s ${c.network}/${c.prefix} -j MASQUERADE 2>/dev/null || \
iptables -t nat -A POSTROUTING -s ${c.network}/${c.prefix} -j MASQUERADE 2>/dev/null || true

# 按新网段启动 DHCP
if command -v dnsmasq >/dev/null 2>&1; then
  dnsmasq --interface=${'$'}IFACE --bind-interfaces \
    --dhcp-range=${c.dhcpStart},${c.dhcpEnd},${c.mask},12h \
    --dhcp-option=3,${c.gateway} \
    --no-resolv --server=8.8.8.8 \
    --pid-file=/data/local/tmp/hotspot_ip_dnsmasq.pid \
    || echo '注意：dnsmasq 启动失败'
else
  echo '注意：设备缺少 dnsmasq，DHCP 未启动'
fi

echo "热点接口: ${'$'}IFACE"
ip -4 addr show dev ${'$'}IFACE
        """.trimIndent()
    }
}
