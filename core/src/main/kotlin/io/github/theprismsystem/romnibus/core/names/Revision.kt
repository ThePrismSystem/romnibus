package io.github.theprismsystem.romnibus.core.names

/**
 * A release's revision: one key per revision tag in its name, in tag order. A key holds its numbers in order: Rev A is
 * [1], Rev 0A is [0, 1], v1.10 is [1, 10] and a date is [year, month, day]. Keys compare in order, each number by
 * number, and a missing key or number is older than any, so [ORIGINAL], with no keys, is older than every revision.
 */
data class Revision(
    val keys: List<List<Int>>,
) : Comparable<Revision> {
    override fun compareTo(other: Revision): Int = inOrder(keys, other.keys) { a, b -> inOrder(a, b, Int::compareTo) }

    companion object {
        val ORIGINAL = Revision(emptyList())
    }
}

private fun <T> inOrder(
    a: List<T>,
    b: List<T>,
    compare: (T, T) -> Int,
): Int =
    a.indices
        .zip(b.indices)
        .map { (i, j) -> compare(a[i], b[j]) }
        .firstOrNull { it != 0 } ?: a.size.compareTo(b.size)
