package com.itsupport.archfixture.good.shared;

/** Architecture fixture (ArchitectureRulesTest): shared kernel helper used by a domain class. */
public final class ReferenceFormat {

    private ReferenceFormat() {
    }

    public static String normalize(String reference) {
        return reference.strip().toUpperCase(java.util.Locale.ROOT);
    }
}
