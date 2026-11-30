package com.example.infra;

import software.amazon.awscdk.App;
import software.amazon.awscdk.Environment;
import software.amazon.awscdk.StackProps;

/**
 * CDK アプリケーションのエントリポイント。
 *
 * アカウント ID とリージョンは cdk.json やコードに実値を書かず、
 * 実行時環境変数 CDK_DEFAULT_ACCOUNT / CDK_DEFAULT_REGION
 * （CDK CLI が AWS 認証情報から設定する）から取得する。
 * synth のみの検証ではダミー値を環境変数で渡して実行できる。
 */
public final class InfraApp {

    private InfraApp() {
    }

    public static void main(final String[] args) {
        App app = new App();

        Environment env = Environment.builder()
                .account(System.getenv("CDK_DEFAULT_ACCOUNT"))
                .region(System.getenv("CDK_DEFAULT_REGION"))
                .build();

        new InfraStack(app, "AwsJavaCorePortfolioStack",
                StackProps.builder().env(env).build());

        app.synth();
    }
}
