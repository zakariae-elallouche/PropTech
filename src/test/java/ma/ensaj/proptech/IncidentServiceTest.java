package ma.ensaj.proptech;

import ma.ensaj.proptech.dto.response.IncidentResponse;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Incident;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.StatutContrat;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.mapper.MaintenanceMapper;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.ContratLocataireRepository;
import ma.ensaj.proptech.repository.jpa.IncidentRepository;
import ma.ensaj.proptech.repository.jpa.InterventionRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.service.IncidentService;
import ma.ensaj.proptech.service.MaintenanceAcces;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class IncidentServiceTest {

    private IncidentRepository incidentRepository;
    private BienRepository bienRepository;
    private ContratLocataireRepository contratRepository;
    private InterventionRepository interventionRepository;
    private UtilisateurRepository utilisateurRepository;
    private IncidentService service;

    @BeforeEach
    void setUp() {
        incidentRepository = mock(IncidentRepository.class);
        bienRepository = mock(BienRepository.class);
        contratRepository = mock(ContratLocataireRepository.class);
        interventionRepository = mock(InterventionRepository.class);
        utilisateurRepository = mock(UtilisateurRepository.class);

        service = new IncidentService(
                incidentRepository,
                bienRepository,
                contratRepository,
                interventionRepository,
                new MaintenanceAcces(utilisateurRepository),
                new MaintenanceMapper());
    }

    private Utilisateur compte(long id, String email, String role) {
        Utilisateur u = new Utilisateur();
        u.setId(id);
        u.setEmail(email);
        u.setActif(true);
        u.setRole(new Role(1L, role));
        when(utilisateurRepository.findByEmail(email)).thenReturn(Optional.of(u));
        return u;
    }

    private Bien bien(long id, boolean actif) {
        Bien b = new Bien();
        b.setId(id);
        b.setReference("BIEN-" + id);
        b.setAdresse("10 rue Atlas");
        b.setActif(actif);
        when(bienRepository.findById(id)).thenReturn(Optional.of(b));
        return b;
    }

    @Test
    void locataireAvecContratActifPeutSignalerUnIncident() {
        Utilisateur loc = compte(10L, "loc@test.ma", "LOCATAIRE");
        Bien b = bien(100L, true);
        when(contratRepository.existsByLocataire_IdAndBien_IdAndStatut(
                loc.getId(), b.getId(), StatutContrat.ACTIF)).thenReturn(true);
        when(incidentRepository.save(any(Incident.class))).thenAnswer(inv -> {
            Incident i = inv.getArgument(0);
            i.setId(55L);
            return i;
        });

        IncidentResponse res = service.signaler(
                "loc@test.ma", 100L, "Fuite sous evier", "plomberie", "urgente");

        assertEquals(55L, res.id());
        assertEquals("PLOMBERIE", res.categorie());
        assertEquals("URGENTE", res.priorite());
        assertEquals(Incident.OUVERT, res.statut());
        verify(incidentRepository).save(any(Incident.class));
    }

    @Test
    void locataireSansContratActifNePeutPasSignaler() {
        compte(10L, "loc@test.ma", "LOCATAIRE");
        bien(100L, true);
        when(contratRepository.existsByLocataire_IdAndBien_IdAndStatut(
                10L, 100L, StatutContrat.ACTIF)).thenReturn(false);

        assertThrows(IllegalArgumentException.class, () ->
                service.signaler("loc@test.ma", 100L, "Panne", "PLOMBERIE", "NORMALE"));
    }

    @Test
    void bienArchiveRefuseAuSignalement() {
        compte(10L, "loc@test.ma", "LOCATAIRE");
        bien(100L, false);

        assertThrows(IllegalArgumentException.class, () ->
                service.signaler("loc@test.ma", 100L, "Panne", "PLOMBERIE", "NORMALE"));
    }

    @Test
    void controleAccesLectureIncidentParRole() {
        Utilisateur autreLoc = compte(20L, "autre@test.ma", "LOCATAIRE");
        Utilisateur prestataireNonAffecte = compte(30L, "p1@test.ma", "PRESTATAIRE");
        Utilisateur prestataireAffecte = compte(31L, "p2@test.ma", "PRESTATAIRE");

        Utilisateur auteur = new Utilisateur();
        auteur.setId(10L);
        auteur.setEmail("loc@test.ma");

        Incident incident = new Incident(
                5L, "Fuite", "PLOMBERIE", "URGENTE", Incident.EN_COURS,
                LocalDateTime.now(), bien(100L, true), auteur);
        when(incidentRepository.findById(5L)).thenReturn(Optional.of(incident));
        when(interventionRepository.existsByIncidentIdAndPrestataireId(5L, prestataireNonAffecte.getId()))
                .thenReturn(false);
        when(interventionRepository.existsByIncidentIdAndPrestataireId(5L, prestataireAffecte.getId()))
                .thenReturn(true);

        assertThrows(AccessDeniedException.class,
                () -> service.detail(5L, autreLoc.getEmail()));
        assertThrows(AccessDeniedException.class,
                () -> service.detail(5L, prestataireNonAffecte.getEmail()));

        IncidentResponse ok = service.detail(5L, prestataireAffecte.getEmail());
        assertEquals(5L, ok.id());
    }

    @Test
    void seulIncidentResoluPeutEtreClotureEtNonModifieEnsuite() {
        compte(1L, "gest@test.ma", "GESTIONNAIRE");
        Incident incident = new Incident(
                5L, "Fuite", "PLOMBERIE", "URGENTE", Incident.EN_COURS,
                LocalDateTime.now(), bien(100L, true), new Utilisateur());
        when(incidentRepository.findById(5L)).thenReturn(Optional.of(incident));

        assertThrows(IllegalStateException.class, () -> service.cloturer(5L, "gest@test.ma"));

        incident.setStatut(Incident.RESOLU);
        IncidentResponse cloture = service.cloturer(5L, "gest@test.ma");
        assertEquals(Incident.CLOTURE, cloture.statut());

        assertThrows(IllegalStateException.class,
                () -> service.classer(5L, "gest@test.ma", "ELECTRICITE", "FAIBLE"));
    }
}
