package ma.ensaj.proptech.config;

import java.util.Set;

import lombok.Getter;
import lombok.Setter;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Positive;

import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@Component
@Validated
@ConfigurationProperties(prefix = "app.storage")
public class FileStorageProperties {

    @NotBlank
    private String location = "./uploads/documents";

    @Positive
    private long maxFileSize = 10 * 1024 * 1024;

    @NotEmpty
    private Set<String> allowedContentTypes = Set.of(
        "application/pdf",
        "image/jpeg",
        "image/png"
    );
}
