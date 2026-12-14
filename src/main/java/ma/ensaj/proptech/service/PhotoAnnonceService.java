package ma.ensaj.proptech.service;

import java.io.IOException;
import java.util.*;
import lombok.RequiredArgsConstructor;
import ma.ensaj.proptech.dto.request.AnnonceFormulaire;
import ma.ensaj.proptech.dto.response.AnnonceResponse;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import ma.ensaj.proptech.repository.jpa.*;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service @RequiredArgsConstructor @Transactional(readOnly = true)
public class PhotoAnnonceService {
    private final AnnonceService annonces;
    private final AnnonceRepository offres;
    private final PhotoAnnonceRepository photos;
    private final StockagePhoto stockage;
    private final UtilisateurCourant courant;

    public Map<Long,Long> couvertures(Page<AnnonceResponse> page) {
        var resultat = new HashMap<Long,Long>();
        if (!page.isEmpty()) {
            var ids = page.stream().map(AnnonceResponse::id).toList();
            for (var photo : photos.findByAnnonce_IdInAndRang(ids, 0))
                resultat.put(photo.getAnnonce().getId(), photo.getId());
        }
        return resultat;
    }

    public List<Long> galerie(Long id) {
        annonces.consulterMonAnnonce(id);
        return photos.findByAnnonce_IdOrderByRang(id).stream().map(PhotoAnnonce::getId).toList();
    }

    private void verifierDocument(PhotoAnnonce photo) {
        var d = photo.getDocument();
        var a = photo.getAnnonce();
        if (d.getContexte() != ContexteDocument.BIEN || d.getCandidatureId() != null || d.getBien() == null
                || !d.getBien().getId().equals(a.getBien().getId()) || !d.getAuteur().getId().equals(a.getAgent().getId())
                || !"image/jpeg".equals(d.getTypeContenu()) || !d.getCleStockage().startsWith("photos-annonces/"))
            throw new ResourceNotFoundException("Photo inaccessible.");
    }

    public byte[] lire(Long id, Long photoId) {
        var utilisateur = courant.exigerParticipantVisites();
        var photo = photos.findByIdAndAnnonce_Id(photoId,id)
                .orElseThrow(() -> new ResourceNotFoundException("Photo introuvable."));
        if (offres.compterVisible(id) == 0) {
            if (!"AGENT".equals(utilisateur.getRole().getNom())) throw new ResourceNotFoundException("Photo introuvable.");
            annonces.consulterMonAnnonce(id);
        }
        verifierDocument(photo);
        try { return stockage.lire(photo.getDocument()); }
        catch (IOException e) { throw new ResourceNotFoundException("Photo indisponible."); }
    }

    @Transactional
    public AnnonceResponse enregistrer(Long id, AnnonceFormulaire formulaire, List<MultipartFile> fichiers,
            List<Long> retraits, String principale, String version) {
        // Le service F2 vérifie le rôle, le créateur, le statut, le bien et son affectation.
        var offre = id == null ? annonces.creerBrouillon(formulaire) : annonces.modifierBrouillon(id, formulaire);
        var liste = new ArrayList<>(photos.findByAnnonce_IdOrderByRang(offre.id()));
        String actuelle = String.join(",", liste.stream().map(p -> p.getId().toString()).toList());
        if (!actuelle.equals(version))
            throw new IllegalArgumentException("La galerie a changé. Rechargez le formulaire avant de recommencer.");
        var a = offres.getReferenceById(offre.id());
        var supprimer = new HashSet<>(retraits);
        if (supprimer.size() != retraits.size() || !liste.stream().map(PhotoAnnonce::getId).toList().containsAll(supprimer))
            throw new IllegalArgumentException("Sélection de photos invalide.");
        if (liste.size() - supprimer.size() + fichiers.size() > 10)
            throw new IllegalArgumentException("Une annonce accepte 10 photos au maximum.");
        PhotoAnnonce couverture = null;
        try {
            for (var photo : List.copyOf(liste)) {
                verifierDocument(photo);
                if (supprimer.contains(photo.getId())) {
                    stockage.retirer(photo.getDocument());
                    photos.delete(photo);
                    liste.remove(photo);
                } else if (("id-" + photo.getId()).equals(principale)) couverture = photo;
            }
            for (int i = 0; i < fichiers.size(); i++) {
                var photo = new PhotoAnnonce();
                photo.setAnnonce(a);
                photo.setDocument(stockage.creer(a, fichiers.get(i)));
                photo.setRang(liste.size());
                liste.add(photo);
                if (("new-" + i).equals(principale)) couverture = photo;
            }
        } catch (IOException | java.nio.file.InvalidPathException | SecurityException e) {
            org.slf4j.LoggerFactory.getLogger(PhotoAnnonceService.class)
                    .warn("Échec du stockage photo ({})", e.getClass().getSimpleName());
            throw new IllegalArgumentException("Stockage photo indisponible. Aucune modification enregistrée.", e);
        }
        if (!principale.isEmpty() && couverture == null)
            throw new IllegalArgumentException("Photo principale invalide.");
        if (couverture != null) {
            liste.remove(couverture);
            liste.addFirst(couverture);
        }
        for (int i = 0; i < liste.size(); i++) {
            var photo = liste.get(i);
            photo.setRang(i);
            if (photo.getId() == null) photos.save(photo);
        }
        return offre;
    }
}
