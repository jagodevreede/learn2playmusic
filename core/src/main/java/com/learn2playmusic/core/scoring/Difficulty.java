package com.learn2playmusic.core.scoring;

/**
 * How strictly a performance is judged.
 * <ul>
 *   <li>{@link #EASY} — only the right note has to be played; timing is ignored.</li>
 *   <li>{@link #MEDIUM} — right note with a forgiving onset window.
 *       TODO: take note duration into account.</li>
 *   <li>{@link #HARD} — right note at the right time (the "real" tempo rule).</li>
 * </ul>
 */
public enum Difficulty {
    EASY,
    MEDIUM,
    HARD
}
