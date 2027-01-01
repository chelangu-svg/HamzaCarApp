<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/media/logo-dark.png">
  <img src="docs/media/logo.png" alt="HamzaCarApp" width="360">
</picture>

### 在车机上打开手机里的任意应用

选好一个应用，在小米 CarWith 里点开就直接进入，比如谷歌地图。不需要 Root，也不需要 Xposed。

[![构建](https://github.com/chelangu-svg/HamzaCarApp/actions/workflows/android-ci.yml/badge.svg)](https://github.com/chelangu-svg/HamzaCarApp/actions/workflows/android-ci.yml)

[**下载安装**](https://github.com/chelangu-svg/HamzaCarApp/releases/latest) · [打开跳转开关](#打开跳转开关) · [常见问题](#常见问题) · [更新记录](CHANGELOG.md)

<img src="docs/media/hero.jpg" alt="在手机上选好应用，车机上直接打开" width="820">

<sub>手机为应用真实界面（示例数据），车机画面为示意图</sub>

</div>

## 能做什么

| | |
|---|---|
| **直接跳转** | 在车机上点开就进入选好的应用，不用等待 |
| **悬浮返回按钮** | 跳转后点它回车机主页，可以拖动 |
| **两个大按钮** | 车机页面只有“打开应用”和“返回主页”，其余都在手机上设置 |
| **液态玻璃** | 悬浮菜单实时透出背后的内容，边缘带折射，浅色深色都有 |
| **兼容启动** | 应用跑回手机屏时，可以换启动方式 |
| **应用内更新** | 下载新版本并核对签名，再交给系统安装 |

## 三步开始

1. **安装**：[下载 APK](https://github.com/chelangu-svg/HamzaCarApp/releases/latest)，打开后点“选择应用”。
2. **打开跳转开关**：只需要做一次，见下一节。
3. **连车**：停车后连接 CarWith，点开 HamzaCarApp。它在车机上可能显示成“宝宝巴士故事”。

## 打开跳转开关

CarWith 默认不允许应用之间跳转，会提示“投屏应用不支持跳转”。在手机的开发者选项里打开“USB 调试”和“USB 调试（安全设置）”，连接电脑执行一次：

```
adb shell settings put global ucar_ae_projection_debug_mode 2
```

然后重连 CarWith。应用首页显示“已就绪”就可以了。想恢复原样：

```
adb shell settings delete global ucar_ae_projection_debug_mode
```

## 悬浮返回按钮

在“设置”里打开“悬浮返回按钮”，按提示允许“显示悬浮窗”。小米手机还要在同一组设置里允许“后台弹出界面”。

点按钮时，当前应用会移回手机屏继续运行，车机上露出 CarWith 主页。

## 有 Root 的手机

在“设置 → 加到车机主页”里点应用、选类型（已经自动分好），点保存并允许 Root，再重连 CarWith。选中的应用会直接出现在车机上，不用跳转，也不需要 Xposed 或 LSPosed。标了“P”的视频类只能在停车时使用。

它修改的是 CarWith 缓存在手机里的应用名单，并拦住名单的更新地址，不改 CarWith 安装包和系统分区。取消全部应用并保存就会还原，卸载本应用前请先还原。这个功能按 CarWith 4.0.3 编写，已在一台实车上跑通。

## 界面预览

<div align="center">
<img src="docs/media/phone-home.png" alt="首页" width="180"> <img src="docs/media/phone-settings.png" alt="设置" width="180"> <img src="docs/media/phone-about.png" alt="关于" width="180"> <img src="docs/media/phone-dark.png" alt="深色模式" width="180">

<sub>首页 · 设置 · 关于 · 深色模式</sub>

<img src="docs/media/car.png" alt="车机页面" width="560">

<sub>车机页面：只有两个大按钮</sub>
</div>

## 使用条件

- **手机**：Android 13 及以上（HyperOS），带 CarWith 的小米手机。
- **不能和“宝宝巴士故事”同时安装**：CarWith 只显示它支持的应用，所以本应用使用了相同的包名 `com.sinyee.babybus.story`。

> [!NOTE]
> 伪装和跳转已在一台实车上跑通。其他车型、手机和 CarWith 版本没有系统验证，CarWith 更新后也可能失效。

## 常见问题

- **车机上找不到图标**：断开并重连 CarWith，确认没有安装原版“宝宝巴士故事”。
- **提示不支持跳转**：跳转开关没有打开，或打开后没有重连。
- **应用跑回手机屏**：在“设置 → 启动方式”里换一个。有些应用本身不适配车机屏。
- **手机询问是否允许打开其他应用**：选“始终允许”。
- **无法覆盖安装**：安装过原版“宝宝巴士故事”时，需要先卸载它。

## 权限和隐私

联网和安装更新只用于“检查更新”；悬浮窗和前台服务只用于车机上的返回按钮，不想用可以不允许。不含统计和上报，不读取通知、文件和位置。

## 编译

需要 JDK 21 和 Android SDK 36：

```
./gradlew testDebugUnitTest assembleDebug
```

正式签名写在 `keystore.properties`（不提交），没有时使用调试签名。调试签名的安装包不能覆盖正式版。

## 兄弟软件

| | |
|---|---|
| [**HamzaLink**](https://github.com/chelangu-svg/HamzaLink) | 自己做的一套车机界面 |
| [**HamzaCarLink**](https://github.com/chelangu-svg/HamzaCarLink) | 把小米 CarWith 投到亿连车机 |
| **HamzaCarApp** | 在 CarWith 里打开任意应用 |

---

<sub>界面的玻璃效果移植自 HamzaLink，图标来自 Material Symbols，见 [NOTICE](NOTICE.md)。思路参考了 [CarWithAppLauncher](https://github.com/XanderYe/CarWithAppLauncher) 和 [CarWithAny](https://github.com/liangalien/carwithany)，未使用其代码。采用 [GPL-3.0](LICENSE) 许可。与小米、宝宝巴士及各车企没有关联，相关名称只用来说明兼容对象。行车时请勿操作手机。</sub>
