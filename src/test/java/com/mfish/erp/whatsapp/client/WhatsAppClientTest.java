package com.mfish.erp.whatsapp.client;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.mfish.erp.config.RetryProperties;
import com.mfish.erp.produit.ImageProduit;
import com.mfish.erp.whatsapp.config.WhatsAppProperties;
import com.mfish.erp.whatsapp.metrics.WhatsAppMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

class WhatsAppClientTest {

    private static final String CHEMIN = "/v21.0/123456789/messages";

    private WireMockServer server;
    private WhatsAppClient client;

    @BeforeEach
    void demarrer() {
        server = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        server.start();
        client = client(Duration.ofSeconds(2));
    }

    @AfterEach
    void arreter() {
        server.stop();
    }

    @Test
    @DisplayName("doit_envoyer_un_texte_et_retourner_le_wamid")
    void doit_envoyer_un_texte_et_retourner_le_wamid() {
        server.stubFor(post(urlEqualTo(CHEMIN))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"messages\":[{\"id\":\"wamid.1\"}]}")));

        assertThat(client.envoyerTexte("+2250700000001", "bonjour")).isEqualTo("wamid.1");
    }

    @Test
    @DisplayName("doit_televerser_et_envoyer_une_image")
    void doit_televerser_et_envoyer_une_image() {
        server.stubFor(post(urlEqualTo("/v21.0/123456789/media"))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"id\":\"media-id-1\"}")));
        server.stubFor(post(urlEqualTo(CHEMIN))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"messages\":[{\"id\":\"wamid.image\"}]}")));
        final ImageProduit image = new ImageProduit("poisson.jpg", "/produit/poisson.jpg",
                new byte[]{1, 2, 3}, "image/jpeg");

        assertThat(client.envoyerImage("+2250700000001", image, null)).isEqualTo("wamid.image");
        server.verify(postRequestedFor(urlEqualTo("/v21.0/123456789/media")));
        server.verify(postRequestedFor(urlEqualTo(CHEMIN)));
    }

    @Test
    @DisplayName("doit_traduire_une_erreur_401_en_jeton_invalide_sans_retry")
    void doit_traduire_une_erreur_401_en_jeton_invalide_sans_retry() {
        server.stubFor(post(urlEqualTo(CHEMIN))
                .willReturn(aResponse().withStatus(401)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":{\"message\":\"expired\",\"code\":190}}")));

        assertThatThrownBy(() -> client.envoyerTexte("+2250700000001", "bonjour"))
                .isInstanceOf(WhatsAppTokenInvalideException.class);
        server.verify(1, postRequestedFor(urlEqualTo(CHEMIN)));
    }

    @Test
    @DisplayName("doit_traduire_une_erreur_400_en_hors_fenetre_sans_retry")
    void doit_traduire_une_erreur_400_en_hors_fenetre_sans_retry() {
        server.stubFor(post(urlEqualTo(CHEMIN))
                .willReturn(aResponse().withStatus(400)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":{\"message\":\"re-engagement\",\"code\":131047}}")));

        assertThatThrownBy(() -> client.envoyerTexte("+2250700000001", "bonjour"))
                .isInstanceOf(WhatsAppHorsFenetreException.class);
        server.verify(1, postRequestedFor(urlEqualTo(CHEMIN)));
    }

    @Test
    @DisplayName("doit_retenter_sur_429_puis_reussir")
    void doit_retenter_sur_429_puis_reussir() {
        server.stubFor(post(urlEqualTo(CHEMIN))
                .inScenario("retry429")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(429).withHeader("Retry-After", "0"))
                .willSetStateTo("second"));
        server.stubFor(post(urlEqualTo(CHEMIN))
                .inScenario("retry429")
                .whenScenarioStateIs("second")
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"messages\":[{\"id\":\"wamid.429\"}]}")));

        assertThat(client.envoyerTexte("+2250700000001", "bonjour")).isEqualTo("wamid.429");
        server.verify(2, postRequestedFor(urlEqualTo(CHEMIN)));
    }

    @Test
    @DisplayName("doit_retenter_sur_5xx_puis_reussir")
    void doit_retenter_sur_5xx_puis_reussir() {
        server.stubFor(post(urlEqualTo(CHEMIN))
                .inScenario("retry5xx")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(aResponse().withStatus(500))
                .willSetStateTo("second"));
        server.stubFor(post(urlEqualTo(CHEMIN))
                .inScenario("retry5xx")
                .whenScenarioStateIs("second")
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"messages\":[{\"id\":\"wamid.500\"}]}")));

        assertThat(client.envoyerTexte("+2250700000001", "bonjour")).isEqualTo("wamid.500");
        server.verify(2, postRequestedFor(urlEqualTo(CHEMIN)));
    }

    @Test
    @DisplayName("doit_abandonner_apres_epuisement_des_tentatives_sur_5xx")
    void doit_abandonner_apres_epuisement_des_tentatives_sur_5xx() {
        server.stubFor(post(urlEqualTo(CHEMIN)).willReturn(aResponse().withStatus(503)));

        assertThatThrownBy(() -> client.envoyerTexte("+2250700000001", "bonjour"))
                .isInstanceOf(WhatsAppException.class);
        server.verify(2, postRequestedFor(urlEqualTo(CHEMIN)));
    }

    @Test
    @DisplayName("doit_lever_une_exception_sur_timeout")
    void doit_lever_une_exception_sur_timeout() {
        final WhatsAppClient clientTimeout = client(Duration.ofMillis(200));
        server.stubFor(post(urlEqualTo(CHEMIN))
                .willReturn(aResponse().withStatus(200).withFixedDelay(1500)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"messages\":[{\"id\":\"tard\"}]}")));

        assertThatThrownBy(() -> clientTimeout.envoyerTexte("+2250700000001", "bonjour"))
                .isInstanceOf(WhatsAppException.class);
    }

    @Test
    @DisplayName("doit_envoyer_un_template_avec_variables")
    void doit_envoyer_un_template_avec_variables() {
        server.stubFor(post(urlEqualTo(CHEMIN))
                .willReturn(aResponse().withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"messages\":[{\"id\":\"wamid.tpl\"}]}")));

        assertThat(client.envoyerTemplate("+2250700000001", "confirmation_commande", "fr",
                List.of("123", "18h"))).isEqualTo("wamid.tpl");
    }

    @Test
    @DisplayName("doit_journaliser_le_rejet_sans_exposer_le_jeton_ni_le_corps")
    void doit_journaliser_le_rejet_sans_exposer_le_jeton_ni_le_corps() {
        server.stubFor(post(urlEqualTo(CHEMIN))
                .willReturn(aResponse().withStatus(400)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":{\"message\":\"rejet-secret-marker\","
                                + "\"code\":131047,\"error_subcode\":2494047,"
                                + "\"fbtrace_id\":\"AbCdEf123\"}}")));
        final Logger logger = (Logger)
                LoggerFactory.getLogger(WhatsAppClient.class);
        final ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertThatThrownBy(() -> client.envoyerTexte("+2250700000001", "bonjour"))
                    .isInstanceOf(WhatsAppHorsFenetreException.class);
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list)
                .isNotEmpty()
                .allSatisfy(evenement -> assertThat(evenement.getFormattedMessage())
                        .contains("HTTP 400", "code=131047", "sous-code=2494047",
                                "fbtrace=AbCdEf123")
                        .doesNotContain("test-token", "rejet-secret-marker"));
    }

    @Test
    @DisplayName("doit_journaliser_le_rejet_401_avec_les_seuls_details_disponibles")
    void doit_journaliser_le_rejet_401_avec_les_seuls_details_disponibles() {
        // Le corps d'une reponse HTTP 401 n'est pas relisible via HttpURLConnection : le WARN
        // doit rester exploitable (statut HTTP) sans jamais exposer le jeton ni le corps.
        server.stubFor(post(urlEqualTo(CHEMIN))
                .willReturn(aResponse().withStatus(401)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":{\"message\":\"rejet-secret-marker\","
                                + "\"code\":190,\"error_subcode\":463,"
                                + "\"fbtrace_id\":\"AbCdEf123\"}}")));
        final Logger logger = (Logger)
                LoggerFactory.getLogger(WhatsAppClient.class);
        final ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertThatThrownBy(() -> client.envoyerTexte("+2250700000001", "bonjour"))
                    .isInstanceOf(WhatsAppTokenInvalideException.class);
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list)
                .isNotEmpty()
                .allSatisfy(evenement -> assertThat(evenement.getFormattedMessage())
                        .contains("HTTP 401", "code=", "sous-code=", "fbtrace=")
                        .doesNotContain("test-token", "rejet-secret-marker"));
    }

    private WhatsAppClient client(final Duration readTimeout) {
        final WhatsAppProperties props = new WhatsAppProperties(
                true, "test-token", "123456789", "987654321", "test-app-secret",
                "test-verify-token", "v21.0", "http://localhost:" + server.port(),
                "+2250700000001", 1048576, Duration.ofSeconds(1), readTimeout,
                new RetryProperties(2, Duration.ofMillis(1), 2.0, Duration.ofMillis(2)));
        final SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(1));
        requestFactory.setReadTimeout(readTimeout);
        final RestClient restClient = RestClient.builder()
                .baseUrl("http://localhost:" + server.port())
                .requestFactory(requestFactory)
                .build();
        final WhatsAppMetrics metrics = new WhatsAppMetrics(new SimpleMeterRegistry());
        return new WhatsAppClient(restClient, props, new WhatsAppErreurTraducteur(), metrics);
    }
}
