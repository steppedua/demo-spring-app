package org.example.demospringapp.mapper;

import org.example.demospringapp.dto.CreditHistoryDto;
import org.example.demospringapp.dto.ScoringRequest;
import org.example.demospringapp.entity.AssessmentEntity;
import org.example.demospringapp.entity.CustomerEntity;
import org.example.demospringapp.model.FinancialProfile;
import org.example.demospringapp.model.RiskDecision;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

import java.time.Instant;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public abstract class AssessmentMapper {
    public abstract FinancialProfile toProfile(CustomerEntity customer);

    public AssessmentEntity toEntity(ScoringRequest request, FinancialProfile snapshot, RiskDecision decision,
                                     CreditHistoryDto history, String policyVersion, Instant assessedAt) {
        var assessment = mapFields(request, snapshot, decision, history, policyVersion, assessedAt);
        decision.reasons().forEach(assessment::addReason);
        return assessment;
    }

    @Mapping(target = "historySource", source = "history.source")
    @Mapping(target = "historyCategory", source = "history.category")
    @Mapping(target = "historyPeriod", source = "history.period")
    @Mapping(target = "historyCreditor", source = "history.creditor")
    @Mapping(target = "riskLevel", source = "decision.level")
    @Mapping(target = "reasons", ignore = true)
    protected abstract AssessmentEntity mapFields(ScoringRequest request, FinancialProfile snapshot,
                                                   RiskDecision decision, CreditHistoryDto history,
                                                   String policyVersion, Instant assessedAt);
}
