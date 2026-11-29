package com.demo.banque.repository;

import com.demo.banque.domain.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {

    /** Mouvements d'un compte, du plus recent au plus ancien. */
    List<Transaction> findByCompteIdOrderByIdDesc(Long compteId);
}
