## Kenkoku Plugin（開発中）

Paper 26.3・Java 25 を対象に実装しています。P001〜P083 の初回範囲を実装し、自動検証を完了しています。実機確認（V001〜V030）はチェックリストで項目ごとに完了として記録されており、内容は下の「実機確認 TODO」にまとめています。GitHub Actions ではユニット・統合テストと MySQL / PostgreSQL の外部DBテストを実行します。

## コマンド一覧

| コマンド | 用途 | 権限（既定は OP） |
|---|---|---|
| `/ptp <ポイント名> [プレイヤー] [料金]` | ポイントへ移動します。料金・対象者は運営のみ指定できます | なし（料金・対象者指定は `kenkoku.point.admin`） |
| `/mypoint list [ページ]`、`/mypoint info <名前>` | 自分が登録した地点を確認します | プレイヤー |
| `/mypoint move <名前>`、`rename <名前> <新しい名前>`、`fee <名前> <金額>`、`delete <名前>` | 現在地へ移設、改名、料金変更、削除を行います | 登録者本人 |
| `/pts <ポイント名> <料金\|-> [国名\|-]` / `/pts remove <ポイント名>` | ポイントを保存・更新・削除します。料金の `-` は既存値を維持、国名は省略で既存を維持、`-` で解除します | `kenkoku.point.admin` |
| `/ptlist [半径] [ページ]` | 近隣ポイントを一覧します | なし |
| `/kenkoku-points [raw [ページ]]` | 近隣ポイントのチェストを開きます。`raw` で式の戻り値を表示します | なし（下記スクリプト導入時のみ） |
| `/treasury balance 青空国`・`/treasury deposit 青空国 100`・`/treasury withdraw 青空国 50`・`/treasury history 青空国` | 所属国・組織の残高、入出金と直近10件。出金は国王・ホストのみ | 所属者（所属外の履歴調査は `kenkoku.treasury.investigate`） |
| `/korg list [ページ]`・`/korg caste 青空国 list [ページ]` | 所属組織やカーストを表示。空白を含む名前も補完できます。同名や数字の名前は補完の区別表記を使います | 所属者 |
| `/kguest revoke 青空国 Alex` | 有効なゲスト招待を取り消します | 招待者または国王 |
| `/kbalance <get\|set\|add\|take> <プレイヤー> [金額]` | 共通通貨の残高を確認・補正します。プレイヤーは名前・セレクタ・UUID で指定できます | `kenkoku.balance.admin` |
| `/krecovery list [ページ]` / `/krecovery trade <プレイヤー> <取引ID> [--reason 理由...]` / `/krecovery banknote <プレイヤー> <DEPOSIT\|WITHDRAWAL> <金額> [--reason 理由...]` | 国の招待は帳簿の「保留中の招待」で確認します。このコマンドは復旧待ちの取引・紙幣を一覧し、対象を完全一致で指定した場合だけ保留を解除します（決済・返金・再実行は行いません） | `kenkoku.recovery.admin` |
| `/npcspawn <egg\|place> <NPC ID>` | NPC のスポーンエッグを取得、または配置します | `kenkoku.npc.spawn` |
| `/npcupdate` | 定義ファイルを再読込し、配置済み NPC を置き換えます | `kenkoku.npc.spawn` |
| `/kitem give <プレイヤー> <識別子> [値] [データ...]` | アイテムを付与します。対象は名前・セレクタ（`@s` は実行者自身）・UUID で指定できます。識別子が `wallet` ならお財布（値は指定不可）、`banknote` なら金額（正の整数）、`spawn_egg` なら NPC ID（正の整数）、`country_invitation` なら招待状（値は指定不可）、`country_management` なら国王用の帳簿（値は指定不可）、`trade_ticket` なら取引チケット（値は指定不可）を渡し、それ以外はオリジナルアイテムとして `[値]` を個数、以降をデータとして扱います | `kenkoku.item.admin` |
| `/kembed <acquire/pickup/cursor/move/use/consume/drop>[,...] [--consume/--keep] <command...>` / `/kembed clear` | 手に持ったアイテムへトリガー別のコマンドを設定・削除します。トリガーはカンマ区切りで複数指定でき、コマンド列は共通です。`--consume` は1件でもコマンドが実行された場合にアイテムを1個削除し、1件も実行されなかった場合は削除しません。実行できるコマンドは `config.yml` の `items.embedded-command-allowlist` に限定されます | `kenkoku.item.admin`（実質コンソールコマンド実行権限） |
| `/kcountry create <ID> <国名>` / `/kcountry rename <国名> [--] <新しい国名>` / `/kcountry delete <国名>` / `/kcountry king <add\|remove> <国名> <プレイヤー>` / `/kcountry import\|export` | 国と国王を管理します。`king add` は国名で国を指定し、対象プレイヤーをその国の国民と国王役職（`king`）にも登録します（既に別の国に所属している場合は拒否）。国名に空白がある場合は引用符なしで入力します。`king remove` は国籍と他の役職を残し、最後の国で解任したときに `king` を解除します。`delete` は所属者を解除して履歴を残します。`import` は国定義ファイルを取り込み、`export` は有効な国をファイルへ書き出します（バックアップ） | `kenkoku.country.admin` |
| `/knationality <set\|leave> <プレイヤー> [国名]` | 国名で補完し、空白を含む国名も指定できます。旧形式の数値IDは別の国名と重複しないときに使えます。プレイヤーは名前・セレクタ・UUID で指定できます | `kenkoku.country.admin` |
| `/krole list [国名] [--page 番号]` / `/krole assign <プレイヤー> <役職>` / `/krole remove <プレイヤー> <役職>` / `/krole reload` | 役職を一覧・付与・解除・再読込します。一覧は国名で絞り込めます。対象は名前・セレクタ・UUID で指定でき、オフラインの既知名も受け付けます | `kenkoku.role.admin` |
| Skript 式・エフェクト | 「Skript 連携」を参照 | Skript 導入時のみ登録 |

`/countryupdate`・`/kgive`・`/ksystemitem` は廃止しました。それぞれ `/kcountry import [ページ]|export`・`/kitem give` を使ってください（旧名のエイリアスはありません）。`/kcountry item` も廃止し、国王用の帳簿は `/kitem give <プレイヤー> country_management` で配布します。

`/kitem give` の識別子 `wallet`・`banknote`・`spawn_egg`・`country_invitation`・`country_management`・`territory_claim`・`point_register`・`guest_invitation`・`trade_ticket` は予約されており、オリジナルアイテムには使えません。同名のオリジナルアイテム定義は読み込み時に不正として扱われます。

運営は `/kitem give <プレイヤー名> point_register` で登録券を配布できます。右クリックで名前を入力し、現在地を登録します。成功時に券1枚と `points.registration-price`（既定1,000 G）を消費します。1人の上限は `points.registration-limit`（既定5件）です。自国領か未領有地で、他の地点から50ブロック以上離してください。

国名は補完から選択します。例は `/kcountry rename New Town -- West City` です。新しい国名に空白が含まれる場合は `--` で区切ります。区切りを含む国名や空白入りのポイント名は補完の括弧ごと使います（`/kcountry rename 「A -- B」 C`、`/pts 「駅 2」 -`、`/ptp 「駅 2」`）。数字の国名は `国:7` のように指定します。`/npcupdate 2`、`/kupdate 2`、`/kcountry import 2` は直近の更新結果の2ページ目を表示し、再実行しません。

## エラー表示

チャットの赤い `[エラー]` に続いて、原因と必要な対処が白で表示されます。例は「[エラー] 残高が不足しています。」です。黄色の `[使い方]` はコマンドの入力例です。処理結果が未確定と表示されたときは再実行せず運営に連絡してください。

## パッケージ構成

Javaコードは **責務の層 → 機能** の順で配置します。`KenkokuPlugin` は部品を組み立てる起動入口としてルートに残します。

| 配置例 | 責務 |
|---|---|
| `presentation/trade` | 取引イベントの受付と画面 |
| `application/currency` | 残高サービスの入口 |
| `domain/currency` | 金額の検証規則 |
| `infrastructure/currency` | 残高のSQLと通貨設定の読込 |
| `infrastructure/item` | Paperのアイテム付与・識別操作 |

SQLはRepositoryに集約し、サービスから接続を取り出す処理を除去しました。モデル層はPaper・DBから独立させています。依存方向は `AGENTS.md` に記載し、`ArchitectureTest` でソースの配置・参照を確認します。

## ビルドと検証

このリポジトリのルートで実行します。Java 25 と Maven が必要です。JDK の場所は実行環境で指定します。

```sh
mvn clean verify
```

ビルドのみを行う場合は次を実行します。サーバーへの配置や再起動は行いません。

```sh
sh build.sh clean
```

成果物は `target/kenkoku-plugin-1.0.0.jar` です。SQLite JDBC とネイティブライブラリを含み、Paper API・JUnit・Mockito は含みません。`original-` で始まる JAR は依存を含まない中間成果物です。`target/` は Git の追跡対象外です。

## 共通通貨

`config.yml` の `currency.name` と `currency.unit` で名称・表示単位を変更できます。初期残高は0です。残高はプラグインのデータ領域の `kenkoku.db` へ保存します。再参加や設定変更では既存残高をリセットしません。

運営用コマンドのプレイヤーは名前・セレクタ・UUID で指定できます。必要な権限は `kenkoku.balance.admin`、既定は OP です。

| コマンド | 動作 |
|---|---|
| `/kbalance get <プレイヤー>` | 残高を表示します。 |
| `/kbalance set <プレイヤー> <金額>` | 残高を指定額へ補正します。 |
| `/kbalance add <プレイヤー> <金額>` | 指定額を加算します。 |
| `/kbalance take <プレイヤー> <金額>` | 指定額を減算します。 |

金額は0から `9223372036854775807` までの整数です。負値・小数・範囲外を拒否します。残高不足や加算後の上限超過では更新しません。SQLiteの保存失敗はコマンド失敗として通知します。

残高更新は同期処理で、更新ごとに保存を確定します。競合する接続の待機上限は5秒です。実サーバーの負荷条件での性能は未検証です。異常終了時のアイテム受渡しとの整合性は後続タスクで扱います。

## 役職システム

役職定義はマスターデータ（HOCON ファイル）、プレイヤーへの付与は変動データ（DB の `player_roles` テーブル）、権限の適用は Bukkit の `PermissionAttachment` で行います。詳細なゲーム内システムは Skript 側に残します。LuckPerms 連携は将来対応です（今回は対象外）。

定義は `config.yml` の `roles.directory`（既定 `roles`、プラグインのデータフォルダ基準）に **1ファイル=1役職** で置きます。`_` で始まるファイル（`_example.conf`）は読み込みません。ディレクトリが無い場合は警告ログを出して0件で起動します。不正なファイルは他の役職を止めず、エラーとして報告します。再読込時にディレクトリが読めない場合は旧定義を維持し、失敗を通知します（個別役職の不正はその役職だけ除外します）。

```hocon
# roles/king.conf
id = "king"
name = "国王"
permissions = ["kenkoku.role.king", "kenkoku.country.admin"]
```

- 役職 ID は `id` で指定し `[a-z0-9_-]{1,255}` に一致します。`name` は必須・非空白、`permissions` は省略可（各要素は非空白）です。同じ ID のファイルが複数ある場合は、ファイル名順で後から読んだ方をエラーにします。
- 付与・解除は `/krole assign|remove <プレイヤー> <役職ID>` で行います。プレイヤーは名前・セレクタ・UUID で指定でき、オフラインの既知名は DB へだけ保存し、オンラインの場合だけ権限を再適用します。定義に無い役職 ID の付与は拒否しますが、定義から消えた役職 ID の解除はできます。同じ付与の再実行は冪等です。
- 権限適用は参加時・付与/解除・再読込後に対象プレイヤーへ再適用し、退出時とプラグイン無効化時に attachment を解放します。再適用時は旧 attachment を必ず外すため二重付与しません。役職の読み取りに失敗した場合は既存の権限を維持し、失敗を通知します。`roles.apply-permissions: false` の場合は何も適用しません。
- 付与データに定義の無い役職 ID が残っている場合は警告しますが、勝手に削除しません。
- 帳簿の国民一覧では、各プレイヤーの頭に代表の役職名を表示します。数字だけの役職IDを数値の降順で優先し、その他は辞書順の降順です。複数ある場合は `...` を付け、頭にカーソルを合わせると接続状態と全役職名が表示されます。新しいプラグインと `skript/kenkoku-country.sk` を一緒に更新してください。
- `/krole list [国名] [--page 番号]` は役職一覧と全保持者（オフライン含む）を所属国付きで表示し、国名を指定するとその国に所属するプレイヤーの付与だけに絞り込みます。定義から消えた役職の付与は `(定義なし)` として表示します。`/krole reload` は `roles.directory` の再読込と権限の再適用を行います。

### 旧形式（`roles.file`）からの移行

以前の `roles.file`（1ファイルに `roles { king { ... } }` をまとめた HOCON）も読み込めます。`roles.directory` が未設定の場合は `roles.file` の親ディレクトリを役職ディレクトリとして扱い、`roles.file` が指すファイルだけを明示的に読み込みます（拡張子は問いません）。`roles.directory` を設定した場合は `roles.file` は無視します。旧ファイルは各エントリを個別の役職として展開し、エントリのキーを役職 ID とします。不正なエントリはその役職だけエラーとして隔離し、他の役職は読み込みます。

役職ディレクトリ直下と `system/` の `*.conf`（`_` 始まりを除く）はすべて役職として読まれるため、旧ファイルのバックアップは役職ディレクトリの外に置いてください。内側に置くと通常の役職として読まれ、ファイル名順で古い定義が勝つことがあります。

1. `config.yml` の `roles.file` を `roles.directory` に置き換えます（旧ファイルが `roles/roles.conf` なら `directory: roles`）。
2. 旧ファイルをそのまま役職ディレクトリに置くか、`roles/king.conf` のように 1ファイル=1役職へ分割します。
3. `/krole list [国名] [--page 番号]` で役職と保持者が変わっていないことを確認し、不要になった旧ファイルを削除します。バックアップは役職ディレクトリの外へ退避します。

## 埋め込みコマンド（/kembed）

`/kembed` で設定したコマンドはコンソール権限で実行されます。`kenkoku.item.admin` は実質的にコンソールコマンド実行権限になるため、付与先を限定してください。

実行できるコマンド名は `config.yml` の `items.embedded-command-allowlist` に限定されます。既定は `give`、`tellraw`、`say`、`title`、`playsound`、`particle`、`effect` です。このキーがない場合は同梱の既定リストが有効で、明示的に空のリストを指定するとすべて拒否します。実効的な許可リストは起動時の INFO ログに出力します。ここにないコマンドは実行せず警告ログを出します。実行時はプレイヤーUUID・名前・コマンド名と引数件数を INFO ログに残し、引数の内容は記録しません。

## NPC取引の現在地

- アイテムの共通付与処理は、インベントリに収まらない残りをプレイヤーの位置へ落とします。
- オリジナルアイテムは永続データ `kenkoku:original_item_id` の文字列で識別します。識別子は英小文字で始まる英小文字・数字・アンダースコアです。
- NPC生成処理は村人に `kenkoku_npc` タグと整数の `kenkoku:npc_id` を付与します。ゲーム内の作成・更新は `/npcspawn`・`/npcupdate`・`/kupdate` で行います。
- 取引画面の結果は表示用です。標準の取引イベントをキャンセルし、登録済みNPC・画面・取引ID・チケットを検証した要求だけを専用処理へ渡します。
- 国・国籍は `/kcountry`・`/knationality` で管理します。国を削除すると所属者は解除され、`nationality_history` に履歴が残ります。
- テレポートの料金・権限制御は `/ptp`・`/pts`・Skript エフェクトで共通の処理を通ります。移動成功後に課金し、未課金・課金不明はログに残します。
- 取引と紙幣の不確定状態は DB に保留として記録し、同じ操作の再実行を拒否します。自動照合は行わず、運営は `/krecovery list [ページ]` で保留を確認し、`/krecovery trade <プレイヤー> <取引ID> [--reason 理由...]` / `/krecovery banknote <プレイヤー> <DEPOSIT\|WITHDRAWAL> <金額> [--reason 理由...]` で対象を完全一致で指定して解除します。プレイヤーは名前・セレクタ・UUID で指定できます。解除だけでは決済・返金・再実行を行わないため、結果を確認してから解除してください。解除時は実行者・対象・日時・理由が INFO ログに残ります。理由は200文字以内で、省略時は「未指定」です。

## 取引の支払いと受渡し（P019〜P021）

`application/trade/TradeService.execute(player, terms, currencyReward, rewards)` をPaperのメインスレッドから呼びます。現在は内部処理として検証した段階で、NPC設定と実際の取引受付への接続は後続タスクです。

- `TradeTerms` は通貨額とアイテム識別子ごとの必要数です。同じ識別子の重複指定と複数スタックを合算します。財布・紙幣の所持は条件にしません。
- 通常アイテムのキーは `minecraft:stone` など、オリジナルは `miner_potato` などの識別子です。オリジナルを同じ素材の通常アイテムの代わりに消費しません。
- 支払いアイテムは通常の収納スロットから取り、装備・オフハンドは自動消費しません。処理直前に内容が変わっていれば成立させません。
- 通貨の支払いと報酬は1回の条件付きSQLと明示的なトランザクションで更新します。支払い時点の残高不足と、報酬加算後の上限超過を拒否します。
- 通常の報酬は共通付与処理を使い、入らない分はプレイヤーの位置へ落とします。通貨報酬は紙幣にせずデータ残高へ加算します。

| 結果・例外 | 意味と扱い |
|---|---|
| `SUCCESS` | 決済と報酬付与が完了しました。 |
| `INSUFFICIENT_BALANCE` / `INSUFFICIENT_ITEMS` | 支払い条件が不足しています。何も消費しません。 |
| `BALANCE_REJECTED` | 検証後の残高競合・上限超過などで決済しませんでした。支払いアイテムを戻します。 |
| `INVENTORY_CHANGED` | 検証後に収納内容が変わりました。上書きせず、課金しません。 |
| 通常の `SQLException` | 支払い前、またはDBのロールバックを確認した失敗です。消費済みの支払いアイテムの復元を試み、報酬は渡しません。 |
| `BalanceRepository.SettlementUncertainException` | コミット・ロールバックの確定状態が不明です。接続の再利用を止め、支払いアイテムを自動返却せず、報酬を渡しません。確認前の再実行はできません。 |
| `TradeService.DeliveryException` | 決済は確定しましたが報酬の受渡し結果が不明です。返金や再付与を自動実行しません。 |

収納内容の外部変更やアイテムAPIの障害で復元自体に失敗する場合があります。復元の失敗は元の例外へ付加します。不確定な取引は `trade_recovery` に保留として記録し、同じプレイヤー・取引IDの再実行を拒否します。自動照合は行わず、保留の解除は `/krecovery` でプレイヤーと取引IDを指定して行います。プラグイン起動時にも保留件数が INFO ログに出ます。

紙幣の入出金も `banknote_recovery` で同じように保護します。入金は保留記録→手持ちを1枚減算→プレイヤーデータ保存→残高加算→保留解除の順です。同額紙幣は従来どおりスタックできます。上限による拒否時のみ紙幣を戻し、結果不明時は運営が残高と所持品を照合します。プレイヤー保存とDBは別系統であり、保存の失敗が通知されない場合やバックアップの巻き戻しによる複製までは検知できません。引き出しは保留記録→残高減算→紙幣付与→保留解除の順で、付与に失敗した場合は残高を戻して `SEVERE` ログを出します。

## 取引イベントとクエスト回数（P022〜P025）

同じプレイヤー・NPC・取引 ID の操作は、1サーバーティック（処理周期）につき1回受理します。画面を置き換えると、古い画面で発行したレシピは無効になります。バニラの取引結果はキャンセルします。

`KenkokuTradeEvent` は、受付済みの取引を専用処理が終えた時点で1回通知する同期イベントです。`getPlayer()`、`getNpcEntityId()`、`getNpcDefinitionId()`、`getTradeId()`、`getResult()` で結果を取得できます。受理されなかった操作には発火しません。

| イベントの結果 | 発火条件 |
|---|---|
| `SUCCESS` | 支払い、残高更新、報酬付与が完了しました。 |
| 支払い条件・回数上限などの不成立 | 取引処理が不成立の理由を返しました。 |
| `PAYMENT_UNCERTAIN` | DBの決済結果が未確定です。 |
| `DELIVERY_UNCERTAIN` | DBが確定し、報酬の付与結果が未確定です。 |
| `RECOVERY_PENDING` | 同じ取引の過去の結果が未確定なため、実行せず保留しています。 |
| `EXECUTION_ERROR` | その他の決済処理エラーを記録しました。 |

クエスト回数はプレイヤー UUID と取引 ID の組で SQLite に保存します。同じ ID を扱う NPC 間で回数を共有し、販売と買取には回数上限を適用しません。残高と回数を同一トランザクションで確定します。DB 確定後にアイテム報酬の付与結果が不明になった場合は、確定した残高と回数を保持します。

## NPC 定義の読込形式（P026〜P030）

HOCON と JSON は1ファイルに1体分を記述します。`name` は必須です。`id`、`skin`、`profession` は省略でき、`type` は `trade`、`level` は `1`、`trades` は空リストが既定値です。タイプは `trade` と `teleport` です。取引は表示位置 `slot` と表示用アイテム `view_item_id` を持ちます。取引の本体は `title`、`type`（`quest`、`sell`、`buy`）、`costs`、`rewards` で表します。クエストの `limit` の既定値は1回です。`id`、`slot`、`view_item_id` だけの取引行は共有取引 ID への参照です。

```hocon
id = 8
name = "商人"
trades = [
  {
    id = 12
    slot = 0
    view_item_id = "minecraft:emerald"
    title = "石の納品"
    type = quest
    costs = { items = [{ id = "minecraft:stone", amount = 2 }] }
    rewards = { currency = 15 }
  }
]
```

CSV は固定ヘッダー `kind,id,slot,name,type,view_item_id,skin,level,profession,limit,amount` を使います。先頭の `npc` 行に NPC の項目を書き、`trade` または `reference` 行を続けます。取引の `name` は HOCON・JSON の `title` に対応します。`cost` と `reward` の行は、先に現れた `trade` の `slot` を指定します。`id` にアイテム識別子を入れると `amount` は個数になり、`id` を空にすると通貨額になります。引用符とフィールド内の改行は RFC 4180 の形式に従います。金額と個数は小数点や指数を使わない整数で入力します。読込ライブラリは [Lightbend Config](https://lightbend.github.io/config/latest/api/com/typesafe/config/Config.html) と [Apache Commons CSV](https://commons.apache.org/proper/commons-csv/) です。

## Skript 連携（P074〜P077）

Skript がサーバーに入っている場合だけ、起動時に式とエフェクトを登録します。Skript がなくても他の機能は動きます。ビルドには Skript 2.17.2 の jar をローカルの Maven リポジトリへ導入してください。

```sh
mvn install:install-file -Dfile=<Skript jar> -DgroupId=org.skriptlang -DartifactId=skript -Dversion=2.17.2 -Dpackaging=jar
```

GUI スクリプトを作る人向けの契約です。

- 式: `nearby point entries of %player% within %number% [blocks]`
  - 戻り値は文字列のリストで、1ポイントにつき `id|name|x|y|z|fee` を連結した1行です。
  - プレイヤーと同じワールド・ディメンションにあり、高さを含む半径 N 以内（境界を含む）のポイントを近い順に返します。
- エフェクト: `teleport %player% to point %number%`
  - `number` には式が返した `id` を渡します。残高の増減は Skript 側で実装せず、必ずこのエフェクトを通します。
  - 失敗時はプレイヤーへ結果名を表示します: `INSUFFICIENT_BALANCE`、`WORLD_NOT_LOADED`、`DIMENSION_MISMATCH`、`TELEPORT_REJECTED`、`UNCHARGED_MOVE`、`UNCERTAIN_CHARGE`。引数不正・DB エラーは `ERROR` です。

### NPC の GUI 種別

`config.yml` の `npc.gui` で、NPC 画面の描画方法をサーバー単位で選びます。

| 値 | 内容 |
|---|---|
| `normal` | バニラの画面。取引は村人の取引画面、テレポートは近隣ポイントを商人画面に表示する。 |
| `skript` | Skript のチェスト GUI。`npc.teleport-display-command` と `npc.trade-display-command` を実行する。取引の NPC 文脈は一時的な引き渡しでスクリプトへ渡される。 |
| `original` | Java版のDialogと統合版のJSON UI（パック未適用時はGeyser標準フォーム）。国管理、招待、財布設定にも適用します。[素材の生成と設定](ui/README.md) |

コマンドが空の場合は「一覧は現在利用できません」と表示します。

### テレポート専用 NPC のチェスト画面（V021・V022）

1. [kenkoku-points.sk](skript/kenkoku-points.sk) を `plugins/Skript/scripts/` に置きます。JAR とは別に配布します。
2. `plugins/KenkokuPlugin/config.yml` の既存の `npc` 節で次の2項目を変更し、サーバーを再起動します。コマンドの先頭に `/` は付けません。

   ```yaml
   npc:
     gui: skript
     teleport-display-command: "kenkoku-points"
   ```

3. `type = teleport` の NPC に話しかけるか、プレイヤーとして `/kenkoku-points` を実行します。コンパスに行き先名・座標・料金が表示されます。1ページ45件で、下段の矢印でページを移動できます。コンパスをクリックすると表示時の ID を使って移動します。課金はプラグインが移動成功後に行います。画面を開いている間は1秒ごとに再描画され、料金やポイントの増減が反映されます。再描画は開いた時点の ID 順を固定したまま各スロットの表示だけを更新し、新しく増えたポイントは次に開いたときに表示されます。

**取引 NPC にも `npc.gui` が適用されます。** `skript` で `trade-display-command` が空の場合は取引が利用できません。通常取引を維持したまま画面だけを検証する場合は `normal` のまま手順2を省き、スクリプト配置後に `/sk reload kenkoku-points` を実行してコマンドから開きます。

検索半径の初期値は V022 に合わせて10ブロックです。変更する場合はスクリプト冒頭の `radius` を編集して `/sk reload kenkoku-points` を実行します。`/kenkoku-points raw` は同じ検索結果をチャットに1行ずつ表示します。

テスト環境では [points-test.sk](skript/tests/points-test.sk) も同じ scripts フォルダに置き、`/sk reload points-test` を実行します。読み込みエラーがなく、コンソールに `FAIL` が出ずに `points-test 終了` が表示されれば、表示・ページ境界・選択 ID の検査は成功です。

### 取引 NPC のチェスト画面

1. [kenkoku-trade.sk](skript/kenkoku-trade.sk) を `plugins/Skript/scripts/` に置きます。JAR とは別に配布します。
2. `plugins/KenkokuPlugin/config.yml` の `npc` 節を次のように変更し、サーバーを再起動します。

   ```yaml
   npc:
     gui: skript
     trade-display-command: "kenkoku-trade"
   ```

3. 取引 NPC に話しかけると、取引の一覧がチェスト画面で開きます。タイトル・種別・支払い・受取・上限が表示され、クリックすると決済はプラグインの共通経路で実行されます。

NPC の文脈（定義 ID とエンティティ UUID）は、話しかけた直後の1回だけ有効な引き渡しとしてスクリプトへ渡されます（`trade context of player`）。プレイヤーがコマンドを直接入力しても文脈は無いため、遠隔から取引画面を開くことはできません。

## 実機確認 TODO

自動テストは Paper のイベント・インベントリを模擬した境界までです。以下は実サーバー(Java版・Geyser 経由の統合版)で確認し、チェックリスト V001〜V030 で完了として記録した項目です。各項目の詳細な結果・日付・注記はチェックリストを参照してください。V008・V019 は修正後の再起動での再確認が注記されています。

- [x] NPC 取引画面: 表示用アイテム・取引チケット・結果の表示、成立時の支払いと報酬
- [x] お財布: アクションバーの残高表示(メインハンド・オフハンド)、しゃがみ使用で通貨と引き出し額を選択
- [x] 紙幣: 1枚だけ入金されること、二重イベントで同一プレイヤーの再入金を拒否すること
- [x] 紙幣の引き出し: 残高が減り、紙幣が渡ること(インベントリ満杯時はその場に落ちること)
- [x] スポーンエッグと `/npcspawn`: 権限なしの拒否、未登録 ID の拒否、配置位置
- [x] `/npcupdate`: 旧 NPC の置き換え、画面の閉鎖、未ロード個体への対応
- [x] ポイント一覧: `/ptlist`、Skript GUI の表示、選択時の移動と課金
- [x] テレポート専用 NPC: 話しかけたときの一覧表示
- [ ] オリジナルアイテム: `/kitem give` の表示・識別・エンチャント、埋め込みコマンドの取得時実行とカーソル取得の重複
- [x] アイテムの実在検証: 登録済み・未登録・同名別識別子のアイテムを使った取引(ユーザー確認項目)
- [x] 国・国籍: `/kcountry`・`/knationality` の反映と表示
- [x] 外部 DB: config を mysql / postgresql にした実接続(開発用 compose は `servers/mysql`、`servers/postgresql`)
- [x] Java版・統合版(Geyser)の両方での操作

## 検証範囲と残作業

自動テストでは、金額範囲・起動失敗・DBの接続と保存・同時引き落とし・保存失敗・再接続・コマンド権限・アイテム付与・識別・NPC生成・取引要求の照合・定義ファイルの往復・国と国籍・ポイントと移動の課金・停止時の保存完結を確認しています。SQLite は実際の一時DBを使い、MySQL・PostgreSQL は接続設定がある場合だけ統合テストします。Paper のイベントとインベントリの境界は模擬オブジェクトで確認しています。

実機確認（V001〜V030）の各項目はチェックリストで完了として記録されています。ただし V008・V019 は修正後の再起動での再確認が注記されており、チェックリスト末尾の記録表には更新前の「未実施」表記が残っているため、最新の状態は各項目の記録で確認してください。2026-12-18 時点のクリーンビルドではユニット・統合テスト300件（外部DB設定なしの1件はスキップ）と配布 JAR の点検2件が成功しています。

## 参照資料

- [Paperプロジェクト設定](https://docs.papermc.io/paper/dev/project-setup/)
- [Paperの永続データ](https://docs.papermc.io/paper/dev/pdc/)
- [JUnit 6.1.3](https://docs.junit.org/6.1.3/overview.html)
- [SQLite JDBC](https://github.com/xerial/sqlite-jdbc)
- [Paperの収納スロットとアイテム操作](https://jd.papermc.io/paper/26.3/org/bukkit/inventory/Inventory.html)

## 複数通貨と両替

- 全員が `/kfx list [ページ]` で自分の残高・レートを確認できます。通貨名は全体で一意です。単位が同じでも名前で区別します。
- 国王・ホストは `/kfx create <単位> <通貨名> <組織名>` と `/kfx edit <新単位> <新通貨名> <通貨名>` を使えます。`/kfx delete <通貨名>` の確認後に `/kfx confirm-delete <通貨名>` で削除すると残高は保存されますが使えなくなります。
- 国王・ホストが `/kfx propose 1 10 青空貨` を実行し、別の運営者が `/kfx approve 1 10 青空貨` で承認すると、共通通貨1に対して青空貨10になります。承認と `/kfx export` には `kenkoku.exchange.approve`（既定OP）が必要です。出力時点の承認済みレートをデータフォルダーの `exchange-rates.yml` に保存します。
- 所属者は `/kfx deposit 100 青空国` で国庫から準備金に移し、`/kfx reserve 青空国` で預入・拘束額を確認できます。国王・ホストのみ `/kfx withdraw 10 青空国` で未拘束分を国庫へ戻せます。
- 所属にかかわらず `/kfx quote 10 共通通貨 青空貨` で見積もり、30秒以内に `/kfx exchange 10 共通通貨 青空貨` で確定します。組織通貨間は共通通貨経由で各段階で切り捨てます。受取額が0、残高や準備金が不足、見積もりが変化した場合は決済しません。

## 財布と組織紙幣

財布をしゃがんで使用し、共通通貨または所属先の通貨を選び、1〜100万の7段階から引き出し額を選びます。設定は本人ごとに保存し、選択時の両替や紙幣発行はありません。所属を失った場合は再設定してください。

通常使用で選んだ通貨の紙幣を1枚発行します。紙幣を使うと所属や財布設定にかかわらず、発行時の通貨へ1枚分入金します。改名後も同じ通貨に入金できます。廃止済み通貨は使用できません。既存のNPC取引・国庫・移動料金は共通通貨のままです。

## GitHub Releasesへの配布

1. 公開する版を `pom.xml` の `version` に設定し、実機確認と昇格を済ませて `main` に取り込みます。
2. `main` に含まれる対象コミットに、版番号の先頭に `v` を付けたタグ（例 `v1.0.0`）を付け、そのタグだけをpushします。**この操作で自動公開されます。**
3. Actions の Release で既存CI（Java 25、Maven、MySQL、PostgreSQL）の成功後、タグ・JAR・内蔵の `plugin.yml` の版が一致し、タグの移動がない場合に、リリースノートと次の3ファイルを公開します。

| ファイル | 用途 |
|---|---|
| `kenkoku-plugin-1.0.0.jar` | Paperサーバーの `plugins` に配置します。 |
| `kenkoku-skript-1.0.0.zip` | Skript連携を使う場合に `plugins/Skript/scripts` へ展開します。テスト用スクリプトは含みません。 |
| `SHA256SUMS` | 全ファイルを同じディレクトリに置き、`sha256sum -c SHA256SUMS` で検査します。 |

通常のブランチ更新・PRでは公開しません。既存リリースは上書きしません。失敗時は実行ログと同名の下書きの有無を確認してください。公開済みの版を修正する場合は新しい版番号とタグを使います。
