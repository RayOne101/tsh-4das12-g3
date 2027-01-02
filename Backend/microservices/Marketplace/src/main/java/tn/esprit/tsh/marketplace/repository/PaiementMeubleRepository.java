package tn.esprit.tsh.marketplace.repository;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.esprit.tsh.marketplace.entity.PaiementMeuble;

import java.util.List;
import java.util.UUID;

@Repository
public interface PaiementMeubleRepository extends JpaRepository<PaiementMeuble, UUID> {

    @EntityGraph(attributePaths = "annonce")
    List<PaiementMeuble> findByAcheteurIdOrderByDatePaiementDesc(UUID acheteurId);

    @EntityGraph(attributePaths = "annonce")
    List<PaiementMeuble> findByAnnonceVendeurIdOrderByDatePaiementDesc(UUID vendeurId);
}
