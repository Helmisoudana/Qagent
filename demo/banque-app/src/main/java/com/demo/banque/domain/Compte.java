package com.demo.banque.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.math.BigDecimal;

@Entity
public class Compte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 34)
    private String iban;

    @Column(nullable = false)
    private String titulaire;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CompteType type;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal solde = BigDecimal.ZERO;

    /** Montant maximal de decouvert autorise (valeur positive). Toujours 0 pour un compte EPARGNE. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal decouvertAutorise = BigDecimal.ZERO;

    protected Compte() {
    }

    public Compte(String iban, String titulaire, CompteType type, BigDecimal decouvertAutorise) {
        this.iban = iban;
        this.titulaire = titulaire;
        this.type = type;
        this.decouvertAutorise = decouvertAutorise;
    }

    public void crediter(BigDecimal montant) {
        solde = solde.add(montant);
    }

    public void debiter(BigDecimal montant) {
        solde = solde.subtract(montant);
    }

    public Long getId() {
        return id;
    }

    public String getIban() {
        return iban;
    }

    public String getTitulaire() {
        return titulaire;
    }

    public CompteType getType() {
        return type;
    }

    public BigDecimal getSolde() {
        return solde;
    }

    public BigDecimal getDecouvertAutorise() {
        return decouvertAutorise;
    }
}
