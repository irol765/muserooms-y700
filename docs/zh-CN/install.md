# 安装

[English](../install.md) · [日本語](../ja/install.md) · [繁體中文](../zh-TW/install.md)

本页说明如何安装和配对 MuseRooms。如果想自己构建，请看 [development.md](../development.md)（英文）。

## 准备

- 第 1 代或第 2 代 Echo Show 5。需要先解锁，安装 Android 11 或更高版本（已在 LineageOS 18.1 上测试），并在开发者选项中开启 USB 调试。本仓库不介绍解锁方法。之后从安装 LineageOS 到设为 Kiosk 的步骤，请按照 [muserooms/echo](https://github.com/muserooms/echo) 的指南操作（英文），其中也包括安装 MuseRooms。
- 能运行 `adb` 的电脑（Android SDK Platform-Tools）。
- Muse 账号，以及手机上的 Muse App。

## 安装 APK（推荐）

推荐安装 [GitHub Releases](https://github.com/muserooms/android/releases) 上已签名的 APK，由 GitHub Actions 构建并签名。

1. 将所需版本的 `muse-rooms-vX.Y.Z.apk` 和 `SHA256SUMS` 下载到同一个文件夹。
2. 检查文件是否完整。显示 `OK` 即为正常。

   ```sh
   shasum -a 256 -c SHA256SUMS
   ```

3. 用 USB 连接 Echo Show，然后安装并启动 App。

   ```sh
   adb install -r -g muse-rooms-vX.Y.Z.apk
   adb shell appops set io.github.muserooms SYSTEM_ALERT_WINDOW allow
   adb shell am start -n io.github.muserooms/io.github.muserooms.ui.MainActivity
   ```

APK 使用以下证书签名。如需核对，请与 Android SDK 的 `apksigner verify --print-certs muse-rooms-vX.Y.Z.apk` 显示的 SHA-256 比较。

```text
e901ffb4561804868e9d433bbaf5b4e73bc75b933afba733fa42d6f426b0cd18
```

## 设置和配对

App 启动后，屏幕会引导你完成设置。

1. 在 [gadgets.muse.ai](https://gadgets.muse.ai/settings/sdk-tokens) 创建 SDK 令牌（`mgst_…`）。
2. 输入令牌。可以在屏幕上输入，也可以用 [muserooms/echo](https://github.com/muserooms/echo) 的 `set-sdk-token.sh --open-pairing`（macOS、Linux）或 `set-sdk-token.ps1 -OpenPairing`（Windows）通过 ADB 发送。输入时脚本会隐藏令牌，因此不会留在命令历史中。
3. 在手机的 Muse App 中，开启 Settings > Devices > Developer mode > Allow community devices，然后添加屏幕上显示的 `MuseGadget…` 设备。
4. 设置用于打开设置的密码（4 至 8 位数字）。如果选择“以后再说”，之后也可以在设置中添加。

完成后会显示待机画面。说“Hey Muse”或轻点屏幕即可交谈。用法请看[使用指南](user-guide.md)。

与同一个 Muse 重新配对时，仍然可以选择在本设备上创建的分支对话，并继续使用之前所选的对话。可以在设置的“使用的对话”中更改。与其他 Muse 配对时，这些分支对话不会出现在列表中。

## 更新

App 会在启动 3 分钟后检查 GitHub Releases，之后每 6 小时检查一次。有新版本时，待机画面底部会显示“有新版本：vX.Y.Z”，轻点即可打开设置。

设置的“系统”中，“软件更新”会显示当前版本或新版本及其日期。下方的“更新内容”会说明有哪些变化（[whats-new.md](whats-new.md)）。按“检查”会立即检查，按“更新”会安装新版本，完成后 App 会重新启动。交谈时不会安装，会等对话结束。也可以问 Muse“有更新吗？”或说“更新 App”。

更新后，App 会在 Echo Show 专用的对话中告诉 Muse 一次 MuseRooms 已更新，并请它重新读取说明，之后 Muse 会按新版本回答。这条消息只包含版本号。

“自动更新”设为“每天”时，App 会在设定的时间（默认凌晨 3 点）自动安装新版本。默认为“每天”。如果只想收到提示，请设为“关闭”。电话或与 Muse 对话期间，会等结束后再安装。

只有安装了发布版 APK，并且 App 是设备所有者（Kiosk）时，才能自行更新。自己构建的 App，或不是设备所有者的 App，不能使用“更新”和“自动更新”。

只有满足以下所有条件，App 才会安装 APK：

- APK 的 SHA-256 与发布页的 `SHA256SUMS` 一致。
- APK 是本 App，并且版本更新。
- APK 的签名证书与已安装的 App 相同。

如需手动更新，请用同样的命令覆盖安装新版本。配对、设置、房间视频和小组件都会保留。

```sh
adb install -r -g muse-rooms-vX.Y.Z.apk
```

如果更新增加了设置项目，App 会在更新后显示一次新增的项目。

## 从 v0.1.x 迁移

从 v0.2.0 起，应用 ID 改为 `io.github.muserooms`（v0.1.x 为 `jp.nuits.echomuse`）。对 Android 来说是另一个 App，因此 v0.1.x 不能自行更新到 v0.2.0。即使显示有新版本，按“更新”也不会安装。

1. 如果已设为专用设备，请趁 v0.1.x 仍在设备上，按照 [kiosk.md](kiosk.md) 彻底停止 Kiosk。
2. 卸载 v0.1.x。配对、设置、房间视频、小组件和密码不会保留。

```sh
adb uninstall jp.nuits.echomuse
```

3. 从“安装 APK”开始安装新版本。重新输入 SDK 令牌并配对；如需专用设备，请再次按照 [kiosk.md](kiosk.md) 设置。

## 从自己构建的 APK 迁移

签名不同的 APK 不能覆盖安装。从自己构建的 APK（例如调试版）换成发布版时，请先卸载。配对、设置、房间视频、小组件和密码都会被删除。如果已设为专用设备，请先按照 [kiosk.md](kiosk.md) 彻底停止 Kiosk。

```sh
adb uninstall io.github.muserooms
```

然后从“安装 APK”开始操作。

## 忘记密码时

可以通过 ADB 清除密码。清除后任何人都能打开设置，请在设置中重新设置密码。

```sh
adb shell am broadcast -n io.github.muserooms/io.github.muserooms.service.AdminCommandReceiver -a io.github.muserooms.ACTION_RESET_PIN
```
