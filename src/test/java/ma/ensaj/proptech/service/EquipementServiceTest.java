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

import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Equipement;

import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.EquipementRepository;

import ma.ensaj.proptech.mapper.EquipementMapper;

import ma.ensaj.proptech.dto.request.EquipementCreateRequest;
import ma.ensaj.proptech.dto.request.EquipementUpdateRequest;
import ma.ensaj.proptech.dto.response.EquipementResponse;

import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.exception.OperationMetierException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EquipementServiceTest {

    @Mock
    private EquipementRepository equipementRepository;

    @Mock
    private BienRepository bienRepository;

    @Mock
    private EquipementMapper equipementMapper;

    @Mock
    private BienAccessService bienAccessService;

    @InjectMocks
    private EquipementService service;

    private Bien bien;
    private Equipement equipement;

    private EquipementCreateRequest createRequest;
    private EquipementUpdateRequest updateRequest;
    private EquipementResponse response;


    @BeforeEach
    void setUp() {

        bien = new Bien();
        bien.setId(10L);
        bien.setReference("BIEN-010");
        bien.setActif(true);

        equipement = new Equipement();
        equipement.setId(3L);
        equipement.setNom("Climatisation");
        equipement.setEtat("BON");
        equipement.setBien(bien);

        createRequest = new EquipementCreateRequest(
            "Climatisation",
            "BON"
        );

        updateRequest = new EquipementUpdateRequest(
            "Climatisation",
            "EN_PANNE"
        );

        response = new EquipementResponse(
            3L,
            "Climatisation",
            "BON",
            10L
        );
    }


    // Test 1 : Création réussie
    @Test
    void shouldCreateEquipement() {

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.of(bien));

        when(equipementMapper.toEntity(createRequest, bien))
            .thenReturn(equipement);

        when(equipementRepository.save(equipement))
            .thenReturn(equipement);

        when(equipementMapper.toResponse(equipement))
            .thenReturn(response);

        EquipementResponse result =
            service.create(10L, createRequest);

        assertEquals(3L, result.id());
        assertEquals("Climatisation", result.nom());
        assertEquals("BON", result.etat());
        assertEquals(10L, result.bienId());

        verify(bienAccessService).verifierGestionnaire();

        verify(equipementRepository).save(equipement);
    }


    // Test 2 : Bien inexistant
    @Test
    void shouldRejectCreationWhenBienNotFound() {

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.empty());

        assertThrows(
            ResourceNotFoundException.class,
            () -> service.create(10L, createRequest)
        );

        verifyNoInteractions(
            equipementRepository,
            equipementMapper
        );
    }


    // Test 3 : Bien archivé
    @Test
    void shouldRejectCreationWhenBienArchived() {

        bien.setActif(false);

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.of(bien));

        assertThrows(
            OperationMetierException.class,
            () -> service.create(10L, createRequest)
        );

        verifyNoInteractions(equipementRepository);
    }


    // Test 4 : Création non autorisée
    @Test
    void shouldRejectUnauthorizedCreation() {

        doThrow(new AccessDeniedException("Accès interdit"))
            .when(bienAccessService)
            .verifierGestionnaire();

        assertThrows(
            AccessDeniedException.class,
            () -> service.create(10L, createRequest)
        );

        verifyNoInteractions(
            bienRepository,
            equipementRepository,
            equipementMapper
        );
    }


    // Test 5 : Consultation réussie
    @Test
    void shouldFindEquipementById() {

        when(bienRepository.findById(10L))
            .thenReturn(Optional.of(bien));

        when(equipementRepository
            .findByIdAndBien_Id(3L, 10L))
            .thenReturn(Optional.of(equipement));

        when(equipementMapper.toResponse(equipement))
            .thenReturn(response);

        EquipementResponse result =
            service.findById(10L, 3L);

        assertEquals(3L, result.id());
        assertEquals(10L, result.bienId());

        verify(bienAccessService)
            .verifierConsultation(bien);
    }


    // Test 6 : Equipement inexistant
    @Test
    void shouldReadHistoricalEquipmentOfArchivedBien() {
        bien.setActif(false);
        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        when(equipementRepository.findByIdAndBien_Id(3L, 10L)).thenReturn(Optional.of(equipement));
        when(equipementMapper.toResponse(equipement)).thenReturn(response);
        assertSame(response, service.findById(10L, 3L));
        verify(bienAccessService).verifierConsultation(bien);
        verify(equipementRepository, never()).delete(any());
    }

    @Test
    void shouldRejectUnknownEquipement() {

        when(bienRepository.findById(10L))
            .thenReturn(Optional.of(bien));

        when(equipementRepository
            .findByIdAndBien_Id(3L, 10L))
            .thenReturn(Optional.empty());

        assertThrows(
            ResourceNotFoundException.class,
            () -> service.findById(10L, 3L)
        );
    }


    // Test 7 : Equipement appartenant à un autre bien
    @Test
    void shouldRejectEquipementFromAnotherBien() {

        Bien autreBien = new Bien();
        autreBien.setId(20L);
        autreBien.setActif(true);

        when(bienRepository.findById(20L))
            .thenReturn(Optional.of(autreBien));

        when(equipementRepository
            .findByIdAndBien_Id(3L, 20L))
            .thenReturn(Optional.empty());

        assertThrows(
            ResourceNotFoundException.class,
            () -> service.findById(20L, 3L)
        );

        verifyNoInteractions(equipementMapper);
    }


    // Test 8 : Consultation non autorisée
    @Test
    void shouldRejectUnauthorizedConsultation() {

        when(bienRepository.findById(10L))
            .thenReturn(Optional.of(bien));

        doThrow(new AccessDeniedException("Accès interdit"))
            .when(bienAccessService)
            .verifierConsultation(bien);

        assertThrows(
            AccessDeniedException.class,
            () -> service.findById(10L, 3L)
        );

        verifyNoInteractions(equipementRepository);
    }


    // Test 9 : Liste paginée
    @Test
    void shouldFindEquipementsByBien() {

        Pageable pageable = PageRequest.of(0, 20);

        when(bienRepository.findById(10L))
            .thenReturn(Optional.of(bien));

        when(equipementRepository
            .findByBien_Id(10L, pageable))
            .thenReturn(new PageImpl<>(
                List.of(equipement),
                pageable,
                1
            ));

        when(equipementMapper.toResponse(equipement))
            .thenReturn(response);

        Page<EquipementResponse> result =
            service.findByBien(10L, pageable);

        assertEquals(1, result.getTotalElements());
        assertEquals(3L, result.getContent().get(0).id());

        verify(bienAccessService)
            .verifierConsultation(bien);
    }


    // Test 10 : Modification réussie
    @Test
    void shouldUpdateEquipement() {

        EquipementResponse updatedResponse =
            new EquipementResponse(
                3L,
                "Climatisation",
                "EN_PANNE",
                10L
            );

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.of(bien));

        when(equipementRepository
            .findByIdAndBien_Id(3L, 10L))
            .thenReturn(Optional.of(equipement));

        doAnswer(invocation -> {

            equipement.setNom(updateRequest.nom());
            equipement.setEtat(updateRequest.etat());

            return null;

        }).when(equipementMapper)
            .updateEntity(updateRequest, equipement);

        when(equipementMapper.toResponse(equipement))
            .thenReturn(updatedResponse);

        EquipementResponse result =
            service.update(10L, 3L, updateRequest);

        assertEquals("EN_PANNE", result.etat());
        assertEquals("EN_PANNE", equipement.getEtat());

        verify(bienAccessService).verifierGestionnaire();

        verify(equipementMapper)
            .updateEntity(updateRequest, equipement);

        verify(equipementRepository, never())
            .save(any(Equipement.class));
    }


    // Test 11 : Modification d'un bien archivé
    @Test
    void shouldRejectUpdateWhenBienArchived() {

        bien.setActif(false);

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.of(bien));

        assertThrows(
            OperationMetierException.class,
            () -> service.update(10L, 3L, updateRequest)
        );

        verifyNoInteractions(equipementRepository);
    }


    // Test 12 : Modification non autorisée
    @Test
    void shouldRejectUnauthorizedUpdate() {

        doThrow(new AccessDeniedException("Accès interdit"))
            .when(bienAccessService)
            .verifierGestionnaire();

        assertThrows(
            AccessDeniedException.class,
            () -> service.update(10L, 3L, updateRequest)
        );

        verifyNoInteractions(
            bienRepository,
            equipementRepository
        );
    }


    // Test 13 : Suppression réussie
    @Test
    void shouldDeleteEquipement() {

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.of(bien));

        when(equipementRepository
            .findByIdAndBien_Id(3L, 10L))
            .thenReturn(Optional.of(equipement));

        service.delete(10L, 3L);

        verify(bienAccessService).verifierGestionnaire();

        verify(equipementRepository).delete(equipement);
    }


    // Test 14 : Suppression sur un bien archivé
    @Test
    void shouldRejectDeleteWhenBienArchived() {

        bien.setActif(false);

        when(bienRepository.findByIdForUpdate(10L))
            .thenReturn(Optional.of(bien));

        assertThrows(
            OperationMetierException.class,
            () -> service.delete(10L, 3L)
        );

        verifyNoInteractions(equipementRepository);
    }


    // Test 15 : Suppression non autorisée
    @Test
    void shouldRejectUnauthorizedDelete() {

        doThrow(new AccessDeniedException("Accès interdit"))
            .when(bienAccessService)
            .verifierGestionnaire();

        assertThrows(
            AccessDeniedException.class,
            () -> service.delete(10L, 3L)
        );

        verifyNoInteractions(
            bienRepository,
            equipementRepository
        );
    }
}
