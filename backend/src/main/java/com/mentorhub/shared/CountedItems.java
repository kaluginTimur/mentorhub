package com.mentorhub.shared;

import java.util.List;

/**
 * The items of one page and the number of matching items on all pages, for a caller that knows the page it asked for.
 */
public record CountedItems<T>(List<T> items, long totalItems) {

    public CountedItems {
        items = List.copyOf(items);
    }
}
