# infra（AWS CDK）

受発注・在庫・請求 基幹システムの AWS 構成を定義する CDK プロジェクトです。設計の正は `../DESIGN.md` 第5章、費用の試算は `../docs/AWS_COST_ESTIMATE.md`、実デプロイの手順は `../docs/AWS_DEPLOY_RUNBOOK.md` を参照してください。

## 言語の判断

DESIGN.md 第5章の指定どおり **AWS CDK（Java）** で実装しています。アプリケーション本体と同じ Java でインフラも記述し、「アプリとインフラを同一言語で管理する」ことをポートフォリオの訴求点の一つとするためです（TypeScript が CDK の事実上の標準ですが、本プロジェクトでは設計指定を優先しました）。

## 構成の概要

単一スタック `AwsJavaCorePortfolioStack` に次を含みます。

| 区分 | リソース | 補足 |
|---|---|---|
| ネットワーク | VPC（AZ×2、Public / App / Db の3層）、VPCエンドポイント（ECR api・dkr、Secrets Manager、CloudWatch Logs の Interface 型、S3 の Gateway 型） | NAT Gateway は置かない。固定費の大きい NAT の代わりにエンドポイントで到達性を確保する判断（費用差は見積もり参照） |
| DB | Aurora PostgreSQL Serverless v2（16.4、min 0.5 ACU / max 2 ACU、バックアップ保持1日） | 認証情報は Secrets Manager に自動生成 |
| 実行基盤 | ECR、ECS Fargate（0.5 vCPU / 1 GB、タスク1個）、CloudWatch Logs（保持1週間） | DB 接続情報は環境変数＋Secrets Manager シークレットでアプリへ渡す（`DB_URL` / `DB_USERNAME` / `DB_PASSWORD` / `SERVER_PORT`、`application.yml` の変数名と一致） |
| 入口 | ALB（HTTP 80、ヘルスチェックは permitAll で 200 を返す実在パス `/login`） | Actuator 未導入のため `/login` を採用 |
| ファイル・非同期 | S3（請求書 PDF 用）、SQS（PDF 生成依頼用、DLQ 付き） | バケット名とキュー URL は環境変数でアプリへ渡す。アプリ側の AWS 連携コードは後フェーズ |
| 認証 | Cognito ユーザープール＋グループ（admin / staff / viewer） | アプリ側の OIDC 連携コードは今回の範囲外。プールとグループの用意までを本スタックで行う判断（手順書に明記） |

タグは `Project=aws-java-core-portfolio`、`Environment=dev`、`ManagedBy=aws-cdk` をスタック全体に付けています。

検証用スタックのため、主要リソースの removalPolicy は DESTROY にしています（S3 は autoDeleteObjects 有効）。**本番運用に転用する場合は Aurora と S3 を RETAIN / SNAPSHOT に変更してください。**

## synth 検証（ローカルのみ）

アカウント ID 等の実値はコードや cdk.json に書いていません。CDK CLI が認証情報から設定する `CDK_DEFAULT_ACCOUNT` / `CDK_DEFAULT_REGION` を参照します。synth だけならダミー値でも実行できます。

```bash
cd infra
npm install -g aws-cdk   # CDK CLI（未導入の場合）
CDK_DEFAULT_ACCOUNT=123456789012 CDK_DEFAULT_REGION=ap-northeast-1 cdk synth
```

この VM では JVM からの直接通信が遮断されるため、Maven 依存は事前取得方式（AGENTS.md 参照）を使い、`cdk.json` の app コマンドは `mvn -o`（オフライン）で起動するよう設定しています。通常の開発機では `mvn -o` の `-o` を外しても動作します。

この VM で synth する際の追加の注意（2026-12-01 実測）:

- jsii のパッケージキャッシュがホーム配下の権限で拒否されるため `JSII_RUNTIME_PACKAGE_CACHE=disabled` を付ける
- jsii カーネルが /tmp（512 MB の tmpfs）に展開されると失敗するため、`TMPDIR` をホーム配下のディレクトリに向ける
- CDK CLI の子プロセスから Maven を呼ぶため、JDK と Maven の `PATH` を通しておく

検証実績（2026-12-01）: ダミー env（アカウント `123456789012` / `ap-northeast-1`）で `cdk synth` が成功し、66 リソースを含むテンプレートが生成されることを確認済みです。実アカウントへの deploy / bootstrap は行っていません。

実デプロイ（bootstrap を含む）は、このディレクトリの手順では行いません。`../docs/AWS_DEPLOY_RUNBOOK.md` に従い、ユーザーの承認後に実施してください。
