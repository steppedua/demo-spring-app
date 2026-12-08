package org.example.credithistory.autoconfigure;

import org.example.credithistory.CreditHistoryClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

class CreditHistoryAutoConfigurationTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(Consumer.class);

    @Configuration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class Consumer {}

    @Test
    void discoversClientWithOfficialApiByDefault() {
        runner.run(context -> assertThat(context.getBean(CreditHistoryClient.class).baseUrl())
                .hasToString("https://api.bcra.gob.ar"));
    }

    @Test
    void usesOverrideAndBacksOffForCustomClient() {
        URI url = URI.create("https://bcra.example.test");
        runner.withPropertyValues("credit-history.base-url=" + url)
                .run(context -> assertThat(context.getBean(CreditHistoryClient.class).baseUrl()).isEqualTo(url));
        var custom = new CreditHistoryClient(RestClient.builder(), url);
        runner.withBean(CreditHistoryClient.class, () -> custom)
                .run(context -> assertThat(context.getBean(CreditHistoryClient.class)).isSameAs(custom));
    }
}
