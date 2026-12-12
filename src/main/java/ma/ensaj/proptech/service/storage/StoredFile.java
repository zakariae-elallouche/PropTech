package ma.ensaj.proptech.service.storage;

public record StoredFile(
    String cleStockage,
    String nomOriginal,
    String typeContenu,
    long tailleOctets
) {}
