package tn.esprit.tsh.marketplace.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.esprit.tsh.marketplace.entity.DemandeMeuble;
import tn.esprit.tsh.marketplace.entity.StatutDemande;

import java.util.List;
import java.util.UUID;

@Repository
public interface DemandeMeubleRepository extends JpaRepository<DemandeMeuble, UUID> {

    List<DemandeMeuble> findByAnnonceIdOrderByDateCreationDesc(UUID annonceId);

    List<DemandeMeuble> findByDemandeurIdOrderByDateCreationDesc(UUID demandeurId);

    List<DemandeMeuble> findByAnnonceVendeurIdOrderByDateCreationDesc(UUID vendeurId);

    List<DemandeMeuble> findByAnnonceIdAndStatutAndIdNot(UUID annonceId, StatutDemande statut, UUID excludeId);

    boolean existsByAnnonceIdAndDemandeurIdAndStatut(UUID annonceId, UUID demandeurId, StatutDemande statut);
}
