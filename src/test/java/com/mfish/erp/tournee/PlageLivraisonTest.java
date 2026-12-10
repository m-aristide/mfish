package com.mfish.erp.tournee;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PlageLivraisonTest {

    @Test
    @DisplayName("classe l'heure selon la plage horaire")
    void classe_l_heure_selon_la_plage() {
        assertThat(PlageLivraison.de(LocalTime.of(8, 0))).isEqualTo(PlageLivraison.MATIN);
        assertThat(PlageLivraison.de(LocalTime.of(11, 59))).isEqualTo(PlageLivraison.MATIN);
        assertThat(PlageLivraison.de(LocalTime.of(12, 0))).isEqualTo(PlageLivraison.APRES_MIDI);
        assertThat(PlageLivraison.de(LocalTime.of(17, 59))).isEqualTo(PlageLivraison.APRES_MIDI);
        assertThat(PlageLivraison.de(LocalTime.of(18, 0))).isEqualTo(PlageLivraison.SOIR);
        assertThat(PlageLivraison.de(LocalTime.of(20, 0))).isEqualTo(PlageLivraison.SOIR);
    }

    @Test
    @DisplayName("classe une commande sans heure le matin")
    void classe_une_commande_sans_heure_le_matin() {
        assertThat(PlageLivraison.de(null)).isEqualTo(PlageLivraison.MATIN);
    }
}
