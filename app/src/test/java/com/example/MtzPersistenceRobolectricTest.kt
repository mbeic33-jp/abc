package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.*
import com.example.data.MtzDatabase
import com.example.data.ProjectEntity
import com.example.data.ProjectJsonCodec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MtzPersistenceRobolectricTest {

    private lateinit var db: MtzDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, MtzDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `app name matches MTZ Analyzer`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("MTZ Analyzer", context.getString(R.string.app_name))
    }

    @Test
    fun `project json codec preserves complete analysis snapshot losslessly`() {
        val original = ProjectData(
            id = "p_1",
            name = "تحلیل تست طلا",
            description = "بررسی بیضی و برخورد سایه‌ها",
            calibration = ImageCalibration(
                imagePath = "/tmp/orig.png",
                imageWidthPx = 1600,
                imageHeightPx = 900,
                originPxX = 800.0,
                originPxY = 450.0,
                pixelsPerUnitX = 40.0,
                pixelsPerUnitY = 22.5,
                isOriginAligned = true,
                isScaleCalibratedX = true,
                isScaleCalibratedY = true,
                isLocked = true
            ),
            geometry = GeometryModel(
                circle = CircleModel(enabled = true, radius = 12.0),
                ellipse = EllipseModel(enabled = true, semiMajor = 12.0, semiMinor = 6.5, angleDeg = -25.0)
            ),
            points = listOf(
                PeakTroughPoint(id = "pt1", type = PointType.PEAK, position = Vec2(-4.0, 5.2), orderIndex = 0),
                PeakTroughPoint(id = "pt2", type = PointType.TROUGH, position = Vec2(1.5, -4.1), orderIndex = 1)
            ),
            candles = listOf(
                Candle(
                    id = "c1",
                    color = CandleColor.GREEN,
                    centerX = 2.0,
                    bodyTopY = 3.0,
                    bodyBottomY = 1.0,
                    bodyWidth = 0.6,
                    upperWick = CandleWick(id = "w1", candleId = "c1", side = WickSide.UPPER, start = Vec2(2.0, 3.0), end = Vec2(2.0, 5.8))
                )
            ),
            ellipseCollisions = listOf(
                CollisionRecord(
                    id = "col1",
                    target = CollisionTarget.ELLIPSE,
                    source = CollisionSource.UPPER_WICK,
                    kind = CollisionKind.EXIT,
                    point = Vec2(2.0, 5.4),
                    direction = Vec2(0.0, 1.0),
                    orderIndex = 1,
                    isConfirmed = true
                )
            ),
            prediction = PredictionResult(
                hasEnoughData = true,
                message = "برآورد تستی",
                confidence = 0.71f,
                estimatedEllipseExit = Vec2(8.0, 2.0),
                estimatedCircleExit = Vec2(11.5, 3.5)
            ),
            manualContacts = listOf(
                ManualContactPoint(
                    id = "mc1",
                    position = Vec2(4.5, 3.8),
                    target = CollisionTarget.ELLIPSE,
                    kind = CollisionKind.ENTRY,
                    orderIndex = 0,
                    note = "ورود دستی"
                )
            ),
            finalReport = FinalCalculationReport(
                hasResult = true,
                summary = "خروج نهایی",
                formulaExplanation = "y = ax^2 + bx + c",
                parabolaA = -0.1,
                parabolaB = 0.2,
                parabolaC = 2.0,
                fitRSquared = 0.94,
                ellipseEntryPoint = Vec2(-3.0, 2.0),
                ellipseExitPoint = Vec2(7.0, 3.5),
                ellipseExitAngleDeg = 18.5,
                circleExitPoint = Vec2(11.2, 4.3),
                circleExitAngleDeg = 21.0,
                strongScenario = FinalScenario(
                    label = "سناریوی قوی",
                    probability = 0.72f,
                    angleDeg = 18.5,
                    targetPoint = Vec2(11.2, 4.3),
                    path = listOf(Vec2(7.0, 3.5), Vec2(11.2, 4.3)),
                    isStrong = true
                ),
                weakScenario = FinalScenario(
                    label = "سناریوی ضعیف",
                    probability = 0.28f,
                    angleDeg = -4.0,
                    targetPoint = Vec2(10.8, 2.1),
                    path = listOf(Vec2(7.0, 3.5), Vec2(10.8, 2.1)),
                    isStrong = false
                )
            ),
            layerVisibility = LayerVisibility(axesOpacity = 0.42f),
            analysisHistory = listOf("[10:00] شروع تحلیل")
        )

        val encoded = ProjectJsonCodec.encode(original)
        val decoded = ProjectJsonCodec.decode(encoded)

        assertEquals(original.id, decoded.id)
        assertEquals(original.name, decoded.name)
        assertEquals(original.calibration.isLocked, decoded.calibration.isLocked)
        assertEquals(original.calibration.pixelsPerUnitX, decoded.calibration.pixelsPerUnitX, 1e-9)
        assertEquals(original.geometry.ellipse.angleDeg, decoded.geometry.ellipse.angleDeg, 1e-9)
        assertEquals(2, decoded.points.size)
        assertEquals(1, decoded.candles.size)
        assertEquals(WickSide.UPPER, decoded.candles[0].upperWick?.side)
        assertEquals(1, decoded.ellipseCollisions.size)
        assertEquals(0.71f, decoded.prediction.confidence, 1e-4f)
        assertEquals(8.0, decoded.prediction.estimatedEllipseExit!!.x, 1e-9)
        assertEquals(0.42f, decoded.layerVisibility.axesOpacity, 1e-4f)
        assertEquals(1, decoded.manualContacts.size)
        assertEquals(4.5, decoded.manualContacts[0].position.x, 1e-9)
        assertEquals(CollisionTarget.ELLIPSE, decoded.manualContacts[0].target)
        assertTrue(decoded.finalReport.hasResult)
        assertEquals(0.94, decoded.finalReport.fitRSquared, 1e-9)
        assertEquals(0.72f, decoded.finalReport.strongScenario!!.probability, 1e-4f)
        assertEquals(0.28f, decoded.finalReport.weakScenario!!.probability, 1e-4f)
        assertEquals(2, decoded.finalReport.strongScenario!!.path.size)
    }

    @Test
    fun `room database persists and restores project entities`() = runTest {
        val dao = db.projectDao()
        val p = ProjectData(id = "room_test_1", name = "پروژه پایگاه‌داده")
        dao.upsert(
            ProjectEntity(
                id = p.id,
                name = p.name,
                description = "",
                thumbnailPath = null,
                updatedAtMs = p.updatedAtMs,
                isLocked = false,
                pointCount = 0,
                collisionCount = 0,
                hasPrediction = false,
                snapshotJson = ProjectJsonCodec.encode(p)
            )
        )
        assertEquals(1, dao.count())
        val fetched = dao.observeAll().first()
        assertEquals("پروژه پایگاه‌داده", fetched.first().name)

        dao.deleteById(p.id)
        assertEquals(0, dao.count())
    }
}
