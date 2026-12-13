package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import ma.ensaj.proptech.dto.request.PaiementCreateRequest;
import ma.ensaj.proptech.dto.request.PaymentCallbackRequest;
import ma.ensaj.proptech.dto.response.PaiementResponse;
import ma.ensaj.proptech.dto.response.PaymentCallbackResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.JournalAudit;
import ma.ensaj.proptech.entity.Paiement;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.StatutPaiement;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.exception.PaiementInvalideException;
import ma.ensaj.proptech.mapper.PaiementMapper;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.EcheanceRepository;
import ma.ensaj.proptech.repository.jpa.JournalAuditRepository;
import ma.ensaj.proptech.repository.jpa.PaiementRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;

@ExtendWith(MockitoExtension.class)
class PaiementServiceTest {

    @Mock private EcheanceRepository echeanceRepository;
    @Mock private PaiementRepository paiementRepository;
    @Mock private ContratRepository contratRepository;
    @Mock private JournalAuditRepository journalAuditRepository;
    @Mock private UtilisateurCourant utilisateurCourant;
    @Mock private OutboxEventPublisher outboxEventPublisher;

    private PaiementService paiementService;

    private Utilisateur gestionnaire;
    private Utilisateur proprietaire;
    private Utilisateur locataire;
    private Contrat contrat;
    private Echeance echeance;

    @BeforeEach
    void setUp() {
        PaiementSoldeCalculator calculator = new PaiementSoldeCalculator();
        paiementService = new PaiementService(
            echeanceRepository,
            paiementRepository,
            contratRepository,
            journalAuditRepository,
            calculator,
            new PaiementMapper(calculator),
            utilisateurCourant,
            outboxEventPublisher
        );

        gestionnaire = creerUtilisateur(3L, "gestionnaire@proptech.ma", "GESTIONNAIRE");
        proprietaire = creerUtilisateur(1L, "proprietaire@proptech.ma", "PROPRIETAIRE");
        locataire = creerUtilisateur(2L, "locataire@proptech.ma", "LOCATAIRE");

        Bien bien = new Bien();
        bien.setId(10L);
        bien.setReference("BIEN-010");
        bien.setProprietaire(proprietaire);

        contrat = new Contrat();
        contrat.setId(100L);
        contrat.setReference("CTR-2026-001");
        contrat.setBien(bien);
        contrat.setLocataire(locataire);
        contrat.setGestionnaire(gestionnaire);

        echeance = new Echeance();
        echeance.setId(50L);
        echeance.setContrat(contrat);
        echeance.setPeriode("2026-02");
        echeance.setDateLimite(LocalDate.of(2026, 2, 5));
        echeance.setMontant(new BigDecimal("4800.00"));
    }

    @Test
    void devraitDeclarerUnPaiementPartielAvecVerrouEcheance() {
        when(utilisateurCourant.get()).thenReturn(gestionnaire);
        when(echeanceRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(echeance));
        when(paiementRepository.existsByReferenceExterne("VIR-001")).thenReturn(false);
        when(paiementRepository.findByEcheance_IdOrderByDateVersementAsc(50L)).thenReturn(List.of());
        when(paiementRepository.save(any(Paiement.class))).thenAnswer(inv -> {
            Paiement p = inv.getArgument(0);
            p.setId(1L);
            return p;
        });

        PaiementResponse response = paiementService.declarerPaiement(
            50L,
            new PaiementCreateRequest(new BigDecimal("3000"), "VIREMENT", "VIR-001", "Acompte")
        );

        assertEquals(1L, response.id());
        assertEquals(new BigDecimal("3000.00"), response.montant());
        assertEquals(StatutPaiement.DECLARE, response.statut());
        verify(echeanceRepository).findByIdForUpdate(50L);
        verify(outboxEventPublisher).publier(eq("PAIEMENT_DECLARE"), eq("PAIEMENT"), eq(1L), any());
    }

    @Test
    void devraitRefuserDeclarationSiMontantDepasseSoldeRestant() {
        Paiement confirme = creerPaiement(1L, "3000.00", StatutPaiement.CONFIRME, null);

        when(utilisateurCourant.get()).thenReturn(gestionnaire);
        when(echeanceRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(echeance));
        when(paiementRepository.findByEcheance_IdOrderByDateVersementAsc(50L)).thenReturn(List.of(confirme));

        assertThrows(
            PaiementInvalideException.class,
            () -> paiementService.declarerPaiement(
                50L,
                new PaiementCreateRequest(new BigDecimal("2000.00"), "VIREMENT", null, null)
            )
        );
        verify(paiementRepository, never()).save(any());
    }

    @Test
    void devraitConfirmerPaiementDeclareAvecVerrouEtAudit() {
        Paiement declare = creerPaiement(1L, "3000.00", StatutPaiement.DECLARE, null);

        when(utilisateurCourant.get()).thenReturn(gestionnaire);
        when(paiementRepository.findById(1L)).thenReturn(Optional.of(declare));
        when(echeanceRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(echeance));
        when(paiementRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(declare));
        when(paiementRepository.findByEcheance_IdOrderByDateVersementAsc(50L)).thenReturn(List.of(declare));
        when(paiementRepository.save(any(Paiement.class))).thenAnswer(inv -> inv.getArgument(0));

        PaiementResponse response = paiementService.confirmerPaiement(1L);

        assertEquals(StatutPaiement.CONFIRME, response.statut());
        assertNotNull(response.dateConfirmation());
        verify(echeanceRepository).findByIdForUpdate(50L);
        verify(journalAuditRepository).save(any(JournalAudit.class));
        verify(outboxEventPublisher).publier(eq("PAIEMENT_CONFIRME"), eq("PAIEMENT"), eq(1L), any());
    }

    @Test
    void devraitTraiterConfirmationDeFaconIdempotenteSiDejaConfirme() {
        Paiement dejaConfirme = creerPaiement(1L, "3000.00", StatutPaiement.CONFIRME, null);

        when(utilisateurCourant.get()).thenReturn(gestionnaire);
        when(paiementRepository.findById(1L)).thenReturn(Optional.of(dejaConfirme));
        when(echeanceRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(echeance));
        when(paiementRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(dejaConfirme));

        PaiementResponse response = paiementService.confirmerPaiement(1L);

        assertEquals(StatutPaiement.CONFIRME, response.statut());
        verify(paiementRepository, never()).save(any());
        verifyNoInteractions(journalAuditRepository, outboxEventPublisher);
    }

    @Test
    void devraitRefuserConfirmationSiSoldeDevenuInsuffisant() {
        Paiement dejaConfirme = creerPaiement(1L, "3000.00", StatutPaiement.CONFIRME, null);
        Paiement concurrent = creerPaiement(2L, "3000.00", StatutPaiement.DECLARE, null);

        when(utilisateurCourant.get()).thenReturn(gestionnaire);
        when(paiementRepository.findById(2L)).thenReturn(Optional.of(concurrent));
        when(echeanceRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(echeance));
        when(paiementRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(concurrent));
        when(paiementRepository.findByEcheance_IdOrderByDateVersementAsc(50L))
            .thenReturn(List.of(dejaConfirme, concurrent));

        assertThrows(PaiementInvalideException.class, () -> paiementService.confirmerPaiement(2L));
        verify(paiementRepository, never()).save(any());
    }

    @Test
    void devraitTraiterCallbackConfirmeEtDoublonIdempotent() {
        PaymentCallbackRequest callback = new PaymentCallbackRequest(
            "SIM-2026-001",
            50L,
            new BigDecimal("4800.00"),
            StatutPaiement.CONFIRME,
            "Confirmé par le simulateur"
        );

        when(echeanceRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(echeance));
        when(paiementRepository.findByReferenceExterne("SIM-2026-001")).thenReturn(Optional.empty());
        when(paiementRepository.findByEcheance_IdOrderByDateVersementAsc(50L)).thenReturn(List.of());

        Paiement[] enregistre = new Paiement[1];
        when(paiementRepository.save(any(Paiement.class))).thenAnswer(inv -> {
            Paiement p = inv.getArgument(0);
            p.setId(10L);
            enregistre[0] = p;
            return p;
        });

        PaymentCallbackResponse premier = paiementService.traiterCallback(callback);
        assertEquals(StatutPaiement.CONFIRME, premier.statut());
        assertFalse(premier.dejaTraite());

        // Second appel identique (DOUBLON) : doit être idempotent sans re-sauvegarder.
        when(paiementRepository.findByReferenceExterne("SIM-2026-001")).thenReturn(Optional.of(enregistre[0]));

        PaymentCallbackResponse doublon = paiementService.traiterCallback(callback);
        assertEquals(StatutPaiement.CONFIRME, doublon.statut());
        assertTrue(doublon.dejaTraite());

        verify(paiementRepository, times(1)).save(any(Paiement.class));
        verifyNoInteractions(utilisateurCourant);
    }

    @Test
    void devraitRefuserCallbackAvecMontantIncorrectOuDepassantSolde() {
        when(echeanceRepository.findByIdForUpdate(50L)).thenReturn(Optional.of(echeance));

        // Cas 1 : paiement déjà enregistré pour 4800.00, callback arrive avec 4801.00
        Paiement declare = creerPaiement(5L, "4800.00", StatutPaiement.DECLARE, "SIM-2026-002");
        when(paiementRepository.findByReferenceExterne("SIM-2026-002")).thenReturn(Optional.of(declare));

        assertThrows(
            PaiementInvalideException.class,
            () -> paiementService.traiterCallback(new PaymentCallbackRequest(
                "SIM-2026-002", 50L, new BigDecimal("4801.00"), StatutPaiement.CONFIRME, "Montant erroné"
            ))
        );

        // Cas 2 : nouveau paiement direct dépassant le solde de 4800.00
        when(paiementRepository.findByReferenceExterne("SIM-2026-003")).thenReturn(Optional.empty());
        when(paiementRepository.findByEcheance_IdOrderByDateVersementAsc(50L)).thenReturn(List.of());

        assertThrows(
            PaiementInvalideException.class,
            () -> paiementService.traiterCallback(new PaymentCallbackRequest(
                "SIM-2026-003", 50L, new BigDecimal("4801.00"), StatutPaiement.CONFIRME, "Montant erroné"
            ))
        );
    }

    @Test
    void devraitIsolerLectureEcheancePourAutreLocataire() {
        Utilisateur autreLocataire = creerUtilisateur(99L, "autre@proptech.ma", "LOCATAIRE");
        when(utilisateurCourant.get()).thenReturn(autreLocataire);
        when(echeanceRepository.findById(50L)).thenReturn(Optional.of(echeance));

        assertThrows(AccessDeniedException.class, () -> paiementService.trouverEcheanceParId(50L));
    }

    private Utilisateur creerUtilisateur(Long id, String email, String nomRole) {
        Role role = new Role();
        role.setNom(nomRole);
        Utilisateur u = new Utilisateur();
        u.setId(id);
        u.setEmail(email);
        u.setActif(true);
        u.setRole(role);
        return u;
    }

    private Paiement creerPaiement(Long id, String montant, StatutPaiement statut, String referenceExterne) {
        Paiement p = new Paiement();
        p.setId(id);
        p.setEcheance(echeance);
        p.setMontant(new BigDecimal(montant));
        p.setStatut(statut);
        p.setReferenceExterne(referenceExterne);
        return p;
    }
}