package tn.esprit.tsh.contract.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import tn.esprit.tsh.contract.entity.ContratBail;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ContratBailRepository extends JpaRepository<ContratBail, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ContratBail> findForPaymentById(UUID id);

    // Même ordre pour les validations concurrentes portant sur le même logement.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("""
            select c from ContratBail c
            where c.logementId = (select b.logementId from ContratBail b where b.id = :id)
            order by c.id
            """)
    List<ContratBail> verrouillerLogement(UUID id);

    // Les deux bornes sont incluses, comme pour le contrôle à l'approbation.
    @org.springframework.data.jpa.repository.Query("""
            select count(c) > 0 from ContratBail c
            where c.logementId = :logementId and c.locataireId = :locataireId
              and c.statut in (tn.esprit.tsh.contract.entity.StatutContrat.BROUILLON,
                               tn.esprit.tsh.contract.entity.StatutContrat.ACTIF)
              and c.dateDebut <= :dateFin and c.dateFin >= :dateDebut
            """)
    boolean existeDemande(UUID logementId, UUID locataireId, java.time.LocalDate dateDebut, java.time.LocalDate dateFin);

    List<ContratBail> findByLocataireIdOrProprietaireIdOrderByDateCreationDesc(UUID locataireId, UUID proprietaireId);
}
