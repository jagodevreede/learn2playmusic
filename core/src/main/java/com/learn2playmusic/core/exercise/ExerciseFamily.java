package com.learn2playmusic.core.exercise;

import java.util.List;

/** An exercise type containing its numbered levels, in play order. */
public record ExerciseFamily(String id, String title, String description,
                             List<Exercise> levels) {

    public ExerciseFamily {
        if (id == null || id.isBlank() || title == null || title.isBlank()) {
            throw new IllegalArgumentException("Exercise family needs an id and title");
        }
        if (levels == null || levels.isEmpty()) {
            throw new IllegalArgumentException("Exercise family needs levels");
        }
        levels = List.copyOf(levels);
    }
}
