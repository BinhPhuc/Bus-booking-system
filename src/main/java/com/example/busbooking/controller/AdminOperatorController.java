package com.example.busbooking.controller;

import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.operator.request.CreateOperatorRequest;
import com.example.busbooking.dto.operator.request.OperatorRequest;
import com.example.busbooking.dto.operator.response.OperatorResponse;
import com.example.busbooking.enums.OperatorStatus;
import com.example.busbooking.service.OperatorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
@RequestMapping("/api/admin/operators")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminOperatorController {
    private final OperatorService operatorService;

    @GetMapping
    @Operation(summary = "List bus operators with optional text and status filters")
    public PageResponse<OperatorResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) OperatorStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return PageResponse.from(operatorService.search(q, status,
                PageResponse.request(page, limit)));
    }

    @PostMapping
    @Operation(summary = "Create an active bus operator")
    public ResponseEntity<OperatorResponse> create(@Valid @RequestBody CreateOperatorRequest createOperatorRequest) {
        OperatorResponse operatorResponse = operatorService.create(createOperatorRequest.toOperatorRequest());
        return ResponseEntity.created(URI.create("/api/admin/operators/" + operatorResponse.id()))
                .body(operatorResponse);
    }

    @PutMapping("/{operatorId}")
    @Operation(summary = "Replace a bus operator")
    public OperatorResponse update(@PathVariable Long operatorId,
                                   @Valid @RequestBody OperatorRequest operatorRequest) {
        return operatorService.update(operatorId, operatorRequest);
    }
}
