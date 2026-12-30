package com.daqem.questlines.command;

import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.files.LiveBook;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;

import java.util.ArrayList;
import java.util.List;

import static com.daqem.questlines.command.QuestlinesCommand.text;

/**
 * {@code /questlines problems} lists the problems found while loading the book; {@code /questlines validate} adds the
 * checks of the editor's problems panel and returns the number of errors.
 */
final class ValidateCommand {

    private ValidateCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> problems() {
        return Commands.literal("problems")
                .requires(QuestlinesPermissions.VALIDATE.require())
                .executes(ValidateCommand::problems);
    }

    static LiteralArgumentBuilder<CommandSourceStack> validate() {
        return Commands.literal("validate")
                .requires(QuestlinesPermissions.VALIDATE.require())
                .executes(ValidateCommand::validate);
    }

    private static int problems(CommandContext<CommandSourceStack> context) {
        QuestBook book = QuestBook.get();
        CommandSourceStack source = context.getSource();
        source.sendSuccess(() -> text("summary", "Quest book: %s questline(s), %s quest(s), %s problem(s)", book.questlines().size(), book.quests().size(), book.problems().size()), false);
        for (BookProblem problem : book.problems()) {
            source.sendSuccess(() -> problemLine(problem), false);
        }
        return book.problems().size();
    }

    private static int validate(CommandContext<CommandSourceStack> context) {
        QuestBook book = QuestBook.get();
        CommandSourceStack source = context.getSource();
        // Load problems first, then the problems panel checks (unreachable quests, missing rewards, ids, translations).
        List<BookProblem> all = new ArrayList<>(book.problems());
        all.addAll(LiveBook.lint(book));
        long errors = all.stream().filter(BookProblem::error).count();
        long warnings = all.size() - errors;
        source.sendSuccess(() -> text("validate_summary", "Validation: %s questline(s), %s quest(s), %s reward table(s), %s error(s), %s warning(s)",
                book.questlines().size(), book.quests().size(), book.rewardTables().size(), errors, warnings), false);
        for (BookProblem problem : all) {
            source.sendSuccess(() -> problemLine(problem), false);
        }
        // Warnings do not fail validation: the result is the number of errors.
        return (int) errors;
    }

    /**
     * One problem for chat: {@code ✖ ns:quest (file:line, field): message}. Hovering shows the location, clicking copies
     * it.
     */
    static Component problemLine(BookProblem problem) {
        String where = problem.location();
        if (problem.field() != null) {
            where = where.isEmpty() ? problem.field() : where + ", " + problem.field();
        }
        var line = Component.literal((problem.error() ? "✖ " : "⚠ ") + problem.source());
        if (!where.isEmpty()) {
            line.append(Component.literal(" (" + where + ")").withStyle(ChatFormatting.GRAY));
        }
        String copy = problem.location().isEmpty() ? problem.source().toString() : problem.location();
        return line.append(": " + problem.message()).withStyle(style -> style
                .withColor(problem.error() ? ChatFormatting.RED : ChatFormatting.YELLOW)
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(copy)))
                .withClickEvent(new ClickEvent.CopyToClipboard(copy)));
    }
}
