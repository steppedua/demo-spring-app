package org.example.demospringapp.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.demospringapp.dto.AssessmentDto;
import org.example.demospringapp.dto.CustomerDto;
import org.example.demospringapp.mapper.SupportMapper;
import org.example.demospringapp.repository.AssessmentRepository;
import org.example.demospringapp.repository.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class SupportService {
    private final CustomerRepository customers;
    private final AssessmentRepository assessments;
    private final SupportMapper mapper;

    @Transactional(readOnly = true)
    public Optional<CustomerDto> customer(UUID id) {
        var result = customers.findById(id)
                .map(customer -> {
                    String latestAssessment = assessments.latestRequestId(id)
                            .map(requestId -> "/api/v1/assessments/" + requestId)
                            .orElse(null);
                    return mapper.toCustomerDto(customer, latestAssessment);
                });
        log.info("Support customer lookup customerId={} found={}", id, result.isPresent());
        return result;
    }

    @Transactional(readOnly = true)
    public Optional<AssessmentDto> assessment(UUID id) {
        var result = assessments.findWithReasonsByRequestId(id)
                .map(mapper::toAssessmentDto);
        log.info("Support assessment lookup requestId={} found={}", id, result.isPresent());
        return result;
    }
}
