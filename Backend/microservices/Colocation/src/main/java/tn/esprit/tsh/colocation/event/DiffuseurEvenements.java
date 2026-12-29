package tn.esprit.tsh.colocation.event;

/** Transmet un événement métier, via Kafka ou directement dans le service. */
public interface DiffuseurEvenements {

    void diffuser(EvenementColocation evenement);
}
