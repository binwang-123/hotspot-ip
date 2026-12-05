# 热点 IP 设置器（Android）

一个可以开关手机热点、并尝试把热点 IP 段改成自定义值的安卓工具工程（Kotlin，零第三方依赖）。

> **重要前提，请先读：** 未 Root 的第三方应用**无法真正修改热点 IP 段**。这是安卓系统的权限限制（`OVERRIDE_WIFI_CONFIG` 等权限只对系统应用开放），不是代码问题。
> - **未 Root**：本工具可以正常开关热点、设置名称密码，但IP输入不会真正生效，App 会明确提示。
> - **已 Root**：热点开启后，工具会通过系统层命令接管热点接口、网关 IP、DHCP 网段和 NAT 规则，自定义 IP 才会真正生效。

---

## 一、环境准备

1. **JDK 17**（Android Studio 自带，无需单独安装）
2. **Android Studio**（Hedgehog 2023.1 或更新版本）
3. **Android SDK Platform 34**（首次打开工程时 Studio 会提示安装，点同意即可）

本机没有 Java / Gradle / Android SDK，因此**无法在此直接编译出 APK**。有两条路可以出包，任选其一：
- **零环境云端编译**：用 GitHub Actions（下面「二」），不用装任何软件。
- **本地编译**：自己电脑装 Android Studio（下面「三」）。

---

## 二、零环境云端编译（无需安装任何软件，推荐先试这个）

工程里已配好 `.github/workflows/build-apk.yml`，会自动装 JDK、Android SDK、Gradle 并打出 APK。

1. 注册/登录 [GitHub](https://github.com)，点右上角 `+` → `New repository`，建一个空仓库（公开私有都行）。
2. 把 `HotspotIPSetter` 整个文件夹的内容上传到这个仓库（网页上直接拖进去即可，或 `git init && git add . && git push`）。
3. 上传后进入仓库的 `Actions` 标签页，左侧点 `Build Android APK` → 右侧 `Run workflow` → 再点绿色 `Run workflow` 按钮。
4. 等 2~5 分钟跑完，点进这次运行记录，页面底部 `Artifacts` 里有 `hotspot-ip-setter-apk`，下载解压得到 `app-debug.apk`。
5. 把 APK 传到安卓手机安装（安装时选「允许未知来源」）。

> 注意：GitHub Actions 免费额度对公开仓库无限，私有仓库每月也有 2000 分钟， compilation 一次几分钟完全够用。

---

## 三、用 Android Studio 编译（本地）

1. 打开 Android Studio → `File` → `Open` → 选择本目录 `HotspotIPSetter`。
2. 等待 Gradle Sync 完成。若提示缺少 SDK Platform 34，按提示安装。
3. 顶部菜单 `Build` → `Build Bundle(s) / APK(s)` → `Build APK(s)`。
4. 编译完成后，右下角会弹出提示，点 `locate` 找到 APK：
   ```
   HotspotIPSetter/app/build/outputs/apk/debug/app-debug.apk
   ```
5. 把 APK 传到手机安装（或连上手机后点 `Run` 直接安装）。

> 若首次打开提示 `gradle-wrapper.jar` 缺失：点 ` Sync Project with Gradle Files`，Studio 会自动补齐。

---

## 四、命令行编译（可选）

需要本机有 JDK 17 并配置好 `ANDROID_HOME`：

```bash
# Windows
gradlew.bat assembleDebug

# macOS / Linux
./gradlew assembleDebug
```

产物同样在 `app/build/outputs/apk/debug/app-debug.apk`。

---

## 五、使用步骤

1. 安装后打开 App，**允许定位权限**（安卓 10+ 开启热点必需）。
2. 首页会显示 Root 检测结果：
   - `Root：已获取 ✓` → IP 改写会真正生效。
   - `Root：未获取 ✗` → 只能开关热点，IP 输入不会生效。
3. 填写参数：
   - 热点名称、密码（留空则开放网络，密码至少 8 位）
   - 网关 IP，例如 `192.168.100.1`
   - 子网前缀，例如 `24`
4. 点 **开启热点并应用 IP**：
   - Root 环境：热点开启后约 3 秒，自动改写网关 IP、重启 dnsmasq、修正 NAT。
   - 非 Root 环境：只开热点，并在状态栏明确说明 IP 不生效。
5. 点 **关闭热点** 关闭；点 **刷新状态** 查看当前热点接口与 IP（Root 下附带诊断信息）。

---

## 六、验证 IP 是否真的改了

用另一台设备连接该热点，查看获取到的 IP：

- Android：设置 → WLAN → 点已连接的热点 → 查看「IP 地址」
- Windows：`ipconfig` 查看无线局域网适配器的 IPv4 地址

如果拿到的是你设置的网段（如 `192.168.100.x`），说明生效了；如果还是 `192.168.43.x`，说明未生效（通常是未 Root 或机型不兼容）。

---

## 七、工程结构

```
HotspotIPSetter/
├── app/src/main/java/com/example/hotspotip/
│   ├── MainActivity.kt        # 界面与交互
│   ├── HotspotManager.kt      # 热点开关（TetheringManager / 隐藏 API 反射）
│   ├── IpValidator.kt         # IP 与网段校验、DHCP 范围计算
│   ├── IpConfigurator.kt      # Root 下改写 IP / dnsmasq / NAT
│   └── RootShell.kt           # su 命令执行
├── app/src/main/res/          # 界面与图标
├── .github/workflows/build-apk.yml  # 云端编译配置
├── .verify/verify_ip.py       # IP 网段算法自检脚本（Python，不参与构建）
└── README.md                  # 本文档
```

---

## 八、常见问题

**Q：为什么我输入了 IP 但热点还是 192.168.43.x？**
A：设备未 Root。安卓不允许第三方应用修改热点网段，只能靠 Root 或系统签名。

**Q：点开启热点没反应 / 提示系统拒绝？**
A：检查定位权限是否授予、是否开了 VPN、系统热点设置是否有冲突。

**Q：Root 下 IP 配置失败？**
A：点「刷新状态」看诊断信息。常见原因：设备没有 `dnsmasq`、热点接口名不是 `ap0/wlan1`、或厂商 ROM 拦截了 iptables 修改。

**Q：会不会破坏系统网络？**
A：命令只针对热点虚拟接口和 dnsmasq，不碰 WiFi STA。但 Root 操作本身有风险，建议先备份，理解命令再使用。
