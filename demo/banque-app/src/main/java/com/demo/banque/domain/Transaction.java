package com.demo.banque.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long compteId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionType type;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal montant;

    @Column(nullable = false)
    private Instant date;

    protected Transaction() {
    }

    public Transaction(Long compteId, TransactionType type, BigDecimal montant, Instant date) {
        this.compteId = compteId;
        this.type = type;
        this.montant = montant;
        this.date = date;
    }

    public Long getId() {
        return id;
    }

    public Long getCompteId() {
        return compteId;
    }

    public TransactionType getType() {
        return type;
    }

    public BigDecimal getMontant() {
        return montant;
    }

    public Instant getDate() {
        return date;
    }
}
