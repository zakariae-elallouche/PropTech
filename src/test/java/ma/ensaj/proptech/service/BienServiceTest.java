package ma.ensaj.proptech.service;

import java.math.BigDecimal;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import ma.ensaj.proptech.dto.request.BienCreateRequest;
import ma.ensaj.proptech.dto.request.BienUpdateRequest;
import ma.ensaj.proptech.dto.response.BienResponse;

import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Role;
import ma.ensaj.proptech.entity.Utilisateur;

import ma.ensaj.proptech.mapper.BienMapper;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;

import ma.ensaj.proptech.service.*;

import ma.ensaj.proptech.exception.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class BienServiceTest {

    @Mock
    private BienRepository bienRepository;

    @Mock
    private UtilisateurRepository utilisateurRepository;

    @Mock
    private BienMapper bienMapper;

    @Mock
    private BienAccessService bienAccessService;

    @InjectMocks
    private BienService bienService;

    private Bien bien;
    private Utilisateur proprietaire;
    private BienCreateRequest request;
    private BienResponse response;

    @BeforeEach
    void setUp() {

        Role role = new Role();
        role.setNom("PROPRIETAIRE");

        proprietaire = new Utilisateur();
        proprietaire.setId(3L);
        proprietaire.setActif(true);
        proprietaire.setRole(role);

        request = new BienCreateRequest(
            "BIEN-001",
            "Avenue Mohammed VI",
            "El Jadida",
            "APPARTEMENT",
            new BigDecimal("95.50"),
            3L
        );

        bien = new Bien();
        bien.setId(1L);
        bien.setReference("BIEN-001");
        bien.setProprietaire(proprietaire);
        bien.setActif(true);

        response = new BienResponse(
            1L,
            "BIEN-001",
            "Avenue Mohammed VI",
            "El Jadida",
            "APPARTEMENT",
            new BigDecimal("95.50"),
            3L,
            true
        );
    }

    // Test 1 : Création valide
    @Test
    void shouldCreateBien() {

        when(bienRepository.existsByReference("BIEN-001"))
            .thenReturn(false);

        when(utilisateurRepository.findById(3L))
            .thenReturn(Optional.of(proprietaire));

        when(bienMapper.toEntity(request, proprietaire))
            .thenReturn(bien);

        when(bienRepository.save(bien))
            .thenReturn(bien);

        when(bienMapper.toResponse(bien))
            .thenReturn(response);

        BienResponse result = bienService.create(request);

        assertNotNull(result);
        assertEquals(1L, result.id());
        assertEquals("BIEN-001", result.reference());
        assertEquals(3L, result.proprietaireId());
        assertTrue(result.actif());

        verify(bienAccessService).verifierGestionnaire();
        verify(bienRepository).save(bien);
    }

    // Test 2 : Référence dupliquée
    @Test
    void shouldRejectDuplicateReference() {

        when(bienRepository.existsByReference("BIEN-001"))
            .thenReturn(true);

        assertThrows(
            ReferenceBienAlreadyExistsException.class,
            () -> bienService.create(request)
        );

        verify(bienRepository, never()).save(any());
    }

    // Test 3 : Propriétaire inexistant
    @Test
    void shouldRejectUnknownOwner() {

        when(utilisateurRepository.findById(3L))
            .thenReturn(Optional.empty());

        assertThrows(
            ResourceNotFoundException.class,
            () -> bienService.create(request)
        );

        verify(bienRepository, never()).save(any());
    }

    // Test 4 : Propriétaire désactivé
    @Test
    void shouldRejectInactiveOwner() {

        proprietaire.setActif(false);

        when(utilisateurRepository.findById(3L))
            .thenReturn(Optional.of(proprietaire));

        assertThrows(
            OperationMetierException.class,
            () -> bienService.create(request)
        );

        verify(bienRepository, never()).save(any());
    }

    // Test 5 : Rôle incorrect
    @Test
    void shouldRejectInvalidOwnerRole() {

        proprietaire.getRole().setNom("CANDIDAT");

        when(utilisateurRepository.findById(3L))
            .thenReturn(Optional.of(proprietaire));

        assertThrows(
            OperationMetierException.class,
            () -> bienService.create(request)
        );

        verify(bienRepository, never()).save(any());
    }

    // Test 6 : Consultation valide
    @Test
    void shouldFindBienById() {

        when(bienRepository.findById(1L))
            .thenReturn(Optional.of(bien));

        when(bienMapper.toResponse(bien))
            .thenReturn(response);

        BienResponse result = bienService.findById(1L);

        assertEquals(1L, result.id());

        verify(bienAccessService)
            .verifierConsultation(bien);
    }

    // Test 7 : Bien inexistant
    @Test
    void shouldRejectUnknownBien() {

        when(bienRepository.findById(99L))
            .thenReturn(Optional.empty());

        assertThrows(
            ResourceNotFoundException.class,
            () -> bienService.findById(99L)
        );
    }

    // Test 8 : Modification valide
    @Test
    void shouldUpdateBien() {

        BienUpdateRequest updateRequest =
            new BienUpdateRequest(
                "Nouvelle adresse",
                "El Jadida",
                "APPARTEMENT",
                new BigDecimal("110.00")
            );

        when(bienRepository.findByIdForUpdate(1L))
            .thenReturn(Optional.of(bien));

        when(bienMapper.toResponse(bien))
            .thenReturn(response);

        BienResponse result =
            bienService.update(1L, updateRequest);

        assertNotNull(result);

        verify(bienAccessService).verifierGestionnaire();

        verify(bienMapper)
            .updateEntity(updateRequest, bien);

        verify(bienRepository).findByIdForUpdate(1L);
    }

    // Test 9 : Modification d'un bien archivé
    @Test
    void shouldRejectArchivedBienUpdate() {

        bien.setActif(false);

        BienUpdateRequest updateRequest =
            new BienUpdateRequest(
                "Nouvelle adresse",
                "El Jadida",
                "APPARTEMENT",
                new BigDecimal("110.00")
            );

        when(bienRepository.findByIdForUpdate(1L))
            .thenReturn(Optional.of(bien));

        assertThrows(
            OperationMetierException.class,
            () -> bienService.update(1L, updateRequest)
        );

        verify(bienMapper, never())
            .updateEntity(any(), any());
    }

    // Test 10 : Création sans autorisation
    @Test
    void shouldRejectUnauthorizedCreation() {

        doThrow(
            new org.springframework.security.access
                .AccessDeniedException("Accès interdit")
        ).when(bienAccessService).verifierGestionnaire();

        assertThrows(
            org.springframework.security.access
                .AccessDeniedException.class,
            () -> bienService.create(request)
        );

        verifyNoInteractions(bienRepository);
    }
}
