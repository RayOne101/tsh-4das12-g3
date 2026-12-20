package tn.esprit.tsh.marketplace.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import tn.esprit.tsh.marketplace.entity.MessageMeuble;

import java.util.List;
import java.util.UUID;

@Repository
public interface MessageMeubleRepository extends JpaRepository<MessageMeuble, UUID> {

    boolean existsByAnnonceIdAndExpediteurIdAndDestinataireId(
            UUID annonceId, UUID expediteurId, UUID destinataireId);

    @Query("""
            SELECT m FROM MessageMeuble m
            WHERE m.annonce.id = :annonceId
              AND ((m.expediteurId = :userA AND m.destinataireId = :userB)
                OR (m.expediteurId = :userB AND m.destinataireId = :userA))
            ORDER BY m.dateEnvoi ASC
            """)
    List<MessageMeuble> findConversation(@Param("annonceId") UUID annonceId,
                                         @Param("userA") UUID userA,
                                         @Param("userB") UUID userB);

    @Query("""
            SELECT m FROM MessageMeuble m
            JOIN FETCH m.annonce
            WHERE m.expediteurId = :userId OR m.destinataireId = :userId
            ORDER BY m.dateEnvoi DESC
            """)
    List<MessageMeuble> findAllByParticipant(@Param("userId") UUID userId);
}
