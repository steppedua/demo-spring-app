package org.example.demospringapp.controller;

import lombok.RequiredArgsConstructor;
import org.example.demospringapp.dto.AssessmentDto;
import org.example.demospringapp.dto.CustomerDto;
import org.example.demospringapp.dto.UuidTextConverter;
import org.example.demospringapp.service.SupportService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class SupportController {
    private final SupportService queries;

    @GetMapping("/customers/{id}")
    public CustomerDto customer(@PathVariable String id) {
        return queries.customer(parseId(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Клиент не найден."));
    }

    @GetMapping("/assessments/{id}")
    public AssessmentDto assessment(@PathVariable String id) {
        return queries.assessment(parseId(id))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Оценка не найдена."));
    }

    private static UUID parseId(String text) {
        return UuidTextConverter.parse(text)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ожидается UUID в формате 8-4-4-4-12."));
    }
}
