package org.example.demospringapp.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "assessment_reason")
@Getter
@NoArgsConstructor
@Builder
@AllArgsConstructor
public class AssessmentReasonEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false, updatable = false)
    private AssessmentEntity assessment;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false, length = 64)
    private String code;

    @Column(nullable = false)
    private String explanation;
}
