package org.example.demospringapp.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demospringapp.dto.AssessmentResultDto;
import org.example.demospringapp.dto.ScoringRequest;
import org.example.demospringapp.entity.AssessmentEntity;
import org.example.demospringapp.exception.RequestConflictException;
import org.example.demospringapp.mapper.AssessmentMapper;
import org.example.demospringapp.model.RiskDecision;
import org.example.demospringapp.model.RiskReason;
import org.example.demospringapp.repository.AssessmentRepository;
import org.example.demospringapp.repository.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;

@Slf4j
@Service
@RequiredArgsConstructor
public class AssessmentService {
    private final CustomerRepository customers;
    private final AssessmentRepository assessments;
    private final AssessmentMapper mapper;
    private final CreditHistoryService creditHistory;

    @Transactional
    public AssessmentResultDto process(ScoringRequest request) {
        log.info("Starting assessment customerId={}", request.customerId());
        assessments.limitLockWait();
        assessments.lockRequest(request.requestId());

        var previous = assessments.findById(request.requestId());

        if (previous.isPresent()) {
            return duplicateResult(previous.get(), request);
        }

        var assessedAt = Instant.now();
        var month = YearMonth.from(assessedAt.atZone(ZoneOffset.UTC));
        var customer = customers.findById(request.customerId());
        var profile = customer.map(mapper::toProfile)
                .orElse(null);

        var history = customer.map(c -> creditHistory.lookup(c.getBcraId(), month))
                .orElse(null);

        RiskDecision decision = profile == null ? RiskDecision.unknownCustomer()
                : RiskPolicy.evaluate(profile, request.proposedMonthlyPayment(), history);

        var assessment = mapper.toEntity(request, profile, decision, history, RiskPolicy.VERSION, assessedAt);
        assessments.save(assessment);
        log.info("Assessment calculated policyVersion={} status={} riskLevel={} reasons={}",
                RiskPolicy.VERSION, decision.status(), decision.level(), decision.reasons().stream().map(RiskReason::code).toList());

        return new AssessmentResultDto(decision.status(), decision.level(), false);
    }

    private AssessmentResultDto duplicateResult(AssessmentEntity saved, ScoringRequest request) {
        if (!saved.getCustomerId().equals(request.customerId())
                || saved.getProposedMonthlyPayment().compareTo(request.proposedMonthlyPayment()) != 0) {
            log.warn("Conflicting redelivery: request parameters differ from the stored assessment");
            throw new RequestConflictException(request.requestId());
        }
        log.info("Reusing stored assessment policyVersion={} status={} riskLevel={}",
                saved.getPolicyVersion(), saved.getStatus(), saved.getRiskLevel());
        return new AssessmentResultDto(saved.getStatus(), saved.getRiskLevel(), true);
    }
}
