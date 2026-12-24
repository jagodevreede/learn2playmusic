package com.learn2playmusic.core.exercise;

/**
 * The four Prima Vista register choices. Each maps to an exercise id that the
 * library stores progress under; the actual notes are generated fresh for
 * every run by {@link PrimaVistaGenerator}.
 */
public enum PrimaVistaLevel {

    WHOLE("whole", "Whole register", "All notes across your selected range."),
    LOWER("lower", "Lower register", "The lower third of your selected range."),
    MIDDLE("middle", "Middle register", "The middle third of your selected range."),
    UPPER("upper", "Upper register", "The upper third of your selected range.");

    public static final String FAMILY_ID = "prima-vista";

    private final String slug;
    private final String title;
    private final String description;

    PrimaVistaLevel(String slug, String title, String description) {
        this.slug = slug;
        this.title = title;
        this.description = description;
    }

    public String id() {
        return FAMILY_ID + "/" + slug;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public static java.util.Optional<PrimaVistaLevel> fromId(String exerciseId) {
        if (exerciseId == null) return java.util.Optional.empty();
        for (PrimaVistaLevel level : values()) {
            if (level.id().equals(exerciseId)) return java.util.Optional.of(level);
        }
        return java.util.Optional.empty();
    }

    public static boolean isPrimaVistaId(String exerciseId) {
        return exerciseId != null && exerciseId.startsWith(FAMILY_ID + "/");
    }
}
