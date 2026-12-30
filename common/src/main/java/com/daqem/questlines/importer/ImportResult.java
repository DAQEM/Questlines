package com.daqem.questlines.importer;

import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;

import java.util.Map;

/**
 * A converted book, not yet written anywhere.
 *
 * @param documents book documents by id ({@code ns:book}, {@code ns:<line>/_questline}, {@code ns:<line>/<quest>},
 *                  {@code ns:reward_tables/<table>}), in the same JSON form the loader reads
 * @param lang      extra book translations, language code to key to text, written as
 *                  {@code <namespace>/lang/<code>.yaml}; empty when the source has one language
 * @param ids       which object each source id became
 * @param report    everything that could not be imported as is
 */
public record ImportResult(Map<Identifier, JsonObject> documents, Map<String, Map<String, String>> lang,
                           ImportIdMap ids, ImportReport report) {
}
