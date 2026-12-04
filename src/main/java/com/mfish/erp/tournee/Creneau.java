package com.mfish.erp.tournee;

import java.time.LocalTime;

/**
 * Creneau horaire de livraison (debut et fin).
 */
public record Creneau(LocalTime debut, LocalTime fin) {

    public Creneau {
        if (debut == null || fin == null) {
            throw new IllegalArgumentException("Le creneau doit avoir un debut et une fin");
        }
        if (fin.isBefore(debut)) {
            throw new IllegalArgumentException("La fin du creneau ne peut pas preceder son debut");
        }
    }
}
