package com.mfish.erp.whatsapp.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClientResponseException;

class WhatsAppErreurTraducteurTest {

    private final WhatsAppErreurTraducteur traducteur = new WhatsAppErreurTraducteur();

    @Test
    @DisplayName("doit_traduire_le_code_190_en_jeton_invalide")
    void doit_traduire_le_code_190_en_jeton_invalide() {
        assertThat(traduire(190)).isInstanceOf(WhatsAppTokenInvalideException.class);
    }

    @Test
    @DisplayName("doit_traduire_le_code_131030_en_destinataire_invalide")
    void doit_traduire_le_code_131030_en_destinataire_invalide() {
        assertThat(traduire(131030)).isInstanceOf(WhatsAppDestinataireInvalideException.class);
    }

    @Test
    @DisplayName("doit_traduire_le_code_131047_en_hors_fenetre")
    void doit_traduire_le_code_131047_en_hors_fenetre() {
        assertThat(traduire(131047)).isInstanceOf(WhatsAppHorsFenetreException.class);
    }

    @Test
    @DisplayName("doit_traduire_le_code_132000_en_template_non_approuve")
    void doit_traduire_le_code_132000_en_template_non_approuve() {
        assertThat(traduire(132000)).isInstanceOf(WhatsAppTemplateNonApprouveException.class);
    }

    @Test
    @DisplayName("doit_traduire_le_code_131026_en_limite_de_debit")
    void doit_traduire_le_code_131026_en_limite_de_debit() {
        assertThat(traduire(131026)).isInstanceOf(WhatsAppLimiteDebitException.class);
    }

    @Test
    @DisplayName("doit_traduire_le_code_131049_en_numero_non_joignable")
    void doit_traduire_le_code_131049_en_numero_non_joignable() {
        assertThat(traduire(131049)).isInstanceOf(WhatsAppNumeroNonJoignableException.class);
    }

    @Test
    @DisplayName("doit_retourner_une_exception_generique_pour_code_inconnu")
    void doit_retourner_une_exception_generique_pour_code_inconnu() {
        assertThat(traduire(999)).isInstanceOf(WhatsAppException.class);
    }

    @Test
    @DisplayName("doit_extraire_les_details_non_sensibles_d_une_erreur_meta")
    void doit_extraire_les_details_non_sensibles() {
        final RestClientResponseException e = reponse(400,
                "{\"error\":{\"message\":\"re-engagement\",\"code\":131047,"
                        + "\"error_subcode\":2494047,\"fbtrace_id\":\"AbCdEf123\"}}");

        assertThat(traducteur.details(e))
                .isEqualTo(new WhatsAppErreurTraducteur.ErreurMeta(400, 131047, 2494047,
                        "AbCdEf123"));
    }

    @Test
    @DisplayName("doit_retourner_des_details_vides_quand_le_corps_n_est_pas_exploitable")
    void doit_retourner_des_details_vides_quand_le_corps_n_est_pas_exploitable() {
        final RestClientResponseException html = reponse(502, "<html>Bad gateway</html>");
        final RestClientResponseException vide = reponse(401, "");
        final RestClientResponseException sansErreur = reponse(400, "{\"ok\":false}");

        assertThat(traducteur.details(html))
                .isEqualTo(new WhatsAppErreurTraducteur.ErreurMeta(502, -1, -1, null));
        assertThat(traducteur.details(vide))
                .isEqualTo(new WhatsAppErreurTraducteur.ErreurMeta(401, -1, -1, null));
        assertThat(traducteur.details(sansErreur))
                .isEqualTo(new WhatsAppErreurTraducteur.ErreurMeta(400, -1, -1, null));
    }

    @Test
    @DisplayName("doit_tolerer_un_sous_code_et_une_trace_absents")
    void doit_tolerer_un_sous_code_et_une_trace_absents() {
        final RestClientResponseException e = reponse(401,
                "{\"error\":{\"message\":\"expired\",\"code\":190}}");

        assertThat(traducteur.details(e))
                .isEqualTo(new WhatsAppErreurTraducteur.ErreurMeta(401, 190, -1, null));
    }

    private WhatsAppException traduire(final int code) {
        return traducteur.traduire(reponse(400,
                "{\"error\":{\"message\":\"erreur\",\"code\":" + code + "}}"));
    }

    private static RestClientResponseException reponse(final int statut, final String corps) {
        return new RestClientResponseException(
                "Bad Request", statut, "Bad Request", new HttpHeaders(),
                corps.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8);
    }
}
