# VoiceScreenshot (Java 27)

Windows 上で動作する、**完全オフラインの音声トリガー式スクリーンショット常駐アプリ**です。  
Vosk 日本語音声認識モデル（`vosk-model-small-ja-0.22`）を用いてマイク入力を常時監視し、設定したキーワードを発話した瞬間に自動でスクリーンショットを撮影・保存します。

クラウド API を一切使わないため、インターネット接続が不要で、音声データが外部へ送信されることもありません。

---

## 目次

- [主な機能](#主な機能)
- [動作の仕組み](#動作の仕組み)
- [使い方（クイックスタート）](#使い方クイックスタート)
- [撮影モードとマルチディスプレイ / 高 DPI 対応](#撮影モードとマルチディスプレイ--高-dpi-対応)
- [音声認識とトリガー判定の仕様](#音声認識とトリガー判定の仕様)
- [設定ファイル（`config.properties`）](#設定ファイルconfigproperties)
- [Vosk モデルの配置・差し替え](#vosk-モデルの配置差し替え)
- [ビルド・パッケージング・実行方法](#ビルドパッケージング実行方法)
- [プロジェクト構成・アーキテクチャ](#プロジェクト構成アーキテクチャ)
- [動作環境・依存ライブラリ](#動作環境依存ライブラリ)
- [トラブルシューティング](#トラブルシューティング)

---

## 主な機能

- **完全オフライン・低遅延の音声トリガー**
  - マイク入力（16kHz / 16bit / モノラル PCM）をバックグラウンドで常時監視します。
  - 音声認識の確定結果（`text`）だけでなく**部分認識結果（`partial`）**にも反応するため、発話が終わるのを待たずに即座に撮影できます。
  - 認識結果とキーワード双方の空白を除去した上で部分一致判定を行います。
  - デフォルトキーワードは `いま,今`（カンマ `,` または読点 `、` 区切りで複数登録可能）。
- **撮影対象の柔軟な切り替え**
  - **アクティブウィンドウ**（デフォルト）: 最前面ウィンドウの実描画領域を正確に切り出して撮影します。マルチディスプレイやモニターごとの異なる DPI スケーリングにも対応しています。
  - **画面全体**: 接続されている全ディスプレイを統合した仮想デスクトップ全体を撮影します。
- **クールダウン制御による誤連続撮影の防止**
  - 撮影後、一定時間（デフォルト `2` 秒）は次のトリガーに反応しません。
  - トリガー成立時に認識エンジンをリセット（`recognizer.reset()`）するため、同じ発話が何度も判定されるのを防ぎます。
- **自動保存・連番付与・通知**
  - 保存先: `%USERPROFILE%\Pictures\VoiceScreenshots\yyyyMMdd_HHmmss.png`（起動時にフォルダを自動作成）
  - 同じ秒内に複数回撮影した場合は `yyyyMMdd_HHmmss_1.png`、`yyyyMMdd_HHmmss_2.png` のように連番を付与し、既存ファイルの上書きを防ぎます。
  - 撮影完了時はシステムビープ音とタスクトレイのバルーン通知で知らせます。
- **タスクトレイ常駐 UI**
  - ウィンドウを出さずにシステムトレイに常駐し、右クリックメニューから撮影対象の変更、キーワード編集、保存先フォルダの表示、終了を行えます。

---

## 動作の仕組み

```text
[マイク入力 (16kHz / 16bit / モノラル)]
        │
        ▼  4096 bytes ごとに読み取り (voice-trigger-listener スレッド)
[Vosk 音声認識エンジン]
        │
        ├─ 部分認識結果 (partial) / 確定結果 (text) を取得
        ▼
[空白除去 ＋ キーワード部分一致判定]
        │  ※クールダウン期間外のみ判定
        ▼  一致！
[認識エンジンをリセット & クールダウン開始]
        │
        ▼
[ScreenshotService]
   ├─ ACTIVE_WINDOW: GetForegroundWindow → DWMWA_EXTENDED_FRAME_BOUNDS → DPI 補正 → Robot 撮影
   └─ FULL_SCREEN  : 全ディスプレイの bounds 結合領域 → Robot 撮影
        │
        ▼
[PNG 保存 (%USERPROFILE%\Pictures\VoiceScreenshots\yyyyMMdd_HHmmss.png)]
        │
        ▼
[ビープ音 ＋ タスクトレイ通知]
```

---

## 使い方（クイックスタート）

1. **アプリを起動する**  
   パッケージ版の場合は `VoiceScreenshot.exe` を実行します（開発環境からの実行は「[ビルド・パッケージング・実行方法](#ビルドパッケージング実行方法)」を参照）。
2. **待機開始を確認する**  
   起動するとシステムトレイに青いカメラのアイコンが追加され、「音声待機を開始しました（キーワード: いま, 今）」というバルーン通知が表示されます。
3. **キーワードを発話する**  
   マイクに向かって「いま」と発話すると、ビープ音とともにスクリーンショットが撮影・保存されます。
4. **タスクトレイメニューから操作する**  
   トレイアイコンを右クリックすると、以下のメニューが表示されます。

| メニュー項目 | 動作 |
| --- | --- |
| **アクティブウインドウを撮影** | 現在の最前面ウィンドウを手動で即座に撮影します（メニューが閉じた後に撮影）。 |
| **画面全体を撮影** | 接続中の全モニターを手動で即座に撮影します（メニューが閉じた後に撮影）。 |
| **撮影対象 ＞ アクティブウィンドウ** | 最前面ウィンドウのみを撮影します（デフォルト）。選択内容は即座に `config.properties` へ保存されます。 |
| **撮影対象 ＞ 画面全体** | 接続中の全モニターをまとめて撮影します。選択内容は即座に `config.properties` へ保存されます。 |
| **キーワード設定を変更** | 設定ダイアログを開き、キーワードを編集・保存します。再起動不要で即座に認識エンジンへ反映されます。 |
| **保存先フォルダを開く** | エクスプローラーで `%USERPROFILE%\Pictures\VoiceScreenshots` を開きます。 |
| **認識ログを開く** | `voice-screenshot.log` を開き、Vosk の認識結果やマイク・エラーのログを確認できます（トレイアイコンにマウスを合わせると最新の認識結果がツールチップにも表示されます）。 |
| **終了** | マイク監視スレッドを停止し、トレイアイコンを削除してアプリを終了します。 |

### キーワード設定のコツ

- **表記揺れをまとめて登録する**: 日本語音声認識では同じ発音でもひらがな・カタカナ・漢字が揺れることがあります。たとえば「いま」を使う場合は `いま,今`、「スクショ」を使う場合は `スクショ,すくしょ`、「撮って」を使う場合は `撮って,とって` のように複数登録しておくと反応率が安定します。
- **日常会話と被りにくい単語を選ぶ**: 部分一致（`contains`）で判定するため、「あ」「え」などの極端に短い語や会話で頻出する語は誤爆しやすくなります。`スクショ,スクリーンショット,はいチーズ` のような特徴的なフレーズも有効です。

---

## 撮影モードとマルチディスプレイ / 高 DPI 対応

### 1. アクティブウィンドウ（`ACTIVE_WINDOW`）

Windows 環境ではウィンドウの見た目の枠と OS 上の座標にズレ（ドロップシャドウや透明なリサイズ領域）が生じたり、モニターごとに拡大率（100% / 125% / 150% など）が異なることがあります。本アプリでは以下の手順で正確な座標を算出します（[`ScreenshotService.java`](src/main/java/com/voicescreenshot/ScreenshotService.java)）。

1. Win32 API `User32.GetForegroundWindow()` で現在の最前面ウィンドウハンドル（`HWND`）を取得します。
2. DWM API `Dwmapi.DwmGetWindowAttribute`（`DWMWA_EXTENDED_FRAME_BOUNDS`）でシャドウ余白を除いた物理ピクセル単位の矩形を取得します。失敗した場合は `User32.GetWindowRect` にフォールバックします。
3. ウィンドウ中心座標が属するディスプレイの `GraphicsConfiguration.getDefaultTransform()` から DPI スケール（`scaleX`, `scaleY`）を取得し、Java `Robot` が扱う論理座標へ変換します。
4. フォアグラウンドウィンドウが取得できない場合（デスクトップ選択中や特殊なシステム画面など）は、自動的に `FULL_SCREEN` へフォールバックします。

### 2. 画面全体（`FULL_SCREEN`）

`GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()` で全ディスプレイの論理領域を取得し、`Rectangle.union` で結合した領域全体を撮影します。

---

## 音声認識とトリガー判定の仕様

音声監視はデーモンスレッド `voice-trigger-listener` 上で実行されます（[`VoiceTriggerService.java`](src/main/java/com/voicescreenshot/VoiceTriggerService.java)）。

- **録音フォーマット**: `16000.0 Hz` / `16 bit` / `1 ch（モノラル）` / signed / little-endian
- **読み取りバッファ**: `4096 bytes`（オーディオラインの内部バッファは `8192 bytes`）
- **判定ロジック**:
  1. `recognizer.acceptWaveForm(buffer, bytesRead)` が `true` なら `recognizer.getResult()` の `text` フィールド、`false` なら `recognizer.getPartialResult()` の `partial` フィールドを Gson で抽出します。
  2. 前回のトリガー時刻から `cooldownSeconds` 秒未満の場合はスキップします。
  3. 認識テキストおよび登録キーワードから空白文字（`\\s+`）をすべて除去し、認識テキストにキーワードが含まれるか（`String.contains`）を先頭から順にチェックします。
  4. 一致した場合、`lastTriggerTimeMs` を更新して `recognizer.reset()` を呼び出し、スクリーンショット撮影コールバックを実行します。

---

## 設定ファイル（`config.properties`）

初回起動時に自動生成されます（文字コード: UTF-8）。

### 保存場所の優先順位

アプリの配置先が書き込み可能かどうかによって、以下の順で保存先が自動決定されます（[`AppPaths.java`](src/main/java/com/voicescreenshot/AppPaths.java)）。

1. **アプリケーションルートフォルダ**（`jpackage` 構成で `app/` 内に JAR がある場合はその親フォルダ）が書き込み可能な場合:  
   `<root>\config.properties`（ポータブル運用向け）
2. **実行ディレクトリ**が書き込み可能な場合:  
   `<appDir>\config.properties`
3. 上記が書き込み不可の場合（`Program Files` 配下にインストールした場合など）:  
   `%USERPROFILE%\.voice-screenshot\config.properties`

### 設定項目

```properties
keywords=いま,今
captureMode=ACTIVE_WINDOW
cooldownSeconds=2
```

| キー | デフォルト値 | 指定可能な値・説明 |
| --- | --- | --- |
| `keywords` | `いま,今` | トリガーにするキーワード。カンマ（`,`）または読点（`、`）区切りで複数指定できます。前後の空白は自動でトリムされます。 |
| `captureMode` | `ACTIVE_WINDOW` | 撮影対象。`ACTIVE_WINDOW`（アクティブウィンドウ）または `FULL_SCREEN`（画面全体）。大文字・小文字は区別されません。不正な値の場合は `ACTIVE_WINDOW` になります。 |
| `cooldownSeconds` | `2` | 撮影後のクールダウン時間（秒）。`0` 以上の小数を指定できます（例: `1.5`）。不正な値や負数の場合はデフォルト値 `2` が使われます。<br>※UI からは変更できないため、変更する場合は `config.properties` を直接編集してアプリを再起動してください。 |

---

## Vosk モデルの配置・差し替え

音声認識には [`app-resources/model`](app-resources/model) に同梱されている日本語スモールモデル（`vosk-model-small-ja-0.22`）を使用します。

### モデルの探索順序

起動時、以下の順序で `conf` フォルダを含む `model` ディレクトリを探索します（[`AppPaths.java`](src/main/java/com/voicescreenshot/AppPaths.java)）。

1. `<実行ディレクトリ>\model`
2. `<実行ディレクトリの親>\model`（`jpackage` でパッケージングした場合の構成）
3. `<カレントディレクトリ>\model`
4. `<カレントディレクトリ>\app-resources\model`（開発時の構成）
5. `%USERPROFILE%\.voice-screenshot\model`

いずれにも見つからない場合はエラーダイアログを表示して起動を中止します。

### モデルの差し替え方法

より認識精度の高い大規模モデル（例: `vosk-model-ja-0.22`）などを使いたい場合は、Vosk 公式サイトからモデルをダウンロードして展開し、中身（`am`, `conf`, `graph`, `ivector` 等を含むフォルダ）を `model` という名前で上記探索パスのいずれか（たとえば `%USERPROFILE%\.voice-screenshot\model` やアプリ直下の `model`）に配置して再起動してください。

---

## ビルド・パッケージング・実行方法

### 1. スクリプトで `.exe` / インストーラーをビルドする

[`build-exe.ps1`](build-exe.ps1) を使用すると、Maven ビルドと `jpackage` によるパッケージングを一括で実行できます。

```powershell
# アプリケーションイメージ (.exe + 同梱ランタイム + model) のビルド
# 出力先: target\dist\VoiceScreenshot
.\build-exe.ps1

# Windows インストーラー (.exe) のビルド (要 WiX Toolset 3.14+)
# 出力先: target\dist\VoiceScreenshot-1.0.0.exe
.\build-exe.ps1 -Installer
```

> [!NOTE]
> [`build-exe.ps1`](build-exe.ps1) 内の `$JavaHome`、`$MvnCmd`、`$LocalRepo` には開発環境固有のパスが記載されています。別環境でビルドする場合は環境に合わせてパスを書き換えてください。

### 2. Maven でビルドして直接実行する

```powershell
# 依存ライブラリ一式と JAR を target\jpackage-input\ に出力
mvn clean package

# 実行
java --enable-native-access=ALL-UNNAMED -jar target\jpackage-input\voice-screenshot-1.0.0.jar
```

> [!IMPORTANT]
> Java 27 では JNI / FFM を利用するライブラリ（JNA および Vosk）に対してネイティブアクセスの許可が必要です。`java` コマンドで直接起動する場合は必ず `--enable-native-access=ALL-UNNAMED` を付与してください（`jpackage` ビルド時は [`build-exe.ps1`](build-exe.ps1) で自動付与されます）。

---

## プロジェクト構成・アーキテクチャ

```text
voice-screenshot/
├── app-resources/
│   └── model/                   # Vosk 日本語モデル (vosk-model-small-ja-0.22)
├── src/main/java/com/voicescreenshot/
│   ├── Main.java                # エントリーポイント（Look&Feel設定、設定読込、モデル確認、トレイ起動）
│   ├── TrayApp.java             # SystemTray 常駐 UI・ポップアップメニュー・キーワード設定ダイアログ・通知
│   ├── VoiceTriggerService.java # マイク録音スレッドと Vosk によるキーワード検出ループ
│   ├── ScreenshotService.java   # Win32/DWM API によるウィンドウ座標解決・DPI 補正・PNG 保存
│   ├── AppConfig.java           # config.properties の読み書き・設定値の保持・スレッドセーフ更新
│   ├── AppLogger.java           # voice-screenshot.log への認識結果・動作ログ出力
│   └── AppPaths.java            # 設定ファイル・ログ・モデル・スクリーンショット保存先のパス解決
├── build-exe.ps1                # Maven + jpackage ビルドスクリプト
├── pom.xml                      # Maven 設定（Java 27 / 依存ライブラリ / コピータスク）
└── README.md
```

---

## 動作環境・依存ライブラリ

- **OS**: Windows 10 / 11（Win32 API / DWM API、SystemTray、`jpackage` 配布を前提としています）
- **Java**: JDK 27（`maven.compiler.release` = `27`）
- **マイク**: 16kHz / 16bit / モノラル録音に対応した入力デバイス
- **主な依存ライブラリ**（[`pom.xml`](pom.xml)）:
  - `com.alphacephei:vosk` (`0.3.45`) — オフライン音声認識エンジン
  - `net.java.dev.jna:jna` / `net.java.dev.jna:jna-platform` (`5.15.0`) — Win32 API（`User32`）および DWM API（`dwmapi`）呼び出し
  - `com.google.code.gson:gson` (`2.11.0`) — Vosk 認識結果（JSON）のパース

---

## トラブルシューティング

- **「Vosk 日本語モデル（model フォルダ）が見つかりませんでした」と表示される**  
  アプリと同じフォルダ（またはその親フォルダ）、もしくは `%USERPROFILE%\.voice-screenshot\model` に、`conf` フォルダを含むモデル一式が配置されているか確認してください。
- **「マイク入力（16kHz / 16bit / モノラル）が利用できません」と表示される**  
  Windows の「設定 ＞ プライバシーとセキュリティ ＞ マイク」でデスクトップアプリのマイクアクセスが許可されているか、および Windows のサウンド設定で既定の録音デバイスが有効になっているか確認してください。
- **キーワードを発話しても反応しない**  
  - トレイメニューの「キーワード設定を変更」から、ひらがな・カタカナ・漢字の表記揺れ（例: `いま,今`）を追加してみてください。
  - マイクの入力音量が極端に小さくないか確認してください。
  - 直前の撮影から `cooldownSeconds`（デフォルト 2 秒）経過しているか確認してください。
- **「アクティブウィンドウ」設定なのに画面全体が撮影される**  
  デスクトップをクリックした直後や一部の特殊なウィンドウなど、最前面ウィンドウの矩形が取得できない状態では、仕様上 `FULL_SCREEN` にフォールバックします。
- **コマンドラインからの実行時にネイティブアクセスに関する警告やエラーが出る**  
  `--enable-native-access=ALL-UNNAMED` オプションを指定して実行してください。
