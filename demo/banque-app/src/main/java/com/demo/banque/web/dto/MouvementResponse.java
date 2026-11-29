package com.demo.banque.web.dto;

import com.demo.banque.domain.Transaction;

import java.math.BigDecimal;
import java.time.Instant;

public record MouvementResponse(Long id, String type, BigDecimal montant, Instant date) {

    public static MouvementResponse from(Transaction t) {
        return new MouvementResponse(t.getId(), t.getType().name(), t.getMontant(), t.getDate());
    }
}
