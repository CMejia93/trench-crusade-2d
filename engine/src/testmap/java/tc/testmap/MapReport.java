package tc.testmap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import org.jacoco.core.analysis.Analyzer;
import org.jacoco.core.analysis.CoverageBuilder;
import org.jacoco.core.analysis.ICounter;
import org.jacoco.core.analysis.ISourceFileCoverage;
import org.jacoco.core.data.ExecutionData;
import org.jacoco.core.tools.ExecFileLoader;

/**
 * BUILD-18 C2: turns the per-class .exec files of :engine:testMap into map.json for tools/quicktest.py:
 * {"commit", "built", "tests": [simple class names], "files": {repo path: [[first line, last line, [test indices]], ...]}}
 * where each range is a run of lines covered by the same tests. Args: exec dir, main classes dir, main source dir, out file, commit.
 * BUILD-19: also "data": {data file: {entry id: [test indices]}}, from the .data files DumpPerClass writes next to each .exec;
 * the id "*" lists the classes that read the whole file (walked its entries, or loaded a file recorded only as a whole).
 * BUILD-29: "failed": the classes with a failed test (.failed files), whose coverage is incomplete; quicktest.py always picks them.
 * The .exec, .data and .failed files may be those of several testMap shards put in one folder (.github/workflows/test-map.yml).
 */
public final class MapReport {
    public static void main(String[] args) throws IOException {
        Path execDir = Path.of(args[0]), classesDir = Path.of(args[1]), srcDir = Path.of(args[2]), out = Path.of(args[3]);
        String commit = args[4];
        Map<String, byte[]> classes = new HashMap<>();             // vm name -> bytes
        try (Stream<Path> s = Files.walk(classesDir)) {
            for (Path p : (Iterable<Path>) s.filter(p -> p.toString().endsWith(".class"))::iterator) {
                String vm = classesDir.relativize(p).toString().replace('\\', '/');
                classes.put(vm.substring(0, vm.length() - 6), Files.readAllBytes(p));
            }
        }
        Map<String, String> sources = sourceIndex(srcDir);
        List<String> tests = new ArrayList<>();
        Map<String, TreeMap<Integer, BitSet>> lines = new TreeMap<>();   // repo path -> line -> tests
        Map<String, TreeMap<String, BitSet>> data = new TreeMap<>();     // data file -> entry id -> tests (BUILD-19)
        List<Path> execs;
        try (Stream<Path> s = Files.list(execDir)) { execs = s.filter(p -> p.toString().endsWith(".exec")).sorted().toList(); }
        for (Path exec : execs) {
            int t = tests.size();
            String name = exec.getFileName().toString();
            tests.add(name.substring(0, name.length() - 5));
            Path reads = exec.resolveSibling(name.substring(0, name.length() - 5) + ".data");
            if (Files.exists(reads)) for (String r : Files.readAllLines(reads, StandardCharsets.UTF_8)) {
                int tab = r.indexOf('\t');
                if (tab > 0) data.computeIfAbsent(r.substring(0, tab), k -> new TreeMap<>()).computeIfAbsent(r.substring(tab + 1), k -> new BitSet()).set(t);
            }
            ExecFileLoader loader = new ExecFileLoader();
            loader.load(exec.toFile());
            CoverageBuilder cb = new CoverageBuilder();
            Analyzer analyzer = new Analyzer(loader.getExecutionDataStore(), cb);
            for (ExecutionData d : loader.getExecutionDataStore().getContents()) {
                byte[] bytes = classes.get(d.getName());
                if (bytes != null && d.hasHits()) analyzer.analyzeClass(bytes, d.getName());
            }
            for (ISourceFileCoverage f : cb.getSourceFiles()) {
                String path = sources.get(f.getPackageName() + "/" + f.getName());
                if (path == null) continue;
                TreeMap<Integer, BitSet> fl = lines.computeIfAbsent(path, k -> new TreeMap<>());
                for (int n = f.getFirstLine(); n >= 0 && n <= f.getLastLine(); n++) {
                    int st = f.getLine(n).getStatus();
                    if (st == ICounter.FULLY_COVERED || st == ICounter.PARTLY_COVERED) fl.computeIfAbsent(n, k -> new BitSet()).set(t);
                }
            }
        }
        StringBuilder sb = new StringBuilder("{\n \"commit\": \"").append(commit).append("\",\n \"built\": \"")
            .append(java.time.OffsetDateTime.now().withNano(0)).append("\",\n \"tests\": [");
        for (int i = 0; i < tests.size(); i++) sb.append(i == 0 ? "" : ", ").append('"').append(tests.get(i)).append('"');
        sb.append("],\n \"failed\": [");
        List<String> failed = tests.stream().distinct().filter(n -> Files.exists(execDir.resolve(n + ".failed"))).toList();
        for (int i = 0; i < failed.size(); i++) sb.append(i == 0 ? "" : ", ").append(quote(failed.get(i)));
        sb.append("],\n \"files\": {");
        boolean firstFile = true;
        for (var e : lines.entrySet()) {
            sb.append(firstFile ? "\n" : ",\n").append("  \"").append(e.getKey()).append("\": [");
            firstFile = false;
            int start = -1, prev = -1; BitSet set = null; boolean firstRange = true;
            for (var l : e.getValue().entrySet()) {
                if (set != null && l.getKey() == prev + 1 && l.getValue().equals(set)) { prev = l.getKey(); continue; }
                if (set != null) { range(sb, start, prev, set, firstRange); firstRange = false; }
                start = prev = l.getKey(); set = l.getValue();
            }
            if (set != null) range(sb, start, prev, set, firstRange);
            sb.append("]");
        }
        sb.append("\n },\n \"data\": {");
        boolean firstData = true;
        for (var e : data.entrySet()) {
            sb.append(firstData ? "\n" : ",\n").append("  \"").append(e.getKey()).append("\": {");
            firstData = false;
            boolean firstId = true;
            for (var id : e.getValue().entrySet()) {
                sb.append(firstId ? "" : ", ").append(quote(id.getKey())).append(": [");
                sb.append(String.join(", ", id.getValue().stream().mapToObj(Integer::toString).toList())).append("]");
                firstId = false;
            }
            sb.append("}");
        }
        sb.append("\n }\n}\n");
        Files.createDirectories(out.getParent());
        Files.writeString(out, sb, StandardCharsets.UTF_8);
        System.out.printf("testMap: %d test classes, %d source files, %d data files -> %s%n", tests.size(), lines.size(), data.size(), out);
    }

    /** A JSON string: data ids are plain, but a model key can carry anything a test asked for. */
    private static String quote(String v) {
        StringBuilder q = new StringBuilder("\"");
        for (char c : v.toCharArray()) {
            if (c == '"' || c == '\\') q.append('\\').append(c);
            else if (c < 0x20) q.append(String.format("\\u%04x", (int) c));
            else q.append(c);
        }
        return q.append('"').toString();
    }

    private static void range(StringBuilder sb, int a, int b, BitSet set, boolean first) {
        sb.append(first ? "" : ", ").append('[').append(a).append(", ").append(b).append(", [");
        sb.append(String.join(", ", set.stream().mapToObj(Integer::toString).toList())).append("]]");
    }

    /** "tc/engine/sim/GameState.kt" (package path + file name, as JaCoCo names a source) -> repo path. */
    private static Map<String, String> sourceIndex(Path srcDir) throws IOException {
        Map<String, String> m = new HashMap<>();
        Path root = srcDir.toAbsolutePath();
        while (root.getParent() != null && !Files.exists(root.resolve("settings.gradle.kts"))) root = root.getParent();
        try (Stream<Path> s = Files.walk(srcDir)) {
            for (Path p : (Iterable<Path>) s.filter(p -> p.toString().endsWith(".kt"))::iterator) {
                String pkg = "";
                for (String line : Files.readAllLines(p, StandardCharsets.UTF_8)) {
                    String t = line.trim();
                    if (t.startsWith("package ")) { pkg = t.substring(8).trim().replace('.', '/'); break; }
                }
                String rel = root.relativize(p.toAbsolutePath()).toString().replace('\\', '/');
                m.put(pkg + "/" + p.getFileName(), rel);
            }
        }
        return m;
    }
}
