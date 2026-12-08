package org.example.credithistory.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record BcraHistoryResponse(Integer status, CreditHistoryReport results, List<String> errorMessages) {}
