package com.daqem.questlines.client.gui.block;

import com.daqem.knot.Knot;
import com.daqem.questlines.block.QuestBlockEntity;
import com.daqem.questlines.block.WorldBlockSettings;
import com.daqem.questlines.block.WorldBlockSettings.Setting;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.network.ServerboundConfigureBlockPacket;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Settings of a world block, generated from {@link WorldBlockSettings}. Id fields complete with Tab from the quests and
 * questlines the client knows. The server checks everything again when the changes arrive.
 */
public class WorldBlockConfigScreen extends Screen {

    private static final int ROW = 24;
    private static final int LABEL_WIDTH = 110;
    private static final int CONTROL_WIDTH = 190;

    private final QuestBlockEntity block;
    private final Map<String, String> values = new LinkedHashMap<>();
    private final Map<String, EditBox> boxes = new HashMap<>();
    private int top;

    public WorldBlockConfigScreen(QuestBlockEntity block) {
        super(Component.translatable("block.questlines." + block.worldBlockType().id()));
        this.block = block;
        for (Setting setting : block.worldBlockType().settings()) {
            values.put(setting.key(), block.setting(setting.key()));
        }
    }

    private int left() {
        return width / 2 - (LABEL_WIDTH + CONTROL_WIDTH) / 2;
    }

    @Override
    protected void init() {
        boxes.clear();
        List<Setting> settings = block.worldBlockType().settings();
        top = Math.max(30, height / 2 - (settings.size() * ROW + 30) / 2);
        int x = left() + LABEL_WIDTH;
        int y = top;
        for (Setting setting : settings) {
            String key = setting.key();
            if (setting.kind() == WorldBlockSettings.Kind.CHOICE) {
                addRenderableWidget(CycleButton.<String>builder(value -> choiceLabel(key, value), values.get(key))
                        .withValues(setting.choices())
                        .displayOnlyValue()
                        .create(x, y, CONTROL_WIDTH, 20, label(key), (button, value) -> values.put(key, value)));
            } else {
                EditBox box = new EditBox(font, x, y, CONTROL_WIDTH, 20, label(key));
                box.setMaxLength(200);
                box.setValue(values.get(key));
                box.setResponder(value -> {
                    values.put(key, value);
                    box.setSuggestion(suggestion(setting, value));
                });
                box.setSuggestion(suggestion(setting, box.getValue()));
                addRenderableWidget(box);
                boxes.put(key, box);
            }
            y += ROW;
        }
        int buttonsY = y + 8;
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> done())
                .bounds(width / 2 - 154, buttonsY, 150, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose())
                .bounds(width / 2 + 4, buttonsY, 150, 20).build());
    }

    private static Component label(String key) {
        return Component.translatable("questlines.block.setting." + key);
    }

    private static Component choiceLabel(String key, String value) {
        return Component.translatable("questlines.block.setting." + key + "." + value);
    }

    /** The rest of the first known id that starts with what was typed, shown greyed out after the cursor. */
    private String suggestion(Setting setting, String typed) {
        if (typed.isEmpty()) {
            return null;
        }
        for (String candidate : candidates(setting)) {
            if (candidate.startsWith(typed) && !candidate.equals(typed)) {
                return candidate.substring(typed.length());
            }
        }
        return null;
    }

    private List<String> candidates(Setting setting) {
        List<String> out = new ArrayList<>();
        switch (setting.kind()) {
            case QUEST -> {
                for (QuestView quest : ClientQuestData.allQuests()) {
                    out.add(quest.id().toString());
                }
            }
            case QUESTLINE -> {
                for (QuestlineView line : ClientQuestData.questlines()) {
                    out.add(line.id().toString());
                }
            }
            case OBJECTIVE -> {
                Identifier quest = Identifier.tryParse(values.getOrDefault(WorldBlockSettings.QUEST, ""));
                QuestView view = quest == null ? null : ClientQuestData.quest(quest);
                if (view != null) {
                    for (ObjectiveView objective : view.objectives()) {
                        out.add(objective.id());
                    }
                }
            }
            default -> {
            }
        }
        out.sort(null);
        return out;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        // Tab completes an id; Shift+Tab, and Tab without a suggestion, move the focus as usual.
        if (event.key() == InputConstants.KEY_TAB && !event.hasShiftDown() && getFocused() instanceof EditBox box) {
            for (Map.Entry<String, EditBox> entry : boxes.entrySet()) {
                if (entry.getValue() == box) {
                    Setting setting = WorldBlockSettings.find(block.worldBlockType().settings(), entry.getKey());
                    String rest = setting == null ? null : suggestion(setting, box.getValue());
                    if (rest != null) {
                        box.setValue(box.getValue() + rest);
                        return true;
                    }
                }
            }
        }
        // Enter saves, except on a focused button (Cancel, or a choice), which Enter presses instead.
        if (event.isConfirmation() && !(getFocused() instanceof AbstractButton)) {
            done();
            return true;
        }
        return super.keyPressed(event);
    }

    private void done() {
        Map<String, String> changes = new HashMap<>();
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (!entry.getValue().equals(block.setting(entry.getKey()))) {
                changes.put(entry.getKey(), entry.getValue());
            }
        }
        if (!changes.isEmpty()) {
            Knot.NETWORKING.sendToServer(new ServerboundConfigureBlockPacket(block.getBlockPos(), changes));
        }
        onClose();
    }

    @Override
    public void tick() {
        if (block.isRemoved()) {
            onClose();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, top - 20, 0xFFFFFFFF);
        int y = top;
        for (Setting setting : block.worldBlockType().settings()) {
            graphics.text(font, label(setting.key()), left(), y + 6, 0xFFA0A0A0);
            y += ROW;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
