package com.itsupport.commandcenter.ticket.application;

import com.itsupport.commandcenter.catalog.application.CategoryView;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Finds the catalog category a file's category text names, ignoring case and accents: a category, a
 * subcategory whose name is used only once, or a path such as {@code Hardware/Printer}. Categories
 * are never created from a file.
 */
final class CategoryNameMatcher {

    /** {@code complete} is false when only the first part of a path was found. */
    record Match(UUID categoryId, UUID subcategoryId, boolean complete) {
    }

    private final List<CategoryView> tree;

    CategoryNameMatcher(List<CategoryView> tree) {
        this.tree = List.copyOf(tree);
    }

    Optional<Match> match(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Optional<Match> whole = top(text).map(category -> new Match(category.id(), null, true))
                .or(() -> onlySubcategory(text));
        if (whole.isPresent()) {
            return whole;
        }
        String[] parts = text.split("[/>\\\\]");
        if (parts.length < 2) {
            return Optional.empty();
        }
        return top(parts[0]).map(category -> category.subcategories().stream()
                .filter(sub -> fold(sub.name()).equals(fold(parts[1])))
                .findFirst()
                .map(sub -> new Match(category.id(), sub.id(), parts.length == 2))
                .orElse(new Match(category.id(), null, false)));
    }

    private Optional<CategoryView> top(String name) {
        return tree.stream().filter(category -> fold(category.name()).equals(fold(name))).findFirst();
    }

    private Optional<Match> onlySubcategory(String name) {
        List<Match> matches = tree.stream()
                .flatMap(category -> category.subcategories().stream()
                        .filter(sub -> fold(sub.name()).equals(fold(name)))
                        .map(sub -> new Match(category.id(), sub.id(), true)))
                .toList();
        return matches.size() == 1 ? Optional.of(matches.get(0)) : Optional.empty();
    }

    private static String fold(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKD).replaceAll("\\p{M}", "")
                .replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
    }
}
