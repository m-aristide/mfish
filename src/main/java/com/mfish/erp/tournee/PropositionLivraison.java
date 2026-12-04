package com.mfish.erp.tournee;

/**
 * Resultat d'une optimisation de creneau : les deux creneaux proposes et le message
 * d'insistance pret a envoyer.
 */
public record PropositionLivraison(PropositionCreneaux creneaux, String texteProposition) {
}
