package dev.mite.patcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipFile;

/** Reads the installer as data only. No installer scripts are executed or extracted. */
final class PatchFiles {
    static final int COUNT = 1186;
    static final String DIGEST = "b553fc8676aa2a04cafe2e96fbf7b9a125e51104d9c890f4155218ec95b1ebfe";
    private final Map<String, byte[]> classes = new TreeMap<>();
    private int remaining = 5_652_919;

    private PatchFiles() {}

    static Map<String, byte[]> load(Path input) throws IOException {
        PatchFiles patch = new PatchFiles();
        if (Files.isDirectory(input)) {
            patch.readDirectory(input);
        } else {
            patch.readArchive(input);
        }
        if (patch.classes.size() != COUNT || !MitePatcher.digest(patch.classes).equals(DIGEST)) {
            throw new IOException("Expected the original R196 class set (" + COUNT + " classes). Found "
                    + patch.classes.size() + " classes with missing, extra or modified content.");
        }
        return patch.classes;
    }

    private void readDirectory(Path root) throws IOException {
        // Accept class/ itself, its parent, or the root of the original installation kit.
        if (Files.isDirectory(root.resolve("1.6.4-MITE"), LinkOption.NOFOLLOW_LINKS)) {
            root = root.resolve("1.6.4-MITE");
        }
        if (Files.isDirectory(root.resolve("class"), LinkOption.NOFOLLOW_LINKS)) root = root.resolve("class");
        try (var paths = Files.walk(root)) {
            var iterator = paths.iterator();
            while (iterator.hasNext()) {
                Path file = iterator.next();
                if (Files.isSymbolicLink(file)) throw new IOException("Unexpected symbolic link: " + file);
                if (!file.toString().endsWith(".class") || !Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) continue;
                try (InputStream in = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                    add(root.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/"), in);
                }
            }
        }
    }

    private void readArchive(Path input) throws IOException {
        try (ZipFile zip = new ZipFile(input.toFile())) {
            String prefix = null;
            var entries = zip.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                String name = entry.getName();
                if (!name.endsWith(".class") || name.startsWith("__MACOSX/")) continue;
                MitePatcher.checkName(name);
                int marker = ("/" + name).lastIndexOf("/class/");
                String base = marker < 0 ? "" : name.substring(0, marker + "class/".length());
                if (prefix != null && !prefix.equals(base)) throw new IOException("Multiple class roots in " + input);
                prefix = base;
                try (InputStream in = zip.getInputStream(entry)) {
                    add(name.substring(base.length()), in);
                }
            }
        }
    }

    private void add(String name, InputStream in) throws IOException {
        MitePatcher.checkName(name);
        if (classes.containsKey(name)) throw new IOException("Duplicate patch class: " + name);
        if (classes.size() >= COUNT) throw new IOException("Too many patch classes for R196");
        byte[] data = in.readNBytes(Math.min(remaining, 256 * 1024) + 1);
        remaining -= data.length;
        if (remaining < 0 || data.length > 256 * 1024) throw new IOException("R196 patch is oversized: " + name);
        if (data.length < 4 || data[0] != (byte) 0xca || data[1] != (byte) 0xfe
                || data[2] != (byte) 0xba || data[3] != (byte) 0xbe) {
            throw new IOException("Invalid class file: " + name);
        }
        classes.put(name, data);
    }
}
