package org.example.demospringapp.mapper;

import org.example.demospringapp.dto.AssessmentDto;
import org.example.demospringapp.dto.CreditHistoryDto;
import org.example.demospringapp.dto.CustomerDto;
import org.example.demospringapp.entity.AssessmentEntity;
import org.example.demospringapp.entity.AssessmentReasonEntity;
import org.example.demospringapp.entity.CustomerEntity;
import org.example.demospringapp.model.AssessmentStatus;
import org.example.demospringapp.model.FinancialProfile;
import org.example.demospringapp.model.RiskReason;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR,
        uses = AssessmentMapper.class, injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface SupportMapper {
    @Mapping(target = "customerId", source = "customer.id")
    @Mapping(target = "profile", source = "customer")
    CustomerDto toCustomerDto(CustomerEntity customer, String latestAssessment);

    @Mapping(target = "creditHistory", source = "assessment")
    @Mapping(target = "snapshot", source = "assessment")
    AssessmentDto toAssessmentDto(AssessmentEntity assessment);

    RiskReason toReason(AssessmentReasonEntity reason);

    default CreditHistoryDto toCreditHistory(AssessmentEntity assessment) {
        if (assessment.getHistorySource() == null) {
            return null;
        }
        return new CreditHistoryDto(assessment.getHistorySource(), assessment.getHistoryCategory(),
                assessment.getHistoryPeriod(), assessment.getHistoryCreditor());
    }

    default FinancialProfile toSnapshot(AssessmentEntity assessment) {
        if (assessment.getStatus() == AssessmentStatus.CUSTOMER_NOT_FOUND) {
            return null;
        }
        return new FinancialProfile(assessment.getMonthlyIncome(), assessment.getCurrentMonthlyPayments(),
                assessment.getMaxOverdueDays());
    }
}
