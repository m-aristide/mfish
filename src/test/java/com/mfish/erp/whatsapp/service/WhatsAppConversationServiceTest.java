package com.mfish.erp.whatsapp.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.mfish.erp.client.Client;
import com.mfish.erp.client.ClientRepository;
import com.mfish.erp.conversation.Conversation;
import com.mfish.erp.conversation.ConversationRepository;
import com.mfish.erp.conversation.HistoriqueConversation;
import com.mfish.erp.conversation.ModeConversation;
import com.mfish.erp.ia.OrchestrateurIa;
import com.mfish.erp.ia.ResultatIa;
import com.mfish.erp.produit.ImageProduit;
import com.mfish.erp.produit.ProduitImageService;
import com.mfish.erp.whatsapp.client.WhatsAppPort;
import com.mfish.erp.whatsapp.metrics.WhatsAppMetrics;
import com.mfish.erp.whatsapp.webhook.MessageEntrant;
import com.mfish.erp.whatsapp.webhook.TypeMessage;
import com.mfish.erp.whatsapp.webhook.WhatsAppMessageRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WhatsAppConversationServiceTest {

    private static final String TELEPHONE = "+2250700000001";

    @Mock
    private ClientRepository clientRepository;

    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private WhatsAppPort whatsAppPort;

    @Mock
    private OrchestrateurIa orchestrateurIa;

    @Mock
    private WhatsAppMessageRepository messageRepository;

    @Mock
    private WhatsAppMetrics metrics;

    private final Clock clock =
            Clock.fixed(Instant.parse("2026-11-01T00:00:00Z"), ZoneId.of("UTC"));

    private WhatsAppConversationService service() {
        return new WhatsAppConversationService(clientRepository, conversationRepository,
                whatsAppPort, orchestrateurIa, messageRepository,
                new HistoriqueConversation(messageRepository), metrics,
                new ProduitImageService(), clock);
    }

    private MessageEntrant entrant(final String wamid) {
        return new MessageEntrant(wamid, TELEPHONE, "Awa", TypeMessage.TEXTE, "Bonjour", null);
    }

    private Client clientExistant() {
        return new Client("Awa", TELEPHONE);
    }

    private Conversation conversation(final ModeConversation mode) {
        final Conversation conversation = new Conversation(null, mode);
        conversation.setTelephone(TELEPHONE);
        return conversation;
    }

    private void stubConversation(final Conversation conversation) {
        when(conversationRepository.findByTelephone(TELEPHONE))
                .thenReturn(Optional.of(conversation));
        when(conversationRepository.save(any(Conversation.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    private void stubHistorique() {
        when(messageRepository.findByTelephoneOrderByCreatedAtDesc(anyString(), any()))
                .thenReturn(List.of());
    }

    private void stubReponseIa(final Client client, final String reponse) {
        when(orchestrateurIa.traiter(eq(client), any(), anyList(), eq("Bonjour")))
                .thenReturn(new ResultatIa(reponse, false, false));
        when(whatsAppPort.envoyerTexte(TELEPHONE, reponse)).thenReturn("wamid-sortant");
    }

    @Test
    @DisplayName("doit_repondre_via_ia_en_mode_ia")
    void doit_repondre_via_ia_en_mode_ia() {
        final Client client = clientExistant();
        final Conversation conversation = conversation(ModeConversation.IA);
        when(clientRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.of(client));
        stubConversation(conversation);
        stubHistorique();
        stubReponseIa(client, "Bonjour Awa");

        service().traiter(entrant("wamid-entrant"));

        verify(whatsAppPort).marquerLu(TELEPHONE, "wamid-entrant");
        verify(whatsAppPort).envoyerTexte(TELEPHONE, "Bonjour Awa");
        verify(metrics, never()).incrementerEchecs();
        assertThat(conversation.getMode()).isEqualTo(ModeConversation.IA);
    }

    @Test
    @DisplayName("doit_repondre_meme_si_le_marquage_comme_lu_echoue")
    void doit_repondre_meme_si_le_marquage_comme_lu_echoue() {
        final Client client = clientExistant();
        final Conversation conversation = conversation(ModeConversation.IA);
        when(clientRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.of(client));
        stubConversation(conversation);
        stubHistorique();
        stubReponseIa(client, "Bonjour Awa");
        doThrow(new IllegalStateException("Meta indisponible"))
                .when(whatsAppPort).marquerLu(TELEPHONE, "wamid-entrant");

        service().traiter(entrant("wamid-entrant"));

        verify(whatsAppPort).envoyerTexte(TELEPHONE, "Bonjour Awa");
        verify(metrics, never()).incrementerEchecs();
        assertThat(conversation.getMode()).isEqualTo(ModeConversation.IA);
    }

    @Test
    @DisplayName("doit_ignorer_le_marquage_comme_lu_si_wamid_absent")
    void doit_ignorer_le_marquage_comme_lu_si_wamid_absent() {
        final Client client = clientExistant();
        final Conversation conversation = conversation(ModeConversation.IA);
        when(clientRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.of(client));
        stubConversation(conversation);
        stubHistorique();
        stubReponseIa(client, "Bonjour Awa");

        service().traiter(entrant(null));

        verify(whatsAppPort, never()).marquerLu(anyString(), any());
        verify(whatsAppPort).envoyerTexte(TELEPHONE, "Bonjour Awa");
        verify(metrics, never()).incrementerEchecs();
    }

    @Test
    @DisplayName("doit_escalader_en_mode_humain_si_l_ia_echoue")
    void doit_escalader_en_mode_humain_si_l_ia_echoue() {
        final Client client = clientExistant();
        final Conversation conversation = conversation(ModeConversation.IA);
        when(clientRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.of(client));
        stubConversation(conversation);
        stubHistorique();
        when(orchestrateurIa.traiter(eq(client), any(), anyList(), eq("Bonjour")))
                .thenThrow(new IllegalStateException("DeepSeek indisponible"));

        service().traiter(entrant("wamid-entrant"));

        verify(whatsAppPort, never()).envoyerTexte(anyString(), anyString());
        verify(metrics).incrementerEchecs();
        verify(conversationRepository, atLeastOnce()).save(conversation);
        assertThat(conversation.getMode()).isEqualTo(ModeConversation.HUMAIN);
    }

    @Test
    @DisplayName("doit_basculer_en_humain_sur_escalade_demandee_par_l_ia")
    void doit_basculer_en_humain_sur_escalade_demandee_par_l_ia() {
        final Client client = clientExistant();
        final Conversation conversation = conversation(ModeConversation.IA);
        when(clientRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.of(client));
        stubConversation(conversation);
        stubHistorique();
        final String reponse = "Je vous mets en relation avec un collegue.";
        when(orchestrateurIa.traiter(eq(client), any(), anyList(), eq("Bonjour")))
                .thenReturn(new ResultatIa(reponse, true, false));
        when(whatsAppPort.envoyerTexte(TELEPHONE, reponse)).thenReturn("wamid-sortant");

        service().traiter(entrant("wamid-entrant"));

        verify(whatsAppPort).envoyerTexte(TELEPHONE, reponse);
        verify(metrics, never()).incrementerEchecs();
        assertThat(conversation.getMode()).isEqualTo(ModeConversation.HUMAIN);
    }

    @Test
    @DisplayName("doit_rester_silencieux_en_mode_humain")
    void doit_rester_silencieux_en_mode_humain() {
        final Client client = clientExistant();
        final Conversation conversation = conversation(ModeConversation.HUMAIN);
        when(clientRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.of(client));
        stubConversation(conversation);

        service().traiter(entrant("wamid-entrant"));

        verify(whatsAppPort).marquerLu(TELEPHONE, "wamid-entrant");
        verify(whatsAppPort, never()).envoyerTexte(anyString(), anyString());
        verifyNoInteractions(orchestrateurIa, metrics);
        assertThat(conversation.getMode()).isEqualTo(ModeConversation.HUMAIN);
    }

    @Test
    @DisplayName("doit_creer_le_client_et_la_conversation_si_absents")
    void doit_creer_le_client_et_la_conversation_si_absents() {
        when(clientRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.empty());
        when(clientRepository.save(any(Client.class))).thenAnswer(inv -> inv.getArgument(0));
        when(conversationRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.empty());
        when(conversationRepository.save(any(Conversation.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        stubHistorique();
        when(orchestrateurIa.traiter(any(Client.class), any(), anyList(), eq("Bonjour")))
                .thenReturn(new ResultatIa("Bonjour Awa", false, false));
        when(whatsAppPort.envoyerTexte(TELEPHONE, "Bonjour Awa")).thenReturn("wamid-sortant");

        service().traiter(entrant("wamid-entrant"));

        verify(clientRepository).save(any(Client.class));
        verify(whatsAppPort).envoyerTexte(TELEPHONE, "Bonjour Awa");
    }

    @Test
    @DisplayName("doit_repondre_par_ia_sans_envoyer_si_client_non_contactable")
    void doit_repondre_par_ia_sans_envoyer_si_client_non_contactable() {
        final Client client = clientExistant();
        client.setContactable(false);
        final Conversation conversation = conversation(ModeConversation.IA);
        when(clientRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.of(client));
        stubConversation(conversation);
        stubHistorique();
        when(orchestrateurIa.traiter(eq(client), any(), anyList(), eq("Bonjour")))
                .thenReturn(new ResultatIa("Bonjour Awa", false, false));

        service().traiter(entrant("wamid-entrant"));

        verify(orchestrateurIa).traiter(eq(client), any(), anyList(), eq("Bonjour"));
        verify(whatsAppPort, never()).envoyerTexte(anyString(), anyString());
        verify(metrics, never()).incrementerEchecs();
    }

    @Test
    @DisplayName("doit_desinscrire_et_confirmer_sur_demande_d_opposition")
    void doit_desinscrire_et_confirmer_sur_demande_d_opposition() {
        final Client client = clientExistant();
        when(clientRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.of(client));
        when(clientRepository.save(any(Client.class))).thenAnswer(inv -> inv.getArgument(0));
        when(whatsAppPort.envoyerTexte(eq(TELEPHONE), anyString())).thenReturn("wamid-sortant");
        when(messageRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        service().traiter(new MessageEntrant("wamid-entrant", TELEPHONE, "Awa",
                TypeMessage.TEXTE, "STOP", null));

        verify(clientRepository).save(client);
        assertThat(client.isContactable()).isFalse();
        verify(whatsAppPort).envoyerTexte(eq(TELEPHONE), anyString());
        verifyNoInteractions(orchestrateurIa, conversationRepository, metrics);
    }

    @Test
    @DisplayName("envoie_l_image_d_accueil_au_premier_contact")
    void envoie_l_image_d_accueil_au_premier_contact() {
        when(clientRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.empty());
        when(clientRepository.save(any(Client.class))).thenAnswer(inv -> inv.getArgument(0));
        when(conversationRepository.findByTelephone(TELEPHONE)).thenReturn(Optional.empty());
        when(conversationRepository.save(any(Conversation.class))).thenAnswer(inv -> inv.getArgument(0));
        stubHistorique();
        when(orchestrateurIa.traiter(any(Client.class), any(), anyList(), eq("Bonjour")))
                .thenReturn(new ResultatIa("Bonjour Awa", false, false));
        when(whatsAppPort.envoyerTexte(TELEPHONE, "Bonjour Awa")).thenReturn("wamid-sortant");
        when(whatsAppPort.envoyerImage(eq(TELEPHONE), any(ImageProduit.class), isNull()))
                .thenReturn("wamid-image");

        service().traiter(entrant("wamid-entrant"));

        final ArgumentCaptor<ImageProduit> captor = ArgumentCaptor.forClass(ImageProduit.class);
        verify(whatsAppPort).envoyerImage(eq(TELEPHONE), captor.capture(), isNull());
        assertThat(captor.getValue().nom()).isEqualTo("poisson.jpg");
    }
}
