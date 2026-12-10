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
        final Creneau avant = new Creneau(
                FormatteurHeure.arrondirDemiHeure(reference.minusMinutes(trajetMinutes + dureeCreneauMinutes)),
                FormatteurHeure.arrondirDemiHeure(reference.minusMinutes(trajetMinutes)));
        final Creneau apres = new Creneau(
                FormatteurHeure.arrondirDemiHeure(reference.plusMinutes(trajetMinutes)),
                FormatteurHeure.arrondirDemiHeure(reference.plusMinutes(trajetMinutes + dureeCreneauMinutes)));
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

    /**
     * Message de proposition : deux heures simples (l'heure haute de chaque creneau, arrondie)
     * avec le motif, sans intervalle illisible.
     */
    public static String messageProposition(final PropositionCreneaux proposition,
                                            final LocalTime reference) {
        return "Nous pouvons vous livrer vers "
                + FormatteurHeure.formaterHumainCourt(proposition.avant().fin())
                + " ou vers "
                + FormatteurHeure.formaterHumainCourt(proposition.apres().fin())
                + " car nous avons déjà une commande à "
                + FormatteurHeure.formaterHumainCourt(FormatteurHeure.arrondirDemiHeure(reference))
                + ".";
    }

    /** Message de relance unique lorsque la reponse du client est floue. */
    public static String messageRelance(final PropositionCreneaux proposition) {
        return "Je vous recommande vraiment l'une de ces heures pour éviter un trajet "
                + "supplémentaire : vers "
                + FormatteurHeure.formaterHumainCourt(proposition.avant().fin())
                + " ou vers "
                + FormatteurHeure.formaterHumainCourt(proposition.apres().fin())
                + ". Si aucune ne vous convient, dites-le moi et je note votre horaire.";
    }
}
