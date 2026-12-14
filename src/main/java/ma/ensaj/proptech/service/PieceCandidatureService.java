package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.*;
import ma.ensaj.proptech.dto.response.PieceResponse;
import ma.ensaj.proptech.entity.*;
import ma.ensaj.proptech.exception.*;
import ma.ensaj.proptech.repository.jpa.PieceCandidatureRepository;
import ma.ensaj.proptech.security.UtilisateurCourant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@Service @RequiredArgsConstructor @Transactional(readOnly=true)
public class PieceCandidatureService {
    private final CandidatureService candidatures;
    private final UtilisateurCourant courant;
    private final PieceCandidatureRepository pieces;
    private final ProducteurOutbox outbox;
    @Value("${proptech.documents.racine:}") private String racine;

    public List<PieceResponse> liste(Long dossier){
        candidatures.autoriser(dossier,false);
        return pieces.findByCandidatureIdAndContexteOrderById(dossier,ContexteDocument.CANDIDATURE)
                .stream().map(PieceResponse::depuis).toList();
    }

    private Path repertoire() throws IOException {
        if(racine.isBlank() || !Path.of(racine).isAbsolute())
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Stockage privé non configuré.");
        return Path.of(racine).toRealPath().resolve("pieces-candidatures");
    }

    @Transactional
    public PieceResponse ajouter(Long dossier,MultipartFile fichier) {
        var u=courant.exigerCandidat();
        var c=candidatures.autoriser(dossier,true);
        if(c.getStatut()!=StatutCandidature.SOUMISE && c.getStatut()!=StatutCandidature.EN_ETUDE)
            throw new ConflitMetierException("Le dossier est clôturé.");
        String nom=Objects.toString(fichier.getOriginalFilename(),"");
        if(nom.length()>180 || !nom.toLowerCase(Locale.ROOT).endsWith(".pdf") || nom.contains("/") || nom.contains("\\")
                || nom.chars().anyMatch(Character::isISOControl) || fichier.getSize()>1048576)
            throw new IllegalArgumentException("Un fichier PDF de 1 Mo maximum est requis.");
        try(var input=fichier.getInputStream()){
            byte[] contenu=input.readNBytes(1048577);
            if(contenu.length<5 || contenu.length>1048576 || !new String(contenu,0,5,StandardCharsets.US_ASCII).equals("%PDF-"))
                throw new IllegalArgumentException("Le fichier doit être un PDF de 1 Mo maximum.");
            Path dir=repertoire();
            Files.createDirectories(dir);
            if(Files.isSymbolicLink(dir)) throw new IOException("Répertoire invalide.");
            String cle=UUID.randomUUID().toString();
            Path fichierPrive=dir.resolve(cle);
            Files.createFile(fichierPrive);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){
                @Override public void afterCompletion(int status) {
                    if(status==STATUS_ROLLED_BACK) try{Files.deleteIfExists(fichierPrive);}catch(IOException e){throw new UncheckedIOException(e);}
                }
            });
            Files.write(fichierPrive,contenu,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);
            var d=new Document();
            d.setAuteur(u); d.setContexte(ContexteDocument.CANDIDATURE); d.setCandidatureId(dossier);
            d.setNomOriginal(nom); d.setCleStockage("pieces-candidatures/"+cle); d.setTypeContenu("application/pdf");
            d.setTailleOctets(contenu.length); d.setCreeLe(LocalDateTime.now()); pieces.save(d);
            outbox.pieceAjoutee(dossier,c.getAnnonce().getId(),c.getStatut());
            return PieceResponse.depuis(d);
        }catch(IOException e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Stockage privé indisponible.");}
    }

    public ResponseEntity<byte[]> telecharger(Long dossier,Long piece) {
        candidatures.autoriser(dossier,false);
        var d=pieces.findByIdAndCandidatureIdAndContexte(piece,dossier,ContexteDocument.CANDIDATURE)
                .orElseThrow(()->new ResourceNotFoundException("Pièce introuvable."));
        if(!d.getCleStockage().matches("pieces-candidatures/[0-9a-fA-F-]{36}"))
            throw new ResourceNotFoundException("Pièce hors du stockage de candidatures.");
        try{
            Path dir=repertoire();
            Path path=dir.resolve(d.getCleStockage().substring("pieces-candidatures/".length()));
            if(Files.isSymbolicLink(dir)|| !Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))
                throw new ResourceNotFoundException("Fichier privé introuvable.");
            try(var in=Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS)){
                byte[] donnees=in.readNBytes(1048577);
                if(donnees.length!=d.getTailleOctets() || donnees.length>1048576) throw new IOException();
                return ResponseEntity.ok().cacheControl(CacheControl.noStore()).contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .header(HttpHeaders.CONTENT_DISPOSITION,ContentDisposition.attachment().filename(d.getNomOriginal(),StandardCharsets.UTF_8).build().toString())
                        .body(donnees);
            }
        }catch(IOException e){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Stockage privé indisponible.");}
    }
}
