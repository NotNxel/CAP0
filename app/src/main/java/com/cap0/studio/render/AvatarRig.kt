package com.cap0.studio.render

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
        val g = 0.87f + 0.26f * body.build
        val w = 0.92f + 0.16f * body.shoulders
        val torsoX = g * (0.75f + 0.25f * w)
        val headK = s * (0.97f + 0.03f * g)

        fun t(p: Float3, xMul: Float = 1f) = Mat4.translation(p.x * s * xMul, p.y * s, p.z * s)
        val limb = Mat4.scale(g * s, s, g * s)

        val pelvis = Mat4.mul(t(AvatarSpec.PIVOT_PELVIS), Mat4.scale(g * s, s, g * s))
        val torso = Mat4.mul(t(AvatarSpec.PIVOT_TORSO), Mat4.scale(torsoX * s, s, g * s))
        val head = Mat4.mul(t(AvatarSpec.PIVOT_HEAD), Mat4.scale(headK, headK, headK))
        val armL = Mat4.chain(t(AvatarSpec.PIVOT_ARML, g * w), Mat4.rotZ(rad(AvatarSpec.ARM_ANGLE_DEG)), limb)
        val armR = Mat4.chain(t(AvatarSpec.PIVOT_ARMR, g * w), Mat4.rotZ(-rad(AvatarSpec.ARM_ANGLE_DEG)), limb)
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
            headCenter = Mat4.transformPoint(head, Float3(0f, 0.16f, 0.02f)),
            waist = Mat4.transformPoint(pelvis, Float3(0f, 0.12f, 0f)),
            feet = Float3(0f, 0.09f * s, 0.06f),
            topY = 1.77f * s,
        )
    }
}
