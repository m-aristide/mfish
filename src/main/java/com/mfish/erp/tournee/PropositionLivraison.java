package com.mfish.erp.tournee;

import java.util.Objects;

/**
 * Resultat d'une optimisation de creneau : les deux creneaux proposes et le message
 * d'insistance pret a envoyer.
 */
public record PropositionLivraison(PropositionCreneaux creneaux, String texteProposition) {

    public PropositionLivraison {
        Objects.requireNonNull(creneaux, "Les creneaux proposes sont obligatoires");
    }
}
