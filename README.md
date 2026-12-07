# VoiceScreenshot (Java 27)

Windows 上で動作する音声トリガー式のスクリーンショット常駐アプリです。

## 主な機能
- **音声トリガー**: マイク入力を常時監視し、Vosk 日本語モデル (`vosk-model-small-ja-0.22`) でキーワードを認識して撮影します。
  - デフォルトキーワード: `いま,今`
- **撮影対象の切り替え**: タスクトレイ右クリックメニュー「撮影対象」から選択できます（`config.properties` に保存）。
  - **アクティブウィンドウ**（デフォルト）
  - **画面全体**
- **クールダウン**: 撮影後、デフォルト 2 秒間は連続反応しません（`cooldownSeconds` で変更可能）。
- **保存先**: `%USERPROFILE%\Pictures\VoiceScreenshots\yyyyMMdd_HHmmss.png`
- **タスクトレイ常駐メニュー**:
  - 撮影対象（アクティブウィンドウ / 画面全体）
  - キーワード設定を変更（保存すると即座に認識エンジンへ反映）
  - 保存先フォルダを開く
  - 終了

## 設定ファイル (`config.properties`)
アプリと同じフォルダ（書き込み不可の場合は `%USERPROFILE%\.voice-screenshot\config.properties`）に自動生成されます。

```properties
keywords=いま,今
captureMode=ACTIVE_WINDOW
cooldownSeconds=2
```

## ビルド方法

```powershell
# アプリケーションイメージ (.exe + 同梱ランタイム) のビルド
.\build-exe.ps1

# インストーラー (.exe) のビルド (要 WiX Toolset 3.14+)
.\build-exe.ps1 -Installer
```
