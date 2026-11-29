package com.demo.banque.web;

import com.demo.banque.exception.OperationInvalideException;
import com.demo.banque.exception.SoldeInsuffisantException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Traduit les exceptions metier en reponses HTTP (voir les codes attendus dans CompteController). */
@RestControllerAdvice
public class GestionErreurs {

    @ExceptionHandler(OperationInvalideException.class)
    public ProblemDetail operationInvalide(OperationInvalideException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(SoldeInsuffisantException.class)
    public ProblemDetail soldeInsuffisant(SoldeInsuffisantException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }
}
