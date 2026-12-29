package com.mfish.erp.ia;

import com.mfish.erp.connaissance.ConnaissanceService;
import com.mfish.erp.conversation.EtatCommande;
import com.mfish.erp.conversation.EtatCommandeJson;
import com.mfish.erp.conversation.StatutPropositionLivraison;
import com.mfish.erp.infrastructure.routexl.RouteXlClient;
import com.mfish.erp.produit.Produit;
import com.mfish.erp.quartier.Quartier;
import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Construit le prompt systeme a partir de la base de connaissance (source unique des regles
 * metier), du catalogue, des quartiers desservis et de l'etat de la commande en cours. Limite
 * aussi le contexte aux N derniers messages.
 */
@Component
public class PromptBuilder {

    public static final int MAX_MESSAGES_CONTEXTE = 100;

    private final ConnaissanceService connaissanceService;

    private static final Logger LOG = LoggerFactory.getLogger(PromptBuilder.class);

    public PromptBuilder(final ConnaissanceService connaissanceService) {
        this.connaissanceService = connaissanceService;
    }

    public String construire(final List<Produit> produits,
                             final List<Quartier> quartiers,
                             final List<LocalDate> joursLivraison) {
        return construire(produits, quartiers, joursLivraison, EtatCommande.vide());
    }

    public String construire(final List<Produit> produits,
                             final List<Quartier> quartiers,
                             final List<LocalDate> joursLivraison,
                             final EtatCommande etat) {
        final EtatCommande etatConnu = etat == null ? EtatCommande.vide() : etat;
        final StringBuilder prompt = new StringBuilder();
        prompt.append(connaissanceService.contenuCourant()).append("\n\n");

        prompt.append("Catalogue (nom et prix en FCFA) :\n");
        for (final Produit produit : produits) {
            prompt.append("- ").append(produit.getNom()).append(" : ").append(produit.getPrix()).append('\n');
        }

        prompt.append("\nQuartiers connus (a titre indicatif) :\n");
        for (final Quartier quartier : quartiers) {
            prompt.append("- ").append(quartier.getNom()).append('\n');
        }
        prompt.append("\nJours de livraison : ").append(joursLivraison).append("\n");
        if (!joursLivraison.isEmpty()) {
            final LocalDate aujourdhui = joursLivraison.get(0);
            prompt.append("Date de reference (fuseau de Yaounde) : aujourd'hui = ").append(aujourdhui)
                    .append(", demain = ").append(aujourdhui.plusDays(1))
                    .append(", apres-demain = ").append(aujourdhui.plusDays(2))
                    .append(". Utilise ces dates pour interpreter « demain », « aujourd'hui » ou ")
                    .append("« apres-demain » : ne calcule jamais une date sans cette reference.\n");
        }
        prompt.append('\n');

        prompt.append("Reponds UNIQUEMENT avec un objet JSON strict, sans texte autour, de cette forme :\n")
                .append("{\"reponse\":\"texte\",\"intention\":\"commande|question|modification|annulation|autre\",")
                .append("\"commande\":{\"produits\":[{\"nom\":\"...\",\"quantite\":1}],")
                .append("\"quartier\":\"...|null\",\"adresse\":\"...|null\",\"dateSouhaitee\":\"YYYY-MM-DD|null\",")
                .append("\"heureSouhaitee\":\"...|null\",\"complet\":false},\"escalade\":false}\n")
                .append("Le prix est toujours lu en base, ne l'invente jamais. ")
                .append("complet vaut true uniquement quand toutes les informations necessaires sont connues ")
                .append("ET que le client a confirme explicitement la commande ; tant que ce n'est pas le cas, ")
                .append("laisse complet a false et continue la discussion (demande les informations manquantes ")
                .append("ou la confirmation). L'adresse precise est optionnelle : si le client donne ")
                .append("un quartier sans adresse, mets adresse a null. ")
                .append("Met escalade a true si tu ne peux pas traiter la demande ou si le client reclame.");

        prompt.append('\n');

        prompt.append("Etat de la commande en cours (JSON) : ")
                .append(EtatCommandeJson.versJson(etatConnu)).append('\n');
        prompt.append("Informations deja collectees : ")
                .append(etatConnu.resume().isBlank() ? "aucune" : etatConnu.resume()).append('\n');
        prompt.append("Informations encore manquantes : ")
                .append(etatConnu.champsManquants().isEmpty()
                        ? "aucune"
                        : String.join(", ", etatConnu.champsManquants()))
                .append('\n');
        final boolean creneauxComplets = etatConnu.propositionAvant() != null
                && etatConnu.propositionApres() != null;
        final boolean hasCreneaux = etatConnu.statutProposition()
                == StatutPropositionLivraison.PROPOSEE && creneauxComplets;
        if (etatConnu.statutProposition() == StatutPropositionLivraison.PROPOSEE
                && !creneauxComplets) {
            LOG.warn("Etat de commande incoherent : proposition marquee PROPOSEE mais creneaux "
                    + "incomplets (avant={}, apres={}) : aucun creneau injecte dans le prompt",
                    etatConnu.propositionAvant(), etatConnu.propositionApres());
        } else {
            LOG.debug("Creneaux de livraison du prompt : statut={}, hasCreneaux={}, avant={}, "
                    + "apres={}", etatConnu.statutProposition(), hasCreneaux,
                    etatConnu.propositionAvant(), etatConnu.propositionApres());
        }
        if (hasCreneaux) {
            prompt.append("Creneaux de livraison optimises proposes au client : ")
                    .append(etatConnu.propositionAvant())
                    .append(" ou ").append(etatConnu.propositionApres())
                    .append(". Insiste poliment pour l'un de ces creneaux ; si le client refuse ")
                    .append("clairement, accepte son horaire et enregistre la commande.\n");
        }
        return prompt.toString();
    }


    public List<String> limiterContexte(final List<String> messages) {
        if (messages.size() <= MAX_MESSAGES_CONTEXTE) {
            return messages;
        }
        return messages.subList(messages.size() - MAX_MESSAGES_CONTEXTE, messages.size());
    }
}
