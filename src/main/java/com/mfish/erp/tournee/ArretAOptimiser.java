package com.mfish.erp.tournee;

import java.time.LocalTime;
import java.util.UUID;

/**
 * Arret a ordonnancer (commande, coordonnees, ordre par defaut du quartier et heure de livraison
 * souhaitee, eventuellement absente).
 */
public record ArretAOptimiser(UUID commandeId, Coordonnees coordonnees, int ordreQuartier,
                              LocalTime heureSouhaitee) {
}
