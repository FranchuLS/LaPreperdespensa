package es.lapreperdespensa.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RecoveryHistoryComparisonTest {
    private fun entry(sequence: Long, id: String, payload: String = id) =
        SyncLogEntry(sequence, id, payload)

    @Test fun oneClientCanBePrimaryWithoutWaitingForOthers() {
        val primary = RecoveryHistory("phone-a", 2, listOf(entry(1, "a"), entry(2, "b")), emptySet())
        assertEquals(RecoveryReview(emptyList(), emptyList()), RecoveryHistoryComparison.compare(primary, emptyList()))
    }

    @Test fun reportsGapsUniqueOperationsChangedPayloadAndPendingWithoutApplyingAny() {
        val primary = RecoveryHistory("phone-a", 4, listOf(entry(1, "a"), entry(4, "d")), emptySet())
        val other = RecoveryHistory("phone-b", 4,
            listOf(entry(1, "a", "different"), entry(2, "b"), entry(4, "d")), setOf("offline"))
        val review = RecoveryHistoryComparison.compare(primary, listOf(other))
        assertEquals(listOf(2L..3L), review.primaryGaps)
        assertEquals(RecoveryHistoryDifference("phone-b", emptySet(), setOf("b"), setOf("a"),
            setOf("offline"), listOf(3L..3L)), review.differences.single())
    }

    @Test fun rejectsDuplicateIdsAndSequencesInsteadOfSilentlyMerging() {
        val primary = RecoveryHistory("phone-a", 3, listOf(entry(1, "same"), entry(2, "same")), emptySet())
        assertThrows(IllegalArgumentException::class.java) {
            RecoveryHistoryComparison.compare(primary, emptyList())
        }
        val duplicateSequence = RecoveryHistory("phone-a", 3, listOf(entry(1, "a"), entry(1, "b")), emptySet())
        assertThrows(IllegalArgumentException::class.java) {
            RecoveryHistoryComparison.compare(duplicateSequence, emptyList())
        }
    }

    @Test fun flagsMissingTailAndRejectsAnAcceptedOperationStillMarkedPending() {
        val primary = RecoveryHistory("phone-a", 5, listOf(entry(1, "a")), emptySet())
        assertEquals(listOf(2L..5L), RecoveryHistoryComparison.compare(primary, emptyList()).primaryGaps)
        assertThrows(IllegalArgumentException::class.java) {
            RecoveryHistoryComparison.compare(primary.copy(pendingIds = setOf("a")), emptyList())
        }
    }
}
