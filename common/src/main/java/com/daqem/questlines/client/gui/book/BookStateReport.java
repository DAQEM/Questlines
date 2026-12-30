package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.QuestlineCompleteCard;
import com.daqem.questlines.client.gui.theme.ThemeManager;
import com.daqem.questlines.network.ClientboundAdminViewPacket;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Locale;

/**
 * A compact JSON summary of what the quest book shows, for automated in-game tests and debugging: the open
 * questline, view mode, filters, selection, minimap, which quests carry a "new" dot, and where the last frame placed
 * its controls. Short values come first: mc-test cuts long variables when it reports a failed check.
 */
record BookStateReport(BookUi ui, QuestCanvas canvas, BookSelection selection, BookSearch search, FilterChipBar chips,
                       CanvasToolbar toolbar, CanvasControls controls, ThemeMenu themeMenu, BookKeyboard keyboard) {

    /**
     * @param width     the screen width
     * @param height    the screen height
     * @param listTop   where the list view starts below the canvas top
     * @param narration the last text sent to the narrator
     * @param panelShown whether any of the detail panel is on screen, including while it slides out
     */
    String describe(int width, int height, int listTop, String narration, boolean panelShown) {
        JsonObject json = new JsonObject();
        QuestFilter filter = search.filter();
        json.addProperty("quests", canvas.quests().size());
        describeAdmin(json);
        describeView(json, filter);
        json.addProperty("size", width + "x" + height);
        json.addProperty("query", search.query());
        json.addProperty("questline", String.valueOf(canvas.questline()));
        json.addProperty("selected", String.valueOf(selection.selected()));
        json.addProperty("panelShown", panelShown);
        describeContent(json, filter);
        describeTheme(json);
        describeLayout(json, listTop);
        json.addProperty("keyFocus", String.valueOf(keyboard.quest));
        json.addProperty("uiFocus", ui.focusIndex());
        Component focusLabel = ui.focusedLabel();
        json.addProperty("focusLabel", focusLabel == null ? "" : focusLabel.getString());
        json.addProperty("narration", narration);
        json.addProperty("searchFocused", search.isFocused());
        json.addProperty("keys", "fit:" + BookKeys.FIT.label().getString() + ",list:" + BookKeys.LIST_VIEW.label().getString()
                + ",back:" + BookKeys.HISTORY_BACK.label().getString());
        return json.toString();
    }

    private static void describeAdmin(JsonObject json) {
        ClientboundAdminViewPacket.State admin = ClientAdminView.state();
        json.addProperty("admin", admin == null ? "none" : admin.label());
        if (admin != null) {
            json.addProperty("adminOnline", admin.online());
            json.addProperty("adminLockAll", admin.progressLocked());
            json.addProperty("adminFrozen", admin.rewardsFrozen());
            json.addProperty("adminLocked", admin.locked().stream().map(Identifier::toString).sorted().toList().toString());
            json.addProperty("adminTeam", admin.team());
            json.addProperty("adminTeamStatus", admin.teamStatus().name());
            json.addProperty("adminTeamDetail", admin.teamDetail());
        }
    }

    /** The selected quest's state, the filters and the view mode with its minimap and camera. */
    private void describeView(JsonObject json, QuestFilter filter) {
        Identifier selected = selection.selected();
        json.addProperty("selectedState", selected == null ? "none" : ClientQuestData.state(selected).name());
        int dimmed = 0;
        for (QuestView quest : canvas.quests()) {
            if (filter.active() && !filter.matches(quest, ClientQuestData.state(quest.id()), QuestCanvas.progress(quest))) {
                dimmed++;
            }
        }
        json.addProperty("dimmed", dimmed);
        json.addProperty("filters", BookSession.FILTERS.toString());
        json.addProperty("home", BookSession.home);
        json.addProperty("list", BookSession.listView);
        json.addProperty("minimap", !BookSession.home && !BookSession.listView && canvas.minimapVisible());
        json.addProperty("minimapRect", canvas.minimapBounds());
        json.addProperty("camera", canvas.cameraPosition());
    }

    /** The list and home sections, and the quests and questlines that carry a "new" dot. */
    private void describeContent(JsonObject json, QuestFilter filter) {
        JsonArray listed = new JsonArray();
        for (QuestListView.Section section : QuestBookScreen.listSections(canvas, filter)) {
            listed.add(section.group() + ":" + section.quests().size());
        }
        json.add("listSections", listed);
        JsonArray homeKinds = new JsonArray();
        for (WhatsNext.Section section : QuestBookScreen.homeSections()) {
            homeKinds.add(section.kind() + ":" + section.quests().stream().map(quest -> quest.id().toString()).toList());
        }
        json.add("homeSections", homeKinds);
        JsonArray fresh = new JsonArray();
        for (QuestView quest : ClientQuestData.allQuests()) {
            if (NewMarkers.isNew(quest.id())) {
                fresh.add(quest.id().toString());
            }
        }
        json.add("newQuests", fresh);
        JsonArray dots = new JsonArray();
        for (QuestlineView line : ClientQuestData.questlines()) {
            if (NewMarkers.hasUnviewed(line.id())) {
                dots.add(line.id().toString());
            }
        }
        json.add("sidebarDots", dots);
    }

    private void describeTheme(JsonObject json) {
        QuestlineView card = QuestlineCompleteCard.current();
        json.addProperty("card", card == null ? "none" : card.id().toString());
        json.addProperty("theme", themeMenu.current().id().toString());
        json.addProperty("themeSetting", QuestlinesClientConfig.THEME.get());
        json.addProperty("themes", String.join(",", ThemeMenu.options().stream().map(Identifier::toString).toList()));
        json.addProperty("themeMenu", themeMenu.isOpen());
        json.addProperty("themeButton", themeMenu.buttonBox());
        json.addProperty("background", ThemeManager.background(BookSession.home ? null : canvas.questline())
                .map(background -> background.texture() + "@" + background.mode().name().toLowerCase(Locale.ROOT)).orElse("none"));
    }

    /** Sizes and overlaps of the last frame's controls at the text scale. */
    private void describeLayout(JsonObject json, int listTop) {
        json.addProperty("textScale", ui.textScale());
        json.addProperty("toolbarRows", toolbar.rows());
        json.addProperty("toolbarOverlap", toolbar.overlap());
        json.addProperty("chipRows", chips.rows());
        json.addProperty("chipsCompact", chips.compact());
        json.addProperty("chipOverlap", chips.overlap());
        json.addProperty("listTop", listTop);
        json.addProperty("searchHeight", search.height());
        ScaledEditBox box = search.box();
        json.addProperty("searchBox", box == null ? "none" : box.getX() + "," + box.getY() + "," + box.getWidth()
                + "," + box.getHeight() + "@" + box.scale());
        json.addProperty("searchCursor", box == null ? -1 : box.getCursorPosition());
        json.addProperty("toolbarScaled", controls.toolbarScaled());
        json.addProperty("playtestScaled", controls.playtestScaled());
        json.addProperty("playtestControls", controls.playtestControls());
        json.addProperty("playtestOverlap", controls.playtestOverlap());
        json.addProperty("playtestFirst", controls.firstPlaytestControl());
    }
}
