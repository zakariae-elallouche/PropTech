package ma.ensaj.proptech.service.storage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import ma.ensaj.proptech.config.FileStorageProperties;
import ma.ensaj.proptech.exception.FileStorageException;
import ma.ensaj.proptech.exception.InvalidFileException;
import ma.ensaj.proptech.exception.ResourceNotFoundException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LocalFileStorageServiceTest {
    @TempDir Path directory;
    private FileStorageProperties properties;
    private LocalFileStorageService service;
    private static final byte[] PDF = "%PDF-1.7\nexample".getBytes(StandardCharsets.US_ASCII);
    private static final String MISSING_KEY = "00000000-0000-0000-0000-000000000000.pdf";

    @BeforeEach
    void setUp() {
        properties = new FileStorageProperties();
        properties.setLocation(directory.resolve("documents").toString());
        service = new LocalFileStorageService(properties);
        service.init();
    }

    @Test
    void shouldStoreLoadAndDeletePdf() throws Exception {
        StoredFile stored = service.store(new MockMultipartFile("file", " plan.pdf ", "text/plain", PDF));
        assertEquals("plan.pdf", stored.nomOriginal());
        assertEquals("application/pdf", stored.typeContenu());
        assertEquals(PDF.length, stored.tailleOctets());
        assertTrue(stored.cleStockage().matches("[0-9a-f-]{36}\\.pdf"));
        assertTrue(service.exists(stored.cleStockage()));
        try (InputStream input = service.load(stored.cleStockage()).getInputStream()) {
            assertArrayEquals(PDF, input.readAllBytes());
        }
        service.delete(stored.cleStockage());
        assertFalse(service.exists(stored.cleStockage()));
        assertDoesNotThrow(() -> service.delete(stored.cleStockage()));
    }

    @Test
    void shouldGenerateUniqueStorageKeys() throws IOException {
        StoredFile first = service.store(new MockMultipartFile("file", "plan.pdf", "application/pdf", PDF));
        StoredFile second = service.store(new MockMultipartFile("file", "plan.pdf", "application/pdf", PDF));
        assertNotEquals(first.cleStockage(), second.cleStockage());
        assertArrayEquals(PDF, Files.readAllBytes(directory.resolve("documents").resolve(first.cleStockage())));
        assertArrayEquals(PDF, Files.readAllBytes(directory.resolve("documents").resolve(second.cleStockage())));
    }

    @Test
    void shouldDetectJpegAndPngFromSignatures() {
        byte[] jpeg = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0};
        byte[] png = {(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a};
        StoredFile first = service.store(new MockMultipartFile("file", "photo.bin", "text/plain", jpeg));
        StoredFile second = service.store(new MockMultipartFile("file", "photo.bin", "text/plain", png));
        assertEquals("image/jpeg", first.typeContenu());
        assertTrue(first.cleStockage().endsWith(".jpg"));
        assertEquals("image/png", second.typeContenu());
        assertTrue(second.cleStockage().endsWith(".png"));
        assertNotEquals(first.cleStockage(), second.cleStockage());
    }

    @Test
    void shouldRejectNullAndEmptyFiles() {
        assertThrows(InvalidFileException.class, () -> service.store(null));
        assertThrows(InvalidFileException.class, () -> service.store(
            new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0])));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "../file.pdf", "dir/file.pdf", "dir\\file.pdf", "C:file.pdf", ".", "..", "bad\nname.pdf"})
    void shouldRejectInvalidOriginalNames(String name) throws IOException {
        assertThrows(InvalidFileException.class, () -> service.store(
            new MockMultipartFile("file", name, "application/pdf", PDF)));
        assertStorageEmpty();
    }

    @Test
    void shouldRejectLongOriginalName() {
        assertThrows(InvalidFileException.class, () -> service.store(
            new MockMultipartFile("file", "a".repeat(256), "application/pdf", PDF)));
    }

    @Test
    void shouldRejectSpoofedMimeTypeAndDisallowedType() {
        assertThrows(InvalidFileException.class, () -> service.store(
            new MockMultipartFile("file", "fake.pdf", "application/pdf", new byte[]{1, 2, 3})));
        properties.setAllowedContentTypes(Set.of("image/png"));
        assertThrows(InvalidFileException.class, () -> service.store(
            new MockMultipartFile("file", "file.pdf", "application/pdf", PDF)));
    }

    @Test
    void shouldEnforceDeclaredSizeAndAllowExactLimit() {
        properties.setMaxFileSize(PDF.length - 1);
        assertThrows(InvalidFileException.class, () -> service.store(
            new MockMultipartFile("file", "file.pdf", "application/pdf", PDF)));
        properties.setMaxFileSize(PDF.length);
        assertEquals(PDF.length, service.store(
            new MockMultipartFile("file", "file.pdf", "application/pdf", PDF)).tailleOctets());
    }

    @Test
    void shouldEnforceActualSizeAndCleanPartialFile() throws Exception {
        properties.setMaxFileSize(8);
        MultipartFile file = mock(MultipartFile.class);
        when(file.getOriginalFilename()).thenReturn("file.pdf");
        when(file.getSize()).thenReturn(1L);
        when(file.getInputStream()).thenAnswer(invocation -> new ByteArrayInputStream(PDF));
        assertThrows(InvalidFileException.class, () -> service.store(file));
        assertStorageEmpty();
    }

    @Test
    void shouldCleanFileAfterReadFailure() throws Exception {
        MultipartFile file = mock(MultipartFile.class);
        when(file.getOriginalFilename()).thenReturn("file.pdf");
        when(file.getSize()).thenReturn(1L);
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("Read failure");
            }
        };
        when(file.getInputStream()).thenReturn(new ByteArrayInputStream(PDF), broken);
        assertThrows(FileStorageException.class, () -> service.store(file));
        assertStorageEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"../file.pdf", "C:\\file.pdf", "file.pdf", "00000000-0000-0000-0000-000000000000.exe"})
    void shouldRejectInvalidKeysForEveryOperation(String key) {
        assertThrows(FileStorageException.class, () -> service.load(key));
        assertThrows(FileStorageException.class, () -> service.exists(key));
        assertThrows(FileStorageException.class, () -> service.delete(key));
    }

    @Test
    void shouldHandleMissingFile() {
        assertFalse(service.exists(MISSING_KEY));
        assertThrows(ResourceNotFoundException.class, () -> service.load(MISSING_KEY));
        assertDoesNotThrow(() -> service.delete(MISSING_KEY));
    }

    @Test
    void shouldRejectStorageLocationThatIsAFile() throws IOException {
        Path file = Files.createFile(directory.resolve("not-a-directory"));
        properties.setLocation(file.toString());
        assertThrows(FileStorageException.class, () -> new LocalFileStorageService(properties).init());
    }

    private void assertStorageEmpty() throws IOException {
        try (var files = Files.list(directory.resolve("documents"))) {
            assertEquals(0, files.count());
        }
    }
}
