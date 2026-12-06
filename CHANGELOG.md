## [4.1.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v4.1.0-dev.1...v4.1.0-dev.2) (2026-12-06)

> [!WARNING]
> **Alpha Test Build**: This is an experimental alpha pre-release (`4.1.0-dev.2`) for testing Web Clipboard File Transfer security, integrity, and reliability improvements. It may contain bugs or breaking changes.
>
> **Alpha 測試版本警告**: 此版本為實驗性測試預覽版（v4.1.0-dev.2），用於測試網頁剪貼簿檔案傳輸的安全性、資料完整性與穩定性改善。可能包含不穩定因素或潛在問題，歡迎測試並回報回饋！

### 🐛 Bug Fixes & Improvements

* **File Transfer Security:** tightened request header limits, per-client stream/upload tracking and abort handling, and incoming offer slot verification across `ClipboardSyncWebPortal`, `IncomingOfferRegistry`, `FileUploadHandler`, and `FileStreamHandler`.
* **Data Integrity & Leak Prevention:** added atomic `.part`-to-final unique file naming in `DirectFileUploadSink`, safe RFC 3986 filename decoding and UTF-8 truncation, explicit HTTP 507 storage-full handling, proper executor/lock shutdowns, and notification tag cleanup across the file-transfer pipeline.
* **Reliability, Performance & Limits:** added HTTP keep-alive support for non-streaming portal routes, configurable max file size limits (`WebClipboardPreferences`), `DELETE /files/batch/<id>` handling, and MIME-verified clipboard image detection in `ClipboardSyncService` and `GboardWebClipboardCaptureBootstrap`.

### 🐛 錯誤修復與改善

* **檔案傳輸安全性強化:** 加強 HTTP 標頭數量與大小限制、依用戶端追蹤並中止傳輸與上傳，並在 `ClipboardSyncWebPortal`、`IncomingOfferRegistry`、`FileUploadHandler` 與 `FileStreamHandler` 中加入傳入檔案槽位驗證。
* **資料完整性與資源洩漏修復:** 於 `DirectFileUploadSink` 加入 `.part` 暫存檔轉正式檔的原子化防衝突命名、安全的 RFC 3986 檔名解碼與 UTF-8 截斷、明確的 HTTP 507 儲存空間不足回應、執行緒與鎖定控制器正常釋放，以及通知標籤清理。
* **穩定性、效能與上限控制:** 為非串流網頁入口路由加入 HTTP Keep-Alive 支援、新增可設定的檔案大小上限（`WebClipboardPreferences`）、支援 `DELETE /files/batch/<id>` 批次刪除，並於 `ClipboardSyncService` 與 `GboardWebClipboardCaptureBootstrap` 加入 MIME 類型驗證以精準偵測剪貼簿圖片。

## [4.1.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.12...v4.1.0-dev.1) (2026-11-12)

> [!WARNING]
> **Alpha Test Build**: This is an experimental alpha pre-release (`4.1.0-dev.1`) for testing Flow Mode enhancements and new features. It may contain bugs or breaking changes.
>
> **Alpha 測試版本警告**: 此版本為實驗性測試預覽版（v4.1.0-dev.1），用於測試極速輸入動畫改善等新功能。可能包含不穩定因素或潛在問題，歡迎測試並回報回饋！

### 🐛 Bug Fixes & Improvements

* **Flow Mode Detection:** improved typing burst detection accuracy, responsiveness, and gesture event processing in `GboardFlowModeDetector`.
* **Keyboard Body Selection:** refined keyboard body view selection and fallback hierarchy in `GboardFlowModeRuntime` to ensure reliable particle animation alignment across various keyboard layouts.
* **Overall Stability:** enhanced overlay lifecycle management and Direct Boot safety guards in `GboardFlowModeOverlay`.

### 🐛 錯誤修復與改善

* **極速輸入動畫偵測 (Flow Mode):** 提升 `GboardFlowModeDetector` 輸入爆發判定準確度、即時反饋與手勢事件處理效能。
* **鍵盤主體視圖選取:** 最佳化 `GboardFlowModeRuntime` 鍵盤主體視圖選取邏輯與備用層級，確保粒子動畫在各類鍵盤佈局下精準對齊。
* **整體穩定性提升:** 強化 `GboardFlowModeOverlay` 覆蓋層生命週期管理與 Direct Boot 保護機制。

## [4.0.0-dev.12](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.11...v4.0.0-dev.12) (2026-11-08)

> [!WARNING]
> **Alpha Test Build**: This is an experimental alpha pre-release (`4.0.0-dev.12`) for testing Web Clipboard File Transfer and new features. It may contain bugs or breaking changes.
>
> **Alpha 測試版本警告**: 此版本為實驗性測試預覽版（v4.0.0-dev.12），用於測試網頁剪貼簿檔案傳輸等新功能。可能包含不穩定因素或潛在問題，歡迎測試並回報回饋！

### ⚡ Performance & Transfer Optimizations

* **Throughput & Buffer Scaling:** increased stream and upload buffers to 512 KB, enabled `TCP_NODELAY`, and tuned socket send/receive buffer sizes for significantly faster transfer speeds.
* **Notification & State Throttling:** throttled progress tracking and notification updates to 500 ms intervals during active file streaming to minimize CPU and IPC overhead.
* **Storage Sink Efficiency:** avoided redundant file channel repositioning and seek operations in `DirectFileUploadSink` and `MediaStoreUploadSink`.

### ⚡ 效能與傳輸最佳化

* **傳輸吞吐量與緩衝區擴展:** 將串流與上傳緩衝區提升至 512 KB，啟用 `TCP_NODELAY` 並最佳化通訊端緩衝區大小以大幅提升傳輸速度。
* **通知與狀態節流:** 將檔案串流期間的進度記錄與通知更新節流至 500 ms 間隔，減少 CPU 與 IPC 開銷。
* **儲存接收器效率改善:** 於 `DirectFileUploadSink` 與 `MediaStoreUploadSink` 中避免多餘的檔案指標重設與 seek 呼叫。

## [4.0.0-dev.11](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.10...v4.0.0-dev.11) (2026-11-08)

> [!WARNING]
> **Alpha Test Build**: This is an experimental alpha pre-release (`4.0.0-dev.11`) for testing Web Clipboard File Transfer and new features. It may contain bugs or breaking changes.
>
> **Alpha 測試版本警告**: 此版本為實驗性測試預覽版（v4.0.0-dev.11），用於測試網頁剪貼簿檔案傳輸等新功能。可能包含不穩定因素或潛在問題，歡迎測試並回報回饋！

### 🐛 Bug Fixes & Stability

* **Upload Handler Context Resolution:** safely resolve application context from `FileTransferNotificationManager` when context is null in `FileUploadHandler`.
* **Sink Fallback Safety:** ensure reliable initialization and safe fallback between `MediaStoreUploadSink` and `DirectFileUploadSink`.

### 🐛 錯誤修復與穩定性

* **檔案上傳處理器 Context 解析:** 當 `FileUploadHandler` 的 Context 為空時，安全自 `FileTransferNotificationManager` 取得 Application Context。
* **儲存接收器備用機制安全防護:** 確保 `MediaStoreUploadSink` 與 `DirectFileUploadSink` 之間的切換與初始化更加穩定可靠。

## [4.0.0-dev.10](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.9...v4.0.0-dev.10) (2026-11-08)

> [!WARNING]
> **Alpha Test Build**: This is an experimental alpha pre-release (`4.0.0-dev.10`) for testing Web Clipboard File Transfer and new features. It may contain bugs or breaking changes.
>
> **Alpha 測試版本警告**: 此版本為實驗性測試預覽版（v4.0.0-dev.10），用於測試網頁剪貼簿檔案傳輸等新功能。可能包含不穩定因素或潛在問題，歡迎測試並回報回饋！

### 🐛 Bug Fixes & Improvements

* **Web Clipboard Image Handling:** prevent inadvertent fallback to text representation when an image clip is active in the clipboard.
* **Real-time Image Notifications:** broadcast `hasImage` flag in Server-Sent Events (SSE) stream so connected web clients can immediately reflect image availability.

### 🐛 錯誤修復與改善

* **網頁剪貼簿圖片處理:** 修復剪貼簿包含圖片時可能非預期回退為文字內容的問題，確保圖片剪貼正確處理。
* **即時圖片狀態通知:** 於 SSE (Server-Sent Events) 事件流中廣播 `hasImage` 狀態，使連線之網頁端可即時獲知圖片剪貼狀態。

## [4.0.0-dev.9](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.8...v4.0.0-dev.9) (2026-11-08)

> [!WARNING]
> **Alpha Test Build**: This is an experimental alpha pre-release (`4.0.0-dev.9`) for testing Web Clipboard File Transfer and new features. It may contain bugs or breaking changes.
>
> **Alpha 測試版本警告**: 此版本為實驗性測試預覽版（v4.0.0-dev.9），用於測試網頁剪貼簿檔案傳輸等新功能。可能包含不穩定因素或潛在問題，歡迎測試並回報回饋！

### 🐛 Fixes & Improvements

* **Direct File Upload Sink:** added `DirectFileUploadSink` as a robust fallback storage sink when MediaStore insertion or URI creation fails.
* **Storage Permissions:** declared storage permissions (`READ_EXTERNAL_STORAGE`, `WRITE_EXTERNAL_STORAGE`) in the manifest for compatible file transfer access across API levels.
* **MediaStore Open Mode:** fixed open mode in `MediaStoreUploadSink` to ensure reliable writing of incoming files to shared media collections.

### 🐛 修復與改善

* **直接檔案上傳接收器 (Direct File Upload Sink):** 新增 `DirectFileUploadSink`，在 MediaStore 建立或寫入失敗時作為可靠的備用儲存機制。
* **儲存權限宣告:** 於資訊清單中宣告儲存讀寫權限（`READ_EXTERNAL_STORAGE`、`WRITE_EXTERNAL_STORAGE`），提升跨 Android 版本檔案接收相容性。
* **MediaStore 開啟模式修復:** 修正 `MediaStoreUploadSink` 中的檔案開啟模式，確保接收檔案能穩定寫入共用儲存空間。

## [4.0.0-dev.8](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.7...v4.0.0-dev.8) (2026-11-08)

> [!WARNING]
> **Alpha Test Build**: This is an experimental alpha pre-release (`4.0.0-dev.8`) for testing Web Clipboard File Transfer and new features. It may contain bugs or breaking changes.
>
> **Alpha 測試版本警告**: 此版本為實驗性測試預覽版（v4.0.0-dev.8），用於測試網頁剪貼簿檔案傳輸等新功能。可能包含不穩定因素或潛在問題，歡迎測試並回報回饋！

### ✨ New Features & Improvements

* **Web Clipboard Consent Engine & Offer Gating:** introduced `IncomingOfferRegistry` to gate and require user confirmation on the phone before accepting incoming file transfers.
* **Notifications & Permissions:** added a dedicated file offers notification channel with interactive accept/reject actions, and declared `POST_NOTIFICATIONS` permission in manifest for Android 13+ support.
* **Storage Reliability:** improved error handling to reliably return HTTP 5xx responses when MediaStore or storage sinks fail.

### ✨ 新功能與改善

* **網頁剪貼簿傳輸確認與閘道控制 (Consent Engine):** 新增 `IncomingOfferRegistry`，在手機接收來自網頁端的檔案傳輸前進行閘道管控與確認機制。
* **通知與權限強化:** 新增專屬傳輸請求通知管道與互動式確認/拒絕操作，並於資訊清單中宣告 `POST_NOTIFICATIONS` 權限（相容 Android 13+）。
* **儲存穩定性提升:** 完善錯誤處理機制，於 MediaStore 或儲存空間寫入失敗時回傳 HTTP 5xx 錯誤碼。

## [4.0.0-dev.7](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.6...v4.0.0-dev.7) (2026-11-08)

> [!WARNING]
> **Alpha Test Build**: This is an experimental alpha pre-release (`4.0.0-dev.7`) for testing Web Clipboard File Transfer and new features. It may contain bugs or breaking changes.
>
> **Alpha 測試版本警告**: 此版本為實驗性測試預覽版（v4.0.0-dev.7），用於測試網頁剪貼簿檔案傳輸等新功能。可能包含不穩定因素或潛在問題，歡迎測試並回報回饋！

### ✨ New Features

* **Web Clipboard File Transfer:** bidirectional file transfer support between phone and desktop browser.
* **Upload Receiver:** upload files directly from desktop browser to phone storage with `ActiveUploadRegistry`, `FileUploadHandler`, and `MediaStoreUploadSink`.
* **Share to Web:** share files from phone apps via system share sheet to connected web browser sessions.
* **Security & Reliability:** pairing brute-force protection with IP rate limiting and constant-time auth, single-writer upload takeover, idle lock timeouts, and upload idempotency caching.
* **Notifications & Settings:** status notifications for incoming file transfers and settings toggle in Gboard preferences.

### ✨ 新功能

* **網頁剪貼簿檔案傳輸 (Web Clipboard File Transfer):** 支援手機與電腦瀏覽器之間的雙向檔案傳輸。
* **檔案上傳接收器:** 支援由電腦瀏覽器直接上傳檔案並儲存至手機儲存空間。
* **分享發送至網頁:** 透過系統分享選單直接將手機檔案傳送至已配對的網頁端。
* **安全性與可靠性:** 配對防暴力破解（IP 速率限制與常數時間驗證）、單一寫入鎖定、閒置超時與上傳冪等快取。
* **通知與設定:** 檔案接收通知顯示以及 Gboard 偏好設定中的檔案傳輸開關。

## [4.0.0-dev.6](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.5...v4.0.0-dev.6) (2026-10-28)

### 🚀 Updated App Support & Compatibility

* **Gboard:** update supported Gboard version to `18.5.4.993608717-release-arm64-v8a`.
* **Swipe Down to Dismiss Keyboard:** add swipe down gesture to dismiss keyboard with anti-accidental dismiss guards and Direct Boot safety.
* **AMOLED Pure Black Theme & Monet Keys:** update GM3 color token pipeline (`Lrmt;`) for Gboard 18.5.4 compatibility.
* **Shotgun Keyboard:** update reflection discovery for 18.5.4 gesture dispatcher (`qil`), key ID (`f`), and action data (`qbc`).
* **Web Clipboard:** verified and preserved phone-hosted Web Clipboard, pairing service, and Quick Settings Tile.
* **Branding:** updated repository URLs and author links to Burhanverse.

### 🚀 支援版本與功能更新

* **Gboard:** 更新支援的 Gboard 版本至 `18.5.4.993608717-release-arm64-v8a`。
* **向下滑動關閉鍵盤:** 新增向下滑動關閉鍵盤功能並包含防誤觸及 Direct Boot 保護。
* **AMOLED 主題:** 完整適配 Gboard 18.5.4 GM3 色彩管線（`Lrmt;`）。
* **散彈槍擊鍵音效:** 適配 18.5.4 鍵盤分派器、按鍵 ID 與按鍵動作資料結構。
* **網頁剪貼簿 (Web Clipboard):** 完整保留手機端自架伺服器、網頁同步與快速設定開關。
* **品牌資訊:** 更新專案儲存庫與作者連結至 Burhanverse。

## [4.0.0-dev.5](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.4...v4.0.0-dev.5) (2026-10-25)

### 🚀 Updated App Support

* **Gboard:** update the supported Gboard version to `18.5.4.993608717-release-arm64-v8a`.

### 🚀 支援版本更新

* **Gboard:** 更新支援的 Gboard 版本至 `18.5.4.993608717-release-arm64-v8a`。

## [4.0.0-dev.4](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.3...v4.0.0-dev.4) (2026-10-24)

### 🐛 Bug Fixes

* **Gboard:** fix the occasionally blank shortcut toolbar when opening the keyboard with Rambler enabled.
* **Gboard:** remove the `Hyperspeed Typing Animation` patch because Gboard 18.5.3 no longer includes its core implementation.

### 🐛 修復

* **Gboard:** 修復啟用 Rambler 時，開啟鍵盤後快捷工具列偶爾空白的問題。
* **Gboard:** 移除 `Hyperspeed Typing Animation` Patch，因 Gboard 18.5.3 已移除所需的核心實作。

## [4.0.0-dev.3](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.2...v4.0.0-dev.3) (2026-10-23)

### 🐛 Bug Fixes

* **Gboard:** fix runtime settings access before the first unlock after boot to prevent errors when swiping down to dismiss the keyboard.

### 🐛 修復

* **Gboard:** 修復開機後首次解鎖前，向下滑動關閉鍵盤功能存取設定時可能發生的錯誤。

## [4.0.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v4.0.0-dev.1...v4.0.0-dev.2) (2026-10-23)

### 🐛 Bug Fixes

* **Gboard:** fix the `Zhuyin Bottom Row Key Sizes` patch so bottom-row keys retain their configured sizes while typing on the Zhuyin keyboard.

### 🐛 修復

* **Gboard:** 修復「注音底排按鍵大小」Patch 在注音輸入時無法維持自訂按鍵大小的問題。

## [4.0.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v3.13.0...v4.0.0-dev.1) (2026-10-22)

### 🐛 Bug Fixes

* **Gboard:** eliminate brief white or dark background flashes when opening or switching keyboards with custom opacity enabled.
* **Gboard:** fix black borders around keyboard corners when adjusting custom opacity.

### 🚀 Updated App Support

* **Gboard:** update the supported Gboard version to `18.5.3.993608717-release-arm64-v8a`.

### 🐛 修復

* **Gboard:** 修復啟用自訂透明度後，開啟或切換鍵盤時背景短暫閃白或閃黑的問題。
* **Gboard:** 修復調整自訂透明度時，鍵盤邊角出現黑邊的問題。

### 🚀 支援版本更新

* **Gboard:** 更新支援的 Gboard 版本至 `18.5.3.993608717-release-arm64-v8a`。

## [3.13.0-dev.8](https://github.com/maxcodl/shotgun-patches/compare/v3.13.0-dev.7...v3.13.0-dev.8) (2026-10-18)

### 🐛 Bug Fixes

* **Gboard (Web Clipboard):** the phone-side service now starts again after the phone reboots. Before, it stayed off after a reboot while the toggle still showed on.

### 🐛 修復

* **Gboard (Web Clipboard):** 手機重新開機後，手機端服務會自動重新啟動。先前重新開機後服務不會啟動，但開關仍顯示為開啟。

## [3.13.0-dev.7](https://github.com/maxcodl/shotgun-patches/compare/v3.13.0-dev.6...v3.13.0-dev.7) (2026-10-14)

### ✨ New Features

* **Gboard:** add the `AMOLED Monet Keys` patch. On top of `AMOLED Pure Black Theme`, it adds sliders for Background tint, Key tint (0-200), Function key tint (0-200) and Text accent, so the keyboard can be pure black while keys, Shift/Backspace/?123 and icons keep a Monet tint.
* **Gboard:** the Patches settings pages now follow your Material You colours on Android 12+ instead of fixed blue.
* **Gboard:** add a `Monet` colour option for the `G Logo on Spacebar` patch, using your system accent colour.

### 🐛 Bug Fixes

* **Gboard (Web Clipboard):** the phone-side service now runs as a `connectedDevice` foreground service, so Android no longer stops it after the 6-hour `dataSync` limit while the toggle stays on.

### ✨ 新功能

* **Gboard:** 新增 `AMOLED Monet Keys` Patch。搭配 `AMOLED Pure Black Theme`，提供背景色調、按鍵色調（0-200）、功能鍵色調（0-200）與文字輔色滑桿，讓鍵盤保持純黑背景，同時按鍵、Shift/刪除/?123 與圖示保留 Monet 色調。
* **Gboard:** Patches 設定頁面在 Android 12 以上改為跟隨 Material You 動態色彩，不再使用固定藍色。
* **Gboard:** `G Logo on Spacebar` Patch 新增 `Monet` 顏色選項，使用系統強調色。

### 🐛 修復

* **Gboard (Web Clipboard):** 手機端服務改為 `connectedDevice` 前景服務，不再於 6 小時 `dataSync` 限制後被 Android 停止（開關仍顯示為開啟）。

## [3.13.0](https://github.com/Burhanverse/shotgun-patches/compare/v3.12.0...v3.13.0) (2026-10-15)

### ✨ New Features

* **Gboard:** add the `Swipe Down to Dismiss Keyboard` patch, allowing you to dismiss the keyboard by swiping down from the suggestion strip or toolbar.

### 🐛 Bug Fixes

* **Gboard:** fix an issue where the `Frosted Glass` patch could cause the keyboard to crash when entering the password upon device startup (Direct Boot).
* **Gboard:** fix the `Swipe Down to Dismiss Keyboard` patch to prevent accidental dismissal during toolbar icon sorting and candidate drag-to-delete.

### ✨ 新功能

* **Gboard:** 新增 `Swipe Down to Dismiss Keyboard` Patch，支援從建議列或工具列向下滑動以關閉鍵盤。

### 🐛 修復

* **Gboard:** 修復 `Frosted Glass` Patch 在裝置開機輸入密碼時（Direct Boot）可能導致鍵盤崩潰的問題。
* **Gboard:** 修復 `Swipe Down to Dismiss Keyboard` Patch，避免在排序工具列圖示及拖曳候選字刪除時誤觸關閉鍵盤。

## [3.13.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v3.13.0-dev.1...v3.13.0-dev.2) (2026-10-14)

### 🐛 Bug Fixes

* **Gboard:** fix the `Swipe Down to Dismiss Keyboard` patch to prevent accidental dismissal during toolbar icon sorting and candidate drag-to-delete.

### 🐛 修復

* **Gboard:** 修復 `Swipe Down to Dismiss Keyboard` Patch，避免在排序工具列圖示及拖曳候選字刪除時誤觸關閉鍵盤。

## [3.13.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v3.12.1-dev.1...v3.13.0-dev.1) (2026-10-14)

### ✨ New Features

* **Gboard:** add the `Swipe Down to Dismiss Keyboard` patch, allowing you to dismiss the keyboard by swiping down from the suggestion strip or toolbar.

### ✨ 新功能

* **Gboard:** 新增 `Swipe Down to Dismiss Keyboard` Patch，支援從建議列或工具列向下滑動以關閉鍵盤。

## [3.12.1-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v3.12.0...v3.12.1-dev.1) (2026-10-13)

### 🐛 Bug Fixes

* **Gboard:** fix an issue where the `Frosted Glass` patch could cause the keyboard to crash when entering the password upon device startup (Direct Boot).

### 🐛 修復

* **Gboard:** 修復 `Frosted Glass` Patch 在裝置開機輸入密碼時（Direct Boot）可能導致鍵盤崩潰的問題。

## [3.12.0](https://github.com/Burhanverse/shotgun-patches/compare/v3.11.0...v3.12.0) (2026-10-04)

### ✨ New Features

* **Gboard:** add the `Frosted Glass` patch, bringing real-time background blur and customizable theme transparency to the keyboard. 👀

### ✨ 新功能

* **Gboard:** 新增 `Frosted Glass` Patch，為鍵盤加入即時背景模糊效果，並支援自訂主題透明度。👀

## [3.12.0-dev.5](https://github.com/Burhanverse/shotgun-patches/compare/v3.11.0-dev.3...v3.12.0-dev.5) (2026-10-01)

### ✨ New Features

* **Gboard:** add the `Frosted Glass` patch, bringing real-time background blur and customizable theme transparency to the keyboard. 👀
* **Gboard:** add the `Toolbar Editing Buttons` patch, which adds Select all, Copy, Cut, and Paste actions to the toolbar menu.
* **Gboard:** add the `Custom Theme` patch, supporting custom ZIP theme imports and a selection of beautiful themes from Rboard's official repository.
* **Gboard:** add the `AMOLED Pure Black Theme` patch with AMOLED overrides and preference settings.
* **Gboard:** preserved custom `Shotgun Keyboard` patch with audio effects and settings.

### 🐛 Bug Fixes

* **Gboard:** fix an issue where `Custom Symbols` history entries were incorrectly saved to `Emoticon` history.
* **AMOLED Theme:** extract AMOLED theme override bytecode logic into a helper method.

### ✨ 新功能

* **Gboard:** 新增 `Frosted Glass` Patch，為鍵盤加入即時背景模糊效果，並支援自訂主題透明度。👀
* **Gboard:** 新增 `Toolbar Editing Buttons` Patch，將「全選」、「複製」、「剪下」與「貼上」操作加入工具列選單。
* **Gboard:** 新增 `Custom Theme` Patch，支援匯入自訂 ZIP 主題，也能從 Rboard 官方儲存庫匯入精美主題。
* **Gboard:** 新增 `AMOLED Pure Black Theme` Patch，提供 AMOLED 覆蓋與偏好設定。
* **Gboard:** 完整保留自訂 `Shotgun Keyboard` 散彈槍鍵盤音效與設定。

### 🐛 錯誤修復

* **Gboard:** 修復 `Custom Symbols` 歷史記錄誤寫入 `Emoticon` 歷史記錄的問題。
* **AMOLED Theme:** 將 AMOLED 主題覆寫位元組碼邏輯提煉為輔助方法。

## [3.11.0-dev.3](https://github.com/Burhanverse/shotgun-patches/compare/v3.11.0-dev.2...v3.11.0-dev.3) (2026-09-16)

### 🐛 Bug Fixes

* **AMOLED Theme:** extract AMOLED theme override bytecode logic into a helper method.

### 🐛 錯誤修復

* **AMOLED Theme:** 將 AMOLED 主題覆寫位元組碼邏輯提煉為輔助方法。

## [3.11.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v3.11.0-dev.1...v3.11.0-dev.2) (2026-09-16)

### 🐛 Bug Fixes

* **AMOLED Theme:** replace AMOLED theme override runtime call with active status check and direct color assignments.

### 🐛 錯誤修復

* **AMOLED Theme:** 將 AMOLED 主題覆寫執行期呼叫替換為啟用狀態檢查與直接顏色賦值。

## [3.11.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v3.10.0-dev.11...v3.11.0-dev.1) (2026-09-16)

### ✨ New Features

* **Gboard:** add AMOLED pure black theme patch with AMOLED overrides and preference settings.

### ✨ 新功能

* **Gboard:** 新增 AMOLED 純黑主題 Patch，提供 AMOLED 覆蓋與偏好設定。

## [3.10.0-dev.11](https://github.com/Burhanverse/shotgun-patches/compare/v3.10.0-dev.10...v3.10.0-dev.11) (2026-09-16)

### ♻️ Code Refactoring

* **Web Clipboard / LAN FTP:** consolidate mDNS removal and clean up preferences into squashed patch release.

### ♻️ 程式碼重構

* **Web Clipboard / LAN FTP:** 整合移除 mDNS 與清理偏好設定至壓縮整理後的 Patch 版本。

## [3.10.0-dev.10](https://github.com/Burhanverse/shotgun-patches/compare/v3.10.0-dev.5...v3.10.0-dev.10) (2026-09-16)

### ♻️ Code Refactoring

* **Web Clipboard / LAN FTP:** remove mDNS advertisers and clean up unused preferences.

### ♻️ 程式碼重構

* **Web Clipboard / LAN FTP:** 移除 mDNS 廣播器並清理未使用的偏好設定。

## [3.10.0-dev.4](https://github.com/Burhanverse/shotgun-patches/compare/v3.10.0-dev.3...v3.10.0-dev.4) (2026-09-15)

### ✨ New Features

* **Gboard:** add the `Backup & Restore` patch for exporting and restoring all patch settings, and for backing up, comparing, and restoring Gboard's PB/XML flag stores.
* **Gboard:** add the `Simple Calculator` patch. Enter an expression directly to display both the expression and its result in Gboard's suggestion strip.
* **Gboard:** add the `FTP Server` patch, providing a LAN FTP server for browsing and transferring files with resume support.
* **Gboard:** preserved the custom `Shotgun Keyboard` patch with audio effects and settings.

### 🐛 Bug Fixes

* **Web Clipboard:** update tile activation logic to fallback to service running state and improve service detection.

### ✨ 新功能

* **Gboard:** 新增 `Backup & Restore` Patch，可匯出與還原所有 Patch 設定，並支援備份、比較及還原 Gboard 的 PB/XML flag store。
* **Gboard:** 新增 `Simple Calculator` Patch；直接輸入算式，即可在 Gboard 推薦列顯示算式與計算結果。
* **Gboard:** 新增 `FTP Server` Patch，提供區域網路 FTP 伺服器，支援檔案瀏覽、傳輸與續傳。
* **Gboard:** 保留自訂 `Shotgun Keyboard` Patch，包含音效與設定功能。

### 🐛 修復

* **Web Clipboard:** 更新 tile 啟動邏輯，改為以服務運行狀態為後備，並改善服務偵測機制。

## [3.10.0-dev.3](https://github.com/Burhanverse/shotgun-patches/compare/v3.9.0...v3.10.0-dev.3) (2026-09-01)

### ✨ New Features

* **Gboard:** add the `Backup & Restore` patch for exporting and restoring all patch settings, and for backing up, comparing, and restoring Gboard's PB/XML flag stores.

### ✨ 新功能

* **Gboard:** 新增 `Backup & Restore` Patch，可匯出與還原所有 Patch 設定，並支援備份、比較及還原 Gboard 的 PB/XML flag store。

## [3.9.0](https://github.com/Burhanverse/shotgun-patches/compare/v3.8.0...v3.9.0) (2026-09-01)

### ✨ New Features

* **Gboard:** add the `Simple Calculator` patch. Enter an expression directly to display both the expression and its result in Gboard's suggestion strip.

### ✨ 新功能

* **Gboard:** 新增 `Simple Calculator` Patch；直接輸入算式，即可在 Gboard 推薦列顯示算式與計算結果。

## [3.9.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v3.8.0...v3.9.0-dev.1) (2026-09-01)

### ✨ New Features

* **Gboard:** add the `Simple Calculator` patch. Enter an expression directly to display both the expression and its result in Gboard's suggestion strip.

### ✨ 新功能

* **Gboard:** 新增 `Simple Calculator` Patch；直接輸入算式，即可在 Gboard 推薦列顯示算式與計算結果。

## [3.8.0](https://github.com/Burhanverse/shotgun-patches/compare/v3.7.0...v3.8.0) (2026-08-31)

### ✨ New Features

* **Gboard:** add the `FTP Server` patch, providing a LAN FTP server for browsing and transferring files with resume support. Why would a keyboard app need an FTP server? You're right—it doesn't, but I do 😂

### 🐛 Bug Fixes

* **Gboard:** fix an issue in the `Long-Press Editing Shortcuts` patch that could occasionally enter unintended text when switching languages.

### ✨ 新功能

* **Gboard:** 新增 `FTP Server` Patch，提供區域網路 FTP 伺服器，支援檔案瀏覽、傳輸與續傳。為什麼鍵盤 App 會需要 FTP 伺服器？沒錯，鍵盤不需要，但我需要 😂

### 🐛 修復

* **Gboard:** 修復 `Long-Press Editing Shortcuts` Patch 在某些情況下切換語言時會意外輸入文字的問題。

## [3.8.0-dev.3](https://github.com/Burhanverse/shotgun-patches/compare/v3.7.0...v3.8.0-dev.3) (2026-08-31)

### ✨ New Features

* **Gboard:** add the `FTP Server` patch, providing a LAN FTP server for browsing and transferring files with resume support. Why would a keyboard app need an FTP server? You're right—it doesn't, but I do 😂

### 🐛 Bug Fixes

* **Gboard:** fix an issue in the `Long-Press Editing Shortcuts` patch that could occasionally enter unintended text when switching languages.

### ✨ 新功能

* **Gboard:** 新增 `FTP Server` Patch，提供區域網路 FTP 伺服器，支援檔案瀏覽、傳輸與續傳。為什麼鍵盤 App 會需要 FTP 伺服器？沒錯，鍵盤不需要，但我需要 😂

### 🐛 修復

* **Gboard:** 修復 `Long-Press Editing Shortcuts` Patch 在某些情況下切換語言時會意外輸入文字的問題。

## [3.7.0](https://github.com/Burhanverse/shotgun-patches/compare/v3.6.0...v3.7.0) (2026-08-30)

### ✨ New Features

* **Gboard:** expand the `Long-Press Editing Shortcuts` patch to support additional keyboard layouts.

* **Gboard:** expand the `Long-Press Editing Shortcuts` patch with globe-key drag shortcuts. Press and hold the globe key, then drag to the corresponding letter to trigger an editing action—for example, drag to `C` to copy.

### 🐛 Bug Fixes

* **Gboard:** fix the `Long-Press Editing Shortcuts` patch so `Copy` and `Cut` do nothing when the target text is empty, preventing empty copy or cut operations.

### ✨ 新功能

* **Gboard:** 擴充 `Long-Press Editing Shortcuts` Patch，現在支援更多鍵盤配置。

* **Gboard:** 擴充 `Long-Press Editing Shortcuts` Patch，新增地球鍵拖曳快捷操作；按住地球鍵後拖曳至對應字母，即可執行編輯操作，例如拖曳至 `C` 即可複製。

### 🐛 修復

* **Gboard:** 修復 `Long-Press Editing Shortcuts` Patch：當要複製或剪下的文字為空字串時，不再執行 `Copy` 或 `Cut`，避免空內容的複製／剪下操作。

## [3.7.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v3.7.0-dev.1...v3.7.0-dev.2) (2026-08-30)

### ✨ New Features

* **Gboard:** expand the `Long-Press Editing Shortcuts` patch to support additional keyboard layouts.

### ✨ 新功能

* **Gboard:** 擴充 `Long-Press Editing Shortcuts` Patch，現在支援更多鍵盤配置。

## [3.7.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v3.6.0-dev.2...v3.7.0-dev.1) (2026-08-28)

### ✨ New Features

* **Gboard:** expand the `Long-Press Editing Shortcuts` patch with globe-key drag shortcuts. Press and hold the globe key, then drag to the corresponding letter to trigger an editing action—for example, drag to `C` to copy.

### 🐛 Bug Fixes

* **Gboard:** fix the `Long-Press Editing Shortcuts` patch so `Copy` and `Cut` do nothing when the target text is empty, preventing empty copy or cut operations.

### ✨ 新功能

* **Gboard:** 擴充 `Long-Press Editing Shortcuts` Patch，新增地球鍵拖曳快捷操作；按住地球鍵後拖曳至對應字母，即可執行編輯操作，例如拖曳至 `C` 即可複製。

### 🐛 修復

* **Gboard:** 修復 `Long-Press Editing Shortcuts` Patch：當要複製或剪下的文字為空字串時，不再執行 `Copy` 或 `Cut`，避免空內容的複製／剪下操作。

## [3.6.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v3.6.0-dev.1...v3.6.0-dev.2) (2026-08-29)

### ✨ New Features

* **Gboard:** add the `Floating Web Search` patch, which opens a floating web page directly from Gboard so you can quickly search for the information you need.

### ✨ 新功能

* **Gboard:** 新增 `Floating Web Search` Patch，可直接從 Gboard 開啟懸浮網頁，快速搜尋需要的資訊。

## [3.5.0](https://github.com/Burhanverse/shotgun-patches/compare/v3.4.0...v3.5.0) (2026-08-26)

### ✨ New Features

* **Gboard:** add the `Top Toolbar Item Count` patch, which lets you customize how many items appear in the Gboard top toolbar.

### ✨ 新功能

* **Gboard:** 新增 `Top Toolbar Item Count` Patch，可自訂 Gboard 頂端工具列項目數量。

## [3.5.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v3.4.0...v3.5.0-dev.1) (2026-08-25)

### ✨ New Features

* **Gboard:** add the `Top Toolbar Item Count` patch, which lets you customize how many items appear in the Gboard top toolbar.

### ✨ 新功能

* **Gboard:** 新增 `Top Toolbar Item Count` Patch，可自訂 Gboard 頂端工具列項目數量。

## [3.4.0](https://github.com/Burhanverse/shotgun-patches/compare/v3.3.0...v3.4.0) (2026-08-25)

### ✨ New Features

* **Gboard:** add the `Rounded Keyboard Panel` patch, which lets you choose which corners of the keyboard panel are rounded and configure the top and bottom corner radii independently.

### ✨ 新功能

* **Gboard:** 新增 `Rounded Keyboard Panel` Patch，可自訂鍵盤面板哪些角落呈現圓角，並可分別設定上方與下方半徑。

## [3.4.0-dev.5](https://github.com/Burhanverse/shotgun-patches/compare/v3.4.0-dev.4...v3.4.0-dev.5) (2026-08-25)

### 🐛 Bug Fixes

* **Web Clipboard:** ensure monotonic image ID tracking in ScreenshotCaptureObserver to prevent historical screenshot resends.

### 🐛 修復

* **Web Clipboard:** 在 ScreenshotCaptureObserver 中確保單調遞增的圖片 ID 追蹤，以避免歷史螢幕截圖被重複發送。

## [3.4.0-dev.4](https://github.com/Burhanverse/shotgun-patches/compare/v3.4.0-dev.3...v3.4.0-dev.4) (2026-08-25)

### 🐛 Bug Fixes

* **Web Clipboard:** implement unique clipId propagation and permanent state echo suppression on Android.

### 🐛 修復

* **Web Clipboard:** 實作唯一 clipId 傳遞機制與 Android 端永久狀態回音抑制。

## [3.4.0-dev.3](https://github.com/Burhanverse/shotgun-patches/compare/v3.4.0-dev.2...v3.4.0-dev.3) (2026-08-25)

### 🐛 Bug Fixes

* **Web Clipboard:** preserve echo suppression across multiple system listeners and expand suppression window to prevent feedback loops.

### 🐛 修復

* **Web Clipboard:** 在多個系統監聽器之間保持回音抑制狀態，並擴大抑制時間範圍以避免循環回饋。

## [3.4.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v3.4.0-dev.1...v3.4.0-dev.2) (2026-08-25)

### ✨ New Features

* **Web Clipboard:** save incoming desktop images into MediaStore Screenshots directory to trigger Gboard's native screenshot suggestion chip.

### ✨ 新功能

* **Web Clipboard:** 將電腦端傳送的圖片儲存至 MediaStore 螢幕截圖目錄，以觸發 Gboard 原生螢幕截圖建議卡片。

## [3.4.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v3.3.1...v3.4.0-dev.1) (2026-08-25)

### ✨ New Features

* **Web Clipboard:** add MediaStore observer to detect and synchronize new screenshots in real time between Gboard and desktop Web Clipboard clients.

### ✨ 新功能

* **Web Clipboard:** 加入 MediaStore 監聽器，即時偵測並在 Gboard 與電腦剪貼簿之間同步最新的螢幕截圖。

## [3.3.1](https://github.com/Burhanverse/shotgun-patches/compare/v3.3.0...v3.3.1) (2026-08-25)

### 🐛 Bug Fixes

* **Web Clipboard:** grant URI read permissions and add explicit MIME type array for desktop image synchronization.

### 🐛 修復

* **Web Clipboard:** 加入 URI 讀取授權與明確 MIME 類型陣列，修正電腦圖片同步至剪貼簿的權限問題。

## [3.3.0](https://github.com/Burhanverse/shotgun-patches/compare/v3.2.0...v3.3.0) (2026-08-25)

### ✨ New Features

* **Web Clipboard:** add image and screenshot clipboard synchronization support between Gboard and desktop browsers.
* **Gboard:** add the `Package Rename` patch, which lets you customize the app name. It defaults to `Shotgun` so you can distinguish it from the official `Gboard` when switching keyboards, and you can change it to any name you prefer.

### ✨ 新功能

* **Web Clipboard:** 新增手機與電腦瀏覽器之間的圖片與螢幕擷圖剪貼簿同步支援。
* **Gboard:** 新增 `Package Rename` Patch，可自訂 App 名稱；預設為 `Shotgun`，方便在切換鍵盤時與官方 `Gboard` 名稱區分，也可自行改成任何想要的名稱。

## [3.2.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v3.1.0-dev.1...v3.2.0-dev.1) (2026-08-24)

### ✨ New Features

* **Gboard:** add the `Package Rename` patch, which lets you customize the app name. It defaults to `Shotgun` so you can distinguish it from the official `Gboard` when switching keyboards, and you can change it to any name you prefer.

### ✨ 新功能

* **Gboard:** 新增 `Package Rename` Patch，可自訂 App 名稱；預設為 `Shotgun`，方便在切換鍵盤時與官方 `Gboard` 名稱區分，也可自行改成任何想要的名稱。

## [3.1.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v3.0.0-dev.4...v3.1.0-dev.1) (2026-08-23)

### ✨ New Features

* **Gboard:** add the `Quick Insert` patch, which enables the Quick Insert panel and toolbar access point.
* **Gboard:** add the `Hyperspeed Typing Animation` patch, which shows an animation during sustained fast typing on all keyboards.
* **Gboard:** add the `Close Proactive Suggestions` patch, which adds a dismiss button to the proactive suggestions bar.

### 🐛 Bug Fixes

* **Gboard:** harden QuickJS native library loading for Android 17.

### ✨ 新功能

* **Gboard:** 新增 `Quick Insert` Patch，啟用 Quick Insert 面板與工具列入口。
* **Gboard:** 新增 `Hyperspeed Typing Animation` Patch，在所有鍵盤持續快速輸入時顯示動畫。
* **Gboard:** 新增 `Close Proactive Suggestions` Patch，在主動建議列顯示關閉按鈕。

### 🐛 修復

* **Gboard:** 強化 Android 17 的 QuickJS 原生程式庫載入相容性。

## [3.0.0-dev.4](https://github.com/Burhanverse/shotgun-patches/compare/v3.0.0-dev.3...v3.0.0-dev.4) (2026-08-22)

### 🐛 Bug Fixes

* **Settings UI:** fix slider row layout weight bug, restore slider title & live value display, and remove empty vertical gap.

### 🐛 問題修復

* **設定介面:** 修復滑桿排版 weight 異常、恢復滑桿標題與即時數值顯示並消除空白間距。

## [3.0.0-dev.3](https://github.com/Burhanverse/shotgun-patches/compare/v3.0.0-dev.2...v3.0.0-dev.3) (2026-08-22)

### 🐛 Bug Fixes

* **Shotgun Keyboard:** fix audio resource loading by embedding payload in bytecode, fix playback context resolution, and polish settings UI layout.

### 🐛 問題修復

* **散彈槍音效鍵盤:** 修復音訊資源載入、播放上下文解析並優化設定介面佈局。

## [3.0.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v3.0.0-dev.1...v3.0.0-dev.2) (2026-08-22)

### ✨ New Features

* **Gboard:** add the `Shotgun Keyboard` patch.

### ✨ 新功能

* **Gboard:** 新增 `Shotgun Keyboard` Patch。

## [3.0.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.11.0...v3.0.0) (2026-08-22)

### ✨ New Features

* **Gboard:** update the supported Gboard version to `18.0.3.954559732-release-arm64-v8a`.

### ✨ 新功能

* **Gboard:** 更新支援的 Gboard 版本至 `18.0.3.954559732-release-arm64-v8a`。

## [3.0.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v2.11.0...v3.0.0-dev.1) (2026-08-22)

### ✨ New Features

* **Gboard:** update the supported Gboard version to `18.0.3.954559732-release-arm64-v8a`.

### ✨ 新功能

* **Gboard:** 更新支援的 Gboard 版本至 `18.0.3.954559732-release-arm64-v8a`。

## [2.11.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.10.0...v2.11.0) (2026-08-15)

### ✨ New Features

* **Gboard:** nothing was added.

### ✨ 新功能

* **Gboard:** 什麼都沒有添加。

## [2.11.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v2.10.0...v2.11.0-dev.1) (2026-08-14)

### ✨ New Features

* **Gboard:** nothing was added.

### ✨ 新功能

* **Gboard:** 什麼都沒有添加。

## [2.10.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.9.0...v2.10.0) (2026-08-14)

### ✨ New Features

* **Gboard:** add the `G Logo on Spacebar` patch.

### ✨ 新功能

* **Gboard:** 新增 `G Logo on Spacebar` Patch。

## [2.10.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v2.9.0...v2.10.0-dev.1) (2026-08-14)

### ✨ New Features

* **Gboard:** add the `G Logo on Spacebar` patch.

### ✨ 新功能

* **Gboard:** 新增 `G Logo on Spacebar` Patch。

## [2.9.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.8.0...v2.9.0) (2026-08-13)

### ✨ New Features

* **Gboard:** add the `Change emoji size` patch, which enables Gboard's emoji size setting.
* **Gboard:** add the `Enable cursor trackpad mode` patch, which enables long-press-spacebar trackpad and cursor lock modes.
* **Gboard:** add the `Access Points menu style` patch, which lets you switch between the new and legacy Access Points menu styles.
* **Gboard:** add the `Enable split keyboard` patch, with Access Point controls and an optional Auto split setting.
* **Gboard:** add the `Enable accessibility layout` patch, which exposes Gboard's accessibility layout setting.

### ✨ 新功能

* **Gboard:** 新增 `Change emoji size` Patch，啟用 Gboard 的表情符號大小設定。
* **Gboard:** 新增 `Enable cursor trackpad mode` Patch，啟用長按空白鍵觸控板與游標鎖定模式。
* **Gboard:** 新增 `Access Points menu style` Patch，可切換新版與舊版 Access Points 選單樣式。
* **Gboard:** 新增 `Enable split keyboard` Patch，提供 Access Point 控制與可選的自動分離設定。
* **Gboard:** 新增 `Enable accessibility layout` Patch，顯示 Gboard 的無障礙鍵盤配置設定。

## [2.9.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v2.8.0...v2.9.0-dev.2) (2026-08-13)

### ✨ New Features

* **Gboard:** add the `Change emoji size` patch, which enables Gboard's emoji size setting.
* **Gboard:** add the `Enable cursor trackpad mode` patch, which enables long-press-spacebar trackpad and cursor lock modes.
* **Gboard:** add the `Access Points menu style` patch, which lets you switch between the new and legacy Access Points menu styles.
* **Gboard:** add the `Enable split keyboard` patch, with Access Point controls and an optional Auto split setting.
* **Gboard:** add the `Enable accessibility layout` patch, which exposes Gboard's accessibility layout setting.

### ✨ 新功能

* **Gboard:** 新增 `Change emoji size` Patch，啟用 Gboard 的表情符號大小設定。
* **Gboard:** 新增 `Enable cursor trackpad mode` Patch，啟用長按空白鍵觸控板與游標鎖定模式。
* **Gboard:** 新增 `Access Points menu style` Patch，可切換新版與舊版 Access Points 選單樣式。
* **Gboard:** 新增 `Enable split keyboard` Patch，提供 Access Point 控制與可選的自動分離設定。
* **Gboard:** 新增 `Enable accessibility layout` Patch，顯示 Gboard 的無障礙鍵盤配置設定。

## [2.8.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.7.0...v2.8.0) (2026-08-12)

### ✨ New Features

* **Gboard:** add the `Incognito Mode Toggle` patch, which adds an Incognito toggle to the Access Point toolbar and lets you configure clipboard and voice typing availability while Incognito mode is active.
* **Gboard:** refactor the `Patches` settings page with clearer feature categories and improved navigation and scroll-position handling.

### 🐛 Bug Fixes

* **Gboard:** disable the custom top row by default to reduce confusion after users repeatedly mistook the feature for a bug and reported it on Reddit.

### ✨ 新功能

* **Gboard:** 新增 `Incognito Mode Toggle` Patch，在 Access Point 工具列加入無痕模式切換按鈕，並可設定無痕模式啟用時是否允許使用剪貼簿與語音輸入。
* **Gboard:** 重構 `Patches` 設定頁，重新整理功能分類，並改善頁面導覽與捲動位置保留體驗。

### 🐛 修復

* **Gboard:** 因多位使用者誤將自訂頂部列視為 Bug 並在 Reddit 回報，現將此功能改為預設停用，以減少使用上的困惑。

## [2.8.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v2.7.0...v2.8.0-dev.2) (2026-08-11)

### ✨ New Features

* **Gboard:** add the `Incognito Mode Toggle` patch, which adds an Incognito toggle to the Access Point toolbar and lets you configure clipboard and voice typing availability while Incognito mode is active.
* **Gboard:** refactor the `Patches` settings page with clearer feature categories and improved navigation and scroll-position handling.

### 🐛 Bug Fixes

* **Gboard:** disable the custom top row by default to reduce confusion after users repeatedly mistook the feature for a bug and reported it on Reddit.

### ✨ 新功能

* **Gboard:** 新增 `Incognito Mode Toggle` Patch，在 Access Point 工具列加入無痕模式切換按鈕，並可設定無痕模式啟用時是否允許使用剪貼簿與語音輸入。
* **Gboard:** 重構 `Patches` 設定頁，重新整理功能分類，並改善頁面導覽與捲動位置保留體驗。

### 🐛 修復

* **Gboard:** 因多位使用者誤將自訂頂部列視為 Bug 並在 Reddit 回報，現將此功能改為預設停用，以減少使用上的困惑。

## [2.7.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.6.0...v2.7.0) (2026-08-08)

### ✨ New Features

* **Gboard:** add the `OCR / Scan Text` patch with support for Latin, Chinese, Japanese, Korean, and Devanagari recognition backends.
* **Gboard:** add OCR model downloads through Google Play services for the official recognition models.

### 🐛 Bug Fixes

* **Gboard:** harden Web Clipboard loopback authentication.

### ✨ 新功能

* **Gboard:** 新增 `OCR / Scan Text` Patch，支援拉丁文、中文、日文、韓文與天城文辨識後端。
* **Gboard:** OCR 功能新增模型下載，透過 Google Play services 下載官方辨識模型。

### 🐛 修復

* **Gboard:** 強化 Web Clipboard 的 loopback 驗證機制。

## [2.7.0-dev.3](https://github.com/Burhanverse/shotgun-patches/compare/v2.7.0-dev.2...v2.7.0-dev.3) (2026-08-08)

### 🐛 Bug Fixes

* **Gboard:** harden Web Clipboard loopback authentication.

### 🐛 修復

* **Gboard:** 強化 Web Clipboard 的 loopback 驗證機制。

## [2.7.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v2.7.0-dev.1...v2.7.0-dev.2) (2026-08-08)

### ✨ New Features

* **Gboard:** add OCR model downloads through Google Play services for the official recognition models.

### ✨ 新功能

* **Gboard:** OCR 功能新增模型下載，透過 Google Play services 下載官方辨識模型。

## [2.7.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v2.6.0...v2.7.0-dev.1) (2026-08-07)

### ✨ New Features

* **Gboard:** add the `OCR / Scan Text` patch with support for Latin, Chinese, Japanese, Korean, and Devanagari recognition backends.

### ✨ 新功能

* **Gboard:** 新增 `OCR / Scan Text` Patch，支援拉丁文、中文、日文、韓文與天城文辨識後端。

## [2.6.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.5.0...v2.6.0) (2026-08-06)

### ✨ New Features

* **Gboard:** add a `Show sensitive clipboard contents` option to reveal the original text of clipboard items marked as sensitive.

### ✨ 新功能

* **Gboard:** 新增「顯示敏感剪貼簿內容」選項，可顯示被標記為敏感的剪貼簿項目原文。

## [2.6.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v2.5.0...v2.6.0-dev.1) (2026-08-06)

### ✨ New Features

* **Gboard:** add a `Show sensitive clipboard contents` option to reveal the original text of clipboard items marked as sensitive.

### ✨ 新功能

* **Gboard:** 新增「顯示敏感剪貼簿內容」選項，可顯示被標記為敏感的剪貼簿項目原文。

## [2.5.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.4.0...v2.5.0) (2026-08-03)

### ✨ New Features

* **Gboard:** add the `Clipboard Custom Character Limit` patch, allowing you to customize the maximum character count for each text clipboard item.
* **Gboard:** add an option to render only the first `1,000` characters on each clipboard card.

### ✨ 新功能

* **Gboard:** 新增 `Clipboard Custom Character Limit` Patch，可自訂每個文字剪貼簿項目的最大字元數。
* **Gboard:** 新增選項，可讓每張剪貼簿卡片僅渲染前 `1,000` 個字元。

## [2.5.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v2.4.0...v2.5.0-dev.1) (2026-08-02)

### ✨ New Features

* **Gboard:** add the `Clipboard Custom Character Limit` patch, allowing you to customize the maximum character count for each text clipboard item.
* **Gboard:** add an option to render only the first `1,000` characters on each clipboard card.

### ✨ 新功能

* **Gboard:** 新增 `Clipboard Custom Character Limit` Patch，可自訂每個文字剪貼簿項目的最大字元數。
* **Gboard:** 新增選項，可讓每張剪貼簿卡片僅渲染前 `1,000` 個字元。

## [2.4.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.3.0...v2.4.0) (2026-07-31)

### ✨ New Features

* **Gboard:** add the `Advanced Voice Typing` patch. See `Patches > Keyboard > Advanced Voice Typing` for the requirements to enable it.

### ✨ 新功能

* **Gboard:** 新增 `Advanced Voice Typing` Patch；請前往 `Patches > Keyboard > Advanced Voice Typing` 查看啟用所需條件。

## [2.4.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v2.3.0...v2.4.0-dev.2) (2026-07-31)

### ✨ New Features

* **Gboard:** add the `Advanced Voice Typing` patch. See `Patches > Keyboard > Advanced Voice Typing` for the requirements to enable it.

### ✨ 新功能

* **Gboard:** 新增 `Advanced Voice Typing` Patch；請前往 `Patches > Keyboard > Advanced Voice Typing` 查看啟用所需條件。

## [2.3.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.2.0...v2.3.0) (2026-07-30)

### ✨ New Features

* **Gboard:** add the `Long-Press Editing Shortcuts` patch.

### ✨ 新功能

* **Gboard:** 新增 `Long-Press Editing Shortcuts` Patch。

## [2.3.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v2.2.0...v2.3.0-dev.1) (2026-07-30)

### ✨ New Features

* **Gboard:** add the `Long-Press Editing Shortcuts` patch.

### ✨ 新功能

* **Gboard:** 新增 `Long-Press Editing Shortcuts` Patch。

## [2.2.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.1.0...v2.2.0) (2026-07-29)

### ✨ New Features

* **Gboard:** add the `Use Bluetooth Microphone` patch.

### ✨ 新功能

* **Gboard:** 新增 `Use Bluetooth Microphone` Patch。

## [2.2.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v2.1.0...v2.2.0-dev.1) (2026-07-28)

### ✨ New Features

* **Gboard:** add the `Use Bluetooth Microphone` patch.

### ✨ 新功能

* **Gboard:** 新增 `Use Bluetooth Microphone` Patch。

## [2.1.0](https://github.com/Burhanverse/shotgun-patches/compare/v2.0.0...v2.1.0) (2026-07-26)

### ✨ New Features

* **Gboard:** add `Developer options`, allowing you to modify flag values at any time.

### ✨ 新功能

* **Gboard:** 新增 `Developer options`，可隨時修改 Flag 值。

## [2.1.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v2.0.0...v2.1.0-dev.1) (2026-07-25)

### ✨ New Features

* **Gboard:** add `Developer options`, allowing you to modify flag values at any time.

### ✨ 新功能

* **Gboard:** 新增 `Developer options`，可隨時修改 Flag 值。

## [2.0.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.14.0...v2.0.0) (2026-07-24)

### ✨ New Features

* **Gboard:** update the supported Gboard version to `17.7.7.932364120-release-arm64-v8a`.
* **Gboard:** remove the `Chinese Online Voice Input`, `Clipboard Entity Extraction`, `Clipboard Item Edit`, and `Enable Undo/Redo` feature patches because these features are built into the new Gboard version.

### ✨ 新功能

* **Gboard:** 更新支援的 Gboard 版本至 `17.7.7.932364120-release-arm64-v8a`。
* **Gboard:** 移除 `Chinese Online Voice Input`、`Clipboard Entity Extraction`、`Clipboard Item Edit` 與 `Enable Undo/Redo` 功能 Patch，因為新版 Gboard 已內建這些功能。

## [2.0.0-dev.4](https://github.com/Burhanverse/shotgun-patches/compare/v2.0.0-dev.3...v2.0.0-dev.4) (2026-07-24)

### ✨ New Features

* **Gboard:** update the supported Gboard version to `17.7.7.932364120-release-arm64-v8a`.
* **Gboard:** remove the `Chinese Online Voice Input`, `Clipboard Entity Extraction`, `Clipboard Item Edit`, and `Enable Undo/Redo` feature patches because these features are built into the new Gboard version.

### ✨ 新功能

* **Gboard:** 更新支援的 Gboard 版本至 `17.7.7.932364120-release-arm64-v8a`。
* **Gboard:** 移除 `Chinese Online Voice Input`、`Clipboard Entity Extraction`、`Clipboard Item Edit` 與 `Enable Undo/Redo` 功能 Patch，因為新版 Gboard 已內建這些功能。

## [1.14.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.13.0...v1.14.0) (2026-06-30)

### ✨ New Features

* **Gboard:** add `Zhuyin Bottom Row Key Sizes` so you can adjust the seven bottom-row slot sizes on the Zhuyin keyboard, including `?123`, `，`, the globe key, space, `ㄦ`, backspace, and the IME action key.

### ✨ 新功能

* **Gboard:** 新增 `Zhuyin Bottom Row Key Sizes`，可調整注音鍵盤底排 7 個欄位的按鍵大小，包含 `?123`、`，`、地球鍵、空白鍵、`ㄦ`、刪除鍵，以及搜尋 / 送出 / Enter 鍵。

## [1.14.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v1.13.0...v1.14.0-dev.1) (2026-06-30)

### ✨ New Features

* **Gboard:** add `Zhuyin Bottom Row Key Sizes` so you can adjust the seven bottom-row slot sizes on the Zhuyin keyboard, including `?123`, `，`, the globe key, space, `ㄦ`, backspace, and the IME action key.

### ✨ 新功能

* **Gboard:** 新增 `Zhuyin Bottom Row Key Sizes`，可調整注音鍵盤底排 7 個欄位的按鍵大小，包含 `?123`、`，`、地球鍵、空白鍵、`ㄦ`、刪除鍵，以及搜尋 / 送出 / Enter 鍵。

## [1.13.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.12.0...v1.13.0) (2026-06-26)

### ✨ New Features

* **Gboard:** add `Swipeable Custom Top Row` so you can swipe left or right to switch between the stock top row and custom input keys, and run JavaScript scripts.

### ✨ 新功能

* **Gboard:** 新增 `Swipeable Custom Top Row`，可透過左右滑動在原生頂排與自訂輸入按鍵之間切換，並執行 JavaScript 腳本。

## [1.13.0-dev.3](https://github.com/Burhanverse/shotgun-patches/compare/v1.12.0-dev.1...v1.13.0-dev.3) (2026-06-22)

### ✨ New Features

* **Gboard:** add `Swipeable Custom Top Row` so you can swipe left or right to switch between the stock top row and custom input keys, and run JavaScript scripts.

### ✨ 新功能

* **Gboard:** 新增 `Swipeable Custom Top Row`，可透過左右滑動在原生頂排與自訂輸入按鍵之間切換，並執行 JavaScript 腳本。

## [1.12.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.11.0...v1.12.0) (2026-06-22)

### ✨ New Features

* **Gboard:** add `Enable Inline Autofill Suggestions` to restore inline autofill suggestions from password managers and other supported autofill providers.

### ✨ 新功能

* **Gboard:** 新增 `Enable Inline Autofill Suggestions`，恢復密碼管理員與其他支援的自動填入提供者所提供的內嵌自動填入建議。

## [1.12.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v1.11.0...v1.12.0-dev.1) (2026-06-22)

### ✨ New Features

* **Gboard:** add `Enable Inline Autofill Suggestions` to restore inline autofill suggestions from password managers and other supported autofill providers.

### ✨ 新功能

* **Gboard:** 新增 `Enable Inline Autofill Suggestions`，恢復密碼管理員與其他支援的自動填入提供者所提供的內嵌自動填入建議。

## [1.11.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.10.0...v1.11.0) (2026-06-19)

### ✨ New Features

* **Gboard:** replace `English QWERTY Slide Symbols` with `English QWERTY Up-Flick Uppercase`, remove the patch's down-flick symbol input on the English keyboard, keep the up-flick uppercase/lowercase toggle, and add a matching settings entry under `Patches > Keyboard`.

### ✨ 新功能

* **Gboard:** 將原本的 `English QWERTY Slide Symbols` 調整為 `English QWERTY Up-Flick Uppercase`，取消英文鍵盤的下滑符號輸入，保留上滑切換大小寫，並在 `Patches > Keyboard` 新增對應設定入口。

## [1.11.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v1.10.0...v1.11.0-dev.1) (2026-06-19)

### ✨ New Features

* **Gboard:** replace `English QWERTY Slide Symbols` with `English QWERTY Up-Flick Uppercase`, remove the patch's down-flick symbol input on the English keyboard, keep the up-flick uppercase/lowercase toggle, and add a matching settings entry under `Patches > Keyboard`.

### ✨ 新功能

* **Gboard:** 將原本的 `English QWERTY Slide Symbols` 調整為 `English QWERTY Up-Flick Uppercase`，取消英文鍵盤的下滑符號輸入，保留上滑切換大小寫，並在 `Patches > Keyboard` 新增對應設定入口。

## [1.10.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.9.1...v1.10.0) (2026-06-19)

### ✨ New Features

* **Gboard:** add AI Writing Tools

### ✨ 新功能

* **Gboard:** 新增 AI 撰寫工具

## [1.10.0-dev.2](https://github.com/Burhanverse/shotgun-patches/compare/v1.9.1-dev.1...v1.10.0-dev.2) (2026-06-18)

### ✨ New Features

* **Gboard:** add AI Writing Tools

### ✨ 新功能

* **Gboard:** 新增 AI 撰寫工具

## [1.9.1](https://github.com/Burhanverse/shotgun-patches/compare/v1.9.0...v1.9.1) (2026-06-16)

### ✨ New Features

* **Gboard:** add English category labels to `Custom Symbols`, so category headers now show Chinese for Chinese locales and English everywhere else.

### ✨ 新功能

* **Gboard:** 為 `Custom Symbols` 新增英文分類標籤，讓分類 header 現在在中文語系顯示中文，其餘語系顯示英文。

## [1.9.1-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v1.9.0...v1.9.1-dev.1) (2026-06-16)

### ✨ New Features

* **Gboard:** add English category labels to `Custom Symbols`, so category headers now show Chinese for Chinese locales and English everywhere else.

### ✨ 新功能

* **Gboard:** 為 `Custom Symbols` 新增英文分類標籤，讓分類 header 現在在中文語系顯示中文，其餘語系顯示英文。

## [1.9.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.8.0...v1.9.0) (2026-06-13)

### ✨ New Features

* **Gboard:** add the `English Globe Key Ignore Delay` setting so you can override the post-typing language-switch delay on the English keyboard, keep the stock default at `500ms`, and adjust it anywhere between `0-1000ms`, including `0ms` to remove the wait entirely.
* **Gboard:** refactor the `Patches` settings page to make feature grouping clearer and improve multilingual copy and page details for a more complete settings experience.

### ✨ 新功能

* **Gboard:** 新增 `English Globe Key Ignore Delay` 設定，讓你可以覆寫英文鍵盤在輸入字母後切換語言前的等待時間；保留 stock 預設值 `500ms`，並可在 `0-1000ms` 間調整，包含設成 `0ms` 來完全取消等待。
* **Gboard:** 重構 `Patches` 設定頁，讓功能分組更清楚，並改善多語系文案與頁面細節，提供更完整的設定體驗。

## [1.9.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v1.8.0...v1.9.0-dev.1) (2026-06-13)

### ✨ New Features

* **Gboard:** add the `English Globe Key Ignore Delay` setting so you can override the post-typing language-switch delay on the English keyboard, keep the stock default at `500ms`, and adjust it anywhere between `0-1000ms`, including `0ms` to remove the wait entirely.
* **Gboard:** refactor the `Patches` settings page to make feature grouping clearer and improve multilingual copy and page details for a more complete settings experience.

### ✨ 新功能

* **Gboard:** 新增 `English Globe Key Ignore Delay` 設定，讓你可以覆寫英文鍵盤在輸入字母後切換語言前的等待時間；保留 stock 預設值 `500ms`，並可在 `0-1000ms` 間調整，包含設成 `0ms` 來完全取消等待。
* **Gboard:** 重構 `Patches` 設定頁，讓功能分組更清楚，並改善多語系文案與頁面細節，提供更完整的設定體驗。

## [1.8.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.7.0...v1.8.0) (2026-06-09)

### ✨ New Features

* **Gboard:** add `Web Clipboard` to sync clipboard content between desktop browsers on the same local network and a patched Gboard instance, with support for browser-to-phone text sending, phone-to-browser clipboard sync, 4-digit pairing-code verification, a Quick Settings toggle, and a bundled Web UI.

### ✨ 新功能

* **Gboard:** 新增 `Web Clipboard` 功能，讓同一個區域網路中的桌面瀏覽器與已套用 patch 的 Gboard 之間同步剪貼簿內容，支援瀏覽器傳送文字到手機、手機剪貼簿同步到瀏覽器、4 碼配對碼驗證、快速設定開關，以及隨 patch 提供的內建 Web UI。

## [1.8.0-dev.1](https://github.com/Burhanverse/shotgun-patches/compare/v1.7.0...v1.8.0-dev.1) (2026-06-09)

### ✨ New Features

* **Gboard:** add `Web Clipboard` to sync clipboard content between desktop browsers on the same local network and a patched Gboard instance, with support for browser-to-phone text sending, phone-to-browser clipboard sync, 4-digit pairing-code verification, a Quick Settings toggle, and a bundled Web UI.

### ✨ 新功能

* **Gboard:** 新增 `Web Clipboard` 功能，讓同一個區域網路中的桌面瀏覽器與已套用 patch 的 Gboard 之間同步剪貼簿內容，支援瀏覽器傳送文字到手機、手機剪貼簿同步到瀏覽器、4 碼配對碼驗證、快速設定開關，以及隨 patch 提供的內建 Web UI。

## [1.7.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.6.2...v1.7.0) (2026-05-21)

### ✨ New Features

* **Gboard:** add the `Emojis, Stickers & GIFs Tab Order` patch to reorder the emoji, sticker, and GIF tabs.

### 🚀 Updated App Support

* **Gboard:** support the official Gboard `17.0.10.880768217-release-arm64-v8a`.

### ✨ 新功能

* **Gboard:** 新增 `Emojis, Stickers & GIFs Tab Order` patch，可調整 emoji、sticker 與 GIF 分頁的排序。

### 🚀 支援版本更新

* **Gboard:** 支援官方 Gboard `17.0.10.880768217-release-arm64-v8a`。

## [1.6.2](https://github.com/Burhanverse/shotgun-patches/compare/v1.6.1...v1.6.2) (2026-05-20)

### 🐛 Bug Fixes

* **Gboard:** harden the `Settings Homepage Override` flow with retry, timeout, recovery, and UI fail-safe protections so crashes do not lock you out of settings.

### 🚀 Updated App Support

* **Gboard:** support the official Gboard `17.0.10.880768217-release-arm64-v8a`.

### 🐛 修復

* **Gboard:** 強化 `Settings Homepage Override` 流程，加入重試、timeout、復原與 UI 保底保護，避免異常閃退導致你無法再進入設定頁。

### 🚀 支援版本更新

* **Gboard:** 支援官方 Gboard `17.0.10.880768217-release-arm64-v8a`。

## [1.6.1](https://github.com/Burhanverse/shotgun-patches/compare/v1.6.0...v1.6.1) (2026-05-20)

### 🐛 Bug Fixes

* **Gboard:** improve clipboard live refresh by restoring items that were temporarily hidden when the stock live-update path kept only the latest `5` timestamp groups, and reapply the full overridden list after stock live trim runs.
* **Gboard:** fix `Show order index` causing clipboard item content to mismatch or appear to reorder while scrolling because `RecyclerView` view holders were being reused during live updates.
* **Gboard:** fix `Show order index` labels not refreshing consistently for already visible clipboard items after new clipboard entries were added.

### 🚀 Updated App Support

* **Gboard:** support the official Gboard `17.0.10.880768217-release-arm64-v8a`.

### 🐛 修復

* **Gboard:** 改善剪貼簿即時刷新，在官方 live update 只保留最近 `5` 個 timestamp group 時補回暫時被隱藏的項目，並在官方 live trim 執行後重新套回完整覆寫清單。
* **Gboard:** 修正 `Show order index` 在即時更新期間因 `RecyclerView` 的 `ViewHolder` 重用，導致剪貼簿內容錯位、看起來像重新排序，或滑動時顯示異常的問題。
* **Gboard:** 修正 `Show order index` 在新增剪貼內容後，已顯示中的剪貼簿項目編號不會穩定同步更新的問題。

### 🚀 支援版本更新

* **Gboard:** 支援官方 Gboard `17.0.10.880768217-release-arm64-v8a`。

## [1.6.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.5.0...v1.6.0) (2026-05-20)

### ✨ New Features

* **Gboard:** add a `Clipboard columns` setting so the clipboard grid can switch between `1 / 2 (default) / 3` columns.
* **Gboard:** add `Show order index` to display labels such as `[1]`, `[2]`, and more above each clipboard item.
* **Gboard:** add `Order index direction` so the clipboard numbering can switch between ascending and descending order.

### 🚀 Updated App Support

* **Gboard:** support the official Gboard `17.0.10.880768217-release-arm64-v8a`.

### ✨ 新功能

* **Gboard:** 新增 `Clipboard columns` 設定，讓剪貼簿格線可在 `1 / 2（預設）/ 3` 欄之間切換。
* **Gboard:** 新增 `Show order index`，可在每個剪貼簿項目上方顯示 `[1]`、`[2]` 等順序編號。
* **Gboard:** 新增 `Order index direction`，可切換剪貼簿編號要使用正序還是倒序。

### 🚀 支援版本更新

* **Gboard:** 支援官方 Gboard `17.0.10.880768217-release-arm64-v8a`。

## [1.5.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.4.0...v1.5.0) (2026-05-19)

### ✨ New Features

* **Gboard:** add a `Patches` settings entry at the bottom of the Gboard settings page, and add preview images that can be opened by long-pressing supported settings items.
* **Gboard:** add the `Clipboard Retention` patch so you can adjust clipboard retention time, item-count limits, and preview-line counts, with support for showing creation time and expiry countdowns.
* **Gboard:** add the `Settings Homepage Override` patch so you can switch between the new and legacy Gboard settings styles.
* **Gboard:** add `Clipboard Entity Extraction` to enable `Clipboard > Show information extracted from recently copied text, such as addresses, phone numbers, and other items`.
* **Gboard:** add `Clipboard Item Edit` so long-pressing a clipboard item shows the `Edit` action.
* **Gboard:** add `Grammar Checker` and `Inline Suggestions` to enable `Text correction > Grammar check` and `Text correction > Smart Compose`.
* **Gboard:** add `Key Shape Selection` to enable rounded keys in `Theme details > Key shape`.

### 🚀 Updated App Support

* **Gboard:** support the official Gboard `17.0.10.880768217-release-arm64-v8a`.

### ✨ 新功能

* **Gboard:** 新增位於 Gboard 設定頁底部的 `Patches` 設定入口，並加入設定預覽圖機制，支援長按特定設定項目直接查看實際預覽畫面。
* **Gboard:** 新增 `Clipboard Retention` patch，可調整剪貼簿保留時間、項目數量上限與預覽行數，並支援顯示建立時間與到期倒數。
* **Gboard:** 新增 `Settings Homepage Override` patch，可在新版與舊版 Gboard 設定頁樣式之間切換。
* **Gboard:** 新增 `Clipboard Entity Extraction`，可啟用 `剪貼簿 > 顯示從最近複製文字中攝取的資訊，例如地址、電話號碼和其他項目`。
* **Gboard:** 新增 `Clipboard Item Edit`，讓長按剪貼簿項目時會顯示 `Edit` 功能。
* **Gboard:** 新增 `Grammar Checker` 與 `Inline Suggestions`，可啟用 `修正和建議 > 文法檢查` 與 `修正和建議 > 智慧撰寫`。
* **Gboard:** 新增 `Key Shape Selection`，可在 `主題詳情 > 按鍵形狀` 啟用圓角按鍵。

### 🚀 支援版本更新

* **Gboard:** 支援官方 Gboard `17.0.10.880768217-release-arm64-v8a`。

## [1.5.0-dev.3](https://github.com/Burhanverse/shotgun-patches/compare/v1.4.0...v1.5.0-dev.3) (2026-05-19)

### ✨ New Features

* **Gboard:** add a `Patches` settings entry at the bottom of the Gboard settings page, and add preview images that can be opened by long-pressing supported settings items.
* **Gboard:** add the `Clipboard Retention` patch so you can adjust clipboard retention time, item-count limits, and preview-line counts, with support for showing creation time and expiry countdowns.
* **Gboard:** add the `Settings Homepage Override` patch so you can switch between the new and legacy Gboard settings styles.
* **Gboard:** add `Clipboard Entity Extraction` to enable `Clipboard > Show information extracted from recently copied text, such as addresses, phone numbers, and other items`.
* **Gboard:** add `Clipboard Item Edit` so long-pressing a clipboard item shows the `Edit` action.
* **Gboard:** add `Grammar Checker` and `Inline Suggestions` to enable `Text correction > Grammar check` and `Text correction > Smart Compose`.
* **Gboard:** add `Key Shape Selection` to enable rounded keys in `Theme details > Key shape`.

### ✨ 新功能

* **Gboard:** 新增位於 Gboard 設定頁底部的 `Patches` 設定入口，並加入設定預覽圖機制，支援長按特定設定項目直接查看實際預覽畫面。
* **Gboard:** 新增 `Clipboard Retention` patch，可調整剪貼簿保留時間、項目數量上限與預覽行數，並支援顯示建立時間與到期倒數。
* **Gboard:** 新增 `Settings Homepage Override` patch，可在新版與舊版 Gboard 設定頁樣式之間切換。
* **Gboard:** 新增 `Clipboard Entity Extraction`，可啟用 `剪貼簿 > 顯示從最近複製文字中攝取的資訊，例如地址、電話號碼和其他項目`。
* **Gboard:** 新增 `Clipboard Item Edit`，讓長按剪貼簿項目時會顯示 `Edit` 功能。
* **Gboard:** 新增 `Grammar Checker` 與 `Inline Suggestions`，可啟用 `修正和建議 > 文法檢查` 與 `修正和建議 > 智慧撰寫`。
* **Gboard:** 新增 `Key Shape Selection`，可在 `主題詳情 > 按鍵形狀` 啟用圓角按鍵。

## [1.4.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.3.1...v1.4.0) (2026-04-13)

### ✨ New Features

* **Gboard:** add `Signature Bypass`.
* **Gboard:** add `Enable Undo/Redo`.

### 🚀 Updated App Support

* **Gboard:** support the official Gboard `17.0.10.880768217-release-arm64-v8a`.

### ✨ 新功能

* **Gboard:** 新增 `Signature Bypass`。
* **Gboard:** 新增 `Enable Undo/Redo` 功能。

### 🚀 支援版本更新

* **Gboard:** 支援官方 Gboard `17.0.10.880768217-release-arm64-v8a`。

## [1.3.1](https://github.com/Burhanverse/shotgun-patches/compare/v1.3.0...v1.3.1) (2026-04-10)

### 🐛 Bug Fixes

* **Gboard:** fix the `Custom Symbols` tab font colors so they now follow the Gboard theme's black-and-white styling.
* **Gboard:** fix inconsistent previews for some special symbols and keep the original symbol content consistently.
* **Gboard:** improve the internal vertical scrolling experience inside `Custom Symbols` for smoother navigation.

### 🚀 Updated App Support

* **Gboard:** support the official Gboard `17.0.10.880768217-release-arm64-v8a`.

### 🐛 修復

* **Gboard:** 修正 `Custom Symbols` 特殊符號分頁的字體顏色，現在會同步 Gboard 主題的黑白顯示。
* **Gboard:** 修正部分特殊符號預覽顯示不一致的問題，並統一保留原始符號內容。
* **Gboard:** 改善 `Custom Symbols` 內部上下滑動體驗，讓捲動更順暢。

### 🚀 支援版本更新

* **Gboard:** 支援官方 Gboard `17.0.10.880768217-release-arm64-v8a`。

## [1.3.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.2.0...v1.3.0) (2026-04-10)

### ✨ New Features

* **Gboard:** add `Custom Symbols` with a dedicated special-symbol tab that contains `4000` symbols.
* **Gboard:** let you open the special-symbol tab quickly by long-pressing the comma key.

### 🚀 Updated App Support

* **Gboard:** support the official Gboard `17.0.10.880768217-release-arm64-v8a`.

### ✨ 新功能

* **Gboard:** 新增 `Custom Symbols`，提供獨立的特殊符號分頁，內含 `4000` 個特殊符號。
* **Gboard:** 支援長按逗號鍵，快速進入特殊符號分頁。

### 🚀 支援版本更新

* **Gboard:** 支援官方 Gboard `17.0.10.880768217-release-arm64-v8a`。

## [1.2.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.1.0...v1.2.0) (2026-04-08)

### ✨ New Features

* **Gboard:** add `Chinese Online Voice Input` to force-enable Chinese voice input.
* **Gboard:** update `Package Rename` to use the new coexistence package name `dev.jason.com.google.android.inputmethod.latin`; if you were using the old `com.google.android.inputmethod.latin.jason.dev` package, this release installs under the new package name instead of overwriting the old install.

### 🚀 Updated App Support

* **Gboard:** support the official Gboard `17.0.10.880768217-release-arm64-v8a`.

### ✨ 新功能

* **Gboard:** 新增 `Chinese Online Voice Input`，可強制啟用中文語音輸入。
* **Gboard:** 更新 `Package Rename`，改用新的共存套件名稱 `dev.jason.com.google.android.inputmethod.latin`；若你先前使用的是舊套件名稱 `com.google.android.inputmethod.latin.jason.dev`，這次會以新套件名稱安裝，不會直接覆蓋舊安裝。

### 🚀 支援版本更新

* **Gboard:** 支援官方 Gboard `17.0.10.880768217-release-arm64-v8a`。

## [1.1.0](https://github.com/Burhanverse/shotgun-patches/compare/v1.0.0...v1.1.0) (2026-04-07)

### ✨ New Features

* **Gboard:** let the `Author` and `Patch Version` items on the About page open their linked destinations directly.

### 🚀 Updated App Support

* **Gboard:** support the official Gboard `17.0.10.880768217-release-arm64-v8a`.

### ✨ 新功能

* **Gboard:** 讓 About 頁的 `Author` 與 `Patch Version` 項目可以直接點擊並開啟對應連結。

### 🚀 支援版本更新

* **Gboard:** 支援官方 Gboard `17.0.10.880768217-release-arm64-v8a`。
