package ma.ensaj.proptech.service;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.repository.jpa.BienRepository;
import ma.ensaj.proptech.repository.jpa.DocumentRepository;
import ma.ensaj.proptech.mapper.DocumentMapper;
import ma.ensaj.proptech.security.UtilisateurCourant;
import ma.ensaj.proptech.dto.response.DocumentResponse;
import ma.ensaj.proptech.service.storage.*;
import ma.ensaj.proptech.exception.OperationMetierException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DocumentServiceTest {
    @Mock private DocumentRepository documentRepository;
    @Mock private BienRepository bienRepository;
    @Mock private DocumentMapper documentMapper;
    @Mock private BienAccessService bienAccessService;
    @Mock private UtilisateurCourant utilisateurCourant;
    @Mock private FileStorageService fileStorageService;
    @InjectMocks private DocumentService service;
    private Bien bien;
    private Document document;
    private Utilisateur auteur;
    private DocumentResponse response;
    private final MockMultipartFile file = new MockMultipartFile("file", new byte[]{1});
    private static final String KEY = "00000000-0000-0000-0000-000000000000.pdf";

    @BeforeEach
    void setUp() {
        bien = new Bien();
        bien.setId(10L);
        bien.setActif(true);
        auteur = new Utilisateur();
        document = new Document();
        document.setId(5L);
        document.setBien(bien);
        document.setCleStockage(KEY);
        document.setNomOriginal("plan.pdf");
        document.setTypeContenu("application/pdf");
        document.setTailleOctets(12);
        response = new DocumentResponse(5L, 10L, 1L, "a@example.com", "plan.pdf",
            "application/pdf", 12L, null, "/api/biens/10/documents/5/download");
    }

    @AfterEach
    void clearTransaction() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    private void beginTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
    }

    private void prepareUpload() {
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(utilisateurCourant.get()).thenReturn(auteur);
        when(fileStorageService.store(file)).thenReturn(new StoredFile(KEY, "plan.pdf", "application/pdf", 12));
        when(documentMapper.toEntity(bien, auteur, "plan.pdf", KEY, "application/pdf", 12L))
            .thenReturn(document);
    }

    private void prepareDocument() {
        when(documentRepository.findByIdAndBien_IdAndContexte(5L, 10L, ContexteDocument.BIEN))
            .thenReturn(Optional.of(document));
    }

    @ParameterizedTest
    @ValueSource(ints = {TransactionSynchronization.STATUS_COMMITTED,
        TransactionSynchronization.STATUS_ROLLED_BACK, TransactionSynchronization.STATUS_UNKNOWN})
    void shouldCleanUploadOnlyOnRollback(int status) {
        beginTransaction();
        prepareUpload();
        when(documentRepository.saveAndFlush(document)).thenReturn(document);
        when(documentMapper.toResponse(document)).thenReturn(response);
        assertSame(response, service.upload(10L, file));
        var order = inOrder(bienAccessService, bienRepository, fileStorageService, documentRepository);
        order.verify(bienAccessService).verifierGestionnaire();
        order.verify(bienRepository).findByIdForUpdate(10L);
        order.verify(fileStorageService).store(file);
        order.verify(documentRepository).saveAndFlush(document);
        verify(fileStorageService, never()).delete(anyString());
        var callbacks = TransactionSynchronizationManager.getSynchronizations();
        assertEquals(1, callbacks.size());
        callbacks.forEach(callback -> callback.afterCompletion(status));
        verify(fileStorageService, times(status == TransactionSynchronization.STATUS_ROLLED_BACK ? 1 : 0))
            .delete(KEY);
    }

    @Test
    void shouldCleanUploadAfterPersistenceFailureAndRollback() {
        beginTransaction();
        prepareUpload();
        when(documentRepository.saveAndFlush(document)).thenThrow(new IllegalStateException("DB failure"));
        assertThrows(IllegalStateException.class, () -> service.upload(10L, file));
        TransactionSynchronizationManager.getSynchronizations()
            .forEach(callback -> callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verify(fileStorageService).delete(KEY);
    }

    @Test
    void shouldRejectUploadWithoutTransaction() {
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        when(utilisateurCourant.get()).thenReturn(auteur);
        assertThrows(IllegalStateException.class, () -> service.upload(10L, file));
        verifyNoInteractions(fileStorageService, documentRepository);
    }

    @Test
    void shouldRejectUnauthorizedMutationsBeforeRepositoryAccess() {
        doThrow(new AccessDeniedException("Forbidden")).when(bienAccessService).verifierGestionnaire();
        assertThrows(AccessDeniedException.class, () -> service.upload(10L, file));
        assertThrows(AccessDeniedException.class, () -> service.delete(10L, 5L));
        verifyNoInteractions(bienRepository, documentRepository, fileStorageService);
    }

    @Test
    void shouldRejectArchivedBienMutations() {
        bien.setActif(false);
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        assertThrows(OperationMetierException.class, () -> service.upload(10L, file));
        assertThrows(OperationMetierException.class, () -> service.delete(10L, 5L));
        verifyNoInteractions(documentRepository, fileStorageService);
    }

    @Test
    void shouldRejectUnknownBien() {
        assertThrows(ResourceNotFoundException.class, () -> service.upload(10L, file));
        assertThrows(ResourceNotFoundException.class, () -> service.findById(10L, 5L));
        verifyNoInteractions(documentRepository, fileStorageService);
    }

    @Test
    void shouldFindDocumentAndListByBien() {
        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        prepareDocument();
        when(documentMapper.toResponse(document)).thenReturn(response);
        var pageable = PageRequest.of(0, 20);
        when(documentRepository.findByBien_IdAndContexte(10L, ContexteDocument.BIEN, pageable))
            .thenReturn(new PageImpl<>(List.of(document), pageable, 1));
        assertSame(response, service.findById(10L, 5L));
        var page = service.findByBien(10L, pageable);
        assertEquals(1, page.getTotalElements());
        assertEquals(List.of(response), page.getContent());
        verify(bienAccessService, times(2)).verifierConsultation(bien);
    }

    @Test
    void shouldDownloadAuthorizedDocument() {
        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        prepareDocument();
        var resource = new ByteArrayResource(new byte[]{1});
        when(fileStorageService.load(KEY)).thenReturn(resource);
        var result = service.download(10L, 5L);
        assertSame(resource, result.resource());
        assertEquals("plan.pdf", result.nomOriginal());
        assertEquals("application/pdf", result.typeContenu());
        assertEquals(12, result.tailleOctets());
        var order = inOrder(bienAccessService, documentRepository, fileStorageService);
        order.verify(bienAccessService).verifierConsultation(bien);
        order.verify(documentRepository).findByIdAndBien_IdAndContexte(5L, 10L, ContexteDocument.BIEN);
        order.verify(fileStorageService).load(KEY);
    }

    @Test
    void shouldDownloadHistoricalDocumentOfArchivedBien() {
        bien.setActif(false);
        shouldDownloadAuthorizedDocument();
        verify(fileStorageService, never()).delete(anyString());
    }

    @Test
    void shouldDenyAllReadsBeforeAccessingDocuments() {
        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        doThrow(new AccessDeniedException("Forbidden")).when(bienAccessService).verifierConsultation(bien);
        assertThrows(AccessDeniedException.class, () -> service.findById(10L, 5L));
        assertThrows(AccessDeniedException.class, () -> service.findByBien(10L, PageRequest.of(0, 20)));
        assertThrows(AccessDeniedException.class, () -> service.download(10L, 5L));
        verifyNoInteractions(documentRepository, fileStorageService);
    }

    @Test
    void shouldRejectDocumentFromAnotherBien() {
        when(bienRepository.findById(10L)).thenReturn(Optional.of(bien));
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        assertThrows(ResourceNotFoundException.class, () -> service.findById(10L, 5L));
        assertThrows(ResourceNotFoundException.class, () -> service.download(10L, 5L));
        assertThrows(ResourceNotFoundException.class, () -> service.delete(10L, 5L));
        verify(documentRepository, times(3)).findByIdAndBien_IdAndContexte(5L, 10L, ContexteDocument.BIEN);
        verifyNoInteractions(fileStorageService);
        verify(documentRepository, never()).delete(any(Document.class));
    }

    @Test
    void shouldDeleteFileOnlyAfterCommit() {
        beginTransaction();
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        prepareDocument();
        service.delete(10L, 5L);
        verify(documentRepository).delete(document);
        verifyNoInteractions(fileStorageService);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(fileStorageService).delete(KEY);
    }

    @Test
    void shouldPreserveFileOnDeleteRollback() {
        beginTransaction();
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        prepareDocument();
        service.delete(10L, 5L);
        TransactionSynchronizationManager.getSynchronizations()
            .forEach(callback -> callback.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verifyNoInteractions(fileStorageService);
    }

    @Test
    void shouldRejectDeleteWithoutTransaction() {
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        prepareDocument();
        assertThrows(IllegalStateException.class, () -> service.delete(10L, 5L));
        verify(documentRepository, never()).delete(any(Document.class));
        verifyNoInteractions(fileStorageService);
    }

    @Test
    void shouldNotPropagateCleanupFailureAfterCommit() {
        beginTransaction();
        when(bienRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        prepareDocument();
        doThrow(new IllegalStateException("Storage unavailable")).when(fileStorageService).delete(KEY);
        service.delete(10L, 5L);
        assertDoesNotThrow(() -> TransactionSynchronizationManager.getSynchronizations()
            .forEach(TransactionSynchronization::afterCommit));
        verify(fileStorageService).delete(KEY);
    }
}
