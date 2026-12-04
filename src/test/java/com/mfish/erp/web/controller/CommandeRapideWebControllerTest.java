package com.mfish.erp.web.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.mfish.erp.client.ClientService;
import com.mfish.erp.commande.CommandeRapideService;
import com.mfish.erp.quartier.QuartierService;
import com.mfish.erp.securite.JwtService;
import com.mfish.erp.web.FlashBuilder;
import com.mfish.erp.web.dto.CommandeRapideFormulaire;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CommandeRapideWebController.class)
@WithMockUser(roles = "ADMIN")
class CommandeRapideWebControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtService jwtService;
    @MockitoBean
    private CommandeRapideService commandeRapideService;
    @MockitoBean
    private ClientService clientService;
    @MockitoBean
    private QuartierService quartierService;
    @MockitoBean
    private FlashBuilder flashBuilder;

    @Test
    @DisplayName("affiche la page de code sans session")
    void affiche_page_code_sans_session() throws Exception {
        mockMvc.perform(get("/commanderapide"))
                .andExpect(status().isOk())
                .andExpect(view().name("commanderapide/code"));
    }

    @Test
    @DisplayName("ouvre le formulaire quand le code est valide")
    void ouvre_formulaire_quand_code_valide() throws Exception {
        given(clientService.lister()).willReturn(List.of());
        given(quartierService.lister()).willReturn(List.of());

        final MockHttpSession session = new MockHttpSession();
        mockMvc.perform(post("/commanderapide/code").session(session).with(csrf())
                        .param("code", "123456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/commanderapide/formulaire"));

        mockMvc.perform(get("/commanderapide/formulaire").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("commanderapide/formulaire"));
    }

    @Test
    @DisplayName("refuse un code incorrect")
    void refuse_code_incorrect() throws Exception {
        mockMvc.perform(post("/commanderapide/code").with(csrf()).param("code", "000000"))
                .andExpect(status().isOk())
                .andExpect(view().name("commanderapide/code"))
                .andExpect(model().attribute("erreurCode", true));
    }

    @Test
    @DisplayName("redirige vers le code si le formulaire est demande sans autorisation")
    void redirige_sans_autorisation() throws Exception {
        mockMvc.perform(get("/commanderapide/formulaire"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/commanderapide"));
    }

    @Test
    @DisplayName("enregistre la commande puis redirige")
    void enregistre_commande() throws Exception {
        final MockHttpSession session = new MockHttpSession();
        session.setAttribute("commandeRapideCodeValide", Boolean.TRUE);

        mockMvc.perform(post("/commanderapide/formulaire").session(session).with(csrf())
                        .param("clientId", "")
                        .param("clientNom", "Awa")
                        .param("clientTelephone", "+237690000001")
                        .param("quartierId", "")
                        .param("quartierNom", "Obobogo")
                        .param("dateLivraison", "2026-12-04")
                        .param("heureLivraison", "14:30")
                        .param("quantite", "3")
                        .param("prixUnitaire", "2500")
                        .param("prixLivraison", "1000"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/commanderapide/formulaire"));

        verify(commandeRapideService).enregistrer(any(CommandeRapideFormulaire.class));
    }
}
