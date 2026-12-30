package com.daqem.questlines.command;

import com.daqem.questlines.api.QuestlinesPermissions;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.ValidationWrapper;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.storage.loot.Validatable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Builds command subtrees into a Brigadier dispatcher under {@code /questlines}, without a server, and checks their
 * syntax and permissions. Sources are console-like: no level, no server, and the permission level given; Knot's
 * permission node checks fall back to that level for them.
 */
final class CommandTrees {

    final CommandDispatcher<CommandSourceStack> dispatcher = new CommandDispatcher<>();

    private CommandTrees() {
    }

    /** A dispatcher with {@code /questlines} holding only {@code subtree}. */
    static CommandTrees of(LiteralArgumentBuilder<CommandSourceStack> subtree) {
        CommandTrees trees = new CommandTrees();
        trees.dispatcher.register(Commands.literal("questlines").then(subtree));
        return trees;
    }

    /** A dispatcher with the full {@code /questlines} command. */
    static CommandTrees full() {
        CommandTrees trees = new CommandTrees();
        QuestlinesCommand.register(trees.dispatcher);
        return trees;
    }

    static CommandSourceStack source(PermissionLevel level) {
        return new ParsingSource(level);
    }

    /**
     * A console-like source that is also a {@link ParseContext}, as the server's parse box is: Minecraft's contextful
     * arguments (entity selectors, game profiles) only parse against one.
     */
    private static final class ParsingSource extends CommandSourceStack implements ParseContext {

        private static final HolderLookup.Provider LOOKUPS = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

        ParsingSource(PermissionLevel level) {
            super(CommandSource.NULL, Vec3.ZERO, Vec2.ZERO, null, LevelBasedPermissionSet.forLevel(level), Component.literal("test"), null);
        }

        @Override
        public HolderGetter.Provider holderGetters() {
            return LOOKUPS;
        }

        @Override
        public FeatureFlagSet enabledFeatures() {
            return FeatureFlags.DEFAULT_FLAGS;
        }

        @Override
        public <T extends Validatable> ValidationWrapper<T> getOrCreateValidationWrapper(Holder<T> element, ContextKeySet keys)
                throws CommandSyntaxException {
            return ValidationWrapper.Provider.IMMEDIATE.getOrCreate(element, keys);
        }
    }

    /** Every complete command, as {@code /questlines ...} usage lines without the leading slash. */
    List<String> usage() {
        return Arrays.asList(dispatcher.getAllUsage(dispatcher.getRoot(), null, false));
    }

    CommandNode<CommandSourceStack> node(String... path) {
        CommandNode<CommandSourceStack> node = dispatcher.getRoot().getChild("questlines");
        for (String name : path) {
            assertNotNull(node, "Missing node before " + name);
            node = node.getChild(name);
        }
        assertNotNull(node, "Missing node " + String.join(" ", path));
        return node;
    }

    /** Checks that the node requires exactly {@code permission}, so it is usable from that node's fallback level up. */
    void assertRequires(QuestlinesPermissions.Node permission, String... path) {
        CommandNode<CommandSourceStack> node = node(path);
        // Requirements are records naming their node, so this tells apart nodes with the same fallback level.
        assertEquals(permission.require(), node.getRequirement(), String.join(" ", path) + " requires " + permission.node());
        for (PermissionLevel level : PermissionLevel.values()) {
            assertEquals(level.isEqualOrHigherThan(permission.fallback()), node.canUse(source(level)),
                    String.join(" ", path) + " at " + level);
        }
    }

    /** Checks that an owner can run {@code input}: it parses completely and ends on an executable node. */
    void assertRuns(String input) {
        ParseResults<CommandSourceStack> parse = dispatcher.parse(input, source(PermissionLevel.OWNERS));
        assertTrue(parse.getExceptions().isEmpty(), () -> input + ": " + parse.getExceptions());
        assertFalse(parse.getReader().canRead(), () -> input + ": stopped at '" + parse.getReader().getRemaining() + "'");
        assertNotNull(parse.getContext().getCommand(), input + " is not a complete command");
    }

    /** Checks that {@code input} is not a complete command, even for an owner. */
    void assertRejected(String input) {
        ParseResults<CommandSourceStack> parse = dispatcher.parse(input, source(PermissionLevel.OWNERS));
        assertTrue(parse.getReader().canRead() || !parse.getExceptions().isEmpty() || parse.getContext().getCommand() == null,
                input + " should not parse as a command");
    }
}
