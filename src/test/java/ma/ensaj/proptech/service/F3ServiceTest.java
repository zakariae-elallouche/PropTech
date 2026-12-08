package ma.ensaj.proptech.service;

import java.time.*;
import java.util.*;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.dto.request.*;
import ma.ensaj.proptech.dto.response.PlageVisite;
import ma.ensaj.proptech.exception.*;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.junit.jupiter.api.*;
import static ma.ensaj.proptech.testsupport.MetierFixtures.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

class F3ServiceTest {
    final VisiteRepository visites=mock(VisiteRepository.class);
    final CandidatureRepository dossiers=mock(CandidatureRepository.class);
    final UtilisateurCourant courant=mock(UtilisateurCourant.class);
    final AnnonceRepository annonces=mock(AnnonceRepository.class);
    final UtilisateurRepository utilisateurs=mock(UtilisateurRepository.class);
    final AffectationAgentBienRepository affectations=mock(AffectationAgentBienRepository.class);
    final CreneauAgentRepository creneaux=mock(CreneauAgentRepository.class);
    final ProducteurOutbox outbox=mock(ProducteurOutbox.class);
    final VisiteService planning=new VisiteService(visites,courant,annonces,utilisateurs,affectations,creneaux,outbox);
    final CandidatureService pipeline=new CandidatureService(dossiers,annonces,affectations,courant,outbox);
    final Utilisateur agent=utilisateur(1L,"AGENT"), candidat=utilisateur(2L,"CANDIDAT");
    final Annonce a=annonce(agent,bien());
    final LocalDateTime h=LocalDate.now().plusDays(10).atTime(10,0);
    final Visite v=new Visite();
    final Candidature c=new Candidature();

    @BeforeEach void initialiser() {
        a.setStatut(StatutAnnonce.PUBLIEE); a.setDateDisponibilite(h.plusDays(15).toLocalDate());
        v.setId(9L); v.setAnnonce(a); v.setAgent(agent); v.setCandidat(candidat); v.setDebut(h); v.setFin(h.plusHours(1));
        c.setId(7L); c.setAnnonce(a); c.setCandidat(candidat);
        when(annonces.findById(42L)).thenReturn(Optional.of(a));
        when(annonces.verrouillerParId(42L)).thenReturn(Optional.of(a));
        when(annonces.verrouillerBien(3L)).thenReturn(Optional.of(a.getBien()));
        when(utilisateurs.findByIdForUpdate(1L)).thenReturn(Optional.of(agent));
        when(affectations.existsByBien_IdAndAgent_IdAndActifTrue(3L,1L)).thenReturn(true);
        when(visites.verrouiller(9L)).thenReturn(Optional.of(v));
        when(dossiers.verrouiller(7L)).thenReturn(Optional.of(c));
        when(dossiers.findById(7L)).thenReturn(Optional.of(c));
        when(courant.exigerCandidat()).thenReturn(candidat);
        when(courant.exigerAgent()).thenReturn(agent);
        when(courant.exigerParticipantVisites()).thenReturn(agent);
    }

    @Test void plagesExcluentUneConfirmationInterieure(){
        var plage=new CreneauAgent(); plage.setDebut(h.minusHours(1)); plage.setFin(h.plusHours(2));
        when(creneaux.chercherSurPeriode(eq(1L),any(),any())).thenReturn(List.of(plage));
        when(visites.confirmations(eq(1L),eq(3L),any(),any())).thenReturn(List.of(v));
        assertEquals(List.of(new PlageVisite(h.minusHours(1),h),new PlageVisite(h.plusHours(1),h.plusHours(2))),
                planning.disponibilites(42L,h.toLocalDate()));
    }

    @Test void confirmationAvantEntreeEnLocation(){
        when(creneaux.existsByAgent_IdAndDebutLessThanEqualAndFinGreaterThanEqual(1L,h,v.getFin())).thenReturn(true);
        assertEquals(StatutVisite.CONFIRMEE,planning.traiter(9L,StatutVisite.CONFIRMEE,null).statut());
        verify(outbox).enregistrer("VISITE",9L,42L,StatutVisite.DEMANDEE,StatutVisite.CONFIRMEE);
    }

    @Test void annulationParLeCandidatConcerne(){
        when(courant.exigerParticipantVisites()).thenReturn(candidat);
        assertEquals(StatutVisite.ANNULEE,planning.traiter(9L,StatutVisite.ANNULEE,null).statut());
    }

    @Test void visiteEtrangereMasquee(){
        when(courant.exigerParticipantVisites()).thenReturn(utilisateur(88L,"CANDIDAT"));
        assertThrows(ResourceNotFoundException.class,()->planning.traiter(9L,StatutVisite.ANNULEE,null));
        verifyNoInteractions(outbox);
    }

    @Test void visiteTermineeRequiertUnResultat(){
        v.setStatut(StatutVisite.CONFIRMEE); v.setDebut(h.minusMonths(1)); v.setFin(v.getDebut().plusHours(1));
        assertThrows(ConflitMetierException.class,()->planning.traiter(9L,StatutVisite.ANNULEE,null));
        assertThrows(ConflitMetierException.class,()->planning.traiter(9L,StatutVisite.REALISEE," "));
        assertEquals("Intéressé",planning.traiter(9L,StatutVisite.REALISEE," Intéressé ").resultat());
    }

    @Test void depotUniqueEtSuiviDeDecision(){
        assertEquals(StatutCandidature.SOUMISE,pipeline.deposer(new DepotCandidature(42L,"Disponible")).statut());
        when(dossiers.existsByAnnonce_IdAndCandidat_Id(42L,2L)).thenReturn(true);
        assertThrows(ConflitMetierException.class,()->pipeline.deposer(new DepotCandidature(42L,null)));
        assertThrows(ConflitMetierException.class,()->pipeline.decider(7L,new DecisionCandidature(StatutCandidature.ACCEPTEE,null)));
        pipeline.decider(7L,new DecisionCandidature(StatutCandidature.EN_ETUDE,"Reçu"));
        var decision=pipeline.decider(7L,new DecisionCandidature(StatutCandidature.ACCEPTEE,"Complet"));
        assertTrue(decision.suivi().contains("Reçu")); assertTrue(decision.suivi().contains("Complet"));
        verify(outbox).enregistrer("CANDIDATURE",7L,42L,StatutCandidature.EN_ETUDE,StatutCandidature.ACCEPTEE);
    }

    @Test void pieceEtrangereRefuseeAvantLecture(){
        when(courant.exigerParticipantVisites()).thenReturn(utilisateur(22L,"CANDIDAT"));
        var pieces=mock(PieceCandidatureRepository.class);
        var service=new PieceCandidatureService(pipeline,courant,pieces,outbox);
        assertThrows(ResourceNotFoundException.class,()->service.telecharger(7L,3L));
        verifyNoInteractions(pieces);
    }

    @Test void justificatifPriveEtAnnulationDuFichier(@org.junit.jupiter.api.io.TempDir java.nio.file.Path racine) throws Exception {
        when(courant.exigerParticipantVisites()).thenReturn(candidat);
        var pieces=mock(PieceCandidatureRepository.class);
        var service=new PieceCandidatureService(pipeline,courant,pieces,outbox);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"racine",racine.toString());
        var fichier=new org.springframework.mock.web.MockMultipartFile("fichier","test.pdf","application/pdf","%PDF-1.4\n%%EOF".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        org.springframework.transaction.support.TransactionSynchronizationManager.initSynchronization();
        try {
            assertThrows(IllegalArgumentException.class,()->service.ajouter(7L,new org.springframework.mock.web.MockMultipartFile("fichier","faux.pdf","application/pdf",new byte[]{1})));
            service.ajouter(7L,fichier);
            var capture=org.mockito.ArgumentCaptor.forClass(Document.class);
            verify(pieces).save(capture.capture());
            var document=capture.getValue();
            assertNotEquals("test.pdf",document.getCleStockage());
            when(pieces.findByIdAndCandidatureIdAndContexte(3L,7L,ContexteDocument.CANDIDATURE)).thenReturn(Optional.of(document));
            var telechargement=service.telecharger(7L,3L);
            assertArrayEquals(fichier.getBytes(),telechargement.getBody());
            assertTrue(telechargement.getHeaders().getCacheControl().contains("no-store"));
            verify(outbox).pieceAjoutee(7L,42L,StatutCandidature.SOUMISE);
            for(var rappel:org.springframework.transaction.support.TransactionSynchronizationManager.getSynchronizations())
                rappel.afterCompletion(org.springframework.transaction.support.TransactionSynchronization.STATUS_ROLLED_BACK);
            assertFalse(java.nio.file.Files.exists(racine.resolve(document.getCleStockage())));
        } finally { org.springframework.transaction.support.TransactionSynchronizationManager.clearSynchronization(); }
    }
}
