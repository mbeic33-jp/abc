package com.example.core.math

import com.example.core.model.GeometryModel
import com.example.core.model.ImageCalibration
import com.example.core.model.PeakTroughPoint
import com.example.core.model.ValidationIssue
import com.example.core.model.ValidationSeverity

/**
 * Validates calibration completeness, geometry constraints, and point sequence integrity,
 * returning structured Persian diagnostics for the user.
 */
object ValidationEngine {

    fun validateCalibration(calibration: ImageCalibration): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        if (!calibration.hasImage) {
            issues.add(
                ValidationIssue(
                    code = "no_image",
                    message = "هنوز تصویری برای کالیبراسیون و تحلیل وارد نشده است.",
                    severity = ValidationSeverity.INFO
                )
            )
            return issues
        }
        if (calibration.pixelsPerUnitX <= 0.0 || calibration.pixelsPerUnitY <= 0.0) {
            issues.add(
                ValidationIssue(
                    code = "invalid_scale",
                    message = "مقیاس محورهای X و Y باید بزرگ‌تر از صفر باشد.",
                    severity = ValidationSeverity.ERROR
                )
            )
        }
        if (!calibration.isOriginAligned) {
            issues.add(
                ValidationIssue(
                    code = "origin_unaligned",
                    message = "مرکز بیضی/نمودار هنوز روی مبدأ (0,0) تراز نشده است.",
                    severity = ValidationSeverity.WARNING
                )
            )
        }
        if (!calibration.isScaleCalibratedX || !calibration.isScaleCalibratedY) {
            issues.add(
                ValidationIssue(
                    code = "scale_incomplete",
                    message = "تراز مرکز کافی نیست؛ مقیاس هر دو محور X و Y را جداگانه کالیبره کنید.",
                    severity = ValidationSeverity.WARNING
                )
            )
        }
        if (!calibration.isLocked) {
            issues.add(
                ValidationIssue(
                    code = "not_locked",
                    message = "برای فعال‌سازی تحلیل خودکار، کالیبراسیون را قفل کنید.",
                    severity = ValidationSeverity.INFO
                )
            )
        }
        return issues
    }

    fun validateGeometry(geometry: GeometryModel): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        if (geometry.circle.enabled && geometry.circle.radius <= 0.0) {
            issues.add(
                ValidationIssue(
                    code = "invalid_circle_radius",
                    message = "شعاع دایره باید عددی مثبت باشد.",
                    severity = ValidationSeverity.ERROR
                )
            )
        }
        if (geometry.ellipse.enabled) {
            if (geometry.ellipse.semiMajor <= 0.0 || geometry.ellipse.semiMinor <= 0.0) {
                issues.add(
                    ValidationIssue(
                        code = "invalid_ellipse_axes",
                        message = "نیم‌محورهای بزرگ و کوچک بیضی باید مثبت باشند.",
                        severity = ValidationSeverity.ERROR
                    )
                )
            }
            if (geometry.ellipse.semiMinor > geometry.ellipse.semiMajor + 1e-6) {
                issues.add(
                    ValidationIssue(
                        code = "ellipse_minor_gt_major",
                        message = "نیم‌محور کوچک بیضی نمی‌تواند از نیم‌محور بزرگ بیشتر باشد.",
                        severity = ValidationSeverity.ERROR
                    )
                )
            }
            if (geometry.circle.enabled && kotlin.math.abs(geometry.ellipse.semiMajor - geometry.circle.radius) > 0.05) {
                issues.add(
                    ValidationIssue(
                        code = "ellipse_not_matched_circle",
                        message = "نیم‌محور بزرگ بیضی با شعاع دایره برابر نیست؛ گزینه قفل به شعاع دایره را بررسی کنید.",
                        severity = ValidationSeverity.WARNING
                    )
                )
            }
            if (geometry.circle.enabled && geometry.ellipse.semiMajor > geometry.circle.radius + 0.05) {
                issues.add(
                    ValidationIssue(
                        code = "ellipse_outside_circle",
                        message = "بیضی از محدوده دایره خارج شده است.",
                        severity = ValidationSeverity.ERROR
                    )
                )
            }
        }
        if (geometry.sineWave.enabled) {
            if (geometry.sineWave.wavelength <= 0.1) {
                issues.add(
                    ValidationIssue(
                        code = "invalid_wavelength",
                        message = "طول موج باید بزرگ‌تر از ۰.۱ باشد.",
                        severity = ValidationSeverity.ERROR
                    )
                )
            }
            if (geometry.sineWave.endX <= geometry.sineWave.startX) {
                issues.add(
                    ValidationIssue(
                        code = "invalid_wave_range",
                        message = "انتهای بازه زمانی (X پایان) باید بزرگ‌تر از شروع باشد.",
                        severity = ValidationSeverity.ERROR
                    )
                )
            }
        }
        return issues
    }

    fun validatePoints(points: List<PeakTroughPoint>): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        if (points.size >= 2) {
            val sorted = points.sortedBy { it.position.x }
            var duplicateXCount = 0
            for (i in 0 until sorted.lastIndex) {
                if (kotlin.math.abs(sorted[i + 1].position.x - sorted[i].position.x) < 1e-3) {
                    duplicateXCount++
                }
            }
            if (duplicateXCount > 0) {
                issues.add(
                    ValidationIssue(
                        code = "duplicate_x",
                        message = "$duplicateXCount جفت نقطه دارای مختصات X بسیار نزدیک یا برابر هستند.",
                        severity = ValidationSeverity.WARNING
                    )
                )
            }
            val uncertainCount = points.count { it.isUncertain }
            if (uncertainCount > 0) {
                issues.add(
                    ValidationIssue(
                        code = "uncertain_points",
                        message = "$uncertainCount نقطه نامطمئن نیازمند بررسی دستی هستند.",
                        severity = ValidationSeverity.WARNING
                    )
                )
            }
        }
        return issues
    }
}
