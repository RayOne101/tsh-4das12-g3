package tn.esprit.tsh.contract.exception;

/** Règle métier non respectée par un champ précis de la requête. */
public class ChampInvalideException extends IllegalArgumentException {

    private final String champ;

    public ChampInvalideException(String champ, String message) {
        super(message);
        this.champ = champ;
    }

    public String getChamp() {
        return champ;
    }
}
