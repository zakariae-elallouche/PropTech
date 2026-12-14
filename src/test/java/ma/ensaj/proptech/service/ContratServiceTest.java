package ma.ensaj.proptech.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import ma.ensaj.proptech.dto.request.ContratAvenantRequest;
import ma.ensaj.proptech.dto.request.ContratCreateRequest;
import ma.ensaj.proptech.dto.request.OtpVerificationRequest;
import ma.ensaj.proptech.dto.response.ContratResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Contrat;
import ma.ensaj.proptech.entity.Echeance;
import ma.ensaj.proptech.entity.JournalAudit;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.StatutVersionContrat;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.entity.VersionContrat;
import ma.ensaj.proptech.exception.ConflitContratException;
import ma.ensaj.proptech.exception.OtpException;
import ma.ensaj.proptech.mapper.ContratMapper;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.ContratRepository;
import ma.ensaj.proptech.repository.jpa.EcheanceRepository;
import ma.ensaj.proptech.repository.jpa.JournalAuditRepository;
import ma.ensaj.proptech.repository.jpa.PaiementRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.repository.jpa.VersionContratRepository;
import ma.ensaj.proptech.security.OtpVerificationResult;
import ma.ensaj.proptech.security.UtilisateurCourant;

@ExtendWith(MockitoExtension.class)
class ContratServiceTest {

    @Mock private ContratRepository contratRepository;
    @Mock private VersionContratRepository versionContratRepository;
    @Mock private EcheanceRepository echeanceRepository;
    @Mock private PaiementRepository paiementRepository;
    @Mock private JournalAuditRepository journalAuditRepository;
    @Mock private BienRepository bienRepository;
    @Mock private UtilisateurRepository utilisateurRepository;
    @Mock private OtpService otpService;
    @Mock private UtilisateurCourant utilisateurCourant;
    @Mock private OutboxEventPublisher outboxEventPublisher;

    private ContratService contratService;

    private Utilisateur gestionnaire;
    private Utilisateur proprietaire;
    private Utilisateur locataire;
    private Bien bien;

    @BeforeEach
    void setUp() {
        contratService = new ContratService(
            contratRepository,
            versionContratRepository,
            echeanceRepository,
            paiementRepository,
            journalAuditRepository,
            bienRepository,
            utilisateurRepository,
            new ContratTransitionValidator(),
            new ContratChevauchementValidator(),
            new EcheanceGenerator(),
            otpService,
            new ContratMapper(),
            utilisateurCourant,
            outboxEventPublisher
        );

        gestionnaire = creerUtilisateur(3L, "gestionnaire@proptech.ma", "GESTIONNAIRE");
        proprietaire = creerUtilisateur(1L, "proprietaire@proptech.ma", "PROPRIETAIRE");
        locataire = creerUtilisateur(2L, "locataire@proptech.ma", "LOCATAIRE");

        bien = new Bien();
        bien.setId(10L);
        bien.setReference("BIEN-010");
        bien.setProprietaire(proprietaire);
        bien.setActif(true);
    }

    @Test
    void devraitCreerContratEnBrouillonAvecVersion1EtAudit() {
        when(utilisateurCourant.get()).thenReturn(gestionnaire);
        when(contratRepository.existsByReference("CTR-2026-001")).thenReturn(false);
        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        when(utilisateurRepository.findById(2L)).thenReturn(Optional.of(locataire));
        when(contratRepository.save(any(Contrat.class))).thenAnswer(inv -> {
            Contrat c = inv.getArgument(0);
            c.setId(100L);
            return c;
        });
        when(versionContratRepository.save(any(VersionContrat.class))).thenAnswer(inv -> {
            VersionContrat v = inv.getArgument(0);
            v.setId(200L);
            return v;
        });

        ContratCreateRequest request = new ContratCreateRequest(
            "CTR-2026-001",
            10L,
            2L,
            null,
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            new BigDecimal("4500"),
            new BigDecimal("300"),
            5,
            "Bail annuel"
        );

        ContratResponse response = contratService.creer(request);

        assertEquals(100L, response.id());
        assertEquals(StatutContrat.BROUILLON, response.statut());
        assertEquals(1, response.versionCourante().numero());
        assertEquals(new BigDecimal("4500.00"), response.versionCourante().loyer());
        assertEquals(new BigDecimal("300.00"), response.versionCourante().charges());

        verify(journalAuditRepository).save(any(JournalAudit.class));
        verify(outboxEventPublisher).publier(eq("CONTRAT_CREE"), eq("CONTRAT"), eq(100L), any());
    }

    @Test
    void devraitRefuserCreationSiUtilisateurNestPasGestionnaire() {
        when(utilisateurCourant.get()).thenReturn(locataire);

        ContratCreateRequest request = new ContratCreateRequest(
            "CTR-2026-002", 10L, 2L, null,
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4500"), new BigDecimal("300"), 5, null
        );

        assertThrows(AccessDeniedException.class, () -> contratService.creer(request));
        verifyNoInteractions(contratRepository, versionContratRepository);
    }

    @Test
    void devraitRefuserSignatureEnCasDeChevauchementSurLeMemeBien() {
        Contrat contratValide = creerContrat(100L, "CTR-NEW", StatutContrat.VALIDE);
        VersionContrat versionNouvelle = creerVersion(
            200L, contratValide, 1, LocalDate.of(2026, 6, 1), LocalDate.of(2027, 5, 31),
            new BigDecimal("4500.00"), new BigDecimal("300.00"), 5
        );

        Contrat autreContratActif = creerContrat(101L, "CTR-OLD", StatutContrat.ACTIF);
        VersionContrat versionExistante = creerVersion(
            201L, autreContratActif, 1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4500.00"), new BigDecimal("300.00"), 5
        );

        when(utilisateurCourant.get()).thenReturn(gestionnaire);
        when(contratRepository.findById(100L)).thenReturn(Optional.of(contratValide));
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(contratRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(contratValide));
        when(versionContratRepository.findByContrat_IdAndStatut(100L, StatutVersionContrat.VALIDEE))
            .thenReturn(Optional.of(versionNouvelle));
        when(versionContratRepository.findVersionsActivesPourBien(eq(10L), any(), eq(StatutVersionContrat.VALIDEE)))
            .thenReturn(List.of(versionExistante));

        assertThrows(ConflitContratException.class, () -> contratService.signer(100L));

        verify(bienRepository).findByIdForUpdate(10L);
        verify(contratRepository, never()).save(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void devraitActiverContratAvecOtpValideEtGenerer12Echeances() {
        Contrat contratSigne = creerContrat(100L, "CTR-2026-001", StatutContrat.SIGNE);
        VersionContrat version = creerVersion(
            200L, contratSigne, 1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4500.00"), new BigDecimal("300.00"), 5
        );

        when(utilisateurCourant.get()).thenReturn(gestionnaire);
        when(contratRepository.findById(100L)).thenReturn(Optional.of(contratSigne));
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(contratRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(contratSigne));
        when(versionContratRepository.findByContrat_IdAndStatut(100L, StatutVersionContrat.VALIDEE))
            .thenReturn(Optional.of(version));
        when(versionContratRepository.findVersionsActivesPourBien(eq(10L), any(), eq(StatutVersionContrat.VALIDEE)))
            .thenReturn(List.of());
        when(otpService.verifyAndConsume(3L, 200L, 50L, "123456"))
            .thenReturn(OtpVerificationResult.SUCCESS);
        when(contratRepository.save(any(Contrat.class))).thenAnswer(inv -> inv.getArgument(0));
        when(echeanceRepository.findPeriodesByContratId(100L)).thenReturn(Set.of());

        ContratResponse response = contratService.activer(100L, new OtpVerificationRequest(50L, "123456"));

        assertEquals(StatutContrat.ACTIF, response.statut());

        ArgumentCaptor<List<Echeance>> echeancesCaptor = ArgumentCaptor.forClass(List.class);
        verify(echeanceRepository).saveAll(echeancesCaptor.capture());
        List<Echeance> generees = echeancesCaptor.getValue();
        assertEquals(12, generees.size());
        assertEquals("2026-01", generees.get(0).getPeriode());
        assertEquals(new BigDecimal("4800.00"), generees.get(0).getMontant());
        assertEquals("2026-12", generees.get(11).getPeriode());

        verify(journalAuditRepository).save(any(JournalAudit.class));
        verify(outboxEventPublisher).publier(eq("CONTRAT_ACTIVE"), eq("CONTRAT"), eq(100L), any());
    }

    @Test
    void devraitRefuserActivationSiOtpInvalideSansActiverNiGenererEcheances() {
        Contrat contratSigne = creerContrat(100L, "CTR-2026-001", StatutContrat.SIGNE);
        VersionContrat version = creerVersion(
            200L, contratSigne, 1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4500.00"), new BigDecimal("300.00"), 5
        );

        when(utilisateurCourant.get()).thenReturn(gestionnaire);
        when(contratRepository.findById(100L)).thenReturn(Optional.of(contratSigne));
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(contratRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(contratSigne));
        when(versionContratRepository.findByContrat_IdAndStatut(100L, StatutVersionContrat.VALIDEE))
            .thenReturn(Optional.of(version));
        when(versionContratRepository.findVersionsActivesPourBien(eq(10L), any(), eq(StatutVersionContrat.VALIDEE)))
            .thenReturn(List.of());
        when(otpService.verifyAndConsume(3L, 200L, 50L, "999999"))
            .thenReturn(OtpVerificationResult.INVALID_CODE);

        assertThrows(
            OtpException.class,
            () -> contratService.activer(100L, new OtpVerificationRequest(50L, "999999"))
        );

        assertEquals(StatutContrat.SIGNE, contratSigne.getStatut());
        verify(contratRepository, never()).save(any());
        verifyNoInteractions(echeanceRepository, journalAuditRepository, outboxEventPublisher);
    }

    @Test
    void devraitCreerAvenantEnConservantHistoriqueEtAjusterSeulementEcheancesFuturesNonPayees() {
        Contrat contratActif = creerContrat(100L, "CTR-2026-001", StatutContrat.ACTIF);
        VersionContrat v1 = creerVersion(
            200L, contratActif, 1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4500.00"), new BigDecimal("300.00"), 5
        );

        Echeance ePassee = creerEcheance(1L, contratActif, "2026-02", LocalDate.of(2026, 2, 5), "4800.00");
        Echeance ePayee = creerEcheance(2L, contratActif, "2026-05", LocalDate.of(2026, 5, 5), "4800.00");
        Echeance eFutureLibre = creerEcheance(3L, contratActif, "2026-06", LocalDate.of(2026, 6, 5), "4800.00");

        when(utilisateurCourant.get()).thenReturn(gestionnaire);
        when(contratRepository.findById(100L)).thenReturn(Optional.of(contratActif));
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(contratRepository.findByIdForUpdate(100L)).thenReturn(Optional.of(contratActif));
        when(versionContratRepository.findVersionsActivesPourBien(eq(10L), any(), eq(StatutVersionContrat.VALIDEE)))
            .thenReturn(List.of(v1));
        when(versionContratRepository.findByContrat_IdAndStatut(100L, StatutVersionContrat.VALIDEE))
            .thenReturn(Optional.of(v1));
        when(versionContratRepository.findTopByContrat_IdOrderByNumeroDesc(100L))
            .thenReturn(Optional.of(v1));
        when(versionContratRepository.save(any(VersionContrat.class))).thenAnswer(inv -> {
            VersionContrat v = inv.getArgument(0);
            v.setId(201L);
            return v;
        });
        when(echeanceRepository.findByContrat_IdOrderByPeriodeAsc(100L))
            .thenReturn(List.of(ePassee, ePayee, eFutureLibre));
        when(paiementRepository.existsByEcheance_IdAndStatutIn(eq(1L), any())).thenReturn(false);
        when(paiementRepository.existsByEcheance_IdAndStatutIn(eq(2L), any())).thenReturn(true);
        when(paiementRepository.existsByEcheance_IdAndStatutIn(eq(3L), any())).thenReturn(false);
        when(echeanceRepository.findPeriodesByContratId(100L)).thenReturn(Set.of(
            "2026-01", "2026-02", "2026-03", "2026-04", "2026-05", "2026-06",
            "2026-07", "2026-08", "2026-09", "2026-10", "2026-11", "2026-12"
        ));

        ContratAvenantRequest avenant = new ContratAvenantRequest(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 12, 31),
            new BigDecimal("4900.00"),
            new BigDecimal("300.00"),
            10,
            LocalDate.of(2026, 5, 1),
            "Révision annuelle du loyer"
        );

        ContratResponse response = contratService.creerAvenant(100L, avenant);

        assertEquals(StatutVersionContrat.REMPLACEE, v1.getStatut());
        assertEquals(2, response.versionCourante().numero());
        assertEquals(new BigDecimal("4900.00"), response.versionCourante().loyer());

        // Passée et payée intactes ; future non payée mise à jour
        assertEquals(new BigDecimal("4800.00"), ePassee.getMontant());
        assertEquals(new BigDecimal("4800.00"), ePayee.getMontant());
        assertEquals(new BigDecimal("5200.00"), eFutureLibre.getMontant());
        assertEquals(LocalDate.of(2026, 6, 10), eFutureLibre.getDateLimite());

        verify(journalAuditRepository).save(any(JournalAudit.class));
    }

    @Test
    void devraitIsolerConsultationEntreLocatairesEtProprietaires() {
        Contrat contrat = creerContrat(100L, "CTR-2026-001", StatutContrat.ACTIF);
        VersionContrat v1 = creerVersion(
            200L, contrat, 1, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31),
            new BigDecimal("4500.00"), new BigDecimal("300.00"), 5
        );
        Utilisateur autreLocataire = creerUtilisateur(99L, "autre-loc@proptech.ma", "LOCATAIRE");
        Utilisateur autreProprietaire = creerUtilisateur(88L, "autre-prop@proptech.ma", "PROPRIETAIRE");

        when(contratRepository.findById(100L)).thenReturn(Optional.of(contrat));

        when(utilisateurCourant.get()).thenReturn(autreLocataire);
        assertThrows(AccessDeniedException.class, () -> contratService.trouverParId(100L));

        when(utilisateurCourant.get()).thenReturn(autreProprietaire);
        assertThrows(AccessDeniedException.class, () -> contratService.trouverParId(100L));

        when(utilisateurCourant.get()).thenReturn(locataire);
        when(versionContratRepository.findByContrat_IdAndStatut(100L, StatutVersionContrat.VALIDEE))
            .thenReturn(Optional.of(v1));
        ContratResponse autorise = contratService.trouverParId(100L);
        assertEquals("CTR-2026-001", autorise.reference());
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

    private Contrat creerContrat(Long id, String reference, StatutContrat statut) {
        Contrat c = new Contrat();
        c.setId(id);
        c.setReference(reference);
        c.setBien(bien);
        c.setLocataire(locataire);
        c.setGestionnaire(gestionnaire);
        c.setStatut(statut);
        return c;
    }

    private VersionContrat creerVersion(
            Long id,
            Contrat contrat,
            int numero,
            LocalDate debut,
            LocalDate fin,
            BigDecimal loyer,
            BigDecimal charges,
            int jourEcheance) {

        VersionContrat v = new VersionContrat();
        v.setId(id);
        v.setContrat(contrat);
        v.setNumero(numero);
        v.setDateDebut(debut);
        v.setDateFin(fin);
        v.setLoyer(loyer);
        v.setCharges(charges);
        v.setJourEcheance(jourEcheance);
        v.setStatut(StatutVersionContrat.VALIDEE);
        v.setDateEffet(debut);
        v.setAuteur(gestionnaire);
        return v;
    }

    private Echeance creerEcheance(Long id, Contrat contrat, String periode, LocalDate dateLimite, String montant) {
        Echeance e = new Echeance();
        e.setId(id);
        e.setContrat(contrat);
        e.setPeriode(periode);
        e.setDateLimite(dateLimite);
        e.setMontant(new BigDecimal(montant));
        return e;
    }
}