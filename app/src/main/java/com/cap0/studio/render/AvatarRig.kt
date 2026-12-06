package com.cap0.studio.render

import kotlin.math.pow

import com.cap0.studio.data.model.BodyProfile
import kotlin.math.PI

/**
 * Body calibration -> per-part transforms. At the default profile every part lands exactly on
 * its rest pose from tools/gen_avatar.py, so garments baked in rest space fit by construction.
 */
object AvatarRig {
    private fun rad(deg: Float) = (deg * PI / 180.0).toFloat()

    class Pose(
        val parts: Map<String, FloatArray>,
        val scale: Float,
        val leftWrist: Float3,
        val headCenter: Float3,
        val waist: Float3,
        val feet: Float3,
        val topY: Float,
    )

    fun pose(body: BodyProfile): Pose {
        val s = body.heightCm / 178f
        // girth from BMI (74 kg at 178 cm is the rest pose); heavier bodies also gain depth at the belly
        val g = (1f + (body.bmi - 23.36f) * 0.026f).coerceIn(0.80f, 1.45f)
        val belly = 1f + maxOf(0f, g - 1f) * 0.55f
        val mus = body.muscle
        val w = 0.92f + 0.16f * body.shoulders
        val torsoX = g * (0.75f + 0.25f * w) * (0.97f + 0.06f * mus)
        val torsoZ = g * belly * (0.98f + 0.04f * mus)
        val headK = s.pow(0.55f) * (0.985f + 0.015f * g) * (0.93f + 0.14f * body.headSize)
        val armLen = 0.92f + 0.16f * body.armLength
        val armG = g.pow(0.8f) * (0.86f + 0.28f * body.armSize) * (0.95f + 0.10f * mus)
        val legG = g.pow(0.85f) * (0.97f + 0.06f * mus)

        fun t(p: Float3, xMul: Float = 1f) = Mat4.translation(p.x * s * xMul, p.y * s, p.z * s)
        val arm = Mat4.scale(armG * s, s * armLen, armG * s)
        val limb = Mat4.scale(legG * s, s, legG * s)

        val pelvis = Mat4.mul(t(AvatarSpec.PIVOT_PELVIS), Mat4.scale(g * s, s, g * belly * s))
        val torso = Mat4.mul(t(AvatarSpec.PIVOT_TORSO), Mat4.scale(torsoX * s, s, torsoZ * s))
        val head = Mat4.mul(t(AvatarSpec.PIVOT_HEAD), Mat4.scale(headK, headK, headK))
        val armL = Mat4.chain(t(AvatarSpec.PIVOT_ARML, torsoX * w / (0.75f + 0.25f * w)), Mat4.rotZ(rad(AvatarSpec.ARM_ANGLE_DEG)), arm)
        val armR = Mat4.chain(t(AvatarSpec.PIVOT_ARMR, torsoX * w / (0.75f + 0.25f * w)), Mat4.rotZ(-rad(AvatarSpec.ARM_ANGLE_DEG)), arm)
        val legLm = Mat4.chain(t(AvatarSpec.PIVOT_LEGL, g), Mat4.rotZ(rad(AvatarSpec.LEG_ANGLE_DEG)), limb)
        val legRm = Mat4.chain(t(AvatarSpec.PIVOT_LEGR, g), Mat4.rotZ(-rad(AvatarSpec.LEG_ANGLE_DEG)), limb)
        // ankles ride on the scaled legs
        val ankleL = Mat4.transformPoint(Mat4.chain(t(AvatarSpec.PIVOT_LEGL, g), Mat4.rotZ(rad(AvatarSpec.LEG_ANGLE_DEG)), Mat4.scale(1f, s, 1f)), Float3(0f, -AvatarSpec.LEG_LENGTH, 0f))
        val ankleR = Mat4.transformPoint(Mat4.chain(t(AvatarSpec.PIVOT_LEGR, g), Mat4.rotZ(-rad(AvatarSpec.LEG_ANGLE_DEG)), Mat4.scale(1f, s, 1f)), Float3(0f, -AvatarSpec.LEG_LENGTH, 0f))
        val footS = Mat4.scale(s * (0.96f + 0.04f * g), s, s)
        val footL = Mat4.chain(Mat4.translation(ankleL.x, ankleL.y, ankleL.z), Mat4.rotY(rad(AvatarSpec.FOOT_YAW_DEG)), footS)
        val footR = Mat4.chain(Mat4.translation(ankleR.x, ankleR.y, ankleR.z), Mat4.rotY(-rad(AvatarSpec.FOOT_YAW_DEG)), footS)

        val parts = mapOf(
            "pelvis" to pelvis, "torso" to torso, "head" to head,
            "armL" to armL, "armR" to armR, "legL" to legLm, "legR" to legRm,
            "footL" to footL, "footR" to footR, "root" to Mat4.identity(),
        )
        return Pose(
            parts = parts,
            scale = s,
            leftWrist = Mat4.transformPoint(armL, Float3(0f, -0.49f, 0f)),
            headCenter = Mat4.transformPoint(head, Float3(0f, 0.165f, 0.02f)),
            waist = Mat4.transformPoint(pelvis, Float3(0f, 0.12f, 0f)),
            feet = Float3(0f, 0.09f * s, 0.06f),
            topY = Mat4.transformPoint(head, Float3(0f, 0.277f, 0f)).y,
        )
    }
}
