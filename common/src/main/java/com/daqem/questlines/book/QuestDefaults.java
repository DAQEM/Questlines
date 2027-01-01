package com.daqem.questlines.book;

/**
 * Values a book or questline applies to every quest that does not set them itself.
 */
public record QuestDefaults(
        QuestShape shape,
        float size,
        Visibility visibility,
        ClaimMode claim,
        boolean hideDetailsUntilUnlocked,
        ObjectiveOrder objectivesOrder,
        AcceptMode accept,
        boolean progressBeforeUnlock,
        ProgressScope scope
) {
    public static final QuestDefaults DEFAULT = new QuestDefaults(
            QuestShape.CIRCLE, 1.0F, Visibility.ALWAYS, ClaimMode.MANUAL, false,
            ObjectiveOrder.ANY, AcceptMode.AUTO, false, ProgressScope.PLAYER);
}
