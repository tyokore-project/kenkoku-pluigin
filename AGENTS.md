## Javaの配置と責務

`src/main/java/jp/tyokore/kenkoku/` は、責務の層 → 機能 → クラスの順に配置します。テストも同じ層・機能に配置します。

| 層 | 責務 |
|---|---|
| `presentation/{feature}` | コマンド、イベント受付、画面の表示と入力検証 |
| `application/{feature}` | サービス、複数機能をまたぐ操作の進行管理、処理要求 |
| `domain/{feature}` | JDKだけで表現できるモデルと検証規則 |
| `infrastructure/{feature}` | Repository、設定読込、DB接続、Paperによるアイテム・NPC操作 |

- `KenkokuPlugin` だけをルートに置き、生成・接続・登録・終了処理を担当させます。他のクラスからこの起動クラスへ依存させません。
- `domain` は他の層やPaper・JDBCに依存させません。
- `infrastructure` は `domain` を利用できます。`application`・`presentation` に依存させません。
- `application` は `domain` と具体的なRepositoryを利用できます。画面・コマンド・接続管理に依存させず、SQLを書きません。
- `presentation` は下位の各層を利用できます。複数機能にまたがる決済の進行管理は `application` に置きます。
- 接続・SQL・保存確定は `infrastructure` に集約します。呼出し側へ接続を公開しません。
- `SqliteStore.transaction` のコールバックではSQLだけを実行し、commit・rollback・autocommitやゲーム内アイテムの操作を行いません。
- 決済結果が未確定の例外に対して、確認せずに返金・アイテム返却・再実行を行いません。
- インターフェースやDIフレームワークは、現在の用途に必要な場合だけ追加します。

## 検証とGit

このリポジトリのルートで `mvn clean verify` を実行します。構造の変更は `mvn -Dtest=ArchitectureTest test` でも確認できます。

Git操作には上位のプロジェクト指示と、ユーザーが承認したコンテナ・名義を適用します。パッケージ移動では参照元とテストを更新し、クリーンビルドで旧クラスが残らないことを確認します。

## 実機確認

自動テストは Paper のイベント・インベントリを模擬した境界までの検証です。Java版・統合版の実サーバーでの操作確認は、全タスク完了後にまとめて行います。

- 実機で確認する要素を TODO 一覧として文書化し、ユーザーと一緒に確認します。
- 未実施の確認を成功として扱いません。確認できない項目は未確認として記録します。
- サーバー配置・再起動・push は、ユーザーの明示的な指示があるまで行いません。

