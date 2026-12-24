<div align="center">

# MockLoc · 定位模拟器

**把任意一个坐标，变成你此刻的位置。**

纯本地 · 无账号 · 无广告 · 开源的 Android 位置模拟工具

[![下载 APK](https://img.shields.io/github/v/release/Aurorapura/MockLoc?style=for-the-badge&label=%E4%B8%8B%E8%BD%BD%20APK&color=2E7D5B)](https://github.com/Aurorapura/MockLoc/releases/latest)
[![License: MIT](https://img.shields.io/badge/License-MIT-2E7D5B)](LICENSE)
![Android 10+ · arm64](https://img.shields.io/badge/Android-10%2B%20%C2%B7%20arm64-3DDC84?logo=android&logoColor=white)

</div>

## 这是什么

MockLoc 让手机的位置出现在你指定的任何地方：搜索地点或输入经纬度，收藏常用地点，在地图上亲手画一条路线，让位置沿着它移动，或者用悬浮摇杆实时控制方向。

- 🔍 **搜索**：地点关键词，或直接输入经纬度
- 📍 **收藏与路线**：收藏常去的地点；在地图上画路线，自动算全长
- 🚶 **移动方式**：定点不动，或沿路线按速度移动（可循环）
- 🕹️ **摇杆模式**：悬浮摇杆控制方向与力度，可锁方向
- 🔐 **纯本地**：不 Root、不登录、无广告、无统计

> 本仓库是「空白版」：不含任何个人数据，不内置高德 Key 与签名密钥。首次启动默认坐标 `39.9087, 116.3975`，没有预置收藏和路线。

## 下载安装

### **[⬇ 下载最新版 APK · v2.20](https://github.com/Aurorapura/MockLoc/releases/latest)**

Android 10 及以上 · arm64 设备 · 约 43 MB

> 从 2.20 起，普通用户不用自己编译：下载安装后，在应用里填一次免费的高德 Key 就能用。

**三步开始：**

1. **安装并打开** MockLoc。
2. **填一个免费的高德 Key**：还没有 Key 时，首页会显示「地图需要高德 Key」引导卡，点「去填写 Key ›」；也可以自己打开 **设置 › 高德地图 Key**。
3. 点输入框旁的 **「获取 Key ›」** 到高德开放平台免费申请；把设置页显示的 **包名** 与 **签名 SHA-1** 复制到高德控制台；回来粘贴 Key，点 **「保存并生效」**——应用会自动重新加载地图，立即生效。

<details>
<summary><b>高德 Key 具体怎么申请？（点开看步骤）</b></summary>

1. 打开 [高德开放平台](https://lbs.amap.com/)，手机号注册（个人开发者免费）。
2. 控制台 → 应用管理 → 我的应用 → 创建新应用 → 添加 Key。
3. 服务平台选 **Android 平台**；包名填 `com.self.mockloc`；签名 SHA-1 填「设置 › 高德地图 Key」页面里显示的值（右边点「复制」即可）。
4. 创建后复制生成的 Key，回 MockLoc 粘贴，点「保存并生效」。

**地图还是空白？** 多半是 Key 对应的包名 / 签名 SHA-1 与设置页显示的不一致，或 Key 刚创建还没生效——对照页面上的两项信息检查一下。

</details>

> **为什么要自己填 Key？** 高德地图 SDK 要求 Key 与包名、签名绑定；公开仓库和安装包不能携带个人凭据，所以 2.20 起改为应用内自助填写。Key 只保存在你手机的应用私有存储里，不会上传到任何服务器。

## 界面预览

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/01-main.jpg" width="210" alt="主界面" /><br/><sub><b>主界面</b> · 空白初启</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/02-search-coordinate.jpg" width="210" alt="坐标搜索" /><br/><sub><b>搜索坐标</b> · 直接输入经纬度</sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/03-favorite-saved.jpg" width="210" alt="收藏地点" /><br/><sub><b>收藏地点</b> · 一键收藏，长按可删</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/04-route-draw.jpg" width="210" alt="在地图上画路线" /><br/><sub><b>画路线</b> · 地图点选，自动算全长</sub></td>
    <td align="center"><img src="docs/screenshots/05-routes.jpg" width="210" alt="我的路线" /><br/><sub><b>我的路线</b> · 使用中 / 重命名 / 删除</sub></td>
    <td align="center"><img src="docs/screenshots/06-settings.jpg" width="210" alt="设置" /><br/><sub><b>设置</b> · 移动方式 · 速度 · 更多</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/07-running.jpg" width="210" alt="沿路线模拟进行中" /><br/><sub><b>沿路线模拟</b> · 进度 / 剩余 / 暂停</sub></td>
    <td align="center"><img src="docs/screenshots/08-joystick.jpg" width="210" alt="摇杆模式" /><br/><sub><b>摇杆模式</b> · 悬浮摇杆，可锁方向</sub></td>
    <td align="center"><img src="docs/screenshots/09-main-final.jpg" width="210" alt="停止后的主界面" /><br/><sub><b>停止之后</b> · 回到未开始</sub></td>
  </tr>
</table>

<sub>截图取自「空白版」演示录屏（2.19 版画面；2.20 在设置页顶部新增了「高德地图 Key」一栏）。坐标、地点、路线均为演示数据（上海），不含个人真实位置。</sub>

## 功能

- **高德 Key 自助配置（2.20 新增）**：设置页顶部粘贴自己的 Key，旁边「获取 Key ›」直达申请页；自动显示本机包名与签名 SHA-1，可一键复制；保存后应用自动重新加载地图。没有 Key 时首页有引导卡。
- **搜索地点或坐标**：关键词搜地点，或直接输入经纬度（`31.2304,121.4737`；全角逗号、空格、`坐标：` 前缀都支持）。
- **收藏地点**：「更多工具 › 收藏这里」一键收藏并命名；收藏芯片显示在主界面，长按删除。
- **我的路线**：在地图上点选落点画路线，可撤销一步、清空；保存时自动算出点数与全长。列表支持切换「使用中」、重命名、删除、清空最近使用（只保留最近 5 条）。
- **两种移动方式**：`定点`（停在坐标不动）与 `沿路线`（从起点按速度沿轨迹移动，可选循环重走）。
- **速度可调**：步行 1.4 / 跑步 3.0 / 骑行 5.0 / 驾车 15.0 m/s 四档预设，也可自定义，实时换算 km/h。
- **沿路线模拟**：实时显示进度、剩余时间与当前速度，可暂停、继续、停止。
- **摇杆模式**：悬浮摇杆控制方向与力度，可锁方向，带自动速度档位。
- **悬浮进度条（HUD）与常驻通知**（可选）：进度胶囊可以悬浮在其它应用或桌面之上，需要「显示在其他应用上层」权限。
- **定位自检**：权限 → 模拟位置授权 → 写入测试坐标 → 读回 → 清理，用大白话给出结果，支持定位精度、目标里程、循环、省电白名单等可选项。

## 常见问题

**需要 Root 吗？**
不需要。MockLoc 使用 Android 系统自带的模拟位置接口：在「开发者选项 › 选择模拟位置信息应用」里选 MockLoc 即可；应用内「设置 › 更多设置 › 定位自检」可以一步步确认是否就绪。

**支持哪些手机？**
Android 10 及以上（API 29+）、arm64 设备。高德 SDK 的原生库只提供 arm64。

**我的数据会被上传吗？**
不会。没有账号、没有自建后端、没有统计 / 崩溃上报 / 广告 SDK。收藏、路线、设置、最近使用与高德 Key 全部保存在手机本机，卸载即清除。

**定位模拟没生效？**
确认已在开发者选项中把本应用设为「模拟位置信息应用」并授予定位权限；「定位自检」会按步骤给出结果。本工具改写的是系统模拟位置，不会、也不能改变 GNSS 硬件定位。

**为什么公开发布的 APK 不内置高德 Key？**
Key 与签名证书绑定，公开仓库不能携带个人凭据；2.20 起在应用内自助填写，每人用自己的免费 Key，保存即生效。自己编译时也可在本地放 `apikey.txt` 内置 Key（见开发者文档）。

**想自己编译 / 看技术细节？**
见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)；版本变化见 [CHANGELOG.md](CHANGELOG.md) 与 [Releases](https://github.com/Aurorapura/MockLoc/releases)。

## 隐私与权限

- 无账号、无自建后端、无统计 / 崩溃上报 / 广告 SDK。
- 收藏、路线、设置、最近使用与高德 Key 全部保存在本机 `SharedPreferences`，卸载即清除。
- 仓库与 Release APK 不含个人数据、高德 Key 与签名密钥（`apikey.txt`、`signing/`、`dist/` 已在 `.gitignore` 中排除）。
- 首次启动默认坐标 `39.9087, 116.3975`，无预置收藏与路线。

| 权限 | 用途 |
| --- | --- |
| `ACCESS_FINE_LOCATION` / `ACCESS_COARSE_LOCATION` | 读取定位状态、自检与前台定位服务 |
| `ACCESS_MOCK_LOCATION` | 通过系统模拟位置提供者写入坐标 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_LOCATION` | 后台持续模拟与常驻通知 |
| `POST_NOTIFICATIONS` | 常驻通知（可选） |
| `INTERNET` / `ACCESS_NETWORK_STATE` / `ACCESS_WIFI_STATE` / `CHANGE_WIFI_STATE` | 高德地图加载底图、搜索与网络定位 |
| `SYSTEM_ALERT_WINDOW` | 悬浮摇杆与悬浮进度条（可选） |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | 引导加入省电白名单，避免长时间模拟被系统清理（可选） |

## 赞助作者

<a name="sponsor"></a>

如果 MockLoc 帮到了你，可以请作者喝杯咖啡。**完全自愿**——不打赏也能使用全部功能、下载同样的源码与 APK。

<p align="center">
  <img src="docs/sponsor/alipay.jpg" width="220" alt="支付宝收款码：请作者喝杯咖啡" /><br/>
  <sub>支付宝扫码 · 感谢你的支持</sub>
</p>

> 唯一官方赞助入口为本仓库 README；任何其他渠道的收款码与作者无关。赞助仅用于鼓励作者继续维护，不构成任何付费服务、功能解锁或售后承诺。

## 开发者

- 源码在 [`src/`](src)（原生 Java，无 Gradle / AndroidX），纯 JVM 单元测试在 [`tests/`](tests)。
- 构建步骤、工具链准备、环境变量、工程结构与技术实现：[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)
- 版本记录：[CHANGELOG.md](CHANGELOG.md) · [Releases](https://github.com/Aurorapura/MockLoc/releases)
- 欢迎 Issue 反馈问题、PR 一起改进。

## 许可证与致谢

- 本仓库自有代码以 **MIT License** 开源，见 [LICENSE](LICENSE)。
- 高德地图 Android SDK 版权归高德所有，不随本仓库分发；请前往高德开放平台获取并遵守其许可协议。
- 感谢所有让「一个人 + 一台电脑」也能做出完整产品的人。
