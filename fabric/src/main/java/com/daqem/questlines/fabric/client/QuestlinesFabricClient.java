package com.daqem.questlines.fabric.client;

import com.daqem.questlines.client.QuestlinesClient;
import net.fabricmc.api.ClientModInitializer;

public class QuestlinesFabricClient implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        QuestlinesClient.init();
    }
}
