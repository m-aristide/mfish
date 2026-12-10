package com.mfish.erp.ia;

import com.mfish.erp.quartier.Quartier;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Rapprochement d'un nom de quartier (donne par l'IA) vers la liste des quartiers de la
 * base. Retourne le quartier le plus probable ; si plusieurs correspondent, signale
 * l'ambiguite pour que la commande soit annotee.
 */
@Component
public class RapprochementQuartiers {

    /**
     * @param quartier quartier retenu (le premier en cas d'ambiguite)
     * @param ambigu   vrai si plusieurs quartiers correspondent
     */
    public record QuartierRapproche(Quartier quartier, boolean ambigu) {
    }

    /**
     * Rapproche un nom vers les quartiers actifs. Retourne vide si le nom est absent ou
     * si aucun quartier ne correspond.
     */
    public Optional<QuartierRapproche> rapprocher(final String nom, final List<Quartier> quartiers) {
        if (nom == null || nom.isBlank()) {
            return Optional.empty();
        }
        final String cible = SimilariteTexte.normaliser(nom);
        final List<Quartier> actifs = quartiers.stream().filter(Quartier::isActif).toList();

        final List<Quartier> exacts = actifs.stream()
                .filter(quartier -> SimilariteTexte.normaliser(quartier.getNom()).equals(cible))
                .toList();
        final List<Quartier> proches = actifs.stream()
                .filter(quartier -> SimilariteTexte.levenshtein(
                        SimilariteTexte.normaliser(quartier.getNom()), cible) <= 1)
                .toList();
        final List<Quartier> contenus = actifs.stream()
                .filter(quartier -> contientTousLesMots(
                        SimilariteTexte.normaliser(quartier.getNom()), cible))
                .toList();

        // Un quartier deja geolocalise prime toujours sur une variante sans coordonnees
        // (celle-ci est creee quand le geocodage est indisponible) : sans coordonnees,
        // l'optimisation des creneaux ne peut rien calculer.
        final Optional<QuartierRapproche> geolocalise = premierGeolocalise(exacts, proches, contenus);
        if (geolocalise.isPresent()) {
            return geolocalise;
        }
        if (!exacts.isEmpty()) {
            return Optional.of(new QuartierRapproche(exacts.get(0), exacts.size() > 1));
        }
        if (!proches.isEmpty()) {
            return Optional.of(new QuartierRapproche(proches.get(0), proches.size() > 1));
        }
        if (!contenus.isEmpty()) {
            return Optional.of(new QuartierRapproche(contenus.get(0), contenus.size() > 1));
        }
        return Optional.empty();
    }

    /**
     * Premier quartier geolocalise parmi les candidats, par priorite decroissante
     * (egalite stricte, puis faute de frappe, puis inclusion).
     */
    private static Optional<QuartierRapproche> premierGeolocalise(final List<Quartier> exacts,
                                                                  final List<Quartier> proches,
                                                                  final List<Quartier> contenus) {
        if (!exacts.isEmpty()) {
            final List<Quartier> geolocalises = geolocalises(exacts);
            if (!geolocalises.isEmpty()) {
                return Optional.of(new QuartierRapproche(geolocalises.get(0), exacts.size() > 1));
            }
        }
        if (!proches.isEmpty()) {
            final List<Quartier> geolocalises = geolocalises(proches);
            if (!geolocalises.isEmpty()) {
                return Optional.of(new QuartierRapproche(geolocalises.get(0), proches.size() > 1));
            }
        }
        if (!contenus.isEmpty()) {
            final List<Quartier> geolocalises = geolocalises(contenus);
            if (!geolocalises.isEmpty()) {
                return Optional.of(new QuartierRapproche(geolocalises.get(0), contenus.size() > 1));
            }
        }
        return Optional.empty();
    }

    private static List<Quartier> geolocalises(final List<Quartier> quartiers) {
        return quartiers.stream()
                .filter(quartier -> quartier.getLatitude() != null && quartier.getLongitude() != null)
                .toList();
    }

    private static boolean contientTousLesMots(final String nomQuartier, final String cible) {
        final Set<String> motsQuartier = mots(nomQuartier);
        final Set<String> motsCible = mots(cible);
        return !motsCible.isEmpty() && motsQuartier.containsAll(motsCible);
    }

    private static Set<String> mots(final String valeur) {
        return Arrays.stream(valeur.split("[^a-z0-9]+"))
                .filter(mot -> !mot.isBlank())
                .collect(Collectors.toSet());
    }
}