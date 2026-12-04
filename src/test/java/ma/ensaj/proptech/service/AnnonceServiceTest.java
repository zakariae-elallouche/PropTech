package ma.ensaj.proptech.service;

import jakarta.servlet.http.HttpSession;
import ma.ensaj.proptech.entites.Annonce;
import ma.ensaj.proptech.entites.Role;
import ma.ensaj.proptech.repository.AnnonceRepository;
import ma.ensaj.proptech.entites.Bien;
import ma.ensaj.proptech.entites.Utilisateur;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnnonceServiceTest {

    private final BienService biens = mock(BienService.class);
    private final UtilisateurService utilisateurs = mock(UtilisateurService.class);
    private final AnnonceRepository annonces = mock(AnnonceRepository.class);
    private final AnnonceService service = new AnnonceService(biens, utilisateurs, annonces);
    private final HttpSession session = mock(HttpSession.class);
    private final Bien bien = new Bien();
    private final Utilisateur createur = new Utilisateur();

    private void simulerReferencesActives() {
        bien.setActif(true);
        createur.setActif(true);
        when(biens.findById(1L)).thenReturn(bien);
        when(utilisateurs.findById(2L)).thenReturn(createur);
    }

    private void connecterAgent() {
        simulerReferencesActives();
        createur.setId(2L);
        Role role = new Role();
        role.setNom("AGENT");
        createur.setRole(role);
        when(session.getAttribute("utilisateurId")).thenReturn(2L);
    }

    @Test
    void modifieLesSixChampsDeLaMemeAnnonceSansInsertion() {
        connecterAgent();
        Annonce existante = new Annonce();
        existante.setId(12L);
        existante.setAgent(createur);
        existante.setBien(new Bien());
        when(annonces.findPourModificationByIdAndAgent_IdAndStatut(12L, 2L, "BROUILLON"))
                .thenReturn(Optional.of(existante));
        LocalDate date = LocalDate.of(2027, 1, 2);
        Annonce resultat = service.modifierBrouillon(session, 12L, 1L, "  Studio  ", "Meublé",
                BigDecimal.TEN, BigDecimal.ZERO, date);
        assertSame(existante, resultat);
        assertEquals(12L, resultat.getId());
        assertSame(createur, resultat.getAgent());
        assertSame(bien, resultat.getBien());
        assertEquals("Studio", resultat.getTitre());
        assertEquals("Meublé", resultat.getConditions());
        assertEquals(BigDecimal.TEN, resultat.getLoyer());
        assertEquals(BigDecimal.ZERO, resultat.getCharges());
        assertEquals(date, resultat.getDateDisponibilite());
        assertEquals(6, service.calculerCompletude(resultat));
        assertEquals("BROUILLON", resultat.getStatut());
        service.modifierBrouillon(session, 12L, 1L, "Studio", null, null, null, null);
        assertEquals(2, service.calculerCompletude(resultat));
        verify(annonces, never()).save(any());
    }

    @Test
    void refuseUneModificationInvalideAvantDeToucherAuxChamps() {
        connecterAgent();
        Annonce existante = new Annonce();
        existante.setTitre("Ancien titre");
        when(annonces.findPourModificationByIdAndAgent_IdAndStatut(12L, 2L, "BROUILLON"))
                .thenReturn(Optional.of(existante));
        bien.setActif(false);
        assertThrows(IllegalArgumentException.class, () ->
                service.modifierBrouillon(session, 12L, 1L, "Autre", null, null, null, null));
        assertEquals("Ancien titre", existante.getTitre());
        assertNull(existante.getBien());
    }

    @Test
    void listeTousLesBiensActifs() {
        connecterAgent();
        Bien archive = new Bien();
        archive.setActif(false);
        when(biens.findAll()).thenReturn(List.of(archive, bien));
        assertEquals(List.of(bien), service.listerBiensActifs(session));
    }

    @Test
    void sauvegardeLeBrouillonAuNomDeLAgentEnSession() {
        connecterAgent();
        when(annonces.save(any(Annonce.class))).thenAnswer(invocation -> invocation.getArgument(0));
        Annonce resultat = service.creerBrouillon(session, 1L, "Studio", null, null, BigDecimal.ZERO, null);
        verify(annonces).save(resultat);
        assertSame(createur, resultat.getAgent());
        assertSame(bien, resultat.getBien());
        assertEquals("BROUILLON", resultat.getStatut());
    }

    @Test
    void refuseUnBienArchiveEtUnTitreVideAvantSauvegarde() {
        connecterAgent();
        assertThrows(IllegalArgumentException.class,
                () -> service.creerBrouillon(session, 1L, "  ", null, null, null, null));
        bien.setActif(false);
        assertThrows(IllegalArgumentException.class,
                () -> service.creerBrouillon(session, 1L, "Studio", null, null, null, null));
        verifyNoInteractions(annonces);
    }

    @Test
    void refuseLesOperationsSansSessionSansRoleOuApresDesactivation() {
        assertThrows(SecurityException.class, () -> service.listerBiensActifs(null));
        assertThrows(SecurityException.class,
                () -> service.creerBrouillon(session, 1L, "Studio", null, null, null, null));
        connecterAgent();
        createur.setActif(false);
        assertThrows(SecurityException.class,
                () -> service.creerBrouillon(session, 1L, "Studio", null, null, null, null));
        assertThrows(SecurityException.class, () -> service.consulterMonBrouillon(session, 10L));
        createur.setActif(true);
        createur.getRole().setNom("CANDIDAT");
        assertThrows(SecurityException.class, () -> service.listerMesBrouillons(session));
        assertThrows(SecurityException.class,
                () -> service.creerBrouillon(session, 1L, "Studio", null, null, null, null));
        verifyNoInteractions(annonces);
    }

    @Test
    void refuseUnCompteSansRole() {
        connecterAgent();
        createur.setRole(null);
        assertThrows(SecurityException.class,
                () -> service.creerBrouillon(session, 1L, "Studio", null, null, null, null));
        verifyNoInteractions(annonces);
    }

    @Test
    void utiliseLeRoleActuelMemeSiLaSessionIndiqueEncoreAgent() {
        connecterAgent();
        when(session.getAttribute("role")).thenReturn("AGENT");
        Role nouveauRole = new Role();
        nouveauRole.setNom("CANDIDAT");
        createur.setRole(nouveauRole);
        assertThrows(SecurityException.class, () -> service.listerMesBrouillons(session));
        verifyNoInteractions(annonces);
    }

    @Test
    void filtreLaListeEtLaFicheParCreateurEtStatut() {
        connecterAgent();
        Annonce privee = new Annonce();
        when(annonces.findByAgent_IdAndStatutOrderByIdDesc(2L, "BROUILLON")).thenReturn(List.of(privee));
        when(annonces.findByIdAndAgent_IdAndStatut(10L, 2L, "BROUILLON")).thenReturn(Optional.of(privee));
        assertEquals(List.of(privee), service.listerMesBrouillons(session));
        assertSame(privee, service.consulterMonBrouillon(session, 10L));

        Utilisateur autreAgent = new Utilisateur();
        autreAgent.setId(3L);
        autreAgent.setActif(true);
        autreAgent.setRole(createur.getRole());
        when(session.getAttribute("utilisateurId")).thenReturn(3L);
        when(utilisateurs.findById(3L)).thenReturn(autreAgent);
        assertTrue(service.listerMesBrouillons(session).isEmpty());
        assertThrows(NoSuchElementException.class, () -> service.consulterMonBrouillon(session, 10L));
        verify(annonces).findByIdAndAgent_IdAndStatut(10L, 3L, "BROUILLON");
    }

    @Test
    void prepareUnBrouillonMinimalAvecUnBienActifSansConsulterLesPeriodesBloquees() {
        simulerReferencesActives();
        Annonce annonce = service.preparerBrouillon(1L, 2L, "  Studio  ", null, null, null, null);

        assertNull(annonce.getId());
        assertSame(bien, annonce.getBien());
        assertSame(createur, annonce.getAgent());
        assertEquals("Studio", annonce.getTitre());
        assertNull(annonce.getConditions());
        assertNull(annonce.getLoyer());
        assertNull(annonce.getCharges());
        assertNull(annonce.getDateDisponibilite());
        assertEquals("BROUILLON", annonce.getStatut());
        assertEquals(2, service.calculerCompletude(annonce));
        verify(biens).findById(1L);
        verify(utilisateurs).findById(2L);
        verifyNoMoreInteractions(biens, utilisateurs);
    }

    @Test
    void conserveLeStatutBrouillonAvecSixChampsValidesEtZeroCharge() {
        simulerReferencesActives();
        LocalDate date = LocalDate.of(2027, 1, 1);
        BigDecimal loyer = new BigDecimal("3500.50");
        Annonce annonce = service.preparerBrouillon(1L, 2L, "Studio", "Meublé", loyer, BigDecimal.ZERO, date);

        assertEquals("Meublé", annonce.getConditions());
        assertEquals(loyer, annonce.getLoyer());
        assertEquals(BigDecimal.ZERO, annonce.getCharges());
        assertEquals(date, annonce.getDateDisponibilite());
        assertEquals(6, service.calculerCompletude(annonce));
        assertEquals("BROUILLON", annonce.getStatut());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t"})
    void refuseUnTitreSansTexte(String titre) {
        assertThrows(IllegalArgumentException.class,
                () -> service.preparerBrouillon(1L, 2L, titre, null, null, null, null));
    }

    @Test
    void refuseUnIdentifiantManquant() {
        assertThrows(IllegalArgumentException.class,
                () -> service.preparerBrouillon(null, 2L, "Studio", null, null, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.preparerBrouillon(1L, null, "Studio", null, null, null, null));
    }

    @Test
    void propageLeRefusDuServicePatrimoineSiLeBienEstIntrouvable() {
        RuntimeException erreur = new RuntimeException("Bien introuvable");
        when(biens.findById(1L)).thenThrow(erreur);
        assertSame(erreur, assertThrows(RuntimeException.class,
                () -> service.preparerBrouillon(1L, 2L, "Studio", null, null, null, null)));
    }

    @Test
    void propageLeRefusSiLeCreateurEstIntrouvable() {
        simulerReferencesActives();
        RuntimeException erreur = new RuntimeException("Utilisateur introuvable");
        when(utilisateurs.findById(2L)).thenThrow(erreur);
        assertSame(erreur, assertThrows(RuntimeException.class,
                () -> service.preparerBrouillon(1L, 2L, "Studio", null, null, null, null)));
    }

    @Test
    void refuseUnBienArchive() {
        simulerReferencesActives();
        bien.setActif(false);
        assertThrows(IllegalArgumentException.class,
                () -> service.preparerBrouillon(1L, 2L, "Studio", null, null, null, null));
    }

    @Test
    void refuseUnCompteInactif() {
        simulerReferencesActives();
        createur.setActif(false);
        assertThrows(IllegalArgumentException.class,
                () -> service.preparerBrouillon(1L, 2L, "Studio", null, null, null, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-0.01"})
    void refuseUnLoyerNonPositif(String montant) {
        assertThrows(IllegalArgumentException.class, () ->
                service.preparerBrouillon(1L, 2L, "Studio", null, new BigDecimal(montant), null, null));
    }

    @Test
    void refuseDesChargesNegatives() {
        assertThrows(IllegalArgumentException.class, () ->
                service.preparerBrouillon(1L, 2L, "Studio", null, null, new BigDecimal("-0.01"), null));
    }

    @Test
    void compteIndependammentChacunDesSixElementsValides() {
        Annonce annonce = new Annonce();
        annonce.setTitre(" ");
        annonce.setConditions(" ");
        annonce.setLoyer(BigDecimal.ZERO);
        annonce.setCharges(new BigDecimal("-1"));
        assertEquals(0, service.calculerCompletude(annonce));
        annonce.setBien(bien);
        assertEquals(1, service.calculerCompletude(annonce));
        annonce.setTitre("Studio");
        assertEquals(2, service.calculerCompletude(annonce));
        annonce.setConditions("Meublé");
        assertEquals(3, service.calculerCompletude(annonce));
        annonce.setLoyer(BigDecimal.TEN);
        assertEquals(4, service.calculerCompletude(annonce));
        annonce.setCharges(BigDecimal.ZERO);
        assertEquals(5, service.calculerCompletude(annonce));
        annonce.setDateDisponibilite(LocalDate.of(2027, 1, 1));
        assertEquals(6, service.calculerCompletude(annonce));
    }

    @Test
    void exigeUneAnnoncePourCalculerLaCompletude() {
        assertThrows(IllegalArgumentException.class, () -> service.calculerCompletude(null));
    }
}
