package org.immersiveportals.verification;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.api.EnvType;
import net.fabricmc.loader.impl.launch.knot.Knot;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * A standalone verification entrypoint, never packaged with the mod. Knot.init
 * installs Fabric's transformers but does not invoke Minecraft's main method.
 */
public final class MixinApplicationPreflight {
    private static final String MIXIN_ANNOTATION = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final int MAX_MIXINS = 1024;

    private record Origin(String config, String mixin) {}
    private record Result(String target, String status, String detail) {}

    private MixinApplicationPreflight() {}

    public static void main(String[] ignoredGameArguments) throws Exception {
        String sideName = requiredProperty("side");
        EnvType side = switch (sideName) {
            case "server" -> EnvType.SERVER;
            case "client" -> EnvType.CLIENT;
            default -> throw new IllegalArgumentException("Unknown audit side: " + sideName);
        };
        Path resources = Path.of(requiredProperty("resources"));
        List<Path> classes = Pattern.compile(Pattern.quote(File.pathSeparator))
            .splitAsStream(requiredProperty("classes")).map(Path::of).toList();
        Path report = Path.of(requiredProperty("report"));
        Files.createDirectories(report.toAbsolutePath().getParent());

        Map<String, List<Origin>> targets;
        try {
            targets = collectTargets(resources, classes, sideName);
        }
        catch (Exception e) {
            Files.writeString(report, "target\tconfig\tmixin\tstatus\tdetail\n" +
                "\t\t\tDISCOVERY_FAILED\t" + summary(e) + "\n", StandardCharsets.UTF_8);
            throw e;
        }

        boolean includeOptional = Boolean.getBoolean("immptl.mixinAudit.includeOptional");
        System.out.printf("Mixin preflight: side=%s, %s targets=%d%n", sideName,
            includeOptional ? "configured" : "required", targets.size());
        List<Result> results = new ArrayList<>();
        ClassLoader loader;
        try {
            loader = new Knot(side).init(new String[0]);
        }
        catch (Throwable failure) {
            rethrowFatal(failure);
            for (String target : targets.keySet()) {
                results.add(new Result(target, "BOOTSTRAP_FAILED", summary(failure)));
            }
            writeReport(report, targets, results);
            failure.printStackTrace(System.err);
            System.err.println("Knot bootstrap failed; report: " + report);
            System.exit(1);
            return;
        }

        for (String target : targets.keySet()) {
            try {
                // Defining the class applies mixins. Deliberately avoid target
                // static initialization, Minecraft main, graphics, and worlds.
                Class.forName(target, false, loader);
                results.add(new Result(target, "APPLIED", ""));
            }
            catch (Throwable failure) {
                rethrowFatal(failure);
                String detail = summary(failure);
                results.add(new Result(target, "FAILED", detail));
                System.err.printf("FAILED %s: %s%n", target, detail);
            }
        }

        writeReport(report, targets, results);
        long failed = results.stream().filter(result -> !result.status.equals("APPLIED")).count();
        System.out.printf("Mixin preflight %s: %d/%d targets applied; report: %s%n",
            sideName, targets.size() - failed, targets.size(), report);
        System.out.println("Scope: " + (includeOptional ? "configured core/optional" : "required")
            + " target transformation only; mod init, rendering and gameplay are not checked. "
            + "Dependencies may run preLaunch callbacks.");
        System.exit(failed == 0 ? 0 : 1);
    }

    private static Map<String, List<Origin>> collectTargets(
        Path resources, List<Path> classDirectories, String side
    ) throws IOException {
        Map<String, List<Origin>> targets = new LinkedHashMap<>();
        JsonObject manifest = readJson(resources.resolve("fabric.mod.json"));
        int count = 0;
        for (JsonElement entry : manifest.getAsJsonArray("mixins")) {
            String configName;
            if (entry.isJsonPrimitive()) {
                configName = entry.getAsString();
            }
            else {
                JsonObject definition = entry.getAsJsonObject();
                if (definition.has("environment") &&
                    !definition.get("environment").getAsString().equals("*") &&
                    !definition.get("environment").getAsString().equals(side)) {
                    continue;
                }
                configName = definition.get("config").getAsString();
            }
            JsonObject config = readJson(resources.resolve(configName));
            // These are only applied, and only required, while the mod they integrate with is present.
            boolean needsOtherMod = config.has("plugin")
                && config.get("plugin").getAsString().equals("qouteall.imm_ptl.core.compat.IPCompatMixinPlugin");
            if ((needsOtherMod || !config.has("required") || !config.get("required").getAsBoolean())
                && !Boolean.getBoolean("immptl.mixinAudit.includeOptional")) {
                continue;
            }
            String packageName = config.get("package").getAsString();
            for (String section : List.of("mixins", side)) {
                if (!config.has(section)) {
                    continue;
                }
                for (JsonElement name : config.getAsJsonArray(section)) {
                    if (++count > MAX_MIXINS) {
                        throw new IOException("Audit input exceeds " + MAX_MIXINS + " mixins");
                    }
                    String mixinName = packageName + "." + name.getAsString();
                    ClassNode mixin = readClass(classDirectories, mixinName);
                    AnnotationNode annotation = findMixinAnnotation(mixin);
                    List<String> mixinTargets = annotationTargets(annotation);
                    if (mixinTargets.isEmpty()) {
                        throw new IOException("No @Mixin targets in " + mixinName);
                    }
                    for (String target : mixinTargets) {
                        targets.computeIfAbsent(target, ignored -> new ArrayList<>())
                            .add(new Origin(configName, mixinName));
                    }
                }
            }
        }
        if (targets.isEmpty()) {
            throw new IOException("No required mixin targets found for " + side);
        }
        return targets;
    }

    private static JsonObject readJson(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            try (var stream = MixinApplicationPreflight.class.getClassLoader()
                .getResourceAsStream(path.getFileName().toString())) {
                if (stream == null) throw new IOException("Missing mixin resource: " + path);
                try (var reader = new java.io.InputStreamReader(stream, StandardCharsets.UTF_8)) {
                    return JsonParser.parseReader(reader).getAsJsonObject();
                }
            }
        }
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    private static ClassNode readClass(List<Path> directories, String name) throws IOException {
        String relative = name.replace('.', '/') + ".class";
        for (Path directory : directories) {
            Path path = directory.resolve(relative);
            if (Files.isRegularFile(path)) {
                ClassNode node = new ClassNode();
                new ClassReader(Files.readAllBytes(path)).accept(node,
                    ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                return node;
            }
        }
        throw new IOException("Configured mixin has no compiled main class: " + name);
    }

    private static AnnotationNode findMixinAnnotation(ClassNode node) throws IOException {
        for (List<AnnotationNode> annotations : List.of(
            node.visibleAnnotations == null ? List.<AnnotationNode>of() : node.visibleAnnotations,
            node.invisibleAnnotations == null ? List.<AnnotationNode>of() : node.invisibleAnnotations
        )) {
            for (AnnotationNode annotation : annotations) {
                if (annotation.desc.equals(MIXIN_ANNOTATION)) {
                    return annotation;
                }
            }
        }
        throw new IOException("Configured class has no @Mixin annotation: " + node.name);
    }

    private static List<String> annotationTargets(AnnotationNode annotation) {
        List<String> targets = new ArrayList<>();
        if (annotation.values != null) {
            for (int i = 0; i < annotation.values.size(); i += 2) {
                String key = (String) annotation.values.get(i);
                if (!key.equals("value") && !key.equals("targets")) {
                    continue;
                }
                for (Object value : (List<?>) annotation.values.get(i + 1)) {
                    targets.add(value instanceof Type type ? type.getClassName() : value.toString());
                }
            }
        }
        return targets;
    }

    private static void writeReport(
        Path path, Map<String, List<Origin>> targets, List<Result> results
    ) throws IOException {
        StringBuilder text = new StringBuilder("target\tconfig\tmixin\tstatus\tdetail\n");
        for (Result result : results) {
            for (Origin origin : targets.get(result.target)) {
                text.append(result.target).append('\t').append(origin.config).append('\t')
                    .append(origin.mixin).append('\t').append(result.status).append('\t')
                    .append(result.detail).append('\n');
            }
        }
        Files.writeString(path, text, StandardCharsets.UTF_8);
    }

    private static String summary(Throwable failure) {
        StringBuilder text = new StringBuilder();
        Throwable current = failure;
        for (int i = 0; current != null && i < 8; i++, current = current.getCause()) {
            if (i != 0) {
                text.append(" -> ");
            }
            text.append(current.getClass().getSimpleName()).append(": ").append(current.getMessage());
        }
        String result = text.toString().replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
        return result.substring(0, Math.min(result.length(), 4096));
    }

    private static void rethrowFatal(Throwable failure) {
        if (failure instanceof VirtualMachineError error) {
            throw error;
        }
        if (failure instanceof ThreadDeath death) {
            throw death;
        }
    }

    private static String requiredProperty(String suffix) {
        String property = "immptl.mixinAudit." + suffix;
        String value = System.getProperty(property);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing system property " + property);
        }
        return value;
    }
}
