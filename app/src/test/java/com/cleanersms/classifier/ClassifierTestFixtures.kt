package com.cleanersms.classifier

import java.io.File
import java.util.zip.GZIPInputStream

internal object ClassifierTestFixtures {
    private val assetDir: File by lazy {
        listOf(
            File("src/main/assets/classifier"),
            File("app/src/main/assets/classifier"),
            File("../app/src/main/assets/classifier"),
        ).firstOrNull { it.isDirectory }
            ?: error("Classifier assets not found from ${File(".").absolutePath}")
    }

    val smsLensClassifier: SmsLensClassifier by lazy {
        val smsLensJson = File(assetDir, "smslens_model.json").readText(Charsets.UTF_8)
        SmsLensClassifier(SmsLensModel.parse(smsLensJson))
    }

    val engine: HybridEngine by lazy {
        val hashedJson = GZIPInputStream(File(assetDir, "hashed_int8.json.gz").inputStream())
            .use { it.readBytes().toString(Charsets.UTF_8) }
        HybridEngine(
            smsLensClassifier,
            HashedSpamModel.parse(hashedJson),
        )
    }

    val goldenRows: List<Map<String, Any?>> by lazy {
        val stream = ClassifierTestFixtures::class.java.classLoader
            ?.getResourceAsStream("golden_hybrid.jsonl.gz")
            ?: error("golden_hybrid.jsonl.gz missing from test resources")
        GZIPInputStream(stream).bufferedReader(Charsets.UTF_8).useLines { lines ->
            lines.filter { it.isNotBlank() }.map { line ->
                MiniJson.obj(MiniJson.parse(line))
            }.toList()
        }
    }

    fun rowById(id: String): Map<String, Any?> =
        goldenRows.firstOrNull { it["id"] == id } ?: error("No golden row $id")
}
