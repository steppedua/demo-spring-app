package org.example.credithistory.autoconfigure;

import org.example.credithistory.CreditHistoryClient;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.client.RestClient;

@AutoConfiguration
@EnableConfigurationProperties(CreditHistoryProperties.class)
public class CreditHistoryAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean
    public CreditHistoryClient creditHistoryClient(RestClient.Builder builder, CreditHistoryProperties properties) {
        return new CreditHistoryClient(builder, properties.baseUrl());
    }
}
