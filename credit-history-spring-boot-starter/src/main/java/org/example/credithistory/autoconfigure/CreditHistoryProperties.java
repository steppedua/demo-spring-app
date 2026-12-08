package org.example.credithistory.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.net.URI;

@ConfigurationProperties("credit-history")
public record CreditHistoryProperties(@DefaultValue("https://api.bcra.gob.ar") URI baseUrl) {}
