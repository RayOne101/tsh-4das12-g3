package tn.esprit.tsh.marketplace.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.esprit.tsh.marketplace.entity.NotificationMeuble;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface NotificationMeubleRepository extends JpaRepository<NotificationMeuble, UUID> {

    List<NotificationMeuble> findTop30ByDestinataireIdOrderByDateCreationDesc(UUID destinataireId);

    long countByDestinataireIdAndLueFalse(UUID destinataireId);

    Optional<NotificationMeuble> findByIdAndDestinataireId(UUID id, UUID destinataireId);

    List<NotificationMeuble> findByDestinataireIdAndLueFalse(UUID destinataireId);
}
