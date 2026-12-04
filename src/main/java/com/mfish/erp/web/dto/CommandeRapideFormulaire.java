package com.mfish.erp.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDate;
import java.time.LocalTime;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * Formulaire de la commande rapide (interface sans authentification).
 * Les identifiants client/quartier restent des chaines : une valeur vide signifie
 * « nouveau client » / « nouveau quartier », rempli via les champs libres associes.
 */
public record CommandeRapideFormulaire(
        String clientId,
        String clientNom,
        String clientTelephone,
        String clientAdresse,
        String quartierId,
        String quartierNom,
        @NotNull(message = "validation.obligatoire")
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
        LocalDate dateLivraison,
        @NotNull(message = "validation.obligatoire")
        @DateTimeFormat(iso = DateTimeFormat.ISO.TIME)
        LocalTime heureLivraison,
        @NotNull(message = "validation.obligatoire")
        @Positive(message = "validation.positif")
        Integer quantite,
        @NotNull(message = "validation.obligatoire")
        @PositiveOrZero(message = "validation.positifOuZero")
        Long prixUnitaire,
        @NotNull(message = "validation.obligatoire")
        @PositiveOrZero(message = "validation.positifOuZero")
        Long prixLivraison) {
}
