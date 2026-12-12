package ma.ensaj.proptech.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Disponibilite;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.DisponibiliteRepository;
import ma.ensaj.proptech.mapper.DisponibiliteMapper;
import ma.ensaj.proptech.dto.request.DisponibiliteCreateRequest;
import ma.ensaj.proptech.dto.request.DisponibiliteUpdateRequest;
import ma.ensaj.proptech.dto.response.DisponibiliteResponse;
import ma.ensaj.proptech.dto.response.VerificationDisponibiliteResponse;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.exception.OperationMetierException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DisponibiliteServiceTest {
    @Mock private DisponibiliteRepository disponibiliteRepository;
    @Mock private BienRepository bienRepository;
    @Mock private DisponibiliteMapper disponibiliteMapper;
    @Mock private BienAccessService bienAccessService;
    @InjectMocks private DisponibiliteService service;
    private Bien bien;
    private Disponibilite disponibilite;
    private DisponibiliteCreateRequest createRequest;
    private DisponibiliteUpdateRequest updateRequest;
    private DisponibiliteResponse response;
    private LocalDate debut;
    private LocalDate fin;

    @BeforeEach
    void setUp() {
        debut = LocalDate.of(2026, 12, 10);
        fin = LocalDate.of(2026, 12, 20);
        bien = new Bien();
        bien.setId(10L);
        bien.setActif(true);
        disponibilite = new Disponibilite();
        disponibilite.setId(5L);
        disponibilite.setBien(bien);
        disponibilite.setDebut(debut);
        disponibilite.setFin(fin);
        disponibilite.setMotif("Travaux");
        disponibilite.setBloquante(true);
        createRequest = new DisponibiliteCreateRequest(debut, fin, "Travaux", true);
        updateRequest = new DisponibiliteUpdateRequest(debut, fin.plusDays(5), "Travaux prolongés", true);
        response = new DisponibiliteResponse(5L, 10L, debut, fin, "Travaux", true);
    }

    @Test
    void shouldCreateDisponibilite() {
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(disponibiliteMapper.toEntity(createRequest, bien)).thenReturn(disponibilite);
        when(disponibiliteRepository.save(disponibilite)).thenReturn(disponibilite);
        when(disponibiliteMapper.toResponse(disponibilite)).thenReturn(response);
        DisponibiliteResponse result = service.create(10L, createRequest);
        assertEquals(5L, result.id());
        assertEquals(10L, result.bienId());
        assertEquals(debut, result.debut());
        assertEquals(fin, result.fin());
        assertTrue(result.bloquante());
        InOrder order = inOrder(bienAccessService, bienRepository, disponibiliteRepository);
        order.verify(bienAccessService).verifierGestionnaire();
        order.verify(bienRepository).findByIdForUpdate(10L);
        order.verify(disponibiliteRepository).save(disponibilite);
    }

    @Test
    void shouldCreateOpenEndedPeriod() {
        var request = new DisponibiliteCreateRequest(debut, null, "Travaux", true);
        disponibilite.setFin(null);
        var expected = new DisponibiliteResponse(5L, 10L, debut, null, "Travaux", true);
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(disponibiliteMapper.toEntity(request, bien)).thenReturn(disponibilite);
        when(disponibiliteRepository.save(disponibilite)).thenReturn(disponibilite);
        when(disponibiliteMapper.toResponse(disponibilite)).thenReturn(expected);
        assertNull(service.create(10L, request).fin());
    }

    @Test
    void shouldRejectInvalidPeriod() {
        var request = new DisponibiliteCreateRequest(debut, debut.minusDays(1), "Travaux", true);
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        assertThrows(IllegalArgumentException.class, () -> service.create(10L, request));
        verifyNoInteractions(disponibiliteRepository);
    }

    @Test
    void shouldRejectMissingStartDate() {
        var request = new DisponibiliteCreateRequest(null, fin, "Travaux", true);
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        assertThrows(IllegalArgumentException.class, () -> service.create(10L, request));
        verifyNoInteractions(disponibiliteRepository);
    }

    @Test
    void shouldRejectUnknownBien() {
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.create(10L, createRequest));
        verifyNoInteractions(disponibiliteRepository);
    }

    @Test
    void shouldRejectCreationOnArchivedBien() {
        bien.setActif(false);
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        assertThrows(OperationMetierException.class, () -> service.create(10L, createRequest));
        verifyNoInteractions(disponibiliteRepository);
    }

    @Test
    void shouldRejectUnauthorizedCreation() {
        doThrow(new AccessDeniedException("Accès interdit")).when(bienAccessService).verifierGestionnaire();
        assertThrows(AccessDeniedException.class, () -> service.create(10L, createRequest));
        verifyNoInteractions(bienRepository, disponibiliteRepository);
    }

    @Test
    void shouldFindDisponibiliteById() {
        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        when(disponibiliteRepository.findByIdAndBien_Id(5L, 10L)).thenReturn(Optional.of(disponibilite));
        when(disponibiliteMapper.toResponse(disponibilite)).thenReturn(response);
        assertEquals(5L, service.findById(10L, 5L).id());
        verify(bienAccessService).verifierConsultation(bien);
    }

    @Test
    void shouldRejectUnknownDisponibilite() {
        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        when(disponibiliteRepository.findByIdAndBien_Id(5L, 10L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.findById(10L, 5L));
    }

    @Test
    void shouldRejectUnauthorizedConsultation() {
        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        doThrow(new AccessDeniedException("Accès interdit")).when(bienAccessService).verifierConsultation(bien);
        assertThrows(AccessDeniedException.class, () -> service.findById(10L, 5L));
        verifyNoInteractions(disponibiliteRepository);
    }

    @Test
    void shouldFindDisponibilitesByBien() {
        Pageable pageable = PageRequest.of(0, 20);
        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        when(disponibiliteRepository.findByBien_Id(10L, pageable))
            .thenReturn(new PageImpl<>(List.of(disponibilite), pageable, 1));
        when(disponibiliteMapper.toResponse(disponibilite)).thenReturn(response);
        Page<DisponibiliteResponse> result = service.findByBien(10L, pageable);
        assertEquals(1, result.getTotalElements());
        assertEquals(5L, result.getContent().get(0).id());
        verify(bienAccessService).verifierConsultation(bien);
    }

    @Test
    void shouldUpdateDisponibilite() {
        var updated = new DisponibiliteResponse(5L, 10L, debut, fin.plusDays(5), "Travaux prolongés", true);
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(disponibiliteRepository.findByIdAndBien_Id(5L, 10L)).thenReturn(Optional.of(disponibilite));
        when(disponibiliteMapper.toResponse(disponibilite)).thenReturn(updated);
        assertEquals(fin.plusDays(5), service.update(10L, 5L, updateRequest).fin());
        verify(bienAccessService).verifierGestionnaire();
        verify(disponibiliteMapper).updateEntity(updateRequest, disponibilite);
        verify(disponibiliteRepository, never()).save(any(Disponibilite.class));
    }

    @Test
    void shouldRejectInvalidUpdate() {
        var request = new DisponibiliteUpdateRequest(debut, debut.minusDays(1), "Travaux", true);
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        assertThrows(IllegalArgumentException.class, () -> service.update(10L, 5L, request));
        verifyNoInteractions(disponibiliteRepository);
    }

    @Test
    void shouldRejectUpdateOnArchivedBien() {
        bien.setActif(false);
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        assertThrows(OperationMetierException.class, () -> service.update(10L, 5L, updateRequest));
        verifyNoInteractions(disponibiliteRepository);
    }

    @Test
    void shouldDeleteDisponibilite() {
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(disponibiliteRepository.findByIdAndBien_Id(5L, 10L)).thenReturn(Optional.of(disponibilite));
        service.delete(10L, 5L);
        verify(bienAccessService).verifierGestionnaire();
        verify(disponibiliteRepository).delete(disponibilite);
    }

    @Test
    void shouldRejectDeleteOnArchivedBien() {
        bien.setActif(false);
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        assertThrows(OperationMetierException.class, () -> service.delete(10L, 5L));
        verifyNoInteractions(disponibiliteRepository);
    }

    @Test
    void shouldReturnTrueWhenNoBlockingPeriod() {
        when(disponibiliteRepository.countChevauchementsBloquants(10L, debut, fin)).thenReturn(0L);
        assertTrue(service.estDisponible(bien, debut, fin));
    }

    @Test
    void shouldReturnFalseWhenBlockingPeriodExists() {
        when(disponibiliteRepository.countChevauchementsBloquants(10L, debut, fin)).thenReturn(1L);
        assertFalse(service.estDisponible(bien, debut, fin));
    }

    @Test
    void shouldReturnFalseWhenBienArchived() {
        bien.setActif(false);
        assertFalse(service.estDisponible(bien, debut, fin));
        verifyNoInteractions(disponibiliteRepository);
    }

    @Test
    void shouldVerifyDisponibilite() {
        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        when(disponibiliteRepository.countChevauchementsBloquants(10L, debut, fin)).thenReturn(0L);
        VerificationDisponibiliteResponse result = service.verifierDisponibilite(10L, debut, fin);
        assertEquals(10L, result.bienId());
        assertEquals(debut, result.debut());
        assertEquals(fin, result.fin());
        assertTrue(result.disponible());
        verify(bienAccessService).verifierConsultation(bien);
    }
}
