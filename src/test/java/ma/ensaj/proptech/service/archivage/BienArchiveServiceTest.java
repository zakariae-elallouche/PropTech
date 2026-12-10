package ma.ensaj.proptech.service.archivage;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import ma.ensaj.proptech.exception.ArchivageBienException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BienArchiveServiceTest {
    private BienArchiveGuard guard(DependanceArchivage domaine, boolean bloquant) {
        return new BienArchiveGuard() {
            public DependanceArchivage dependance() { return domaine; }
            public boolean estBloquant(Long bienId) {
                assertEquals(10L, bienId);
                return bloquant;
            }
        };
    }

    private List<BienArchiveGuard> guards(DependanceArchivage... blocages) {
        var bloquants = Arrays.asList(blocages);
        return Arrays.stream(DependanceArchivage.values())
            .map(d -> guard(d, bloquants.contains(d))).toList();
    }

    @Test
    void shouldAllowOnlyWhenEveryMandatoryCheckSucceeds() {
        assertDoesNotThrow(() -> new BienArchiveService(guards()).verifier(10L));
    }

    @ParameterizedTest
    @EnumSource(DependanceArchivage.class)
    void shouldRejectEachBlockingDomain(DependanceArchivage domaine) {
        var ex = assertThrows(ArchivageBienException.class,
            () -> new BienArchiveService(guards(domaine)).verifier(10L));
        assertFalse(ex.isIndisponible());
        assertEquals(List.of(MotifArchivage.bloquant(domaine)), ex.getMotifs());
    }

    @Test
    void shouldAggregateAllBlockingReasonsInStableOrder() {
        var ex = assertThrows(ArchivageBienException.class,
            () -> new BienArchiveService(guards(DependanceArchivage.values())).verifier(10L));
        assertEquals(6, ex.getMotifs().size());
        assertEquals(Arrays.stream(DependanceArchivage.values()).map(MotifArchivage::bloquant).toList(),
            ex.getMotifs());
        assertThrows(UnsupportedOperationException.class, () -> ex.getMotifs().clear());
    }

    @Test
    void shouldFailClosedWithoutAnyGuards() {
        var ex = assertThrows(ArchivageBienException.class,
            () -> new BienArchiveService(List.of()).verifier(10L));
        assertTrue(ex.isIndisponible());
        assertEquals(6, ex.getMotifs().size());
        assertTrue(ex.getMotifs().stream().allMatch(m -> m.code() == MotifArchivage.Code.CONTROLE_INDISPONIBLE));
    }

    @ParameterizedTest
    @EnumSource(DependanceArchivage.class)
    void shouldFailClosedIfOneMandatoryGuardIsMissing(DependanceArchivage domaine) {
        var disponibles = guards().stream().filter(g -> g.dependance() != domaine).toList();
        var ex = assertThrows(ArchivageBienException.class,
            () -> new BienArchiveService(disponibles).verifier(10L));
        assertEquals(List.of(MotifArchivage.indisponible(domaine)), ex.getMotifs());
    }

    @Test
    void shouldFailClosedForDuplicateRegistrations() {
        var disponibles = new ArrayList<>(guards());
        disponibles.add(guard(DependanceArchivage.CONTRATS, false));
        var ex = assertThrows(ArchivageBienException.class,
            () -> new BienArchiveService(disponibles).verifier(10L));
        assertEquals(List.of(MotifArchivage.indisponible(DependanceArchivage.CONTRATS)), ex.getMotifs());
    }

    @Test
    void shouldFailClosedForBrokenGuardRegistration() {
        var broken = mock(BienArchiveGuard.class);
        when(broken.dependance()).thenThrow(new IllegalStateException("Private configuration"));
        var ex = assertThrows(ArchivageBienException.class,
            () -> new BienArchiveService(List.of(broken)).verifier(10L));
        assertTrue(ex.isIndisponible());
        assertEquals(6, ex.getMotifs().size());
        verify(broken, never()).estBloquant(any());
    }

    @Test
    void shouldHideGuardFailureAndPrioritizeUnavailabilityOverConflict() {
        var disponibles = new ArrayList<>(guards(DependanceArchivage.ANNONCES));
        var contrats = mock(BienArchiveGuard.class);
        when(contrats.dependance()).thenReturn(DependanceArchivage.CONTRATS);
        when(contrats.estBloquant(10L)).thenThrow(new IllegalStateException("Private SQL and tenant data"));
        disponibles.set(0, contrats);
        var ex = assertThrows(ArchivageBienException.class,
            () -> new BienArchiveService(disponibles).verifier(10L));
        assertTrue(ex.isIndisponible());
        assertEquals(List.of(MotifArchivage.indisponible(DependanceArchivage.CONTRATS),
            MotifArchivage.bloquant(DependanceArchivage.ANNONCES)), ex.getMotifs());
        assertFalse(ex.getMessage().contains("Private"));
        assertFalse(ex.getMotifs().toString().contains("Private"));
    }
}
