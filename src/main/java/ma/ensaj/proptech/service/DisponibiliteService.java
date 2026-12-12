package ma.ensaj.proptech.service;

import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DisponibiliteService {

    private final DisponibiliteRepository disponibiliteRepository;
    private final BienRepository bienRepository;
    private final DisponibiliteMapper disponibiliteMapper;
    private final BienAccessService bienAccessService;

    @Transactional
    public DisponibiliteResponse create(Long bienId, DisponibiliteCreateRequest request) {
        bienAccessService.verifierGestionnaire();
        Bien bien = getBienForUpdate(bienId);
        verifierBienActif(bien);
        verifierPeriode(request.debut(), request.fin());
        Disponibilite disponibilite = disponibiliteMapper.toEntity(request, bien);
        Disponibilite saved = disponibiliteRepository.save(disponibilite);
        return disponibiliteMapper.toResponse(saved);
    }

    public DisponibiliteResponse findById(Long bienId, Long id) {
        Bien bien = getBienOrThrow(bienId);
        bienAccessService.verifierConsultation(bien);
        return disponibiliteMapper.toResponse(getDisponibiliteOrThrow(bienId, id));
    }

    public Page<DisponibiliteResponse> findByBien(Long bienId, Pageable pageable) {
        Bien bien = getBienOrThrow(bienId);
        bienAccessService.verifierConsultation(bien);
        return disponibiliteRepository.findByBien_Id(bienId, pageable)
            .map(disponibiliteMapper::toResponse);
    }

    @Transactional
    public DisponibiliteResponse update(Long bienId, Long id, DisponibiliteUpdateRequest request) {
        bienAccessService.verifierGestionnaire();
        Bien bien = getBienForUpdate(bienId);
        verifierBienActif(bien);
        verifierPeriode(request.debut(), request.fin());
        Disponibilite disponibilite = getDisponibiliteOrThrow(bienId, id);
        disponibiliteMapper.updateEntity(request, disponibilite);
        return disponibiliteMapper.toResponse(disponibilite);
    }

    @Transactional
    public void delete(Long bienId, Long id) {
        bienAccessService.verifierGestionnaire();
        Bien bien = getBienForUpdate(bienId);
        verifierBienActif(bien);
        disponibiliteRepository.delete(getDisponibiliteOrThrow(bienId, id));
    }

    public VerificationDisponibiliteResponse verifierDisponibilite(
            Long bienId, LocalDate debut, LocalDate fin) {
        Bien bien = getBienOrThrow(bienId);
        bienAccessService.verifierConsultation(bien);
        return new VerificationDisponibiliteResponse(
            bienId, debut, fin, estDisponible(bien, debut, fin)
        );
    }

    // Le service appelant doit gérer ses propres autorisations.
    public boolean estDisponible(Bien bien, LocalDate debut, LocalDate fin) {
        verifierPeriode(debut, fin);
        if (!bien.isActif()) {
            return false;
        }
        return disponibiliteRepository.countChevauchementsBloquants(bien.getId(), debut, fin) == 0;
    }

    private Bien getBienOrThrow(Long bienId) {
        return bienRepository.findById(bienId).orElseThrow(() ->
            new ResourceNotFoundException("Bien introuvable : " + bienId));
    }

    private Bien getBienForUpdate(Long bienId) {
        return bienRepository.findByIdForUpdate(bienId).orElseThrow(() ->
            new ResourceNotFoundException("Bien introuvable : " + bienId));
    }

    private Disponibilite getDisponibiliteOrThrow(Long bienId, Long id) {
        return disponibiliteRepository.findByIdAndBien_Id(id, bienId).orElseThrow(() ->
            new ResourceNotFoundException("Période introuvable : " + id));
    }

    private void verifierBienActif(Bien bien) {
        if (!bien.isActif()) {
            throw new OperationMetierException(
                "Impossible de modifier les disponibilités d'un bien archivé");
        }
    }

    private void verifierPeriode(LocalDate debut, LocalDate fin) {
        if (debut == null) {
            throw new IllegalArgumentException("La date de début est obligatoire");
        }
        if (fin != null && fin.isBefore(debut)) {
            throw new IllegalArgumentException(
                "La date de fin doit être supérieure ou égale à la date de début");
        }
    }
}
