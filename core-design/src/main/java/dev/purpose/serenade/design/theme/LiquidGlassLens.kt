package dev.purpose.serenade.design.theme

/**
 * AGSL rounded-rectangle refraction & chromatic dispersion shader sources
 * (modeled after `AndroidLiquidGlass/backdrop/.../effects/Lens.kt`) for API 33+.
 */
object LiquidGlassLens {
    const val SHADER_KEY_REFRACTION = "serenade_lens_refraction_v1"
    const val SHADER_KEY_DISPERSION = "serenade_lens_dispersion_v1"

    const val ROUNDED_RECT_REFRACTION_SHADER = """
        uniform shader content;
        uniform float2 size;
        uniform float4 cornerRadii;
        uniform float refractionHeight;
        uniform float refractionAmount;

        float sdRoundedBox(float2 p, float2 b, float4 r) {
            r.xy = (p.x > 0.0) ? r.xy : r.zw;
            r.x  = (p.y > 0.0) ? r.x  : r.y;
            float2 q = abs(p) - b + r.x;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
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
            float2 dir = normalize(p + float2(0.0001));
            float2 samplePos = clamp(coord - dir * (lens * refractionAmount), float2(0.0), size);
            return content.eval(samplePos);
        }
    """

    const val ROUNDED_RECT_DISPERSION_SHADER = """
        uniform shader content;
        uniform float2 size;
        uniform float4 cornerRadii;
        uniform float refractionHeight;
        uniform float refractionAmount;
        uniform float dispersion;

        float sdRoundedBox(float2 p, float2 b, float4 r) {
            r.xy = (p.x > 0.0) ? r.xy : r.zw;
            r.x  = (p.y > 0.0) ? r.x  : r.y;
            float2 q = abs(p) - b + r.x;
            return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r.x;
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
            float2 dir = normalize(p + float2(0.0001));
            float baseShift = lens * refractionAmount;
            float dispShift = lens * dispersion;
            half4 cr = content.eval(clamp(coord - dir * (baseShift + dispShift), float2(0.0), size));
            half4 cg = content.eval(clamp(coord - dir * baseShift, float2(0.0), size));
            half4 cb = content.eval(clamp(coord - dir * (baseShift - dispShift), float2(0.0), size));
            return half4(cr.r, cg.g, cb.b, cg.a);
        }
    """
}
