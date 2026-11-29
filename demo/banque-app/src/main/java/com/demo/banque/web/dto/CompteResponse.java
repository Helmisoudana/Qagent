package com.demo.banque.web.dto;

import com.demo.banque.domain.Compte;

import java.math.BigDecimal;

public record CompteResponse(Long id, String iban, String titulaire, String type,
                             BigDecimal solde, BigDecimal decouvertAutorise) {

    public static CompteResponse from(Compte c) {
        return new CompteResponse(c.getId(), c.getIban(), c.getTitulaire(), c.getType().name(),
                c.getSolde(), c.getDecouvertAutorise());
    }
}
