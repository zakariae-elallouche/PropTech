package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Equipement;

import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.EquipementRepository;

import ma.ensaj.proptech.dto.request.EquipementCreateRequest;
import ma.ensaj.proptech.dto.request.EquipementUpdateRequest;
import ma.ensaj.proptech.dto.response.EquipementResponse;

import ma.ensaj.proptech.mapper.EquipementMapper;

import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.exception.OperationMetierException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EquipementService {

    private final EquipementRepository equipementRepository;

    private final BienRepository bienRepository;

    private final EquipementMapper equipementMapper;

    private final BienAccessService bienAccessService;


    // 1. Ajouter un équipement
    @Transactional
    public EquipementResponse create(
            Long bienId,
            EquipementCreateRequest request) {

        bienAccessService.verifierGestionnaire();

        Bien bien = getBienForUpdate(bienId);

        verifierBienActif(bien);

        Equipement equipement =
            equipementMapper.toEntity(request, bien);

        Equipement savedEquipement =
            equipementRepository.save(equipement);

        return equipementMapper.toResponse(savedEquipement);
    }


    // 2. Consulter un équipement
    public EquipementResponse findById(
            Long bienId,
            Long id) {

        Bien bien = getBienOrThrow(bienId);

        bienAccessService.verifierConsultation(bien);

        Equipement equipement =
            getEquipementOrThrow(bienId, id);

        return equipementMapper.toResponse(equipement);
    }


    // 3. Lister les équipements d'un bien
    public Page<EquipementResponse> findByBien(
            Long bienId,
            Pageable pageable) {

        Bien bien = getBienOrThrow(bienId);

        bienAccessService.verifierConsultation(bien);

        return equipementRepository
            .findByBien_Id(bienId, pageable)
            .map(equipementMapper::toResponse);
    }


    // 4. Modifier un équipement
    @Transactional
    public EquipementResponse update(
            Long bienId,
            Long id,
            EquipementUpdateRequest request) {

        bienAccessService.verifierGestionnaire();

        Bien bien = getBienForUpdate(bienId);

        verifierBienActif(bien);

        Equipement equipement =
            getEquipementOrThrow(bienId, id);

        equipementMapper.updateEntity(
            request,
            equipement
        );

        return equipementMapper.toResponse(equipement);
    }


    // 5. Supprimer un équipement
    @Transactional
    public void delete(Long bienId, Long id) {

        bienAccessService.verifierGestionnaire();

        Bien bien = getBienForUpdate(bienId);

        verifierBienActif(bien);

        Equipement equipement =
            getEquipementOrThrow(bienId, id);

        equipementRepository.delete(equipement);
    }


    // Méthodes privées

    private Bien getBienOrThrow(Long bienId) {

        return bienRepository.findById(bienId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "Bien introuvable : " + bienId
                )
            );
    }


    private Bien getBienForUpdate(Long bienId) {

        return bienRepository.findByIdForUpdate(bienId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "Bien introuvable : " + bienId
                )
            );
    }


    private Equipement getEquipementOrThrow(
            Long bienId,
            Long id) {

        return equipementRepository
            .findByIdAndBien_Id(id, bienId)
            .orElseThrow(() ->
                new ResourceNotFoundException(
                    "Equipement introuvable : " + id
                )
            );
    }


    private void verifierBienActif(Bien bien) {

        if (!bien.isActif()) {

            throw new OperationMetierException(
                "Impossible de modifier les équipements "
                + "d'un bien archivé"
            );
        }
    }
}