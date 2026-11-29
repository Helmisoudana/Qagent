package com.demo.banque.repository;

import com.demo.banque.domain.Compte;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CompteRepository extends JpaRepository<Compte, Long> {

    boolean existsByIban(String iban);
}
