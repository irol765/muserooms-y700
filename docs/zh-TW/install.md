# 安裝

[English](../install.md) · [日本語](../ja/install.md) · [简体中文](../zh-CN/install.md)

本頁說明如何安裝和配對 MuseRooms。如果想自己建置，請看 [development.md](../development.md)（英文）。

## 準備

- 第 1 代或第 2 代 Echo Show 5。需要先解鎖，安裝 Android 11 以上版本（已在 LineageOS 18.1 上測試），並在開發人員選項中開啟 USB 偵錯。本儲存庫不介紹解鎖方法。之後從安裝 LineageOS 到設為 Kiosk 的步驟，請依照 [muserooms/echo](https://github.com/muserooms/echo) 的指南操作（英文），其中也包括安裝 MuseRooms。
- 能執行 `adb` 的電腦（Android SDK Platform-Tools）。
- Muse 帳號，以及手機上的 Muse App。

## 安裝 APK（建議）

建議安裝 [GitHub Releases](https://github.com/muserooms/android/releases) 上已簽章的 APK，由 GitHub Actions 建置並簽章。

1. 將所需版本的 `muse-rooms-vX.Y.Z.apk` 和 `SHA256SUMS` 下載到同一個資料夾。
2. 檢查檔案是否完整。顯示 `OK` 即為正常。

   ```sh
   shasum -a 256 -c SHA256SUMS
   ```

3. 用 USB 連接 Echo Show，然後安裝並啟動 App。

   ```sh
   adb install -r -g muse-rooms-vX.Y.Z.apk
   adb shell appops set io.github.muserooms SYSTEM_ALERT_WINDOW allow
   adb shell am start -n io.github.muserooms/io.github.muserooms.ui.MainActivity
   ```

APK 使用以下憑證簽章。如需核對，請與 Android SDK 的 `apksigner verify --print-certs muse-rooms-vX.Y.Z.apk` 顯示的 SHA-256 比較。

```text
e901ffb4561804868e9d433bbaf5b4e73bc75b933afba733fa42d6f426b0cd18
```

## 設定和配對

App 啟動後，螢幕會引導你完成設定。

1. 在 [gadgets.muse.ai](https://gadgets.muse.ai/settings/sdk-tokens) 建立 SDK 權杖（`mgst_…`）。
2. 輸入權杖。可以在螢幕上輸入，也可以用 [muserooms/echo](https://github.com/muserooms/echo) 的 `set-sdk-token.sh --open-pairing`（macOS、Linux）或 `set-sdk-token.ps1 -OpenPairing`（Windows）透過 ADB 傳送。輸入時腳本會隱藏權杖，因此不會留在指令歷史中。
3. 在手機的 Muse App 中，開啟 Settings > Devices > Developer mode > Allow community devices，然後加入螢幕上顯示的 `MuseGadget…` 裝置。
4. 設定用於開啟設定的密碼（4 至 8 位數字）。如果選擇「以後再說」，之後也可以在設定中加入。

完成後會顯示待機畫面。說「Hey Muse」或點一下螢幕即可交談。用法請看[使用指南](user-guide.md)。

與同一個 Muse 重新配對時，仍然可以選擇在本裝置上建立的分支對話，並繼續使用之前所選的對話。可以在設定的「使用的對話」中變更。與其他 Muse 配對時，這些分支對話不會出現在列表中。

## 更新

App 會在啟動 3 分鐘後檢查 GitHub Releases，之後每 6 小時檢查一次。有新版本時，待機畫面底部會顯示「有新版本：vX.Y.Z」，點一下即可開啟設定。

設定的「系統」中，「軟體更新」會顯示目前版本或新版本及其日期。下方的「更新內容」會說明有哪些變化（[whats-new.md](whats-new.md)）。按「檢查」會立即檢查，按「更新」會安裝新版本，完成後 App 會重新啟動。交談時不會安裝，會等對話結束。也可以問 Muse「有更新嗎？」或說「更新 App」。

更新後，App 會在 Echo Show 專用的對話中告訴 Muse 一次 MuseRooms 已更新，並請它重新讀取說明，之後 Muse 會按新版本回答。這條消息只包含版本號。

「自動更新」設為「每天」時，App 會在設定的時間（預設凌晨 3 點）自動安裝新版本。預設為「每天」。如果只想收到提示，請設為「關閉」。通話或與 Muse 對話期間，會等結束後再安裝。

只有安裝了發布版 APK，並且 App 是裝置擁有者（Kiosk）時，才能自行更新。自己建置的 App，或不是裝置擁有者的 App，不能使用「更新」和「自動更新」。

只有滿足以下所有條件，App 才會安裝 APK：

- APK 的 SHA-256 與發布頁的 `SHA256SUMS` 一致。
- APK 是本 App，並且版本更新。
- APK 的簽章憑證與已安裝的 App 相同。

如需手動更新，請用同樣的指令覆蓋安裝新版本。配對、設定、房間影片和小工具都會保留。

```sh
adb install -r -g muse-rooms-vX.Y.Z.apk
```

如果更新增加了設定項目，App 會在更新後顯示一次新增的項目。

## 從 v0.1.x 轉移

從 v0.2.0 起，應用程式 ID 改為 `io.github.muserooms`（v0.1.x 為 `jp.nuits.echomuse`）。對 Android 來說是另一個 App，因此 v0.1.x 不能自行更新到 v0.2.0。即使顯示有新版本，按「更新」也不會安裝。

1. 如果已設為專用裝置，請趁 v0.1.x 仍在裝置上，按照 [kiosk.md](kiosk.md) 徹底停止 Kiosk。
2. 解除安裝 v0.1.x。配對、設定、房間影片、小工具和密碼不會保留。

```sh
adb uninstall jp.nuits.echomuse
```

3. 從「安裝 APK」開始安裝新版本。重新輸入 SDK 權杖並配對；如需專用裝置，請再次按照 [kiosk.md](kiosk.md) 設定。

## 從自己建置的 APK 轉移

簽章不同的 APK 不能覆蓋安裝。從自己建置的 APK（例如偵錯版）換成發布版時，請先解除安裝。配對、設定、房間影片、小工具和密碼都會被刪除。如果已設為專用裝置，請先按照 [kiosk.md](kiosk.md) 徹底停止 Kiosk。

```sh
adb uninstall io.github.muserooms
```

然後從「安裝 APK」開始操作。

## 忘記密碼時

可以透過 ADB 清除密碼。清除後任何人都能開啟設定，請在設定中重新設定密碼。

```sh
adb shell am broadcast -n io.github.muserooms/io.github.muserooms.service.AdminCommandReceiver -a io.github.muserooms.ACTION_RESET_PIN
```
