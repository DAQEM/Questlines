package com.daqem.questlines.client;

import com.daqem.knot.Knot;
import com.daqem.knot.events.client.HudLayers;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.block.BarrierAccess;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.data.SeenTracker;
import com.daqem.questlines.client.gui.QuestlineCompleteCard;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.QuestlinesScreens;
import com.daqem.questlines.client.gui.book.QuestBookScreen;
import com.daqem.questlines.client.gui.editor.EditorScreen;
import com.daqem.questlines.client.gui.hud.PinnedQuestsHud;
import com.daqem.questlines.client.gui.packmaker.PackmakerClient;
import com.daqem.questlines.client.gui.theme.ThemeManager;
import com.daqem.questlines.client.integration.ItemRestrictionsClientCompat;
import com.daqem.questlines.client.integration.viewer.QuestRewardRecipes;
import com.daqem.questlines.client.render.WorldBlockRenderers;
import com.daqem.questlines.integration.arc.QuestlineProgressCondition;
import com.daqem.questlines.integration.arc.QuestlinesArcClientAccess;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.progress.QuestState;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class QuestlinesClient {

    /** Registered through Knot, which also adds the category to NeoForge's controls list. */
    public static KeyMapping.Category CATEGORY;
    public static KeyMapping OPEN_BOOK;

    public static void init() {
        QuestlinesClientConfig.ensureLoaded();
        Knot.RELOAD_REGISTRY.registerAssets(Questlines.API.getId("themes"), new ThemeManager());
        QuestlinesScreens.init();
        QuestlinesArcClientAccess.set(new ClientArcAccess());
        ItemRestrictionsClientCompat.init();
        WorldBlockRenderers.init();
        CATEGORY = Knot.KEY_MAPPING_REGISTRY.registerCategory(Questlines.API.getId("questlines"));
        OPEN_BOOK = new KeyMapping("key.questlines.open_book", InputConstants.Type.KEYBOARD, InputConstants.KEY_K, CATEGORY);
        Knot.KEY_MAPPING_REGISTRY.register(OPEN_BOOK);
        BookKeys.register(CATEGORY);
        Knot.Events.Client.Tick.CLIENT_POST.register(QuestlinesClient::tick);
        // A named Knot HUD layer is drawn above vanilla's HUD and hidden with F1.
        HudLayers.register(Questlines.API.getId("pinned_quests"), HudLayers.Anchor.AFTER_VANILLA, 0, PinnedQuestsHud::render);
        HudLayers.register(Questlines.API.getId("questline_complete"), HudLayers.Anchor.AFTER_VANILLA, 10, QuestlineCompleteCard::renderHud);
        ClientQuestData.addListener(SeenTracker::onDataChanged);
        // JEI and REI (through Knot's bridge): the "Quest rewards" category and item drops onto editor item fields.
        QuestRewardRecipes.register();
        EditorScreen.registerRecipeViewer();
        Knot.Events.Client.PLAYER_QUIT.register(player -> {
            SeenTracker.reset();
            ClientAdminView.reset();
            QuestlineCompleteCard.clear();
            ClientQuestData.clear();
            BarrierAccess.clearClient();
            QuestBookScreen.resetSession();
            PackmakerClient.reset();
            GuiUtil.clearIconCache();
        });
    }

    private static void tick(Minecraft minecraft) {
        while (OPEN_BOOK.consumeClick()) {
            if (minecraft.gui.screen() == null) {
                QuestlinesScreens.openBook(null);
            }
        }
    }

    private static final class ClientArcAccess implements QuestlinesArcClientAccess.Access {
        @Override
        public boolean isQuestCompleted(Identifier questId) {
            return ClientQuestData.isCompleted(questId);
        }

        @Override
        public boolean isQuestActive(Identifier questId) {
            return ClientQuestData.state(questId) == QuestState.ACTIVE;
        }

        /** Counts the quests this player can see; whether the whole questline is complete comes from the server. */
        @Override
        public boolean isQuestlineProgressMet(Identifier questlineId, int minCount, double minPercent) {
            List<QuestView> quests = ClientQuestData.questsIn(questlineId);
            int completed = (int) quests.stream().filter(quest -> ClientQuestData.isCompleted(quest.id())).count();
            QuestlineView line = ClientQuestData.questline(questlineId);
            return QuestlineProgressCondition.isMet(completed, quests.size(), line != null && line.completed(), minCount, minPercent);
        }

        @Override
        public @Nullable Component questTitle(Identifier questId) {
            QuestView quest = ClientQuestData.quest(questId);
            return quest != null ? quest.title() : null;
        }

        @Override
        public @Nullable Component questlineTitle(Identifier questlineId) {
            QuestlineView line = ClientQuestData.questline(questlineId);
            return line != null ? line.title() : null;
        }
    }
}
