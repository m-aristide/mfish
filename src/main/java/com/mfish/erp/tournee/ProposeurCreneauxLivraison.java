package com.mfish.erp.tournee;

import java.time.LocalTime;
import java.util.Optional;

/**
 * Proposeur de creneaux de livraison optimises pour grouper deux livraisons.
 *
 * <p>Formule (avec {@code T} = heure de reference, {@code d} = trajet entre les deux quartiers,
 * {@code s} = duree d'un creneau) :
 * <ul>
 *   <li>avant : {@code [T - d - s ; T - d]} (livrer le nouveau client puis rouler vers la
 *       reference) ;</li>
 *   <li>apres : {@code [T + d ; T + d + s]} (livrer la reference puis rouler vers le nouveau
 *       client).</li>
 * </ul>
 */
public final class ProposeurCreneauxLivraison {

    private ProposeurCreneauxLivraison() {
    }

    public static PropositionCreneaux proposer(final LocalTime reference,
                                               final long trajetMinutes,
                                               final int dureeCreneauMinutes) {
        if (reference == null) {
            throw new IllegalArgumentException("L'heure de reference est obligatoire");
        }
        if (trajetMinutes < 0) {
            throw new IllegalArgumentException("Le trajet ne peut pas etre negatif");
        }
        if (dureeCreneauMinutes <= 0) {
            throw new IllegalArgumentException("La duree d'un creneau doit etre strictement positive");
        }
        final Creneau avant = new Creneau(reference.minusMinutes(trajetMinutes + dureeCreneauMinutes),
                reference.minusMinutes(trajetMinutes));
        final Creneau apres = new Creneau(reference.plusMinutes(trajetMinutes),
                reference.plusMinutes(trajetMinutes + dureeCreneauMinutes));
        return new PropositionCreneaux(avant, apres);
    }

    /** Texte machine d'un creneau : {@code HH:mm-HH:mm}. */
    public static String versTexte(final Creneau creneau) {
        return FormatteurHeure.formater(creneau.debut()) + "-" + FormatteurHeure.formater(creneau.fin());
    }

    /** Analyse un creneau au format {@code HH:mm-HH:mm}. */
    public static Optional<Creneau> analyserCreneau(final String valeur) {
        if (valeur == null || valeur.isBlank()) {
            return Optional.empty();
        }
        final String[] parties = valeur.trim().split("-");
        if (parties.length != 2) {
            return Optional.empty();
        }
        final Optional<LocalTime> debut = FormatteurHeure.analyser(parties[0]);
        final Optional<LocalTime> fin = FormatteurHeure.analyser(parties[1]);
        if (debut.isEmpty() || fin.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Creneau(debut.get(), fin.get()));
    }

    /** Retourne le creneau (avant ou apres) qui contient l'heure donnee, bornes incluses. */
    public static Optional<Creneau> creneauContenant(final PropositionCreneaux proposition,
                                                     final LocalTime heure) {
        if (proposition == null || heure == null) {
            return Optional.empty();
        }
        if (contient(proposition.avant(), heure)) {
            return Optional.of(proposition.avant());
        }
        if (contient(proposition.apres(), heure)) {
            return Optional.of(proposition.apres());
        }
        return Optional.empty();
    }

    private static boolean contient(final Creneau creneau, final LocalTime heure) {
        return !heure.isBefore(creneau.debut()) && !heure.isAfter(creneau.fin());
    }

    /** Message d'insistance presentant les deux creneaux au client. */
    public static String messageProposition(final PropositionCreneaux proposition) {
        return "Pour regrouper nos livraisons et eviter un trajet supplementaire, "
                + "je peux vous proposer un creneau optimise : entre "
                + FormatteurHeure.formaterHumain(proposition.avant().debut()) + " et "
                + FormatteurHeure.formaterHumain(proposition.avant().fin())
                + ", ou entre "
                + FormatteurHeure.formaterHumain(proposition.apres().debut()) + " et "
                + FormatteurHeure.formaterHumain(proposition.apres().fin())
                + ". Quel creneau vous convient ?";
    }

    /** Message de relance unique lorsque la reponse du client est floue. */
    public static String messageRelance(final PropositionCreneaux proposition) {
        return "Je vous recommande vraiment l'un de ces creneaux pour eviter un trajet "
                + "supplementaire : "
                + FormatteurHeure.formaterHumain(proposition.avant().debut()) + "-"
                + FormatteurHeure.formaterHumain(proposition.avant().fin())
                + " ou "
                + FormatteurHeure.formaterHumain(proposition.apres().debut()) + "-"
                + FormatteurHeure.formaterHumain(proposition.apres().fin())
                + ". Si aucun ne vous convient, dites-le moi et je note votre horaire.";
    }
}
