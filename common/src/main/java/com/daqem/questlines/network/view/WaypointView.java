package com.daqem.questlines.network.view;

import com.daqem.questlines.book.Waypoint;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import java.util.Optional;

/**
 * A place a quest points to, as shown in the quest book.
 *
 * @param dimension empty when the place is valid in any dimension
 */
public record WaypointView(Optional<Component> name, int x, int y, int z, Optional<Identifier> dimension) {

    public static final StreamCodec<RegistryFriendlyByteBuf, WaypointView> STREAM_CODEC = StreamCodec.composite(
            ViewCodecs.TEXT.apply(ByteBufCodecs::optional), WaypointView::name,
            ByteBufCodecs.VAR_INT, WaypointView::x,
            ByteBufCodecs.VAR_INT, WaypointView::y,
            ByteBufCodecs.VAR_INT, WaypointView::z,
            Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional), WaypointView::dimension,
            WaypointView::new
    );

    public static WaypointView of(Waypoint waypoint) {
        return new WaypointView(Optional.ofNullable(waypoint.name()), waypoint.x(), waypoint.y(), waypoint.z(),
                Optional.ofNullable(waypoint.dimension()));
    }

    /** {@code x y z}, the format teleport commands and most waypoint mods accept. */
    public String coordinates() {
        return Waypoint.coordinates(x, y, z);
    }

    /** Horizontal and vertical distance from a point, rounded to whole blocks. */
    public int distanceTo(double px, double py, double pz) {
        double dx = x + 0.5 - px;
        double dy = y - py;
        double dz = z + 0.5 - pz;
        return (int) Math.round(Math.sqrt(dx * dx + dy * dy + dz * dz));
    }
}
