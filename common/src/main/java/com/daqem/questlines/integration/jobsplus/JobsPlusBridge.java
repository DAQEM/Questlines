package com.daqem.questlines.integration.jobsplus;

import com.daqem.jobsplus.integration.arc.holder.holders.job.JobManager;
import com.daqem.jobsplus.integration.arc.holder.holders.powerup.PowerupManager;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * Direct lookups into Jobs+'s data-driven job and powerup managers. Only loaded when Jobs+ is installed.
 */
final class JobsPlusBridge {

    private JobsPlusBridge() {
    }

    static List<String> jobIds() {
        return JobManager.getInstance().getJobs().keySet().stream()
                .map(Identifier::toString)
                .sorted()
                .toList();
    }

    static List<String> powerupIds() {
        return PowerupManager.getInstance().getAllPowerups().keySet().stream()
                .map(Identifier::toString)
                .sorted()
                .toList();
    }
}
