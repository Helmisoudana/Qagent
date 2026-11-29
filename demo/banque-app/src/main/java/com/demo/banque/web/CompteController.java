package com.demo.banque.web;

import com.demo.banque.service.CompteService;
import com.demo.banque.web.dto.CompteResponse;
import com.demo.banque.web.dto.CreationCompteRequest;
import com.demo.banque.web.dto.MouvementResponse;
import com.demo.banque.web.dto.OperationRequest;
import com.demo.banque.web.dto.VirementRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * API REST des comptes.
 *
 * <p>Codes HTTP attendus :
 * <ul>
 *   <li>201 a la creation d'un compte, 200 pour les autres operations reussies, 204 pour un virement.</li>
 *   <li>400 si la requete est invalide (validation ou OperationInvalideException).</li>
 *   <li>404 si le compte n'existe pas.</li>
 *   <li>409 si le solde est insuffisant.</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/comptes")
public class CompteController {

    private final CompteService service;

    public CompteController(CompteService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CompteResponse ouvrir(@Valid @RequestBody CreationCompteRequest request) {
        return CompteResponse.from(service.ouvrirCompte(
                request.titulaire(), request.iban(), request.type(), request.decouvertAutorise()));
    }

    @GetMapping("/{id}")
    public CompteResponse consulter(@PathVariable Long id) {
        return CompteResponse.from(service.consulter(id));
    }

    @PostMapping("/{id}/depot")
    public CompteResponse deposer(@PathVariable Long id, @Valid @RequestBody OperationRequest request) {
        return CompteResponse.from(service.deposer(id, request.montant()));
    }

    @PostMapping("/{id}/retrait")
    public CompteResponse retirer(@PathVariable Long id, @Valid @RequestBody OperationRequest request) {
        return CompteResponse.from(service.retirer(id, request.montant()));
    }

    @PostMapping("/virement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void virer(@Valid @RequestBody VirementRequest request) {
        service.virer(request.source(), request.destination(), request.montant());
    }

    @GetMapping("/{id}/mouvements")
    public List<MouvementResponse> mouvements(@PathVariable Long id, @RequestParam(defaultValue = "10") int n) {
        return service.derniersMouvements(id, n).stream().map(MouvementResponse::from).toList();
    }
}
