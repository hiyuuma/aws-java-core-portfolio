# AWS 費用見積もり（Phase 4 準備）

本書は **見積もり** です。実測値ではありません。単価は AWS 公式の Price List（料金オファーファイル）を 2026-12-01 に取得して確認した ap-northeast-1（東京）の現行単価です。各オファーファイルの公開日時は 2026-11-19〜2026-11-30 で、本書の確認日は 2026-12-01 です。出典は AWS Price List Service API の公開オファーファイル（`https://pricing.us-east-1.amazonaws.com/offers/v1.0/aws/<サービス>/current/ap-northeast-1/index.json`）です。確認できなかった単価は「未確認」と明記しています。

対象構成は `infra/` の CDK スタック（Fargate 0.5 vCPU / 1 GB × 1タスク、Aurora Serverless v2 min 0.5 ACU、ALB、Interface 型 VPC エンドポイント 4種 × 2 AZ、NAT なし）です。

## 確認した単価（ap-northeast-1、USD）

| 項目 | 単価 | 出典サービス |
|---|---|---|
| Fargate vCPU | $0.05056 / vCPU時間 | AmazonECS |
| Fargate メモリ | $0.00553 / GB時間 | AmazonECS |
| Fargate 一時ストレージ | $0.000133 / GB時間（20 GB まで無料。本構成は既定 20 GB のため実質 $0） | AmazonECS |
| Aurora Serverless v2 | $0.15 / ACU時間 | AmazonRDS |
| Aurora ストレージ | $0.12 / GB月 | AmazonRDS |
| Aurora I/O | $0.24 / 100万 I/O | AmazonRDS |
| Aurora バックアップ（無料枠超過分） | $0.023 / GB月 | AmazonRDS |
| ALB 時間 | $0.0243 / 時間 | AWSELB |
| ALB LCU | $0.008 / LCU時間 | AWSELB |
| パブリック IPv4（使用中） | $0.005 / 個・時間（ALB の 2 AZ 分 = 2個で試算） | AmazonVPC |
| VPC エンドポイント（Interface 型） | $0.014 / エンドポイント・時間（AZ ごと）、データ処理 $0.01 / GB | AmazonVPC |
| VPC エンドポイント（Gateway 型、S3） | 無料 | AmazonVPC |
| NAT Gateway | 未確認（本構成では使わない。代替として置く場合の単価は別途確認が必要） | ― |
| CloudWatch Logs 取り込み | $0.76 / GB（Standard、最初の 10 TB） | AmazonCloudWatch |
| CloudWatch Logs 保存 | $0.033 / GB月 | AmazonCloudWatch |
| S3 標準ストレージ | $0.025 / GB月（最初の 50 TB） | AmazonS3 |
| SQS 標準キュー | $0.40 / 100万リクエスト（毎月 最初の 100万リクエストは無料） | AWSQueueService |
| Secrets Manager | $0.40 / シークレット月、API $0.05 / 1万回 | AWSSecretsManager |
| ECR ストレージ | $0.10 / GB月 | AmazonECR |
| Cognito | 無料枠の SKU を確認。検証ユーザー数名は無料枠内と想定し $0 で試算（プラン別の MAU 単価詳細は未確認） | AmazonCognito |
| データ転送（インターネット向け） | 超過分の単価は未確認。両シナリオとも月 100 GB の無料枠内に収まる前提で $0 とする | ― |

## シナリオA：検証デプロイ（同日 teardown）

前提：デプロイから動作確認まで **8時間** 稼働させ、同日中に teardown する。タスク 1個、Aurora は最小 0.5 ACU で推移、DB ストレージ 1 GB、I/O 10万回、ログ取り込み 0.05 GB、ALB は 1 LCU 相当の軽負荷、VPC エンドポイントのデータ処理 0.5 GB（イメージ取得など）。

| 項目 | 計算 | 金額 (USD) |
|---|---|---|
| Fargate | (0.5 × 0.05056 + 1 × 0.00553) × 8時間 | 0.25 |
| Aurora Serverless v2 | 0.5 ACU × 0.15 × 8時間 | 0.60 |
| Aurora ストレージ・I/O | 0.12 × 1 GB × (8/730) ＋ 0.24 × 0.1 | 0.03 |
| ALB | 0.0243 × 8 ＋ 0.008 × 1 LCU × 8 | 0.26 |
| パブリック IPv4 | 0.005 × 2個 × 8時間 | 0.08 |
| VPC エンドポイント | 0.014 × 4種 × 2 AZ × 8時間 ＋ 0.01 × 0.5 GB | 0.90 |
| Secrets Manager | シークレット 1件分を保守的に 1ヶ月分計上 | 0.40 |
| CloudWatch Logs | 0.76 × 0.05 GB（保存分は微小） | 0.04 |
| S3 / SQS / ECR / Cognito | 無料枠または微量 | 0.00 |
| **合計** | | **約 $2.6** |

24時間置いた場合でも約 $6〜7 です。AWS 予算 $40/月（agent-spend-guard。100% 到達で muse-vm に全拒否ポリシーが自動装着されるガードレール）に対して、シナリオA は **予算内に十分収まります**。ただし予算はアカウント全体の月次上限であり、当月の他の AWS 利用分と合算される点に注意してください。

## シナリオB：常時稼働 1ヶ月（730時間）

前提：シナリオA と同じ構成を 1ヶ月置き続ける。ログ取り込み 1.5 GB/月、Aurora I/O 100万回/月、その他はシナリオA と同じ前提。

| 項目 | 計算 | 金額 (USD) |
|---|---|---|
| Fargate | (0.5 × 0.05056 + 1 × 0.00553) × 730 | 22.49 |
| Aurora Serverless v2 | 0.5 ACU × 0.15 × 730 | 54.75 |
| Aurora ストレージ・I/O | 0.12 × 1 GB ＋ 0.24 × 1 | 0.36 |
| ALB | 0.0243 × 730 ＋ 0.008 × 1 LCU × 730 | 23.58 |
| パブリック IPv4 | 0.005 × 2個 × 730 | 7.30 |
| VPC エンドポイント | 0.014 × 4種 × 2 AZ × 730 ＋ 0.01 × 1 GB | 81.77 |
| Secrets Manager | 0.40 × 1件 | 0.40 |
| CloudWatch Logs | 0.76 × 1.5 GB ＋ 保存分 | 1.17 |
| S3 / SQS / ECR / Cognito | ECR 0.3 GB × 0.10 ほか微量 | 0.03 |
| **合計** | | **約 $191.9 / 月** |

常時稼働は **月 $40 の予算を大きく超えます**。最大の要因は VPC エンドポイント（約 $82/月）で、NAT を置かない代わりに Interface 型エンドポイントを 4種 × 2 AZ で常設しているためです。常時稼働に転用する場合は、エンドポイントの削減（例：Logs と Secrets Manager のみ残す）、NAT Gateway 1台への置換（単価は未確認）、または夜間停止などの再設計が必要です。本プロジェクトの想定はあくまでシナリオA（検証して同日 teardown）です。

## 注意

- 本書は単価と前提数量からの試算であり、実測ではありません。実際の請求は利用状況、無料枠の残量、為替、税金で変わります。
- 無料枠はアカウントの利用状況に依存します。本書で $0 とした項目も、無料枠を使い切っている場合は課金されます。
- 見積もりに含めていないもの：Route 53、ACM（無料）、データ転送の無料枠超過分、Aurora のバックアップ無料枠超過分（保持 1日・少量のためシナリオ内では微小と判断）。
