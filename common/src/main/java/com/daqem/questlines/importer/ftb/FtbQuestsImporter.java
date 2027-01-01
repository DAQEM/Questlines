package com.daqem.questlines.importer.ftb;

import com.daqem.knot.api.platform.Platform;
import com.daqem.questlines.importer.BookImporter;
import com.daqem.questlines.importer.ImportIdMap;
import com.daqem.questlines.importer.ImportOptions;
import com.daqem.questlines.importer.ImportResult;
import com.daqem.questlines.importer.ProgressImport;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Imports FTB Quests books in the SNBT format of FTB Quests 1.16 and later ({@code config/ftbquests/quests}) and
 * team progress ({@code <world>/ftbquests/*.snbt}). Only reads the files; FTB Quests does not have to be installed.
 */
public final class FtbQuestsImporter implements BookImporter {

    public static final String ID = "ftbquests";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "FTB Quests";
    }

    @Override
    public Path defaultSource(MinecraftServer server) {
        return Platform.INFO.getConfigFolder().resolve("ftbquests").resolve("quests");
    }

    @Override
    public ImportResult convert(Path source, ImportOptions options) throws IOException {
        return FtbBookConverter.convert(FtbPack.load(source), options);
    }

    @Override
    public boolean supportsProgress() {
        return true;
    }

    @Override
    public Path defaultProgressSource(MinecraftServer server) {
        return server.getWorldPath(new LevelResource("ftbquests"));
    }

    @Override
    public ProgressImport convertProgress(Path source, ImportIdMap ids) throws IOException {
        return FtbProgress.convert(source, ids);
    }
}
