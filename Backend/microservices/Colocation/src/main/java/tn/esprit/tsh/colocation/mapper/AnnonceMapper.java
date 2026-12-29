package tn.esprit.tsh.colocation.mapper;

import tn.esprit.tsh.colocation.dto.AnnonceRequestDTO;
import tn.esprit.tsh.colocation.dto.AnnonceResponseDTO;
import tn.esprit.tsh.colocation.entity.Annonce;
import tn.esprit.tsh.colocation.entity.StatutAnnonce;

import java.util.UUID;

/**
 * Mapper de conversion entre l'entité {@link Annonce} et ses DTO.
 *
 * <p>Centralise le mapping Entity ↔ DTO afin de garder le Service focalisé sur
 * la logique métier.</p>
 */
public class AnnonceMapper {

    private AnnonceMapper() {
    }

    /**
     * Convertit un DTO de requête en entité {@link Annonce}.
     *
     * <p>Le {@code statut} est fixé à {@link StatutAnnonce#ACTIVE} et
     * l'{@code utilisateurId} est fourni (issu du JWT) : le client ne contrôle
     * ni l'un ni l'autre.</p>
     *
     * @param dto          les données fournies par le client
     * @param utilisateurId l'UUID du propriétaire (extrait du JWT)
     * @return une entité {@link Annonce} non persistée
     */
    public static Annonce toEntity(AnnonceRequestDTO dto, UUID utilisateurId) {
        Annonce annonce = new Annonce();
        mettreAJour(annonce, dto);
        annonce.setStatut(StatutAnnonce.ACTIVE);
        annonce.setUtilisateurId(utilisateurId);
        return annonce;
    }

    /** Copie les champs modifiables par le client ; le statut et le propriétaire ne changent pas. */
    public static void mettreAJour(Annonce annonce, AnnonceRequestDTO dto) {
        annonce.setTitre(dto.getTitre());
        annonce.setVille(dto.getVille());
        annonce.setLoyer(dto.getLoyer());
        annonce.setMeuble(Boolean.TRUE.equals(dto.getMeuble()));
        annonce.setTypeAnnonce(dto.getTypeAnnonce());
    }

    /**
     * Convertit une entité {@link Annonce} en DTO de réponse.
     *
     * @param annonce l'entité persistée
     * @return le {@link AnnonceResponseDTO} correspondant
     */
    public static AnnonceResponseDTO toResponseDTO(Annonce annonce) {
        return new AnnonceResponseDTO(
                annonce.getId(),
                annonce.getTitre(),
                annonce.getVille(),
                annonce.getLoyer(),
                annonce.getStatut(),
                annonce.getMeuble(),
                annonce.getTypeAnnonce(),
                annonce.getUtilisateurId()
        );
    }
}