package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.AcceptMode;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.QuestDefaults;
import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.Visibility;
import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;

/** Reads the {@code defaults} a book or questline sets for its quests; see {@link QuestDefaults}. */
final class QuestDefaultsParser {

    private QuestDefaultsParser() {
    }

    /**
     * Every field is optional and falls back to {@code base}. The fields are the quest's, so they are read under the
     * same names, see {@link Definitions#quest()}.
     */
    static QuestDefaults parse(ParseContext context, JsonObject defaults, QuestDefaults base) {
        JsonObject d = context.canonical(Definitions.quest(), defaults);
        return new QuestDefaults(
                d.has("shape") ? QuestShape.parse(GsonHelper.getAsString(d, "shape")) : base.shape(),
                GsonHelper.getAsFloat(d, "size", base.size()),
                d.has("visibility") ? Visibility.parse(GsonHelper.getAsString(d, "visibility")) : base.visibility(),
                d.has("claim") ? ClaimMode.parse(GsonHelper.getAsString(d, "claim")) : base.claim(),
                GsonHelper.getAsBoolean(d, "hide_details_until_unlocked", base.hideDetailsUntilUnlocked()),
                d.has("objectives_order") ? ObjectiveOrder.parse(GsonHelper.getAsString(d, "objectives_order")) : base.objectivesOrder(),
                d.has("accept") ? AcceptMode.parse(GsonHelper.getAsString(d, "accept")) : base.accept(),
                GsonHelper.getAsBoolean(d, "progress_before_unlock", base.progressBeforeUnlock()),
                d.has("scope") ? ProgressScope.parse(GsonHelper.getAsString(d, "scope")) : base.scope());
    }
}
