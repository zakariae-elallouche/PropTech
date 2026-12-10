package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Utilisateur;

import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;

import ma.ensaj.proptech.mapper.BienMapper;

import ma.ensaj.proptech.dto.request.BienCreateRequest;
import ma.ensaj.proptech.dto.request.BienUpdateRequest;
import ma.ensaj.proptech.dto.response.BienResponse;

import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.exception.ReferenceBienAlreadyExistsException;
import ma.ensaj.proptech.exception.OperationMetierException;
import ma.ensaj.proptech.service.archivage.BienArchiveService;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BienService {

    private final BienRepository bienRepository;
    private final UtilisateurRepository utilisateurRepository;
    private final BienMapper bienMapper;
    private final BienAccessService bienAccessService;
    private final BienArchiveService bienArchiveService;

    // Création d'un bien
    @Transactional
    public BienResponse create(BienCreateRequest request) {

        bienAccessService.verifierGestionnaire();

        if (bienRepository.existsByReference(request.reference())) {
            throw new ReferenceBienAlreadyExistsException(
                "Cette référence existe déjà"
            );
        }

        Utilisateur proprietaire = utilisateurRepository
            .findById(request.proprietaireId())
            .orElseThrow(() -> new ResourceNotFoundException(
                "Propriétaire introuvable"
            ));

        if (!proprietaire.isActif()) {
            throw new OperationMetierException(
                "Le propriétaire est désactivé"
            );
        }

        if (!"PROPRIETAIRE".equals(
                proprietaire.getRole().getNom())) {

            throw new OperationMetierException(
                "Cet utilisateur n'est pas un propriétaire"
            );
        }

        Bien bien = bienMapper.toEntity(request, proprietaire);

        Bien savedBien = bienRepository.save(bien);

        return bienMapper.toResponse(savedBien);
    }

    // Consultation d'un bien
    public BienResponse findById(Long id) {

        Bien bien = getBienOrThrow(id);

        bienAccessService.verifierConsultation(bien);

        return bienMapper.toResponse(bien);
    }


    // Liste paginée des biens actifs
    public Page<BienResponse> findAll(Pageable pageable) {

        return bienRepository.findByActifTrue(pageable)
            .map(bienMapper::toResponse);
    }


    // Liste des biens actifs d'un propriétaire
    public Page<BienResponse> findByProprietaire(
            Long proprietaireId,
            Pageable pageable) {

        return bienRepository
            .findByProprietaire_IdAndActifTrue(
                proprietaireId,
                pageable
            )
            .map(bienMapper::toResponse);
    }

    private Bien getBienForUpdateOrThrow(Long id) {

        return bienRepository.findByIdForUpdate(id)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Bien introuvable : " + id
            ));
    }
    
    // Modification d'un bien
    @Transactional
    public BienResponse update(
            Long id,
            BienUpdateRequest request) {

        bienAccessService.verifierGestionnaire();

        Bien bien = getBienForUpdateOrThrow(id);

        if (!bien.isActif()) {
            throw new OperationMetierException(
                "Impossible de modifier un bien archivé"
            );
        }

        bienMapper.updateEntity(request, bien);

        return bienMapper.toResponse(bien);
    }
    
    @Transactional
    public void archiver(Long id) {

        bienAccessService.verifierGestionnaire();

        Bien bien = getBienForUpdateOrThrow(id);

        if (!bien.isActif()) {
            return;
        }

        bienArchiveService.verifier(bien.getId());
        // Entité managée : dirty checking Oracle, aucune suppression ni cascade.
        bien.setActif(false);
    }


    // Méthode interne de recherche
    private Bien getBienOrThrow(Long id) {

        return bienRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Bien introuvable : " + id
            ));
    }
}
