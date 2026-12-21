package dev.mite.patcher.gradle;

import org.gradle.api.Plugin;
import org.gradle.api.Project;

public final class MitePatcherPlugin implements Plugin<Project> {
    private static final String TASK_GROUP = "mite-patcher";

    @Override
    public void apply(Project project) {
        var extension = project.getExtensions().create("mitePatcher", MitePatcherExtension.class);
        var layout = project.getLayout();
        var providers = project.getProviders();
        var base = layout.getProjectDirectory();
        extension.getPatchSource().convention(providers.gradleProperty("mitePatchDir")
                .orElse(providers.environmentVariable("MITE_PATCH_DIR")).map(path -> base.file(path).getAsFile()));
        extension.getVanillaJar().convention(providers.gradleProperty("vanillaJar").map(base::file));
        extension.getPatchedJar().convention(providers.gradleProperty("mitePatchedJar").map(base::file));
        extension.getDownload().convention(providers.gradleProperty("miteAutoDownload").map(Boolean::parseBoolean).orElse(false));
        extension.getOutputJar().convention(layout.getBuildDirectory().file("mite-patcher/1.6.4-MITE.jar"));

        var installer = project.getConfigurations().create("miteInstaller", config -> {
            config.setDescription("Original MITE R196 installer ZIP, used only as patch data.");
            config.setCanBeResolved(true);
            config.setCanBeConsumed(false);
            config.setTransitive(false);
        });
        boolean offline = project.getGradle().getStartParameter().isOffline();
        var patch = project.getTasks().register("patchMite", PatchMite.class, task -> {
            task.setGroup(TASK_GROUP);
            task.setDescription("Assemble MITE R196 or import a verified Patcher JAR.");
            task.getPatchSource().convention(extension.getPatchSource());
            task.getPatchedJar().convention(extension.getPatchedJar());
            // Local inputs must work without a Maven installer or network connection.
            if (!extension.getPatchSource().isPresent() && !extension.getPatchedJar().isPresent()) {
                task.getInstaller().from(installer);
            }
            task.getVanillaJar().convention(extension.getVanillaJar());
            task.getDownload().convention(extension.getDownload());
            task.getOffline().set(offline);
            task.getOutputJar().convention(extension.getOutputJar());
        });
        var verify = project.getTasks().register("verifyMite", VerifyMite.class, task -> {
            task.setGroup(TASK_GROUP);
            task.setDescription("Verify every entry in the R196 JAR produced by patchMite.");
            task.getGameJar().convention(patch.flatMap(PatchMite::getOutputJar));
        });

        var named = project.getTasks().register("prepareMite", TransformMite.class, task -> {
            task.setGroup(TASK_GROUP);
            task.setDescription("Remap MITE R196 from official to named using Tiny mappings.");
            task.mustRunAfter(verify);
            task.getOperation().set(TransformMite.Operation.REMAP);
            task.getTools().from(extension.getTools());
            task.getInputJar().set(patch.flatMap(PatchMite::getOutputJar));
            task.getRules().set(extension.getMappings());
            task.getOutputJar().convention(layout.getBuildDirectory().file("generated/mite/1.6.4-MITE.jar"));
        });
        project.getTasks().register("applyAccessWidener", TransformMite.class, task -> {
            task.setGroup(TASK_GROUP);
            task.setDescription("Apply an access widener to the named MITE game for compilation.");
            task.getOperation().set(TransformMite.Operation.WIDEN);
            task.getTools().from(extension.getTools());
            task.getInputJar().set(named.flatMap(TransformMite::getOutputJar));
            task.getRules().set(extension.getAccessWidener());
            task.getOutputJar().convention(layout.getBuildDirectory().file("generated/1.6.4-MITE-aw.jar"));
        });
    }
}
