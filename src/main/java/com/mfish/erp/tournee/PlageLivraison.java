package com.mfish.erp.tournee;

import java.time.LocalTime;

/**
 * Plage horaire d'une livraison. Sert a regrouper les commandes par moment de la journee afin
 * que la tournee ne melange pas, par exemple, les livraisons du matin et celles de l'apres-midi.
 */
public enum PlageLivraison {

    MATIN(LocalTime.of(8, 0)),
    APRES_MIDI(LocalTime.of(12, 0)),
    SOIR(LocalTime.of(18, 0));

    private final LocalTime debut;

    PlageLivraison(final LocalTime debut) {
        this.debut = debut;
    }

    /** Heure de depart nominale de la plage (pour estimer les heures d'arrivee). */
    public LocalTime debut() {
        return debut;
    }

    /**
     * Plage correspondant a une heure souhaitee. Une commande sans heure est livree le matin
     * (aucune contrainte horaire).
     */
    public static PlageLivraison de(final LocalTime heure) {
        if (heure == null || heure.isBefore(LocalTime.of(12, 0))) {
            return MATIN;
        }
        if (heure.isBefore(LocalTime.of(18, 0))) {
            return APRES_MIDI;
        }
        return SOIR;
    }
}
