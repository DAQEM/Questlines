package com.daqem.questlines.book.files;

import com.daqem.questlines.api.EditableType;
import com.daqem.questlines.book.BookTranslations;
import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.book.parse.Definitions;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Round-trips every sample book file of the test mod (FEATURES.md 11.6): read, encode, read again and compare, as JSON,
 * as YAML from scratch and, for YAML files, as an in-place YAML edit. Every quest, questline, objective, reward and
 * decoration document is also checked against its type's fields ({@link Definitions}).
 */
class SampleRoundTripTest {

    @TestFactory
    Stream<DynamicTest> everySampleFileRoundTrips() throws IOException {
        Path samples = sampleRoot();
        List<Path> files;
        try (Stream<Path> walk = Files.walk(samples)) {
            // Book files live in data/<namespace>/questlines/.
            files = walk.filter(Files::isRegularFile).filter(file -> BookFormat.supported(file.getFileName().toString()))
                    .filter(file -> samples.relativize(file).getNameCount() > 2
                            && samples.relativize(file).getName(1).toString().equals("questlines"))
                    .sorted().toList();
        }
        assertTrue(files.size() >= 50, "Found the sample book files under " + samples);
        assertTrue(files.stream().anyMatch(file -> BookFormat.isJson(file.toString())), "JSON samples are covered");
        assertTrue(files.stream().anyMatch(file -> BookFormat.isYaml(file.toString())), "YAML samples are covered");
        return files.stream().map(file -> DynamicTest.dynamicTest(samples.relativize(file).toString(), () -> roundTrip(samples, file)));
    }

    private static void roundTrip(Path samples, Path file) throws IOException {
        String name = file.getFileName().toString();
        String text = Files.readString(file);
        JsonObject document = BookFormat.read(name, text);
        assertFalse(document.isEmpty(), "The sample is not empty");

        String json = BookFormat.write("document.json", null, document);
        assertEquals(document, BookFormat.read("document.json", json), "JSON round trip");
        assertEquals(json, BookFormat.write("document.json", null, BookFormat.read("document.json", json)),
                "Writing JSON is stable");

        String yaml = BookFormat.write("document.yaml", null, document);
        assertEquals(document, BookFormat.read("document.yaml", yaml), "YAML round trip");
        assertEquals(document, BookFormat.read("document.yaml", BookFormat.yaml(document)), "YAML clipboard round trip");

        if (BookFormat.isYaml(name)) {
            String edited = BookFormat.write(name, text, document);
            assertEquals(document, BookFormat.read(name, edited), "In-place YAML round trip");
            assertEquals(text, edited, "An in-place YAML write without changes keeps the file as written");
        }

        String path = samples.relativize(file).toString().replace('\\', '/');
        if (path.contains("/lang/") || BookTranslations.languageOf(name) != null) {
            return;
        }
        String stem = BookFormat.stem(name);
        // The path inside the book, after <namespace>/questlines/.
        String relative = path.split("/", 3)[2];
        if (stem.equals(BookParser.BOOK_FILE) && !relative.contains("/")) {
            return;
        }
        if (relative.startsWith(BookParser.REWARD_TABLES_PREFIX)) {
            check("reward table", Definitions.REWARD_TABLE, document);
            entries(document);
        } else if (stem.equals(BookParser.QUESTLINE_FILE)) {
            fields(Definitions.Kind.LINE, "line", document);
            for (JsonElement decoration : array(document, "decorations")) {
                fields(Definitions.Kind.DECORATION, type(decoration), decoration.getAsJsonObject());
            }
        } else {
            fields(Definitions.Kind.QUEST, "quest", document);
            for (JsonElement objective : array(document, "objectives")) {
                fields(Definitions.Kind.OBJECTIVE, type(objective), objective.getAsJsonObject());
            }
            rewards(document, "rewards");
            rewards(document, "on_complete");
        }
    }

    /** Checks the rewards of a list, including the options of choice rewards and the entries of random rewards. */
    private static void rewards(JsonObject owner, String key) {
        for (JsonElement reward : array(owner, key)) {
            reward(reward.getAsJsonObject());
        }
    }

    private static void reward(JsonObject reward) {
        fields(Definitions.Kind.REWARD, type(reward), reward);
        if (type(reward).endsWith("random")) {
            entries(reward);
        } else {
            rewards(reward, "rewards");
        }
    }

    /** The entries of a reward table or random reward: a reward with a {@code weight}, or {@code {weight, reward}}. */
    private static void entries(JsonObject owner) {
        for (JsonElement element : array(owner, "rewards")) {
            JsonObject entry = element.getAsJsonObject().deepCopy();
            entry.remove("weight");
            reward(entry.has("reward") ? entry.getAsJsonObject("reward") : entry);
        }
    }

    /**
     * Checks a document against its type's fields: they accept it, it uses no deprecated names, and every key it sets
     * is a field or another name of one, so the schema documents everything the samples use.
     */
    private static void fields(Definitions.Kind kind, String rawType, JsonObject json) {
        // Like the parser: the questlines namespace is optional, other namespaces go to Arc or another mod.
        String lower = rawType.toLowerCase(Locale.ROOT);
        String typeName = lower.startsWith("questlines:") ? lower.substring("questlines:".length()) : lower;
        EditableType type = Definitions.type(kind, typeName);
        if (type == null && lower.contains(":")) {
            return;
        }
        assertNotNull(type, "Unknown " + kind + " type " + typeName);
        check(kind + " " + typeName, type, json);
    }

    private static void check(String label, EditableType type, JsonObject json) {
        List<String> deprecated = new ArrayList<>();
        JsonObject read = type.canonical(json, (old, field) -> deprecated.add(old));
        assertEquals(List.of(), deprecated, label + " uses no deprecated names");
        type.validate(read).getOrThrow(message -> new AssertionError(label + ": " + message));
        Set<String> known = new HashSet<>(Set.of("type"));
        for (EditableType.Field field : type.fields()) {
            known.add(field.name());
            known.addAll(field.aliases());
        }
        for (String key : json.keySet()) {
            assertTrue(known.contains(key), label + " has a field for '" + key + "'");
        }
    }

    private static String type(JsonElement element) {
        assertTrue(element.isJsonObject() && element.getAsJsonObject().has("type"), "Entry has a type: " + element);
        return element.getAsJsonObject().get("type").getAsString();
    }

    private static List<JsonElement> array(JsonObject owner, String key) {
        List<JsonElement> result = new ArrayList<>();
        if (owner.has(key) && owner.get(key).isJsonArray()) {
            owner.getAsJsonArray(key).forEach(result::add);
        }
        return result;
    }

    /** {@code testmod-common/src/main/resources/data}, found from the working directory upwards. */
    private static Path sampleRoot() {
        Path dir = Path.of("").toAbsolutePath();
        while (dir != null) {
            Path candidate = dir.resolve("testmod-common/src/main/resources/data");
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
            dir = dir.getParent();
        }
        throw new UncheckedIOException(new IOException("testmod-common sample data not found"));
    }
}
