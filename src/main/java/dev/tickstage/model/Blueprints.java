package dev.tickstage.model;

import java.io.IOException;
import java.nio.file.*;
import java.util.Comparator;
import java.util.concurrent.TimeUnit;

/** Runs off the server thread. Only the executable inside the distribution is trusted. */
final class Blueprints {
    private final Path root;
    private Process running;
    private boolean stopped;
    private boolean populated;

    Blueprints(Path root) { this.root = root; }

    synchronized void stop() {
        stopped = true;
        if (running != null) running.destroyForcibly();
    }

    record Result(Catalog catalog, Path zip) {}

    Result load() throws IOException {
        Path input = Files.createDirectories(root.resolve("blueprints"));
        boolean build;
        try (var paths = Files.walk(input)) {
            build = paths.anyMatch(p -> p.getFileName().toString().endsWith(".bbmodel"));
        }
        Path work = Files.createTempDirectory(root, ".build-");
        try {
            Path output = work.resolve("output");
            boolean empty = !build && !populated && Files.notExists(root.resolve("compiled"));
            if (empty) {
                Files.createDirectory(output);
                try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(output.resolve("resources.zip")))) {
                    var entry = new java.util.zip.ZipEntry("pack.mcmeta");
                    entry.setTime(0);
                    zip.putNextEntry(entry);
                    zip.write("""
                            {"pack":{"description":"Tickstage Model","min_format":75,"max_format":75}}
                            """.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
            } else if (build) {
                compile(work, input, output);
            } else {
                // Validate and publish the same bytes. Operators can replace compiled/ at any time.
                Files.createDirectory(output);
                Path source = root.resolve("compiled");
                for (String file : new String[]{"models.json", "resources.zip"})
                    Files.copy(source.resolve(file), output.resolve(file));
            }
            Catalog next = empty ? Catalog.empty(output) : Catalog.load(output);
            MotionMix.apply(input,next);
            next=PackSounds.append(root.resolve("vanilla"),output.resolve("resources.zip"),next);
            Path packs = Files.createDirectories(root.resolve("packs"));
            Files.move(output.resolve("resources.zip"), packs.resolve(next.sha1() + ".zip"),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            populated = !empty;
            return new Result(next, packs.resolve(next.sha1() + ".zip"));
        } finally {
            try (var files = Files.walk(work)) {
                for (var file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
    }

    private void compile(Path work, Path input, Path output) throws IOException {
        Path binary = work.resolve("modelc");
        try (var in = Blueprints.class.getResourceAsStream("/tickstage-modelc")) {
            if (in == null) throw new IOException("Use the platform JAR or install a precompiled catalog");
            Files.copy(in, binary);
        }
        if (!binary.toFile().setExecutable(true, true)) throw new IOException("Cannot enable model compiler");
        Process process;
        synchronized (this) {
            if (stopped) throw new IOException("Plugin disabled");
            process = new ProcessBuilder(binary.toString(), input.toString(), output.toString())
                .redirectErrorStream(true).redirectOutput(root.resolve("compiler.log").toFile()).start();
            running = process;
        }
        try {
            if (!process.waitFor(90, TimeUnit.SECONDS)) throw new IOException("Compilation timed out");
            if (process.exitValue() != 0) throw new IOException("Compilation failed, see compiler.log");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Compilation interrupted", e);
        } finally {
            if (process.isAlive()) process.destroyForcibly();
            synchronized (this) { running = null; }
        }
    }
}
