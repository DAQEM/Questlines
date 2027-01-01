package com.daqem.questlines.progress;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Remembers the last saved snapshot per key so a save only writes holders whose data changed. Snapshots must have a
 * value-based {@code equals} (encoded NBT tags do).
 */
public final class DirtyTracker<K> {

    private final Map<K, Object> saved = new HashMap<>();

    /** Records the state that is already on disk, for example right after loading. */
    public void baseline(K key, Object snapshot) {
        saved.put(key, Objects.requireNonNull(snapshot));
    }

    /**
     * Records {@code snapshot} as saved and returns whether it differs from the previous one. A key without a
     * previous snapshot counts as changed.
     */
    public boolean changed(K key, Object snapshot) {
        Object previous = saved.put(key, Objects.requireNonNull(snapshot));
        return !snapshot.equals(previous);
    }

    public void forget(K key) {
        saved.remove(key);
    }

    public void clear() {
        saved.clear();
    }

    public int size() {
        return saved.size();
    }
}
