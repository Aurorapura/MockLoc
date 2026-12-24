# 开发者文档

面向想理解实现、自己编译或参与改进的人。普通用户只需要看 [README](../README.md)。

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
├── apikey.example.txt           可选：构建时内置 Key 的说明（普通用户在应用内填写即可）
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
├── docs/screenshots/            界面截图（取自演示录屏）
├── docs/sponsor/                赞助收款码
└── docs/DEVELOPMENT.md          本文件
```

## 从源码构建

> 构建脚本按 Windows 环境编写（`.exe` 路径）；其它系统可自行替换对应工具路径。构建在纯英文路径的「工作目录」里进行（`aapt2` / `d8` 对中文路径不友好），源码仍可以放在任意位置。

### 1. 准备工具（一次性）

1. **Python 3.10+**，并安装 `cryptography`（用于首次构建时生成自签名证书）：
   ```powershell
   python -m pip install cryptography
   ```
2. **JDK 17**：只用来运行 `ecj` / `d8` / `apksigner` 的 `java.exe`（默认放在 `<WORK>/jdk17/bin/java.exe`）。
3. **Android 命令行工具**（可从 Android SDK Build-Tools 34 与 `platforms;android-33` 中取得）：
   - `<WORK>/toolchain/android-14/`：`aapt2.exe`、`zipalign.exe`、`lib/d8.jar`、`lib/apksigner.jar`
   - `<WORK>/toolchain/android-13/android.jar`（即 `android.jar`）
   - `<WORK>/toolchain/ecj.jar`（Eclipse 批处理编译器，Maven Central：`org.eclipse.jdt:ecj`）
4. **高德地图 Android SDK**：到 [高德开放平台](https://lbs.amap.com/) 下载 Android 地图 SDK（v11.3.100），解压后放到 `<WORK>/amap/`：
   - `amap.jar`
   - `assets/`（SDK 自带资源目录）
   - `libAMapSDK_MAP_v11_3_100.so`、`libapssdk.so`
5. **（可选）构建时内置高德 Key**：不填也能编译出完整可用的 APK——装到手机后在应用内填自己的 Key 即可。若想让 APK 开箱带 Key，把 `apikey.example.txt` 复制为 `apikey.txt` 并填入 Key（个人开发者免费）。Key 与「包名 + 签名证书 SHA-1」绑定：
   - 包名：`com.self.mockloc`
   - 签名：`build.py` 首次构建会在 `signing/` 下自动生成自签名证书；把 `signing/mockloc.pem` 的 SHA-1 填进高德控制台（或使用你自己的 keystore 并填对应 SHA-1）。应用内「设置 › 高德地图 Key」也会显示当前安装包的包名与 SHA-1，可一键复制。
   - 内置的 Key 仅作为「用户没填自己的 Key 时」的后备；用户在应用内保存的 Key 优先。

   没有 `apikey.txt` 时，APK 的 Key 元数据为空，首次打开会显示引导卡。

### 2. 目录布局（`<WORK>`，默认 `~/mockloc-build`）

```text
~/mockloc-build/                # 纯英文路径；可用 MOCKLOC_WORK 改
├── toolchain/
│   ├── android-14/{aapt2.exe, zipalign.exe, lib/d8.jar, lib/apksigner.jar}
│   ├── android-13/android.jar
│   └── ecj.jar
├── jdk17/bin/java.exe
└── amap/{amap.jar, assets/, libAMapSDK_MAP_v11_3_100.so, libapssdk.so}
```

### 3. 构建

```powershell
python build.py
```

脚本会先运行 `CoreTest` 单元测试，然后编译资源与 Java、生成 dex、组装 APK、对齐并签名，产物在 `dist/mockloc-2.20.apk`。首次构建会自动生成 `signing/mockloc.pk8` 与 `signing/mockloc.pem`。是否内置 Key 取决于仓库目录里有没有 `apikey.txt`：有则写进 manifest（作为后备 Key），没有则留空、由用户在应用内填写。

**可覆盖的环境变量**（均为可选）

| 变量 | 默认值 | 说明 |
| --- | --- | --- |
| `MOCKLOC_WORK` | `~/mockloc-build` | 英文构建工作目录（`build/`、同步的 `src/` 等都在这里） |
| `MOCKLOC_TOOLCHAIN` | `<WORK>/toolchain` | Android 命令行工具目录 |
| `MOCKLOC_JAVA` | `<WORK>/jdk17/bin/java.exe` | 运行 ecj / d8 / apksigner 的 `java.exe` |
| `MOCKLOC_AMAP` | `<WORK>/amap` | 高德 SDK 解压目录 |

### 4. 安装与启用

```powershell
adb install -r dist/mockloc-2.20.apk
adb appops set com.self.mockloc android:mock_location allow
```

也可以手动在手机「开发者选项 → 选择模拟位置信息应用」里选择「定位模拟器」。打开应用后按引导授予定位、通知、悬浮窗等权限；「设置 › 更多设置 › 定位自检」可以一键确认是否就绪。

权限清单与用途见 [README › 隐私与权限](../README.md#隐私与权限)。

## 已知限制

- 高德地图 SDK 需要自行申请 API Key（个人开发者免费），且 Key 与包名、签名 SHA-1 绑定。本仓库**不内置 Key**；[Releases](https://github.com/Aurorapura/MockLoc/releases) 里的通用 APK 安装后，按「设置 › 高德地图 Key」的引导填写即可。若你自行编译并希望开箱即用，可在本地放 `apikey.txt` 内置 Key（不要提交它）。
- 应用内保存 Key 后会自动重启界面使其生效；若 Key 与包名 / SHA-1 不匹配，高德 SDK 会鉴权失败、地图仍为空白——请对照设置页显示的两项信息检查。
- 高德 SDK 的原生库仅包含 `arm64-v8a`（`libAMapSDK_MAP_v11_3_100.so`、`libapssdk.so`）。
- 地图底图、POI 搜索与部分定位能力由高德地图 SDK 及高德服务提供，受其服务条款约束；无网络时地图可能无法加载。
- 本工具改写的是 Android 系统的模拟位置接口，不会、也不能改变 GNSS 硬件本身的定位结果。
- 版本记录见 [CHANGELOG.md](../CHANGELOG.md)。
