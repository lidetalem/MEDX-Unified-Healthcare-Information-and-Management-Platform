package com.mednexus.attachment;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Optional;

/** Keeps the bytes of uploaded files, either in a local folder or in the database. */
@Component
public class AttachmentStorage {

    private final Path root;
    private final boolean inDatabase;
    private final JdbcTemplate jdbc;

    public AttachmentStorage(@Value("${app.storage.dir:uploads}") String dir,
                             @Value("${app.storage.type:disk}") String type,
                             JdbcTemplate jdbc) {
        this.root = Paths.get(dir).toAbsolutePath().normalize();
        this.inDatabase = "database".equalsIgnoreCase(type);
        this.jdbc = jdbc;
    }

    public void save(String key, InputStream in) throws IOException {
        if (inDatabase) {
            jdbc.update("INSERT INTO attachment_content (storage_key, data) VALUES (?, ?)", key, in.readAllBytes());
        } else {
            Files.createDirectories(root);
            Files.copy(in, root.resolve(key), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public Optional<Resource> load(String key) {
        if (inDatabase) {
            return jdbc.query("SELECT data FROM attachment_content WHERE storage_key = ?",
                            (rs, i) -> rs.getBytes(1), key)
                    .stream().findFirst().map(ByteArrayResource::new);
        }
        Path file = root.resolve(key).normalize();
        if (!file.startsWith(root) || !Files.exists(file)) return Optional.empty();
        return Optional.of(new FileSystemResource(file));
    }

    public void delete(String key) {
        if (inDatabase) {
            jdbc.update("DELETE FROM attachment_content WHERE storage_key = ?", key);
            return;
        }
        try {
            Files.deleteIfExists(root.resolve(key).normalize());
        } catch (IOException ignored) {
            // the database record is gone; a stray file is harmless
        }
    }
}
