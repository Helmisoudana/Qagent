package com.demo.banque.domain;

public enum CompteType {
    /** Compte courant : frais de retrait proportionnels, decouvert possible. */
    COURANT,
    /** Compte epargne : frais de retrait fixes, jamais de decouvert. */
    EPARGNE
}
