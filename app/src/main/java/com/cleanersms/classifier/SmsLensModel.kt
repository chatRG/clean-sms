package com.cleanersms.classifier

import java.io.InputStream
import java.util.Base64

/** Bundled smslens 1.1.0 int8 linear model (MIT, see assets/classifier/SMSLENS-LICENSE.txt). */
class SmsLensModel(
    val version: String,
    val categories: List<String>,
    val priority: Map<String, String>,
    val featScale: Double,
    val featNames: List<String>,
    val wVocab: List<String>,
    val wIdf: DoubleArray,
    val cVocab: List<String>,
    val cIdf: DoubleArray,
    val scales: DoubleArray,
    val bias: DoubleArray,
    val nCols: Int,
    val weights: IntArray,
) {
    companion object {
        fun parse(json: String): SmsLensModel {
            val root = MiniJson.obj(MiniJson.parse(json))
            val priorityMap = (root["priority"] as? Map<*, *>).orEmpty()
                .entries.associate { (k, v) -> k as String to v as String }
            val categories = root.stringList("categories")
            val weights = Base64.getDecoder().decode(root.string("weights_i8_b64"))
            val nCols = root.int("n_cols")
            require(weights.size == nCols * categories.size) { "Model weight size mismatch" }
            return SmsLensModel(
                version = root["version"] as? String ?: "",
                categories = categories,
                priority = priorityMap,
                featScale = root.double("feat_scale"),
                featNames = root.stringList("feat_names"),
                wVocab = root.stringList("w_vocab"),
                wIdf = root.doubleList("w_idf"),
                cVocab = root.stringList("c_vocab"),
                cIdf = root.doubleList("c_idf"),
                scales = root.doubleList("scales"),
                bias = root.doubleList("bias"),
                nCols = nCols,
                weights = IntArray(weights.size) { weights[it].toInt() },
            )
        }

        fun load(input: InputStream): SmsLensModel =
            input.use { parse(it.readBytes().toString(Charsets.UTF_8)) }
    }
}
