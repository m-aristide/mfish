package com.mfish.erp.tournee;

import com.mfish.erp.commande.Commande;
import com.mfish.erp.commande.CommandeRepository;
import com.mfish.erp.commande.StatutCommande;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Optimisation de l'heure de livraison : trouve la commande deja enregistree la plus proche du
 * nouveau point de livraison (pour une date donnee), calcule le temps de trajet puis propose
 * deux creneaux permettant d'enchainer les livraisons sans tour supplementaire.
 */
@Service
@Transactional(readOnly = true)
public class OptimisationLivraisonService {

    private static final Logger LOG = LoggerFactory.getLogger(OptimisationLivraisonService.class);

    /** Duree d'un creneau de livraison propose au client (minutes). */
    public static final int DUREE_CRENEAU_MINUTES = 30;

    private final CommandeRepository commandeRepository;

    public OptimisationLivraisonService(final CommandeRepository commandeRepository) {
        this.commandeRepository = commandeRepository;
    }

    /**
     * Propose des creneaux optimises pour une nouvelle livraison.
     *
     * @param date         date de livraison visee
     * @param nouveauPoint coordonnees du quartier de la nouvelle livraison
     * @return proposition, ou vide s'il n'existe aucune commande exploitable ce jour-la, ou si
     *     les creneaux ne sont pas representables (reference proche de minuit, trajet aberrant)
     */
    public Optional<PropositionLivraison> proposer(final LocalDate date,
                                                   final Coordonnees nouveauPoint) {
        if (date == null || nouveauPoint == null) {
            return Optional.empty();
        }
        final List<Commande> commandes = commandeRepository.findByDateLivraisonSouhaitee(date)
                .stream()
                .filter(this::exploitable)
                .toList();
        final Optional<ReferenceLivraison> reference = plusProche(commandes, nouveauPoint);
        if (reference.isEmpty()) {
            return Optional.empty();
        }
        final long trajet = CalculateurTrajet.dureeMinutes(nouveauPoint,
                reference.get().coordonnees());
        final Optional<PropositionCreneaux> creneaux = ProposeurCreneauxLivraison.proposer(
                reference.get().heure(), trajet, DUREE_CRENEAU_MINUTES);
        if (creneaux.isEmpty()) {
            LOG.warn("Aucun creneau optimise calculable le {} (reference a {}, trajet {} min) : "
                    + "optimisation ignoree", date,
                    FormatteurHeure.formaterHumainCourt(reference.get().heure()), trajet);
            return Optional.empty();
        }
        return Optional.of(new PropositionLivraison(creneaux.get(),
                ProposeurCreneauxLivraison.messageProposition(creneaux.get(),
                        reference.get().heure())));
    }

    private boolean exploitable(final Commande commande) {
        final StatutCommande statut = commande.getStatut();
        return statut == StatutCommande.A_PLANIFIER
                || statut == StatutCommande.PLANIFIEE
                || statut == StatutCommande.EN_COURS;
    }

    private Optional<ReferenceLivraison> plusProche(final List<Commande> commandes,
                                                    final Coordonnees point) {
        return commandes.stream()
                .filter(commande -> commande.getHeureLivraisonSouhaitee() != null)
                .map(commande -> new Candidat(commande,
                        CalculateurTrajet.coordonnees(commande.getClient())))
                .filter(candidat -> candidat.coordonnees().isPresent())
                .min(Comparator.comparingDouble(candidat ->
                        DistanceHaversine.kilometres(point, candidat.coordonnees().get())))
                .map(candidat -> new ReferenceLivraison(candidat.coordonnees().get(),
                        candidat.commande().getHeureLivraisonSouhaitee()));
    }

    private record Candidat(Commande commande, Optional<Coordonnees> coordonnees) {
    }

    private record ReferenceLivraison(Coordonnees coordonnees, LocalTime heure) {
    }
}
