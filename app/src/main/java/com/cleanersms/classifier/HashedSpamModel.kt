package com.cleanersms.classifier

import java.io.InputStream
import java.text.Normalizer
import java.util.Base64
import java.util.Locale
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sqrt

/** MurmurHash3 x86 32-bit, the exact hash scikit-learn's FeatureHasher uses (seed 0). */
object MurmurHash3 {
    fun hash32(data: ByteArray, seed: Int = 0): Int {
        val c1 = 0xcc9e2d51.toInt()
        val c2 = 0x1b873593.toInt()
        var h1 = seed
        val length = data.size
        val blocks = length ushr 2
        for (i in 0 until blocks) {
            val base = i shl 2
            var k1 = (data[base].toInt() and 0xff) or
                ((data[base + 1].toInt() and 0xff) shl 8) or
                ((data[base + 2].toInt() and 0xff) shl 16) or
                ((data[base + 3].toInt() and 0xff) shl 24)
            k1 *= c1
            k1 = Integer.rotateLeft(k1, 15)
            k1 *= c2
            h1 = h1 xor k1
            h1 = Integer.rotateLeft(h1, 13)
            h1 = h1 * 5 + 0xe6546b64.toInt()
        }
        var k1 = 0
        val tailStart = blocks shl 2
        when (length and 3) {
            3 -> {
                k1 = k1 xor ((data[tailStart + 2].toInt() and 0xff) shl 16)
                k1 = k1 xor ((data[tailStart + 1].toInt() and 0xff) shl 8)
                k1 = k1 xor (data[tailStart].toInt() and 0xff)
                k1 *= c1
                k1 = Integer.rotateLeft(k1, 15)
                k1 *= c2
                h1 = h1 xor k1
            }
            2 -> {
                k1 = k1 xor ((data[tailStart + 1].toInt() and 0xff) shl 8)
                k1 = k1 xor (data[tailStart].toInt() and 0xff)
                k1 *= c1
                k1 = Integer.rotateLeft(k1, 15)
                k1 *= c2
                h1 = h1 xor k1
            }
            1 -> {
                k1 = k1 xor (data[tailStart].toInt() and 0xff)
                k1 *= c1
                k1 = Integer.rotateLeft(k1, 15)
                k1 *= c2
                h1 = h1 xor k1
            }
        }
        h1 = h1 xor length
        h1 = h1 xor (h1 ushr 16)
        h1 *= 0x85ebca6b.toInt()
        h1 = h1 xor (h1 ushr 13)
        h1 *= 0xc2b2ae35.toInt()
        h1 = h1 xor (h1 ushr 16)
        return h1
    }
}

/**
 * Kotlin inference for the tiny hashed logistic-regression spam model
 * (assets/classifier/hashed_int8.json.gz): hashed word 1-2 grams (16,384 buckets) and
 * char_wb 3-5 grams (32,768 buckets), L2-normalised per block, int8 weights.
 *
 * Tokenization and feature hashing mirror scikit-learn's HashingVectorizer
 * (lowercase, unicode accent stripping, FeatureHasher with MurmurHash3 seed 0, sum_duplicates,
 * per-block L2 normalisation) exactly, so scores match the training pipeline.
 */
class HashedSpamModel private constructor(
    val format: String,
    val wordNgramMin: Int,
    val wordNgramMax: Int,
    val wordBuckets: Int,
    val charNgramMin: Int,
    val charNgramMax: Int,
    val charBuckets: Int,
    val coefScale: Double,
    val intercept: Double,
    val weights: IntArray,
) {
    val featureCount: Int get() = weights.size

    /** Spam probability in 0..1. */
    fun probability(text: String): Double {
        val preprocessed = preprocess(text)
        val tokens = wordTokens(preprocessed)
        val wordCounts = HashMap<Int, Int>()
        val n = tokens.size
        val minN = wordNgramMin
        val maxN = wordNgramMax
        if (minN <= 1 && n > 0) {
            for (token in tokens) increment(wordCounts, bucketFor(token, wordBuckets))
        }
        val startN = maxOf(2, minN)
        val endN = min(maxN, n)
        if (startN <= endN) {
            for (ng in startN..endN) {
                for (i in 0..(n - ng)) {
                    val builder = StringBuilder(tokens[i])
                    for (j in 1 until ng) {
                        builder.append(' ').append(tokens[i + j])
                    }
                    increment(wordCounts, bucketFor(builder.toString(), wordBuckets))
                }
            }
        }

        val charCounts = HashMap<Int, Int>()
        for (gram in charWbNgrams(preprocessed, charNgramMin, charNgramMax)) {
            increment(charCounts, bucketFor(gram, charBuckets))
        }

        var logit = intercept
        val wordNorm = l2Norm(wordCounts)
        if (wordNorm > 0.0) {
            for ((bucket, count) in wordCounts) {
                logit += (count.toDouble() / wordNorm) * weights[bucket] * coefScale
            }
        }
        val charNorm = l2Norm(charCounts)
        if (charNorm > 0.0) {
            for ((bucket, count) in charCounts) {
                logit += (count.toDouble() / charNorm) * weights[wordBuckets + bucket] * coefScale
            }
        }
        return 1.0 / (1.0 + exp(-logit))
    }

    private fun increment(counts: HashMap<Int, Int>, bucket: Int) {
        counts[bucket] = (counts[bucket] ?: 0) + 1
    }

    private fun l2Norm(counts: Map<Int, Int>): Double {
        var sum = 0.0
        for (count in counts.values) sum += count.toDouble() * count
        return sqrt(sum)
    }

    companion object {
        fun parse(json: String): HashedSpamModel {
            val root = MiniJson.obj(MiniJson.parse(json))
            val wordNgrams = root.doubleList("word_ngrams").map { it.toInt() }
            val charNgrams = root.doubleList("char_ngrams").map { it.toInt() }
            require(wordNgrams.size == 2 && charNgrams.size == 2) { "Bad ngram config" }
            val wordBuckets = root.int("word_buckets")
            val charBuckets = root.int("char_buckets")
            val bytes = Base64.getDecoder().decode(root.string("coef_int8_b64"))
            require(bytes.size == wordBuckets + charBuckets) { "Hashed model weight size mismatch" }
            require(root["alternate_sign"] == false || root["alternate_sign"] == null) { "Unsupported alternate_sign" }
            return HashedSpamModel(
                format = root["format"] as? String ?: "",
                wordNgramMin = wordNgrams[0],
                wordNgramMax = wordNgrams[1],
                wordBuckets = wordBuckets,
                charNgramMin = charNgrams[0],
                charNgramMax = charNgrams[1],
                charBuckets = charBuckets,
                coefScale = root.double("coef_scale"),
                intercept = root.double("intercept"),
                weights = IntArray(bytes.size) { bytes[it].toInt() },
            )
        }

        fun load(input: InputStream): HashedSpamModel =
            input.use { parse(it.readBytes().toString(Charsets.UTF_8)) }

        internal fun bucketFor(token: String, buckets: Int): Int {
            val h = MurmurHash3.hash32(token.toByteArray(Charsets.UTF_8), 0)
            return if (h == Int.MIN_VALUE) {
                (2147483647 - (buckets - 1)) % buckets
            } else {
                abs(h) % buckets
            }
        }

        /** scikit-learn's preprocessor for `lowercase=True, strip_accents='unicode'`. */
        internal fun preprocess(text: String): String {
            val lower = text.lowercase(Locale.ROOT)
            return stripAccentsUnicode(lower)
        }

        internal fun stripAccentsUnicode(text: String): String {
            var ascii = true
            for (ch in text) {
                if (ch.code > 127) {
                    ascii = false
                    break
                }
            }
            if (ascii) return text
            val normalized = Normalizer.normalize(text, Normalizer.Form.NFKD)
            val out = StringBuilder(normalized.length)
            var i = 0
            while (i < normalized.length) {
                val cp = normalized.codePointAt(i)
                if (!CombiningMarks.hasCombiningClass(cp)) out.appendCodePoint(cp)
                i += Character.charCount(cp)
            }
            return out.toString()
        }

        /**
         * Python `re.findall(r"(?u)\b\w\w+\b", text)`: maximal runs of Python word characters
         * (letters, digits, numeric symbols and underscore) with at least two code points.
         */
        internal fun wordTokens(text: String): List<String> {
            val out = ArrayList<String>()
            var i = 0
            val length = text.length
            while (i < length) {
                val cp = text.codePointAt(i)
                if (isPythonWordChar(cp)) {
                    val start = i
                    while (i < length) {
                        val next = text.codePointAt(i)
                        if (!isPythonWordChar(next)) break
                        i += Character.charCount(next)
                    }
                    if (text.codePointCount(start, i) >= 2) out.add(text.substring(start, i))
                } else {
                    i += Character.charCount(cp)
                }
            }
            return out
        }

        private fun isPythonWordChar(cp: Int): Boolean {
            if (cp == '_'.code) return true
            if (Character.isLetterOrDigit(cp)) return true
            val type = Character.getType(cp)
            return type == Character.LETTER_NUMBER.toInt() || type == Character.OTHER_NUMBER.toInt()
        }

        /**
         * scikit-learn `_char_wb_ngrams`: split on whitespace, pad each word with spaces on both
         * sides, then take character n-grams within the padded word. Indexing is by Unicode code
         * point, like Python strings (not UTF-16 code units).
         */
        internal fun charWbNgrams(text: String, minN: Int, maxN: Int): List<String> {
            val out = ArrayList<String>()
            val words = splitPythonWhitespace(text)
            for (word in words) {
                val codePoints = word.codePoints().toArray()
                val padded = IntArray(codePoints.size + 2)
                padded[0] = ' '.code
                System.arraycopy(codePoints, 0, padded, 1, codePoints.size)
                padded[padded.size - 1] = ' '.code
                val wordLength = padded.size
                for (n in minN..maxN) {
                    var offset = 0
                    out.add(sliceCodePoints(padded, 0, min(n, wordLength)))
                    while (offset + n < wordLength) {
                        offset++
                        out.add(sliceCodePoints(padded, offset, offset + n))
                    }
                    if (offset == 0) break
                }
            }
            return out
        }

        private fun sliceCodePoints(codePoints: IntArray, from: Int, to: Int): String {
            val end = min(to, codePoints.size)
            if (from >= end) return ""
            val out = StringBuilder(end - from)
            for (i in from until end) out.appendCodePoint(codePoints[i])
            return out.toString()
        }

        internal fun splitPythonWhitespace(text: String): List<String> {
            val out = ArrayList<String>()
            val current = StringBuilder()
            var i = 0
            while (i < text.length) {
                val cp = text.codePointAt(i)
                if (isPythonWhitespace(cp)) {
                    if (current.isNotEmpty()) {
                        out.add(current.toString())
                        current.setLength(0)
                    }
                } else {
                    current.appendCodePoint(cp)
                }
                i += Character.charCount(cp)
            }
            if (current.isNotEmpty()) out.add(current.toString())
            return out
        }

        private fun isPythonWhitespace(cp: Int): Boolean =
            cp == 0x85 || Character.isWhitespace(cp) || Character.isSpaceChar(cp)
    }
}
