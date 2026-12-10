package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.entity.AffectationAgentBien;

import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.UtilisateurRepository;
import ma.ensaj.proptech.repository.jpa.AffectationAgentBienRepository;

import ma.ensaj.proptech.dto.request.AffectationAgentBienRequest;
import ma.ensaj.proptech.dto.response.AffectationAgentBienResponse;

import ma.ensaj.proptech.mapper.AffectationAgentBienMapper;

import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.exception.OperationMetierException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AffectationAgentBienService {

    private final AffectationAgentBienRepository
        affectationAgentBienRepository;

    private final BienRepository bienRepository;

    private final UtilisateurRepository utilisateurRepository;

    private final AffectationAgentBienMapper
        affectationAgentBienMapper;

    private final BienAccessService bienAccessService;


    // 1. Créer ou réactiver une affectation
    @Transactional
    public AffectationAgentBienResponse affecter(
            AffectationAgentBienRequest request) {

        bienAccessService.verifierGestionnaire();

        Bien bien = getBienForUpdate(request.bienId());

        if (!bien.isActif()) {
            throw new OperationMetierException(
                "Impossible d'affecter un agent à un bien archivé"
            );
        }

        Utilisateur agent = utilisateurRepository
            .findByIdForUpdate(request.agentId())
            .orElseThrow(() -> new ResourceNotFoundException(
                "Agent introuvable"
            ));

        if (!agent.isActif()) {
            throw new OperationMetierException(
                "Cet agent est désactivé"
            );
        }

        if (!"AGENT".equals(agent.getRole().getNom())) {
            throw new OperationMetierException(
                "Cet utilisateur ne possède pas le rôle AGENT"
            );
        }

        AffectationAgentBien affectation =
            affectationAgentBienRepository
                .findByBien_IdAndAgent_Id(
                    bien.getId(),
                    agent.getId()
                )
                .orElseGet(() ->
                    affectationAgentBienMapper.toEntity(
                        bien,
                        agent
                    )
                );

        affectation.setActif(true);

        AffectationAgentBien savedAffectation =
            affectationAgentBienRepository.save(affectation);

        return affectationAgentBienMapper
            .toResponse(savedAffectation);
    }


    // 2. Désactiver une affectation
    @Transactional
    public void desaffecter(Long bienId, Long agentId) {

        bienAccessService.verifierGestionnaire();

        Bien bien = getBienForUpdate(bienId);
        if (!bien.isActif()) {
            throw new OperationMetierException(
                "Impossible de modifier les affectations d'un bien archivé"
            );
        }

        AffectationAgentBien affectation =
            affectationAgentBienRepository
                .findByBien_IdAndAgent_Id(bienId, agentId)
                .orElseThrow(() ->
                    new ResourceNotFoundException(
                        "Affectation introuvable"
                    )
                );

        if (!affectation.isActif()) {
            return;
        }

        affectation.setActif(false);
    }


    // 3. Lister les affectations actives d'un bien
    public Page<AffectationAgentBienResponse> findByBien(
            Long bienId,
            Pageable pageable) {

        bienAccessService.verifierGestionnaire();

        verifierExistenceBien(bienId);

        return affectationAgentBienRepository
            .findByBien_IdAndActifTrue(bienId, pageable)
            .map(affectationAgentBienMapper::toResponse);
    }


    // 4. Lister les affectations actives d'un agent
    public Page<AffectationAgentBienResponse> findByAgent(
            Long agentId,
            Pageable pageable) {

        bienAccessService.verifierGestionnaire();

        if (!utilisateurRepository.existsById(agentId)) {
            throw new ResourceNotFoundException(
                "Utilisateur introuvable"
            );
        }

        return affectationAgentBienRepository
            .findByAgent_IdAndActifTrue(agentId, pageable)
            .map(affectationAgentBienMapper::toResponse);
    }


    // 5. Consulter toutes les affectations d'un bien
    public Page<AffectationAgentBienResponse>
            findHistoriqueByBien(
                Long bienId,
                Pageable pageable) {

        bienAccessService.verifierGestionnaire();

        verifierExistenceBien(bienId);

        return affectationAgentBienRepository
            .findByBien_Id(bienId, pageable)
            .map(affectationAgentBienMapper::toResponse);
    }


    // Méthodes privées

    private Bien getBienForUpdate(Long bienId) {

        return bienRepository.findByIdForUpdate(bienId)
            .orElseThrow(() -> new ResourceNotFoundException(
                "Bien introuvable : " + bienId
            ));
    }


    private void verifierExistenceBien(Long bienId) {

        if (!bienRepository.existsById(bienId)) {
            throw new ResourceNotFoundException(
                "Bien introuvable : " + bienId
            );
        }
    }
}
