package com.mfish.erp.tournee;

/**
 * Deux creneaux proposes au client : un avant et un apres la livraison de reference.
 */
public record PropositionCreneaux(Creneau avant, Creneau apres) {
}
