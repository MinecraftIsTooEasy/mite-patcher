package dev.mite.patcher.gradle;

import net.fabricmc.accesswidener.AccessWidener;
import net.fabricmc.accesswidener.AccessWidenerClassVisitor;
import net.fabricmc.accesswidener.AccessWidenerReader;
import net.fabricmc.tinyremapper.NonClassCopyMode;
import net.fabricmc.tinyremapper.OutputConsumerPath;
import net.fabricmc.tinyremapper.TinyRemapper;
import net.fabricmc.tinyremapper.TinyUtils;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.workers.WorkAction;
import org.gradle.workers.WorkParameters;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.jar.JarFile;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Runs with the consuming project's mapping, ASM and access-widener versions. */
public abstract class TransformWork implements WorkAction<TransformWork.Parameters> {
    public interface Parameters extends WorkParameters {
        Property<TransformMite.Operation> getOperation();
        RegularFileProperty getInputJar();
        RegularFileProperty getRules();
        RegularFileProperty getOutputJar();
    }

    @Override
    public void execute() {
        var params = getParameters();
        Path source = params.getInputJar().get().getAsFile().toPath();
        Path rules = params.getRules().get().getAsFile().toPath();
        Path target = params.getOutputJar().get().getAsFile().toPath();
        try {
            if (Files.exists(target) && (Files.isSameFile(source, target) || Files.isSameFile(rules, target))) {
                throw new IOException("Task output must be separate from the inputs: " + target);
            }
            Path work = Files.createTempDirectory(Files.createDirectories(target.getParent()), "transform-");
            Path staged = work.resolve("game.jar");
            try {
                switch (params.getOperation().get()) {
                    case REMAP -> remap(source, rules, staged);
                    case WIDEN -> widen(source, rules, staged);
                }
                try (var jar = new JarFile(staged.toFile())) {
                    for (String name : List.of("Minecraft", "Block", "client/main/Main", "server/MinecraftServer")) {
                        if (jar.getEntry("net/minecraft/" + name + ".class") == null) {
                            throw new IOException("Missing named MITE class: " + name);
                        }
                    }
                }
                Files.move(staged, target, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(staged);
                Files.deleteIfExists(work);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void remap(Path source, Path rules, Path target) throws IOException {
        var remapper = TinyRemapper.newRemapper()
                .withMappings(TinyUtils.createTinyMappingProvider(rules, "official", "named"))
                .ignoreConflicts(true).checkPackageAccess(true).build();
        try (var writer = new OutputConsumerPath.Builder(target).build()) {
            writer.addNonClassFiles(source, NonClassCopyMode.UNCHANGED, remapper);
            remapper.readInputs(source);
            remapper.apply(writer);
        } finally {
            remapper.finish();
        }
    }

    private static void widen(Path source, Path rules, Path target) throws IOException {
        var widener = new AccessWidener();
        try (var reader = Files.newBufferedReader(rules)) {
            new AccessWidenerReader(widener).read(reader);
        }
        try (var jar = new JarFile(source.toFile());
             var out = new ZipOutputStream(Files.newOutputStream(target))) {
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                String name = entry.getName();
                var copy = new ZipEntry(name);
                copy.setTime(entry.getTime());
                out.putNextEntry(copy);
                try (var data = jar.getInputStream(entry)) {
                    if (name.endsWith(".class") && widener.getTargets().contains(
                            name.substring(0, name.length() - 6).replace('/', '.'))) {
                        var writer = new ClassWriter(0);
                        var visitor = AccessWidenerClassVisitor.createClassVisitor(Opcodes.ASM9, writer, widener);
                        new ClassReader(data).accept(visitor, 0);
                        out.write(writer.toByteArray());
                    } else {
                        data.transferTo(out);
                    }
                }
                out.closeEntry();
            }
        }
    }
}
