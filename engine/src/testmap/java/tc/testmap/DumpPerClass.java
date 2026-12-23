package tc.testmap;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;

/**
 * BUILD-18 C2: on the :engine:testMap classpath only (the testmap source set, registered in META-INF/services), and active only
 * when the test JVM has -Dtc.testmap.dir. After each top-level test class it dumps the JaCoCo agent's coverage to
 * &lt;dir&gt;/&lt;simple class name&gt;.exec and resets it. testMap forks a new JVM for every class, so a class also gets the
 * lines run once per JVM (data loading, caches) that an earlier class would otherwise have taken. BUILD-19: it also writes the
 * data entries the class read (tc.engine.data.DataReads) to &lt;dir&gt;/&lt;simple class name&gt;.data.
 * BUILD-29: a class with a failed test also gets &lt;dir&gt;/&lt;simple class name&gt;.failed: it stopped early, so its coverage is incomplete.
 */
public final class DumpPerClass implements TestExecutionListener {
    private final String dir = System.getProperty("tc.testmap.dir");

    @Override public void executionFinished(TestIdentifier id, TestExecutionResult result) {
        if (dir == null) return;
        if (result.getStatus() == TestExecutionResult.Status.FAILED) markFailed(id);
        if (!(id.getSource().orElse(null) instanceof ClassSource source)) return;
        String name = source.getClassName();
        if (name.contains("$")) return;                      // a nested class: its top-level class dumps
        try {
            Class<?> rt = Class.forName("org.jacoco.agent.rt.RT");   // on the system class path through -javaagent
            Object agent = rt.getMethod("getAgent").invoke(null);
            Method data = agent.getClass().getMethod("getExecutionData", boolean.class);
            byte[] exec = (byte[]) data.invoke(agent, true);
            String simple = name.substring(name.lastIndexOf('.') + 1);
            Path out = Path.of(dir, simple + ".exec");
            Files.createDirectories(out.getParent());
            // two classes with the same simple name (SultanateTest) append: JaCoCo reads concatenated exec files
            Files.write(out, exec, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            // BUILD-19: the data entries the class read (tc.engine.data.DataReads, on with -Dtc.testmap.data=true), one "file\tid" a line
            @SuppressWarnings("unchecked")
            java.util.List<String> reads = (java.util.List<String>) Class.forName("tc.engine.data.DataReads").getMethod("drain").invoke(null);
            Files.write(Path.of(dir, simple + ".data"), reads, java.nio.charset.StandardCharsets.UTF_8,
                java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
        } catch (ReflectiveOperationException | IOException e) {
            throw new IllegalStateException("testMap: cannot dump coverage for " + name, e);
        }
    }

    /** A failed test method, or a class whose setup failed. */
    private void markFailed(TestIdentifier id) {
        Object source = id.getSource().orElse(null);
        String name = source instanceof MethodSource m ? m.getClassName() : source instanceof ClassSource c ? c.getClassName() : null;
        if (name == null) return;
        String top = name.substring(name.lastIndexOf('.') + 1);
        if (top.contains("$")) top = top.substring(0, top.indexOf('$'));
        try {
            Files.createDirectories(Path.of(dir));
            Files.writeString(Path.of(dir, top + ".failed"), "");
        } catch (IOException e) {
            throw new IllegalStateException("testMap: cannot mark " + name + " as failed", e);
        }
    }
}
