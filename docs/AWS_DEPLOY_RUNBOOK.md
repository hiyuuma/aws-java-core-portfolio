# AWS デプロイ手順書（Phase 4）

> **本手順書は、ユーザーが実デプロイを承認した後に実行するものです。** Phase 4「準備」の範囲では `cdk synth`（ローカルでのテンプレート生成）までしか行いません。承認なく bootstrap や deploy を実行しないでください。費用の前提は `AWS_COST_ESTIMATE.md`（シナリオA：検証デプロイ約 $2.6 / 8時間想定）を参照してください。

## 1. 前提

| 項目 | 内容 |
|---|---|
| AWS アカウント | 既存の muse-vm 用アカウントを使う想定。予算 $40/月のガードレール（agent-spend-guard、100% 到達で全拒否ポリシーが自動装着）が有効であることを事前に確認する |
| リージョン | ap-northeast-1（東京） |
| 認証情報 | 作業端末で AWS CLI の認証が通っていること（`aws sts get-caller-identity` が成功する状態）。認証情報そのものをチャットやファイルに書き写さない |
| 必要なツール | AWS CLI v2、CDK CLI（`aws-cdk`）、JDK 21、Maven、Node.js（CDK の実行に必要） |
| Docker（重要） | アプリの Docker イメージのビルドと ECR への push に Docker が必要です。**Muse の VM では Docker が使えない**ため、この工程だけは次のいずれかで行います |

### イメージビルド / ECR push を行う場所の選択肢

| 選択肢 | 内容 | 備考 |
|---|---|---|
| **A. ユーザーの Windows / Mac（推奨）** | 手元の Docker Desktop で `docker build` し、ECR へ push する | 実績のある環境で確実。手順は第3章に記載 |
| B. AWS CodeBuild | ビルドプロジェクトを AWS 上に作り、イメージをビルドする | Docker 不要だが、追加の AWS リソースと費用が発生する。本準備の範囲では未構築 |
| C. ECS タスク内ビルド等 | 特殊な構成が必要 | 非推奨。検討対象外 |

推奨は A です。Muse の VM から行えるのは、CDK の synth 検証、デプロイ後の HTTP 確認、teardown の実行補助までです（Docker が要る工程は除く）。

## 2. デプロイ前の確認

1. `docs/AWS_COST_ESTIMATE.md` のシナリオA の金額と、当月の AWS 利用実績（予算 $40 に対する残り）を Cost Explorer / Budgets で確認する
2. リポジトリが最新であること（`git pull`）、アプリのテストが全件合格すること（`mvn -o test`、この VM では事前取得方式＋オフライン）
3. jar をビルドする（`mvn package -DskipTests`。Dockerfile は `target/` の jar をコピーする構成）

## 3. デプロイ手順

以下はイメージビルドを行う端末（選択肢A の端末）での操作を主に想定します。

```bash
# 0. 認証とリージョンの確認
aws sts get-caller-identity
export AWS_DEFAULT_REGION=ap-northeast-1

# 1. CDK の初期化（アカウント/リージョンごとに初回のみ）
cd infra
npx cdk bootstrap aws://<アカウントID>/ap-northeast-1

# 2. テンプレートの最終確認（差分を目視する）
npx cdk synth
npx cdk diff

# 3. 先に ECR リポジトリだけが必要になる点に注意
#    本スタックは ECR と ECS を同一スタックで定義しているため、
#    初回は「イメージが無い状態で ECS サービスが起動を試みて失敗する」
#    のを避けるため、次の順序を取る:
#    a) npx cdk deploy でスタックを作成する（ECS タスクはイメージ取得に
#       失敗して再試行を繰り返すが、スタック自体は作成される）
#    b) 続けてイメージビルドと push を行い、タスクが正常起動するのを待つ
#    ※ 気になる場合は、事前に手動で ECR リポジトリを作成して push し、
#      その後に deploy する順序でもよい（その場合 CDK 側のリポジトリ定義と
#      名前が重複しないよう調整すること）

# 4. イメージビルドと ECR push（リポジトリのルートで実行）
cd ..
aws ecr get-login-password | docker login --username AWS --password-stdin <アカウントID>.dkr.ecr.ap-northeast-1.amazonaws.com
docker build -t aws-java-core-portfolio:latest .
docker tag aws-java-core-portfolio:latest <アカウントID>.dkr.ecr.ap-northeast-1.amazonaws.com/aws-java-core-portfolio:latest
docker push <アカウントID>.dkr.ecr.ap-northeast-1.amazonaws.com/aws-java-core-portfolio:latest

# 5. サービスの安定化を待つ
aws ecs describe-services --cluster <クラスター名> --services <サービス名> \
  --query 'services[0].deployments' 
# ALB の DNS 名は cdk deploy の出力（AlbDnsName）を使う
curl -i http://<AlbDnsName>/login   # 200 が返ること
```

デプロイ中は CloudWatch Logs（`/aws/ecs` 配下のアプリログ）と ECS サービスのイベントを見て、タスクが落ちる場合は理由（イメージ取得、環境変数、DB 接続、Flyway 適用エラー）を確認します。

## 4. デプロイ後の動作確認

Phase 3 でローカル確認したフローを、AWS 上でも同じ観点で再実施します。ALB の DNS 名にブラウザ（または curl）でアクセスし、次を確認します。

1. ログイン画面が表示され、`admin` / `staff` / `viewer`（ローカルと同じ初期パスワード）でログインできる
   - 注意：本番相当の検証では初期パスワードの扱いをユーザーと事前に取り決めること
2. 受注を作成し、確定 → 在庫引当 → 出荷 → 請求 → 月次締めまで一連の遷移が通る
3. 在庫不足の受注が「引当待ち」になる
4. 締め済み月の受注が変更できない（業務エラーになる）
5. viewer ロールでは遷移操作が 403 になる
6. 監査ログ画面に対象操作が記録されている
7. **PostgreSQL 実機での Flyway 適用確認**：Aurora に対してマイグレーション V1〜V3 が適用済みであることを確認する。確認方法は、検証用に一時的な踏み台（同一 VPC 内の ECS Exec や一時タスク）から `flyway_schema_history` を参照する等、接続経路を事前に決めてから行う（Aurora は Isolated サブネットにあり、インターネットから直接接続できないのが正常な状態）
8. CloudWatch Logs にアプリログが出力されている

問題があれば、teardown を先に済ませてから原因をローカルで再現・修正します（課金を止めることを優先）。

## 5. Teardown 手順と残存ゼロ確認

```bash
cd infra
npx cdk destroy   # 対象スタックを確認してから承認する
```

削除後に次を確認し、**残存ゼロ**を記録します。

- CloudFormation：スタックが一覧から消えている
- ECS：クラスター、サービス、タスク定義の残存がない
- RDS：Aurora クラスターとインスタンスが削除されている（スナップショットを残す設定にした場合はその旨を記録）
- S3：請求書バケットが削除されている（autoDeleteObjects 有効。失敗した場合は中身を手動で空にしてから再削除）
- SQS：キューと DLQ が削除されている
- ECR：リポジトリが削除されている（emptyOnDelete 有効）
- Cognito：ユーザープールが削除されている
- Secrets Manager：Aurora 認証情報のシークレット。**削除予約（復旧ウィンドウ付き）になっていないか確認し、即時削除されているか、復旧ウィンドウ明けに消える予定かを記録する**
- VPC エンドポイント、ALB、ログループが残っていない
- Cost Explorer で、翌日以降に対象サービスの新規課金が発生していないことを確認する（最終確認は翌日）

## 6. 費用が想定を超えた場合の即時停止手順

想定（シナリオA 約 $2.6、24時間でも約 $6〜7）を大きく超える課金が見えたら、原因調査より先に次を行います。

1. `npx cdk destroy` でスタックごと削除する（第5章）
2. destroy が失敗する場合は、課金の大きい順に手動で止める：ECS サービスの希望タスク数を 0 にする → Aurora クラスターを削除する → ALB を削除する → VPC エンドポイントを削除する
3. AWS Budgets の実績値と、100% 到達で全拒否ポリシーが自動装着されるガードレールの状態を確認する（装着された場合は正常動作であり、解除はユーザーの判断で行う）
4. 何にいくら課金されたかを Cost Explorer で特定し、ユーザーへ報告する

## 7. 判断事項の記録

- **Cognito は本スタックに含めました**（プールと admin / staff / viewer グループ）。アプリ側の OIDC 連携コードは今回の範囲外で、現時点ではローカルと同じフォームログインがアプリ側の実装です。Cognito 連携は後フェーズで、連携時にアプリの SecurityConfig へ OIDC 設定を追加します
- NAT Gateway は置かず、VPC エンドポイントで代替しました（理由と費用差は `infra/README.md` と見積もり参照）
- ヘルスチェックは Actuator 未導入のため `/login` を使っています。Actuator を導入する場合は `/actuator/health` への切り替えを推奨します
- removalPolicy は検証用に DESTROY です。本番転用時は Aurora / S3 を RETAIN / SNAPSHOT に変更してください
- EventBridge による月次締めの自動起動（DESIGN.md 3.5）は、アプリ側にバッチ起動の受け口（専用エンドポイント等）が無いため本スタックには含めていません。受け口の実装後に追加します
