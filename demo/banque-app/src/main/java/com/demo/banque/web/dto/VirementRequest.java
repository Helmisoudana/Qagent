package com.demo.banque.web.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record VirementRequest(@NotNull Long source, @NotNull Long destination, @NotNull BigDecimal montant) {
}
