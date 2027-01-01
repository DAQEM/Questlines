package com.daqem.questlines.book.parse;

import com.daqem.questlines.api.EditableType;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Registering objective and reward types by name: name rules, shared fields, duplicates and parallel registration. */
class TypeRegistryTest {

    private final TypeRegistry<String> registry = new TypeRegistry<>("objective", EditableType.of("icon:item hidden:bool"));

    private static List<String> names(EditableType type) {
        return type.fields().stream().map(EditableType.Field::name).toList();
    }

    @Test
    void aRegisteredTypeHasItsOwnFieldsThenTheSharedOnes() {
        registry.register("mymod:sculpt", EditableType.of("count:positive icon:fluid"), "sculpt parser");

        TypeRegistry.Type<String> type = registry.get("mymod:sculpt");
        assertSame("sculpt parser", type.parser());
        assertEquals(List.of("count", "icon", "hidden"), names(type.fields()));
        assertEquals("fluid", type.fields().fields().get(1).schema().get("x-picker").getAsString(),
                "A type's own field wins over the shared field of the same name");
        assertNull(registry.get("mymod:other"));
    }

    @Test
    void acceptsLowercaseNamesWithAnOptionalNamespace() {
        for (String name : List.of("kill", "break_block", "v1.2-beta", "mymod:sculpt", "mymod:nested/path.v2")) {
            registry.register(name, EditableType.EMPTY, name);
            assertSame(name, registry.get(name).parser());
        }
    }

    @Test
    void refusesNamesThatAreNotLowercaseIds() {
        for (String name : List.of("", "Kill", "two words", "a:b:c", "path/without_namespace", "mymod:", ":path", "mymod:Sculpt")) {
            IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                    () -> registry.register(name, EditableType.EMPTY, "parser"), name);
            assertTrue(error.getMessage().startsWith("Invalid objective type name '" + name + "'"), error.getMessage());
        }
        assertTrue(registry.fields().isEmpty());
    }

    @Test
    void aNameIsRegisteredOnlyOnce() {
        registry.register("kill", EditableType.of("count"), "first");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> registry.register("kill", EditableType.of("other"), "second"));
        assertEquals("The objective type 'kill' is already registered", error.getMessage());
        assertSame("first", registry.get("kill").parser(), "The first registration is kept");
        assertEquals(List.of("count", "icon", "hidden"), names(registry.get("kill").fields()));
    }

    @Test
    void aTypeNeedsAParser() {
        assertThrows(NullPointerException.class, () -> registry.register("kill", EditableType.EMPTY, null));
        assertNull(registry.get("kill"));
    }

    @Test
    void listsTheFieldsOfEveryTypeByName() {
        registry.register("zeta", EditableType.of("z"), "z");
        registry.register("alpha", EditableType.of("a"), "a");
        registry.register("mymod:mid", EditableType.EMPTY, "m");

        assertEquals(List.of("alpha", "mymod:mid", "zeta"), List.copyOf(registry.fields().keySet()));
        assertEquals(List.of("a", "icon", "hidden"), names(registry.fields().get("alpha")));
        assertEquals(List.of("icon", "hidden"), names(registry.fields().get("mymod:mid")));
    }

    @Test
    void parallelRegistrationsOfOneNameLetExactlyOneWin() throws Exception {
        int threads = 8;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Boolean>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                String parser = "parser " + i;
                results.add(executor.submit(() -> {
                    start.await();
                    try {
                        registry.register("shared", EditableType.EMPTY, parser);
                        return true;
                    } catch (IllegalStateException duplicate) {
                        return false;
                    }
                }));
                registry.register("own_" + i, EditableType.EMPTY, parser);
            }
            start.countDown();
            int won = 0;
            for (Future<Boolean> result : results) {
                if (result.get(10, TimeUnit.SECONDS)) {
                    won++;
                }
            }
            assertEquals(1, won);
            assertEquals(threads + 1, registry.fields().size());
        } finally {
            executor.shutdownNow();
        }
    }
}
