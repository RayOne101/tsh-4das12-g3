package tn.esprit.tsh.contract.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.esprit.tsh.contract.entity.Paiement;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaiementRepository extends JpaRepository<Paiement, UUID> {

    Optional<Paiement> findByReferenceTransaction(String referenceTransaction);

    List<Paiement> findByContratIdOrderByDatePaiementDesc(UUID contratId);

    List<Paiement> findByPayeurIdOrDestinataireIdOrderByDatePaiementDesc(UUID payeurId, UUID destinataireId);
}
