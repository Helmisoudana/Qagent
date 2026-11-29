package com.demo.banque.web.dto;

import com.demo.banque.domain.CompteType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreationCompteRequest(
        @NotBlank String titulaire,
        @NotBlank String iban,
        @NotNull CompteType type,
        BigDecimal decouvertAutorise) {
}
