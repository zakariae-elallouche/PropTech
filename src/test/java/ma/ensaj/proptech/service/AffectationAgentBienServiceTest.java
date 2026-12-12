package ma.ensaj.proptech.service;

import java.util.Optional;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.mapper.AffectationAgentBienMapper;
import ma.ensaj.proptech.dto.request.AffectationAgentBienRequest;
import ma.ensaj.proptech.dto.response.AffectationAgentBienResponse;
import ma.ensaj.proptech.exception.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AffectationAgentBienServiceTest {

    @Mock
    private AffectationAgentBienRepository affectationAgentBienRepository;

    @Mock
    private BienRepository bienRepository;

    @Mock
    private UtilisateurRepository utilisateurRepository;

    @Mock
    private AffectationAgentBienMapper affectationAgentBienMapper;

    @Mock
    private BienAccessService bienAccessService;

    @InjectMocks
    private AffectationAgentBienService service;

    private Bien bien;
    private Utilisateur agent;
    private AffectationAgentBien affectation;
    private AffectationAgentBienRequest request;
    private AffectationAgentBienResponse response;

    @BeforeEach
    void setUp() {

        bien = new Bien();
        bien.setId(10L);
        bien.setReference("BIEN-010");
        bien.setActif(true);

        Role role = new Role();
        role.setNom("AGENT");

        agent = new Utilisateur();
        agent.setId(4L);
        agent.setEmail("agent@example.com");
        agent.setRole(role);
        agent.setActif(true);

        affectation = new AffectationAgentBien();
        affectation.setId(7L);
        affectation.setBien(bien);
        affectation.setAgent(agent);
        affectation.setActif(true);

        request = new AffectationAgentBienRequest(
            10L, 4L
        );

        response = new AffectationAgentBienResponse(
            7L,
            10L,
            "BIEN-010",
            4L,
            "agent@example.com",
            true
        );
    }


    // Préparer un bien et un agent valides
    private void mockValidEntities() {

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.of(bien));

        when(utilisateurRepository.findByIdForUpdate(4L))
            .thenReturn(Optional.of(agent));
    }


    // Test 1 : Nouvelle affectation
    @Test
    void shouldCreateAffectation() {

        mockValidEntities();

        when(affectationAgentBienRepository
            .findByBien_IdAndAgent_Id(10L, 4L))
            .thenReturn(Optional.empty());

        when(affectationAgentBienMapper
            .toEntity(bien, agent))
            .thenReturn(affectation);

        when(affectationAgentBienRepository.save(affectation))
            .thenReturn(affectation);

        when(affectationAgentBienMapper.toResponse(affectation))
            .thenReturn(response);

        AffectationAgentBienResponse result =
            service.affecter(request);

        assertEquals(7L, result.id());
        assertEquals(10L, result.bienId());
        assertEquals(4L, result.agentId());
        assertTrue(result.actif());

        verify(bienAccessService).verifierGestionnaire();

        verify(affectationAgentBienRepository)
            .save(affectation);

        // Vérifier l'ordre des verrouillages
        var ordre = inOrder(
            bienRepository,
            utilisateurRepository
        );

        ordre.verify(bienRepository)
            .findByIdForUpdate(10L);

        ordre.verify(utilisateurRepository)
            .findByIdForUpdate(4L);
    }


    // Test 2 : Réactivation
    @Test
    void shouldReactivateAffectation() {

        affectation.setActif(false);

        mockValidEntities();

        when(affectationAgentBienRepository
            .findByBien_IdAndAgent_Id(10L, 4L))
            .thenReturn(Optional.of(affectation));

        when(affectationAgentBienRepository.save(affectation))
            .thenReturn(affectation);

        when(affectationAgentBienMapper.toResponse(affectation))
            .thenReturn(response);

        service.affecter(request);

        assertTrue(affectation.isActif());
        assertEquals(7L, affectation.getId());

        verify(affectationAgentBienMapper, never())
            .toEntity(any(), any());
    }


    // Test 3 : Affectation déjà active
    @Test
    void shouldKeepExistingAffectation() {

        mockValidEntities();

        when(affectationAgentBienRepository
            .findByBien_IdAndAgent_Id(10L, 4L))
            .thenReturn(Optional.of(affectation));

        when(affectationAgentBienRepository.save(affectation))
            .thenReturn(affectation);

        when(affectationAgentBienMapper.toResponse(affectation))
            .thenReturn(response);

        AffectationAgentBienResponse result =
            service.affecter(request);

        assertEquals(7L, result.id());
        assertTrue(affectation.isActif());

        verify(affectationAgentBienMapper, never())
            .toEntity(any(), any());
    }


    // Test 4 : Bien inexistant
    @Test
    void shouldRejectUnknownBien() {

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.empty());

        assertThrows(
            ResourceNotFoundException.class,
            () -> service.affecter(request)
        );

        verifyNoInteractions(affectationAgentBienRepository);
    }


    // Test 5 : Bien archivé
    @Test
    void shouldRejectArchivedBien() {

        bien.setActif(false);

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.of(bien));

        assertThrows(
            OperationMetierException.class,
            () -> service.affecter(request)
        );

        verifyNoInteractions(utilisateurRepository);
    }


    // Test 6 : Agent inexistant
    @Test
    void shouldRejectUnknownAgent() {

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.of(bien));

        when(utilisateurRepository.findByIdForUpdate(4L))
            .thenReturn(Optional.empty());

        assertThrows(
            ResourceNotFoundException.class,
            () -> service.affecter(request)
        );

        verifyNoInteractions(affectationAgentBienRepository);
    }


    // Test 7 : Agent désactivé
    @Test
    void shouldRejectInactiveAgent() {

        agent.setActif(false);

        mockValidEntities();

        assertThrows(
            OperationMetierException.class,
            () -> service.affecter(request)
        );

        verifyNoInteractions(affectationAgentBienRepository);
    }


    // Test 8 : Rôle incorrect
    @Test
    void shouldRejectInvalidAgentRole() {

        agent.getRole().setNom("CANDIDAT");

        mockValidEntities();

        assertThrows(
            OperationMetierException.class,
            () -> service.affecter(request)
        );

        verifyNoInteractions(affectationAgentBienRepository);
    }


    // Test 9 : Utilisateur non autorisé
    @Test
    void shouldRejectUnauthorizedUser() {

        doThrow(new AccessDeniedException("Accès interdit"))
            .when(bienAccessService)
            .verifierGestionnaire();

        assertThrows(
            AccessDeniedException.class,
            () -> service.affecter(request)
        );

        verifyNoInteractions(
            bienRepository,
            utilisateurRepository,
            affectationAgentBienRepository
        );
    }


    // Test 10 : Désaffectation
    @Test
    void shouldDeactivateAffectation() {

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.of(bien));

        when(affectationAgentBienRepository
            .findByBien_IdAndAgent_Id(10L, 4L))
            .thenReturn(Optional.of(affectation));

        service.desaffecter(10L, 4L);

        assertFalse(affectation.isActif());

        verify(bienAccessService).verifierGestionnaire();

        verify(affectationAgentBienRepository, never())
            .delete(any(AffectationAgentBien.class));
    }

    @Test
    void shouldPreserveAffectationWhenBienIsArchived() {
        bien.setActif(false);
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        assertThrows(OperationMetierException.class, () -> service.desaffecter(10L, 4L));
        assertTrue(affectation.isActif());
        verifyNoInteractions(affectationAgentBienRepository);
    }


    // Test 11 : Affectation inexistante
    @Test
    void shouldRejectUnknownAffectation() {

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.of(bien));

        when(affectationAgentBienRepository
            .findByBien_IdAndAgent_Id(10L, 4L))
            .thenReturn(Optional.empty());

        assertThrows(
            ResourceNotFoundException.class,
            () -> service.desaffecter(10L, 4L)
        );
    }


    // Test 12 : Liste des affectations d'un bien
    @Test
    void shouldFindAffectationsByBien() {

        Pageable pageable = PageRequest.of(0, 20);

        when(bienRepository.existsById(10L))
            .thenReturn(true);

        when(affectationAgentBienRepository
            .findByBien_IdAndActifTrue(10L, pageable))
            .thenReturn(new PageImpl<>(List.of(affectation)));

        when(affectationAgentBienMapper.toResponse(affectation))
            .thenReturn(response);

        Page<AffectationAgentBienResponse> result =
            service.findByBien(10L, pageable);

        assertEquals(1, result.getTotalElements());
        assertEquals(4L, result.getContent().get(0).agentId());

        verify(bienAccessService).verifierGestionnaire();
    }


    // Test 13 : Liste des affectations d'un agent
    @Test
    void shouldFindAffectationsByAgent() {

        Pageable pageable = PageRequest.of(0, 20);

        when(utilisateurRepository.existsById(4L))
            .thenReturn(true);

        when(affectationAgentBienRepository
            .findByAgent_IdAndActifTrue(4L, pageable))
            .thenReturn(new PageImpl<>(List.of(affectation)));

        when(affectationAgentBienMapper.toResponse(affectation))
            .thenReturn(response);

        Page<AffectationAgentBienResponse> result =
            service.findByAgent(4L, pageable);

        assertEquals(1, result.getTotalElements());
        assertEquals(10L, result.getContent().get(0).bienId());

        verify(bienAccessService).verifierGestionnaire();
    }


    // Test 14 : Historique des affectations
    @Test
    void shouldFindHistoriqueByBien() {

        Pageable pageable = PageRequest.of(0, 20);

        affectation.setActif(false);

        AffectationAgentBienResponse inactiveResponse =
            new AffectationAgentBienResponse(
                7L, 10L, "BIEN-010",
                4L, "agent@example.com", false
            );

        when(bienRepository.existsById(10L))
            .thenReturn(true);

        when(affectationAgentBienRepository
            .findByBien_Id(10L, pageable))
            .thenReturn(new PageImpl<>(List.of(affectation)));

        when(affectationAgentBienMapper.toResponse(affectation))
            .thenReturn(inactiveResponse);

        Page<AffectationAgentBienResponse> result =
            service.findHistoriqueByBien(10L, pageable);

        assertEquals(1, result.getTotalElements());
        assertFalse(result.getContent().get(0).actif());

        verify(bienAccessService).verifierGestionnaire();
    }
}
