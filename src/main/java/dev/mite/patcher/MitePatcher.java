package dev.mite.patcher;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Assembles only Minecraft 1.6.4 + the original MITE R196 client patch. */
public final class MitePatcher {
    private static final int OUTPUT_FILES = 2752;
    private static final int OUTPUT_BYTES = 8_976_381;
    private static final String OUTPUT_DIGEST = "70f6437b32bf23f044636f7217ae33539bca2e5e708a43a05eda4f1baeb679d2";
    private static final LocalDateTime ZIP_TIME = LocalDateTime.of(1980, 1, 2, 0, 0);

    private MitePatcher() {}

    public record Result(Path file, int replaced, int added, int retained, String sha256) {}

    /** Use the local launcher installation without network access. */
    public static Result patch(Path patch, Path output) throws IOException {
        return patch(Vanilla.findClient(), patch, output);
    }

    /** The explicit client path never falls back to the network. */
    public static Result patch(Path client, Path patch, Path output) throws IOException {
        Path target = newTarget(output);
        return assemble(Vanilla.local(client), PatchFiles.load(patch), target);
    }

    /** Fetches the pinned client from Mojang only after validating the local patch. */
    public static Result downloadAndPatch(Path patch, Path output) throws IOException {
        Path target = newTarget(output);
        var classes = PatchFiles.load(patch);
        return assemble(Vanilla.download(), classes, target);
    }

    private static Path newTarget(Path output) throws IOException {
        Path target = output.toAbsolutePath().normalize();
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Output already exists: " + target);
        return target;
    }

    private static Result assemble(byte[] client, Map<String, byte[]> patch, Path target) throws IOException {
        Map<String, byte[]> files = new TreeMap<>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(client))) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                String name = entry.getName();
                if (entry.isDirectory() || name.startsWith("META-INF/")) continue;
                checkName(name);
                if (files.putIfAbsent(name, zip.readAllBytes()) != null) throw new IOException("Duplicate file: " + name);
            }
        }
        int retained = 0;
        for (String name : files.keySet()) {
            if (name.endsWith(".class") && !patch.containsKey(name)) retained++;
        }
        int replaced = 0;
        for (var entry : patch.entrySet()) {
            if (files.put(entry.getKey(), entry.getValue()) != null) replaced++;
        }
        Path parent = Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(parent, ".mite-", ".tmp");
        try {
            write(temp, files);
            String sha = verify(temp);
            Files.move(temp, target);
            return new Result(target, replaced, patch.size() - replaced, retained, sha);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    // A fixed local timestamp and STORED entries make the output independent of zlib and timezone.
    static void write(Path output, Map<String, byte[]> files) throws IOException {
        try (var zip = new ZipOutputStream(new java.io.BufferedOutputStream(Files.newOutputStream(output)))) {
            for (var file : new TreeMap<>(files).entrySet()) {
                byte[] data = file.getValue();
                var crc = new CRC32();
                crc.update(data);
                var entry = new ZipEntry(file.getKey());
                entry.setMethod(ZipEntry.STORED);
                entry.setSize(data.length);
                entry.setCrc(crc.getValue());
                entry.setTimeLocal(ZIP_TIME);
                zip.putNextEntry(entry);
                zip.write(data);
                zip.closeEntry();
            }
        }
    }

    /** Validates the complete R196 entry set and returns the SHA-256 of the supplied archive. */
    public static String verify(Path jar) throws IOException {
        if (Files.size(jar) > 16 * 1024 * 1024) throw new IOException("R196 archive too large: " + jar);
        Map<String, byte[]> files = new TreeMap<>();
        int remaining = OUTPUT_BYTES;
        try (var zip = new ZipFile(jar.toFile())) {
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                checkName(name);
                if (files.size() >= OUTPUT_FILES || entry.getSize() > remaining) throw new IOException("Unexpected entry: " + name);
                try (InputStream in = zip.getInputStream(entry)) {
                    byte[] data = in.readNBytes(remaining + 1);
                    remaining -= data.length;
                    if (remaining < 0 || data.length != entry.getSize()) throw new IOException("Invalid size: " + name);
                    var crc = new CRC32();
                    crc.update(data);
                    if (crc.getValue() != entry.getCrc()) throw new IOException("CRC mismatch: " + name);
                    if (files.putIfAbsent(name, data) != null) throw new IOException("Duplicate entry: " + name);
                }
            }
        }
        if (remaining != 0 || files.size() != OUTPUT_FILES || !digest(files).equals(OUTPUT_DIGEST)) {
            throw new IOException("Content does not match Minecraft 1.6.4 + MITE R196: " + jar);
        }
        return sha256(Files.readAllBytes(jar));
    }

    static void checkName(String name) throws IOException {
        if (name.contains("\\") || name.contains(":") || name.indexOf(0) >= 0) throw new IOException("Unsafe path: " + name);
        for (String segment : name.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) throw new IOException("Unsafe path: " + name);
        }
    }

    // Canonical content hash ignores ZIP ordering, compression and timestamps.
    static String digest(Map<String, byte[]> files) {
        MessageDigest hash = hasher();
        new TreeMap<>(files).forEach((name, data) -> {
            hash.update(name.getBytes(StandardCharsets.UTF_8));
            hash.update((byte) 0);
            hash.update(hasher().digest(data));
        });
        return HexFormat.of().formatHex(hash.digest());
    }

    static String sha256(byte[] data) {
        return HexFormat.of().formatHex(hasher().digest(data));
    }

    private static MessageDigest hasher() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }
}
