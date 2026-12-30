package com.daqem.questlines.neoforge.client;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.QuestlinesClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

@Mod(value = Questlines.MOD_ID, dist = Dist.CLIENT)
public class QuestlinesNeoForgeClient {

    public QuestlinesNeoForgeClient(IEventBus modBus) {
        QuestlinesClient.init();
        // Book shortcuts only act inside Questlines screens, so they do not conflict with game keys such as F or L.
        for (BookKeys.Binding binding : BookKeys.screenKeys()) {
            binding.mapping().setKeyConflictContext(KeyConflictContext.GUI);
        }
    }
}
