package com.mfish.erp.tournee;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FormatteurHeureTest {

    @Test
    @DisplayName("doit_analyser_les_formats_courants")
    void doit_analyser_les_formats_courants() {
        assertThat(FormatteurHeure.analyser("14h")).contains(LocalTime.of(14, 0));
        assertThat(FormatteurHeure.analyser("14h30")).contains(LocalTime.of(14, 30));
        assertThat(FormatteurHeure.analyser("14:30")).contains(LocalTime.of(14, 30));
        assertThat(FormatteurHeure.analyser("14")).contains(LocalTime.of(14, 0));
    }

    @Test
    @DisplayName("doit_retourner_vide_pour_une_valeur_absente_ou_invalide")
    void doit_retourner_vide_pour_une_valeur_absente_ou_invalide() {
        assertThat(FormatteurHeure.analyser(null)).isEmpty();
        assertThat(FormatteurHeure.analyser("  ")).isEmpty();
        assertThat(FormatteurHeure.analyser("demain")).isEmpty();
        assertThat(FormatteurHeure.analyser("25h")).isEmpty();
    }

    @Test
    @DisplayName("doit_formater_les_heures")
    void doit_formater_les_heures() {
        assertThat(FormatteurHeure.formater(LocalTime.of(14, 5))).isEqualTo("14:05");
        assertThat(FormatteurHeure.formaterHumain(LocalTime.of(13, 0))).isEqualTo("13h00");
        assertThat(FormatteurHeure.formaterHumain(LocalTime.of(14, 30))).isEqualTo("14h30");
    }

    @Test
    @DisplayName("doit_formater_les_heures_courtes_sans_les_minutes_nulles")
    void doit_formater_les_heures_courtes() {
        assertThat(FormatteurHeure.formaterHumainCourt(LocalTime.of(9, 0))).isEqualTo("9h");
        assertThat(FormatteurHeure.formaterHumainCourt(LocalTime.of(7, 30))).isEqualTo("7h30");
        assertThat(FormatteurHeure.formaterHumainCourt(LocalTime.of(8, 5))).isEqualTo("8h05");
    }

    @Test
    @DisplayName("doit_arrondir_a_la_demi_heure_la_plus_proche")
    void doit_arrondir_a_la_demi_heure() {
        assertThat(FormatteurHeure.arrondirDemiHeure(LocalTime.of(7, 7)))
                .isEqualTo(LocalTime.of(7, 0));
        assertThat(FormatteurHeure.arrondirDemiHeure(LocalTime.of(7, 37)))
                .isEqualTo(LocalTime.of(7, 30));
        assertThat(FormatteurHeure.arrondirDemiHeure(LocalTime.of(8, 23)))
                .isEqualTo(LocalTime.of(8, 30));
        assertThat(FormatteurHeure.arrondirDemiHeure(LocalTime.of(8, 53)))
                .isEqualTo(LocalTime.of(9, 0));
        assertThat(FormatteurHeure.arrondirDemiHeure(LocalTime.of(14, 30)))
                .isEqualTo(LocalTime.of(14, 30));
    }
}
