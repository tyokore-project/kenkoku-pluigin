## Kenkoku Plugin（開発中）

Paper 26.3・Java 25 を対象に実装しています。P001〜P018 の実装と自動検証まで完了しています。NPC取引の支払い・報酬・回数制限、定義ファイル読込、財布、国籍、課金付き移動、Skript連携は未完成です。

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

運営用コマンドはUUIDを対象にします。必要な権限は `kenkoku.balance.admin`、既定は OP です。

| コマンド | 動作 |
|---|---|
| `/kbalance get <UUID>` | 残高を表示します。 |
| `/kbalance set <UUID> <金額>` | 残高を指定額へ補正します。 |
| `/kbalance add <UUID> <金額>` | 指定額を加算します。 |
| `/kbalance take <UUID> <金額>` | 指定額を減算します。 |

金額は0から `9223372036854775807` までの整数です。負値・小数・範囲外を拒否します。残高不足や加算後の上限超過では更新しません。SQLiteの保存失敗はコマンド失敗として通知します。

残高更新は同期処理で、更新ごとに保存を確定します。競合する接続の待機上限は5秒です。実サーバーの負荷条件での性能は未検証です。異常終了時のアイテム受渡しとの整合性は後続タスクで扱います。

## NPC取引の現在地

- アイテムの共通付与処理は、インベントリに収まらない残りをプレイヤーの位置へ落とします。
- オリジナルアイテムは永続データ `kenkoku:item_id` の文字列で識別します。識別子は英小文字で始まる英小文字・数字・アンダースコアです。
- NPC生成処理は村人に `kenkoku_npc` タグと整数の `kenkoku:npc_id` を付与します。
- 取引画面の結果は表示用です。標準の取引イベントをキャンセルし、登録済みNPC・画面・取引ID・チケットを検証した要求だけを専用処理へ渡します。
- これらの部品は、後続の設定読込・配置・取引成立処理へ接続する前の段階です。ゲーム内でのNPC管理経路はまだ提供していません。

既存の `/pts`・`/ptp` は雛形です。権限制御と課金処理の実装は後続タスクであり、このビルドを完成版として運用する段階ではありません。

## 検証範囲と残作業

自動テストでは、金額範囲・起動失敗・SQLiteの接続と保存・同時引き落とし・保存失敗・再接続・コマンド権限・アイテム付与・識別・NPC生成・取引要求の照合を確認しています。SQLiteは実際の一時DBを使い、Paperのイベントとインベントリの境界は模擬オブジェクトで確認しています。

Java版・統合版での操作、取引画面の見た目、実インベントリのスタック結合、サーバー上での起動は未確認です。次は P019〜P025 の支払い・報酬・二重実行防止・回数制限を実装します。

## 参照資料

- [Paperプロジェクト設定](https://docs.papermc.io/paper/dev/project-setup/)
- [Paperの永続データ](https://docs.papermc.io/paper/dev/pdc/)
- [JUnit 6.1.3](https://docs.junit.org/6.1.3/overview.html)
- [SQLite JDBC](https://github.com/xerial/sqlite-jdbc)
