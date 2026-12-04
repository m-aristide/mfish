package com.mfish.erp.tournee;

import com.mfish.erp.client.Client;
import java.util.Optional;

/**
 * Calculateur de trajet : duree estimee (en minutes) entre deux points, a vitesse moyenne, et
 * resolution des coordonnees exploitables d'un client (coordonnees propres sinon celles de son
 * quartier).
 */
public final class CalculateurTrajet {

    /** Vitesse moyenne retenue (km/h), alignee sur {@code TourneeService}. */
    public static final double VITESSE_MOYENNE_KMH = 25.0;

    private CalculateurTrajet() {
    }

    /**
     * Duree de trajet estimee entre deux coordonnees, arrondie a la minute.
     */
    public static long dureeMinutes(final Coordonnees depart, final Coordonnees arrivee) {
        final double distanceKm = DistanceHaversine.kilometres(depart, arrivee);
        return Math.round(distanceKm / VITESSE_MOYENNE_KMH * 60.0);
    }

    /**
     * Coordonnees exploitables d'un client : ses coordonnees propres si presentes, sinon celles
     * de son quartier. Vide si aucune coordonnee n'est disponible.
     */
    public static Optional<Coordonnees> coordonnees(final Client client) {
        if (client.getLatitude() != null && client.getLongitude() != null) {
            return Optional.of(new Coordonnees(client.getLatitude(), client.getLongitude()));
        }
        if (client.getQuartier() != null
                && client.getQuartier().getLatitude() != null
                && client.getQuartier().getLongitude() != null) {
            return Optional.of(new Coordonnees(client.getQuartier().getLatitude(),
                    client.getQuartier().getLongitude()));
        }
        return Optional.empty();
    }
}
