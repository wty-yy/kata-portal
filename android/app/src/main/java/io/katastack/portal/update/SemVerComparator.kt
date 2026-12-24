package io.katastack.portal.update

data class ParsedSemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: List<String> = emptyList(),
) : Comparable<ParsedSemVer> {
    override fun compareTo(other: ParsedSemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)

        // Stable release always has higher precedence than pre-release of the same core version
        val thisPre = preRelease
        val otherPre = other.preRelease
        if (thisPre.isEmpty() && otherPre.isEmpty()) return 0
        if (thisPre.isEmpty()) return 1
        if (otherPre.isEmpty()) return -1

        val maxLen = maxOf(thisPre.size, otherPre.size)
        for (i in 0 until maxLen) {
            if (i >= thisPre.size) return -1
            if (i >= otherPre.size) return 1
            val a = thisPre[i]
            val b = otherPre[i]
            if (a == b) continue
            val aNum = a.toLongOrNull()
            val bNum = b.toLongOrNull()
            return when {
                aNum != null && bNum != null -> aNum.compareTo(bNum)
                aNum != null && bNum == null -> -1 // Numeric identifiers have lower precedence than non-numeric
                aNum == null && bNum != null -> 1
                else -> a.compareTo(b)
            }
        }
        return 0
    }
}

object SemVerComparator {
    private val SEMVER_REGEX = Regex(
        pattern = """^[vV]?(\d+)(?:\.(\d+))?(?:\.(\d+))?(?:-([0-9A-Za-z.-]+))?(?:\+[0-9A-Za-z.-]+)?$""",
    )

    fun normalize(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V")

    fun parse(raw: String): ParsedSemVer? {
        val trimmed = raw.trim()
        val match = SEMVER_REGEX.matchEntire(trimmed) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        val patch = match.groupValues[3].takeIf { it.isNotEmpty() }?.toIntOrNull() ?: 0
        val pre = match.groupValues[4]
            .takeIf { it.isNotEmpty() }
            ?.split('.')
            ?.filter { it.isNotEmpty() }
            ?: emptyList()
        return ParsedSemVer(major = major, minor = minor, patch = patch, preRelease = pre)
    }

    fun compare(a: String, b: String): Int {
        val parsedA = parse(a)
        val parsedB = parse(b)
        if (parsedA != null && parsedB != null) {
            return parsedA.compareTo(parsedB)
        }
        return normalize(a).compareTo(normalize(b))
    }

    fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remote = parse(remoteVersion) ?: return false
        val current = parse(currentVersion) ?: return false
        return remote > current
    }
}
