package com.mfish.erp.tournee;

import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Formatage et analyse tolerante des heures de livraison (« 14h », « 14h30 », « 14:30 », « 14 »).
 */
public final class FormatteurHeure {

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private FormatteurHeure() {
    }

    /** Format machine d'une heure : {@code HH:mm} (ex. {@code 14:00}). */
    public static String formater(final LocalTime heure) {
        return heure.format(HH_MM);
    }

    /** Format lisible pour le client : {@code 14h00}. */
    public static String formaterHumain(final LocalTime heure) {
        return heure.getHour() + "h" + (heure.getMinute() < 10 ? "0" : "") + heure.getMinute();
    }

    /** Format lisible court : {@code 9h}, {@code 7h30} (omet {@code 00} pour les heures pleines). */
    public static String formaterHumainCourt(final LocalTime heure) {
        return heure.getMinute() == 0 ? heure.getHour() + "h" : formaterHumain(heure);
    }

    /**
     * Arrondit une heure a la demi-heure la plus proche (ex. 7h07 -> 7h00, 7h37 -> 7h30,
     * 8h23 -> 8h30, 8h53 -> 9h00).
     */
    public static LocalTime arrondirDemiHeure(final LocalTime heure) {
        final int totalMinutes = heure.getHour() * 60 + heure.getMinute();
        final int arrondi = Math.round(totalMinutes / 30.0f) * 30;
        return LocalTime.of((arrondi / 60) % 24, arrondi % 60);
    }

    /**
     * Analyse une heure donnee au format court ou en toutes lettres. Retourne vide si la valeur
     * est absente ou non reconnue.
     */
    public static Optional<LocalTime> analyser(final String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return Optional.empty();
        }
        final String texte = valeur.trim().toLowerCase().replaceAll("\\s+", "");
        final String[] parties;
        if (texte.contains("h")) {
            parties = texte.split("h", 2);
        } else if (texte.contains(":")) {
            parties = texte.split(":", 2);
        } else {
            parties = new String[]{texte, ""};
        }
        try {
            final int heure = Integer.parseInt(parties[0]);
            final int minute = parties.length > 1 && !parties[1].isEmpty()
                    ? Integer.parseInt(parties[1])
                    : 0;
            return Optional.of(LocalTime.of(heure, minute));
        } catch (NumberFormatException | DateTimeException e) {
            return Optional.empty();
        }
    }
}
