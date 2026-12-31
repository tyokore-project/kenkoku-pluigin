## 専用UIの利用手順

Paper 26.3、Java 25を使用します。統合版には同じサーバー上の Geyser-Spigot が必要です。検証版は 2.12.2-b1333 です。プロキシだけにGeyserを置く構成は未検証です。

1. プラグイン直下で `mvn clean verify` を実行します。Skriptのビルド依存は親READMEの手順で用意してください。
2. HTML見本を引数に渡します。素材を作る環境のみ Python 3、Playwright と Chromium が必要です。下記は通常のプロジェクト配置での例です。
3. 生成した `target/ui/java.zip` を運営の配布先に置きます。プレイヤーから取得できるHTTPSのURLと、下記で求めたSHA-1（ファイル照合値）を設定します。
4. 統合版は `target/ui/bedrock.mcpack` を Geyser の `packs` に配置します。任意配布には `gameplay.force-resource-packs` と `gameplay.enable-integrated-pack` の両方を false にします。統合パックを使う他機能への影響を検証してから反映してください。
5. `config.yml` の `npc.gui` を `original` にして、停止中の検証サーバーにビルドしたJARを配置し、起動します。既定値は `normal` です。

```bash
python3 -m pip install playwright
python3 -m playwright install chromium
python3 ui/build.py ../../doc/materials/design/shop-ui.html
shasum target/ui/java.zip
```

```yaml
npc:
  gui: original
  ui-pack-url: ""
  ui-pack-sha1: ""
```

空欄のままならJava版は標準表示です。参加後に任意配布し、適用成功したプレイヤーだけに布と紋章を表示します。server.properties で同じパックを重複配布しないでください。統合版は適用を判別できないため標準画像付きフォームを使います。統合版パックの布素材は表示検証用です。プレイヤー側に追加のMODや手動導入は必要ありません。

## 操作

- 取引NPCから商品を選び、1回分の条件を確認します。＋と−で回数を変えて実行するか、「取引回数」で1・8・16・32・64回のいずれかを選んで即時実行します。両方の値は掛け合わせません。
- 移動NPCの一覧では料金を確認し、目的地を選ぶと移動します。
- 国管理アイテム、または権限を持つプレイヤーの `/kcountry manage` から国王を務める国を管理します。招待状から未回答の招待を選び、承認または拒否します。戻るだけでは回答しません。
- 財布はしゃがみ使用で設定し、通常使用で引き出します。

## 生成物と切り戻し

`build.py` は見本の布とSVG紋章を描画し、`bedrock.py` は統合版のボタン画像とJSON UIを生成します。商品画像には統合版の既存テクスチャを使い、未対応の素材は用途別の代表画像になります。パック未適用時は同じ選択肢を標準フォームで操作できます。画面を追加する際は `NpcDialog.Screen` と生成側の screens の順番を合わせます。パックの内容を変更したら照合値も更新します。

識別用の紙だけを確認する場合は `target/ui/seal.json` を Geyser の `custom_mappings` に置き、再起動します。Java版の検証コマンドは `/give @s paper[minecraft:item_model="kenkoku:seal"]` です。通常の紙や財布には設定しません。統合版実機での識別画像は未確認です。

装飾を外すにはJava版の両欄を空にし、Geyserから今回のパックと対応表を外して再起動・再接続します。画面方式を戻すには元の `npc.gui` とSkript設定に戻します。
