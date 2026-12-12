package dz.pointage.common;

import java.util.List;

public record PageResponse<T>(List<T> items, int page, int size, long total) {
    @com.fasterxml.jackson.annotation.JsonProperty("totalPages")
    public int totalPages() {
        return size == 0 ? 0 : (int) Math.ceil((double) total / size);
    }

    public static int clampSize(Integer size) {
        if (size == null || size <= 0) return 20;
        return Math.min(size, 200);
    }

    public static int clampPage(Integer page) {
        return page == null || page < 0 ? 0 : page;
    }
}
