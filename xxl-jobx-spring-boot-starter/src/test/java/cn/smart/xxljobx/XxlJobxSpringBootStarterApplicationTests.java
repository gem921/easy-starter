package cn.smart.xxljobx;

import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class XxlJobxSpringBootStarterApplicationTests {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    cn.smart.xxljobx.autoconfigure.XxlJobAutoConfiguration.class));

    @Test
    void disabledByDefault() {
        contextRunner.run(context ->
                org.assertj.core.api.Assertions.assertThat(context)
                        .doesNotHaveBean(XxlJobSpringExecutor.class));
    }

    @Test
    void createsExecutorWhenEnabled() {
        contextRunner
                .withPropertyValues(
                        "cn.smart.xxljobx.enable=true",
                        "cn.smart.xxljobx.access-token=test-token",
                        "cn.smart.xxljobx.admin.addresses=http://localhost:8080/xxl-job-admin",
                        "cn.smart.xxljobx.executor.appname=test-executor",
                        "cn.smart.xxljobx.executor.port=9999")
                .run(context -> {
                    org.assertj.core.api.Assertions.assertThat(context)
                            .hasSingleBean(XxlJobSpringExecutor.class);
                    org.assertj.core.api.Assertions.assertThat(context.getBean(XxlJobSpringExecutor.class))
                            .isNotNull();
                });
    }
}
