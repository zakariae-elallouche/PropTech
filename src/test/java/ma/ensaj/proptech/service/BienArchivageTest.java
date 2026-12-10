package ma.ensaj.proptech.service;

import java.util.List;
import java.util.Optional;
import ma.ensaj.proptech.entity.Bien;
import ma.ensaj.proptech.exception.*;
import ma.ensaj.proptech.mapper.BienMapper;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.service.archivage.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BienArchivageTest {
    @Mock private BienRepository biens;
    @Mock private UtilisateurRepository utilisateurs;
    @Mock private BienMapper mapper;
    @Mock private BienAccessService acces;
    @Mock private BienArchiveService controles;
    private BienService service;
    private Bien bien;

    @BeforeEach
    void setUp() {
        service = new BienService(biens, utilisateurs, mapper, acces, controles);
        bien = spy(new Bien());
        bien.setId(10L);
        clearInvocations(bien);
    }

    @Test
    void shouldAuthorizeThenLockThenCheckThenArchiveWithoutDeletingAnything() {
        when(biens.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        service.archiver(10L);
        var ordre = inOrder(acces, biens, controles, bien);
        ordre.verify(acces).verifierGestionnaire();
        ordre.verify(biens).findByIdForUpdate(10L);
        ordre.verify(controles).verifier(10L);
        ordre.verify(bien).setActif(false);
        assertFalse(bien.isActif());
        verifyNoMoreInteractions(biens);
        verifyNoInteractions(utilisateurs, mapper);
    }

    @Test
    void shouldRemainIdempotentEvenIfGuardsAreUnavailable() {
        bien.setActif(false);
        when(biens.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        service.archiver(10L);
        service.archiver(10L);
        verify(acces, times(2)).verifierGestionnaire();
        verifyNoInteractions(controles);
        assertFalse(bien.isActif());
    }

    @Test
    void shouldRejectUnauthorizedUserBeforeLookingUpBien() {
        doThrow(new AccessDeniedException("Interdit")).when(acces).verifierGestionnaire();
        assertThrows(AccessDeniedException.class, () -> service.archiver(10L));
        verifyNoInteractions(biens, controles);
        assertTrue(bien.isActif());
    }

    @Test
    void shouldRejectUnknownBienBeforeCheckingDependencies() {
        assertThrows(ResourceNotFoundException.class, () -> service.archiver(10L));
        verifyNoInteractions(controles);
    }

    @Test
    void shouldPreserveActiveStateOnBlockingDependency() {
        verifierRefus(MotifArchivage.bloquant(DependanceArchivage.CONTRATS));
    }

    @Test
    void shouldPreserveActiveStateWhenCheckUnavailable() {
        verifierRefus(MotifArchivage.indisponible(DependanceArchivage.INCIDENTS));
    }

    private void verifierRefus(MotifArchivage motif) {
        when(biens.findByIdForUpdate(10L)).thenReturn(Optional.of(bien));
        doThrow(new ArchivageBienException(List.of(motif))).when(controles).verifier(10L);
        assertThrows(ArchivageBienException.class, () -> service.archiver(10L));
        assertTrue(bien.isActif());
        verify(bien, never()).setActif(false);
        verifyNoMoreInteractions(biens);
    }
}
