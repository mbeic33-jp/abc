package com.example.data

import com.example.core.model.*
import org.json.JSONArray
import org.json.JSONObject

/**
 * Explicit lossless JSON codec for [ProjectData] backed by Android's built-in org.json.
 * Zero reflection, ProGuard-safe, and tolerant of missing keys for forward compatibility.
 */
object ProjectJsonCodec {

    fun encode(project: ProjectData): String {
        val root = JSONObject()
        root.put("id", project.id)
        root.put("name", project.name)
        root.put("description", project.description)
        root.put("createdAtMs", project.createdAtMs)
        root.put("updatedAtMs", project.updatedAtMs)
        root.put("calibration", encodeCalibration(project.calibration))
        root.put("geometry", encodeGeometry(project.geometry))
        root.put("points", encodePoints(project.points))
        root.put("manualContacts", encodeManualContacts(project.manualContacts))
        root.put("approvedCurve", encodeCurvePath(project.approvedCurve))
        root.put("candles", encodeCandles(project.candles))
        root.put("ellipseCollisions", encodeCollisions(project.ellipseCollisions))
        root.put("circleCollisions", encodeCollisions(project.circleCollisions))
        root.put("prediction", encodePrediction(project.prediction))
        root.put("finalReport", encodeFinalReport(project.finalReport))
        root.put("pendingReview", encodePendingReview(project.pendingReview))
        root.put("analysisHistory", JSONArray(project.analysisHistory))
        root.put("layerVisibility", encodeLayers(project.layerVisibility))
        return root.toString()
    }

    fun decode(json: String): ProjectData {
        val root = JSONObject(json)
        return ProjectData(
            id = root.optString("id"),
            name = root.optString("name", "پروژه بدون نام"),
            description = root.optString("description", ""),
            createdAtMs = root.optLong("createdAtMs", System.currentTimeMillis()),
            updatedAtMs = root.optLong("updatedAtMs", System.currentTimeMillis()),
            calibration = root.optJSONObject("calibration")?.let(::decodeCalibration) ?: ImageCalibration(),
            geometry = root.optJSONObject("geometry")?.let(::decodeGeometry) ?: GeometryModel(),
            points = root.optJSONArray("points")?.let(::decodePoints) ?: emptyList(),
            manualContacts = root.optJSONArray("manualContacts")?.let(::decodeManualContacts) ?: emptyList(),
            approvedCurve = root.optJSONObject("approvedCurve")?.let(::decodeCurvePath) ?: CurvePath(),
            candles = root.optJSONArray("candles")?.let(::decodeCandles) ?: emptyList(),
            ellipseCollisions = root.optJSONArray("ellipseCollisions")?.let(::decodeCollisions) ?: emptyList(),
            circleCollisions = root.optJSONArray("circleCollisions")?.let(::decodeCollisions) ?: emptyList(),
            prediction = root.optJSONObject("prediction")?.let(::decodePrediction) ?: PredictionResult(),
            finalReport = root.optJSONObject("finalReport")?.let(::decodeFinalReport) ?: FinalCalculationReport(),
            pendingReview = root.optJSONObject("pendingReview")?.let(::decodePendingReview) ?: AutoAnalysisReview(),
            analysisHistory = root.optJSONArray("analysisHistory")?.let { arr ->
                (0 until arr.length()).map { arr.optString(it) }
            } ?: emptyList(),
            layerVisibility = root.optJSONObject("layerVisibility")?.let(::decodeLayers) ?: LayerVisibility()
        )
    }

    private fun encodeVec2(v: Vec2) = JSONObject().put("x", v.x).put("y", v.y)
    private fun decodeVec2(o: JSONObject) = Vec2(o.optDouble("x", 0.0), o.optDouble("y", 0.0))

    private fun encodeVecList(list: List<Vec2>): JSONArray {
        val arr = JSONArray()
        list.forEach { arr.put(encodeVec2(it)) }
        return arr
    }

    private fun decodeVecList(arr: JSONArray): List<Vec2> =
        (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let(::decodeVec2) }

    private fun encodeCalibration(c: ImageCalibration) = JSONObject()
        .put("imagePath", c.imagePath ?: JSONObject.NULL)
        .put("imageWidthPx", c.imageWidthPx)
        .put("imageHeightPx", c.imageHeightPx)
        .put("originPxX", c.originPxX)
        .put("originPxY", c.originPxY)
        .put("pixelsPerUnitX", c.pixelsPerUnitX)
        .put("pixelsPerUnitY", c.pixelsPerUnitY)
        .put("isScaleCalibratedX", c.isScaleCalibratedX)
        .put("isScaleCalibratedY", c.isScaleCalibratedY)
        .put("isOriginAligned", c.isOriginAligned)
        .put("isLocked", c.isLocked)
        .put("snapToOriginEnabled", c.snapToOriginEnabled)
        .put("imageOpacity", c.imageOpacity.toDouble())

    private fun decodeCalibration(o: JSONObject) = ImageCalibration(
        imagePath = if (o.isNull("imagePath")) null else o.optString("imagePath").takeIf { it.isNotBlank() },
        imageWidthPx = o.optInt("imageWidthPx", 0),
        imageHeightPx = o.optInt("imageHeightPx", 0),
        originPxX = o.optDouble("originPxX", 0.0),
        originPxY = o.optDouble("originPxY", 0.0),
        pixelsPerUnitX = o.optDouble("pixelsPerUnitX", 25.0).coerceAtLeast(1e-4),
        pixelsPerUnitY = o.optDouble("pixelsPerUnitY", 25.0).coerceAtLeast(1e-4),
        isScaleCalibratedX = o.optBoolean("isScaleCalibratedX", false),
        isScaleCalibratedY = o.optBoolean("isScaleCalibratedY", false),
        isOriginAligned = o.optBoolean("isOriginAligned", false),
        isLocked = o.optBoolean("isLocked", false),
        snapToOriginEnabled = o.optBoolean("snapToOriginEnabled", true),
        imageOpacity = o.optDouble("imageOpacity", 0.85).toFloat().coerceIn(0.1f, 1.0f)
    )

    private fun encodeGeometry(g: GeometryModel) = JSONObject()
        .put(
            "circle", JSONObject()
                .put("enabled", g.circle.enabled)
                .put("radius", g.circle.radius)
        )
        .put(
            "ellipse", JSONObject()
                .put("enabled", g.ellipse.enabled)
                .put("semiMajor", g.ellipse.semiMajor)
                .put("semiMinor", g.ellipse.semiMinor)
                .put("angleDeg", g.ellipse.angleDeg)
                .put("linkMajorToCircle", g.ellipse.linkMajorToCircle)
        )
        .put(
            "parabola", JSONObject()
                .put("enabled", g.parabola.enabled)
                .put("curvature", g.parabola.curvature)
                .put("vertexX", g.parabola.vertexX)
                .put("vertexY", g.parabola.vertexY)
                .put("minX", g.parabola.minX)
                .put("maxX", g.parabola.maxX)
        )
        .put(
            "sineWave", JSONObject()
                .put("enabled", g.sineWave.enabled)
                .put("amplitude", g.sineWave.amplitude)
                .put("wavelength", g.sineWave.wavelength)
                .put("phaseDeg", g.sineWave.phaseDeg)
                .put("yOffset", g.sineWave.yOffset)
                .put("startX", g.sineWave.startX)
                .put("endX", g.sineWave.endX)
                .put("initialDirection", g.sineWave.initialDirection.name)
                .put("reflectOnEllipse", g.sineWave.reflectOnEllipse)
                .put("reflectOnCircle", g.sineWave.reflectOnCircle)
        )

    private fun decodeGeometry(o: JSONObject): GeometryModel {
        val c = o.optJSONObject("circle")
        val e = o.optJSONObject("ellipse")
        val p = o.optJSONObject("parabola")
        val s = o.optJSONObject("sineWave")
        return GeometryModel(
            circle = CircleModel(
                enabled = c?.optBoolean("enabled", false) ?: false,
                radius = c?.optDouble("radius", 10.0) ?: 10.0
            ),
            ellipse = EllipseModel(
                enabled = e?.optBoolean("enabled", false) ?: false,
                semiMajor = e?.optDouble("semiMajor", 10.0) ?: 10.0,
                semiMinor = e?.optDouble("semiMinor", 6.0) ?: 6.0,
                angleDeg = e?.optDouble("angleDeg", 0.0) ?: 0.0,
                linkMajorToCircle = e?.optBoolean("linkMajorToCircle", true) ?: true
            ),
            parabola = ParabolaModel(
                enabled = p?.optBoolean("enabled", false) ?: false,
                curvature = p?.optDouble("curvature", 0.08) ?: 0.08,
                vertexX = p?.optDouble("vertexX", 0.0) ?: 0.0,
                vertexY = p?.optDouble("vertexY", 0.0) ?: 0.0,
                minX = p?.optDouble("minX", -20.0) ?: -20.0,
                maxX = p?.optDouble("maxX", 20.0) ?: 20.0
            ),
            sineWave = SineWaveModel(
                enabled = s?.optBoolean("enabled", false) ?: false,
                amplitude = s?.optDouble("amplitude", 4.0) ?: 4.0,
                wavelength = s?.optDouble("wavelength", 8.0) ?: 8.0,
                phaseDeg = s?.optDouble("phaseDeg", 0.0) ?: 0.0,
                yOffset = s?.optDouble("yOffset", 0.0) ?: 0.0,
                startX = s?.optDouble("startX", -16.0) ?: -16.0,
                endX = s?.optDouble("endX", 16.0) ?: 16.0,
                initialDirection = s?.optString("initialDirection")
                    ?.let { runCatching { WaveInitialDirection.valueOf(it) }.getOrNull() }
                    ?: WaveInitialDirection.RISING,
                reflectOnEllipse = s?.optBoolean("reflectOnEllipse", true) ?: true,
                reflectOnCircle = s?.optBoolean("reflectOnCircle", false) ?: false
            )
        )
    }

    private fun encodePoints(list: List<PeakTroughPoint>): JSONArray {
        val arr = JSONArray()
        list.forEach { pt ->
            arr.put(
                JSONObject()
                    .put("id", pt.id)
                    .put("type", pt.type.name)
                    .put("position", encodeVec2(pt.position))
                    .put("orderIndex", pt.orderIndex)
                    .put("confidence", pt.confidence.toDouble())
                    .put("isUncertain", pt.isUncertain)
                    .put("isApproved", pt.isApproved)
                    .put("source", pt.source)
                    .put("note", pt.note)
            )
        }
        return arr
    }

    private fun decodePoints(arr: JSONArray): List<PeakTroughPoint> =
        (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            val pos = o.optJSONObject("position")?.let(::decodeVec2) ?: return@mapNotNull null
            PeakTroughPoint(
                id = o.optString("id"),
                type = runCatching { PointType.valueOf(o.optString("type")) }.getOrDefault(PointType.PEAK),
                position = pos,
                orderIndex = o.optInt("orderIndex", idx),
                confidence = o.optDouble("confidence", 1.0).toFloat(),
                isUncertain = o.optBoolean("isUncertain", false),
                isApproved = o.optBoolean("isApproved", true),
                source = o.optString("source", "manual"),
                note = o.optString("note", "")
            )
        }

    private fun encodeCurvePath(curve: CurvePath) = JSONObject()
        .put("points", encodeVecList(curve.points))
        .put("source", curve.source)
        .put("confidence", curve.confidence.toDouble())

    private fun decodeCurvePath(o: JSONObject) = CurvePath(
        points = o.optJSONArray("points")?.let(::decodeVecList) ?: emptyList(),
        source = o.optString("source", "spline"),
        confidence = o.optDouble("confidence", 1.0).toFloat()
    )

    private fun encodeWick(w: CandleWick) = JSONObject()
        .put("id", w.id)
        .put("candleId", w.candleId)
        .put("side", w.side.name)
        .put("start", encodeVec2(w.start))
        .put("end", encodeVec2(w.end))
        .put("confidence", w.confidence.toDouble())
        .put("isUncertain", w.isUncertain)
        .put("isApproved", w.isApproved)

    private fun decodeWick(o: JSONObject): CandleWick? {
        val s = o.optJSONObject("start")?.let(::decodeVec2) ?: return null
        val e = o.optJSONObject("end")?.let(::decodeVec2) ?: return null
        return CandleWick(
            id = o.optString("id"),
            candleId = o.optString("candleId"),
            side = runCatching { WickSide.valueOf(o.optString("side")) }.getOrDefault(WickSide.UPPER),
            start = s,
            end = e,
            confidence = o.optDouble("confidence", 0.8).toFloat(),
            isUncertain = o.optBoolean("isUncertain", false),
            isApproved = o.optBoolean("isApproved", true)
        )
    }

    private fun encodeCandles(list: List<Candle>): JSONArray {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("color", c.color.name)
                    .put("centerX", c.centerX)
                    .put("bodyTopY", c.bodyTopY)
                    .put("bodyBottomY", c.bodyBottomY)
                    .put("bodyWidth", c.bodyWidth)
                    .put("confidence", c.confidence.toDouble())
                    .put("upperWick", c.upperWick?.let(::encodeWick) ?: JSONObject.NULL)
                    .put("lowerWick", c.lowerWick?.let(::encodeWick) ?: JSONObject.NULL)
            )
        }
        return arr
    }

    private fun decodeCandles(arr: JSONArray): List<Candle> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Candle(
                id = o.optString("id"),
                color = runCatching { CandleColor.valueOf(o.optString("color")) }.getOrDefault(CandleColor.NEUTRAL),
                centerX = o.optDouble("centerX", 0.0),
                bodyTopY = o.optDouble("bodyTopY", 0.0),
                bodyBottomY = o.optDouble("bodyBottomY", 0.0),
                bodyWidth = o.optDouble("bodyWidth", 0.3),
                upperWick = if (o.isNull("upperWick")) null else o.optJSONObject("upperWick")?.let(::decodeWick),
                lowerWick = if (o.isNull("lowerWick")) null else o.optJSONObject("lowerWick")?.let(::decodeWick),
                confidence = o.optDouble("confidence", 0.8).toFloat()
            )
        }

    private fun encodeCollisions(list: List<CollisionRecord>): JSONArray {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("target", r.target.name)
                    .put("source", r.source.name)
                    .put("kind", r.kind.name)
                    .put("point", encodeVec2(r.point))
                    .put("direction", encodeVec2(r.direction))
                    .put("orderIndex", r.orderIndex)
                    .put("isConfirmed", r.isConfirmed)
                    .put("isUncertain", r.isUncertain)
                    .put("referenceId", r.referenceId)
                    .put("note", r.note)
            )
        }
        return arr
    }

    private fun decodeCollisions(arr: JSONArray): List<CollisionRecord> =
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val pt = o.optJSONObject("point")?.let(::decodeVec2) ?: return@mapNotNull null
            val dir = o.optJSONObject("direction")?.let(::decodeVec2) ?: Vec2(1.0, 0.0)
            CollisionRecord(
                id = o.optString("id"),
                target = runCatching { CollisionTarget.valueOf(o.optString("target")) }.getOrDefault(CollisionTarget.ELLIPSE),
                source = runCatching { CollisionSource.valueOf(o.optString("source")) }.getOrDefault(CollisionSource.CURVE),
                kind = runCatching { CollisionKind.valueOf(o.optString("kind")) }.getOrDefault(CollisionKind.ENTRY),
                point = pt,
                direction = dir,
                orderIndex = o.optInt("orderIndex", i + 1),
                isConfirmed = o.optBoolean("isConfirmed", true),
                isUncertain = o.optBoolean("isUncertain", false),
                referenceId = o.optString("referenceId", ""),
                note = o.optString("note", "")
            )
        }

    private fun encodePrediction(p: PredictionResult) = JSONObject()
        .put("hasEnoughData", p.hasEnoughData)
        .put("message", p.message)
        .put("predictedCurve", encodeVecList(p.predictedCurve))
        .put("upperBand", encodeVecList(p.upperBand))
        .put("lowerBand", encodeVecList(p.lowerBand))
        .put("estimatedEllipseExit", p.estimatedEllipseExit?.let(::encodeVec2) ?: JSONObject.NULL)
        .put("estimatedCircleExit", p.estimatedCircleExit?.let(::encodeVec2) ?: JSONObject.NULL)
        .put("confidence", p.confidence.toDouble())
        .put("trendDirection", p.trendDirection)
        .put("averageAmplitude", p.averageAmplitude)
        .put("averageHalfWavelength", p.averageHalfWavelength)
        .put("generatedAtMs", p.generatedAtMs)

    private fun decodePrediction(o: JSONObject) = PredictionResult(
        hasEnoughData = o.optBoolean("hasEnoughData", false),
        message = o.optString("message", ""),
        predictedCurve = o.optJSONArray("predictedCurve")?.let(::decodeVecList) ?: emptyList(),
        upperBand = o.optJSONArray("upperBand")?.let(::decodeVecList) ?: emptyList(),
        lowerBand = o.optJSONArray("lowerBand")?.let(::decodeVecList) ?: emptyList(),
        estimatedEllipseExit = if (o.isNull("estimatedEllipseExit")) null else o.optJSONObject("estimatedEllipseExit")?.let(::decodeVec2),
        estimatedCircleExit = if (o.isNull("estimatedCircleExit")) null else o.optJSONObject("estimatedCircleExit")?.let(::decodeVec2),
        confidence = o.optDouble("confidence", 0.0).toFloat(),
        trendDirection = o.optString("trendDirection", "نامشخص"),
        averageAmplitude = o.optDouble("averageAmplitude", 0.0),
        averageHalfWavelength = o.optDouble("averageHalfWavelength", 0.0),
        generatedAtMs = o.optLong("generatedAtMs", 0L)
    )

    private fun encodePendingReview(r: AutoAnalysisReview) = JSONObject()
        .put("hasPendingReview", r.hasPendingReview)
        .put("candidatePoints", encodePoints(r.candidatePoints))
        .put("candidateCurve", encodeVecList(r.candidateCurve))
        .put("candidateCandles", encodeCandles(r.candidateCandles))
        .put("summaryMessage", r.summaryMessage)
        .put("uncertainCount", r.uncertainCount)

    private fun decodePendingReview(o: JSONObject) = AutoAnalysisReview(
        hasPendingReview = o.optBoolean("hasPendingReview", false),
        candidatePoints = o.optJSONArray("candidatePoints")?.let(::decodePoints) ?: emptyList(),
        candidateCurve = o.optJSONArray("candidateCurve")?.let(::decodeVecList) ?: emptyList(),
        candidateCandles = o.optJSONArray("candidateCandles")?.let(::decodeCandles) ?: emptyList(),
        summaryMessage = o.optString("summaryMessage", ""),
        uncertainCount = o.optInt("uncertainCount", 0)
    )

    private fun encodeManualContacts(list: List<ManualContactPoint>): JSONArray {
        val arr = JSONArray()
        list.forEach { mc ->
            arr.put(
                JSONObject()
                    .put("id", mc.id)
                    .put("position", encodeVec2(mc.position))
                    .put("target", mc.target.name)
                    .put("kind", mc.kind.name)
                    .put("orderIndex", mc.orderIndex)
                    .put("note", mc.note)
            )
        }
        return arr
    }

    private fun decodeManualContacts(arr: JSONArray): List<ManualContactPoint> =
        (0 until arr.length()).mapNotNull { idx ->
            val o = arr.optJSONObject(idx) ?: return@mapNotNull null
            val pos = o.optJSONObject("position")?.let(::decodeVec2) ?: return@mapNotNull null
            ManualContactPoint(
                id = o.optString("id"),
                position = pos,
                target = runCatching { CollisionTarget.valueOf(o.optString("target")) }.getOrDefault(CollisionTarget.ELLIPSE),
                kind = runCatching { CollisionKind.valueOf(o.optString("kind")) }.getOrDefault(CollisionKind.ENTRY),
                orderIndex = o.optInt("orderIndex", idx),
                note = o.optString("note", "")
            )
        }

    private fun encodeScenario(s: FinalScenario) = JSONObject()
        .put("label", s.label)
        .put("probability", s.probability.toDouble())
        .put("angleDeg", s.angleDeg)
        .put("targetPoint", encodeVec2(s.targetPoint))
        .put("path", encodeVecList(s.path))
        .put("isStrong", s.isStrong)

    private fun decodeScenario(o: JSONObject): FinalScenario? {
        val tp = o.optJSONObject("targetPoint")?.let(::decodeVec2) ?: return null
        return FinalScenario(
            label = o.optString("label", ""),
            probability = o.optDouble("probability", 0.5).toFloat(),
            angleDeg = o.optDouble("angleDeg", 0.0),
            targetPoint = tp,
            path = o.optJSONArray("path")?.let(::decodeVecList) ?: emptyList(),
            isStrong = o.optBoolean("isStrong", true)
        )
    }

    private fun encodeFinalReport(r: FinalCalculationReport) = JSONObject()
        .put("hasResult", r.hasResult)
        .put("summary", r.summary)
        .put("formulaExplanation", r.formulaExplanation)
        .put("parabolaA", r.parabolaA)
        .put("parabolaB", r.parabolaB)
        .put("parabolaC", r.parabolaC)
        .put("fitRSquared", r.fitRSquared)
        .put("ellipseEntryPoint", r.ellipseEntryPoint?.let(::encodeVec2) ?: JSONObject.NULL)
        .put("ellipseExitPoint", r.ellipseExitPoint?.let(::encodeVec2) ?: JSONObject.NULL)
        .put("ellipseExitAngleDeg", r.ellipseExitAngleDeg)
        .put("circleExitPoint", r.circleExitPoint?.let(::encodeVec2) ?: JSONObject.NULL)
        .put("circleExitAngleDeg", r.circleExitAngleDeg ?: JSONObject.NULL)
        .put("strongScenario", r.strongScenario?.let(::encodeScenario) ?: JSONObject.NULL)
        .put("weakScenario", r.weakScenario?.let(::encodeScenario) ?: JSONObject.NULL)
        .put("generatedAtMs", r.generatedAtMs)

    private fun decodeFinalReport(o: JSONObject) = FinalCalculationReport(
        hasResult = o.optBoolean("hasResult", false),
        summary = o.optString("summary", ""),
        formulaExplanation = o.optString("formulaExplanation", ""),
        parabolaA = o.optDouble("parabolaA", 0.0),
        parabolaB = o.optDouble("parabolaB", 0.0),
        parabolaC = o.optDouble("parabolaC", 0.0),
        fitRSquared = o.optDouble("fitRSquared", 0.0),
        ellipseEntryPoint = if (o.isNull("ellipseEntryPoint")) null else o.optJSONObject("ellipseEntryPoint")?.let(::decodeVec2),
        ellipseExitPoint = if (o.isNull("ellipseExitPoint")) null else o.optJSONObject("ellipseExitPoint")?.let(::decodeVec2),
        ellipseExitAngleDeg = o.optDouble("ellipseExitAngleDeg", 0.0),
        circleExitPoint = if (o.isNull("circleExitPoint")) null else o.optJSONObject("circleExitPoint")?.let(::decodeVec2),
        circleExitAngleDeg = if (o.isNull("circleExitAngleDeg")) null else o.optDouble("circleExitAngleDeg", 0.0),
        strongScenario = if (o.isNull("strongScenario")) null else o.optJSONObject("strongScenario")?.let(::decodeScenario),
        weakScenario = if (o.isNull("weakScenario")) null else o.optJSONObject("weakScenario")?.let(::decodeScenario),
        generatedAtMs = o.optLong("generatedAtMs", 0L)
    )

    private fun encodeLayers(l: LayerVisibility) = JSONObject()
        .put("showImage", l.showImage)
        .put("showGridAndAxes", l.showGridAndAxes)
        .put("axesOpacity", l.axesOpacity.toDouble())
        .put("showCurves", l.showCurves)
        .put("showGeometry", l.showGeometry)
        .put("showMarkers", l.showMarkers)
        .put("showCandlesAndWicks", l.showCandlesAndWicks)
        .put("showPrediction", l.showPrediction)
        .put("showCoordinateLabels", l.showCoordinateLabels)

    private fun decodeLayers(o: JSONObject) = LayerVisibility(
        showImage = o.optBoolean("showImage", true),
        showGridAndAxes = o.optBoolean("showGridAndAxes", true),
        axesOpacity = o.optDouble("axesOpacity", 1.0).toFloat().coerceIn(0.05f, 1.0f),
        showCurves = o.optBoolean("showCurves", true),
        showGeometry = o.optBoolean("showGeometry", true),
        showMarkers = o.optBoolean("showMarkers", true),
        showCandlesAndWicks = o.optBoolean("showCandlesAndWicks", true),
        showPrediction = o.optBoolean("showPrediction", true),
        showCoordinateLabels = o.optBoolean("showCoordinateLabels", true)
    )
}
