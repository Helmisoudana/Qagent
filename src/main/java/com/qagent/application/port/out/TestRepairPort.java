/*
 * Auteur : helmi soudana / QAgent
 */
package com.qagent.application.port.out;

import com.qagent.domain.model.CompileError;
import com.qagent.domain.model.SourceUnit;

import java.util.List;
import java.util.Optional;

/** Reparations mecaniques (sans IA) des erreurs de compilation courantes d'un test genere. */
public interface TestRepairPort {

    /**
     * @param code    nouveau code du test
     * @param repairs description de chaque reparation, ex. "import java.math.BigDecimal"
     */
    record Repair(String code, List<String> repairs) {
        public Repair {
            repairs = List.copyOf(repairs);
        }
    }

    /** @return la version reparee, ou vide si aucune regle ne s'applique */
    Optional<Repair> repair(String testCode, List<CompileError> errors, SourceUnit source);
}
