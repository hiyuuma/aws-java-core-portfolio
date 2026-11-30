package com.example.infra;

import java.util.List;
import java.util.Map;

import software.amazon.awscdk.CfnOutput;
import software.amazon.awscdk.CfnOutputProps;
import software.amazon.awscdk.Duration;
import software.amazon.awscdk.RemovalPolicy;
import software.amazon.awscdk.Stack;
import software.amazon.awscdk.StackProps;
import software.amazon.awscdk.Tags;
import software.amazon.awscdk.services.cognito.PasswordPolicy;
import software.amazon.awscdk.services.cognito.SignInAliases;
import software.amazon.awscdk.services.cognito.UserPool;
import software.amazon.awscdk.services.cognito.UserPoolGroup;
import software.amazon.awscdk.services.cognito.UserPoolGroupProps;
import software.amazon.awscdk.services.cognito.UserPoolProps;
import software.amazon.awscdk.services.ec2.GatewayVpcEndpointAwsService;
import software.amazon.awscdk.services.ec2.GatewayVpcEndpointOptions;
import software.amazon.awscdk.services.ec2.InterfaceVpcEndpointAwsService;
import software.amazon.awscdk.services.ec2.InterfaceVpcEndpointOptions;
import software.amazon.awscdk.services.ec2.SubnetConfiguration;
import software.amazon.awscdk.services.ec2.SubnetSelection;
import software.amazon.awscdk.services.ec2.SubnetType;
import software.amazon.awscdk.services.ec2.Vpc;
import software.amazon.awscdk.services.ec2.VpcProps;
import software.amazon.awscdk.services.ecr.Repository;
import software.amazon.awscdk.services.ecr.RepositoryProps;
import software.amazon.awscdk.services.ecs.AwsLogDriverProps;
import software.amazon.awscdk.services.ecs.Cluster;
import software.amazon.awscdk.services.ecs.ClusterProps;
import software.amazon.awscdk.services.ecs.ContainerDefinitionOptions;
import software.amazon.awscdk.services.ecs.ContainerImage;
import software.amazon.awscdk.services.ecs.FargateService;
import software.amazon.awscdk.services.ecs.FargateServiceProps;
import software.amazon.awscdk.services.ecs.FargateTaskDefinition;
import software.amazon.awscdk.services.ecs.FargateTaskDefinitionProps;
import software.amazon.awscdk.services.ecs.LogDriver;
import software.amazon.awscdk.services.ecs.PortMapping;
import software.amazon.awscdk.services.ecs.Secret;
import software.amazon.awscdk.services.elasticloadbalancingv2.AddApplicationTargetsProps;
import software.amazon.awscdk.services.elasticloadbalancingv2.ApplicationListenerProps;
import software.amazon.awscdk.services.elasticloadbalancingv2.ApplicationLoadBalancer;
import software.amazon.awscdk.services.elasticloadbalancingv2.ApplicationLoadBalancerProps;
import software.amazon.awscdk.services.elasticloadbalancingv2.ApplicationProtocol;
import software.amazon.awscdk.services.elasticloadbalancingv2.HealthCheck;
import software.amazon.awscdk.services.logs.LogGroup;
import software.amazon.awscdk.services.logs.LogGroupProps;
import software.amazon.awscdk.services.logs.RetentionDays;
import software.amazon.awscdk.services.rds.AuroraPostgresClusterEngineProps;
import software.amazon.awscdk.services.rds.AuroraPostgresEngineVersion;
import software.amazon.awscdk.services.rds.BackupProps;
import software.amazon.awscdk.services.rds.ClusterInstance;
import software.amazon.awscdk.services.rds.DatabaseCluster;
import software.amazon.awscdk.services.rds.DatabaseClusterEngine;
import software.amazon.awscdk.services.rds.DatabaseClusterProps;
import software.amazon.awscdk.services.s3.BlockPublicAccess;
import software.amazon.awscdk.services.s3.Bucket;
import software.amazon.awscdk.services.s3.BucketEncryption;
import software.amazon.awscdk.services.s3.BucketProps;
import software.amazon.awscdk.services.sqs.DeadLetterQueue;
import software.amazon.awscdk.services.sqs.Queue;
import software.amazon.awscdk.services.sqs.QueueProps;
import software.constructs.Construct;

/**
 * 受発注・在庫・請求 基幹システムの AWS 構成（DESIGN.md 第5章に対応）。
 *
 * 本スタックは Phase 4「準備」として synth 検証までを行うためのもので、
 * 実デプロイはユーザーの承認後に docs/AWS_DEPLOY_RUNBOOK.md の手順で行う。
 *
 * 費用を最小化するための判断:
 * - NAT Gateway は置かない（月額の固定費が大きいため）。Fargate タスクと
 *   Aurora は Isolated サブネットに置き、ECR / Secrets Manager /
 *   CloudWatch Logs へは VPC エンドポイント経由で到達する。
 *   インターネットへの汎用出口が必要になった場合は NAT Gateway 1台の
 *   追加を検討する（費用差は docs/AWS_COST_ESTIMATE.md 参照）。
 * - 検証用スタックのため、削除しやすいよう主要リソースの
 *   removalPolicy は DESTROY にしている。本番運用では Aurora と S3 を
 *   RETAIN / SNAPSHOT に変えること（手順書に明記）。
 */
public class InfraStack extends Stack {

    public InfraStack(final Construct scope, final String id, final StackProps props) {
        super(scope, id, props);

        Tags.of(this).add("Project", "aws-java-core-portfolio");
        Tags.of(this).add("Environment", "dev");
        Tags.of(this).add("ManagedBy", "aws-cdk");

        // ---- ネットワーク -------------------------------------------------
        Vpc vpc = new Vpc(this, "Vpc", VpcProps.builder()
                .maxAzs(2)
                .natGateways(0)
                .subnetConfiguration(List.of(
                        SubnetConfiguration.builder()
                                .name("Public").subnetType(SubnetType.PUBLIC).cidrMask(24).build(),
                        SubnetConfiguration.builder()
                                .name("App").subnetType(SubnetType.PRIVATE_ISOLATED).cidrMask(24).build(),
                        SubnetConfiguration.builder()
                                .name("Db").subnetType(SubnetType.PRIVATE_ISOLATED).cidrMask(24).build()))
                .build());

        // NAT を置かない代わりに、Isolated サブネットから AWS サービスへ
        // 到達するための VPC エンドポイントを用意する。
        vpc.addInterfaceEndpoint("EcrApiEndpoint", InterfaceVpcEndpointOptions.builder()
                .service(InterfaceVpcEndpointAwsService.ECR).build());
        vpc.addInterfaceEndpoint("EcrDkrEndpoint", InterfaceVpcEndpointOptions.builder()
                .service(InterfaceVpcEndpointAwsService.ECR_DOCKER).build());
        vpc.addInterfaceEndpoint("SecretsManagerEndpoint", InterfaceVpcEndpointOptions.builder()
                .service(InterfaceVpcEndpointAwsService.SECRETS_MANAGER).build());
        vpc.addInterfaceEndpoint("CloudWatchLogsEndpoint", InterfaceVpcEndpointOptions.builder()
                .service(InterfaceVpcEndpointAwsService.CLOUDWATCH_LOGS).build());
        // S3 ゲートウェイエンドポイントは無料。ECR のイメージレイヤ取得にも使う。
        vpc.addGatewayEndpoint("S3Endpoint", GatewayVpcEndpointOptions.builder()
                .service(GatewayVpcEndpointAwsService.S3).build());

        // ---- DB: Aurora PostgreSQL Serverless v2 --------------------------
        // 認証情報は CDK が Secrets Manager シークレットを自動生成して保持する。
        DatabaseCluster cluster = new DatabaseCluster(this, "AuroraCluster",
                DatabaseClusterProps.builder()
                        .engine(DatabaseClusterEngine.auroraPostgres(
                                AuroraPostgresClusterEngineProps.builder()
                                        .version(AuroraPostgresEngineVersion.VER_16_4).build()))
                        .writer(ClusterInstance.serverlessV2("Writer"))
                        .serverlessV2MinCapacity(0.5)
                        .serverlessV2MaxCapacity(2.0)
                        .defaultDatabaseName("coredb")
                        .vpc(vpc)
                        .vpcSubnets(SubnetSelection.builder().subnetGroupName("Db").build())
                        .storageEncrypted(true)
                        .backup(BackupProps.builder().retention(Duration.days(1)).build())
                        .deletionProtection(false)
                        .removalPolicy(RemovalPolicy.DESTROY)
                        .build());

        // ---- コンテナイメージ置き場 ---------------------------------------
        Repository repository = new Repository(this, "AppRepository", RepositoryProps.builder()
                .repositoryName("aws-java-core-portfolio")
                .imageScanOnPush(true)
                .removalPolicy(RemovalPolicy.DESTROY)
                .emptyOnDelete(true)
                .build());

        // ---- 実行基盤: ECS Fargate ----------------------------------------
        Cluster ecsCluster = new Cluster(this, "EcsCluster", ClusterProps.builder()
                .vpc(vpc)
                .build());

        LogGroup logGroup = new LogGroup(this, "AppLogGroup", LogGroupProps.builder()
                .retention(RetentionDays.ONE_WEEK)
                .removalPolicy(RemovalPolicy.DESTROY)
                .build());

        FargateTaskDefinition taskDefinition = new FargateTaskDefinition(this, "AppTaskDef",
                FargateTaskDefinitionProps.builder()
                        .cpu(512)
                        .memoryLimitMiB(1024)
                        .build());

        String jdbcUrl = "jdbc:postgresql://" + cluster.getClusterEndpoint().getHostname()
                + ":" + cluster.getClusterEndpoint().getPort() + "/coredb";

        Bucket invoiceBucket = new Bucket(this, "InvoiceBucket", BucketProps.builder()
                .encryption(BucketEncryption.S3_MANAGED)
                .blockPublicAccess(BlockPublicAccess.BLOCK_ALL)
                .enforceSsl(true)
                .removalPolicy(RemovalPolicy.DESTROY)
                .autoDeleteObjects(true)
                .build());

        Queue pdfDlq = new Queue(this, "PdfDlq", QueueProps.builder()
                .retentionPeriod(Duration.days(14))
                .removalPolicy(RemovalPolicy.DESTROY)
                .build());
        Queue pdfQueue = new Queue(this, "PdfQueue", QueueProps.builder()
                .retentionPeriod(Duration.days(4))
                .deadLetterQueue(DeadLetterQueue.builder()
                        .queue(pdfDlq).maxReceiveCount(3).build())
                .removalPolicy(RemovalPolicy.DESTROY)
                .build());

        taskDefinition.addContainer("AppContainer", ContainerDefinitionOptions.builder()
                .image(ContainerImage.fromEcrRepository(repository, "latest"))
                .portMappings(List.of(PortMapping.builder().containerPort(8080).build()))
                .logging(LogDriver.awsLogs(AwsLogDriverProps.builder()
                        .logGroup(logGroup).streamPrefix("app").build()))
                // アプリの application.yml が期待する環境変数名に合わせる
                // （DB_URL / DB_USERNAME / DB_PASSWORD / SERVER_PORT）。
                .environment(Map.of(
                        "DB_URL", jdbcUrl,
                        "SERVER_PORT", "8080",
                        // PDF 生成の非同期連携先（アプリ側の AWS 連携コードは
                        // 後フェーズ。受け口として先に配線しておく）
                        "INVOICE_BUCKET_NAME", invoiceBucket.getBucketName(),
                        "PDF_QUEUE_URL", pdfQueue.getQueueUrl()))
                .secrets(Map.of(
                        "DB_USERNAME", Secret.fromSecretsManager(cluster.getSecret(), "username"),
                        "DB_PASSWORD", Secret.fromSecretsManager(cluster.getSecret(), "password")))
                .build());

        // アプリ側のロールに、請求書 PDF 用の最小権限を付与する
        invoiceBucket.grantReadWrite(taskDefinition.getTaskRole());
        pdfQueue.grantSendMessages(taskDefinition.getTaskRole());

        FargateService service = new FargateService(this, "AppService",
                FargateServiceProps.builder()
                        .cluster(ecsCluster)
                        .taskDefinition(taskDefinition)
                        .desiredCount(1)
                        .assignPublicIp(false)
                        .vpcSubnets(SubnetSelection.builder().subnetGroupName("App").build())
                        .minHealthyPercent(100)
                        .maxHealthyPercent(200)
                        .build());

        // ---- 入口: ALB ------------------------------------------------------
        ApplicationLoadBalancer alb = new ApplicationLoadBalancer(this, "Alb",
                ApplicationLoadBalancerProps.builder()
                        .vpc(vpc)
                        .internetFacing(true)
                        .vpcSubnets(SubnetSelection.builder()
                                .subnetType(SubnetType.PUBLIC).build())
                        .build());

        alb.addListener("HttpListener", ApplicationListenerProps.builder()
                        .loadBalancer(alb)
                        .port(80)
                        .protocol(ApplicationProtocol.HTTP)
                        .build())
                .addTargets("AppTarget", AddApplicationTargetsProps.builder()
                        .port(8080)
                        .protocol(ApplicationProtocol.HTTP)
                        .targets(List.of(service))
                        .deregistrationDelay(Duration.seconds(30))
                        .healthCheck(HealthCheck.builder()
                                // Actuator は未導入のため、permitAll で 200 を返す
                                // 実在パス /login をヘルスチェックに使う
                                .path("/login")
                                .healthyHttpCodes("200")
                                .interval(Duration.seconds(30))
                                .healthyThresholdCount(2)
                                .unhealthyThresholdCount(3)
                                .build())
                        .build());

        // ---- 認証: Cognito ---------------------------------------------------
        // DESIGN.md 3.4 の役割（管理者/担当者/閲覧）をグループに対応させる。
        // アプリ側の OIDC 連携コードは今回の範囲外のため、プールとグループの
        // 用意までを本スタックで行い、連携は後フェーズとする（手順書に明記）。
        UserPool userPool = new UserPool(this, "UserPool", UserPoolProps.builder()
                .selfSignUpEnabled(false)
                .signInAliases(SignInAliases.builder().username(true).build())
                .passwordPolicy(PasswordPolicy.builder()
                        .minLength(12).requireLowercase(true).requireUppercase(true)
                        .requireDigits(true).requireSymbols(true).build())
                .removalPolicy(RemovalPolicy.DESTROY)
                .build());
        new UserPoolGroup(this, "AdminGroup", UserPoolGroupProps.builder()
                .userPool(userPool).groupName("admin").build());
        new UserPoolGroup(this, "StaffGroup", UserPoolGroupProps.builder()
                .userPool(userPool).groupName("staff").build());
        new UserPoolGroup(this, "ViewerGroup", UserPoolGroupProps.builder()
                .userPool(userPool).groupName("viewer").build());

        // ---- 出力 ------------------------------------------------------------
        new CfnOutput(this, "AlbDnsName", CfnOutputProps.builder()
                .value(alb.getLoadBalancerDnsName()).build());
        new CfnOutput(this, "EcrRepositoryUri", CfnOutputProps.builder()
                .value(repository.getRepositoryUri()).build());
        new CfnOutput(this, "AuroraEndpoint", CfnOutputProps.builder()
                .value(cluster.getClusterEndpoint().getHostname()).build());
        new CfnOutput(this, "UserPoolId", CfnOutputProps.builder()
                .value(userPool.getUserPoolId()).build());
        new CfnOutput(this, "InvoiceBucketName", CfnOutputProps.builder()
                .value(invoiceBucket.getBucketName()).build());
        new CfnOutput(this, "PdfQueueUrl", CfnOutputProps.builder()
                .value(pdfQueue.getQueueUrl()).build());
    }
}
