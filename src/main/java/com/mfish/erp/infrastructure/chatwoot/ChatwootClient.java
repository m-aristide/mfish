package com.mfish.erp.infrastructure.chatwoot;

import com.mfish.erp.config.ChatwootProperties;
import com.mfish.erp.config.RetrySupport;
import com.mfish.erp.conversation.MessagingPort;
import com.mfish.erp.conversation.RegistreMessagesEmis;
import com.mfish.erp.produit.ImageProduit;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * Adaptateur Chatwoot : envoi de messages et etiquetage de conversations (API v1).
 * Timeout, retry, journalisation sans fuite de jeton.
 */
@Component
@ConditionalOnExpression(
        "'${app.simulateur.active:false}' == 'false' or '${app.simulateur.mode:LOCAL}' == 'CHATWOOT'")
public class ChatwootClient implements MessagingPort {

    private static final Logger LOG = LoggerFactory.getLogger(ChatwootClient.class);

    private final RestClient restClient;
    private final ChatwootProperties properties;
    private final RetrySupport retrySupport;
    private final RegistreMessagesEmis registreMessagesEmis;

    public ChatwootClient(final RestClient.Builder builder,
                          final ChatwootProperties properties,
                          final RetrySupport retrySupport,
                          final RegistreMessagesEmis registreMessagesEmis) {
        this.properties = properties;
        this.restClient = builder
                .baseUrl(properties.baseUrl())
                .requestFactory(requestFactory(properties))
                .defaultHeader("api_access_token", properties.apiToken())
                .build();
        this.retrySupport = retrySupport;
        this.registreMessagesEmis = registreMessagesEmis;
    }

    /**
     * Poste un message sortant dans la conversation Chatwoot. Le contenu est memorise avant
     * l'envoi : Chatwoot rediffuse ce message en webhook, qu'il ne faut pas confondre avec une
     * prise en main humaine (voir {@link RegistreMessagesEmis}).
     */
    @Override
    public void envoyerMessage(final String chatwootConversationId, final String contenu) {
        LOG.info("Envoi d'un message Chatwoot (conversation {})", chatwootConversationId);
        registreMessagesEmis.enregistrer(chatwootConversationId, contenu);
        try {
            retrySupport.executer(properties.retry(), () -> restClient.post()
                    .uri("/api/v1/accounts/{accountId}/conversations/{conversationId}/messages",
                            properties.accountId(), chatwootConversationId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("content", contenu, "message_type", "outgoing"))
                    .retrieve()
                    .toBodilessEntity());
        } catch (RuntimeException e) {
            registreMessagesEmis.oublier(chatwootConversationId, contenu);
            throw e;
        }
    }

    @Override
    public void envoyerImage(final String chatwootConversationId, final ImageProduit image,
                             final String legende) {
        LOG.info("Envoi d'une image Chatwoot (conversation {})", chatwootConversationId);
        registreMessagesEmis.enregistrer(chatwootConversationId, legende);
        try {
            retrySupport.executer(properties.retry(), () -> {
                final HttpHeaders enteteFichier = new HttpHeaders();
                enteteFichier.setContentType(MediaType.parseMediaType(image.typeMime()));
                final ByteArrayResource fichier = new ByteArrayResource(image.contenu()) {
                    @Override
                    public String getFilename() {
                        return image.nom();
                    }
                };
                final MultiValueMap<String, Object> corps = new LinkedMultiValueMap<>();
                corps.add("content", legende == null ? "" : legende);
                corps.add("message_type", "outgoing");
                corps.add("attachments[]", new HttpEntity<>(fichier, enteteFichier));
                restClient.post()
                        .uri("/api/v1/accounts/{accountId}/conversations/{conversationId}/messages",
                                properties.accountId(), chatwootConversationId)
                        .contentType(MediaType.MULTIPART_FORM_DATA)
                        .body(corps)
                        .retrieve()
                        .toBodilessEntity();
            });
        } catch (RuntimeException e) {
            registreMessagesEmis.oublier(chatwootConversationId, legende);
            throw e;
        }
    }

    @Override
    public void etiqueterConversation(final String chatwootConversationId, final String etiquette) {
        LOG.info("Etiquetage de la conversation Chatwoot {}", chatwootConversationId);
        retrySupport.executer(properties.retry(), () -> restClient.post()
                .uri("/api/v1/accounts/{accountId}/conversations/{conversationId}/labels",
                        properties.accountId(), chatwootConversationId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("labels", List.of(etiquette)))
                .retrieve()
                .toBodilessEntity());
    }

    private static SimpleClientHttpRequestFactory requestFactory(final ChatwootProperties props) {
        final SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.connectTimeout());
        factory.setReadTimeout(props.readTimeout());
        return factory;
    }
}
