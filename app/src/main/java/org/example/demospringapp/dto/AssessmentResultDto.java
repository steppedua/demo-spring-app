package org.example.demospringapp.dto;

import org.example.demospringapp.model.AssessmentStatus;
import org.example.demospringapp.model.RiskLevel;

public record AssessmentResultDto(AssessmentStatus status, RiskLevel level, boolean duplicate) {
}
