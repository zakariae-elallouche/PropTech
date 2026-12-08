package ma.ensaj.proptech.service;

import jakarta.validation.*;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.mapper.AnnonceMapper;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import static ma.ensaj.proptech.testsupport.MetierFixtures.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnnonceServiceTest {
    private final UtilisateurCourant courant = mock(UtilisateurCourant.class);
    private final BienRepository biens = mock(BienRepository.class);
    private final AffectationAgentBienRepository affectations = mock(AffectationAgentBienRepository.class);
    private final AnnonceRepository annonces = mock(AnnonceRepository.class);
    private final AnnonceMapper mapper = new AnnonceMapper();
    private final ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
    private final AnnonceService service = new AnnonceService(courant, biens, affectations, annonces, mapper, factory.getValidator());
    private final Utilisateur agent = utilisateur(7L, "AGENT");
    private final Bien bien = bien();

    @BeforeEach void initialiser() {
        when(courant.exigerAgent()).thenReturn(agent);
        when(biens.findById(3L)).thenReturn(Optional.of(bien));
        when(affectations.existsByBien_IdAndAgent_IdAndActifTrue(3L, 7L)).thenReturn(true);
        when(annonces.save(any())).thenAnswer(i -> { Annonce a = i.getArgument(0); a.setId(42L); return a; });
    }
    @AfterEach void fermer() { factory.close(); }

    @Test void sauvegardeLeBrouillonAuNomDeLAgentAuthentifie() {
        var resultat = service.creerBrouillon(formulaire());
        assertEquals(42L, resultat.id()); assertEquals(StatutAnnonce.BROUILLON, resultat.statut());
        assertEquals(2, resultat.completude()); assertNull(resultat.loyer());
        verify(annonces).save(argThat(a -> a.getAgent() == agent && a.getBien() == bien));
    }
    @Test void conserveLeBrouillonCompletSansPublier() {
        var f = formulaire(); f.setLoyer(BigDecimal.TEN); f.setCharges(BigDecimal.ZERO);
        f.setConditions("Meublé"); f.setDateDisponibilite(LocalDate.of(2027, 1, 1));
        var resultat = service.creerBrouillon(f);
        assertEquals(6, resultat.completude()); assertEquals(StatutAnnonce.BROUILLON, resultat.statut());
    }
    @Test void refuseUnBienArchiveAvantSauvegarde() {
        bien.setActif(false);
        assertThrows(IllegalArgumentException.class, () -> service.creerBrouillon(formulaire()));
        verify(annonces, never()).save(any());
    }
    @Test void refuseUnBienNonAffecteMemeActif() {
        when(affectations.existsByBien_IdAndAgent_IdAndActifTrue(3L, 7L)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.creerBrouillon(formulaire()));
        verifyNoInteractions(biens); verify(annonces, never()).save(any());
    }
    @Test void refuseUnBienIntrouvable() {
        when(biens.findById(3L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.creerBrouillon(formulaire()));
    }
    @Test void refuseAgentNonAutoriseAvantTouteLectureMetier() {
        when(courant.exigerAgent()).thenThrow(new AccessDeniedException("refus"));
        assertThrows(AccessDeniedException.class, () -> service.creerBrouillon(formulaire()));
        assertThrows(AccessDeniedException.class, () -> service.listerMesBrouillons(0, 20));
        assertThrows(AccessDeniedException.class, () -> service.consulterMonBrouillon(42L));
        verifyNoInteractions(annonces, biens, affectations);
    }
    @ParameterizedTest @NullAndEmptySource @ValueSource(strings = {" ", "\t"})
    void refuseUnTitreSansTexte(String titre) {
        var f = formulaire(); f.setTitre(titre);
        assertThrows(ConstraintViolationException.class, () -> service.creerBrouillon(f));
        verify(annonces, never()).save(any());
    }
    @ParameterizedTest @ValueSource(strings = {"0", "-0.01", "10000000000", "0.001"})
    void refuseUnLoyerInvalideMemeHorsController(String valeur) {
        var f = formulaire(); f.setLoyer(new BigDecimal(valeur));
        assertThrows(ConstraintViolationException.class, () -> service.creerBrouillon(f));
    }
    @Test void refuseIdentifiantManquantEtChargesNegatives() {
        var f = formulaire(); f.setBienId(null);
        assertThrows(ConstraintViolationException.class, () -> service.creerBrouillon(f));
        f.setBienId(3L); f.setCharges(new BigDecimal("-0.01"));
        assertThrows(ConstraintViolationException.class, () -> service.creerBrouillon(f));
        assertThrows(IllegalArgumentException.class, () -> service.creerBrouillon(null));
    }
    @Test void modifieLaMemeAnnonceSansNouvelleInsertion() {
        var a = annonce(agent, bien);
        when(annonces.findPourModification(42L, 7L, StatutAnnonce.BROUILLON)).thenReturn(Optional.of(a));
        var f = formulaire(); f.setTitre("  Autre  "); f.setCharges(BigDecimal.ZERO);
        var resultat = service.modifierBrouillon(42L, f);
        assertEquals(42L, resultat.id()); assertEquals("Autre", a.getTitre());
        assertSame(agent, a.getAgent()); assertEquals(StatutAnnonce.BROUILLON, a.getStatut());
        verify(annonces, never()).save(any());
    }
    @Test void refuseModificationInvalideAvantDeToucherAuxChamps() {
        var a = annonce(agent, bien);
        when(annonces.findPourModification(42L, 7L, StatutAnnonce.BROUILLON)).thenReturn(Optional.of(a));
        var f = formulaire(); f.setTitre("Nouveau"); bien.setActif(false);
        assertThrows(IllegalArgumentException.class, () -> service.modifierBrouillon(42L, f));
        assertEquals("Studio", a.getTitre());
    }
    @Test void refuseLectureEtModificationApresRevocationDeLAffectation() {
        var a = annonce(agent, bien);
        when(annonces.findByIdAndAgent_IdAndStatut(42L, 7L, StatutAnnonce.BROUILLON)).thenReturn(Optional.of(a));
        when(annonces.findPourModification(42L, 7L, StatutAnnonce.BROUILLON)).thenReturn(Optional.of(a));
        when(affectations.existsByBien_IdAndAgent_IdAndActifTrue(3L, 7L)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.consulterMonBrouillon(42L));
        assertThrows(ResourceNotFoundException.class, () -> service.modifierBrouillon(42L, formulaire()));
    }
    @Test void filtreParCreateurEtStatut() {
        assertThrows(ResourceNotFoundException.class, () -> service.consulterMonBrouillon(42L));
        assertThrows(ResourceNotFoundException.class, () -> service.modifierBrouillon(42L, formulaire()));
        verify(annonces).findByIdAndAgent_IdAndStatut(42L, 7L, StatutAnnonce.BROUILLON);
        verify(annonces).findPourModification(42L, 7L, StatutAnnonce.BROUILLON);
    }
    @Test void listesUtilisentLesRequetesAutoriseesEtUnePaginationBornee() {
        when(annonces.findAutorisees(eq(7L), eq(StatutAnnonce.BROUILLON), any())).thenReturn(Page.empty());
        when(biens.findAutorises(eq(7L), any())).thenReturn(Page.empty());
        assertTrue(service.listerMesBrouillons(0, 20).isEmpty());
        assertTrue(service.listerBiensActifs(0, 20).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.listerMesBrouillons(-1, 20));
        assertThrows(IllegalArgumentException.class, () -> service.listerBiensActifs(0, 101));
    }
    private Annonce brouillonPret() {
        var a = annonce(agent, bien);
        a.setConditions("Location annuelle");
        a.setLoyer(BigDecimal.TEN);
        a.setCharges(BigDecimal.ZERO);
        a.setDateDisponibilite(LocalDate.of(2027, 1, 15));
        when(annonces.verrouillerAnnonce(42L, 7L)).thenReturn(Optional.of(a));
        when(annonces.verrouillerBien(3L)).thenReturn(Optional.of(bien));
        return a;
    }

    @Test void publieLaMemeAnnonceSousVerrouDuBien() {
        var a = brouillonPret();
        var reponse = service.publier(42L);
        assertEquals(42L, reponse.id());
        assertEquals(StatutAnnonce.PUBLIEE, a.getStatut());
        assertSame(agent, a.getAgent());
        var ordre = inOrder(annonces);
        ordre.verify(annonces).verrouillerBien(3L);
        ordre.verify(annonces).existsByBien_IdAndStatut(3L, StatutAnnonce.PUBLIEE);
        verify(annonces, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings={"titre","conditions","loyer","charges","date","surface","archive","indisponible","dejaPubliee"})
    void refuseLaPublicationEtConserveLeBrouillon(String cas) {
        var a = brouillonPret();
        switch (cas) {
            case "titre" -> a.setTitre(" ");
            case "conditions" -> a.setConditions(null);
            case "loyer" -> a.setLoyer(BigDecimal.ZERO);
            case "charges" -> a.setCharges(null);
            case "date" -> a.setDateDisponibilite(null);
            case "surface" -> bien.setSurface(BigDecimal.ZERO);
            case "archive" -> bien.setActif(false);
            case "indisponible" -> when(annonces.compterIndisponibilites(3L, a.getDateDisponibilite())).thenReturn(1L);
            case "dejaPubliee" -> when(annonces.existsByBien_IdAndStatut(3L, StatutAnnonce.PUBLIEE)).thenReturn(true);
        }
        assertThrows(ma.ensaj.proptech.exception.ConflitMetierException.class, () -> service.publier(42L));
        assertEquals(StatutAnnonce.BROUILLON, a.getStatut());
    }

    @Test void refusIndiqueTousLesChampsManquantsDuBrouillonMinimal() {
        var a = annonce(agent,bien);
        when(annonces.verrouillerAnnonce(42L,7L)).thenReturn(Optional.of(a));
        when(annonces.verrouillerBien(3L)).thenReturn(Optional.of(bien));
        var refus = assertThrows(ma.ensaj.proptech.exception.ConflitMetierException.class, () -> service.publier(42L));
        for (var champ : List.of("conditions", "loyer", "charges", "date de disponibilité"))
            assertTrue(refus.getMessage().contains(champ));
        assertFalse(refus.getMessage().contains("titre"));
        assertEquals(StatutAnnonce.BROUILLON, a.getStatut());
    }

    @Test void desactivationRefuseBrouillonEtConserveSonIdentifiant() {
        var a = brouillonPret();
        assertThrows(ma.ensaj.proptech.exception.ConflitMetierException.class, () -> service.desactiver(42L));
        assertEquals(StatutAnnonce.BROUILLON, a.getStatut());
        a.setStatut(StatutAnnonce.PUBLIEE);
        var resultat = service.desactiver(42L);
        assertEquals(42L, resultat.id());
        assertEquals(StatutAnnonce.DESACTIVEE, resultat.statut());
        verify(annonces, never()).save(any());
    }

    @Test void recontroleIgnoreUneAlerteDevenueObsolete() {
        var a = brouillonPret();
        a.setStatut(StatutAnnonce.PUBLIEE);
        when(annonces.verrouillerPourControle(42L)).thenReturn(Optional.of(a));
        service.desactiverSiIncompatible(42L);
        assertEquals(StatutAnnonce.PUBLIEE,a.getStatut());
        bien.setActif(false);
        service.desactiverSiIncompatible(42L);
        assertEquals(StatutAnnonce.DESACTIVEE,a.getStatut());
    }

    @Test void publicationInterditeSansAffectation() {
        brouillonPret();
        when(affectations.existsByBien_IdAndAgent_IdAndActifTrue(3L, 7L)).thenReturn(false);
        assertThrows(ResourceNotFoundException.class, () -> service.publier(42L));
        verify(annonces, never()).verrouillerBien(any());
    }

    @Test void compteIndependammentLesSixElementsValides() {
        var a = new Annonce(); assertEquals(0, mapper.calculerCompletude(a));
        a.setBien(bien); assertEquals(1, mapper.calculerCompletude(a));
        a.setTitre("Studio"); assertEquals(2, mapper.calculerCompletude(a));
        a.setConditions("Meublé"); assertEquals(3, mapper.calculerCompletude(a));
        a.setLoyer(BigDecimal.TEN); assertEquals(4, mapper.calculerCompletude(a));
        a.setCharges(BigDecimal.ZERO); assertEquals(5, mapper.calculerCompletude(a));
        a.setDateDisponibilite(LocalDate.now()); assertEquals(6, mapper.calculerCompletude(a));
        assertThrows(IllegalArgumentException.class, () -> mapper.calculerCompletude(null));
    }
}
