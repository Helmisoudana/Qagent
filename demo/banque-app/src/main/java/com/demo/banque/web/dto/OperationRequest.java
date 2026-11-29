package com.demo.banque.web.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record OperationRequest(@NotNull BigDecimal montant) {
}
