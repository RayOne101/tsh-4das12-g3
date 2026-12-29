package tn.esprit.tsh.colocation.event;

import tn.esprit.tsh.colocation.entity.Annonce;
import tn.esprit.tsh.colocation.entity.DemandeColocation;
import tn.esprit.tsh.colocation.entity.StatutDemande;

import java.time.Instant;
import java.util.UUID;

/**
 * Événement métier de MS-Colocation. Il ne transporte que des identifiants (COL-06).
 *
 * @param evenementId    identifiant unique, permet aux consommateurs d'écarter les doublons
 * @param version        version du format de l'événement
 * @param acteurId       utilisateur à l'origine de l'action
 * @param destinataireId utilisateur à notifier, ou {@code null}
 * @param annonceId      annonce concernée, ou {@code null}
 * @param demandeId      demande concernée, ou {@code null}
 * @param statutDemande  nouveau statut de la demande, ou {@code null}
 */
public record EvenementColocation(UUID evenementId, TypeEvenement type, int version, Instant date,
                                  UUID acteurId, UUID destinataireId, UUID annonceId, UUID demandeId,
                                  StatutDemande statutDemande) {

    private static final int VERSION = 1;

    public static EvenementColocation annoncePubliee(Annonce annonce) {
        return creer(TypeEvenement.ANNONCE_PUBLIEE, annonce.getUtilisateurId(), null, annonce.getId(), null, null);
    }

    public static EvenementColocation annonceModifiee(Annonce annonce) {
        return creer(TypeEvenement.ANNONCE_MODIFIEE, annonce.getUtilisateurId(), null, annonce.getId(), null, null);
    }

    public static EvenementColocation annonceSupprimee(Annonce annonce) {
        return creer(TypeEvenement.ANNONCE_SUPPRIMEE, annonce.getUtilisateurId(), null, annonce.getId(), null, null);
    }

    public static EvenementColocation annonceStatutChange(Annonce annonce) {
        return creer(TypeEvenement.ANNONCE_STATUT_CHANGE, annonce.getUtilisateurId(), null, annonce.getId(), null, null);
    }

    public static EvenementColocation profilModifie(UUID utilisateurId) {
        return creer(TypeEvenement.PROFIL_MODIFIE, utilisateurId, null, null, null, null);
    }

    public static EvenementColocation demandeRecue(DemandeColocation demande) {
        return creer(TypeEvenement.DEMANDE_RECUE, demande.getDemandeurId(), demande.getCibleId(),
                demande.getAnnonceId(), demande.getId(), demande.getStatut());
    }

    /** Le destinataire est l'autre partie : le cible si le demandeur annule, sinon le demandeur. */
    public static EvenementColocation statutChange(DemandeColocation demande) {
        boolean annulee = demande.getStatut() == StatutDemande.ANNULEE;
        return creer(TypeEvenement.DEMANDE_STATUT_CHANGE,
                annulee ? demande.getDemandeurId() : demande.getCibleId(),
                annulee ? demande.getCibleId() : demande.getDemandeurId(),
                demande.getAnnonceId(), demande.getId(), demande.getStatut());
    }

    private static EvenementColocation creer(TypeEvenement type, UUID acteurId, UUID destinataireId,
                                             UUID annonceId, UUID demandeId, StatutDemande statut) {
        return new EvenementColocation(UUID.randomUUID(), type, VERSION, Instant.now(),
                acteurId, destinataireId, annonceId, demandeId, statut);
    }
}
