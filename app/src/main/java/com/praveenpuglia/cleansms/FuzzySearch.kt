package com.praveenpuglia.cleansms

/**
 * Simple fuzzy search implementation for message content.
 * Scores results based on various factors like exact match, word boundary match, etc.
 */
object FuzzySearch {
    
    /**
     * Calculate relevance score for a message body against a search query.
     * Higher score = more relevant.
     * Returns 0.0 if no match found.
     */
    fun score(body: String, query: String): Double {
        if (query.isBlank()) return 0.0
        
        val bodyLower = body.lowercase()
        val queryLower = query.lowercase()
        val queryWords = queryLower.split(Regex("\\s+")).filter { it.isNotBlank() }
        
        var totalScore = 0.0
        
        // Check for exact phrase match (highest priority)
        if (bodyLower.contains(queryLower)) {
            totalScore += 100.0
            
            // Bonus for match at start of message
            if (bodyLower.startsWith(queryLower)) {
                totalScore += 50.0
            }
            
            // Bonus for match at word boundary
            val wordBoundaryPattern = Regex("\\b${Regex.escape(queryLower)}")
            if (wordBoundaryPattern.containsMatchIn(bodyLower)) {
                totalScore += 30.0
            }
            
            // Count occurrences
            var count = 0
            var index = 0
            while (true) {
                index = bodyLower.indexOf(queryLower, index)
                if (index < 0) break
                count++
                index++
            }
            totalScore += count * 5.0
        } else if (queryWords.size > 1) {
            // Multi-word query: check if all words are present
            var allWordsFound = true
            var wordMatchScore = 0.0
            
            for (word in queryWords) {
                if (bodyLower.contains(word)) {
                    wordMatchScore += 20.0
                    
                    // Bonus for word boundary match
                    val wordBoundary = Regex("\\b${Regex.escape(word)}")
                    if (wordBoundary.containsMatchIn(bodyLower)) {
                        wordMatchScore += 10.0
                    }
                } else {
                    allWordsFound = false
                }
            }
            
            if (allWordsFound) {
                totalScore += wordMatchScore + 30.0 // Bonus for all words present
            } else {
                totalScore += wordMatchScore * 0.5 // Partial match
            }
        }
        
        // Fuzzy matching: check for character sequence (for typos)
        if (totalScore == 0.0 && queryLower.length >= 3) {
            val fuzzyScore = fuzzyCharacterMatch(bodyLower, queryLower)
            if (fuzzyScore > 0.6) {
                totalScore += fuzzyScore * 30.0
            }
        }
        
        return totalScore
    }
    
    /**
     * Check if query characters appear in order within the body.
     * Returns a score between 0 and 1.
     */
    private fun fuzzyCharacterMatch(body: String, query: String): Double {
        var queryIndex = 0
        var matches = 0
        var consecutiveMatches = 0
        var maxConsecutive = 0
        
        for (char in body) {
            if (queryIndex < query.length && char == query[queryIndex]) {
                matches++
                consecutiveMatches++
                maxConsecutive = maxOf(maxConsecutive, consecutiveMatches)
                queryIndex++
            } else {
                consecutiveMatches = 0
            }
        }
        
        if (matches == 0) return 0.0
        
        val matchRatio = matches.toDouble() / query.length
        val consecutiveBonus = maxConsecutive.toDouble() / query.length * 0.3
        
        return (matchRatio * 0.7 + consecutiveBonus).coerceIn(0.0, 1.0)
    }
    
    /**
     * Search and rank messages by relevance.
     * Prioritizes contact name matches - if a contact's name matches the query,
     * all messages from that contact will appear first.
     */
    fun search(messages: List<SearchResultItem>, query: String): List<SearchResultItem> {
        if (query.isBlank()) return messages.sortedByDescending { it.date }
        
        val queryLower = query.lowercase()
        
        return messages
            .map { msg -> 
                val bodyScore = score(msg.body, query)
                val contactName = msg.senderDisplay ?: msg.sender
                val contactNameLower = contactName.lowercase()
                
                // Calculate contact name score with higher weight
                var contactScore = 0.0
                
                // Exact contact name match gets very high priority
                if (contactNameLower == queryLower) {
                    contactScore = 500.0
                }
                // Contact name starts with query (e.g., "John" matches "John Smith")
                else if (contactNameLower.startsWith(queryLower)) {
                    contactScore = 400.0
                }
                // Query is contained in contact name
                else if (contactNameLower.contains(queryLower)) {
                    contactScore = 300.0
                }
                // Word boundary match in contact name
                else {
                    val words = contactNameLower.split(Regex("\\s+"))
                    for (word in words) {
                        if (word.startsWith(queryLower)) {
                            contactScore = 250.0
                            break
                        } else if (word.contains(queryLower)) {
                            contactScore = 150.0
                        }
                    }
                }
                
                // If no contact match, try partial/fuzzy contact name search
                if (contactScore == 0.0 && queryLower.length >= 2) {
                    val partialContactScore = score(contactName, query)
                    if (partialContactScore > 0) {
                        contactScore = partialContactScore * 1.5 // Boost contact matches slightly
                    }
                }
                
                val totalScore = bodyScore + contactScore
                msg.copy(relevanceScore = totalScore)
            }
            .filter { it.relevanceScore > 0 }
            .sortedWith(compareByDescending<SearchResultItem> { it.relevanceScore }
                .thenByDescending { it.date }) // Secondary sort by date for same relevance
    }

    /**
     * Character ranges in [text] worth highlighting for [query], worked out the same way [score]
     * matches: literal occurrences first (all of them, case-insensitive), then each word of a
     * multi-word query, and otherwise the greedy subsequence that makes a fuzzy match. Ranges are
     * inclusive and never overlap within a run (consecutive fuzzy characters are merged).
     */
    fun highlightRanges(text: String, query: String): List<IntRange> {
        if (text.isEmpty() || query.isBlank()) return emptyList()
        val textLower = text.lowercase()
        val queryLower = query.lowercase()
        val literal = literalRanges(textLower, queryLower)
        if (literal.isNotEmpty()) return literal
        val words = queryLower.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size > 1) {
            val wordRanges = words.flatMap { word -> literalRanges(textLower, word) }.sortedBy { it.first }
            if (wordRanges.isNotEmpty()) return wordRanges
        }
        if (queryLower.length < 3) return emptyList()
        val indices = subsequenceIndices(textLower, queryLower)
        if (indices.size != queryLower.length) return emptyList()
        return mergeRuns(indices)
    }

    /** Every case-insensitive occurrence of [query] in [text], allowing overlaps. */
    private fun literalRanges(text: String, query: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        var start = 0
        while (true) {
            val index = text.indexOf(query, start)
            if (index < 0) break
            ranges += index until index + query.length
            start = index + 1
        }
        return ranges
    }

    /** Indices of the characters consumed by the greedy in-order match of [query] in [text]. */
    private fun subsequenceIndices(text: String, query: String): List<Int> {
        val indices = mutableListOf<Int>()
        var queryIndex = 0
        for (index in text.indices) {
            if (queryIndex < query.length && text[index] == query[queryIndex]) {
                indices += index
                queryIndex++
            }
        }
        return indices
    }

    private fun mergeRuns(indices: List<Int>): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        var start = indices.first()
        var end = start
        for (index in indices.drop(1)) {
            if (index == end + 1) {
                end = index
            } else {
                ranges += start..end
                start = index
                end = index
            }
        }
        ranges += start..end
        return ranges
    }
}

