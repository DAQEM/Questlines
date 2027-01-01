package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The loot crate of an FTB reward table: how the crate item looks and how often mobs drop it. Both become fields of
 * the Questlines reward table.
 */
final class FtbCrates {

    /** Mob kinds in the order their drop chance is preferred: monsters', else passive mobs', else bosses'. */
    private static final String[] KINDS = {"monster", "passive", "boss"};
    private static final int BOSS = 2;

    private final FtbConversion conversion;
    private final ImportReport report;
    private final FtbLocalizedText text;

    FtbCrates(FtbConversion conversion, FtbLocalizedText text) {
        this.conversion = conversion;
        this.report = conversion.report();
        this.text = text;
    }

    /** Adds {@code crate_drops} and {@code crate} to a table document when its FTB table has a loot crate. */
    void addTo(JsonObject table, JsonObject tableNbt, String source, String target) {
        if (!tableNbt.has("loot_crate")) {
            return;
        }
        JsonObject crate = Nbt.compound(tableNbt, "loot_crate");
        JsonObject drops = drops(crate, source, target);
        if (drops != null) {
            table.add("crate_drops", drops);
        }
        JsonObject look = look(crate, source, target);
        if (look != null) {
            table.add("crate", look);
        }
    }

    /**
     * The crate item's look: FTB's {@code item_name}, {@code color} (RGB; white is the default and left out) and
     * {@code glow} become the table's {@code crate: {name, color, glow}}.
     */
    private @Nullable JsonObject look(JsonObject crate, String source, String target) {
        JsonObject look = new JsonObject();
        String name = Nbt.str(crate, "item_name");
        if (!name.isEmpty()) {
            look.add("name", text.convert(name, source, target));
        }
        if (crate.has("color")) {
            int color = Nbt.integer(crate, "color", 0xFFFFFF) & 0xFFFFFF;
            if (color != 0xFFFFFF) {
                look.addProperty("color", String.format(Locale.ROOT, "#%06X", color));
            }
        }
        if (Nbt.bool(crate, "glow")) {
            look.addProperty("glow", true);
        }
        return look.isEmpty() ? null : look;
    }

    /**
     * FTB Quests drops at most one crate per kill: the weights of every crate table and of "no drop" for the mob's kind
     * (passive, monster or boss) decide which. Questlines rolls each table on its own, so each kind's share becomes a
     * chance. One chance per table: monsters', else passive mobs', else bosses' (limited to {@code #c:bosses}).
     */
    private @Nullable JsonObject drops(JsonObject crate, String source, String target) {
        if (!Nbt.bool(conversion.pack().data, "drop_loot_crates")) {
            return null;
        }
        double[] chances = chances(crate);
        int chosen = chances[0] > 0 ? 0 : chances[1] > 0 ? 1 : chances[BOSS] > 0 ? BOSS : -1;
        if (chosen < 0) {
            return null;
        }
        double chance = Math.clamp(Math.round(chances[chosen] * 10000.0) / 10000.0, 0.0001, 1.0);
        JsonObject drops = new JsonObject();
        drops.addProperty("chance", chance);
        if (chosen == BOSS) {
            JsonArray only = new JsonArray();
            only.add("#c:bosses");
            drops.add("only", only);
        }
        reportChances(chances, chosen, chance, source, target);
        return drops;
    }

    /** The crate's chance to drop for each of {@link #KINDS}, or 0 when it does not drop from that kind. */
    private double[] chances(JsonObject crate) {
        JsonObject noDrop = Nbt.compound(conversion.pack().data, "loot_crate_no_drop");
        double[] chances = new double[KINDS.length];
        for (int i = 0; i < KINDS.length; i++) {
            String kind = KINDS[i];
            int own = Nbt.integer(Nbt.compound(crate, "drops"), kind, 0);
            if (own <= 0) {
                continue;
            }
            double total = Nbt.integer(noDrop, kind, kind.equals("passive") ? 4000 : kind.equals("monster") ? 600 : 0);
            for (FtbIndex.Table other : conversion.index().tablesByHex.values()) {
                JsonObject otherCrate = Nbt.compound(other.file.nbt(), "loot_crate");
                if (other.file.nbt().has("loot_crate")) {
                    total += Math.max(0, Nbt.integer(Nbt.compound(otherCrate, "drops"), kind, 0));
                }
            }
            chances[i] = own / total;
        }
        return chances;
    }

    private void reportChances(double[] chances, int chosen, double chance, String source, String target) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < KINDS.length; i++) {
            if (chances[i] > 0) {
                parts.add(KINDS[i] + " " + String.format(Locale.ROOT, "%.2f%%", chances[i] * 100));
            }
        }
        boolean mixed = parts.size() > 1;
        if (mixed || chosen != BOSS) {
            report.approximated(source, target, "loot_crate drops", "Drop chance " + String.format(Locale.ROOT, "%.2f%%", chance * 100)
                    + " from " + (chosen == BOSS ? "bosses" : "every mob") + "; FTB Quests: " + String.join(", ", parts));
        }
    }
}
