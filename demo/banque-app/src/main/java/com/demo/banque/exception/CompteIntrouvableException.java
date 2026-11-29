package com.demo.banque.exception;

public class CompteIntrouvableException extends RuntimeException {

    public CompteIntrouvableException(Long id) {
        super("Compte introuvable : " + id);
    }
}
