package ma.ensaj.proptech.service;

import java.util.*;
import ma.ensaj.proptech.dto.response.UtilisateurResponse;
import ma.ensaj.proptech.mapper.*;
import ma.ensaj.proptech.repository.jpa.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.security.access.AccessDeniedException;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(MockitoExtension.class)
class PatrimoineLectureServiceTest {
    @Mock ProfilService profil;
    @Mock BienAccessService acces;
    @Mock BienService biens;
    @Mock BienRepository bienRepository;
    @Mock UtilisateurRepository utilisateurs;
    @Mock AffectationAgentBienRepository affectations;
    @Mock EquipementRepository equipements;
    @Mock DocumentRepository documents;
    @Mock BienMapper bienMapper;
    @Mock UtilisateurMapper utilisateurMapper;
    @InjectMocks PatrimoineLectureService service;

    @ParameterizedTest
    @ValueSource(strings={"CANDIDAT","LOCATAIRE","PRESTATAIRE"})
    void shouldNeverQueryGlobalOrScopedF1DataForOtherRoles(String role) {
        when(profil.courant()).thenReturn(new UtilisateurResponse(1L,"a@example.com",true,role));
        assertTrue(service.statistiques().isEmpty());
        assertThrows(AccessDeniedException.class,()->service.lister(PatrimoineLectureService.Statut.TOUS,PageRequest.of(0,20)));
        verifyNoInteractions(bienRepository,utilisateurs,affectations,equipements,documents);
    }

    @Test
    void shouldDeriveOwnerScopeFromCurrentProfileNotClientId() {
        when(profil.courant()).thenReturn(new UtilisateurResponse(3L,"owner@example.com",true,"PROPRIETAIRE"));
        var page=PageRequest.of(0,20);
        when(bienRepository.findPourConsultation(null,3L,null,page)).thenReturn(Page.empty(page));
        service.lister(PatrimoineLectureService.Statut.TOUS,page);
        verify(bienRepository).findPourConsultation(null,3L,null,page);
        verifyNoMoreInteractions(bienRepository);
    }

    @Test
    void shouldDeriveAgentScopeAndNeverExposeGlobalCounters() {
        when(profil.courant()).thenReturn(new UtilisateurResponse(4L,"agent@example.com",true,"AGENT"));
        when(bienRepository.findPourConsultation(anyBoolean(),isNull(),eq(4L),any())).thenReturn(Page.empty());
        assertEquals(Map.of("Mes biens actifs",0L,"Mes biens archivés",0L),service.statistiques());
        verifyNoInteractions(utilisateurs,affectations,equipements,documents);
        verify(bienRepository,never()).countByActif(anyBoolean());
    }

    @Test
    void shouldAuthorizeBeforeLoadingEligibleAccounts() {
        doThrow(new AccessDeniedException("Forbidden")).when(acces).verifierGestionnaire();
        assertThrows(AccessDeniedException.class,()->service.eligibles("AGENT"));
        verifyNoInteractions(utilisateurs);
    }
}
