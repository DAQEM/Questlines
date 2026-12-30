package com.daqem.questlines.integration.placeholders;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.progress.PlayerQuestData;
import eu.pb4.placeholders.api.PlaceholderResult;
import eu.pb4.placeholders.api.Placeholders;
import eu.pb4.placeholders.api.ServerPlaceholderContext;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.function.BiFunction;

/** Registers the placeholders listed on {@link PlaceholdersCompat}. Only loaded when Text Placeholder API is. */
final class PlaceholdersBridge {

    private PlaceholdersBridge() {
    }

    static void register() {
        player("completed", (data, book) -> PlaceholderResult.value(String.valueOf(ProgressPlaceholders.completed(book, data))));
        player("total", (data, book) -> PlaceholderResult.value(String.valueOf(ProgressPlaceholders.total(book))));
        player("percent", (data, book) -> PlaceholderResult.value(String.valueOf(ProgressPlaceholders.percent(book, data))));
        player("claimable", (data, book) -> PlaceholderResult.value(String.valueOf(ProgressPlaceholders.claimable(book, data))));
        player("tracked", (data, book) -> {
            Quest quest = ProgressPlaceholders.tracked(book, data);
            return PlaceholderResult.value(quest == null ? Component.empty() : quest.title());
        });
        player("tracked_progress", (data, book) -> {
            Quest quest = ProgressPlaceholders.tracked(book, data);
            return PlaceholderResult.value(quest == null ? "" : ProgressPlaceholders.objectiveProgress(quest, data));
        });
        questline("questline_completed", (book, data, line) -> ProgressPlaceholders.questlineCompleted(book, data, line));
        questline("questline_total", (book, data, line) -> ProgressPlaceholders.questlineTotal(book, line));
        questline("questline_percent", (book, data, line) -> ProgressPlaceholders.questlinePercent(book, data, line));
    }

    private static void player(String name, BiFunction<PlayerQuestData, QuestBook, PlaceholderResult> value) {
        Placeholders.registerServer(Questlines.API.getId(name), (context, argument) -> {
            ServerPlayer player = player(context);
            return player == null ? PlaceholderResult.invalid("No player!") : value.apply(QuestEngine.data(player), QuestBook.get());
        });
    }

    @FunctionalInterface
    private interface LineValue {
        int get(QuestBook book, PlayerQuestData data, Identifier questline);
    }

    private static void questline(String name, LineValue value) {
        Placeholders.registerServer(Questlines.API.getId(name), (context, argument) -> {
            ServerPlayer player = player(context);
            if (player == null) {
                return PlaceholderResult.invalid("No player!");
            }
            Identifier line = argument == null ? null : Identifier.tryParse(argument.trim());
            QuestBook book = QuestBook.get();
            if (line == null || book.questline(line) == null) {
                return PlaceholderResult.invalid("Unknown questline: " + argument);
            }
            return PlaceholderResult.value(String.valueOf(value.get(book, QuestEngine.data(player), line)));
        });
    }

    private static @Nullable ServerPlayer player(ServerPlaceholderContext context) {
        return context.hasServerPlayer() ? context.serverPlayer() : null;
    }
}
