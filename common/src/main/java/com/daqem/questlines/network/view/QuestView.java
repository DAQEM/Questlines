package com.daqem.questlines.network.view;

import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.RequirementMode;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.List;
import java.util.Optional;

/**
 * What a client knows about a quest. Only quests visible to the player are sent. When {@code detailsHidden} is true
 * the description, objectives and rewards are left out until the quest unlocks.
 *
 * @param requires only requirements that are themselves visible to the player
 */
public record QuestView(
        Identifier id,
        Identifier questline,
        Component title,
        Component subtitle,
        List<Component> description,
        List<Component> completionText,
        Optional<ItemStackTemplate> icon,
        float x,
        float y,
        float size,
        QuestShape shape,
        List<RequirementView> requires,
        RequirementMode requirementMode,
        ObjectiveOrder objectivesOrder,
        boolean optional,
        boolean detailsHidden,
        boolean autoClaim,
        List<String> tags,
        List<ObjectiveView> objectives,
        List<RewardView> rewards,
        ProgressScope scope,
        List<WaypointView> waypoints
) {

    /**
     * Starts a view with only an id, questline and title: no other text, objectives, rewards or requirements, at the
     * origin as a size 1 circle that requires all of nothing. For placeholders, editor previews and tests.
     */
    public static Builder builder(Identifier id, Identifier questline, Component title) {
        return new Builder(id, questline, title);
    }

    /** A builder holding every component of this view, to change a few. */
    public Builder toBuilder() {
        return new Builder(id, questline, title).subtitle(subtitle).description(description).completionText(completionText)
                .icon(icon).position(x, y).size(size).shape(shape).requires(requires).requirementMode(requirementMode)
                .objectivesOrder(objectivesOrder).optional(optional).detailsHidden(detailsHidden).autoClaim(autoClaim)
                .tags(tags).objectives(objectives).rewards(rewards).scope(scope).waypoints(waypoints);
    }

    /** The same view at another position, for drag previews. */
    public QuestView withPosition(float x, float y) {
        return toBuilder().position(x, y).build();
    }

    /** Builds a {@link QuestView} by name instead of by position; see {@link #builder}. */
    public static final class Builder {

        private final Identifier id;
        private final Identifier questline;
        private final Component title;
        private Component subtitle = Component.empty();
        private List<Component> description = List.of();
        private List<Component> completionText = List.of();
        private Optional<ItemStackTemplate> icon = Optional.empty();
        private float x;
        private float y;
        private float size = 1;
        private QuestShape shape = QuestShape.CIRCLE;
        private List<RequirementView> requires = List.of();
        private RequirementMode requirementMode = RequirementMode.ALL;
        private ObjectiveOrder objectivesOrder = ObjectiveOrder.ANY;
        private boolean optional;
        private boolean detailsHidden;
        private boolean autoClaim;
        private List<String> tags = List.of();
        private List<ObjectiveView> objectives = List.of();
        private List<RewardView> rewards = List.of();
        private ProgressScope scope = ProgressScope.PLAYER;
        private List<WaypointView> waypoints = List.of();

        private Builder(Identifier id, Identifier questline, Component title) {
            this.id = id;
            this.questline = questline;
            this.title = title;
        }

        public Builder subtitle(Component subtitle) {
            this.subtitle = subtitle;
            return this;
        }

        public Builder description(List<Component> description) {
            this.description = description;
            return this;
        }

        public Builder completionText(List<Component> completionText) {
            this.completionText = completionText;
            return this;
        }

        public Builder icon(Optional<ItemStackTemplate> icon) {
            this.icon = icon;
            return this;
        }

        public Builder position(float x, float y) {
            this.x = x;
            this.y = y;
            return this;
        }

        public Builder size(float size) {
            this.size = size;
            return this;
        }

        public Builder shape(QuestShape shape) {
            this.shape = shape;
            return this;
        }

        public Builder requires(List<RequirementView> requires) {
            this.requires = requires;
            return this;
        }

        public Builder requirementMode(RequirementMode requirementMode) {
            this.requirementMode = requirementMode;
            return this;
        }

        public Builder objectivesOrder(ObjectiveOrder objectivesOrder) {
            this.objectivesOrder = objectivesOrder;
            return this;
        }

        public Builder optional(boolean optional) {
            this.optional = optional;
            return this;
        }

        public Builder detailsHidden(boolean detailsHidden) {
            this.detailsHidden = detailsHidden;
            return this;
        }

        public Builder autoClaim(boolean autoClaim) {
            this.autoClaim = autoClaim;
            return this;
        }

        public Builder tags(List<String> tags) {
            this.tags = tags;
            return this;
        }

        public Builder objectives(List<ObjectiveView> objectives) {
            this.objectives = objectives;
            return this;
        }

        public Builder rewards(List<RewardView> rewards) {
            this.rewards = rewards;
            return this;
        }

        public Builder scope(ProgressScope scope) {
            this.scope = scope;
            return this;
        }

        public Builder waypoints(List<WaypointView> waypoints) {
            this.waypoints = waypoints;
            return this;
        }

        public QuestView build() {
            return new QuestView(id, questline, title, subtitle, description, completionText, icon, x, y, size, shape, requires,
                    requirementMode, objectivesOrder, optional, detailsHidden, autoClaim, tags, objectives, rewards, scope, waypoints);
        }
    }

    /** Title, objective and reward text of everything the player may not see yet. */
    public static final Component HIDDEN = Component.literal("???");
    /** Namespace of the ids placeholder quests are sent under. */
    public static final String PLACEHOLDER_NAMESPACE = "questlines";
    /** Path prefix of the ids placeholder quests are sent under. */
    public static final String PLACEHOLDER_PREFIX = "hidden/";

    /**
     * Whether a quest id is that of a placeholder: a hidden quest sent as a "???" node under a made-up id, so its real
     * id stays secret.
     */
    public static boolean isPlaceholderId(Identifier id) {
        return id.getNamespace().equals(PLACEHOLDER_NAMESPACE) && id.getPath().startsWith(PLACEHOLDER_PREFIX);
    }

    /** Whether a text is the {@link #HIDDEN} stand-in for something the player may not see yet. */
    public static boolean isHidden(Component text) {
        return text.getString().equals(HIDDEN.getString());
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, QuestView> STREAM_CODEC = StreamCodec.of(QuestView::write, QuestView::read);

    private static void write(RegistryFriendlyByteBuf buf, QuestView view) {
        Identifier.STREAM_CODEC.encode(buf, view.id);
        Identifier.STREAM_CODEC.encode(buf, view.questline);
        ViewCodecs.TEXT.encode(buf, view.title);
        ViewCodecs.TEXT.encode(buf, view.subtitle);
        ViewCodecs.LINES.encode(buf, view.description);
        ViewCodecs.LINES.encode(buf, view.completionText);
        ViewCodecs.ICON.encode(buf, view.icon);
        buf.writeFloat(view.x);
        buf.writeFloat(view.y);
        buf.writeFloat(view.size);
        buf.writeEnum(view.shape);
        RequirementView.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, view.requires);
        RequirementMode.STREAM_CODEC.encode(buf, view.requirementMode);
        buf.writeEnum(view.objectivesOrder);
        buf.writeBoolean(view.optional);
        buf.writeBoolean(view.detailsHidden);
        buf.writeBoolean(view.autoClaim);
        ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).encode(buf, view.tags);
        ObjectiveView.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, view.objectives);
        RewardView.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, view.rewards);
        buf.writeEnum(view.scope);
        WaypointView.STREAM_CODEC.apply(ByteBufCodecs.list()).encode(buf, view.waypoints);
    }

    private static QuestView read(RegistryFriendlyByteBuf buf) {
        return new QuestView(
                Identifier.STREAM_CODEC.decode(buf),
                Identifier.STREAM_CODEC.decode(buf),
                ViewCodecs.TEXT.decode(buf),
                ViewCodecs.TEXT.decode(buf),
                ViewCodecs.LINES.decode(buf),
                ViewCodecs.LINES.decode(buf),
                ViewCodecs.ICON.decode(buf),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readEnum(QuestShape.class),
                RequirementView.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf),
                RequirementMode.STREAM_CODEC.decode(buf),
                buf.readEnum(ObjectiveOrder.class),
                buf.readBoolean(),
                buf.readBoolean(),
                buf.readBoolean(),
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()).decode(buf),
                ObjectiveView.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf),
                RewardView.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf),
                buf.readEnum(ProgressScope.class),
                WaypointView.STREAM_CODEC.apply(ByteBufCodecs.list()).decode(buf));
    }
}
