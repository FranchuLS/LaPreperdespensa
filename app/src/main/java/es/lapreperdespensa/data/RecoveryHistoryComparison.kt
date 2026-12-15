package es.lapreperdespensa.data

/**
 * A comparison is only a review aid. It never imports, replays or drops an
 * operation: a person on the replacement central must choose and confirm.
 */
data class RecoveryHistory(
    val deviceKeyId: String,
    val cursor: Long,
    val accepted: List<SyncLogEntry>,
    val pendingIds: Set<String>,
)

data class RecoveryHistoryDifference(
    val deviceKeyId: String,
    val onlyOnPrimary: Set<String>,
    val onlyOnCandidate: Set<String>,
    val changedPayload: Set<String>,
    val candidatePending: Set<String>,
    val candidateGaps: List<LongRange>,
)

data class RecoveryReview(
    val primaryGaps: List<LongRange>,
    val differences: List<RecoveryHistoryDifference>,
)

object RecoveryHistoryComparison {
    fun compare(primary: RecoveryHistory, others: List<RecoveryHistory>): RecoveryReview {
        require(others.none { it.deviceKeyId == primary.deviceKeyId })
        require(others.map { it.deviceKeyId }.distinct().size == others.size)
        val main = checkedEntries(primary)
        val mainIds = main.keys
        return RecoveryReview(
            primaryGaps = gaps(primary),
            differences = others.map { candidate ->
                val entries = checkedEntries(candidate)
                val overlap = mainIds intersect entries.keys
                RecoveryHistoryDifference(
                    deviceKeyId = candidate.deviceKeyId,
                    onlyOnPrimary = mainIds - entries.keys,
                    onlyOnCandidate = entries.keys - mainIds,
                    changedPayload = overlap.filterTo(mutableSetOf()) { main.getValue(it) != entries.getValue(it) },
                    candidatePending = candidate.pendingIds,
                    candidateGaps = gaps(candidate),
                )
            },
        )
    }

    private fun checkedEntries(history: RecoveryHistory): Map<String, String> {
        require(history.deviceKeyId.isNotBlank() && history.cursor in 0 until Long.MAX_VALUE)
        require(history.accepted.all { it.sequence in 1..history.cursor && it.operationId.isNotBlank() })
        require(history.accepted.map { it.sequence }.distinct().size == history.accepted.size)
        val acceptedIds = history.accepted.map { it.operationId }.toSet()
        require(acceptedIds.size == history.accepted.size)
        require(history.pendingIds.none { it.isBlank() || it in acceptedIds })
        return history.accepted.associate { it.operationId to it.payload }
    }

    private fun gaps(history: RecoveryHistory): List<LongRange> {
        val result = mutableListOf<LongRange>()
        var expected = 1L
        for (entry in history.accepted.sortedBy { it.sequence }) {
            if (entry.sequence > expected) result += expected..(entry.sequence - 1)
            expected = entry.sequence + 1
        }
        if (expected <= history.cursor) result += expected..history.cursor
        return result
    }
}
