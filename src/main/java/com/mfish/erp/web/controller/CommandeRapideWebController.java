package com.mfish.erp.web.controller;

import com.mfish.erp.client.ClientService;
import com.mfish.erp.commande.CommandeInvalideException;
import com.mfish.erp.commande.CommandeRapideService;
import com.mfish.erp.commun.NotFoundException;
import com.mfish.erp.quartier.QuartierService;
import com.mfish.erp.web.FlashBuilder;
import com.mfish.erp.web.dto.CommandeRapideFormulaire;
import com.mfish.erp.web.dto.FlashMessage;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * Commande rapide, accessible sans authentification mais protegee par un code d'acces
 * fixe. Le formulaire permet de choisir ou creer un client et un quartier, d'enregistrer
 * la commande puis de recalculer la tournee du jour de livraison.
 */
@Controller
@RequestMapping("/commanderapide")
public class CommandeRapideWebController {

    private static final String ATTRIBUT_CODE_VALIDE = "commandeRapideCodeValide";
    private static final String CODE_ACCES = "123456";

    private final CommandeRapideService commandeRapideService;
    private final ClientService clientService;
    private final QuartierService quartierService;
    private final FlashBuilder flashBuilder;

    public CommandeRapideWebController(final CommandeRapideService commandeRapideService,
                                       final ClientService clientService,
                                       final QuartierService quartierService,
                                       final FlashBuilder flashBuilder) {
        this.commandeRapideService = commandeRapideService;
        this.clientService = clientService;
        this.quartierService = quartierService;
        this.flashBuilder = flashBuilder;
    }

    @GetMapping
    public String accueil(final HttpSession session) {
        return codeValide(session) ? "redirect:/commanderapide/formulaire" : "commanderapide/code";
    }

    @PostMapping("/code")
    public String verifierCode(@RequestParam(required = false) final String code,
                               final HttpSession session, final Model model) {
        if (CODE_ACCES.equals(code)) {
            session.setAttribute(ATTRIBUT_CODE_VALIDE, Boolean.TRUE);
            return "redirect:/commanderapide/formulaire";
        }
        model.addAttribute("erreurCode", true);
        return "commanderapide/code";
    }

    @GetMapping("/formulaire")
    public String formulaire(final HttpSession session, final Model model) {
        if (!codeValide(session)) {
            return "redirect:/commanderapide";
        }
        preparerFormulaire(model, null);
        return "commanderapide/formulaire";
    }

    @PostMapping("/formulaire")
    public String enregistrer(@Valid @ModelAttribute("formulaire") final CommandeRapideFormulaire formulaire,
                              final BindingResult bindingResult, final HttpSession session,
                              final Model model, final RedirectAttributes redirectAttributes) {
        if (!codeValide(session)) {
            return "redirect:/commanderapide";
        }
        if (bindingResult.hasErrors()) {
            preparerFormulaire(model, formulaire);
            return "commanderapide/formulaire";
        }
        try {
            commandeRapideService.enregistrer(formulaire);
            redirectAttributes.addFlashAttribute("flash",
                    flashBuilder.succes("flash.commandeRapideEnregistree"));
        } catch (CommandeInvalideException | NotFoundException exception) {
            redirectAttributes.addFlashAttribute("flash", FlashMessage.erreur(exception.getMessage()));
        }
        return "redirect:/commanderapide/formulaire";
    }

    private void preparerFormulaire(final Model model, final CommandeRapideFormulaire formulaire) {
        model.addAttribute("clients", clientService.lister());
        model.addAttribute("quartiers", quartierService.lister());
        if (formulaire != null) {
            model.addAttribute("formulaire", formulaire);
        } else if (!model.containsAttribute("formulaire")) {
            model.addAttribute("formulaire", formulaireParDefaut());
        }
    }

    private static CommandeRapideFormulaire formulaireParDefaut() {
        return new CommandeRapideFormulaire(null, null, null, null, null, null,
                null, null, null, 2500L, 1000L);
    }

    private static boolean codeValide(final HttpSession session) {
        return Boolean.TRUE.equals(session.getAttribute(ATTRIBUT_CODE_VALIDE));
    }
}
