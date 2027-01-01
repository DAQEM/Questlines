package com.daqem.questlines.book.parse;

import com.daqem.questlines.api.EditableType;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Objective or reward types by name, each with its fields and the parser that reads it. Registration is thread-safe,
 * so mods can register while loaders initialize them in parallel, and a name can only be registered once.
 *
 * @param <P> the parser of one kind of type
 */
public final class TypeRegistry<P> {

    private static final Pattern NAME = Pattern.compile("[a-z0-9_.-]+(:[a-z0-9_./-]+)?");

    /** A registered type: its fields, the shared fields of its kind included, and its parser. */
    public record Type<P>(EditableType fields, P parser) {
    }

    private final String kind;
    private final EditableType shared;
    private final Map<String, Type<P>> types = new ConcurrentHashMap<>();

    /**
     * @param kind   {@code objective} or {@code reward}, for error messages
     * @param shared the fields every type of this kind has, which the shared part of the loader reads
     */
    TypeRegistry(String kind, EditableType shared) {
        this.kind = kind;
        this.shared = shared;
    }

    /**
     * Registers a type under a lowercase name, such as {@code mymod:sculpt}. {@code fields} are the type's own
     * fields; the shared fields of the kind are added after them.
     *
     * @throws IllegalArgumentException when the name is not lowercase letters, digits and {@code _ . - : /}
     * @throws IllegalStateException    when a type with that name is already registered
     */
    public void register(String name, EditableType fields, P parser) {
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("Invalid " + kind + " type name '" + name
                    + "': use lowercase letters, digits and _ . -, with an optional namespace");
        }
        Type<P> type = new Type<>(fields.with(shared), Objects.requireNonNull(parser));
        if (types.putIfAbsent(name, type) != null) {
            throw new IllegalStateException("The " + kind + " type '" + name + "' is already registered");
        }
    }

    public @Nullable Type<P> get(String name) {
        return types.get(name);
    }

    /** The fields of every registered type, by name. */
    public SortedMap<String, EditableType> fields() {
        SortedMap<String, EditableType> fields = new TreeMap<>();
        types.forEach((name, type) -> fields.put(name, type.fields()));
        return fields;
    }
}
