package com.daqem.questlines.editor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The check interval; scanning reads the config folder, which needs the loader platform. */
class BookFolderWatchTest {

    @Test
    void dueEveryFortyTicks() {
        BookFolderWatch watch = new BookFolderWatch();
        int due = 0;
        int firstDue = -1;
        for (int tick = 1; tick <= 120; tick++) {
            if (watch.due()) {
                due++;
                if (firstDue < 0) {
                    firstDue = tick;
                }
            }
        }
        assertEquals(40, firstDue);
        assertEquals(3, due);
    }
}
