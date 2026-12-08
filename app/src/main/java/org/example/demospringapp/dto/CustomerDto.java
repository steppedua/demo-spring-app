package org.example.demospringapp.dto;

import org.example.demospringapp.model.FinancialProfile;

import java.util.UUID;

public record CustomerDto(UUID customerId, String displayName, FinancialProfile profile, String latestAssessment) {}
