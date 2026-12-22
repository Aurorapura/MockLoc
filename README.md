<div align="center">

# MockLoc · 定位模拟器

**把任意一个坐标，变成你此刻的位置。**

一款安静、克制、精确的 Android 位置模拟工具：搜索地点或直接输入经纬度，收藏常去的地方，在地图上亲手画一条路线，然后让位置沿着它——或者跟着悬浮摇杆——走一遍。

纯本地数据 · 无账号 · 无广告 · 不预置收藏与路线

![Android 10+](https://img.shields.io/badge/Android-10%2B%20(API%2029–33)-3DDC84?logo=android&logoColor=white)
![Java 8](https://img.shields.io/badge/Java-8-orange)
![version](https://img.shields.io/badge/version-2.19-2E7D5B)
![license](https://img.shields.io/badge/license-MIT-2E7D5B)

</div>

> **关于这个仓库**：这里公开的是「空白」版本——首次启动时不含任何个人数据：默认坐标为 `39.9087, 116.3975`，没有预置收藏、没有预置路线，也没有内置任何用户信息。仓库同样不包含高德 API Key 与签名密钥。

---

## 目录

- [界面预览](#界面预览)
- [功能](#功能)
- [演示片](#演示片)
- [技术实现](#技术实现)
- [工程结构](#工程结构)
- [构建与运行](#构建与运行)
- [权限与隐私](#权限与隐私)
- [已知限制](#已知限制)
- [许可证与致谢](#许可证与致谢)

## 界面预览

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/01-main.jpg" width="270" alt="主界面：搜索、地图、当前坐标与移动工具栏" /><br/><sub><b>初启 · 空白</b> · 默认 39.9087, 116.3975</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/02-search-coordinate.jpg" width="270" alt="坐标搜索结果" /><br/><sub><b>坐标搜索</b> · 直接输入经纬度</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/03-favorite-saved.jpg" width="270" alt="收藏地点" /><br/><sub><b>收藏地点</b> · 一点即存，长按可删</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/04-route-draw.jpg" width="270" alt="在地图上画路线" /><br/><sub><b>画路线</b> · 地图点选，自动算全长</sub></td>
    <td align="center"><img src="docs/screenshots/05-routes.jpg" width="270" alt="我的路线" /><br/><sub><b>我的路线</b> · 使用中 / 最近使用 / 重命名 / 删除</sub></td>
    <td align="center"><img src="docs/screenshots/06-settings.jpg" width="270" alt="设置" /><br/><sub><b>设置</b> · 定点 / 沿路线 · 速度预设与自定义</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/07-running.jpg" width="270" alt="沿路线模拟进行中" /><br/><sub><b>沿路线模拟</b> · 进度、剩余时间、暂停 / 停止</sub></td>
    <td align="center"><img src="docs/screenshots/08-joystick.jpg" width="270" alt="摇杆模式" /><br/><sub><b>摇杆模式</b> · 悬浮摇杆控方向，可锁定方向</sub></td>
    <td align="center"><img src="docs/screenshots/09-main-final.jpg" width="270" alt="停止后的主界面" /><br/><sub><b>停止之后</b> · 回到未开始，路线保留为当前路线</sub></td>
  </tr>
</table>

<sub>截图取自本仓库「空白版本」的演示录屏：坐标、地点与路线均为录制时的临时演示数据（上海），不含任何个人真实位置。</sub>

## 功能

- **搜索地点或坐标**：搜索框既能搜地点关键词，也能直接输入坐标（`31.2304,121.4737`、全角逗号、空格、`坐标：` 前缀均可）。坐标按 GCJ-02 原样使用；地图与地点数据来自高德地图 SDK。
- **收藏地点**：展开「更多工具 › 收藏这里」，把当前位置一键收藏并命名；收藏芯片显示在主界面，长按即可删除。
- **我的路线**：在地图上亲手画一条路线——点选落点、撤销一步、清空、完成；保存时自动算出点数与全长。路线列表支持「使用中」切换、重命名、删除、清空最近使用；只保留最近 5 条。
- **两种移动方式**：`定点`（停在坐标不动）与 `沿路线`（从起点出发，按速度沿轨迹移动，可选循环重走）。
- **移动速度**：步行 1.4 / 跑步 3.0 / 骑行 5.0 / 驾车 15.0 m/s 四档预设，也可以自定义任意速度（实时换算 km/h）。
- **沿路线模拟**：主界面显示 `正在模拟 · 沿路线 · 路线 1 · 2% · 剩余 7 分钟 · 骑行 5.0 m/s` 这样的实时状态，可暂停、继续、停止。
- **摇杆模式**：用悬浮摇杆控制移动方向与力度，另有「锁方向」按钮与自动速度档位。
- **悬浮 HUD 与常驻通知**（可选增强）：开始模拟后，悬浮进度条可以停留在其它应用或桌面之上（需要「显示在其他应用上层」权限）；通知里也能看到当前状态。
- **定位自检**：设置 › 更多设置 › 定位自检——依次检查权限、模拟位置授权、写入测试坐标、读回、清理，用普通用户看得懂的话给出结果；并提供定位精度（默认 5.0 米）、目标里程（默认 3.0 公里）、循环、省电白名单等可选项。

## 演示片

上面的界面预览取自一段完整的演示录屏，由本仓库的「空白版本」实际录制：输入坐标搜索 → 收藏地点 → 在地图上画一条路线 → 沿路线模拟（暂停 / 继续 / 停止）→ 摇杆模式。录制时设备已清除全部个人数据，坐标、地点与路线均为临时演示数据（上海），不含任何真实位置。

## 技术实现

- **纯原生 Android Java**：`compileSdk` 等效 API 33、`minSdk` 29、`targetSdk` 33；没有 Gradle、没有 AndroidX、没有第三方 UI 库。页面与控件全部由代码构建（`res/` 里只有两个矢量图标与两套主题）。
- **高德地图 Android SDK v11.3.100**：负责底图、POI 搜索与定位服务（`amap.jar` + `assets/` + `lib/arm64-v8a/*.so`），由 `build.py` 打包进 APK。
- **动效全部自绘**：`SplashView`（启动涟漪）、`JoystickView`（悬浮摇杆）、`Press3DView`（按压反馈）、`ProgressCapsule`（进度胶囊）、`SketchView`（草图），以及用 `LaunchTimeline` 编排的开启动画时间线。
- **定位模拟**：`MockService` 以前台服务运行；以 `LocationManager.setTestProviderLocation` 写入模拟坐标，按 `Motion` / `MotionUtil` / `Geo`（GCJ-02 ⇄ WGS-84、距离、方位、偏置）推进位置。
- **数据全部在本机**：`Store` / `Repo` / `RouteStore` 使用 `SharedPreferences`，无自建后端、无账号、无统计 SDK、无广告 SDK。
- **测试**：`tests/com/self/mockloc/CoreTest.java` 是纯 JVM 单元测试（不依赖 Android），覆盖 GCJ 往返换算、距离/方位、坐标解析、速度格式化、运动学与开启动画时间线；`build.py` 在编译前自动运行它，失败即中止。
- **构建**：`build.py` 只调用命令行工具 —— `aapt2`（编译/链接资源）→ `ecj`（编译 Java）→ `d8`（dex）→ `zipalign` → `apksigner`（v2/v3 签名）。

## 工程结构

```text
MockLoc/
├── AndroidManifest.xml          清单：包名 com.self.mockloc、权限、Activity/Service
├── build.py                     一键构建脚本（测试 → 编译 → 打包 → 对齐 → 签名）
├── apikey.example.txt           高德 Key 填写说明（复制为 apikey.txt 后填入自己的 Key）
├── res/                         两个矢量图标 + 主题定义
├── src/com/self/mockloc/        应用源码（25 个 Java 文件，约 5600 行）
│   ├── MainActivity.java        主界面：搜索、收藏、工具栏、运行态卡片
│   ├── SettingsActivity.java    设置：移动方式、当前路线、速度、更多设置
│   ├── RoutesActivity.java      我的路线：使用中 / 最近使用 / 重命名 / 删除
│   ├── RouteDrawActivity.java   在地图上画路线
│   ├── MockService.java         前台定位模拟服务与通知
│   ├── FloatHud.java            悬浮进度条（HUD）
│   ├── JoystickView.java        悬浮摇杆
│   ├── SplashView.java          启动涟漪动画
│   ├── LaunchTimeline.java      开启动画时间线
│   ├── Geo.java / Motion.java / MotionUtil.java / Formats.java   坐标与运动学
│   ├── Store.java / Repo.java / RouteStore.java / Route.java     本地存储
│   └── …                        Ui / Theme / SelfCheck / Places / Press3DView 等
├── tests/com/self/mockloc/CoreTest.java   纯 JVM 单元测试
└── docs/screenshots/            界面截图（取自空白版本的演示录屏）
```

## 构建与运行

> 构建脚本按 Windows 环境编写（`.exe` 路径）；其它系统可自行替换对应工具路径。构建在纯英文路径的「工作目录」里进行（`aapt2` / `d8` 对中文路径不友好），源码仍可以放在任意位置。

**准备工具（一次性）**

1. **Python 3.10+**，并安装 `cryptography`（用于首次构建时生成自签名证书）：
   ```powershell
   python -m pip install cryptography
   ```
2. **JDK 17**（只用来运行 `ecj` / `d8` / `apksigner` 的 `java.exe`）。
3. **Android 命令行工具**（可从 Android SDK Build-Tools 34 与 `platforms;android-33` 中取得）：
   - `<WORK>/toolchain/android-14/aapt2.exe`、`zipalign.exe`、`lib/d8.jar`、`lib/apksigner.jar`
   - `<WORK>/toolchain/android-13/android.jar`（即 `android.jar`）
   - `<WORK>/toolchain/ecj.jar`（Eclipse 批处理编译器，Maven Central：`org.eclipse.jdt:ecj`）
4. **高德地图 Android SDK**：到 [高德开放平台](https://lbs.amap.com/) 下载 Android 地图 SDK（v11.3.100），解压后放到 `<WORK>/amap/`：
   - `amap.jar`
   - `assets/`（SDK 自带资源目录）
   - `libAMapSDK_MAP_v11_3_100.so`、`libapssdk.so`
5. **申请自己的高德 Key**（个人开发者免费）：把 `apikey.example.txt` 复制为 `apikey.txt`，填入 Key。Key 与「包名 + 签名证书 SHA-1」绑定：
   - 包名：`com.self.mockloc`
   - 签名：`build.py` 首次构建会在 `signing/` 下自动生成自签名证书；把 `signing/mockloc.pem` 的 SHA-1 填进高德控制台（或使用你自己的 keystore 并填对应 SHA-1）。

   没有 `apikey.txt` 也能编译，但地图页会因缺少 Key 而白屏。

**目录布局（默认 `C:/mlbuild`）**

```text
C:/mlbuild/
├── toolchain/
│   ├── android-14/{aapt2.exe, zipalign.exe, lib/d8.jar, lib/apksigner.jar}
│   ├── android-13/android.jar
│   └── ecj.jar
├── jdk17/jdk4py/java-runtime/bin/java.exe
└── amap/{amap.jar, assets/, libAMapSDK_MAP_v11_3_100.so, libapssdk.so}
```

**构建**

```powershell
python build.py
```

脚本会先运行 `CoreTest` 单元测试，然后编译资源与 Java、生成 dex、组装 APK、对齐并签名，产物在 `dist/mockloc-2.19.apk`。首次构建会自动生成 `signing/mockloc.pk8` 与 `signing/mockloc.pem`。

**安装与启用**

```powershell
adb install -r dist/mockloc-2.19.apk
adb appops set com.self.mockloc android:mock_location allow
```

也可以手动在手机「开发者选项 → 选择模拟位置信息应用」里选择「定位模拟器」。打开应用后按引导授予定位、通知、悬浮窗等权限；「设置 › 更多设置 › 定位自检」可以一键确认是否就绪。

**可覆盖的环境变量**（均为可选）

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `MOCKLOC_WORK` | `C:/mlbuild` | 英文构建工作目录（`build/`、同步的 `src/` 等都在这里） |
| `MOCKLOC_TOOLCHAIN` | `<WORK>/toolchain` | Android 命令行工具目录 |
| `MOCKLOC_JAVA` | `<WORK>/jdk17/jdk4py/java-runtime/bin/java.exe` | 运行 ecj / d8 / apksigner 的 `java.exe` |
| `MOCKLOC_AMAP` | `<WORK>/amap` | 高德 SDK 解压目录 |

## 权限与隐私

| 权限 | 用途 |
| --- | --- |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | 读取定位状态、自检与前台定位服务所需 |
| `ACCESS_MOCK_LOCATION` | 通过系统模拟位置提供者写入坐标（还需在开发者选项中把本应用设为模拟位置应用） |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION` | 在后台持续模拟并显示常驻通知 |
| `POST_NOTIFICATIONS` | 常驻通知（可选） |
| `INTERNET` / `ACCESS_NETWORK_STATE` / `ACCESS_WIFI_STATE` / `CHANGE_WIFI_STATE` | 高德地图 SDK 加载底图、POI 搜索与网络定位所需 |
| `SYSTEM_ALERT_WINDOW` | 悬浮摇杆与悬浮进度条（可选增强） |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 引导加入省电白名单，避免长时间模拟被系统清理（可选） |

- **没有账号、没有自建后端、没有统计或崩溃上报 SDK、没有广告**。
- 收藏、路线、设置与最近使用全部保存在本机 `SharedPreferences`；卸载应用即清除。
- 仓库不包含任何个人数据、高德 API Key 或签名密钥；`apikey.txt`、`signing/`、`dist/` 已在 `.gitignore` 中排除。
- 首次启动的默认坐标为 `39.9087, 116.3975`，无预置收藏与路线。

## 已知限制

- 高德地图 SDK 需要自行申请 API Key（免费），且 Key 与包名、签名 SHA-1 绑定。本仓库**不内置 Key，也不提供含 Key 的预编译 APK**。
- 高德 SDK 的原生库仅包含 `arm64-v8a`（`libAMapSDK_MAP_v11_3_100.so`、`libapssdk.so`）。
- 地图底图、POI 搜索与部分定位能力由高德地图 SDK 及高德服务提供，受其服务条款约束；无网络时地图可能无法加载。
- 本工具改写的是 Android 系统的模拟位置接口，不会、也不能改变 GNSS 硬件本身的定位结果。

## 许可证与致谢

- 本仓库自有代码以 **MIT License** 开源，见 [LICENSE](LICENSE)。
- 高德地图 Android SDK：版权归高德所有，不随本仓库分发；请前往高德开放平台获取并遵守其许可协议。
- 感谢所有让「一个人 + 一台电脑」也能做出完整产品的人。
