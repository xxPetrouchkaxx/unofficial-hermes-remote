<img src="docs/icon.png" width="96" align="right" alt="アイコン">

# Unofficial Hermes Remote

[English](README.md) | 日本語

自分のPCで動かしている [Hermes Agent](https://github.com/NousResearch/hermes-agent) のWebダッシュボード（`hermes dashboard`）を、Androidのスマホ・タブレットから全画面で使うためのアプリです。Android 7.0以上。表示は端末の言語に合わせて、日本語・英語・ドイツ語・スペイン語・フランス語・イタリア語・ポルトガル語・ロシア語・中国語（簡体字／繁体字）・韓国語・インドネシア語に切り替わります（それ以外の言語では英語）。
ホーム画面のアプリ名は短く「Hermes Remote」と表示します。

> 個人が作った**非公式アプリ**です。Nous Research とは関係ありません。

## ブラウザで開くのと何が違う？
中身は同じダッシュボードです。PC側に追加で入れるものはありません。スマホで困る部分だけをアプリで直しています。

| | スマホのブラウザ | このアプリ |
|---|---|---|
| チャットで Esc・Ctrl+C・Tab・矢印・PgUp など | スマホのキーボードには無い | ワンタップのショートカットパネル（/new /stop /model などのボタンつき） |
| 日本語を文章の途中に挿入 | 文字列が崩れることがある（Gboard で確認） | 直してある |
| ターミナルのスクロールつまみのドラッグ | 指ではできない | できる |
| 長いエージェントの実行中 | 画面がスリープする | チャットを開いている間はスリープしない |
| 画面の広さ | アドレスバーとタブ | 全画面・専用アイコン |
| 接続が切れたとき | 白い画面やエラー | 接続アンテナ、案内画面、復帰したら自動で戻る |
| チャットのセッション一覧 | cron（定期実行）が積もる | 出さない |
| Android にアプリを終了されたあと | （該当なし） | 空のセッションを作らず、同じチャットのターミナルに繋ぎ直す（約30分以内） |

引き換えに、Android 専用で、Play ストアではなく APK で入れる非公式アプリです。ダッシュボードの作りに依存するので、Hermes の更新でショートカットが動かなくなることがあります。「ブラウザ」の列はダッシュボード自体の動きの説明で（アプリは同じページを表示しています）、すべての行をすべてのブラウザで確かめたわけではありません。

## できること
- ダッシュボードを全画面で表示。起動するとセッション画面の「履歴」タブが開く（チャットを開くと毎回空のセッションができてしまうため）。過去の会話は「Resume in Chat」で続きから、チャット画面（Hermes TUI）はタブから開ける
- 下部バーの ↑ ↓ Enter と、キーボードボタンで開くショートカットパネル
  - キー: Esc / Esc×2 / Ctrl+C / Tab / Shift+Tab / Alt+Enter / ← → / Home / End / PgUp / PgDn / Ctrl+U・K・W・O・T・R・L・X
  - コマンド: /new /stop /retry /undo /model /compress /usage /status /sessions /help（入力欄に入るだけ。Enterで実行）
- 左端のアンテナで接続状態を表示（緑＝接続中、灰の点滅＝確認中、赤＝接続できません）。切れると案内画面を出し、つながると自動で戻る
- 歯車ボタンで接続先をいつでも変更
- チャット画面を開いて接続しているあいだは画面がスリープしない

## インストール
1. [Releases](https://github.com/xxPetrouchkaxx/unofficial-hermes-remote/releases) から最新の `hermes-remote-<版>.apk` をスマホでダウンロード
2. 開いてインストール（「提供元不明のアプリ」の許可を求められたら、ダウンロードに使ったブラウザに許可する）
3. 初回起動で接続先を入力 →「接続テスト」→「保存して開く」

更新は、接続先の設定画面（歯車）の「アップデートを確認」を押すか、待つだけです。アプリが1日1回、新しい版が出ていないか調べ、ダウンロードの前に確認します。新しいAPKを手で上書きインストールしてもかまいません。どちらもログイン状態は残ります。
[Obtainium](https://github.com/ImranR98/Obtainium) にこのリポジトリのURLを登録すると、新しい版が出たときに知らせてくれます。

## サーバー側の準備（Hermes を動かしているPC）
外出先から使うには、PCとスマホの両方に [Tailscale](https://tailscale.com/) を入れて同じアカウントでログインしておくのがおすすめです。ポートをインターネットに開放する必要はありません。

### おすすめ: Tailscale Serve で HTTPS にする
通信が暗号化され、アドレスも名前で覚えやすくなります。

1. Tailscale の管理画面（DNS 設定）で **MagicDNS** と **HTTPS Certificates** を有効にする
2. ログイン方法を決める（`127.0.0.1` 以外から見られるダッシュボードにはログインが必須です）
   - かんたん: ユーザー名とパスワード。`~/.hermes/.env` に `HERMES_DASHBOARD_BASIC_AUTH_USERNAME` と `HERMES_DASHBOARD_BASIC_AUTH_PASSWORD`（または `_PASSWORD_HASH`）を書く
   - Nous アカウントでログイン: `hermes dashboard register`
3. `~/.hermes/.env` に公開アドレスを書く
   ```
   HERMES_DASHBOARD_PUBLIC_URL=https://<PC名>.<tailnet名>.ts.net
   ```
4. ダッシュボードをPC内だけで起動し、Tailscale Serve で中継する
   ```sh
   hermes dashboard --host 127.0.0.1 --port 9119 --no-open
   tailscale serve --bg 9119
   ```
5. アプリには `https://<PC名>.<tailnet名>.ts.net` を入力（`tailscale serve status` で確認できます）

### かんたん: Tailscale のIPに直接つなぐ
```sh
hermes dashboard --host 0.0.0.0 --port 9119 --no-open
```
アプリには `http://100.x.y.z:9119`（PCの Tailscale IP）を入力します。この場合もログイン設定（上の手順2）が必要です。Tailscale の中は暗号化されていますが、Nous ログインのコールバックやログインCookieはアドレスに結びつくので、`HERMES_DASHBOARD_PUBLIC_URL` も同じアドレスにそろえてください。家のLAN内だけで使うなら `http://192.168.x.x:9119` でもかまいません。

詳しくは Hermes の公式ドキュメント「Web Dashboard」の Authentication と Public URL の節を見てください。

### うまくつながらないとき
- スマホ側の Tailscale がオンか（Androidの「設定 → VPN → Tailscale → 常時接続VPN」をオンにすると確実）
- PCで `hermes dashboard` が動いているか。PCがスリープしていないか
- 「接続テスト」は、ログインなしで見られる `GET /api/status` に Hermes の応答（`version` と `gateway_state`）が返るかで判定しています

## 安全のための仕様
- `http://` で家のLAN・Tailscale・`localhost` 以外へつなごうとすると、保存前に警告を出します
- アドレスにユーザー名・パスワード・`?` 以降を含めることはできません
- ログインCookieと接続先は端末内だけに保存し、クラウドバックアップや機種変更時の移行の対象外にしています
- アプリが使う権限はインターネット、ネットワーク状態の確認、「不明なアプリのインストール」だけです（最後の1つは、アップデートを受け入れたときにだけ許可を求めます）
- アップデートの確認は `api.github.com` にこのプロジェクトの最新リリースを問い合わせるだけです（アカウント不要で、あなたの情報は送りません）。設定画面でオフにできます。ダウンロードしたAPKは、リリースに添えた SHA-256 と一致し、さらにインストール済みのアプリと同じ鍵で署名されている場合だけ入ります。Android の「高度な保護機能」がオンだと、Play ストア以外からのインストールが禁止されるため、アプリ内アップデートは使えません。オフにして手動で入れるか、adb で入れてください

## 開発者向け
JDK 17 と Android SDK 34 が必要です。`local.properties` に `sdk.dir=...` を書きます。自分用ビルドでは `hermes.url=<アドレス>` を書いておくと、初回の入力欄にそのアドレスが入ります（Gitには含めません）。

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug   # Windows は gradlew.bat
node --test tests/focus.test.cjs                      # 入力欄選択のテスト
```

リリースビルドの署名鍵は環境変数で渡し、リポジトリには置きません。
```sh
HR_KEYSTORE=/path/release.jks HR_KEYSTORE_PASSWORD=... HR_KEY_ALIAS=... HR_KEY_PASSWORD=... \
  ./gradlew testDebugUnitTest lintRelease assembleRelease
```
署名鍵を失くすと既存の利用者が更新できなくなります。必ずバックアップしてください。

### 仕組みの注意
チャット画面のショートカットは、ダッシュボードのターミナル（xterm.js）が日本語入力のために持っている仕組み（compositionend）を使ってバイト列を送っています（`assets/terminal-send.js`）。Hermes の更新でこの部分が変わると動かなくなる可能性があります。

## 変更履歴
- 2.5.1: GitHub のアカウント名変更（`xxPetrouchkaxx`。古いリンクは転送されます）に対応。**2.5.0 以前はアカウント名変更後の更新を見つけられないため、2.5.1 だけは手で入れてください**。README に「ブラウザで開くのとの違い」を追加
- 2.5.0: GitHub のリリースからアプリ内でアップデートできるようにした。設定画面（歯車）の「アップデートを確認」と、1日1回の自動確認（オフにできる）。ダウンロードは公開された SHA-256 と照合してから Android のインストーラーに渡す。「不明なアプリのインストール」の許可が必要で、Android の高度な保護機能がオンだと止められる
- 2.4.2: チャットの「Model & tools」のセッション一覧に、cron（定期実行）のセッションを出さないようにした
- 2.4.1: ターミナル右端のスクロールつまみを指でドラッグできるようにした。キーボードの矢印でカーソルを文章の途中に動かして日本語を挿入すると、文字列が崩れるのを直した
- 2.4.0: チャット画面を開いていて接続中のあいだは画面が自動でスリープしないようにした（ほかの画面や切断中は通常どおりスリープ）
- 2.3.2: Android にアプリを終了されたあとや接続が切れたあとにチャットを開き直しても、新しい空のセッションを作らず、動いているチャットの端末につなぎ直すように修正（ダッシュボードが切断後の端末を残す30分以内）
- 2.3.1: 英語・日本語以外の11言語の訳を見直し（Qwen4-MAX で確認）
- 2.3.0: Android 16 向けに更新（予測型「戻る」、画面端までの表示）。全角で入力したアドレスも受け付ける。サーバーにつながらないとき、WebView の長いタイムアウトを待たず約10秒で案内画面を出す。Redmi Pad 2（Android 16）で動作確認
- 2.2.0: アイコンを Hermes Agent の絵をターミナル風のドット表示にしたものに変更（`tools/make_icon.py` で生成）。13言語に対応（日英以外は機械翻訳）。リポジトリ名を `unofficial-hermes-remote` に変更
- 2.1.0: 名前を「Unofficial Hermes Remote」に。英語表示に対応（端末が日本語なら日本語）。README を英語版と日本語版に分けた
- 2.0.0: 誰でも使える配布版に。初回起動の接続先設定画面と歯車ボタンを追加し、接続先をビルド時の埋め込みから端末の設定に変更。パッケージ名を `io.github.yuttan.hermesremote`、アプリ名を「Hermes Remote」に変更（1.x とは別アプリとして入ります）。HTTPS（Tailscale Serve）に対応し、平文で外部へつなぐときは警告。リリース署名、バックアップ除外を追加
- 1.7: 接続先アドレスをソースから外し、`local.properties` から埋め込む方式に変更
- 1.6: Ctrl+X を追加
- 1.5: ソフトキーボードで入力欄が隠れる問題を修正
- 1.4: ショートカットパネル、アイコン変更
- 1.3: Tailscale 一本化、アンテナ表示、下部バー刷新

## ライセンス
MIT License（`LICENSE`）
