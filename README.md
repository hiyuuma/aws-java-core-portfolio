# 受発注・在庫・請求 基幹システム

AWS 上で Java の基幹アプリケーションを開発した実績を示すポートフォリオです。卸売業の受注、在庫、出荷、請求、月次締めを題材にし、Phase 2 ではアプリケーションの土台と初期画面を実装しています。

## 技術構成

- Java 21
- Spring Boot 3（Spring MVC、Thymeleaf、Spring Security、Spring Data JPA）
- PostgreSQL 16
- Flyway
- H2（test プロファイル、PostgreSQL 互換モード）
- Docker Compose
- Maven

## 起動方法

### Docker Compose

アプリケーション jar を作成した後、次で起動します。

```sh
./mvnw package
docker compose up --build
```

PostgreSQL には `coredb`、ユーザー `coreuser` を作成します。アプリケーションの接続情報は `docker-compose.yml` の環境変数で指定し、`application.yml` の既定値と対応しています。

### 手元の H2 で確認

Docker を使わず、test プロファイルと H2 インメモリ DB で確認できます。テストクラスパスを使う起動は次の形です。

```sh
./mvnw spring-boot:test-run -Dspring-boot.run.profiles=test
```

テスト実行は次のとおりです。

```sh
./mvnw test
```

ログイン画面で `admin / password` を入力します。パスワードは BCrypt ハッシュとして `application.yml` の `app.security.admin-password-hash` に保持し、平文は保存しません。

## 画面一覧

| パス | 画面 | Phase 2 の状態 |
|---|---|---|
| `/login` | ログイン | 実装済み |
| `/` | ダッシュボード | KPI、在庫アラート、最近の受注を DB から表示 |
| `/orders` | 受注一覧 | 検索、ページング、初期データ表示 |
| `/orders/new` | 受注登録 | 顧客と明細の入力、入力検証、DRAFT 保存 |
| `/stocks` | 在庫一覧 | Phase 3 以降 |
| `/shipments` | 出荷管理 | Phase 3 以降 |
| `/invoices` | 請求管理 | Phase 3 以降 |
| `/closing` | 月次締め | Phase 3 以降 |
| `/customers` | 顧客マスタ | Phase 3 以降 |
| `/products` | 商品マスタ | Phase 3 以降 |
| `/audit-logs` | 監査ログ | Phase 3 以降 |

## 受注状態

| コード | 意味 |
|---|---|
| DRAFT | 下書き |
| ORDERED | 受注済み |
| ALLOCATING | 引当待ち |
| ALLOCATED | 引当済み（出荷予定） |
| SHIPPED | 出荷済み |
| INVOICED | 請求済み |
| CLOSED | 締め済み |
| CANCELLED | キャンセル |

## フェーズ計画

| フェーズ | 内容 | 担当 |
|---|---|---|
| Phase 1 | 設計 | Muse |
| Phase 2 | 土台（雛形、共通レイアウト、3画面、初期マイグレーション、ローカルログイン、Docker Compose） | Devin |
| Phase 3 | 基幹ロジック（引当と排他制御、状態遷移、締めバッチ、冪等性、監査ログ） | Codex |
| Phase 4 | AWS CDK とデプロイ実証 | Codex と Muse |

詳細な設計判断は `DESIGN.md` を参照してください。
