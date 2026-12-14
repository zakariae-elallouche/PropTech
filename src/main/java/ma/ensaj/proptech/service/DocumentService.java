package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.entity.Document;
import ma.ensaj.proptech.entity.Utilisateur;
import ma.ensaj.proptech.entity.ContexteDocument;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.DocumentRepository;
import ma.ensaj.proptech.mapper.DocumentMapper;
import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.dto.response.DocumentResponse;
import ma.ensaj.proptech.service.storage.StoredFile;
import ma.ensaj.proptech.service.storage.DocumentDownload;
import ma.ensaj.proptech.service.storage.FileStorageService;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.exception.OperationMetierException;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DocumentService {
    private final DocumentRepository documentRepository;
    private final BienRepository bienRepository;
    private final DocumentMapper documentMapper;
    private final BienAccessService bienAccessService;
    private final UtilisateurCourant utilisateurCourant;
    private final FileStorageService fileStorageService;

    // 1. Upload
    @Transactional
    public DocumentResponse upload(Long bienId, MultipartFile file) {
        bienAccessService.verifierGestionnaire();
        Bien bien = getBienForUpdate(bienId);
        verifierBienActif(bien);
        Utilisateur auteur = utilisateurCourant.get();
        verifierTransactionActive();

        StoredFile storedFile = fileStorageService.store(file);
        // Supprimer le fichier si Oracle effectue un rollback.
        registerRollbackCleanup(storedFile.cleStockage());
        Document document = documentMapper.toEntity(
            bien, auteur, storedFile.nomOriginal(), storedFile.cleStockage(),
            storedFile.typeContenu(), storedFile.tailleOctets()
        );
        Document saved = documentRepository.saveAndFlush(document);
        return documentMapper.toResponse(saved);
    }

    // 2. Consulter un document
    public DocumentResponse findById(Long bienId, Long id) {
        Bien bien = getBienOrThrow(bienId);
        bienAccessService.verifierConsultation(bien);
        Document document = getDocumentOrThrow(bienId, id);
        return documentMapper.toResponse(document);
    }

    // 3. Lister les documents
    public Page<DocumentResponse> findByBien(Long bienId, Pageable pageable) {
        Bien bien = getBienOrThrow(bienId);
        bienAccessService.verifierConsultation(bien);
        return documentRepository.findByBien_IdAndContexte(bienId, ContexteDocument.BIEN, pageable)
            .map(documentMapper::toResponse);
    }

    // 4. Télécharger un document
    public DocumentDownload download(Long bienId, Long id) {
        Bien bien = getBienOrThrow(bienId);
        bienAccessService.verifierConsultation(bien);
        Document document = getDocumentOrThrow(bienId, id);
        Resource resource = fileStorageService.load(document.getCleStockage());
        return new DocumentDownload(resource, document.getNomOriginal(),
            document.getTypeContenu(), document.getTailleOctets());
    }

    // 5. Supprimer un document
    @Transactional
    public void delete(Long bienId, Long id) {
        bienAccessService.verifierGestionnaire();
        Bien bien = getBienForUpdate(bienId);
        verifierBienActif(bien);
        Document document = getDocumentOrThrow(bienId, id);
        verifierTransactionActive();
        String cleStockage = document.getCleStockage();
        documentRepository.delete(document);
        // Supprimer le fichier seulement après le commit.
        registerAfterCommitDeletion(cleStockage);
    }

    private Bien getBienOrThrow(Long bienId) {
        return bienRepository.findById(bienId).orElseThrow(() ->
            new ResourceNotFoundException("Bien introuvable : " + bienId));
    }

    private Bien getBienForUpdate(Long bienId) {
        return bienRepository.findByIdForUpdate(bienId).orElseThrow(() ->
            new ResourceNotFoundException("Bien introuvable : " + bienId));
    }

    private Document getDocumentOrThrow(Long bienId, Long id) {
        return documentRepository.findByIdAndBien_IdAndContexte(id, bienId, ContexteDocument.BIEN)
            .orElseThrow(() -> new ResourceNotFoundException("Document introuvable : " + id));
    }

    private void verifierBienActif(Bien bien) {
        if (!bien.isActif()) {
            throw new OperationMetierException("Impossible de modifier les documents d'un bien archivé");
        }
    }

    private void verifierTransactionActive() {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()) {
            throw new IllegalStateException("Une transaction active est obligatoire");
        }
    }

    private void registerRollbackCleanup(String cleStockage) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    deleteFileSafely(cleStockage);
                } else if (status == STATUS_UNKNOWN) {
                    log.error("Transaction incertaine. Vérification nécessaire : {}", cleStockage);
                }
            }
        });
    }

    private void registerAfterCommitDeletion(String cleStockage) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                deleteFileSafely(cleStockage);
            }
        });
    }

    private void deleteFileSafely(String cleStockage) {
        try {
            fileStorageService.delete(cleStockage);
        } catch (RuntimeException exception) {
            log.error("Impossible de supprimer le fichier {}. Nettoyage nécessaire.", cleStockage, exception);
        }
    }
}
