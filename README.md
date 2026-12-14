# Iroha

Kasuri（ブロックブラシ / ブロックボックス）と Collarpallet（立体カラーパレット）を統合した MultiLoader mod。

- Minecraft 26.3 / Java 25
- Fabric（Fabric API 必須）と NeoForge（前提modなし）
- クライアントだけに入れても、Iroha の無いサーバーに接続できる（そこでは何もしない）
- テンプレート: [jaredlll08/MultiLoader-Template](https://github.com/jaredlll08/MultiLoader-Template)（26.3 ブランチ）

## 構成

```
common/    ローダー非依存のコード（バニラ + NeoForm のみに依存）
fabric/    Fabric のエントリポイントと IPlatformHelper 実装
neoforge/  NeoForge のエントリポイントと IPlatformHelper 実装
```

`com.ookasamoti.iroha` 以下:

| パッケージ | 内容 |
|---|---|
| `Iroha` | 共通エントリポイント（ローダーのイベントからここを呼ぶ） |
| `registry` | 全レジストリ登録。`IrohaRegistration.register(registryKey)` を Fabric は初期化時に、NeoForge は `RegisterEvent` から呼ぶ |
| `network.IrohaPayloads` | 全パケットとハンドラの一覧。各ローダーはこれを登録するだけ |
| `platform` | ローダー依存の処理（設定ディレクトリ、パケット送信）。`ServiceLoader` で実装を差し替え |
| `blockbrush` | 旧 Kasuri（ほぼそのまま） |
| `blockpainter` | ブロックペインター（半径内をパターンで塗る） |
| `colorpalette` | 旧 Collarpallet + Palette Block |
| `mixin` | 全 Mixin（common の `iroha.mixins.json`） |

### ローダー差分を Mixin に寄せた箇所

Fabric API のイベントに依存していた処理のうち、両ローダーで同じ動きにできるものは共通 Mixin にした。

- ホットバーのホイール操作（旧 `ClientHotbarScrollEvents`）→ `MouseHandlerMixin`
- パレットの面ハイライト描画（旧 `LevelRenderEvents.BEFORE_GIZMOS`）→ `GameTestBlockHighlightRendererMixin`
- access widener で開けていた private メンバー → `SpriteContentsAccessor` / `DisplayAccessor` / `BlockDisplayAccessor`

`MenuType` のコンストラクタだけは非公開型を引数に取るため Mixin で扱えない。NeoForge 本体と Fabric API の両方が既に公開しているので、common のコンパイル用に `META-INF/accesstransformer.cfg` を置いている。

## カラーパレット

操作はすべて Palette Block（`iroha:palette_block`）で行う（旧 Collarpallet のコマンドは廃止）。
ストラクチャーブロックと同じく、クリエイティブかつゲームマスター権限のプレイヤーだけが扱え、クリエイティブの「オペレーター用」タブに入っている。
パレットはブロックの3つ上から生成される。

右クリックで設定画面:

| 項目 | 内容 | 旧コマンド |
|---|---|---|
| 彩度スケール（1〜64） / 明度スケール（1〜256） | パレットの大きさ | `resize` |
| グリッドに揃える（ON/OFF） | align | `align` |
| ブロックエンティティ（ON/OFF） | チェストなどを含めて生成 | `generate -e` |
| クリエイティブブロック（ON/OFF、既定 OFF） | サバイバルで入手できないブロック（壊せないブロック + `iroha:creative_only` タグ）を含めて生成 | — |
| 全面同一テクスチャのみ（ON/OFF、既定 OFF） | 6面すべて同じテクスチャのブロックだけで生成 | — |
| 生成 / 再生成 | テクスチャを解析して生成（既存は置き換え） | `generate` |
| ブロックを設置（Set Blocks） | ブロックディスプレイを実ブロックに置き換え | `setblock` |
| 削除 | パレットを削除 | `delete` |
| 完了 | 設定を保存し、既存パレットを新しいスケール/align で並べ直す | `resize` / `align` |

Palette Block を壊すと、そのブロックを原点とするパレットも削除される。

## ビルド

```
./gradlew build
```

成果物: `fabric/build/libs/iroha-fabric-26.3-*.jar`、`neoforge/build/libs/iroha-neoforge-26.3-*.jar`

Gradle の実行には JDK 17 以上が必要（ビルド自体は toolchain で Java 25 を使う）。
