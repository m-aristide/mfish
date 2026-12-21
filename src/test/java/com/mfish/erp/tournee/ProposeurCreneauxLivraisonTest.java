package com.mfish.erp.tournee;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ProposeurCreneauxLivraisonTest {

    @Test
    @DisplayName("doit_proposer_avant_et_apres_autour_de_la_reference")
    void doit_proposer_avant_et_apres_autour_de_la_reference() {
        final PropositionCreneaux proposition = ProposeurCreneauxLivraison.proposer(
                LocalTime.of(14, 0), 30, 30).orElseThrow();

        assertThat(proposition.avant())
                .isEqualTo(new Creneau(LocalTime.of(13, 0), LocalTime.of(13, 30)));
        assertThat(proposition.apres())
                .isEqualTo(new Creneau(LocalTime.of(14, 30), LocalTime.of(15, 0)));
    }

    @Test
    @DisplayName("doit_rejeter_les_arguments_invalides")
    void doit_rejeter_les_arguments_invalides() {
        assertThatThrownBy(() -> ProposeurCreneauxLivraison.proposer(null, 30, 30))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ProposeurCreneauxLivraison.proposer(LocalTime.of(14, 0), -1, 30))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ProposeurCreneauxLivraison.proposer(LocalTime.of(14, 0), 30, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("doit_faire_l_aller_retour_du_format_texte")
    void doit_faire_l_aller_retour_du_format_texte() {
        final Creneau creneau = new Creneau(LocalTime.of(13, 0), LocalTime.of(13, 30));

        assertThat(ProposeurCreneauxLivraison.analyserCreneau(
                ProposeurCreneauxLivraison.versTexte(creneau))).contains(creneau);
    }

    @Test
    @DisplayName("doit_ignorer_un_creneau_texte_dont_la_fin_precede_le_debut")
    void doit_ignorer_un_creneau_texte_dont_la_fin_precede_le_debut() {
        assertThat(ProposeurCreneauxLivraison.analyserCreneau("14:00-13:00")).isEmpty();
        assertThat(ProposeurCreneauxLivraison.analyserCreneau("23:30-00:30")).isEmpty();
        assertThat(ProposeurCreneauxLivraison.analyserCreneau(null)).isEmpty();
        assertThat(ProposeurCreneauxLivraison.analyserCreneau("13:00")).isEmpty();
    }

    @Test
    @DisplayName("doit_reconnaitre_le_creneau_contenant_une_heure")
    void doit_reconnaitre_le_creneau_contenant_une_heure() {
        final PropositionCreneaux proposition = ProposeurCreneauxLivraison.proposer(
                LocalTime.of(14, 0), 30, 30).orElseThrow();

        assertThat(ProposeurCreneauxLivraison.creneauContenant(proposition, LocalTime.of(13, 0)))
                .contains(proposition.avant());
        assertThat(ProposeurCreneauxLivraison.creneauContenant(proposition, LocalTime.of(14, 45)))
                .contains(proposition.apres());
        assertThat(ProposeurCreneauxLivraison.creneauContenant(proposition, LocalTime.of(16, 0)))
                .isEmpty();
    }

    @Test
    @DisplayName("doit_formuler_un_message_lisible_avec_les_heures_hautes")
    void doit_formuler_un_message_lisible_avec_les_heures_hautes() {
        final PropositionCreneaux proposition = ProposeurCreneauxLivraison.proposer(
                LocalTime.of(14, 0), 30, 30).orElseThrow();

        assertThat(ProposeurCreneauxLivraison.messageProposition(proposition, LocalTime.of(14, 0)))
                .isEqualTo("Nous pouvons vous livrer vers 13h30 ou vers 15h "
                        + "car nous avons déjà une commande à 14h.");
    }

    @Test
    @DisplayName("doit_arrondir_les_creneaux_a_la_demi_heure_la_plus_proche")
    void doit_arrondir_les_creneaux_a_la_demi_heure() {
        final PropositionCreneaux proposition = ProposeurCreneauxLivraison.proposer(
                LocalTime.of(8, 0), 23, 30).orElseThrow();

        assertThat(proposition.avant())
                .isEqualTo(new Creneau(LocalTime.of(7, 0), LocalTime.of(7, 30)));
        assertThat(proposition.apres())
                .isEqualTo(new Creneau(LocalTime.of(8, 30), LocalTime.of(9, 0)));
        assertThat(ProposeurCreneauxLivraison.messageProposition(proposition, LocalTime.of(8, 0)))
                .isEqualTo("Nous pouvons vous livrer vers 7h30 ou vers 9h "
                        + "car nous avons déjà une commande à 8h.");
    }

    @Test
    @DisplayName("doit_retourner_vide_quand_l_arrondi_traverse_minuit")
    void doit_retourner_vide_quand_l_arrondi_traverse_minuit() {
        // Reference 23h56, trajet 10 min : creneau avant [23h16 ; 23h46] arrondi a
        // [23h30 ; 00h00] -> la fin arrondie (00h00) precede le debut (23h30) : pas de creneau.
        assertThat(ProposeurCreneauxLivraison.proposer(LocalTime.of(23, 56), 10, 30)).isEmpty();
        // Reference 23h26, trajet 10 min : creneau apres [23h36 ; 00h06] arrondi a
        // [23h30 ; 00h00] -> memes bornes inversees : pas de creneau.
        assertThat(ProposeurCreneauxLivraison.proposer(LocalTime.of(23, 26), 10, 30)).isEmpty();
        // Reference 23h00, trajet 10 min : creneaux avant [22h20 ; 22h50] -> [22h30 ; 23h00]
        // et apres [23h10 ; 23h40] -> [23h00 ; 23h30] : representables, la proposition existe.
        final PropositionCreneaux proposition = ProposeurCreneauxLivraison
                .proposer(LocalTime.of(23, 0), 10, 30).orElseThrow();
        assertThat(proposition.avant())
                .isEqualTo(new Creneau(LocalTime.of(22, 30), LocalTime.of(23, 0)));
        assertThat(proposition.apres())
                .isEqualTo(new Creneau(LocalTime.of(23, 0), LocalTime.of(23, 30)));
        // Reference 23h30, trajet 10 min : creneau apres [23h40 ; 00h10] -> [23h30 ; 00h00],
        // la fin arrondie precede le debut : pas de proposition.
        assertThat(ProposeurCreneauxLivraison.proposer(LocalTime.of(23, 30), 10, 30)).isEmpty();
    }

    @Test
    @DisplayName("doit_formuler_une_relance_lisible")
    void doit_formuler_une_relance_lisible() {
        final PropositionCreneaux proposition = ProposeurCreneauxLivraison.proposer(
                LocalTime.of(8, 0), 23, 30).orElseThrow();

        assertThat(ProposeurCreneauxLivraison.messageRelance(proposition))
                .contains("vers 7h30 ou vers 9h");
    }
}
