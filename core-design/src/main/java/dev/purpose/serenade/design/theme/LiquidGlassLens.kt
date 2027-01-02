package dev.purpose.serenade.design.theme

/**
 * AGSL rounded-rectangle refraction & chromatic dispersion shader sources
 * (modeled after `AndroidLiquidGlass/backdrop/.../effects/Lens.kt`) for API 33+.
 * Supports animated `specularOffset` and `pressProgress` for living glass feedback.
 */
object LiquidGlassLens {
    const val SHADER_KEY_REFRACTION = "serenade_lens_refraction_v2"
    const val SHADER_KEY_DISPERSION = "serenade_lens_dispersion_v2"

    const val ROUNDED_RECT_REFRACTION_SHADER = """
        uniform shader content;
        uniform float2 size;
        uniform float4 cornerRadii;
        uniform float refractionHeight;
        uniform float refractionAmount;
        uniform float2 specularOffset;
        uniform float pressProgress;

        float sdRoundedBox(float2 p, float2 b, float4 r) {
            r.xy = (p.x > 0.0) ? r.xy : r.zw;
            r.x  = (p.y > 0.0) ? r.x  : r.y;
            float2 q = abs(p) - b + r.x;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
        }

        float2 safeNormalize(float2 v) {
            float len = length(v);
            return (len > 1e-4) ? (v / len) : float2(0.0, -1.0);
        }

        half4 main(float2 coord) {
            float2 halfSize = size * 0.5;
            float2 p = coord - halfSize;
            float d = sdRoundedBox(p, halfSize, cornerRadii);
            if (d > 0.0 || refractionHeight <= 0.0) {
                return content.eval(coord);
            }
            float edgeFactor = clamp(1.0 + d / refractionHeight, 0.0, 1.0);
            float lens = edgeFactor * edgeFactor;
            float boost = 1.0 + clamp(pressProgress, 0.0, 1.0) * 0.28;
            float2 dir = safeNormalize(p);
            float2 samplePos = clamp(coord - dir * (lens * refractionAmount * boost), float2(0.0), size);
            half4 base = content.eval(samplePos);

            float2 n = safeNormalize(p - specularOffset);
            float rimLight = clamp(-n.y * 0.65 - n.x * 0.35, 0.0, 1.0) * lens * (0.08 + pressProgress * 0.08);
            return half4(clamp(base.rgb + half3(rimLight), half3(0.0), half3(1.0)), base.a);
        }
    """

    const val ROUNDED_RECT_DISPERSION_SHADER = """
        uniform shader content;
        uniform float2 size;
        uniform float4 cornerRadii;
        uniform float refractionHeight;
        uniform float refractionAmount;
        uniform float dispersion;
        uniform float2 specularOffset;
        uniform float pressProgress;

        float sdRoundedBox(float2 p, float2 b, float4 r) {
            r.xy = (p.x > 0.0) ? r.xy : r.zw;
            r.x  = (p.y > 0.0) ? r.x  : r.y;
            float2 q = abs(p) - b + r.x;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
        }

        float2 safeNormalize(float2 v) {
            float len = length(v);
            return (len > 1e-4) ? (v / len) : float2(0.0, -1.0);
        }

        half4 main(float2 coord) {
            float2 halfSize = size * 0.5;
            float2 p = coord - halfSize;
            float d = sdRoundedBox(p, halfSize, cornerRadii);
            if (d > 0.0 || refractionHeight <= 0.0) {
                return content.eval(coord);
            }
            float edgeFactor = clamp(1.0 + d / refractionHeight, 0.0, 1.0);
            float lens = edgeFactor * edgeFactor;
            float boost = 1.0 + clamp(pressProgress, 0.0, 1.0) * 0.28;
            float2 dir = safeNormalize(p);
            float baseShift = lens * refractionAmount * boost;
            float dispShift = lens * dispersion * boost;
            half4 cr = content.eval(clamp(coord - dir * (baseShift + dispShift), float2(0.0), size));
            half4 cg = content.eval(clamp(coord - dir * baseShift, float2(0.0), size));
            half4 cb = content.eval(clamp(coord - dir * (baseShift - dispShift), float2(0.0), size));

            float2 n = safeNormalize(p - specularOffset);
            float rimLight = clamp(-n.y * 0.65 - n.x * 0.35, 0.0, 1.0) * lens * (0.09 + pressProgress * 0.09);
            half3 rgb = clamp(half3(cr.r, cg.g, cb.b) + half3(rimLight), half3(0.0), half3(1.0));
            return half4(rgb, cg.a);
        }
    """
}
