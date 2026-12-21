package dev.mite.patcher.gradle;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** Pin the entire original installer, including the non-class files ignored by PatchFiles. */
final class R196Installer {
    private static final long SIZE = 9_562_880;
    private static final String SHA256 = "fb7ad265d05749e0cd1e54938f6c36ecbe9ea1d4d90d4a04c519615e1e0218c3";

    private R196Installer() {}

    static void verify(Path archive) throws IOException {
        if (!Files.isRegularFile(archive) || Files.size(archive) != SIZE) {
            throw new IOException("Unexpected size for MITE 1.6.4 R196 Maven installer: " + archive);
        }
        try (var stream = new DigestInputStream(Files.newInputStream(archive), MessageDigest.getInstance("SHA-256"))) {
            stream.transferTo(OutputStream.nullOutputStream());
            if (!SHA256.equals(HexFormat.of().formatHex(stream.getMessageDigest().digest()))) {
                throw new IOException("SHA-256 mismatch for MITE 1.6.4 R196 Maven installer: " + archive);
            }
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
