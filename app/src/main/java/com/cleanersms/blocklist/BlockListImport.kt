package com.cleanersms.blocklist

/**
 * Works out what an imported list would add to [com.cleanersms.SenderRule.BLOCKED] before anything is
 * stored. Pure Kotlin: callers pass how sender addresses are keyed and matched, so the same rules the
 * app already uses decide what's new, what's already blocked and what's a repeat in the list.
 */
object BlockListImport {
    data class Plan(
        /** Keys to add, in the order they first appeared. */
        val add: List<String>,
        /** Unique entries the existing rules already cover. */
        val alreadyBlocked: Int,
        /** Entries repeated in the incoming list (after keying). */
        val duplicates: Int,
        /** Fields that weren't a phone number or sender ID. */
        val invalid: Int,
    ) {
        /** Entries that parsed as a sender, repeated or not. */
        val valid: Int get() = add.size + alreadyBlocked + duplicates

        /** Entries left out because they're already blocked or repeated. */
        val skipped: Int get() = alreadyBlocked + duplicates
    }

    /**
     * @param existing keys currently stored for the rule (matched with [match] before comparison).
     * @param keyOf turns a parsed entry into the key that gets stored.
     * @param match widens a sender the way the app currently matches rules (grouping may be on).
     */
    fun plan(
        parsed: ParsedBlockList,
        existing: Set<String>,
        keyOf: (String) -> String,
        match: (String) -> String = keyOf,
    ): Plan {
        val blocked = existing.mapTo(HashSet()) { match(it) }
        val seen = HashSet<String>()
        val add = ArrayList<String>()
        var alreadyBlocked = 0
        var duplicates = 0
        for (entry in parsed.entries) {
            val key = keyOf(entry)
            val lookup = match(key)
            if (!seen.add(lookup)) {
                duplicates++
                continue
            }
            if (lookup in blocked) {
                alreadyBlocked++
                continue
            }
            add += key
        }
        return Plan(add, alreadyBlocked, duplicates, parsed.invalid)
    }
}
