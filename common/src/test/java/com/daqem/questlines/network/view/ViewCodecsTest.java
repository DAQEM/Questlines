package com.daqem.questlines.network.view;

import com.daqem.questlines.book.Requirement;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static com.daqem.questlines.support.TestBuffers.roundTrip;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Round trips through {@link ViewCodecs} and the small view records built on them: {@link ContributorView} and {@link RequirementView}. */
class ViewCodecsTest {

    @Test
    void textKeepsStyleAndTranslationArguments() {
        Component text = Component.translatableWithFallback("questlines.test", "Got %s", Component.literal("logs")
                .withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.BOLD);
        assertEquals(text, roundTrip(ViewCodecs.TEXT, text));
    }

    @Test
    void linesKeepTheirOrder() {
        List<Component> lines = List.of(Component.literal("first"), Component.empty(), Component.literal("third"));
        assertEquals(lines, roundTrip(ViewCodecs.LINES, lines));
        assertEquals(List.of(), roundTrip(ViewCodecs.LINES, List.of()));
    }

    @Test
    void iconsAreOptional() {
        Optional<ItemStackTemplate> icon = Optional.of(new ItemStackTemplate(Items.DIAMOND, 3));
        assertEquals(icon, roundTrip(ViewCodecs.ICON, icon));
        assertEquals(Optional.empty(), roundTrip(ViewCodecs.ICON, Optional.empty()));
    }

    @Test
    void contributorViewRoundTrips() {
        ContributorView row = new ContributorView(2, "Alex", 1_000_000, true);
        assertEquals(row, roundTrip(ContributorView.STREAM_CODEC, row));
        ContributorView other = new ContributorView(6, "Steve", 0, false);
        assertEquals(other, roundTrip(ContributorView.STREAM_CODEC, other));
    }

    @Test
    void requirementViewRoundTripsEveryKindAndState() {
        for (Requirement.Kind kind : Requirement.Kind.values()) {
            for (Requirement.State state : Requirement.State.values()) {
                for (boolean met : new boolean[]{false, true}) {
                    RequirementView view = new RequirementView(kind, Identifier.parse("pack:line/quest"),
                            kind == Requirement.Kind.OBJECTIVE ? "logs" : "", state, Component.literal(kind + " " + state), met);
                    assertEquals(view, roundTrip(RequirementView.STREAM_CODEC, view));
                }
            }
        }
    }
}
