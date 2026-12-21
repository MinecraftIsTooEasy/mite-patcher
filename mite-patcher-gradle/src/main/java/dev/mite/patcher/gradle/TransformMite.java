package dev.mite.patcher.gradle;

import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Classpath;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
import org.gradle.api.tasks.OutputFile;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;
import org.gradle.work.DisableCachingByDefault;
import org.gradle.workers.WorkerExecutor;

import javax.inject.Inject;

@DisableCachingByDefault(because = "The transformed game must remain local")
public abstract class TransformMite extends DefaultTask {
    public enum Operation { REMAP, WIDEN }

    @Input public abstract Property<Operation> getOperation();
    @Classpath public abstract ConfigurableFileCollection getTools();
    @InputFile @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getInputJar();
    @InputFile @PathSensitive(PathSensitivity.NONE)
    public abstract RegularFileProperty getRules();
    @OutputFile public abstract RegularFileProperty getOutputJar();
    @Inject protected abstract WorkerExecutor getWorkers();

    @TaskAction
    public void transform() {
        if (getTools().isEmpty()) throw new GradleException("Configure mitePatcher.tools for " + getName());
        var queue = getWorkers().classLoaderIsolation(spec -> spec.getClasspath().from(getTools()));
        queue.submit(TransformWork.class, params -> {
            params.getOperation().set(getOperation());
            params.getInputJar().set(getInputJar());
            params.getRules().set(getRules());
            params.getOutputJar().set(getOutputJar());
        });
    }
}
