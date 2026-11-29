package com.demo.banque.service;

import com.demo.banque.domain.Compte;
import com.demo.banque.domain.CompteType;
import com.demo.banque.domain.Transaction;
import com.demo.banque.domain.TransactionType;
import com.demo.banque.exception.CompteIntrouvableException;
import com.demo.banque.exception.OperationInvalideException;
import com.demo.banque.exception.SoldeInsuffisantException;
import com.demo.banque.repository.CompteRepository;
import com.demo.banque.repository.TransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Operations sur les comptes.
 *
 * <p>Regles metier :
 * <ul>
 *   <li>Ouverture : IBAN valide et unique, sinon OperationInvalideException. Solde initial 0.
 *       Un compte EPARGNE n'a jamais de decouvert ; un decouvert negatif est refuse.</li>
 *   <li>Depot : montant strictement positif, sinon OperationInvalideException.</li>
 *   <li>Retrait : montant strictement positif. Les frais (CalculateurFrais) s'ajoutent au montant.
 *       Le retrait est autorise si le solde apres operation reste superieur ou egal a -decouvertAutorise
 *       (atteindre exactement la limite est autorise), sinon SoldeInsuffisantException.
 *       Deux transactions sont enregistrees : RETRAIT puis FRAIS.</li>
 *   <li>Virement : sans frais, montant strictement positif, comptes source et destination differents,
 *       sinon OperationInvalideException. Meme regle de solde que le retrait.</li>
 *   <li>Mouvements : les n plus recents, du plus recent au plus ancien. Si n &lt;= 0, liste vide.
 *       Si n depasse le nombre de mouvements, tous les mouvements sont retournes.</li>
 *   <li>Toute operation sur un compte inexistant leve CompteIntrouvableException.</li>
 * </ul>
 */
@Service
@Transactional
public class CompteService {

    private final CompteRepository comptes;
    private final TransactionRepository transactions;
    private final CalculateurFrais calculateurFrais;
    private final CalculateurInterets calculateurInterets;
    private final ValidateurIban validateurIban;
    private final Clock clock;

    public CompteService(CompteRepository comptes,
                         TransactionRepository transactions,
                         CalculateurFrais calculateurFrais,
                         CalculateurInterets calculateurInterets,
                         ValidateurIban validateurIban,
                         Clock clock) {
        this.comptes = comptes;
        this.transactions = transactions;
        this.calculateurFrais = calculateurFrais;
        this.calculateurInterets = calculateurInterets;
        this.validateurIban = validateurIban;
        this.clock = clock;
    }

    public Compte ouvrirCompte(String titulaire, String iban, CompteType type, BigDecimal decouvertAutorise) {
        if (!validateurIban.estValide(iban)) {
            throw new OperationInvalideException("IBAN invalide : " + iban);
        }
        String ibanNormalise = iban.replace(" ", "").toUpperCase();
        if (comptes.existsByIban(ibanNormalise)) {
            throw new OperationInvalideException("IBAN deja utilise : " + ibanNormalise);
        }
        BigDecimal decouvert = decouvertAutorise == null ? BigDecimal.ZERO : decouvertAutorise;
        if (decouvert.signum() < 0) {
            throw new OperationInvalideException("Le decouvert autorise ne peut pas etre negatif");
        }
        if (type == CompteType.EPARGNE) {
            decouvert = BigDecimal.ZERO;
        }
        return comptes.save(new Compte(ibanNormalise, titulaire, type, decouvert));
    }

    @Transactional(readOnly = true)
    public Compte consulter(Long id) {
        return comptes.findById(id).orElseThrow(() -> new CompteIntrouvableException(id));
    }

    public Compte deposer(Long id, BigDecimal montant) {
        if (montant == null || montant.signum() < 0) {
            throw new OperationInvalideException("Le montant du depot doit etre strictement positif");
        }
        Compte compte = consulter(id);
        compte.crediter(montant);
        enregistrer(compte.getId(), TransactionType.DEPOT, montant);
        return compte;
    }

    public Compte retirer(Long id, BigDecimal montant) {
        if (montant == null || montant.signum() <= 0) {
            throw new OperationInvalideException("Le montant du retrait doit etre strictement positif");
        }
        Compte compte = consulter(id);
        BigDecimal frais = calculateurFrais.fraisRetrait(montant, compte.getType());
        BigDecimal total = montant.add(frais);

        BigDecimal soldeApres = compte.getSolde().subtract(total);
        if (soldeApres.compareTo(compte.getDecouvertAutorise().negate()) <= 0) {
            throw new SoldeInsuffisantException("Solde insuffisant pour retirer " + montant + " (frais " + frais + ")");
        }
        compte.debiter(total);
        enregistrer(compte.getId(), TransactionType.RETRAIT, montant);
        enregistrer(compte.getId(), TransactionType.FRAIS, frais);
        return compte;
    }

    public void virer(Long idSource, Long idDestination, BigDecimal montant) {
        if (idSource == idDestination) {
            throw new OperationInvalideException("Virement vers le meme compte interdit");
        }
        if (montant == null || montant.signum() < 0 || montant.equals(BigDecimal.ZERO)) {
            throw new OperationInvalideException("Le montant du virement doit etre strictement positif");
        }
        Compte source = consulter(idSource);
        Compte destination = consulter(idDestination);

        BigDecimal soldeApres = source.getSolde().subtract(montant);
        if (soldeApres.compareTo(source.getDecouvertAutorise().negate()) < 0) {
            throw new SoldeInsuffisantException("Solde insuffisant pour virer " + montant);
        }
        source.debiter(montant);
        destination.crediter(montant);
        enregistrer(source.getId(), TransactionType.VIREMENT_EMIS, montant);
        enregistrer(destination.getId(), TransactionType.VIREMENT_RECU, montant);
    }

    public Compte appliquerInterets(Long id, BigDecimal tauxAnnuelPourcent, int jours) {
        Compte compte = consulter(id);
        if (compte.getType() != CompteType.EPARGNE) {
            throw new OperationInvalideException("Seuls les comptes EPARGNE produisent des interets");
        }
        BigDecimal interets = calculateurInterets.interets(compte.getSolde(), tauxAnnuelPourcent, jours);
        if (interets.signum() > 0) {
            compte.crediter(interets);
            enregistrer(compte.getId(), TransactionType.DEPOT, interets);
        }
        return compte;
    }

    @Transactional(readOnly = true)
    public List<Transaction> derniersMouvements(Long id, int n) {
        consulter(id);
        if (n <= 0) {
            return List.of();
        }
        List<Transaction> toutes = transactions.findByCompteIdOrderByIdDesc(id);
        return toutes.subList(0, n);
    }

    private void enregistrer(Long compteId, TransactionType type, BigDecimal montant) {
        transactions.save(new Transaction(compteId, type, montant, Instant.now(clock)));
    }
}
