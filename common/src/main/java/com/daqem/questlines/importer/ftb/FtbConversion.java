package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportIdMap;
import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ImportValidator;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * What every part of one book conversion shares: the pack and its index, the file level defaults, the target
 * namespace and validator, the id map of an earlier import, and the report, id map and documents being written.
 */
record FtbConversion(FtbPack pack, FtbIndex index, FtbFileDefaults file, String ns, ImportValidator validator,
                     @Nullable ImportIdMap previous, ImportReport report, ImportIdMap ids,
                     Map<Identifier, JsonObject> documents) {

    /** An id in the target namespace. */
    Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(ns, path);
    }
}
