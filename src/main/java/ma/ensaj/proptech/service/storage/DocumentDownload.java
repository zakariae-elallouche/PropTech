package ma.ensaj.proptech.service.storage;

import org.springframework.core.io.Resource;

public record DocumentDownload(
    Resource resource,
    String nomOriginal,
    String typeContenu,
    long tailleOctets
) {}
