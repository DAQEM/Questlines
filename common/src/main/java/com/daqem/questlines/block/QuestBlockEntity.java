package com.daqem.questlines.block;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

/**
 * Shared state of the world blocks: the player who placed the block and its settings (see {@link WorldBlockSettings}).
 * Both are saved with the block and sent to clients, so renderers and the configuration screen can read them.
 */
public abstract class QuestBlockEntity extends BlockEntity {

    private static final Codec<Map<String, String>> SETTINGS_CODEC = Codec.unboundedMap(Codec.STRING, Codec.STRING);

    private final WorldBlockType type;
    private @Nullable UUID owner;
    private String ownerName = "";
    private final TreeMap<String, String> settings = new TreeMap<>();

    protected QuestBlockEntity(BlockEntityType<?> blockEntityType, WorldBlockType type, BlockPos pos, BlockState state) {
        super(blockEntityType, pos, state);
        this.type = type;
    }

    public WorldBlockType worldBlockType() {
        return type;
    }

    public @Nullable UUID owner() {
        return owner;
    }

    public String ownerName() {
        return ownerName;
    }

    public void setOwner(ServerPlayer player) {
        this.owner = player.getUUID();
        this.ownerName = player.getName().getString();
        changed();
    }

    public boolean isOwner(ServerPlayer player) {
        return player.getUUID().equals(owner);
    }

    public Map<String, String> settings() {
        return Collections.unmodifiableMap(settings);
    }

    /** A setting's value, or its default. */
    public String setting(String key) {
        return WorldBlockSettings.value(type.settings(), settings, key);
    }

    public @Nullable Identifier settingId(String key) {
        String value = setting(key);
        return value.isEmpty() ? null : Identifier.tryParse(value);
    }

    public int settingInt(String key) {
        try {
            return Integer.parseInt(setting(key));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * Applies setting changes from the configuration screen or {@code /questlines block}. Values are checked against
     * the loaded quest book; nothing changes when one is wrong.
     *
     * @return the problem, or null when the changes were applied
     */
    public @Nullable Component apply(Map<String, String> changes) {
        Map<String, String> normalized;
        try {
            normalized = WorldBlockSettings.normalize(type.settings(), changes);
        } catch (IllegalArgumentException e) {
            return Component.literal(e.getMessage());
        }
        TreeMap<String, String> merged = new TreeMap<>(settings);
        merged.putAll(normalized);
        merged.values().removeIf(String::isEmpty);
        QuestBook book = QuestBook.get();
        for (Map.Entry<String, String> entry : normalized.entrySet()) {
            WorldBlockSettings.Setting setting = WorldBlockSettings.find(type.settings(), entry.getKey());
            if (setting == null || entry.getValue().isEmpty()) {
                continue;
            }
            Identifier id = Identifier.parse(entry.getValue());
            if (setting.kind() == WorldBlockSettings.Kind.QUEST && book.quest(id) == null) {
                return WorldBlocks.text("unknown_quest", "Unknown quest %s", entry.getValue());
            }
            if (setting.kind() == WorldBlockSettings.Kind.QUESTLINE && book.questline(id) == null) {
                return WorldBlocks.text("unknown_questline", "Unknown questline %s", entry.getValue());
            }
        }
        Component problem = validate(book, merged);
        if (problem != null) {
            return problem;
        }
        settings.clear();
        settings.putAll(merged);
        settingsChanged();
        changed();
        return null;
    }

    /** Type-specific checks of the merged settings; return a problem to refuse them. */
    protected @Nullable Component validate(QuestBook book, Map<String, String> merged) {
        return null;
    }

    /** Called after the settings changed on the server. */
    protected void settingsChanged() {
    }

    protected @Nullable Quest quest() {
        Identifier id = settingId(WorldBlockSettings.QUEST);
        return id == null ? null : QuestBook.get().quest(id);
    }

    /** Saves the block entity and sends it to clients that see it. */
    protected void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, 3);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        owner = input.read("owner", UUIDUtil.STRING_CODEC).orElse(null);
        ownerName = input.getStringOr("owner_name", "");
        settings.clear();
        input.read("settings", SETTINGS_CODEC).ifPresent(settings::putAll);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.storeNullable("owner", UUIDUtil.STRING_CODEC, owner);
        if (!ownerName.isEmpty()) {
            output.putString("owner_name", ownerName);
        }
        output.store("settings", SETTINGS_CODEC, new TreeMap<>(settings));
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        return saveWithoutMetadata(registries);
    }
}
