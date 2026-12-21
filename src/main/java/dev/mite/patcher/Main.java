package dev.mite.patcher;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.HashSet;

public final class Main {
    private static final String HELP = """
            MITE Patcher | Minecraft 1.6.4 + MITE R196
            java -jar mite-patcher.jar --patch <directory-or-zip> --output <new.jar>
                                       [--minecraft-jar <client.jar> | --download]
            java -jar mite-patcher.jar --verify <patched.jar>

            --patch, --patch-dir   Local class folder, installer directory or ZIP
            --minecraft-jar        Use a specific unmodified Minecraft 1.6.4 client
            --download             Fetch the vanilla client from Mojang into memory
            --output               Write a new JAR without overwriting existing files
            --verify               Check an assembled R196 JAR without patching
            --help, -h             Show this help

            Default: look for 1.6.4 in the local Minecraft launcher directory. No network.
            """;

    private Main() {}

    public static void main(String[] args) {
        System.exit(run(args, System.out, System.err));
    }

    static int run(String[] args, PrintStream out, PrintStream err) {
        try {
            if (args.length == 0 || (args.length == 1 && (args[0].equals("-h") || args[0].equals("--help")))) {
                out.print(HELP);
                return args.length == 0 ? 2 : 0;
            }
            if (args.length == 2 && args[0].equals("--verify")) {
                String hash = MitePatcher.verify(Path.of(args[1]));
                out.println("Verified Minecraft 1.6.4 + MITE R196. SHA-256 " + hash);
                return 0;
            }
            Path patch = null, output = null, client = null;
            var seen = new HashSet<String>();
            for (int i = 0; i < args.length; i++) {
                String flag = args[i].equals("--patch-dir") ? "--patch" : args[i];
                if (!seen.add(flag)) throw new IllegalArgumentException("Duplicate option " + flag);
                if (flag.equals("--download")) continue;
                if (++i == args.length || args[i].startsWith("--") || args[i].isBlank()) {
                    throw new IllegalArgumentException("Expected a path after " + flag);
                }
                Path value = Path.of(args[i]);
                switch (flag) {
                    case "--patch" -> patch = value;
                    case "--output" -> output = value;
                    case "--minecraft-jar" -> client = value;
                    default -> throw new IllegalArgumentException("Unknown option " + flag);
                }
            }
            if (patch == null || output == null) throw new IllegalArgumentException("--patch and --output are required");
            MitePatcher.Result result;
            if (seen.contains("--download")) {
                if (client != null) throw new IllegalArgumentException("Choose either --download or --minecraft-jar");
                result = MitePatcher.downloadAndPatch(patch, output);
            } else {
                if (client == null) client = Vanilla.findClient();
                out.println("Vanilla client: " + client);
                result = MitePatcher.patch(client, patch, output);
            }
            out.printf("MITE R196: %d replaced, %d added, %d retained%n", result.replaced(), result.added(), result.retained());
            out.println("Output: " + result.file());
            out.println("SHA-256 " + result.sha256());
            return 0;
        } catch (IllegalArgumentException e) {
            err.println("Invalid arguments: " + e.getMessage() + ". See --help.");
            return 2;
        } catch (IOException | UncheckedIOException e) {
            err.println("Patch error: " + e.getMessage());
            return 1;
        }
    }
}
