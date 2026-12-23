<div align="center">

# MockLoc · 定位模拟器

**把任意一个坐标，变成你此刻的位置。**

一款安静、克制、精确的 Android 位置模拟工具：搜索地点或直接输入经纬度，收藏常去的地方，在地图上亲手画一条路线，然后让位置沿着它——或者跟着悬浮摇杆——走一遍。

纯本地数据 · 无账号 · 无广告 · 不预置收藏与路线

![Android 10+](https://img.shields.io/badge/Android-10%2B%20(API%2029–33)-3DDC84?logo=android&logoColor=white)
![Java 8](https://img.shields.io/badge/Java-8-orange)
![version](https://img.shields.io/badge/version-2.20-2E7D5B)
![license](https://img.shields.io/badge/license-MIT-2E7D5B)

</div>

> **关于这个仓库**：这里公开的是「空白」版本——首次启动时不含任何个人数据：默认坐标为 `39.9087, 116.3975`，没有预置收藏、没有预置路线，也没有内置任何用户信息。仓库同样不包含高德 API Key 与签名密钥。
>
> **2.20 起**：普通用户可以直接下载 [Releases](https://github.com/Aurorapura/MockLoc/releases) 里的 APK 安装；首次打开后，在「设置 › 高德地图 Key」粘贴自己免费申请的高德 Key 并点「保存并生效」，应用会自动重新加载地图——不需要自己编译，也不需要配置电脑环境。

---

## 目录

- [更新记录](#更新记录)
- [界面预览](#界面预览)
- [功能](#功能)
- [演示片](#演示片)
- [技术实现](#技术实现)
- [工程结构](#工程结构)
- [构建与运行](#构建与运行)
- [权限与隐私](#权限与隐私)
- [已知限制](#已知限制)
- [赞助作者](#赞助作者)
- [许可证与致谢](#许可证与致谢)

## 更新记录

### v2.20（2026-12-23）

- **新增自主添加高德 Key 的填入框**：设置页顶部新增「高德地图 Key」一栏，把你在高德开放平台免费申请的 Android Key 粘贴进去即可；输入框旁就是 **「获取 Key ›」** 链接，直达官方申请网页。
- **填入后热更新应用**：点「保存并生效」后，应用保存 Key、调用高德 SDK 重新初始化并**自动重启界面加载地图**——无需重装、无需手动杀进程，马上生效。
- **普通用户也能使用**：本版起在 [Releases](https://github.com/Aurorapura/MockLoc/releases) 提供可直接安装的 APK；没有 Key 时主界面会显示「地图需要高德 Key」引导卡，点一下就能进设置填写。申请 Key 要用的 **包名** 与 **签名 SHA-1** 会按本机安装包自动显示，右侧一键复制。
- 说明：公开发布的通用 APK 不内置任何高德 Key，也不包含任何个人数据；Key 只保存在你本机的应用私有存储里。

<details>
<summary>v2.19 · 开源首发（2026-12-23）</summary>

- 首次开源（MIT）：完整源码、构建脚本与单元测试；仓库为「空白版本」，不含个人数据、高德 Key 与签名密钥。

</details>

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

- **高德 Key 自助配置（2.20 新增）**：设置页顶部直接粘贴自己的高德 Key，旁边「获取 Key ›」一键打开官方申请页；输入框下方自动显示本机包名与签名 SHA-1（可复制）。保存后应用自动重新加载地图，立即生效；没有 Key 时主界面出现引导卡，不会白屏不知所措。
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
- **Key 的读取与热生效（2.20）**：`AmapKey` 按「应用内保存的 Key › 安装包内置 Key › 空」的优先级取值；`MainActivity` / `RouteDrawActivity` 在 `MapsInitializer` 初始化前调用 `AmapKey.apply()`。设置页保存后重启主界面并结束旧进程，新 Key 立即生效。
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
├── apikey.example.txt           可选：构建时内置 Key 的说明（普通用户直接在应用内填写即可）
├── res/                         两个矢量图标 + 主题定义
├── src/com/self/mockloc/        应用源码（26 个 Java 文件，约 1.1 万行，含注释）
│   ├── MainActivity.java        主界面：搜索、收藏、工具栏、运行态卡片、Key 引导卡
│   ├── SettingsActivity.java    设置：高德地图 Key、移动方式、当前路线、速度、更多设置
│   ├── AmapKey.java             高德 Key：读取 / 保存 / 包名与签名 SHA-1 / 热生效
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

**直接安装（普通用户，推荐）**

1. 到 [Releases](https://github.com/Aurorapura/MockLoc/releases) 下载最新 `mockloc-2.20.apk`，安装到 Android 10+ 手机（arm64）。
2. 打开应用。首次启动还没有 Key 时，主界面会出现「地图需要高德 Key」引导卡，点「去填写 Key ›」。
3. 在「设置 › 高德地图 Key」点输入框旁的 **「获取 Key ›」**，到高德开放平台用手机号免费注册，创建应用并添加 Key：
   - 平台选 **Android 平台**；
   - 包名填 **`com.self.mockloc`**；
   - 签名 SHA-1 填设置页「签名 SHA-1」右侧一键复制出来的值（页面已按本机安装包自动算好，直接复制即可）。
4. 回到应用，把 Key 粘贴进输入框，点 **「保存并生效」**——应用会自动重新加载地图，马上可用。

> 本仓库源码不内置 Key，Releases 里的通用 APK 也不内置；每个用户填自己的免费 Key。下面的「构建」是给想自己编译 / 内置 Key 的开发者看的。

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
5. **（可选）构建时内置高德 Key**：从 2.20 起，不填 `apikey.txt` 也能编译出完整可用的 APK——装到手机后在应用内填写自己的 Key 即可（和 Release 版一样）。若想让 APK 开箱带 Key，把 `apikey.example.txt` 复制为 `apikey.txt` 并填入 Key（个人开发者免费）。Key 与「包名 + 签名证书 SHA-1」绑定：
   - 包名：`com.self.mockloc`
   - 签名：`build.py` 首次构建会在 `signing/` 下自动生成自签名证书；把 `signing/mockloc.pem` 的 SHA-1 填进高德控制台（或使用你自己的 keystore 并填对应 SHA-1）。应用内「设置 › 高德地图 Key」也会显示当前安装包的包名与 SHA-1，点右侧即可复制。
   - 内置的 Key 仅作为「用户没填自己的 Key 时」的后备；用户在应用内保存的 Key 优先。

   没有 `apikey.txt` 时，APK 的 Key 元数据为空，首次打开会显示引导卡。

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

脚本会先运行 `CoreTest` 单元测试，然后编译资源与 Java、生成 dex、组装 APK、对齐并签名，产物在 `dist/mockloc-2.20.apk`。首次构建会自动生成 `signing/mockloc.pk8` 与 `signing/mockloc.pem`。是否内置 Key 取决于仓库目录里有没有 `apikey.txt`：有则写进 manifest（作为后备 Key），没有则留空、由用户在应用内填写。

**安装与启用**

```powershell
adb install -r dist/mockloc-2.20.apk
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
- 仓库不包含任何个人数据、高德 API Key 或签名密钥；`apikey.txt`、`signing/`、`dist/` 已在 `.gitignore` 中排除。Releases 中的通用 APK 不内置 Key。
- 你在应用内填写的高德 Key 只保存在本机应用私有存储（`SharedPreferences` 的 `mockloc` 文件）里，不会上传到任何自建服务器，也不会写进日志或导出文件。
- 首次启动的默认坐标为 `39.9087, 116.3975`，无预置收藏与路线。

## 已知限制

- 高德地图 SDK 需要自行申请 API Key（个人开发者免费），且 Key 与包名、签名 SHA-1 绑定。本仓库**不内置 Key**；从 [Releases](https://github.com/Aurorapura/MockLoc/releases) 下载的通用 APK 安装后，按「设置 › 高德地图 Key」的引导填写即可（页面提供了申请入口与所需的包名 / SHA-1，一键复制）。若你拿源码自行编译并希望开箱即用，可在本地放 `apikey.txt` 内置 Key（不要提交它）。
- 应用内保存 Key 后会自动重启界面使其生效；若 Key 与包名 / SHA-1 不匹配，高德 SDK 会鉴权失败、地图仍为空白——请对照设置页显示的两项信息检查。
- 高德 SDK 的原生库仅包含 `arm64-v8a`（`libAMapSDK_MAP_v11_3_100.so`、`libapssdk.so`）。
- 地图底图、POI 搜索与部分定位能力由高德地图 SDK 及高德服务提供，受其服务条款约束；无网络时地图可能无法加载。
- 本工具改写的是 Android 系统的模拟位置接口，不会、也不能改变 GNSS 硬件本身的定位结果。

## 赞助作者

<a name="sponsor"></a>

如果 MockLoc 帮到了你，可以请作者喝杯咖啡。**完全自愿**——不打赏也能使用全部功能、下载同样的源码与 APK。

<p align="center">
  <img src="docs/sponsor/alipay.jpg" width="240" alt="支付宝收款码：请作者喝杯咖啡" /><br/>
  <sub>支付宝扫码 · 感谢你的支持</sub>
</p>

> 唯一官方赞助入口为本仓库 README；任何其他渠道的收款码与作者无关。赞助仅用于鼓励作者继续维护，不构成任何付费服务、功能解锁或售后承诺。

## 许可证与致谢

- 本仓库自有代码以 **MIT License** 开源，见 [LICENSE](LICENSE)。
- 高德地图 Android SDK：版权归高德所有，不随本仓库分发；请前往高德开放平台获取并遵守其许可协议。
- 感谢所有让「一个人 + 一台电脑」也能做出完整产品的人。
