package com.example.hotspotip

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import java.util.concurrent.Executor

class MainActivity : Activity() {

    private val uiExecutor = Executor { task -> runOnUiThread { task.run() } }
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var tvRootState: TextView
    private lateinit var tvStatus: TextView
    private lateinit var etSsid: EditText
    private lateinit var etPassword: EditText
    private lateinit var etGateway: EditText
    private lateinit var etPrefix: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvRootState = findViewById(R.id.tvRootState)
        tvStatus = findViewById(R.id.tvStatus)
        etSsid = findViewById(R.id.etSsid)
        etPassword = findViewById(R.id.etPassword)
        etGateway = findViewById(R.id.etGateway)
        etPrefix = findViewById(R.id.etPrefix)

        ensurePermissions()
        checkRootAsync()
        refreshStatus()

        findViewById<Button>(R.id.btnStart).setOnClickListener { onStartClick() }
        findViewById<Button>(R.id.btnStop).setOnClickListener { onStopClick() }
        findViewById<Button>(R.id.btnRefresh).setOnClickListener { onRefreshClick() }
    }

    private fun onStartClick() {
        val validation = IpValidator.validate(
            etGateway.text.toString(),
            etPrefix.text.toString()
        )
        if (!validation.ok) {
            appendStatus("✗ ${validation.message}")
            return
        }
        val config = validation.config ?: return

        appendStatus("正在开启热点…")
        HotspotManager.start(
            context = this,
            ssid = etSsid.text.toString().trim(),
            password = etPassword.text.toString().trim(),
            executor = uiExecutor
        ) { result ->
            appendStatus("${if (result.success) "✓" else "✗"} ${result.message}")
            if (!result.success) return@start

            // 热点接口创建需要一点时间，延迟后再接管 IP
            mainHandler.postDelayed({
                if (RootShell.isRootAvailable) {
                    appendStatus("正在应用自定义 IP：${config.gateway}/${config.prefix} …")
                    val shell = IpConfigurator.apply(config)
                    appendStatus(
                        "${if (shell.success) "✓ IP 配置完成" else "✗ IP 配置失败"}\n" +
                            shell.output.take(600)
                    )
                } else {
                    appendStatus(
                        "! 未 Root：热点已开启，但 IP 段仍是系统默认值。\n" +
                            "你输入的 ${config.gateway}/${config.prefix} 不会生效——" +
                            "这是安卓系统权限限制，不是本工具的问题。"
                    )
                }
            }, 3000)
        }
    }

    private fun onStopClick() {
        appendStatus("正在关闭热点…")
        HotspotManager.stop(this) { result ->
            appendStatus("${if (result.success) "✓" else "✗"} ${result.message}")
        }
    }

    private fun onRefreshClick() {
        refreshStatus()
        if (RootShell.isRootAvailable) {
            val diag = IpConfigurator.diagnose()
            appendStatus("--- 诊断信息 ---\n${diag.output.take(800)}")
        }
    }

    private fun refreshStatus() {
        val active = HotspotManager.isActive(this)
        appendStatus("热点状态：${if (active) "已开启" else "未开启"}")
    }

    private fun checkRootAsync() {
        Thread {
            val rooted = RootShell.isRootAvailable
            runOnUiThread {
                tvRootState.text = if (rooted) {
                    "Root：已获取 ✓（可真正改写热点 IP 段）"
                } else {
                    "Root：未获取 ✗（系统限制，IP 段无法改写）"
                }
            }
        }.start()
    }

    private fun ensurePermissions() {
        val needed = mutableListOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.NEARBY_DEVICES) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.NEARBY_DEVICES)
        }
        if (needed.isNotEmpty()) {
            requestPermissions(needed.toTypedArray(), 1001)
        }
    }

    private fun appendStatus(text: String) {
        val current = tvStatus.text.toString()
        val merged = if (current.isEmpty() || current == getString(R.string.status_ready)) {
            text
        } else {
            "$current\n$text"
        }
        val lines = merged.lines()
        tvStatus.text = if (lines.size > 60) lines.takeLast(60).joinToString("\n") else merged
    }
}
